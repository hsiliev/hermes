package bg.hermes.service.polling;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the answers of the Sofia Traffic services (fines, wheel clamp, towing): no HTTP, so it can be tested on
 * saved bodies. Anything it does not recognise is an error, never an all-clear.
 * <p>
 * The clamp and towing answers were seen only for a car with nothing; the "found" shapes are read from the
 * site's own script (clamp) or assumed (towing: any field besides {@code datetimeChecked}).
 */
final class SofiaTrafficParser {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter DAY_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private SofiaTrafficParser() {
    }

    /** A blank body is the site's "204: no fines"; otherwise a JSON array of fines. */
    static PresenceResult fines(String body) {
        if (body == null || body.isBlank()) {
            return PresenceResult.none();
        }
        JsonNode fines = read(body);
        if (fines == null || !fines.isArray()) {
            return PresenceResult.failed("Unrecognized fines response");
        }
        if (fines.isEmpty()) {
            return PresenceResult.none();
        }
        BigDecimal total = BigDecimal.ZERO;
        List<String> lines = new ArrayList<>();
        for (JsonNode fine : fines) {
            BigDecimal sum = amount(fine.path("sum"));
            total = total.add(sum == null ? BigDecimal.ZERO : sum);
            lines.add(fineLine(fine, sum));
        }
        int n = fines.size();
        return PresenceResult.found(n + (n == 1 ? " глоба" : " глоби") + ", общо " + money(total) + ": "
                + String.join("; ", lines));
    }

    /**
     * The clamp answer, read like the site's own script: {@code NOT_FOUND} and {@code FINE_PAID} are not a clamp;
     * any other status is, with {@code clampDate} and the fine {@code dueFine} in euro cents.
     */
    static PresenceResult clamp(String body) {
        JsonNode answer = read(body);
        if (answer == null || !answer.isObject() || !answer.hasNonNull("status")) {
            return PresenceResult.failed("Unrecognized clamp response");
        }
        String status = answer.path("status").asString();
        if ("NOT_FOUND".equalsIgnoreCase(status) || "FINE_PAID".equalsIgnoreCase(status)) {
            return PresenceResult.none();
        }
        StringBuilder text = new StringBuilder("Автомобилът е със скоба");
        String since = moment(answer.path("clampDate").asString(""));
        if (!since.isEmpty()) {
            text.append(" от ").append(since);
        }
        BigDecimal cents = amount(answer.path("dueFine"));
        if (cents != null) {
            text.append(", глоба ").append(money(cents.movePointLeft(2)));
        }
        return PresenceResult.found(text.toString());
    }

    /** The site calls a car towed when the answer carries its {@code licensePlate}; the parking place and phone follow. */
    static PresenceResult towing(String body) {
        JsonNode answer = read(body);
        if (answer == null || !answer.isObject() || !(answer.has("datetimeChecked") || answer.has("licensePlate"))) {
            return PresenceResult.failed("Unrecognized towing response");
        }
        if (answer.path("licensePlate").asString("").isBlank()) {
            return PresenceResult.none();
        }
        StringBuilder text = new StringBuilder("Автомобилът е репатриран");
        String place = answer.path("penaltyCarparkLocationDescription").asString("");
        String phone = answer.path("penaltyCarparkContactInfo").asString("");
        if (!place.isBlank()) {
            text.append(". Паркинг: ").append(place);
        }
        if (!phone.isBlank()) {
            text.append(". Телефон: ").append(phone);
        }
        return PresenceResult.found(text.toString());
    }

    /**
     * The electronic parking-zone sticker, by {@code vignetteStatusCode}: PUBLISHED is valid until the end of
     * {@code dateTo}, EXPIRED and EXPECT_PAYMENT are not valid; no answer means there is no sticker.
     */
    static StickerResult sticker(String body) {
        if (body == null || body.isBlank()) {
            return new StickerResult(false, null, false, null);
        }
        JsonNode answer = read(body);
        if (answer == null || (!answer.isObject() && !answer.isArray())) {
            return new StickerResult(false, null, true, "Unrecognized sticker response");
        }
        if (answer.isArray() && answer.isEmpty()) {
            return new StickerResult(false, null, false, null);
        }
        String code = answer.path("vignetteStatusCode").asString("");
        LocalDateTime end = endOfDay(answer.path("dateTo").asString(""));
        return switch (code) {
            case "PUBLISHED" -> new StickerResult(true, end, false, null);
            case "EXPIRED" -> new StickerResult(false, end, false, null);
            case "EXPECT_PAYMENT" -> new StickerResult(false, null, false, null);
            default -> new StickerResult(false, null, true, "Unrecognized sticker status: " + code);
        };
    }

    private static LocalDateTime endOfDay(String date) {
        try {
            return date.isBlank() ? null : LocalDate.parse(date.substring(0, Math.min(10, date.length()))).atTime(23, 59);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** "2026-12-09 10:30:00" as "09.12.2026 10:30"; anything else is shown as it came. */
    private static String moment(String text) {
        try {
            return LocalDateTime.parse(text.replace(' ', 'T')).format(DAY_TIME);
        } catch (DateTimeParseException e) {
            return text;
        }
    }

    private static String fineLine(JsonNode fine, BigDecimal sum) {
        StringBuilder line = new StringBuilder("№").append(fine.path("fish").asString(""));
        String date = fine.path("dtMateus").asString("");
        if (!date.isBlank()) {
            try {
                line.append(" от ").append(LocalDate.parse(date.substring(0, Math.min(10, date.length()))).format(DAY));
            } catch (DateTimeParseException e) {
                line.append(" от ").append(date);
            }
        }
        if (sum != null) {
            line.append(" - ").append(money(sum));
        }
        return line.toString();
    }

    private static BigDecimal amount(JsonNode node) {
        try {
            return node.isMissingNode() || node.isNull() || node.asString("").isBlank()
                    ? null : new BigDecimal(node.asString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP).toPlainString() + " €";
    }

    private static JsonNode read(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            return MAPPER.readTree(body);
        } catch (Exception e) {
            return null;
        }
    }
}
