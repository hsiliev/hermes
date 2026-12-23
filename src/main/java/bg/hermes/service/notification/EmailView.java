package bg.hermes.service.notification;

import java.util.List;

/** What every Hermes email says: a heading, an intro, the notices, a closing line and one button. */
public record EmailView(String heading, String intro, List<Notice> notices, String closing,
                        String buttonText, String buttonUrl) {
}
