package etl;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;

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

public class ParseCastsXML extends DefaultHandler {

    public List<Stars> starList;
    public List<Movies> moviesList;
    public List<StarsInMovies> starsInMoviesList;
    public final String path = "raw_data/stanford-movies/casts124.xml";
    public final String reportPath = "raw_data/casts_inconsistencies.txt";

    public String starId;
    public int starNo = 1;

    // Inconsistency tracking counters
    public int totalRecords = 0;
    public int emptyActorCount = 0;
    public int placeholderActorCount = 0;
    public int duplicateCount = 0;
    public int emptyMovieIdCount = 0;

    // De-duplication and lookup structures
    private Map<String, Stars> starMap;
    private Map<String, Movies> movieMap;
    private Set<String> seenStarsInMovies;

    // Temporary XML parsing buffers
    private StringBuilder tempVal = new StringBuilder();
    private String currentDirId = "";
    private String currentDirector = "";
    private String currentFilmId = "";
    private String currentTitle = "";
    private String currentActor = "";
    private boolean inM = false;

    private PrintWriter reportWriter;
    private String url = Helpers.getURL();
    private String user = Helpers.getUser();
    private String password = Helpers.getPassword();

    /**
     * Determines if an actor string is an unassigned placeholder as defined
     * in cast93.dtd (e.g. 'sa' for 'some actor') or an invalid/unknown token.
     */
    public static boolean isPlaceholderActor(String actor) {
        if (actor == null || actor.trim().isEmpty()) {
            return true;
        }
        String lower = actor.trim().toLowerCase();
        return lower.equals("sa") || lower.equals("s a") || lower.equals("s.a.")
                || lower.equals("a s") || lower.equals("none")
                || lower.equals("no_actor") || lower.equals("no\\_actor")
                || lower.equals("unknown") || lower.equals("n.a.")
                || lower.equals("n/a") || lower.equals("sr");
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
        Integer highestStarId = null;

        highestStarId = this.getHighestStarId(nextIdSql);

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
            reportWriter.println("  Total <m> records parsed: " + totalRecords);
            reportWriter.println("  Empty/missing actor entries skipped: " + emptyActorCount);
            reportWriter.println("  Placeholder actor entries (sa, none, etc.) skipped: " + placeholderActorCount);
            reportWriter.println("  Duplicate (movie, actor) associations skipped: " + duplicateCount);
            if (emptyMovieIdCount > 0) {
                reportWriter.println("  Empty movie ID entries skipped: " + emptyMovieIdCount);
            }
            reportWriter.close();
        }

        // Clean console output
        System.out.println("No of Movies '" + moviesList.size() + "'.");
        System.out.println("No of Stars '" + starList.size() + "'.");
        System.out.println("No of StarsInMovies '" + starsInMoviesList.size() + "'.");
        System.out.println("Parsing complete. Detailed inconsistency report written to " + reportPath);
        System.out.println("Inconsistencies summary:");
        System.out.println("  Total <m> records parsed: " + totalRecords);
        System.out.println("  Empty/missing actor entries skipped: " + emptyActorCount);
        System.out.println("  Placeholder actor entries (sa, none, etc.) skipped: " + placeholderActorCount);
        System.out.println("  Duplicate (movie, actor) associations skipped: " + duplicateCount);
        if (emptyMovieIdCount > 0) {
            System.out.println("  Empty movie ID entries skipped: " + emptyMovieIdCount);
        }
    }

    @Override
    public void startDocument() {
        starList = new ArrayList<>();
        moviesList = new ArrayList<>();
        starsInMoviesList = new ArrayList<>();
        starMap = new HashMap<>();
        movieMap = new HashMap<>();
        seenStarsInMovies = new HashSet<>();
        tempVal = new StringBuilder();

        try {
            File reportFile = new File(reportPath);
            reportWriter = new PrintWriter(new BufferedWriter(new FileWriter(reportFile, StandardCharsets.UTF_8)));
            reportWriter.println("=== Casts XML Parsing Inconsistency Report ===");
        } catch (IOException e) {
            System.err.println("Could not open inconsistency report file: " + e.getMessage());
            reportWriter = null;
        }
    }

    @Override
    public void startElement(String uri, String localName, String qName, Attributes attributes) {
        tempVal.setLength(0);
        if (qName.equalsIgnoreCase("dirfilms")) {
            currentDirId = "";
            currentDirector = "";
        } else if (qName.equalsIgnoreCase("m")) {
            inM = true;
            currentFilmId = "";
            currentTitle = "";
            currentActor = "";
        }
    }

    @Override
    public void characters(char[] ch, int start, int length) {
        tempVal.append(ch, start, length);
    }

    @Override
    public void endElement(String uri, String localName, String qName) {
        String text = tempVal.toString().trim();
        if (qName.equalsIgnoreCase("dirid")) {
            currentDirId = text;
        } else if (qName.equalsIgnoreCase("is")) {
            currentDirector = text;
        } else if (qName.equalsIgnoreCase("f")) {
            if (inM) {
                currentFilmId = text;
            }
        } else if (qName.equalsIgnoreCase("t")) {
            if (inM) {
                currentTitle = text;
            }
        } else if (qName.equalsIgnoreCase("a")) {
            if (inM) {
                currentActor = text;
            }
        } else if (qName.equalsIgnoreCase("m")) {
            inM = false;
            totalRecords++;

            // Movie ID verification
            if (currentFilmId.isEmpty()) {
                emptyMovieIdCount++;
                logInconsistency("[Inconsistency Report] Element: <f>, Value: [] -> Empty movie ID skipped.");
                return;
            }

            // Actor verification
            if (currentActor.isEmpty()) {
                emptyActorCount++;
                logInconsistency("[Inconsistency Report] Element: <actor>, Value: [] -> Empty/missing actor entry skipped.");
                return;
            }

            if (isPlaceholderActor(currentActor)) {
                placeholderActorCount++;
                logInconsistency("[Inconsistency Report] Element: <actor>, Value: [" + currentActor + "] -> Placeholder actor entry skipped.");
                return;
            }

            String formattedActor = Helpers.formatName(currentActor);
            if (formattedActor.isEmpty() || isPlaceholderActor(formattedActor)) {
                emptyActorCount++;
                logInconsistency("[Inconsistency Report] Element: <actor>, Value: [" + currentActor + "] -> Empty/missing actor entry skipped.");
                return;
            }

            // Star resolution / de-duplication
            String starKey = formattedActor.toLowerCase();
            Stars star = starMap.get(starKey);
            if (star == null) {
                star = new Stars();
                star.setId(starId);
                star.setName(formattedActor);
                incrementStarId();
                starMap.put(starKey, star);
                starList.add(star);
            }

            // Movie resolution / de-duplication
            if (!movieMap.containsKey(currentFilmId)) {
                Movies movie = new Movies();
                movie.setId(currentFilmId);
                movie.setTitle(currentTitle.isEmpty() ? "N/A" : currentTitle);
                movie.setDirector(currentDirector.isEmpty() ? "N/A" : currentDirector);
                movieMap.put(currentFilmId, movie);
                moviesList.add(movie);
            }

            // StarsInMovies association (check for duplicates)
            String simKey = currentFilmId + ":" + star.id;
            if (seenStarsInMovies.contains(simKey)) {
                duplicateCount++;
                logInconsistency("[Inconsistency Report] Element: <actor>, Value: [" + formattedActor + "] -> Duplicate entry skipped.");
                return;
            }

            seenStarsInMovies.add(simKey);
            StarsInMovies sim = new StarsInMovies(star.id, currentFilmId, formattedActor, currentTitle);
            starsInMoviesList.add(sim);
        }
    }

    public static void main(String[] args) throws ParserConfigurationException, IOException, SAXException, SQLException {
        ParseCastsXML parseCastsXML = new ParseCastsXML();
        parseCastsXML.runExample();
    }
}