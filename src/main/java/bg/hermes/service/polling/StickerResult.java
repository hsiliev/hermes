package bg.hermes.service.polling;

import java.time.LocalDateTime;

/** The answer for the electronic parking-zone sticker: valid or not, until when, or an error. */
public record StickerResult(boolean valid, LocalDateTime expiryDate, boolean error, String errorMessage) {
}
