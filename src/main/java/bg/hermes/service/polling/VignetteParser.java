package bg.hermes.service.polling;

import bg.hermes.service.polling.VignettePollingClient.VignetteResult;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the answer of the vignette service: no HTTP and no clock of its own, so it can be tested on saved bodies. */
final class VignetteParser {

    private static final Pattern DATE_DMY = Pattern.compile("\\d{2}\\.\\d{2}\\.\\d{4}(?:\\s+\\d{2}:\\d{2}(?::\\d{2})?)?");
    private static final Pattern DATE_ISO = Pattern.compile("\\d{4}-\\d{2}-\\d{2}(?:[T ]\\d{2}:\\d{2}(?::\\d{2})?)?");
    private static final DateTimeFormatter DMY_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter DMY_DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm[:ss]");

    private VignetteParser() {
    }

    // Parses both single and list responses, extracting validity and expiry date if available
    static VignetteResult parse(String body, LocalDateTime now) {
        if (body == null || body.isBlank()) return null;
        String json = body.strip();

        try {
            // Fast-fail: check if API reports ok=false
            Matcher okM = Pattern.compile("\"ok\"\\s*:\\s*(true|false)").matcher(json);
            if (okM.find() && !Boolean.parseBoolean(okM.group(1))) {
                return new VignetteResult(false, null, false, null);
            }
        } catch (Exception ignored) { }

        // Heuristics:
        // - Look for any status markers suggesting an active vignette
        boolean looksActive = json.matches("(?is).*(ACTIVE|\\bpaid\\b|\\bАктивна\\b).*");

        // - Extract the latest date/time candidate from either ISO or dd.MM.yyyy in the payload
        LocalDateTime latest = null;
        for (Matcher m = DATE_ISO.matcher(json); m.find(); ) {
            LocalDateTime d = tryParseIsoDateTime(m.group());
            latest = max(latest, d);
        }
        for (Matcher m = DATE_DMY.matcher(json); m.find(); ) {
            LocalDateTime d = tryParseDmyDateTime(m.group());
            latest = max(latest, d);
        }

        if (looksActive && latest != null) {
            return new VignetteResult(true, latest, false, null);
        }

        // If we have a date but no explicit active flag, assume valid if the date/time is in the future
        if (latest != null && latest.isAfter(now)) {
            return new VignetteResult(true, latest, false, null);
        }

        // No clear signal → treat as not valid (caller will continue attempts)
        return new VignetteResult(false, null, false, null);
    }

    private static LocalDateTime tryParseIsoDateTime(String iso) {
        try {
            if (iso.length() == 10) {
                // Date only → valid until the end of that day
                return endOfDay(LocalDate.parse(iso, DateTimeFormatter.ISO_LOCAL_DATE));
            }
            return LocalDateTime.parse(iso.replace(' ', 'T'), DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private static LocalDateTime tryParseDmyDateTime(String dmy) {
        try {
            if (dmy.length() == 10) {
                return endOfDay(LocalDate.parse(dmy, DMY_DATE));
            }
            return LocalDateTime.parse(dmy.replaceAll("\\s+", " "), DMY_DATE_TIME);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private static LocalDateTime endOfDay(LocalDate date) {
        return date.atTime(LocalTime.MAX.withNano(0));
    }

    private static LocalDateTime max(LocalDateTime a, LocalDateTime b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.isAfter(b) ? a : b;
    }
}
