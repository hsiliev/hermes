package bg.hermes.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseCompactorTest {

    @TempDir
    Path dir;

    @Test
    void compact_givesBackTheSpaceOfDeletedRowsAndKeepsTheRest() throws Exception {
        String url = "jdbc:h2:file:" + dir.resolve("hermes");
        // DB_CLOSE_DELAY=-1 keeps the database open, so H2 does not compact it on close (as in the real application)
        Connection open = DriverManager.getConnection(url + ";DB_CLOSE_DELAY=-1", "sa", "");
        open.createStatement().execute("CREATE TABLE junk(id INT PRIMARY KEY, text VARCHAR)");
        open.createStatement().execute("CREATE TABLE keep(id INT PRIMARY KEY)");
        open.createStatement().execute("INSERT INTO keep VALUES (1)");
        open.createStatement().execute("INSERT INTO junk SELECT x, RANDOM_UUID() || RANDOM_UUID() FROM SYSTEM_RANGE(1, 100000)");
        open.createStatement().execute("DELETE FROM junk WHERE MOD(id, 500) <> 0");
        Path file = dir.resolve("hermes.mv.db");
        long bloated = Files.size(file);

        DatabaseCompactor.compact(url, "sa", "");

        assertTrue(Files.size(file) < bloated / 2, "compacted: " + Files.size(file) + " of " + bloated + " bytes");
        try (Connection c = DriverManager.getConnection(url, "sa", "")) {
            ResultSet rs = c.createStatement().executeQuery("SELECT COUNT(*) FROM keep");
            rs.next();
            assertEquals(1, rs.getInt(1));
        }
    }

    @Test
    void compact_ignoresNonFileUrlsAndMissingFiles() {
        DatabaseCompactor.compact("jdbc:h2:mem:testdb", "sa", "");
        DatabaseCompactor.compact("jdbc:h2:file:" + dir.resolve("missing"), "sa", "");
        assertTrue(Files.notExists(dir.resolve("missing.mv.db")), "must not create a database that does not exist");
    }
}
