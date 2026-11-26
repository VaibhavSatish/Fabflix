package utils;

public final class DatabaseUtils {
    public static final String DB_URL = getEnv("FABFLIX_MONGODB_URI", "mongodb://localhost:27017");
    public static final String DB_USER = getEnv("FABFLIX_MONGODB_USER", "");
    public static final String DB_PASSWORD = getEnv("FABFLIX_MONGODB_PASSWORD", "");
    public static final String DB_NAME = getEnv("FABFLIX_MONGODB_NAME", "moviedb");

    private static String getEnv(String key, String defaultValue) {
        String value = System.getenv(key);
        return (value != null && !value.trim().isEmpty()) ? value : defaultValue;
    }
}
