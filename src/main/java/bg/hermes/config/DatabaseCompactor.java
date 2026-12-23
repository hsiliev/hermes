package bg.hermes.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Locale;

/**
 * H2 never gives back the space of deleted rows, so an existing file database is compacted at start,
 * before anything else (Hibernate, Flyway) opens it. A failure only costs the space, not the start.
 * Registered in {@code HermesApplication.main}: it runs before the application context exists.
 */
public class DatabaseCompactor implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

    private static final Logger log = LoggerFactory.getLogger(DatabaseCompactor.class);
    private static final String FILE_URL_PREFIX = "jdbc:h2:file:";
    private static final double BYTES_PER_MB = 1_048_576.0;

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
        var env = event.getEnvironment();
        compact(env.getProperty("spring.datasource.url", ""),
                env.getProperty("spring.datasource.username", ""),
                env.getProperty("spring.datasource.password", ""));
    }

    static void compact(String url, String user, String password) {
        if (!url.startsWith(FILE_URL_PREFIX)) {
            return;
        }
        String path = url.substring(FILE_URL_PREFIX.length()).split(";", 2)[0];
        File file = new File(path + ".mv.db");
        if (!file.exists()) {
            return;
        }
        long before = file.length();
        try (Connection c = DriverManager.getConnection(FILE_URL_PREFIX + path, user, password)) {
            c.createStatement().execute("SHUTDOWN COMPACT");
            log.info("Database compacted: {} -> {}", megabytes(before), megabytes(file.length()));
        } catch (Exception e) {
            log.warn("Compacting the database failed: {}", e.getClass().getSimpleName());
        }
    }

    private static String megabytes(long bytes) {
        return String.format(Locale.ROOT, "%.1f MB", bytes / BYTES_PER_MB);
    }
}
