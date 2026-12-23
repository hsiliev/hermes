package bg.hermes.service.polling;

import org.springframework.stereotype.Service;

import java.util.List;

/** Tells whether the technical inspection check can run: it needs the captcha model ({@link CaptchaSolver}); no external programs. */
@Service
public class CaptchaDependenciesHealth {

    private final CaptchaSolver solver;

    public CaptchaDependenciesHealth(CaptchaSolver solver) {
        this.solver = solver;
    }

    public boolean isAvailable() {
        return solver.isLoaded();
    }

    public List<String> missingComponents() {
        return isAvailable() ? List.of() : List.of("captcha model");
    }
}
