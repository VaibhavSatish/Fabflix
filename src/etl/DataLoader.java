package etl;

import etl.schemas.Genres;
import etl.schemas.GenresInMovies;
import etl.schemas.Movies;
import etl.schemas.Stars;
import etl.schemas.StarsInMovies;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Multithreaded data loader that:
 *   Phase 1 – Parses all 3 XML files in parallel threads.
 *   Phase 2 – Merges and de-duplicates parsed data across parsers.
 *   Phase 3 – Batch-inserts into MySQL using parallel threads per table,
 *             respecting foreign key ordering.
 */
public class DataLoader {

    private static final int BATCH_SIZE = 500;

    private final String url = Helpers.getURL();
    private final String user = Helpers.getUser();
    private final String password = Helpers.getPassword();

    // Merged data
    private final Map<String, Movies> mergedMovies = new HashMap<>();
    private final Map<String, Stars> mergedStars = new HashMap<>();
    private final Map<String, Genres> mergedGenres = new HashMap<>();
    private final Set<String> seenStarsInMovies = new HashSet<>();
    private final Set<String> seenGenresInMovies = new HashSet<>();
    private final List<StarsInMovies> mergedStarsInMovies = new ArrayList<>();
    private final List<GenresInMovies> mergedGenresInMovies = new ArrayList<>();

    // Tracking counters
    private int moviesInserted = 0;
    private int starsInserted = 0;
    private int genresInserted = 0;
    private int starsInMoviesInserted = 0;
    private int genresInMoviesInserted = 0;
    private int moviesDuplicate = 0;
    private int starsDuplicate = 0;
    private int starsInMoviesDuplicate = 0;
    private int genresInMoviesDuplicate = 0;
    private int moviesFailed = 0;
    private int starsFailed = 0;
    private int genresFailed = 0;
    private int starsInMoviesFailed = 0;
    private int genresInMoviesFailed = 0;

    private Connection getConnection() throws SQLException {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException ignored) {}
        return DriverManager.getConnection(url, user, password);
    }

    // ========================================================================
    // Phase 1: Parse all XML files in parallel
    // ========================================================================
    private ParseActorsXML actorsParser;
    private ParseCastsXML castsParser;
    private ParseMainsXML mainsParser;

    private void parseAll() throws Exception {
        System.out.println("=== Phase 1: Parsing XML files in parallel ===");
        long start = System.currentTimeMillis();

        ExecutorService executor = Executors.newFixedThreadPool(3);

        // Task 1: Parse actors63.xml
        Future<Void> actorsFuture = executor.submit(new Callable<Void>() {
            @Override
            public Void call() throws Exception {
                long t = System.currentTimeMillis();
                actorsParser = new ParseActorsXML();
                actorsParser.runExample();
                System.out.println("  [Thread] actors63.xml parsed in " + (System.currentTimeMillis() - t) + "ms"
                        + " -> " + actorsParser.starList.size() + " stars");
                return null;
            }
        });

        // Task 2: Parse casts124.xml
        Future<Void> castsFuture = executor.submit(new Callable<Void>() {
            @Override
            public Void call() throws Exception {
                long t = System.currentTimeMillis();
                castsParser = new ParseCastsXML();
                castsParser.runExample();
                System.out.println("  [Thread] casts124.xml parsed in " + (System.currentTimeMillis() - t) + "ms"
                        + " -> " + castsParser.starList.size() + " stars, "
                        + castsParser.moviesList.size() + " movies, "
                        + castsParser.starsInMoviesList.size() + " stars_in_movies");
                return null;
            }
        });

        // Task 3: Parse mains243.xml
        Future<Void> mainsFuture = executor.submit(new Callable<Void>() {
            @Override
            public Void call() throws Exception {
                long t = System.currentTimeMillis();
                mainsParser = new ParseMainsXML();
                mainsParser.runExample();
                System.out.println("  [Thread] mains243.xml parsed in " + (System.currentTimeMillis() - t) + "ms"
                        + " -> " + mainsParser.moviesList.size() + " movies, "
                        + mainsParser.genresList.size() + " genres, "
                        + mainsParser.genresInMoviesList.size() + " genres_in_movies, "
                        + mainsParser.starList.size() + " stars, "
                        + mainsParser.starsInMoviesList.size() + " stars_in_movies");
                return null;
            }
        });

        // Wait for all parsing to complete
        actorsFuture.get();
        castsFuture.get();
        mainsFuture.get();

        executor.shutdown();
        executor.awaitTermination(5, TimeUnit.MINUTES);

        System.out.println("  Phase 1 complete in " + (System.currentTimeMillis() - start) + "ms\n");
    }

    // ========================================================================
    // Phase 2: Merge and de-duplicate data across parsers
    // ========================================================================
    private void mergeData() {
        System.out.println("=== Phase 2: Merging and de-duplicating data ===");
        long start = System.currentTimeMillis();

        // 1. Merge movies: mains243 is the primary source; casts124 provides supplemental movies
        //    mains243 has year/director; casts124 movies only have id/title/director (year defaults to 0)
        for (Movies m : mainsParser.moviesList) {
            if (m.validSchema() && !mergedMovies.containsKey(m.id)) {
                mergedMovies.put(m.id, m);
            }
        }
        int mainsMovies = mergedMovies.size();

        for (Movies m : castsParser.moviesList) {
            if (m.validSchema() && !mergedMovies.containsKey(m.id)) {
                // Casts movies have no year; only add if the movie is not already from mains
                // Set default year if missing (0 from parser default)
                if (m.year == 0) {
                    m.setYear(2000); // Default year for movies only known from casts
                }
                mergedMovies.put(m.id, m);
            }
        }
        System.out.println("  Movies merged: " + mergedMovies.size()
                + " (mains: " + mainsMovies + ", casts-only: " + (mergedMovies.size() - mainsMovies) + ")");

        // 2. Merge stars: actors63 stars have birth_year; casts124 and mains243 stars may not
        //    Use name-based key to de-duplicate across parsers
        Map<String, Stars> starsByName = new HashMap<>();

        // actors63 stars are authoritative (have birth_year)
        for (Stars s : actorsParser.starList) {
            if (s.validSchema()) {
                String nameKey = s.name.toLowerCase();
                if (!starsByName.containsKey(nameKey)) {
                    starsByName.put(nameKey, s);
                    mergedStars.put(s.id, s);
                }
            }
        }
        int actorsStars = mergedStars.size();

        // casts124 stars (only add if name not seen)
        for (Stars s : castsParser.starList) {
            if (s.validSchema()) {
                String nameKey = s.name.toLowerCase();
                if (!starsByName.containsKey(nameKey)) {
                    starsByName.put(nameKey, s);
                    mergedStars.put(s.id, s);
                }
            }
        }
        int castsStars = mergedStars.size() - actorsStars;

        // mains243 stars (actor directors, only add if name not seen)
        for (Stars s : mainsParser.starList) {
            if (s.validSchema()) {
                String nameKey = s.name.toLowerCase();
                if (!starsByName.containsKey(nameKey)) {
                    starsByName.put(nameKey, s);
                    mergedStars.put(s.id, s);
                }
            }
        }
        int mainsStars = mergedStars.size() - actorsStars - castsStars;
        System.out.println("  Stars merged: " + mergedStars.size()
                + " (actors: " + actorsStars + ", casts: " + castsStars + ", mains: " + mainsStars + ")");

        // 3. Merge genres from mains243
        for (Genres g : mainsParser.genresList) {
            if (g.validSchema()) {
                String nameKey = g.name.toLowerCase();
                if (!mergedGenres.containsKey(nameKey)) {
                    mergedGenres.put(nameKey, g);
                }
            }
        }
        System.out.println("  Genres merged: " + mergedGenres.size());

        // 4. Merge stars_in_movies from casts124 and mains243
        //    Need to resolve star IDs: casts may reference a star that was already in actors63 by name
        for (StarsInMovies sim : castsParser.starsInMoviesList) {
            // Resolve star by name if available
            String resolvedStarId = sim.starId;
            if (sim.starName != null) {
                Stars resolved = starsByName.get(sim.starName.toLowerCase());
                if (resolved != null) {
                    resolvedStarId = resolved.id;
                }
            }
            String key = resolvedStarId + ":" + sim.movieId;
            if (!seenStarsInMovies.contains(key)
                    && mergedMovies.containsKey(sim.movieId)
                    && mergedStars.containsKey(resolvedStarId)) {
                seenStarsInMovies.add(key);
                mergedStarsInMovies.add(new StarsInMovies(resolvedStarId, sim.movieId));
            }
        }
        int castsSim = mergedStarsInMovies.size();

        for (StarsInMovies sim : mainsParser.starsInMoviesList) {
            String resolvedStarId = sim.starId;
            if (sim.starName != null) {
                Stars resolved = starsByName.get(sim.starName.toLowerCase());
                if (resolved != null) {
                    resolvedStarId = resolved.id;
                }
            }
            String key = resolvedStarId + ":" + sim.movieId;
            if (!seenStarsInMovies.contains(key)
                    && mergedMovies.containsKey(sim.movieId)
                    && mergedStars.containsKey(resolvedStarId)) {
                seenStarsInMovies.add(key);
                mergedStarsInMovies.add(new StarsInMovies(resolvedStarId, sim.movieId));
            }
        }
        System.out.println("  StarsInMovies merged: " + mergedStarsInMovies.size()
                + " (casts: " + castsSim + ", mains: " + (mergedStarsInMovies.size() - castsSim) + ")");

        // 5. Merge genres_in_movies from mains243
        for (GenresInMovies gim : mainsParser.genresInMoviesList) {
            if (gim.validSchema()) {
                String key = gim.genreId + ":" + gim.movieId;
                if (!seenGenresInMovies.contains(key) && mergedMovies.containsKey(gim.movieId)) {
                    seenGenresInMovies.add(key);
                    mergedGenresInMovies.add(gim);
                }
            }
        }
        System.out.println("  GenresInMovies merged: " + mergedGenresInMovies.size());

        System.out.println("  Phase 2 complete in " + (System.currentTimeMillis() - start) + "ms\n");
    }

    // ========================================================================
    // Phase 3: Batch-insert into MySQL using parallel threads
    // ========================================================================
    private void loadData() throws Exception {
        System.out.println("=== Phase 3: Loading data into MySQL (multithreaded) ===");
        long start = System.currentTimeMillis();

        // Step 3a: Insert independent tables in parallel (movies, stars, genres)
        ExecutorService phase3a = Executors.newFixedThreadPool(3);

        Future<int[]> moviesFut = phase3a.submit(() -> insertMovies());
        Future<int[]> starsFut = phase3a.submit(() -> insertStars());
        Future<int[]> genresFut = phase3a.submit(() -> insertGenres());

        int[] moviesResult = moviesFut.get();
        moviesInserted = moviesResult[0];
        moviesDuplicate = moviesResult[1];
        moviesFailed = moviesResult[2];

        int[] starsResult = starsFut.get();
        starsInserted = starsResult[0];
        starsDuplicate = starsResult[1];
        starsFailed = starsResult[2];

        int[] genresResult = genresFut.get();
        genresInserted = genresResult[0];
        genresFailed = genresResult[2];

        phase3a.shutdown();
        phase3a.awaitTermination(5, TimeUnit.MINUTES);

        System.out.println("  [Step 3a] Independent tables loaded:");
        System.out.println("    Movies:  inserted=" + moviesInserted + ", duplicate=" + moviesDuplicate + ", failed=" + moviesFailed);
        System.out.println("    Stars:   inserted=" + starsInserted + ", duplicate=" + starsDuplicate + ", failed=" + starsFailed);
        System.out.println("    Genres:  inserted=" + genresInserted + ", failed=" + genresFailed);

        // Step 3b: Insert junction tables in parallel (stars_in_movies, genres_in_movies)
        ExecutorService phase3b = Executors.newFixedThreadPool(2);

        Future<int[]> simFut = phase3b.submit(() -> insertStarsInMovies());
        Future<int[]> gimFut = phase3b.submit(() -> insertGenresInMovies());

        int[] simResult = simFut.get();
        starsInMoviesInserted = simResult[0];
        starsInMoviesDuplicate = simResult[1];
        starsInMoviesFailed = simResult[2];

        int[] gimResult = gimFut.get();
        genresInMoviesInserted = gimResult[0];
        genresInMoviesDuplicate = gimResult[1];
        genresInMoviesFailed = gimResult[2];

        phase3b.shutdown();
        phase3b.awaitTermination(5, TimeUnit.MINUTES);

        System.out.println("  [Step 3b] Junction tables loaded:");
        System.out.println("    StarsInMovies:  inserted=" + starsInMoviesInserted + ", duplicate=" + starsInMoviesDuplicate + ", failed=" + starsInMoviesFailed);
        System.out.println("    GenresInMovies: inserted=" + genresInMoviesInserted + ", duplicate=" + genresInMoviesDuplicate + ", failed=" + genresInMoviesFailed);

        System.out.println("  Phase 3 complete in " + (System.currentTimeMillis() - start) + "ms\n");
    }

    // ========================================================================
    // Batch insert methods (each returns [inserted, duplicate, failed])
    // ========================================================================

    private int[] insertMovies() throws SQLException {
        int inserted = 0, duplicate = 0, failed = 0;
        String sql = "INSERT INTO movies (id, title, year, director) VALUES (?, ?, ?, ?) "
                + "ON DUPLICATE KEY UPDATE id = id";

        List<Movies> movieList = new ArrayList<>(mergedMovies.values());
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                for (int i = 0; i < movieList.size(); i++) {
                    Movies m = movieList.get(i);
                    try {
                        ps.setString(1, m.id);
                        ps.setString(2, truncate(m.title, 100));
                        ps.setInt(3, m.year);
                        ps.setString(4, truncate(m.director, 100));
                        ps.addBatch();

                        if ((i + 1) % BATCH_SIZE == 0 || i == movieList.size() - 1) {
                            int[] results = ps.executeBatch();
                            for (int r : results) {
                                if (r == 1) inserted++;
                                else if (r == 0) duplicate++;
                                else if (r == java.sql.Statement.SUCCESS_NO_INFO) inserted++;
                            }
                            conn.commit();
                        }
                    } catch (SQLException e) {
                        failed++;
                    }
                }
            }
        }
        System.out.println("  [Thread] movies table done: " + inserted + " inserted");
        return new int[]{inserted, duplicate, failed};
    }

    private int[] insertStars() throws SQLException {
        int inserted = 0, duplicate = 0, failed = 0;
        String sql = "INSERT INTO stars (id, name, birth_year) VALUES (?, ?, ?) "
                + "ON DUPLICATE KEY UPDATE id = id";

        List<Stars> starList = new ArrayList<>(mergedStars.values());
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                for (int i = 0; i < starList.size(); i++) {
                    Stars s = starList.get(i);
                    try {
                        ps.setString(1, s.id);
                        ps.setString(2, truncate(s.name, 100));
                        if (s.birthYear != null) {
                            ps.setInt(3, s.birthYear);
                        } else {
                            ps.setNull(3, java.sql.Types.INTEGER);
                        }
                        ps.addBatch();

                        if ((i + 1) % BATCH_SIZE == 0 || i == starList.size() - 1) {
                            int[] results = ps.executeBatch();
                            for (int r : results) {
                                if (r == 1) inserted++;
                                else if (r == 0) duplicate++;
                                else if (r == java.sql.Statement.SUCCESS_NO_INFO) inserted++;
                            }
                            conn.commit();
                        }
                    } catch (SQLException e) {
                        failed++;
                    }
                }
            }
        }
        System.out.println("  [Thread] stars table done: " + inserted + " inserted");
        return new int[]{inserted, duplicate, failed};
    }

    private int[] insertGenres() throws SQLException {
        int inserted = 0, duplicate = 0, failed = 0;
        String sql = "INSERT IGNORE INTO genres (id, name) VALUES (?, ?)";

        List<Genres> genreList = new ArrayList<>(mergedGenres.values());
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                for (int i = 0; i < genreList.size(); i++) {
                    Genres g = genreList.get(i);
                    try {
                        ps.setInt(1, Integer.parseInt(g.id));
                        ps.setString(2, truncate(g.name, 32));
                        ps.addBatch();

                        if ((i + 1) % BATCH_SIZE == 0 || i == genreList.size() - 1) {
                            int[] results = ps.executeBatch();
                            for (int r : results) {
                                if (r >= 1) inserted++;
                                else if (r == 0) duplicate++;
                                else if (r == java.sql.Statement.SUCCESS_NO_INFO) inserted++;
                            }
                            conn.commit();
                        }
                    } catch (Exception e) {
                        failed++;
                    }
                }
            }
        }
        System.out.println("  [Thread] genres table done: " + inserted + " inserted");
        return new int[]{inserted, duplicate, failed};
    }

    private int[] insertStarsInMovies() throws SQLException {
        int inserted = 0, duplicate = 0, failed = 0;
        String sql = "INSERT INTO stars_in_movies (star_id, movie_id) VALUES (?, ?) "
                + "ON DUPLICATE KEY UPDATE star_id = star_id";

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                for (int i = 0; i < mergedStarsInMovies.size(); i++) {
                    StarsInMovies sim = mergedStarsInMovies.get(i);
                    try {
                        ps.setString(1, sim.starId);
                        ps.setString(2, sim.movieId);
                        ps.addBatch();

                        if ((i + 1) % BATCH_SIZE == 0 || i == mergedStarsInMovies.size() - 1) {
                            int[] results = ps.executeBatch();
                            for (int r : results) {
                                if (r == 1) inserted++;
                                else if (r == 0) duplicate++;
                                else if (r == java.sql.Statement.SUCCESS_NO_INFO) inserted++;
                            }
                            conn.commit();
                        }
                    } catch (SQLException e) {
                        failed++;
                        // FK violation: star or movie doesn't exist in DB
                    }
                }
            }
        }
        System.out.println("  [Thread] stars_in_movies table done: " + inserted + " inserted");
        return new int[]{inserted, duplicate, failed};
    }

    private int[] insertGenresInMovies() throws SQLException {
        int inserted = 0, duplicate = 0, failed = 0;
        String sql = "INSERT INTO genres_in_movies (genre_id, movie_id) VALUES (?, ?) "
                + "ON DUPLICATE KEY UPDATE genre_id = genre_id";

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                for (int i = 0; i < mergedGenresInMovies.size(); i++) {
                    GenresInMovies gim = mergedGenresInMovies.get(i);
                    try {
                        ps.setInt(1, Integer.parseInt(gim.genreId));
                        ps.setString(2, gim.movieId);
                        ps.addBatch();

                        if ((i + 1) % BATCH_SIZE == 0 || i == mergedGenresInMovies.size() - 1) {
                            int[] results = ps.executeBatch();
                            for (int r : results) {
                                if (r == 1) inserted++;
                                else if (r == 0) duplicate++;
                                else if (r == java.sql.Statement.SUCCESS_NO_INFO) inserted++;
                            }
                            conn.commit();
                        }
                    } catch (Exception e) {
                        failed++;
                    }
                }
            }
        }
        System.out.println("  [Thread] genres_in_movies table done: " + inserted + " inserted");
        return new int[]{inserted, duplicate, failed};
    }

    // ========================================================================
    // Utilities
    // ========================================================================
    private static String truncate(String s, int maxLen) {
        if (s == null) return "";
        return s.length() > maxLen ? s.substring(0, maxLen) : s;
    }

    private void printSummary(long totalTime) {
        System.out.println("=== Data Loader Summary ===");
        System.out.println("Total time: " + totalTime + "ms");
        System.out.println();
        System.out.println("Table             | Inserted | Duplicate | Failed");
        System.out.println("------------------+----------+-----------+-------");
        System.out.printf("movies            | %8d | %9d | %6d%n", moviesInserted, moviesDuplicate, moviesFailed);
        System.out.printf("stars             | %8d | %9d | %6d%n", starsInserted, starsDuplicate, starsFailed);
        System.out.printf("genres            | %8d | %9d | %6d%n", genresInserted, 0, genresFailed);
        System.out.printf("stars_in_movies   | %8d | %9d | %6d%n", starsInMoviesInserted, starsInMoviesDuplicate, starsInMoviesFailed);
        System.out.printf("genres_in_movies  | %8d | %9d | %6d%n", genresInMoviesInserted, genresInMoviesDuplicate, genresInMoviesFailed);
        System.out.println();
    }

    // ========================================================================
    // Main entry point
    // ========================================================================
    public void run() throws Exception {
        long totalStart = System.currentTimeMillis();

        // Phase 1: Parse
        parseAll();

        // Phase 2: Merge
        mergeData();

        // Phase 3: Load
        loadData();

        // Summary
        printSummary(System.currentTimeMillis() - totalStart);
    }

    public static void main(String[] args) {
        DataLoader loader = new DataLoader();
        try {
            loader.run();
        } catch (Exception e) {
            System.err.println("Data loading failed: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }
}
