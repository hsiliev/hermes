package bg.hermes.controller;

import bg.hermes.model.User;
import bg.hermes.service.CarOptions;
import bg.hermes.service.UserService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.List;

@Controller
public class ProfileController {

    private final UserService userService;

    public ProfileController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/profile")
    public String profile(@AuthenticationPrincipal UserDetails userDetails, Model model) {
        User user = userService.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalStateException("User not found"));

        model.addAttribute("user", user);
        return "profile";
    }

    /** The one save of the profile page: cars, email and ЕГН together; one bad value saves nothing. */
    @PostMapping("/profile")
    public String saveProfile(@AuthenticationPrincipal UserDetails userDetails,
                              @RequestParam String email,
                              @RequestParam String egn,
                              @RequestParam List<String> registrationNumbers,
                              @RequestParam(required = false) List<Boolean> skipVignetteChecks,
                              @RequestParam(required = false) List<Boolean> skipSofiaChecks,
                              @RequestParam(required = false) List<Boolean> zoneStickers,
                              RedirectAttributes redirectAttributes) {
        User user = userService.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalStateException("User not found"));

        try {
            List<CarOptions> options = new ArrayList<>();
            for (int i = 0; i < registrationNumbers.size(); i++) {
                options.add(CarOptions.at(i, skipVignetteChecks, skipSofiaChecks, zoneStickers));
            }
            userService.updateProfile(user, email, egn, registrationNumbers, options);
            redirectAttributes.addFlashAttribute("success", "Профилът е запазен.");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/profile";
    }
}
