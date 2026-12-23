package bg.hermes.service.polling;

import bg.hermes.service.polling.InsurancePollingClient.InsuranceResult;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the answer page of the guarantee fund: no HTTP, so it can be tested on saved pages. */
final class InsuranceParser {

    private static final Logger log = LoggerFactory.getLogger(InsuranceParser.class);
    // dd.MM.yyyy optionally followed by HH:mm (e.g. "01.10.2026 23:59" or "01.10.2026 г. 23:59 ч.")
    private static final Pattern DATE_PATTERN = Pattern.compile("(\\d{2})\\.(\\d{2})\\.(\\d{4})(?:\\s*г?\\.?\\s*(\\d{1,2}):(\\d{2}))?");

    private InsuranceParser() {
    }

    static InsuranceResult parse(String html, String registrationNumber) {
        if (html == null || html.isEmpty()) {
            log.warn("Empty response for {}", registrationNumber);
            return new InsuranceResult(false, null, null, true, "Empty response body");
        }

        Document doc = Jsoup.parse(html);
        Element resultDiv = doc.getElementById("printresult");

        if (resultDiv == null) {
            log.warn("No result section found in response for {}", registrationNumber);
            return new InsuranceResult(false, null, null, true, "Missing result section in HTML");
        }

        String resultText = resultDiv.text();
        log.debug("Insurance result text for {}: {}", registrationNumber, resultText);

        if (resultText.contains("няма валидна")) {
            log.info("No valid insurance found for {}", registrationNumber);
            return new InsuranceResult(false, null, null, false, null);
        }

        if (resultText.contains("валидна") || resultText.contains("застрахователна компания")
            || resultText.contains("полица")) {
            LocalDateTime expiryDate = extractExpiryDate(resultText);
            String company = extractCompany(resultDiv);
            log.info("Valid insurance found for {}: company={}, expiry={}", registrationNumber, company, expiryDate);
            return new InsuranceResult(true, expiryDate, company, false, null);
        }

        log.warn("Unexpected result format for {}: {}", registrationNumber, resultText);
        return new InsuranceResult(false, null, null, false, null);
    }

    private static LocalDateTime extractExpiryDate(String text) {
        try {
            Pattern expiryPattern = Pattern.compile("(?:до|крайна дата|валидна до)[:\\s]*" + DATE_PATTERN.pattern());
            Matcher matcher = expiryPattern.matcher(text);
            if (matcher.find()) {
                return toDateTime(matcher);
            }

            Matcher dateMatcher = DATE_PATTERN.matcher(text);
            LocalDateTime lastDate = null;
            while (dateMatcher.find()) {
                lastDate = toDateTime(dateMatcher);
            }
            return lastDate;
        } catch (Exception e) {
            log.warn("Failed to extract expiry date from response", e);
            return null;
        }
    }

    // Groups 1-3: day, month, year; optional groups 4-5: hour, minute. Without a time the whole day is valid.
    private static LocalDateTime toDateTime(Matcher m) {
        LocalDate date = LocalDate.of(Integer.parseInt(m.group(3)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
        if (m.group(4) == null) {
            return date.atTime(LocalTime.MAX.withNano(0));
        }
        return date.atTime(Integer.parseInt(m.group(4)), Integer.parseInt(m.group(5)));
    }

    private static String extractCompany(Element resultDiv) {
        try {
            // 1) Structured extraction from the success table (#printresult > table.success-results)
            Element table = resultDiv.selectFirst("table.success-results");
            if (table != null) {
                for (Element row : table.select("tr")) {
                    // Find the first data row (has <td> cells). Skip rows that only contain headers or the PDF download button.
                    if (row.select("td").isEmpty()) continue;
                    if (!row.select("#noprint").isEmpty()) continue; // skip the row with the PDF download button

                    Element firstTd = row.selectFirst("td");
                    if (firstTd != null) {
                        Element link = firstTd.selectFirst("a[href]:not(#noprint)");
                        String companyText = link != null ? link.text().trim() : firstTd.text().trim();
                        if (!companyText.isBlank()) {
                            return companyText;
                        }
                    }
                }
            }

            // 2) Fallback: any link inside table that isn't the download button
            Element link = resultDiv.selectFirst("table.success-results tr td a[href]:not(#noprint)");
            if (link != null) {
                String txt = link.text().trim();
                if (!txt.isBlank()) return txt;
            }

            // 3) Fallback: heuristic/regex search in the plain text
            String text = resultDiv.text();
            Pattern companyPattern = Pattern.compile("(?:застрахователна компания|застраховател|компания)[:\\s]*[\"']?([^\"'\\n,]+)");
            Matcher matcher = companyPattern.matcher(text);
            if (matcher.find()) {
                return matcher.group(1).trim();
            }

            // 4) Last resort: scan common inline elements with preceding label in the same container
            for (Element el : resultDiv.select("td, span, b, strong")) {
                String elText = el.text().trim();
                if (elText.length() > 3 && elText.length() < 100
                    && !elText.contains("валидна") && !elText.contains("полица")
                    && !elText.matches(".*\\d{2}\\.\\d{2}\\.\\d{4}.*")) {
                    Element prev = el.previousElementSibling();
                    if (prev != null && (prev.text().contains("компания") || prev.text().contains("застраховател"))) {
                        return elText;
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Failed to extract company name from response", e);
        }
        return null;
    }
}
