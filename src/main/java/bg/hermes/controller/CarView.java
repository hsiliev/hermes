package bg.hermes.controller;

import bg.hermes.model.Car;
import bg.hermes.model.CarStatus;
import bg.hermes.model.CarStatus.Status;
import bg.hermes.model.CheckState;
import bg.hermes.model.CheckType;
import bg.hermes.service.polling.PollingWindow;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** What the dashboard shows for one car: its plate, a one-line verdict and its checks. */
public record CarView(String plate, String verdict, Tone tone, List<CheckView> checks, String lastChecked,
                      String frequentChecked) {

    private static final ZoneId SOFIA = ZoneId.of(PollingWindow.ZONE_ID);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    /** How many checks need the owner's attention (a problem, or about to expire). */
    public long attention() {
        return checks.stream().filter(c -> c.tone() == Tone.BAD || c.tone() == Tone.SOON).count();
    }

    /** The checks that are not tied to a place. */
    public List<CheckView> general() {
        return checks.stream().filter(c -> c.group() == null).toList();
    }

    /** The Sofia checks as one group; null for a car that has not been checked yet. */
    public GroupView sofia() {
        List<CheckView> sofia = checks.stream().filter(c -> "София".equals(c.group())).toList();
        return sofia.isEmpty() ? null : GroupView.of("София", sofia);
    }

    public static CarView of(Car car, LocalDateTime now, int daysBeforeExpiry) {
        CarStatus s = car.getStatus();
        if (s == null) {
            return new CarView(car.getRegistrationNumber(), "Още не е проверен", Tone.UNKNOWN, List.of(), "", "");
        }
        List<CheckView> checks = Arrays.stream(CheckType.values())
                .filter(type -> car.isChecked(type) || type == CheckType.VIGNETTE)
                .map(type -> car.isChecked(type) ? checked(type, s, now, daysBeforeExpiry) : switchedOff(type))
                .toList();

        long bad = checks.stream().filter(c -> c.tone() == Tone.BAD).count();
        long soon = checks.stream().filter(c -> c.tone() == Tone.SOON).count();
        String verdict = bad + soon == 0 ? "Всичко е наред" : (bad + soon) + " за внимание";
        Tone tone = bad > 0 ? Tone.BAD : soon > 0 ? Tone.SOON : Tone.OK;
        String last = s.getLastChecked() == null ? "" : inSofia(s.getLastChecked()).format(DATE_TIME);
        return new CarView(car.getRegistrationNumber(), verdict, tone, checks, last, recent(s.getFrequentChecked(), now));
    }

    /** Only the vignette is shown when switched off; the other switched-off checks are left out. */
    private static CheckView switchedOff(CheckType type) {
        return new CheckView(type.title(), type.url(), Tone.OFF, "Не се проверява", "", "", null, type.group());
    }

    private static CheckView checked(CheckType type, CarStatus s, LocalDateTime now, int daysBeforeExpiry) {
        if (type == CheckType.INSURANCE && s.insuranceRenewed()) {
            String until = s.insuranceRenewal().orElseThrow().until().format(DATE);
            return view(type, Tone.OK, "Подновена", "до " + until, "");
        }
        return type.expires()
                ? expiring(type, s.check(type), s.expiry(type), now, daysBeforeExpiry)
                : presence(type, s, now);
    }

    /** Stored times are UTC; people read Sofia time. */
    private static LocalDateTime inSofia(LocalDateTime utc) {
        return utc.atZone(ZoneOffset.UTC).withZoneSameInstant(SOFIA).toLocalDateTime();
    }

    /** "днес 05:15" or "вчера 23:50" (Sofia time) for a recent stored time, the full date otherwise; empty when never. */
    private static String recent(LocalDateTime utc, LocalDateTime nowUtc) {
        if (utc == null) {
            return "";
        }
        LocalDateTime time = inSofia(utc);
        long days = ChronoUnit.DAYS.between(time.toLocalDate(), inSofia(nowUtc).toLocalDate());
        String clock = time.format(DateTimeFormatter.ofPattern("HH:mm"));
        return days == 0 ? "днес " + clock : days == 1 ? "вчера " + clock : time.format(DATE_TIME);
    }

    private static CheckView expiring(CheckType type, CheckState state, LocalDateTime expiry,
                                      LocalDateTime now, int daysBefore) {
        Status status = state.getStatus();
        String date = expiry == null ? "" : "до " + expiry.format(DATE);
        boolean m = type.masculine();
        return switch (status) {
            case null -> view(type, Tone.UNKNOWN, m ? "Още не е проверен" : "Още не е проверена", "", "");
            case ERROR -> failing(type, state, now);
            case INVALID -> view(type, Tone.BAD, m ? "Липсва или е изтекъл" : "Липсва или е изтекла", date, "");
            case VALID -> validCheck(type, expiry, date, now, daysBefore);
        };
    }

    private static CheckView validCheck(CheckType type, LocalDateTime expiry, String date,
                                        LocalDateTime now, int daysBefore) {
        boolean m = type.masculine();
        if (expiry == null || !expiry.isBefore(now.plusDays(daysBefore))) {
            return view(type, Tone.OK, m ? "Валиден" : "Валидна", date, "");
        }
        if (expiry.isBefore(now)) {
            return view(type, Tone.BAD, m ? "Изтекъл" : "Изтекла", date, "");
        }
        long days = ChronoUnit.DAYS.between(now.toLocalDate(), expiry.toLocalDate());
        String state = days == 0 ? "Изтича днес" : days == 1 ? "Изтича утре" : "Изтича след " + days + " дни";
        return view(type, Tone.SOON, state, date, "");
    }

    /** A check that only asks "is there something?": obligations, fines, a wheel clamp, a tow. */
    private static CheckView presence(CheckType type, CarStatus s, LocalDateTime now) {
        CheckType.Presence words = type.presence();
        String description = s.description(type);
        return switch (s.status(type)) {
            case null -> view(type, Tone.UNKNOWN, words.unknown(), "", "");
            case ERROR -> failing(type, s.check(type), now);
            case INVALID -> view(type, Tone.BAD, words.found(), "", description == null ? "" : description);
            case VALID -> view(type, Tone.OK, words.none(), "", "");
        };
    }

    /** A short Bulgarian reason for a technical error; the raw text stays in the details. */
    private static String reason(String error) {
        String e = error == null ? "" : error.toLowerCase();
        if (e.contains("captcha") || e.contains("altcha")) {
            return "Не успяхме да решим защитата на сайта.";
        }
        if (e.contains("empty response") || e.contains("missing result") || e.contains("exhausted")) {
            return "Сайтът върна неочакван отговор.";
        }
        if (e.contains("timed out") || e.contains("i/o error") || e.contains("connect")) {
            return "Сайтът не отговори.";
        }
        return "Проверката не успя.";
    }

    /** A check that could not be read: grey at first, an item for attention once it has gone on for days. */
    private static CheckView failing(CheckType type, CheckState state, LocalDateTime now) {
        Trouble trouble = null;
        if (state.getFailingSince() != null) {
            long days = state.daysFailing(now);
            String since = days == 0 ? "от днес" : days == 1 ? "от 1 ден" : "от " + days + " дни";
            List<String> details = new ArrayList<>();
            if (state.getLastError() != null) {
                details.add("Последна грешка: " + state.getLastError());
            }
            details.add("Неуспешни проверки подред: " + state.getFailureCount());
            trouble = new Trouble("Проблем " + since + ".",
                    reason(state.getLastError()) + " "
                            + (state.failingLong(now) ? "Проверете ръчно на сайта." : "Хермес пробва отново всеки ден."), details);
        }
        Tone tone = state.failingLong(now) ? Tone.SOON : Tone.UNKNOWN;
        return new CheckView(type.title(), type.url(), tone, "Не успяхме да проверим", "", "", trouble, type.group());
    }

    private static CheckView view(CheckType type, Tone tone, String state, String date, String detail) {
        return new CheckView(type.title(), type.url(), tone, state, date, detail, null, type.group());
    }
}
