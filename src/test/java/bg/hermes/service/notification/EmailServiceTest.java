package bg.hermes.service.notification;

import jakarta.mail.Multipart;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EmailServiceTest {

    private final List<MimeMessage> sent = new ArrayList<>();
    private final JavaMailSenderImpl sender = new JavaMailSenderImpl() {
        @Override
        public void send(MimeMessage message) {
            sent.add(message);
        }
    };
    private final EmailService service = new EmailService(sender);

    @Test
    void anHtmlEmailCarriesTheTextAndTheHtmlAsAlternatives() throws Exception {
        ReflectionTestUtils.setField(service, "mailEnabled", true);

        assertThat(service.send("owner@example.com", "Хермес ⚚ - Тест", "само текст", "<p>с <b>форма</b></p>")).isTrue();

        MimeMessage message = sent.getFirst();
        message.saveChanges(); // what the real transport does before sending
        assertThat(message.getSubject()).isEqualTo("Хермес ⚚ - Тест");
        assertThat(message.getAllRecipients()[0].toString()).isEqualTo("owner@example.com");
        assertThat(message.getContentType()).startsWith("multipart/");
        assertThat(contents(message)).anyMatch(c -> c.contains("само текст")).anyMatch(c -> c.contains("<b>форма</b>"));
    }

    @Test
    void nothingIsSentWhileMailIsDisabled() {
        ReflectionTestUtils.setField(service, "mailEnabled", false);

        assertThat(service.send("owner@example.com", "s", "t", "<p>h</p>")).isTrue();

        assertThat(sent).isEmpty();
    }

    @Test
    void aSendThatFailsIsReported() {
        ReflectionTestUtils.setField(service, "mailEnabled", true);

        assertThat(service.send("not an address @@", "s", "t", "<p>h</p>")).isFalse();
    }

    private static List<String> contents(MimeMessage message) throws Exception {
        List<String> found = new ArrayList<>();
        collect(message.getContent(), found);
        return found;
    }

    private static void collect(Object content, List<String> found) throws Exception {
        if (content instanceof Multipart multipart) {
            for (int i = 0; i < multipart.getCount(); i++) {
                collect(multipart.getBodyPart(i).getContent(), found);
            }
        } else {
            found.add(content.toString());
        }
    }
}
