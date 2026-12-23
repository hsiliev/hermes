package bg.hermes.service.polling;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class VignettePollingClient {

    private static final Logger log = LoggerFactory.getLogger(VignettePollingClient.class);
    private static final String BASE_URL = "https://check.bgtoll.bg";

    // Public API from Swagger: /check/vignette/plate/{countryCode}/{licensePlateNumber}
    private static final String VIN_GET_PATH = "/check/vignette/plate/%s/%s";
    private static final String VIN_GET_ALL_PATH = "/check/vignette/all/plate/%s/%s";

    // Dates optionally followed by a time part; without a time the whole day is considered valid

    private final RestClient restClient;

    public VignettePollingClient(RestClient.Builder restClientBuilder) {
        this.restClient = restClientBuilder.baseUrl(BASE_URL).build();
    }

    public VignetteResult check(String registrationNumber) {
        try {
            String plate = sanitizePlate(registrationNumber);
            log.info("Checking vignette for registration number: {}", plate);

            // Up to 3 attempts in case of transient issues
            for (int attempt = 1; attempt <= 3; attempt++) {
                try {
                    randomDelayShort();

                    // Try primary endpoint (single latest vignette)
                    String path = String.format(VIN_GET_PATH, "BG", urlEncode(plate));
                    String json = restClient.get()
                            .uri(path)
                            .accept(MediaType.APPLICATION_JSON)
                            .retrieve()
                            .body(String.class);

                    VignetteResult r = VignetteParser.parse(json, LocalDateTime.now());
                    if (r != null) return r;

                    // Fallback: try list endpoint and pick the newest active one
                    String pathAll = String.format(VIN_GET_ALL_PATH, "BG", urlEncode(plate));
                    String jsonAll = restClient.get()
                            .uri(pathAll)
                            .accept(MediaType.APPLICATION_JSON)
                            .retrieve()
                            .body(String.class);

                    r = VignetteParser.parse(jsonAll, LocalDateTime.now());
                    if (r != null) return r;

                    log.info("Attempt {}: Unrecognized response while checking vignette for {}", attempt, plate);
                } catch (Exception ex) {
                    log.warn("Attempt {} failed to check vignette for {}: {}", attempt, plate, ex.getMessage());
                }
            }

            log.error("Failed to check vignette after 3 attempts for {}", plate);
            return new VignetteResult(false, null, true, "Vignette API attempts exhausted");
        } catch (Exception e) {
            log.error("Failed to check vignette for {}", registrationNumber, e);
            return new VignetteResult(false, null, true, e.getMessage());
        }
    }

    private String sanitizePlate(String reg) {
        if (reg == null) return "";
        // Remove spaces and make upper-case (BG API is case-insensitive, but normalize just in case)
        return reg.replaceAll("\\s+", "").toUpperCase();
    }

    private void randomDelayShort() {
        try {
            int ms = ThreadLocalRandom.current().nextInt(200, 700);
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private String urlEncode(String v) {
        return URLEncoder.encode(Objects.toString(v, ""), StandardCharsets.UTF_8);
    }

    public record VignetteResult(boolean valid, LocalDateTime expiryDate, boolean error, String errorMessage) {}
}
