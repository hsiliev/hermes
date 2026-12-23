package bg.hermes.controller;

import bg.hermes.model.Car;
import bg.hermes.model.User;
import bg.hermes.repository.CarRepository;
import bg.hermes.service.UserService;
import bg.hermes.service.polling.CaptchaDependenciesHealth;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

@Controller
public class DashboardController {

    private final UserService userService;
    private final CarRepository carRepository;
    private final CaptchaDependenciesHealth captchaHealth;

    @Value("${hermes.notification.days-before-expiry:14}")
    private int daysBeforeExpiry;

    public DashboardController(UserService userService, CarRepository carRepository, CaptchaDependenciesHealth captchaHealth) {
        this.userService = userService;
        this.carRepository = carRepository;
        this.captchaHealth = captchaHealth;
    }

    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal UserDetails userDetails, Model model) {
        User user = userService.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalStateException("User not found"));

        List<Car> cars = carRepository.findByOwnerId(user.getId());
        model.addAttribute("user", user);
        LocalDateTime now = LocalDateTime.now();
        // most attention first; sorted() is stable, so cars that are equal keep the order they were added in
        model.addAttribute("cars", cars.stream().map(car -> CarView.of(car, now, daysBeforeExpiry))
                .sorted(Comparator.comparingLong(CarView::attention).reversed()).toList());
        model.addAttribute("captchaDepsMissing", !captchaHealth.isAvailable());
        return "dashboard";
    }
}
