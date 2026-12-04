package etl;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;

import etl.schemas.Genres;
import etl.schemas.GenresInMovies;
import etl.schemas.Movies;
import etl.schemas.Stars;
import etl.schemas.StarsInMovies;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ParseMainsXML extends DefaultHandler {

    public List<Movies> moviesList;
    public List<Genres> genresList;
    public List<GenresInMovies> genresInMoviesList;
    public List<Stars> starList;
    public List<StarsInMovies> starsInMoviesList;

    public final String path = "raw_data/stanford-movies/mains243.xml";
    public final String reportPath = "raw_data/mains_inconsistencies.txt";

    public String starId;
    public int starNo = 1;
    public int nextGenreId = 24;

    // Inconsistency tracking counters
    public int totalFilmsParsed = 0;
    public int emptyFidCount = 0;
    public int emptyTitleCount = 0;
    public int placeholderTitleCount = 0;
    public int invalidYearCount = 0;
    public int duplicateFidCount = 0;
    public int emptyDirectorCount = 0;
    public int duplicateGenreInMovieCount = 0;
    public int missingGenreCount = 0;

    // De-duplication and lookup structures
    private Map<String, Genres> genreNameMap;
    private Map<String, Stars> starMap;
    private Set<String> seenFids;
    private Set<String> seenGenresInMovies;
    private Set<String> seenStarsInMovies;

    // SAX parsing state
    private StringBuilder tempVal = new StringBuilder();
    private boolean inDirector = false;
    private boolean inFilm = false;
    private boolean inDir = false;

    private String currentDirId = "";
    private String currentDirname = "";
    private String currentDirn = "";
    private String currentDirector = "";

    private String currentFid = "";
    private String currentTitle = "";
    private String currentYear = "";
    private String currentDate = "";
    private String currentFilmDirk = "";
    private String currentFilmDirn = "";
    private List<FilmDir> currentFilmDirs = new ArrayList<>();
    private List<String> currentFilmCats = new ArrayList<>();
    private List<String> currentFilmCatTexts = new ArrayList<>();

    private PrintWriter reportWriter;
    private String url = Helpers.getURL();
    private String user = Helpers.getUser();
    private String password = Helpers.getPassword();

    private static class FilmDir {
        String dirk;
        String dirn;

        FilmDir(String dirk, String dirn) {
            this.dirk = dirk;
            this.dirn = dirn;
        }
    }

    // Mapping of category abbreviations to full genre names
    private static final Map<String, String> GENRE_ABBREVIATIONS = new HashMap<>();
    static {
        // Action
        GENRE_ABBREVIATIONS.put("actn", "Action");
        GENRE_ABBREVIATIONS.put("act", "Action");
        GENRE_ABBREVIATIONS.put("axtn", "Action");
        GENRE_ABBREVIATIONS.put("adct", "Action");
        GENRE_ABBREVIATIONS.put("adctx", "Action");

        // Adult
        GENRE_ABBREVIATIONS.put("porn", "Adult");
        GENRE_ABBREVIATIONS.put("porb", "Adult");
        GENRE_ABBREVIATIONS.put("kinky", "Adult");
        GENRE_ABBREVIATIONS.put("homo", "Adult");

        // Adventure
        GENRE_ABBREVIATIONS.put("advt", "Adventure");

        // Animation
        GENRE_ABBREVIATIONS.put("cart", "Animation");

        // Biography
        GENRE_ABBREVIATIONS.put("biop", "Biography");
        GENRE_ABBREVIATIONS.put("bio", "Biography");
        GENRE_ABBREVIATIONS.put("biog", "Biography");
        GENRE_ABBREVIATIONS.put("biob", "Biography");
        GENRE_ABBREVIATIONS.put("biopp", "Biography");
        GENRE_ABBREVIATIONS.put("biopx", "Biography");

        // Comedy
        GENRE_ABBREVIATIONS.put("comd", "Comedy");
        GENRE_ABBREVIATIONS.put("cond", "Comedy");
        GENRE_ABBREVIATIONS.put("comdx", "Comedy");
        GENRE_ABBREVIATIONS.put("sati", "Comedy");
        GENRE_ABBREVIATIONS.put("satire", "Comedy");

        // Crime
        GENRE_ABBREVIATIONS.put("cnrb", "Crime");
        GENRE_ABBREVIATIONS.put("cnr", "Crime");
        GENRE_ABBREVIATIONS.put("cnrbb", "Crime");
        GENRE_ABBREVIATIONS.put("cmr", "Crime");
        GENRE_ABBREVIATIONS.put("crim", "Crime");
        GENRE_ABBREVIATIONS.put("viol", "Crime");

        // Documentary
        GENRE_ABBREVIATIONS.put("docu", "Documentary");
        GENRE_ABBREVIATIONS.put("ducu", "Documentary");
        GENRE_ABBREVIATIONS.put("duco", "Documentary");
        GENRE_ABBREVIATIONS.put("dicu", "Documentary");
        GENRE_ABBREVIATIONS.put("verite", "Documentary");

        // Drama
        GENRE_ABBREVIATIONS.put("dram", "Drama");
        GENRE_ABBREVIATIONS.put("drama", "Drama");
        GENRE_ABBREVIATIONS.put("draam", "Drama");
        GENRE_ABBREVIATIONS.put("dramn", "Drama");
        GENRE_ABBREVIATIONS.put("dramd", "Drama");
        GENRE_ABBREVIATIONS.put("ram", "Drama");
        GENRE_ABBREVIATIONS.put("anti-dram", "Drama");
        GENRE_ABBREVIATIONS.put("undr", "Drama");
        GENRE_ABBREVIATIONS.put("dram>", "Drama");
        GENRE_ABBREVIATIONS.put("psych dram", "Drama");

        // Family
        GENRE_ABBREVIATIONS.put("faml", "Family");

        // Fantasy
        GENRE_ABBREVIATIONS.put("fant", "Fantasy");

        // History
        GENRE_ABBREVIATIONS.put("hist", "History");

        // Horror
        GENRE_ABBREVIATIONS.put("horr", "Horror");
        GENRE_ABBREVIATIONS.put("hor", "Horror");
        GENRE_ABBREVIATIONS.put("h", "Horror");
        GENRE_ABBREVIATIONS.put("h*", "Horror");
        GENRE_ABBREVIATIONS.put("h**", "Horror");
        GENRE_ABBREVIATIONS.put("h0", "Horror");
        GENRE_ABBREVIATIONS.put("rfp; h*", "Horror");

        // Musical
        GENRE_ABBREVIATIONS.put("musc", "Musical");
        GENRE_ABBREVIATIONS.put("muscl", "Musical");
        GENRE_ABBREVIATIONS.put("muusc", "Musical");
        GENRE_ABBREVIATIONS.put("stage musical", "Musical");

        // Mystery
        GENRE_ABBREVIATIONS.put("myst", "Mystery");
        GENRE_ABBREVIATIONS.put("mystp", "Mystery");

        // Romance
        GENRE_ABBREVIATIONS.put("romt", "Romance");
        GENRE_ABBREVIATIONS.put("ront", "Romance");
        GENRE_ABBREVIATIONS.put("romtx", "Romance");

        // Sci-Fi
        GENRE_ABBREVIATIONS.put("scfi", "Sci-Fi");
        GENRE_ABBREVIATIONS.put("scif", "Sci-Fi");
        GENRE_ABBREVIATIONS.put("sxfi", "Sci-Fi");
        GENRE_ABBREVIATIONS.put("s.f.", "Sci-Fi");

        // Sport
        GENRE_ABBREVIATIONS.put("sports", "Sport");
        GENRE_ABBREVIATIONS.put("sport", "Sport");

        // Thriller
        GENRE_ABBREVIATIONS.put("susp", "Thriller");
        GENRE_ABBREVIATIONS.put("psyc", "Thriller");

        // Western
        GENRE_ABBREVIATIONS.put("west", "Western");
        GENRE_ABBREVIATIONS.put("west1", "Western");

        // Additional distinctive genres
        GENRE_ABBREVIATIONS.put("epic", "Epic");
        GENRE_ABBREVIATIONS.put("noir", "Film-Noir");
        GENRE_ABBREVIATIONS.put("surr", "Surreal");
        GENRE_ABBREVIATIONS.put("surl", "Surreal");
        GENRE_ABBREVIATIONS.put("surreal", "Surreal");
        GENRE_ABBREVIATIONS.put("avga", "Avant-Garde");
        GENRE_ABBREVIATIONS.put("avant garde", "Avant-Garde");
        GENRE_ABBREVIATIONS.put("cult", "Cult");
        GENRE_ABBREVIATIONS.put("weird", "Cult");
        GENRE_ABBREVIATIONS.put("camp", "Camp");
        GENRE_ABBREVIATIONS.put("disa", "Disaster");
        GENRE_ABBREVIATIONS.put("dist", "Disaster");
        GENRE_ABBREVIATIONS.put("tv", "TV");
        GENRE_ABBREVIATIONS.put("tvmini", "TV Mini-Series");
        GENRE_ABBREVIATIONS.put("expm", "Experimental");
        GENRE_ABBREVIATIONS.put("road", "Road Movie");
        GENRE_ABBREVIATIONS.put("art video", "Art Video");
        GENRE_ABBREVIATIONS.put("allegory", "Allegory");
        GENRE_ABBREVIATIONS.put("natu", "Nature");
        GENRE_ABBREVIATIONS.put("dada", "Dada");
        GENRE_ABBREVIATIONS.put("impressionistic", "Impressionistic");
    }

    public Integer getHighestStarId(String query) {
        if (url == null || user == null || password == null) {
            return null;
        }
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException ignored) {}
        try (Connection conn = DriverManager.getConnection(url, user, password);
             PreparedStatement queryStatement = conn.prepareStatement(query);
             ResultSet rs = queryStatement.executeQuery()) {
            if (rs == null || !rs.next()) {
                return null;
            }
            return rs.getInt("max_num");
        } catch (Exception e) {
            System.out.println("Database query note (using fallback ID): " + e.getMessage());
            return null;
        }
    }

    public void initStarId() {
        String nextIdSql = """
                SELECT IFNULL(MAX(CAST(SUBSTRING(id, 3) AS UNSIGNED)), 0) AS max_num
                FROM stars
                WHERE id REGEXP '^nm[0-9]+$'
                """;
        Integer highestStarId = this.getHighestStarId(nextIdSql);

        if (highestStarId == null || highestStarId == 0) {
            starId = "nm0000001";
            starNo = 1;
        } else {
            starNo = highestStarId + 1;
            starId = "nm" + String.format("%07d", starNo);
        }
    }

    public void incrementStarId() {
        this.starNo++;
        this.starId = "nm" + String.format("%07d", this.starNo);
    }

    public void initGenres() {
        populateDefaultGenres();

        if (url == null || user == null || password == null) {
            return;
        }
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException ignored) {}

        try (Connection conn = DriverManager.getConnection(url, user, password);
             PreparedStatement ps = conn.prepareStatement("SELECT id, name FROM genres");
             ResultSet rs = ps.executeQuery()) {
            int maxId = 0;
            while (rs.next()) {
                int id = rs.getInt("id");
                String name = rs.getString("name");
                if (id > maxId) maxId = id;
                String key = name.toLowerCase();
                Genres g = genreNameMap.get(key);
                if (g == null) {
                    g = new Genres(String.valueOf(id), name);
                    genreNameMap.put(key, g);
                    genresList.add(g);
                } else {
                    g.setId(String.valueOf(id));
                }
            }
            if (maxId >= nextGenreId) {
                nextGenreId = maxId + 1;
            }
        } catch (Exception e) {
            System.out.println("Database genre lookup note (using defaults): " + e.getMessage());
        }
    }

    private void populateDefaultGenres() {
        String[] defaultGenres = {
                "Action", "Adult", "Adventure", "Animation", "Biography",
                "Comedy", "Crime", "Documentary", "Drama", "Family",
                "Fantasy", "History", "Horror", "Music", "Musical",
                "Mystery", "Reality-TV", "Romance", "Sci-Fi", "Sport",
                "Thriller", "War", "Western"
        };
        for (int i = 0; i < defaultGenres.length; i++) {
            String name = defaultGenres[i];
            String id = String.valueOf(i + 1);
            Genres g = new Genres(id, name);
            genreNameMap.put(name.toLowerCase(), g);
            genresList.add(g);
        }
        nextGenreId = defaultGenres.length + 1;
    }

    public Genres getOrCreateGenre(String genreName) {
        String key = genreName.toLowerCase();
        Genres g = genreNameMap.get(key);
        if (g == null) {
            String newId = String.valueOf(nextGenreId++);
            g = new Genres(newId, genreName);
            genreNameMap.put(key, g);
            genresList.add(g);
        }
        return g;
    }

    /**
     * Resolves a raw category code or textual category into one or more standardized genre names.
     */
    public static List<String> resolveGenre(String raw) {
        List<String> results = new ArrayList<>();
        if (raw == null) {
            return results;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return results;
        }

        // Direct lookup
        String cleaned = trimmed.replaceAll("^[.,;\\s]+|[.,;\\s]+$", "").toLowerCase();
        if (GENRE_ABBREVIATIONS.containsKey(cleaned)) {
            results.add(GENRE_ABBREVIATIONS.get(cleaned));
            return results;
        }

        // Check delimiter-separated tokens
        String[] tokens = trimmed.split("[\\s./;,]+");
        if (tokens.length > 1) {
            boolean matchedAny = false;
            for (String tok : tokens) {
                String tokClean = tok.replaceAll("^[.,;\\s]+|[.,;\\s]+$", "").toLowerCase();
                if (GENRE_ABBREVIATIONS.containsKey(tokClean)) {
                    results.add(GENRE_ABBREVIATIONS.get(tokClean));
                    matchedAny = true;
                }
            }
            if (matchedAny) {
                return results;
            }
        }

        // Check camelCase tokens
        Pattern pattern = Pattern.compile("[A-Z]?[a-z]+|[A-Z]+(?=[A-Z]|$)");
        Matcher matcher = pattern.matcher(trimmed);
        List<String> camelTokens = new ArrayList<>();
        while (matcher.find()) {
            camelTokens.add(matcher.group());
        }
        if (camelTokens.size() > 1) {
            boolean matchedAny = false;
            for (String tok : camelTokens) {
                String tokClean = tok.toLowerCase();
                if (GENRE_ABBREVIATIONS.containsKey(tokClean)) {
                    results.add(GENRE_ABBREVIATIONS.get(tokClean));
                    matchedAny = true;
                }
            }
            if (matchedAny) {
                return results;
            }
        }

        // Fallback
        if (trimmed.length() <= 32 && !trimmed.matches("^[?0-9]+$")) {
            String formatted = Character.toUpperCase(trimmed.charAt(0))
                    + (trimmed.length() > 1 ? trimmed.substring(1) : "");
            results.add(formatted);
        }

        return results;
    }

    public void runExample() throws ParserConfigurationException, IOException, SAXException, SQLException {
        initStarId();
        parseDocument();
        printData();
    }

    private void parseDocument() throws ParserConfigurationException, SAXException, IOException {
        SAXParserFactory saxParserFactory = SAXParserFactory.newInstance();
        SAXParser saxParser = saxParserFactory.newSAXParser();

        try (InputStreamReader reader = new InputStreamReader(new FileInputStream(path), StandardCharsets.ISO_8859_1)) {
            InputSource inputSource = new InputSource(reader);
            saxParser.parse(inputSource, this);
        }
    }

    private void logInconsistency(String message) {
        if (reportWriter != null) {
            reportWriter.println(message);
        }
    }

    private void printData() {
        if (reportWriter != null) {
            reportWriter.println("\nInconsistencies summary:");
            reportWriter.println("  Total <film> records parsed: " + totalFilmsParsed);
            reportWriter.println("  Empty/missing film ID (<fid>) skipped: " + emptyFidCount);
            reportWriter.println("  Empty film title (<t>) skipped: " + emptyTitleCount);
            reportWriter.println("  Unknown/placeholder title ('NKT') skipped: " + placeholderTitleCount);
            reportWriter.println("  Invalid/uncertain year formats ('19yy', '199x', etc.) skipped: " + invalidYearCount);
            reportWriter.println("  Duplicate film ID entries skipped: " + duplicateFidCount);
            reportWriter.println("  Films missing category/genre: " + missingGenreCount);
            if (duplicateGenreInMovieCount > 0) {
                reportWriter.println("  Duplicate (movie, genre) associations skipped: " + duplicateGenreInMovieCount);
            }
            if (emptyDirectorCount > 0) {
                reportWriter.println("  Films with missing director set to 'Unknown': " + emptyDirectorCount);
            }
            reportWriter.close();
        }

        // Clean console output
        System.out.println("No of Movies '" + moviesList.size() + "'.");
        System.out.println("No of Genres '" + genresList.size() + "'.");
        System.out.println("No of GenresInMovies '" + genresInMoviesList.size() + "'.");
        System.out.println("No of Stars '" + starList.size() + "'.");
        System.out.println("No of StarsInMovies '" + starsInMoviesList.size() + "'.");
        System.out.println("Parsing complete. Detailed inconsistency report written to " + reportPath);
        System.out.println("Inconsistencies summary:");
        System.out.println("  Total <film> records parsed: " + totalFilmsParsed);
        System.out.println("  Empty/missing film ID (<fid>) skipped: " + emptyFidCount);
        System.out.println("  Empty film title (<t>) skipped: " + emptyTitleCount);
        System.out.println("  Unknown/placeholder title ('NKT') skipped: " + placeholderTitleCount);
        System.out.println("  Invalid/uncertain year formats ('19yy', '199x', etc.) skipped: " + invalidYearCount);
        System.out.println("  Duplicate film ID entries skipped: " + duplicateFidCount);
        System.out.println("  Films missing category/genre: " + missingGenreCount);
        if (duplicateGenreInMovieCount > 0) {
            System.out.println("  Duplicate (movie, genre) associations skipped: " + duplicateGenreInMovieCount);
        }
        if (emptyDirectorCount > 0) {
            System.out.println("  Films with missing director set to 'Unknown': " + emptyDirectorCount);
        }
    }

    @Override
    public void startDocument() {
        moviesList = new ArrayList<>();
        genresList = new ArrayList<>();
        genresInMoviesList = new ArrayList<>();
        starList = new ArrayList<>();
        starsInMoviesList = new ArrayList<>();

        genreNameMap = new HashMap<>();
        starMap = new HashMap<>();
        seenFids = new HashSet<>();
        seenGenresInMovies = new HashSet<>();
        seenStarsInMovies = new HashSet<>();

        initGenres();
        tempVal = new StringBuilder();

        try {
            File reportFile = new File(reportPath);
            reportWriter = new PrintWriter(new BufferedWriter(new FileWriter(reportFile, StandardCharsets.UTF_8)));
            reportWriter.println("=== Mains XML Parsing Inconsistency Report ===");
        } catch (IOException e) {
            System.err.println("Could not open inconsistency report file: " + e.getMessage());
            reportWriter = null;
        }
    }

    @Override
    public void startElement(String uri, String localName, String qName, Attributes attributes) {
        tempVal.setLength(0);
        if (qName.equalsIgnoreCase("directorfilms")) {
            currentDirId = "";
            currentDirname = "";
            currentDirn = "";
            currentDirector = "";
        } else if (qName.equalsIgnoreCase("director")) {
            inDirector = true;
        } else if (qName.equalsIgnoreCase("film")) {
            inFilm = true;
            currentFid = "";
            currentTitle = "";
            currentYear = "";
            currentDate = "";
            currentFilmDirs.clear();
            currentFilmCats.clear();
            currentFilmCatTexts.clear();
        } else if (qName.equalsIgnoreCase("dir")) {
            inDir = true;
            currentFilmDirk = "";
            currentFilmDirn = "";
        }
    }

    @Override
    public void characters(char[] ch, int start, int length) {
        tempVal.append(ch, start, length);
    }

    @Override
    public void endElement(String uri, String localName, String qName) {
        String text = tempVal.toString().trim();

        if (inDirector) {
            if (qName.equalsIgnoreCase("dirid")) {
                currentDirId = text;
            } else if (qName.equalsIgnoreCase("dirname")) {
                currentDirname = text;
            } else if (qName.equalsIgnoreCase("dirn")) {
                currentDirn = text;
            } else if (qName.equalsIgnoreCase("director")) {
                inDirector = false;
                currentDirector = !currentDirname.isEmpty() ? currentDirname : currentDirn;
            }
            return;
        }

        if (inDir) {
            if (qName.equalsIgnoreCase("dirk")) {
                currentFilmDirk = text;
            } else if (qName.equalsIgnoreCase("dirn")) {
                currentFilmDirn = text;
            } else if (qName.equalsIgnoreCase("dir")) {
                inDir = false;
                currentFilmDirs.add(new FilmDir(currentFilmDirk, currentFilmDirn));
            }
            return;
        }

        if (inFilm) {
            if (qName.equalsIgnoreCase("fid")) {
                currentFid = text;
            } else if (qName.equalsIgnoreCase("t")) {
                currentTitle = text;
            } else if (qName.equalsIgnoreCase("year")) {
                currentYear = text;
            } else if (qName.equalsIgnoreCase("date")) {
                currentDate = text;
            } else if (qName.equalsIgnoreCase("cat")) {
                if (!text.isEmpty()) {
                    currentFilmCats.add(text);
                }
            } else if (qName.equalsIgnoreCase("cattext")) {
                if (!text.isEmpty()) {
                    currentFilmCatTexts.add(text);
                }
            } else if (qName.equalsIgnoreCase("film")) {
                inFilm = false;
                totalFilmsParsed++;

                // 1. Validate fid
                if (currentFid.isEmpty()) {
                    emptyFidCount++;
                    logInconsistency("[Inconsistency Report] Element: <fid>, Value: [] -> Empty/missing film ID skipped.");
                    return;
                }
                if (seenFids.contains(currentFid)) {
                    duplicateFidCount++;
                    logInconsistency("[Inconsistency Report] Element: <fid>, Value: [" + currentFid + "] -> Duplicate film ID skipped.");
                    return;
                }

                // 2. Validate title
                if (currentTitle.isEmpty()) {
                    emptyTitleCount++;
                    logInconsistency("[Inconsistency Report] Element: <t>, Value: [] -> Empty film title skipped.");
                    return;
                }
                if (currentTitle.equalsIgnoreCase("NKT") || currentTitle.equalsIgnoreCase("N.K.T.")) {
                    placeholderTitleCount++;
                    logInconsistency("[Inconsistency Report] Element: <t>, Value: [" + currentTitle + "] -> Placeholder title skipped.");
                    return;
                }

                // Clean title
                String title = currentTitle.replace('~', ' ')
                        .replaceAll("\\\\([\"'`^~=])?", "")
                        .replace("\\", "")
                        .replaceAll("\\s+", " ")
                        .trim();
                if (title.isEmpty()) {
                    emptyTitleCount++;
                    logInconsistency("[Inconsistency Report] Element: <t>, Value: [] -> Empty film title skipped.");
                    return;
                }

                // 3. Validate year
                String yearStr = !currentYear.isEmpty() ? currentYear : currentDate;
                int parsedYear;
                try {
                    parsedYear = Integer.parseInt(yearStr.trim());
                    if (parsedYear < 1000 || parsedYear > 2050) {
                        invalidYearCount++;
                        logInconsistency("[Inconsistency Report] Element: <year>, Value: [" + yearStr + "] -> Invalid/uncertain year skipped.");
                        return;
                    }
                } catch (NumberFormatException e) {
                    invalidYearCount++;
                    logInconsistency("[Inconsistency Report] Element: <year>, Value: [" + yearStr + "] -> Invalid/uncertain year skipped.");
                    return;
                }

                // 4. Resolve director
                String director = currentDirector;
                if (director.isEmpty()) {
                    for (FilmDir fd : currentFilmDirs) {
                        if (fd.dirn != null && !fd.dirn.trim().isEmpty() && !"A".equalsIgnoreCase(fd.dirk)) {
                            director = fd.dirn.trim();
                            break;
                        }
                    }
                }
                if (director.isEmpty()) {
                    director = "Unknown";
                    emptyDirectorCount++;
                    logInconsistency("[Inconsistency Report] Element: <director>, Value: [] -> Missing director set to 'Unknown'.");
                } else {
                    director = Helpers.formatName(director);
                }

                // 5. Store Movie
                seenFids.add(currentFid);
                Movies movie = new Movies(currentFid, title, parsedYear, director);
                moviesList.add(movie);

                // 6. Handle Actor Directors (dirk = A) -> Stars & StarsInMovies
                for (FilmDir fd : currentFilmDirs) {
                    if ("A".equalsIgnoreCase(fd.dirk)) {
                        String rawName = fd.dirn != null ? fd.dirn.trim() : "";
                        String starName = Helpers.formatName(rawName);
                        if (!starName.isEmpty()) {
                            String sId = (!currentDirId.isEmpty()) ? currentDirId : starId;
                            String starKey = starName.toLowerCase();
                            Stars star = starMap.get(starKey);
                            if (star == null) {
                                star = new Stars();
                                star.setId(sId);
                                star.setName(starName);
                                starMap.put(starKey, star);
                                starList.add(star);
                                incrementStarId();
                            }
                            String simKey = star.id + ":" + currentFid;
                            if (!seenStarsInMovies.contains(simKey)) {
                                seenStarsInMovies.add(simKey);
                                starsInMoviesList.add(new StarsInMovies(star.id, currentFid, starName, title));
                            }
                        }
                    }
                }

                // 7. Handle Genres & GenresInMovies
                Set<String> movieGenreNames = new HashSet<>();
                for (String rawCat : currentFilmCats) {
                    List<String> resolved = resolveGenre(rawCat);
                    movieGenreNames.addAll(resolved);
                }
                for (String rawCatText : currentFilmCatTexts) {
                    List<String> resolved = resolveGenre(rawCatText);
                    movieGenreNames.addAll(resolved);
                }

                if (movieGenreNames.isEmpty()) {
                    missingGenreCount++;
                    logInconsistency("[Inconsistency Report] Element: <film>, Value: [" + currentFid + "] -> Film missing category/genre.");
                } else {
                    for (String gname : movieGenreNames) {
                        Genres genre = getOrCreateGenre(gname);
                        String gimKey = genre.id + ":" + currentFid;
                        if (seenGenresInMovies.contains(gimKey)) {
                            duplicateGenreInMovieCount++;
                            logInconsistency("[Inconsistency Report] Element: <cat>, Value: [" + gname + "] -> Duplicate (movie, genre) association skipped.");
                        } else {
                            seenGenresInMovies.add(gimKey);
                            genresInMoviesList.add(new GenresInMovies(genre.id, currentFid));
                        }
                    }
                }
            }
        }
    }

    public static void main(String[] args) throws ParserConfigurationException, IOException, SAXException, SQLException {
        ParseMainsXML parseMainsXML = new ParseMainsXML();
        parseMainsXML.runExample();
    }
}