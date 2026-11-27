package utils;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Thread-safe per-request timing utility for recording servlet execution time (Ts)
 * and database execution time (Tj) in nanoseconds.
 */
public final class TimingLogger {
    private static final ThreadLocal<Long> DB_TIME_NS = ThreadLocal.withInitial(() -> 0L);
    private static final Object FILE_LOCK = new Object();
    private static final Path LOG_PATH = resolveLogPath();

    private TimingLogger() {}

    private static Path resolveLogPath() {
        String envPath = System.getenv("FABFLIX_TIMING_LOG");
        if (envPath != null && !envPath.trim().isEmpty()) {
            return Paths.get(envPath.trim());
        }
        String catalinaBase = System.getProperty("catalina.base");
        if (catalinaBase != null && !catalinaBase.trim().isEmpty()) {
            return Paths.get(catalinaBase.trim(), "logs", "timing.txt");
        }
        return Paths.get(System.getProperty("java.io.tmpdir"), "fabflix_timing.txt");
    }

    /**
     * Resets the accumulated database time for the current request thread.
     */
    public static void reset() {
        DB_TIME_NS.set(0L);
    }

    /**
     * Adds elapsed database execution time (in nanoseconds) for the current request thread.
     */
    public static void addDbTime(long elapsedNs) {
        if (elapsedNs > 0) {
            DB_TIME_NS.set(DB_TIME_NS.get() + elapsedNs);
        }
    }

    /**
     * Returns the accumulated database time (in nanoseconds) for the current request thread.
     */
    public static long getDbTime() {
        return DB_TIME_NS.get();
    }

    /**
     * Clears the ThreadLocal value for the current request thread.
     */
    public static void clear() {
        DB_TIME_NS.remove();
    }

    /**
     * Appends a single "Ts,Tj" row (in nanoseconds) to the timing log file and clears ThreadLocal state.
     */
    public static void log(long tsNs, long tjNs) {
        try {
            synchronized (FILE_LOCK) {
                Path parent = LOG_PATH.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                try (BufferedWriter writer = new BufferedWriter(new FileWriter(LOG_PATH.toFile(), true))) {
                    writer.write(tsNs + "," + tjNs);
                    writer.newLine();
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        } finally {
            DB_TIME_NS.remove();
        }
    }

    public static Path getLogPath() {
        return LOG_PATH;
    }
}
