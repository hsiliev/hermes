package bg.hermes.service.notification;

import org.springframework.stereotype.Component;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/** Renders the HTML part of an email from {@code templates/email/message.html}. */
@Component
public class EmailRenderer {

    private final SpringTemplateEngine engine = new SpringTemplateEngine();

    public EmailRenderer() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");
        engine.setTemplateResolver(resolver);
    }

    public String render(EmailView view) {
        Context context = new Context();
        context.setVariable("view", view);
        return engine.process("email/message", context);
    }
}
