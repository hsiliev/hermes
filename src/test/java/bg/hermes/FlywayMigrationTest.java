package bg.hermes;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies that Flyway migrations execute successfully on application startup.
 * Uses an in-memory H2 database with Flyway enabled and baseline-on-migrate to
 * simulate a fresh install.
 */
@SpringBootTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=true",
        "spring.flyway.baseline-on-migrate=true",
        "spring.flyway.baseline-version=0",
        "spring.flyway.repair-on-migrate=true",
        "spring.jpa.hibernate.ddl-auto=none"
})
class FlywayMigrationTest {

    @Autowired
    private Flyway flyway;

    @Autowired
    private DataSource dataSource;

    @Test
    void migrationsAreAppliedSuccessfully() {
        MigrationInfo[] applied = flyway.info().applied();
        assertThat(applied)
                .as("At least one Flyway migration must have been applied")
                .isNotEmpty();

        List<String> failedVersions = Arrays.stream(applied)
                .filter(m -> m.getState() == MigrationState.FAILED)
                .map(m -> m.getVersion() == null ? m.getDescription() : m.getVersion().getVersion())
                .toList();
        assertThat(failedVersions)
                .as("No migrations should be in FAILED state: " + failedVersions)
                .isEmpty();
    }

    @Test
    void v1MigrationCreatesAllTables() throws Exception {
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {

            for (String table : List.of("USERS", "CARS", "CAR_STATUSES", "PASSWORD_RESET_TOKENS")) {
                ResultSet rs = stmt.executeQuery(
                        "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES " +
                        "WHERE TABLE_NAME = '" + table + "' AND TABLE_SCHEMA = 'PUBLIC'");
                rs.next();
                assertThat(rs.getInt(1))
                        .as("Table %s should exist after V1 migration", table)
                        .isEqualTo(1);
            }
        }
    }

    @Test
    void v3MigrationAddsNotifiedInvalidColumns() throws Exception {
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {

            for (String column : List.of(
                    "INSURANCE_NOTIFIED_INVALID",
                    "INSPECTION_NOTIFIED_INVALID",
                    "VIGNETTE_NOTIFIED_INVALID",
                    "OBLIGATIONS_NOTIFIED_INVALID")) {

                ResultSet rs = stmt.executeQuery(
                        "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS " +
                        "WHERE TABLE_NAME = 'CAR_STATUSES' AND COLUMN_NAME = '" + column + "'");
                rs.next();
                assertThat(rs.getInt(1))
                        .as("Column %s should exist in CAR_STATUSES after V3 migration", column)
                        .isEqualTo(1);
            }
        }
    }

    @Test
    void v4MigrationStoresExpiryAsTimestamp() throws Exception {
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {

            for (String column : List.of(
                    "INSURANCE_EXPIRY_DATE",
                    "INSPECTION_EXPIRY_DATE",
                    "VIGNETTE_EXPIRY_DATE")) {

                ResultSet rs = stmt.executeQuery(
                        "SELECT DATA_TYPE FROM INFORMATION_SCHEMA.COLUMNS " +
                        "WHERE TABLE_NAME = 'CAR_STATUSES' AND COLUMN_NAME = '" + column + "'");
                assertThat(rs.next()).as("Column %s should exist", column).isTrue();
                assertThat(rs.getString(1))
                        .as("Column %s should be a TIMESTAMP after V4 migration", column)
                        .isEqualTo("TIMESTAMP");
            }
        }
    }
}
