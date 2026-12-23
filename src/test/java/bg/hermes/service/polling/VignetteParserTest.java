package bg.hermes.service.polling;

import bg.hermes.service.polling.VignettePollingClient.VignetteResult;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/** Pins how the answer of the vignette service is read. The bodies are hand-made from what the parser looks for. */
class VignetteParserTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 9, 12, 0);

    private VignetteResult parse(String body) {
        return VignetteParser.parse(body, NOW);
    }

    private static final VignetteResult NOT_VALID = new VignetteResult(false, null, false, null);

    @Test
    void nothingToReadMeansTryTheOtherEndpoint() {
        assertThat(parse(null)).isNull();
        assertThat(parse("   ")).isNull();
    }

    @Test
    void okFalseMeansNoVignette() {
        assertThat(parse("{\"ok\": false, \"message\": \"not found\"}")).isEqualTo(NOT_VALID);
    }

    @Test
    void anActiveVignetteTakesTheLatestIsoDateOfTheBody() {
        VignetteResult result = parse("""
                {"ok": true, "vignette": {"status": "ACTIVE", "validityStartDateFormated": "2999-01-01T00:00:00",
                 "validityEndDateFormated": "2999-12-31T23:59:59"}}""");

        assertThat(result).isEqualTo(new VignetteResult(true, LocalDateTime.of(2999, 12, 31, 23, 59, 59), false, null));
    }

    @Test
    void aDateOnlyIsValidUntilTheEndOfThatDay() {
        assertThat(parse("{\"status\": \"ACTIVE\", \"validTo\": \"2999-06-30\"}").expiryDate())
                .isEqualTo(LocalDateTime.of(2999, 6, 30, 23, 59, 59));
    }

    @Test
    void theDayMonthYearFormatIsReadToo() {
        assertThat(parse("{\"status\": \"Активна\", \"validTo\": \"30.06.2999 12:30\"}").expiryDate())
                .isEqualTo(LocalDateTime.of(2999, 6, 30, 12, 30));
        assertThat(parse("{\"status\": \"paid\", \"validTo\": \"30.06.2999\"}").expiryDate())
                .isEqualTo(LocalDateTime.of(2999, 6, 30, 23, 59, 59));
    }

    @Test
    void aSpaceInsteadOfTInTheIsoTimeIsAccepted() {
        assertThat(parse("{\"status\": \"ACTIVE\", \"validTo\": \"2999-06-30 08:15:00\"}").expiryDate())
                .isEqualTo(LocalDateTime.of(2999, 6, 30, 8, 15));
    }

    @Test
    void aFutureDateWithoutAnActiveMarkerIsStillValid() {
        assertThat(parse("{\"validTo\": \"2999-06-30\"}").valid()).isTrue();
    }

    @Test
    void aPastDateWithoutAnActiveMarkerIsNotValid() {
        assertThat(parse("{\"validTo\": \"2001-06-30\"}")).isEqualTo(NOT_VALID);
    }

    @Test
    void anActiveMarkerWithoutAnyDateIsNotValid() {
        assertThat(parse("{\"status\": \"ACTIVE\"}")).isEqualTo(NOT_VALID);
    }

    @Test
    void anUnrecognisedBodyIsNotValidAndNotAnError() {
        assertThat(parse("<html>Service unavailable</html>")).isEqualTo(NOT_VALID);
    }
}
