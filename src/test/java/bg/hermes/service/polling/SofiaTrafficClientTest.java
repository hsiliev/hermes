package bg.hermes.service.polling;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SofiaTrafficClientTest {

    private MockRestServiceServer server;
    private SofiaTrafficClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new SofiaTrafficClient(builder, "https://pay.example", "https://www.example/bg/parking");
    }

    @Test
    void fines_asksWithThePlateAndTheEgn_and204MeansNone() {
        server.expect(requestTo("https://pay.example/parking/fines/?regNum=CB1234AB&identNum=9002020023"))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        assertThat(client.fines("CB1234AB", "9002020023").present()).isFalse();
        server.verify();
    }

    @Test
    void fines_readsTheFinesTheServiceReturns() {
        server.expect(requestTo("https://pay.example/parking/fines/?regNum=CB1234AB&identNum=9002020023"))
                .andRespond(withSuccess("[{\"fish\":\"1\",\"dtMateus\":\"2026-12-01\",\"sum\":\"50\"}]", MediaType.APPLICATION_JSON));

        assertThat(client.fines("CB1234AB", "9002020023").present()).isTrue();
    }

    @Test
    void fines_withoutAnEgnIsAnErrorAndAsksNothing() {
        assertThat(client.fines("CB1234AB", null).error()).isTrue();
        server.verify();
    }

    @Test
    void clampAndTowing_askWithTheOnlyPlate() {
        server.expect(requestTo("https://www.example/bg/parking/clamp/CB1234AB"))
                .andRespond(withSuccess("{\"status\":\"NOT_FOUND\",\"disablePayBtn\":true}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://www.example/bg/parking/towing/CB1234AB"))
                .andRespond(withSuccess("{\"datetimeChecked\":\"2026-12-09 23:48:10\"}", MediaType.APPLICATION_JSON));

        assertThat(client.clamp("CB1234AB").present()).isFalse();
        assertThat(client.towing("CB1234AB").present()).isFalse();
        server.verify();
    }

    @Test
    void aServerErrorIsAFailedCheckNotAnAllClear() {
        server.expect(requestTo("https://www.example/bg/parking/clamp/CB1234AB")).andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        assertThat(client.clamp("CB1234AB").error()).isTrue();
    }

    @Test
    void anErrorNeverQuotesTheEgn() {
        server.expect(requestTo("https://pay.example/parking/fines/?regNum=CB1234AB&identNum=9002020023"))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        PresenceResult r = client.fines("CB1234AB", "9002020023");

        assertThat(r.error()).isTrue();
        assertThat(r.errorMessage()).doesNotContain("9002020023");
    }
}
