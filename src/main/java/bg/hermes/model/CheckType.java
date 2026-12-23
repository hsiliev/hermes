package bg.hermes.model;

/**
 * The checks Hermes runs for a car, in the order they are polled and reported.
 * The texts are the Bulgarian wording used in notification emails.
 */
public enum CheckType {

    INSURANCE("Застраховка ГО", "https://www.guaranteefund.org/bg/%D0%B8%D0%BD%D1%84%D0%BE%D1%80%D0%BC%D0%B0%D1%86%D0%B8%D0%BE%D0%BD%D0%B5%D0%BD-%D1%86%D0%B5%D0%BD%D1%82%D1%8A%D1%80-%D0%B8-%D1%81%D0%BF%D1%80%D0%B0%D0%B2%D0%BA%D0%B8/%D1%83%D1%81%D0%BB%D1%83%D0%B3%D0%B8/%D0%BF%D1%80%D0%BE%D0%B2%D0%B5%D1%80%D0%BA%D0%B0-%D0%B7%D0%B0-%D0%B2%D0%B0%D0%BB%D0%B8%D0%B4%D0%BD%D0%B0-%D0%B7%D0%B0%D1%81%D1%82%D1%80%D0%B0%D1%85%D0%BE%D0%B2%D0%BA%D0%B0-%D0%B3%D1%80a%D0%B6%D0%B4a%D0%BD%D1%81%D0%BAa-%D0%BE%D1%82%D0%B3%D0%BE%D0%B2%D0%BE%D1%80%D0%BD%D0%BE%D1%81%D1%82-%D0%BD%D0%B0-%D0%B0%D0%B2%D1%82%D0%BE%D0%BC%D0%BE%D0%B1%D0%B8%D0%BB%D0%B8%D1%81%D1%82%D0%B8%D1%82%D0%B5", false,
            "Застраховка ГО липсва или е невалидна", "Застраховка ГО изтича на %s",
            "Застраховка ГО вече е валидна", "застраховка ГО"),
    INSPECTION("Технически преглед", "https://rta.government.bg/services/check-inspection/index.html", true,
            "Технически преглед липсва или е невалиден", "Технически преглед изтича на %s",
            "Технически преглед вече е валиден", "технически преглед"),
    VIGNETTE("Винетка", "https://check.bgtoll.bg/#/", false,
            "Винетка липсва или е невалидна", "Винетка изтича на %s",
            "Винетката вече е валидна", "винетка"),
    /** VALID = no obligations, INVALID = obligations present; has no expiry date. */
    OBLIGATIONS("Задължения", "https://e-uslugi.mvr.bg/services/obligations", false,
            null, null, "Задълженията са уредени", "задължения",
            new Presence("Няма задължения", "Има задължения", "Още не са проверени", "Има задължения: ")),
    /** Fines of the Sofia mobility centre: VALID = none, INVALID = unpaid fines present. */
    FINES("Глоби", "https://pay.sofiatraffic.bg/", false,
            null, null, "Глобите са платени", "глоби в София",
            new Presence("Няма глоби", "Има глоби", "Още не са проверени", "Глоби в София: ")),
    /** VALID = no wheel clamp, INVALID = the car is clamped. Checked every two hours. */
    CLAMP("Скоба", "https://www.sofiatraffic.bg/bg/parking", false,
            null, null, "Скобата е свалена", "скоба",
            new Presence("Няма скоба", "Със скоба", "Още не е проверена", "")),
    /** VALID = not towed, INVALID = the car was towed. Checked every two hours. */
    TOWING("Репатриране", "https://www.sofiatraffic.bg/bg/parking", false,
            null, null, "Автомобилът вече не е репатриран", "репатриране",
            new Presence("Не е репатриран", "Репатриран", "Още не е проверен", "")),
    /** The electronic sticker for the paid parking zones of Sofia; only for cars that have one. */
    STICKER("Стикер за зона", "https://www.sofiatraffic.bg/bg/parking", true,
            "Стикер за зона липсва или е изтекъл", "Стикер за зона изтича на %s",
            "Стикерът за зона вече е валиден", "стикер за зона");

    /**
     * The wording of a check that only asks "is there something?" (no expiry date).
     * {@code notice} starts the email line; the check's description follows it.
     */
    public record Presence(String none, String found, String unknown, String notice) {
    }

    private final String title;
    private final String url;
    private final boolean masculine;
    private final String missingMessage;
    private final String expiryMessage;
    private final String fixedMessage;
    private final String noun;
    private final Presence presence;

    CheckType(String title, String url, boolean masculine, String missingMessage, String expiryMessage,
              String fixedMessage, String noun) {
        this(title, url, masculine, missingMessage, expiryMessage, fixedMessage, noun, null);
    }

    CheckType(String title, String url, boolean masculine, String missingMessage, String expiryMessage,
              String fixedMessage, String noun, Presence presence) {
        this.title = title;
        this.url = url;
        this.masculine = masculine;
        this.missingMessage = missingMessage;
        this.expiryMessage = expiryMessage;
        this.fixedMessage = fixedMessage;
        this.noun = noun;
        this.presence = presence;
    }

    /** "Технически преглед": the name shown to the user. */
    public String title() {
        return title;
    }

    /** The official page where the owner can check this by hand. */
    public String url() {
        return url;
    }

    /** Bulgarian grammatical gender, for "валиден" / "валидна". */
    public boolean masculine() {
        return masculine;
    }

    public boolean expires() {
        return expiryMessage != null;
    }

    /** "Застраховка ГО липсва или е невалидна" (null for obligations). */
    public String missingMessage() {
        return missingMessage;
    }

    /** Format with one %s for the expiry date (null for obligations). */
    public String expiryMessage() {
        return expiryMessage;
    }

    public String fixedMessage() {
        return fixedMessage;
    }

    /** Lower-case name for use inside a sentence: "застраховка ГО". */
    public String noun() {
        return noun;
    }

    /** The wording of a check without an expiry date; null for the ones that expire. */
    public Presence presence() {
        return presence;
    }

    /** Checked every two hours (a clamp or a tow cannot wait for the daily poll) instead of once a day. */
    public boolean frequent() {
        return this == CLAMP || this == TOWING;
    }

    /** The name of the place whose checks these are ("София"), shown as one group on the dashboard; null for the general checks. */
    public String group() {
        return this == FINES || this == CLAMP || this == TOWING || this == STICKER ? "София" : null;
    }
}
