package bg.hermes.service.polling;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class InsurancePollingClient {

    private static final Logger log = LoggerFactory.getLogger(InsurancePollingClient.class);
    private static final String BASE_URL = "https://www.guaranteefund.org";
    private static final String CHALLENGE_URL = "/ajax/altchagenchlange.php?code=1";
    private static final String CHECK_PATH = "/bg/%D0%B8%D0%BD%D1%84%D0%BE%D1%80%D0%BC%D0%B0%D1%86%D0%B8%D0%BE%D0%BD%D0%B5%D0%BD-%D1%86%D0%B5%D0%BD%D1%82%D1%8A%D1%80-%D0%B8-%D1%81%D0%BF%D1%80%D0%B0%D0%B2%D0%BA%D0%B8/%D1%83%D1%81%D0%BB%D1%83%D0%B3%D0%B8/%D0%BF%D1%80%D0%BE%D0%B2%D0%B5%D1%80%D0%BA%D0%B0-%D0%B7%D0%B0-%D0%B2%D0%B0%D0%BB%D0%B8%D0%B4%D0%BD%D0%B0-%D0%B7%D0%B0%D1%81%D1%82%D1%80%D0%B0%D1%85%D0%BE%D0%B2%D0%BA%D0%B0-%D0%B3%D1%80a%D0%B6%D0%B4a%D0%BD%D1%81%D0%BAa-%D0%BE%D1%82%D0%B3%D0%BE%D0%B2%D0%BE%D1%80%D0%BD%D0%BE%D1%81%D1%82-%D0%BD%D0%B0-%D0%B0%D0%B2%D1%82%D0%BE%D0%BC%D0%BE%D0%B1%D0%B8%D0%BB%D0%B8%D1%81%D1%82%D0%B8%D1%82%D0%B5";

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    @Autowired
    public InsurancePollingClient(RestClient.Builder restClientBuilder, ObjectMapper objectMapper) {
        this(restClientBuilder, objectMapper, BASE_URL);
    }

    /** For tests: the address of the site. */
    InsurancePollingClient(RestClient.Builder restClientBuilder, ObjectMapper objectMapper, String baseUrl) {
        this.restClient = restClientBuilder
                .baseUrl(baseUrl)
                .build();
        this.objectMapper = objectMapper;
    }

    /** The policy that is valid now. */
    public InsuranceResult check(String registrationNumber) {
        return checkAt(registrationNumber, LocalDateTime.now());
    }

    /** The policy that is valid at the given moment, which may be in the future: the site answers for one moment only. */
    public InsuranceResult checkAt(String registrationNumber, LocalDateTime moment) {
        try {
            log.info("Checking insurance for registration number: {} at {}", registrationNumber, moment);

            String altchaPayload = solveAltchaChallenge();
            if (altchaPayload == null) {
                log.error("Failed to solve ALTCHA challenge for {}", registrationNumber);
                return new InsuranceResult(false, null, null, true, "ALTCHA challenge solve failed");
            }

            randomDelay();

            String date = moment.format(DATE_FORMAT);
            String time = moment.format(TIME_FORMAT);

            String formBody = "dkn=" + urlEncode(registrationNumber)
                              + "&rama=&stiker=&seria="
                              + "&date=" + urlEncode(date)
                              + "&datepickertime=" + urlEncode(time)
                              + "&altcha=" + urlEncode(altchaPayload)
                              + "&send=" + urlEncode("търси");

            String responseHtml = restClient.post()
                    .uri(CHECK_PATH)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(formBody)
                    .retrieve()
                    .body(String.class);

            return InsuranceParser.parse(responseHtml, registrationNumber);

        } catch (Exception e) {
            log.error("Failed to check insurance for {}", registrationNumber, e);
            return new InsuranceResult(false, null, null, true, e.getMessage());
        }
    }

    private String solveAltchaChallenge() {
        try {
            String challengeJson = restClient.get()
                    .uri(CHALLENGE_URL)
                    .retrieve()
                    .body(String.class);

            JsonNode challenge = objectMapper.readTree(challengeJson);
            String algorithm = challenge.get("algorithm").asString();
            String challengeHash = challenge.get("challenge").asString();
            int maxNumber = challenge.get("maxNumber").asInt();
            String salt = challenge.get("salt").asString();
            String signature = challenge.get("signature").asString();

            if (!"SHA-256".equals(algorithm)) {
                log.error("Unsupported ALTCHA algorithm: {}", algorithm);
                return null;
            }

            log.debug("Solving ALTCHA challenge (maxNumber={})", maxNumber);

            Integer solution = null;
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (int n = 0; n <= maxNumber; n++) {
                String input = salt + n;
                byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
                String hexHash = bytesToHex(hash);
                if (hexHash.equals(challengeHash)) {
                    solution = n;
                    break;
                }
                digest.reset();
            }

            if (solution == null) {
                log.error("Failed to solve ALTCHA challenge within {} iterations", maxNumber);
                return null;
            }

            log.debug("ALTCHA challenge solved: n={}", solution);

            String payload = objectMapper.writeValueAsString(new AltchaPayload(algorithm, challengeHash, solution, salt, signature));
            return Base64.getEncoder().encodeToString(payload.getBytes(StandardCharsets.UTF_8));

        } catch (Exception e) {
            log.error("Error solving ALTCHA challenge", e);
            return null;
        }
    }

    private void randomDelay() {
        try {
            int delayMs = ThreadLocalRandom.current().nextInt(200, 1001);
            log.debug("Waiting {} ms before form submission", delayMs);
            Thread.sleep(delayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    private static String urlEncode(String value) {
        return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private record AltchaPayload(String algorithm, String challenge, int number, String salt, String signature) {}

    public record InsuranceResult(boolean valid, LocalDateTime expiryDate, String company, boolean error, String errorMessage) {}
}
