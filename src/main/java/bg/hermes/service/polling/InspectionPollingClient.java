package bg.hermes.service.polling;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;


import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URLEncoder;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

@Component
public class InspectionPollingClient {

    private static final Logger log = LoggerFactory.getLogger(InspectionPollingClient.class);
    private static final String BASE_URL = "https://rta.government.bg";
    private static final String INDEX_PATH = "/services/check-inspection/index.html";

    public static final int MAX_CAPTCHA_ATTEMPTS = 5;

    private final RestClient restClient;
    private final CaptchaSolver captchaSolver;

    public InspectionPollingClient(RestClient.Builder restClientBuilder, CaptchaSolver captchaSolver) {
        this.captchaSolver = captchaSolver;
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

    public InspectionResult check(String registrationNumber) {
        try {
            log.info("Checking technical inspection for registration number: {}", registrationNumber);

            for (int attempt = 1; attempt <= MAX_CAPTCHA_ATTEMPTS; attempt++) {
                try {
                    // 1) Load index page (establish session, get form & captcha)
                    String indexHtml = restClient.get()
                            .uri(INDEX_PATH)
                            .retrieve()
                            .body(String.class);

                    Document doc = Jsoup.parse(Objects.requireNonNull(indexHtml), BASE_URL + INDEX_PATH);

                    // 2) Find captcha image URL
                    String captchaUrl = findCaptchaUrl(doc);
                    if (captchaUrl == null) {
                        log.warn("Attempt {}: Could not find captcha image on inspection page", attempt);
                        continue; // try again - maybe transient change
                    }

                    // 3) Download captcha image as bytes
                    byte[] captchaBytes = restClient.get()
                            .uri(captchaUrl)
                            .retrieve()
                            .body(byte[].class);

                    // 4) Solve captcha with the neural network
                    String solved = captchaSolver.solve(captchaBytes);
                    if (solved == null || solved.isBlank() || solved.length() != 4) {
                        log.warn("Attempt {}: The captcha could not be read", attempt);
                        continue;
                    }
                    log.info("Using captcha text: {}", solved);

                    // 5) Use hardcoded target for posting the form instead of discovery
                    String hardcodedAction = "https://rta.government.bg/services/check-inspection/checkinsp.php";

                    // 6) Build request body inline to match the observed cURL
                    String formBody = "regNum=" + urlEncode(registrationNumber) + "&captcha=" + urlEncode(solved);

                    // Small random delay to avoid rate limiting
                    randomDelayShort();

                    String responseHtml = restClient.post()
                            .uri(hardcodedAction)
                            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                            .body(formBody)
                            .retrieve()
                            .body(String.class);

                    InspectionResult result = InspectionParser.parse(responseHtml);

                    // If parsing indicates we stayed on the form or captcha likely failed, retry
                    if (result == null) {
                        log.info("Attempt {}: Likely captcha or form error, retrying...", attempt);
                        continue;
                    }

                    return result;
                } catch (Exception attemptEx) {
                    log.warn("Attempt {} failed for {}: {}", attempt, registrationNumber, attemptEx.getMessage());
                }
            }

            log.error("Failed to check inspection after {} attempts for {}", MAX_CAPTCHA_ATTEMPTS, registrationNumber);
            return new InspectionResult(false, null, true, "CAPTCHA or endpoint flow failed after attempts");
        } catch (Exception e) {
            log.error("Failed to check inspection for {}", registrationNumber, e);
            return new InspectionResult(false, null, true, e.getMessage());
        }
    }

    private String findCaptchaUrl(Document doc) {
        if (doc == null) return null;

        try {
            // Use the canonical path observed in production at 2026-04-29
            String guess = "/services/check-inspection/checkinsp.php?captcha/inspection=1";
            return URI.create(doc.baseUri()).resolve(guess).toString();
        } catch (Exception e) {
            log.warn("Failed to discover captcha URL: {}", e.getMessage());
            return null;
        }
    }

    private void randomDelayShort() {
        try {
            int ms = ThreadLocalRandom.current().nextInt(300, 900);
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String urlEncode(String v) {
        return URLEncoder.encode(Objects.toString(v, ""), StandardCharsets.UTF_8);
    }

    public record InspectionResult(boolean valid, LocalDateTime expiryDate, boolean error, String errorMessage) {}
}
