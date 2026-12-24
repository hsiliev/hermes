package bg.hermes.service.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;

    @Value("${hermes.mail.enabled:true}")
    private boolean mailEnabled;

    public EmailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    /** Sends a multipart email: the plain text for simple clients and the HTML for the rest.
     *
     * @return false when sending failed */
    public boolean send(String to, String subject, String text, String html) {
        if (!mailEnabled) {
            log.info("Email sending is disabled (hermes.mail.enabled=false). Skipping email to {} with subject '{}'", to, subject);
            return true;
        }
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(text, html);
            mailSender.send(message);
            log.info("Sent email to {} with subject '{}'", to, subject);
            return true;
        } catch (Exception e) {
            log.error("Failed to send email to {} with subject '{}'", to, subject, e);
            return false;
        }
    }
}
