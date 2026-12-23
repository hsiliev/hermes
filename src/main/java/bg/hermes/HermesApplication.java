package bg.hermes;

import bg.hermes.config.DatabaseCompactor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class HermesApplication {

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(HermesApplication.class);
        app.addListeners(new DatabaseCompactor());
        app.run(args);
    }
}
