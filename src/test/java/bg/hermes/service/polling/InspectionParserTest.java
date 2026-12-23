package bg.hermes.service.polling;

import bg.hermes.service.polling.InspectionPollingClient.InspectionResult;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/** Pins how the answer of the technical inspection service is read. The bodies are hand-made from what the parser looks for. */
class InspectionParserTest {

    private InspectionResult parse(String body) {
        return InspectionParser.parse(body);
    }

    @Test
    void nothingToReadMeansRetry() {
        assertThat(parse(null)).isNull();
        assertThat(parse("  ")).isNull();
    }

    @Test
    void aBodyWithoutTheValidityFlagMeansTheCaptchaFailedSoRetry() {
        assertThat(parse("<html>wrong code</html>")).isNull();
        assertThat(parse("{\"nextInspectionDate\":\"01.03.2027\"}")).isNull();
    }

    @Test
    void validUntilTheEndOfTheDayBeforeTheNextInspectionDate() {
        assertThat(parse("{\"isValid\":true,\"nextInspectionDate\":\"01.03.2027\"}"))
                .isEqualTo(new InspectionResult(true, LocalDateTime.of(2027, 2, 28, 23, 59, 59), false, null));
    }

    @Test
    void notValidKeepsTheDateWhenThereIsOne() {
        assertThat(parse("{\"isValid\": false, \"nextInspectionDate\": \"15.06.2025\"}"))
                .isEqualTo(new InspectionResult(false, LocalDateTime.of(2025, 6, 14, 23, 59, 59), false, null));
    }

    @Test
    void notValidWithoutADateHasNoExpiry() {
        assertThat(parse("{\"isValid\":false}")).isEqualTo(new InspectionResult(false, null, false, null));
    }

    @Test
    void theFlagIsReadWhateverItsCase() {
        assertThat(parse("{\"ISVALID\":TRUE}").valid()).isTrue();
    }
}
