package bg.hermes.model;

import java.util.Map;
import java.util.Optional;

/**
 * A vehicle registration plate in the one form every external service understands: Latin capitals and digits,
 * without spaces or dashes. Parse user input once with {@link #parse}; a {@code PlateNumber} is always valid.
 */
public record PlateNumber(String value) {

    private static final int MAX_LENGTH = 12;

    /** The plate letters that exist in both alphabets: people on a Cyrillic keyboard type these. */
    private static final Map<Character, Character> CYRILLIC_TO_LATIN = Map.ofEntries(
            Map.entry('А', 'A'), Map.entry('В', 'B'), Map.entry('Е', 'E'), Map.entry('К', 'K'),
            Map.entry('М', 'M'), Map.entry('Н', 'H'), Map.entry('О', 'O'), Map.entry('Р', 'P'),
            Map.entry('С', 'C'), Map.entry('Т', 'T'), Map.entry('У', 'Y'), Map.entry('Х', 'X'));

    public PlateNumber {
        if (value == null || !value.matches("[A-Z0-9]{1," + MAX_LENGTH + "}")) {
            throw new IllegalArgumentException("Невалиден регистрационен номер: " + value);
        }
    }

    /**
     * @return the plate, or empty when the input is null or has nothing but spaces and dashes
     * @throws IllegalArgumentException when the input is not a plausible plate
     */
    public static Optional<PlateNumber> parse(String input) {
        if (input == null) {
            return Optional.empty();
        }
        StringBuilder plate = new StringBuilder();
        for (char c : input.toUpperCase().toCharArray()) {
            if (Character.isWhitespace(c) || c == '-') {
                continue;
            }
            plate.append(CYRILLIC_TO_LATIN.getOrDefault(c, c));
        }
        if (plate.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new PlateNumber(plate.toString()));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Невалиден регистрационен номер: " + input.strip(), e);
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
