package bg.hermes.service.notification;

import bg.hermes.controller.Tone;

/** One thing the owner is told about a car: rendered as a text line and as an HTML row from the same data. */
public record Notice(String plate, Tone tone, String message) {

    public String textLine() {
        return "- " + plate + ": " + message + "\n";
    }

    /** The round badge of the row: a symbol as well as a colour, so colour is never the only signal. */
    public String symbol() {
        return switch (tone) {
            case OK -> "\u2713";
            case SOON -> "!";
            case BAD -> "\u2715";
            default -> "\u2013";
        };
    }

    public String badgeColor() {
        return switch (tone) {
            case OK -> "#1f7a55";
            case SOON -> "#f0a020";
            case BAD -> "#c0392b";
            default -> "#6b7a80";
        };
    }

    public String symbolColor() {
        return tone == Tone.SOON ? "#1e2a30" : "#ffffff";
    }
}
