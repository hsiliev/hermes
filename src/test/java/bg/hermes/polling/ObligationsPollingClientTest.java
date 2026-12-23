package bg.hermes.polling;

import bg.hermes.service.polling.ObligationsPollingClient;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

class ObligationsPollingClientTest {

    @Test
    void check_returnsError_whenRequiredParamsMissing() {
        // Arrange: create client with a dummy RestClient.Builder (won't be used since validation fails first)
        ObligationsPollingClient client = new ObligationsPollingClient(RestClient.builder());

        // Act: pass null EGN to trigger validation and exception path inside check()
        ObligationsPollingClient.ObligationsResult result = client.check(null, "CA1234AB");

        // Assert
        assertThat(result.error()).isTrue();
        assertThat(result.errorMessage()).isNotNull();
    }
}
