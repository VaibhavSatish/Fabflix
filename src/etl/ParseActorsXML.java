package etl;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;

import etl.schemas.Stars;
import org.xml.sax.Attributes;
import org.xml.sax.SAXException;

import org.xml.sax.helpers.DefaultHandler;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import java.sql.*;

public class ParseActorsXML extends DefaultHandler {

    public List<Stars> starList;
    public final String path = "raw_data/stanford-movies/actors63.xml";
    public String starId;
    public int starNo = 1;
    // <stagename> -> name, <dob> -> birth_year
    private String tempVal;
    private Stars tempStar;
    private String tempLastName;
    private StringBuilder tempName;
    private String url = System.getenv("FABFLIX_DB_URL");
    private String user = System.getenv("FABFLIX_DB_USER");
    private String password = System.getenv("FABFLIX_DB_PASSWORD");


    public Integer getHighestStarId(String query) throws SQLException {
        try (Connection conn = DriverManager.getConnection(url,user,password);) {
            try (PreparedStatement queryStatement = conn.prepareStatement(query);
                 ResultSet rs = queryStatement.executeQuery()) {
                if (rs == null) {
                    return null;
                }
                rs.next();
                return rs.getInt("max_num");
            }
            catch (Exception e) {
                throw e;
            }
        }
        catch (Exception e) {
            System.out.println(e.getMessage());
            throw e;
        }

    }


    public void initStarId() throws SQLException {
        String nextIdSql = """
                SELECT IFNULL(MAX(CAST(SUBSTRING(id, 3) AS UNSIGNED)), 0) AS max_num
                FROM stars
                WHERE id REGEXP '^nm[0-9]+$'
                """;
        Integer highestStarId = this.getHighestStarId(nextIdSql);
        if (highestStarId == null) {
            starId = "nm0000001";
            starNo = 1;
        }
        else {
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
        // Create a factory that creates new SAX parers
        SAXParserFactory saxParserFactory = SAXParserFactory.newInstance();
        // Build a new parser from the factory
        SAXParser saxParser = saxParserFactory.newSAXParser();
        // Parses the file using the overridden methods below
        saxParser.parse(path, this);
    }

    private void printData() {
        System.out.println("No of Stars '" + starList.size() + "'.");
        starList.forEach(System.out::println);
    }

    // Called once at the beginning of parsing a new document
    @Override
    public void startDocument() {
        starList = new ArrayList<>();
    }

    // Overrides the method that is called whenever the parser encounters the starting tag of an XML element
    @Override
    public void startElement(String uri, String localName, String qName, Attributes attributes) {
        // Reset the temporary value we are storing
        tempVal = "";
        if (qName.equalsIgnoreCase("actor")) {
            // We encountered a new Employee tag and create a new instance of employee
            tempStar = new Stars();
            tempName = new StringBuilder();
        }
    }

    // Overrides the method that is called whenever the parser encounters the characters in between XML start and
    // end elements
    @Override
    public void characters(char[] ch, int start, int length) {
        tempVal = new String(ch, start, length);
    }

    // Overrides the method that is called whenever the parser encounters the ending tag of an XML element
    @Override
    public void endElement(String uri, String localName, String qName) {
        if (qName.equalsIgnoreCase("actor")) {
            // set id based on db
            tempStar.setId(starId);
            incrementStarId();
            if (tempStar.validSchema()) {
                starList.add(tempStar);
            }

        } else if (qName.equalsIgnoreCase("firstname") || qName.equalsIgnoreCase("givenname")) {
            if (tempVal.trim().isEmpty()) {
                return;
            }
            tempName.append(tempVal.trim());
            tempName.append(tempLastName);
            tempStar.setName(tempName.toString());

        } else if (qName.equalsIgnoreCase("dob")) {
            if (tempVal.trim().isEmpty() || !Helpers.isNumeric(tempVal)) {
                tempStar.setBirthYear(null);
            }
            else {
                tempStar.setBirthYear(Integer.parseInt(tempVal));
            }

        } else if (qName.equalsIgnoreCase("familyname")) {
            if (tempVal.trim().isEmpty()) {
                return;
            }
            tempLastName = tempVal.trim();
        }
    }

    public static void main(String[] args) throws ParserConfigurationException, IOException, SAXException, SQLException {
        etl.ParseActorsXML parseActorsXML = new ParseActorsXML();
        parseActorsXML.runExample();
    }
}