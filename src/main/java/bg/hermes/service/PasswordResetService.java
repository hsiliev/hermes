package bg.hermes.service;

import bg.hermes.model.PasswordResetToken;
import bg.hermes.model.User;
import bg.hermes.repository.PasswordResetTokenRepository;
import bg.hermes.service.notification.NotificationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
public class PasswordResetService {

    private final PasswordResetTokenRepository tokenRepository;
    private final UserService userService;
    private final NotificationService notificationService;

    @Value("${hermes.password-reset.token-expiry-hours:24}")
    private int tokenExpiryHours;

    // Base URL for password reset links. Uses only hermes.base-url with a safe default.
    @Value("${hermes.base-url:http://localhost:8080}")
    private String baseUrl;

    public PasswordResetService(PasswordResetTokenRepository tokenRepository,
                                UserService userService,
                                NotificationService notificationService) {
        this.tokenRepository = tokenRepository;
        this.userService = userService;
        this.notificationService = notificationService;
    }

    @Transactional
    public void createPasswordResetToken(String email) {
        Optional<User> userOptional = userService.findByEmail(email);
        if (userOptional.isEmpty()) {
            return;
        }

        User user = userOptional.get();
        tokenRepository.deleteByUserId(user.getId());

        String token = UUID.randomUUID().toString();
        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setToken(token);
        resetToken.setUser(user);
        resetToken.setExpiryDate(LocalDateTime.now().plusHours(tokenExpiryHours));
        tokenRepository.save(resetToken);

        String resetLink = baseUrl + "/reset-password?token=" + token;
        notificationService.sendPasswordResetEmail(user.getEmail(), resetLink);
    }

    @Transactional
    public Optional<User> validateTokenAndGetUser(String token) {
        return tokenRepository.findByToken(token)
                .filter(t -> !t.isExpired())
                .map(PasswordResetToken::getUser);
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {
        PasswordResetToken resetToken = tokenRepository.findByToken(token)
                .orElseThrow(() -> new IllegalArgumentException("Invalid token"));

        if (resetToken.isExpired()) {
            throw new IllegalArgumentException("Token has expired");
        }

        userService.updatePassword(resetToken.getUser(), newPassword);
        tokenRepository.delete(resetToken);
    }
}
