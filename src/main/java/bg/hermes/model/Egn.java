package bg.hermes.model;

/** A Bulgarian personal identification number (ЕГН): ten digits. Parse user input once with {@link #parse}. */
public record Egn(String value) {

    public Egn {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("ЕГН е задължително");
        }
        if (!value.matches("\\d{10}")) {
            throw new IllegalArgumentException("ЕГН трябва да е 10 цифри");
        }
    }

    public static Egn parse(String input) {
        return new Egn(input);
    }

    @Override
    public String toString() {
        return value;
    }
}
