package bg.hermes.service.polling;

import bg.hermes.service.polling.ObligationsPollingClient.ApiResponse;
import bg.hermes.service.polling.ObligationsPollingClient.ObligationsData;
import bg.hermes.service.polling.ObligationsPollingClient.ObligationsResult;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Pins how the answer of the obligations service is read (a hand-made answer: the real one belongs to an EGN). */
class ObligationsParserTest {

    private ObligationsResult parse(ApiResponse api) {
        return ObligationsParser.parse(api, "CB0001TT");
    }

    private static final ObligationsResult NONE = new ObligationsResult(false, null, false, null);

    @Test
    void anEmptyAnswerMeansNoObligations() {
        assertThat(parse(null)).isEqualTo(NONE);
        assertThat(parse(new ApiResponse(null))).isEqualTo(NONE);
        assertThat(parse(new ApiResponse(List.of()))).isEqualTo(NONE);
    }

    @Test
    void groupsWithoutObligationsMeanNone() {
        assertThat(parse(new ApiResponse(List.of(new ObligationsData(1, true, false, List.of()),
                new ObligationsData(2, false, false, null))))).isEqualTo(NONE);
    }

    @Test
    void aReadingErrorAloneIsNotAnObligation() {
        assertThat(parse(new ApiResponse(List.of(new ObligationsData(1, false, true, null))))).isEqualTo(NONE);
    }

    @Test
    void obligationsAreCountedOverAllGroupsAndDescribed() {
        ApiResponse api = new ApiResponse(List.of(new ObligationsData(1, false, false, List.of("a", "b")),
                new ObligationsData(2, false, false, List.of("c"))));

        ObligationsResult result = parse(api);

        assertThat(result.hasObligations()).isTrue();
        assertThat(result.error()).isFalse();
        assertThat(result.description()).isEqualTo("Намерени задължения: 3: " + api.obligationsData());
    }
}
