package bg.hermes.service.polling;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/** A local copy of the site: a challenge to solve, then the form. */
class InsurancePollingClientTest {

    private HttpServer server;
    private final AtomicReference<String> form = new AtomicReference<>();
    private String algorithm = "SHA-256";
    private int solution = 7;

    @BeforeEach
    void startSite() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String body;
            if (exchange.getRequestMethod().equals("GET")) {
                body = """
                        {"algorithm":"%s","challenge":"%s","maxNumber":10,"salt":"s","signature":"g"}"""
                        .formatted(algorithm, sha256("s" + solution));
            } else {
                form.set(URLDecoder.decode(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8),
                        StandardCharsets.UTF_8));
                body = "<div id=\"printresult\">няма валидна застраховка</div>";
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopSite() {
        server.stop(0);
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private InsurancePollingClient client() {
        return new InsurancePollingClient(RestClient.builder(), new ObjectMapper(),
                "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @Test
    void asksForThePolicyAtTheGivenMoment() {
        var result = client().checkAt("CB0001TT", LocalDateTime.of(2027, 1, 6, 0, 0));

        assertThat(result.error()).isFalse();
        assertThat(form.get()).contains("dkn=CB0001TT", "date=06/01/2027", "datepickertime=00:00", "altcha=");
    }

    @Test
    void anUnsolvableChallengeIsAnErrorAndNothingIsAsked() {
        solution = 11;
        assertThat(client().check("CB0001TT").error()).isTrue();

        algorithm = "SHA-512";
        assertThat(client().check("CB0001TT").error()).isTrue();

        assertThat(form.get()).isNull();
    }
}
