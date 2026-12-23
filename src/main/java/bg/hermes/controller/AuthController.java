package bg.hermes.controller;

import bg.hermes.service.PasswordResetService;
import bg.hermes.service.UserService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
public class AuthController {

    private final UserService userService;
    private final PasswordResetService passwordResetService;

    public AuthController(UserService userService, PasswordResetService passwordResetService) {
        this.userService = userService;
        this.passwordResetService = passwordResetService;
    }

    @GetMapping("/")
    public String home() {
        return "redirect:/dashboard";
    }

    @GetMapping("/login")
    public String loginPage() {
        return "login";
    }

    @GetMapping("/register")
    public String registerPage() {
        return "register";
    }

    @PostMapping("/register")
    public String register(@RequestParam String username,
                           @RequestParam String egn,
                           @RequestParam String email,
                           @RequestParam String password,
                           @RequestParam String confirmPassword,
                           @RequestParam List<String> registrationNumbers,
                           RedirectAttributes redirectAttributes,
                           Model model) {
        if (!password.equals(confirmPassword)) {
            model.addAttribute("error", "Паролите не съвпадат");
            model.addAttribute("username", username);
            model.addAttribute("egn", egn);
            model.addAttribute("email", email);
            model.addAttribute("registrationNumbers", registrationNumbers);
            return "register";
        }

        try {
            userService.registerUser(username, egn, email, password, registrationNumbers);
            redirectAttributes.addFlashAttribute("success", "Регистрацията е успешна. Моля, влезте в профила си.");
            return "redirect:/login";
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("username", username);
            model.addAttribute("egn", egn);
            model.addAttribute("email", email);
            model.addAttribute("registrationNumbers", registrationNumbers);
            return "register";
        }
    }

    @GetMapping("/forgot-password")
    public String forgotPasswordPage() {
        return "forgot-password";
    }

    @PostMapping("/forgot-password")
    public String forgotPassword(@RequestParam String email, RedirectAttributes redirectAttributes) {
        passwordResetService.createPasswordResetToken(email);
        redirectAttributes.addFlashAttribute("success",
                "Ако имейлът съществува в системата, ще получите линк за възстановяване на паролата.");
        return "redirect:/forgot-password";
    }

    @GetMapping("/reset-password")
    public String resetPasswordPage(@RequestParam String token, Model model) {
        var user = passwordResetService.validateTokenAndGetUser(token);
        if (user.isEmpty()) {
            model.addAttribute("error", "Невалиден или изтекъл линк за възстановяване на парола.");
            return "forgot-password";
        }
        model.addAttribute("token", token);
        return "reset-password";
    }

    @PostMapping("/reset-password")
    public String resetPassword(@RequestParam String token,
                                @RequestParam String password,
                                @RequestParam String confirmPassword,
                                RedirectAttributes redirectAttributes) {
        if (!password.equals(confirmPassword)) {
            redirectAttributes.addFlashAttribute("error", "Паролите не съвпадат");
            return "redirect:/reset-password?token=" + token;
        }

        try {
            passwordResetService.resetPassword(token, password);
            redirectAttributes.addFlashAttribute("success", "Паролата е променена успешно. Моля, влезте с новата парола.");
            return "redirect:/login";
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/forgot-password";
        }
    }
}
