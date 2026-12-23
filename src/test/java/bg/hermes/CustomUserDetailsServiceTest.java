package bg.hermes;

import bg.hermes.model.User;
import bg.hermes.repository.UserRepository;
import bg.hermes.service.CustomUserDetailsService;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomUserDetailsServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final CustomUserDetailsService service = new CustomUserDetailsService(userRepository);

    private User user() {
        User user = new User();
        user.setUsername("ivan");
        user.setEmail("ivan@example.com");
        user.setPassword("hash");
        return user;
    }

    @Test
    void loadUserByUsername_shouldFindByUsername() {
        when(userRepository.findByUsername("ivan")).thenReturn(Optional.of(user()));

        UserDetails details = service.loadUserByUsername("ivan");

        assertEquals("ivan", details.getUsername());
        verify(userRepository, never()).findByEmail(any());
    }

    @Test
    void loadUserByUsername_shouldFallBackToEmail() {
        when(userRepository.findByUsername("ivan@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("ivan@example.com")).thenReturn(Optional.of(user()));

        UserDetails details = service.loadUserByUsername("ivan@example.com");

        assertEquals("ivan", details.getUsername());
        assertEquals("hash", details.getPassword());
    }

    @Test
    void loadUserByUsername_shouldThrowWhenNotFound() {
        when(userRepository.findByUsername("missing")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("missing")).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class, () -> service.loadUserByUsername("missing"));
    }
}
