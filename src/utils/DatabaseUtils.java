package utils;

public final class DatabaseUtils {
    public static final String DB_URL = System.getenv("FABFLIX_MONGODB_URL");
    public static final String DB_USER = System.getenv("FABFLIX_MONGODB_USER");
    public static final String DB_PASSWORD = System.getenv("FABFLIX_MONGODB_PASSWORD");
    public static final String DB_NAME = System.getenv("FABFLIX_MONGODB_NAME");
}
