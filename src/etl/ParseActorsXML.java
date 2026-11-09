package etl;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;

import etl.schemas.Stars;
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
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import java.sql.*;

public class ParseActorsXML extends DefaultHandler {

    public List<Stars> starList;
    public final String path = "raw_data/stanford-movies/actors63.xml";
    public final String reportPath = "raw_data/actor_inconsistencies.txt";
    public String starId;
    public int starNo = 1;

    // Tracking counters for the inconsistency report
    private int totalRecordsParsed = 0;
    private int emptyOrMissingSkipped = 0;
    private int placeholderSkipped = 0;
    private int duplicatesSkipped = 0;
    private Set<String> seenActorNames = new HashSet<>();

    private StringBuilder tempVal = new StringBuilder();
    private Stars tempStar;
    private PrintWriter reportWriter;
    private String url = Helpers.getURL();
    private String user = Helpers.getUser();
    private String password = Helpers.getPassword();

    public Integer getHighestStarId(String query) throws SQLException {
        if (url == null || user == null || password == null) {
            return null;
        }
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException ignored) {}
        try (Connection conn = DriverManager.getConnection(url, user, password)) {
            try (PreparedStatement queryStatement = conn.prepareStatement(query);
                 ResultSet rs = queryStatement.executeQuery()) {
                if (rs == null || !rs.next()) {
                    return null;
                }
                return rs.getInt("max_num");
            } catch (Exception e) {
                throw e;
            }
        } catch (Exception e) {
            System.out.println("Database query note (using fallback ID): " + e.getMessage());
            return null;
        }
    }

    public void initStarId() throws SQLException {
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
            StringBuilder builder = new StringBuilder();
            builder.append("nm");
            builder.append(String.format("%07d", starNo));
            starId = builder.toString();
        }
    }

    public void incrementStarId() {
        this.starNo++;
        this.starId = "nm" + (String.format("%07d", this.starNo));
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
            reportWriter.println("  Total records parsed: " + totalRecordsParsed);
            reportWriter.println("  Empty/missing actor entries skipped: " + emptyOrMissingSkipped);
            reportWriter.println("  Placeholder actor entries (sa, none, etc.) skipped: " + placeholderSkipped);
            reportWriter.println("  Duplicate actor entries skipped: " + duplicatesSkipped);
            reportWriter.println("  Successfully loaded valid stars: " + starList.size());
            reportWriter.close();
        }

        // Clean console summary output
        System.out.println("Parsing complete. Detailed inconsistency log written to " + reportPath);
        System.out.println("Inconsistencies summary:");
        System.out.println("  Total records parsed: " + totalRecordsParsed);
        System.out.println("  Empty/missing actor entries skipped: " + emptyOrMissingSkipped);
        System.out.println("  Placeholder actor entries (sa, none, etc.) skipped: " + placeholderSkipped);
        System.out.println("  Duplicate actor entries skipped: " + duplicatesSkipped);
        System.out.println("  Successfully loaded valid stars: " + starList.size());
    }

    @Override
    public void startDocument() {
        starList = new ArrayList<>();
        seenActorNames.clear();
        totalRecordsParsed = 0;
        emptyOrMissingSkipped = 0;
        placeholderSkipped = 0;
        duplicatesSkipped = 0;

        try {
            File reportFile = new File(reportPath);
            reportWriter = new PrintWriter(new BufferedWriter(new FileWriter(reportFile, StandardCharsets.UTF_8)));
            reportWriter.println("=== Actor XML Parsing Inconsistency Report ===");
        } catch (IOException e) {
            System.err.println("Could not open inconsistency report file: " + e.getMessage());
            reportWriter = null;
        }
    }

    @Override
    public void startElement(String uri, String localName, String qName, Attributes attributes) {
        tempVal.setLength(0);
        if (qName.equalsIgnoreCase("actor")) {
            tempStar = new Stars();
        }
    }

    @Override
    public void characters(char[] ch, int start, int length) {
        tempVal.append(ch, start, length);
    }

    @Override
    public void endElement(String uri, String localName, String qName) {
        String value = tempVal.toString().trim();

        try {
            if (qName.equalsIgnoreCase("actor")) {
                totalRecordsParsed++;

                String name = tempStar.getName();

                // Check for empty or missing name/entries
                if (name == null || name.isEmpty()) {
                    emptyOrMissingSkipped++;
                    logInconsistency("[Inconsistency Report] Element: <actor>, Value: [Missing/Empty Name] -> Skipped.");
                    return;
                }

                // Check for placeholder entries (e.g., "sa", "none", "n/a", etc.)
                String lowerName = name.toLowerCase();
                if (lowerName.equals("sa") || lowerName.equals("none") || lowerName.equals("n/a") || lowerName.equals("unknown")) {
                    placeholderSkipped++;
                    logInconsistency("[Inconsistency Report] Element: <actor>, Value: [" + name + "] -> Placeholder skipped.");
                    return;
                }

                // Check for duplicates
                if (!seenActorNames.add(lowerName)) {
                    duplicatesSkipped++;
                    logInconsistency("[Inconsistency Report] Element: <actor>, Value: [" + name + "] -> Duplicate entry skipped.");
                    return;
                }

                // Set ID and validate schema
                tempStar.setId(starId);
                if (tempStar.validSchema()) {
                    starList.add(tempStar);
                    incrementStarId();
                } else {
                    emptyOrMissingSkipped++;
                    logInconsistency("[Inconsistency Report] Element: <actor>, Value: [" + name + "] -> Failed schema validation.");
                    incrementStarId();
                }

            } else if (qName.equalsIgnoreCase("stagename")) {
                tempStar.setName(Helpers.formatName(value));
            } else if (qName.equalsIgnoreCase("dob")) {
                if (value.isEmpty() || !Helpers.isNumeric(value)) {
                    tempStar.setBirthYear(null);
                } else {
                    tempStar.setBirthYear(Integer.parseInt(value));
                }
            }
        } catch (Exception e) {
            logInconsistency("[Error Handled] Exception processing element <" + qName + "> with value '" + value + "': " + e.getMessage());
        }
    }

    public static void main(String[] args) {
        try {
            ParseActorsXML parseActorsXML = new ParseActorsXML();
            parseActorsXML.runExample();
        } catch (Exception e) {
            System.err.println("Fatal parser error: " + e.getMessage());
            e.printStackTrace();
        }
    }
}