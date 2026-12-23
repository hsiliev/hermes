package bg.hermes.service.polling;

/**
 * The answer of a check whose only question is "is there something?" (fines, a wheel clamp, a tow).
 * {@code present} with the description to show; or an error with its message.
 */
public record PresenceResult(boolean present, String description, boolean error, String errorMessage) {

    static PresenceResult none() {
        return new PresenceResult(false, null, false, null);
    }

    static PresenceResult found(String description) {
        return new PresenceResult(true, description, false, null);
    }

    static PresenceResult failed(String message) {
        return new PresenceResult(false, null, true, message);
    }
}
