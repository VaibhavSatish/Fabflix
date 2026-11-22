package mysql2mongodb;

import com.mongodb.client.MongoCollection;
import org.bson.Document;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Shared configuration and helpers used by every Migrate* class.
 *
 * <p>Connection details are read from environment variables:
 * <ul>
 *   <li>{@code FABFLIX_DB_URL}      – JDBC URL (default: jdbc:mysql://localhost:3306/moviedb)</li>
 *   <li>{@code FABFLIX_DB_USER}     – MySQL username</li>
 *   <li>{@code FABFLIX_DB_PASSWORD} – MySQL password</li>
 *   <li>{@code MONGODB_URI}         – MongoDB connection URI (default: mongodb://localhost:27017)</li>
 *   <li>{@code MONGODB_DB}          – MongoDB database name  (default: moviedb)</li>
 * </ul>
 */
public final class MigrationUtils {

    private MigrationUtils() {}

    public static final String MYSQL_URL      = getEnv("FABFLIX_DB_URL", "jdbc:mysql://localhost:3306/moviedb");
    public static final String MYSQL_USER     = getEnv("FABFLIX_DB_USER", "");
    public static final String MYSQL_PASSWORD = getEnv("FABFLIX_DB_PASSWORD", "");
    public static final String MONGO_URI      = getEnv("FABFLIX_MONGODB_URL", "mongodb://localhost:27017");
    public static final String MONGO_DB       = getEnv("FABFLIX_MONGODB_NAME", "moviedb");

    /** Number of documents sent to MongoDB per insertMany call. */
    public static final int BATCH_SIZE = 500;

    public static Connection getMysqlConnection() throws SQLException {
        try { Class.forName("com.mysql.cj.jdbc.Driver"); }
        catch (ClassNotFoundException ignored) {}
        return DriverManager.getConnection(MYSQL_URL, MYSQL_USER, MYSQL_PASSWORD);
    }

    public static String getEnv(String key, String defaultValue) {
        String value = System.getenv(key);
        return (value != null && !value.trim().isEmpty()) ? value : defaultValue;
    }

    /**
     * Inserts the batch (if non-empty), clears it, and returns how many documents were inserted.
     */
    public static int insertBatch(MongoCollection<Document> collection, List<Document> batch) {
        if (batch.isEmpty()) return 0;
        int count = batch.size();
        collection.insertMany(batch);
        batch.clear();
        return count;
    }

    /**
     * Converts a MySQL DATE to a java.util.Date at midnight UTC, so the stored
     * BSON date shows the same calendar day regardless of the JVM's time zone.
     * Returns null for a null input.
     */
    public static Date convertMySQLDatetoUtcDate(java.sql.Date sqlDate) {
        if (sqlDate == null) return null;
        return Date.from(sqlDate.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant());
    }

    /** Splits a MySQL GROUP_CONCAT result into a trimmed List, handling nulls. */
    public static List<String> splitCsv(String csv) {
        List<String> result = new ArrayList<>();
        if (csv == null || csv.isEmpty()) return result;
        for (String part : csv.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) result.add(trimmed);
        }
        return result;
    }
}