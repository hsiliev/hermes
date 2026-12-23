package bg.hermes.service.polling;

import bg.hermes.service.polling.InspectionPollingClient.InspectionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the answer of the technical inspection service: no HTTP, so it can be tested on saved bodies. */
final class InspectionParser {

    private static final Logger log = LoggerFactory.getLogger(InspectionParser.class);
    private static final Pattern DATE_PATTERN = Pattern.compile("(\\d{2})\\.(\\d{2})\\.(\\d{4})");

    private InspectionParser() {
    }

    static InspectionResult parse(String html) {
        if (html == null || html.isBlank()) return null;

        String body = html.strip();

        // Prefer JSON parsing when endpoint returns AJAX JSON payload
        try {
            boolean isValid = false;
            String dateText = null;

            Matcher validMatcher = Pattern.compile("\"isValid\"\\s*:\\s*(true|false)", Pattern.CASE_INSENSITIVE)
                    .matcher(body);
            if (validMatcher.find()) {
                isValid = Boolean.parseBoolean(validMatcher.group(1));
            } else {
                // assume captcha not successful → let caller retry
                return null;
            }

            Matcher dateMatcher = Pattern.compile("\"nextInspectionDate\"\\s*:\\s*\"(\\d{2}\\.\\d{2}\\.\\d{4})\"")
                    .matcher(body);
            if (dateMatcher.find()) {
                dateText = dateMatcher.group(1);
            }

            LocalDateTime expiry = null;
            if (dateText != null && !dateText.isBlank()) {
                Matcher m = DATE_PATTERN.matcher(dateText);
                if (m.find()) {
                    int day = Integer.parseInt(m.group(1));
                    int month = Integer.parseInt(m.group(2));
                    int year = Integer.parseInt(m.group(3));
                    // The service reports the next inspection date → valid until the end of the previous day
                    expiry = LocalDate.of(year, month, day).minusDays(1).atTime(LocalTime.MAX.withNano(0));
                }
            }

            return new InspectionResult(isValid, expiry, false, null);
        } catch (Exception jsonEx) {
            log.debug("Failed to parse JSON response: {}", jsonEx.getMessage());
        }

       // Unknown structure → let caller retry
       return null;
   }
}
