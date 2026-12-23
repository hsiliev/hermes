package bg.hermes.service.polling;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

@Component
public class ObligationsPollingClient {

    private static final Logger log = LoggerFactory.getLogger(ObligationsPollingClient.class);
    private static final String BASE_URL = "https://e-uslugi.mvr.bg";
    private static final String API_PATH = "/api/Obligations/AND";

    private final RestClient restClient;

    public ObligationsPollingClient(RestClient.Builder restClientBuilder) {
        this.restClient = restClientBuilder
                .baseUrl(BASE_URL)
                .requestFactory(createCookieAwareRequestFactory())
                .build();
    }

    private static JdkClientHttpRequestFactory createCookieAwareRequestFactory() {
        CookieManager cookieManager = new CookieManager();
        cookieManager.setCookiePolicy(CookiePolicy.ACCEPT_ALL);
        HttpClient httpClient = HttpClient.newBuilder()
                .cookieHandler(cookieManager)
                .build();
        return new JdkClientHttpRequestFactory(httpClient);
    }

    /**
     * Проверка за задължения по ЕГН и Регистрационен номер на МПС.
     * Имплементацията използва директния JSON API:
     * GET /api/Obligations/AND?obligatedPersonType=1&additinalDataForObligatedPersonType=3&mode=1&obligedPersonIdent={EGN}&foreignVehicleNumber={REG}
     */
    public ObligationsResult check(String egn, String registrationNumber) {
        try {
            Objects.requireNonNull(egn, "egn");
            Objects.requireNonNull(registrationNumber, "registrationNumber");

            log.info("Checking obligations for EGN={}, regNumber={}", maskEgn(egn), registrationNumber);
            ApiResponse apiResponse = restClient.get()
                    .uri(builder -> builder
                            .path(API_PATH)
                            .queryParam("obligatedPersonType", "1")
                            .queryParam("additinalDataForObligatedPersonType", "3")
                            .queryParam("mode", "1")
                            .queryParam("obligedPersonIdent", egn)
                            .queryParam("foreignVehicleNumber", registrationNumber)
                            .build())
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(ApiResponse.class);
            return ObligationsParser.parse(apiResponse, registrationNumber);
        } catch (Exception e) {
            log.error("Failed to check obligations for {}", registrationNumber, e);
            return new ObligationsResult(false, null, true, e.getMessage());
        }
    }

    private static String maskEgn(String egn) {
        if (egn == null || egn.length() < 3) return "***";
        return egn.substring(0, 2) + "******" + egn.charAt(egn.length() - 1);
    }

    public record ObligationsResult(boolean hasObligations, String description, boolean error, String errorMessage) {}

    // JSON DTOs for the obligations API
    public record ApiResponse(List<ObligationsData> obligationsData) {}
    public record ObligationsData(int unitGroup,
                                  boolean errorNoDataFound,
                                  boolean errorReadingData,
                                  List<Object> obligations) {}
}
