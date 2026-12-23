package bg.hermes.controller;

import java.util.List;

/**
 * Checks of one place (Sofia) shown as one folded row with a verdict; {@code open} when it needs the owner's
 * attention, so a problem is never hidden.
 */
public record GroupView(String name, Tone tone, String summary, boolean open, List<CheckView> checks) {

    static GroupView of(String name, List<CheckView> checks) {
        List<CheckView> bad = checks.stream().filter(c -> c.tone() == Tone.BAD).toList();
        long attention = checks.stream().filter(c -> c.tone() == Tone.BAD || c.tone() == Tone.SOON).count();
        if (attention > 0) {
            Tone tone = bad.isEmpty() ? Tone.SOON : Tone.BAD;
            String summary = attention == 1 ? singleSummary(checks) : attention + " за внимание";
            return new GroupView(name, tone, summary, true, checks);
        }
        if (checks.stream().anyMatch(c -> c.tone() == Tone.UNKNOWN)) {
            return new GroupView(name, Tone.UNKNOWN, "Още не е проверено", false, checks);
        }
        return new GroupView(name, Tone.OK, "Всичко е наред", false, checks);
    }

    /** The one check that needs attention, in its own words ("Има глоби"). */
    private static String singleSummary(List<CheckView> checks) {
        return checks.stream().filter(c -> c.tone() == Tone.BAD || c.tone() == Tone.SOON)
                .map(c -> c.tone() == Tone.BAD ? c.state() : "Проверете " + c.title().toLowerCase())
                .findFirst().orElse("");
    }
}
