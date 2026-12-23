package bg.hermes.controller;

/** How a check looks to the user; the name doubles as the CSS class (lower-cased). */
public enum Tone {
    OK, SOON, BAD, OFF, UNKNOWN;

    public String css() {
        return name().toLowerCase();
    }
}
