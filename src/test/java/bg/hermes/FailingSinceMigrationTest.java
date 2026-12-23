package bg.hermes;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/** V6 runs once on the production file, so prove it on data shaped like production before it gets there. */
class FailingSinceMigrationTest {

    private static final String URL = "jdbc:h2:mem:failing_since;DB_CLOSE_DELAY=-1";

    @Test
    void failingChecksGetAStreakStartAndWorkingOnesDoNot() throws Exception {
        Flyway.configure().dataSource(URL, "sa", "").locations("classpath:db/migration")
                .baselineOnMigrate(true).baselineVersion("0").target("5").load().migrate();
        try (Connection c = DriverManager.getConnection(URL, "sa", ""); Statement st = c.createStatement()) {
            st.execute("INSERT INTO users(username, egn, email, password) VALUES ('u', '8001010000', 'u@example.com', 'x')");
            st.execute("INSERT INTO cars(registration_number, user_id) SELECT 'CB0001TT', id FROM users");
            // insurance failed 6 times in a row, inspection works, vignette failed once; last checked 2026-12-09 08:00
            st.execute("INSERT INTO car_statuses(car_id, last_checked, insurance_failure_count, inspection_failure_count, "
                    + "vignette_failure_count, obligations_failure_count) "
                    + "SELECT id, TIMESTAMP '2026-12-09 08:00:00', 6, 0, 1, 0 FROM cars");
        }

        Flyway.configure().dataSource(URL, "sa", "").locations("classpath:db/migration")
                .baselineOnMigrate(true).baselineVersion("0").load().migrate();

        try (Connection c = DriverManager.getConnection(URL, "sa", ""); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT insurance_failing_since, inspection_failing_since, "
                     + "vignette_failing_since, obligations_failing_since FROM car_statuses")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getObject(1, LocalDateTime.class)).isEqualTo(LocalDateTime.of(2026, 12, 4, 8, 0));
            assertThat(rs.getObject(2, LocalDateTime.class)).isNull();
            assertThat(rs.getObject(3, LocalDateTime.class)).isEqualTo(LocalDateTime.of(2026, 12, 9, 8, 0));
            assertThat(rs.getObject(4, LocalDateTime.class)).isNull();
        }
    }
}
