package bg.hermes;

import bg.hermes.model.User;
import bg.hermes.repository.UserRepository;
import bg.hermes.service.CarOptions;
import bg.hermes.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class UserServiceTest {

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @Test
    void registerUser_shouldCreateUserWithCars() {
        User user = userService.registerUser("testuser", "8001010000", "test@example.com", "password123",
                List.of("CA1234BK", "CB5678HM"));

        assertNotNull(user.getId());
        assertEquals("testuser", user.getUsername());
        assertEquals("test@example.com", user.getEmail());
        assertNotEquals("password123", user.getPassword()); // should be encoded
        assertEquals(2, user.getCars().size());
        assertEquals("CA1234BK", user.getCars().get(0).getRegistrationNumber());
        assertEquals("CB5678HM", user.getCars().get(1).getRegistrationNumber());
    }

    @Test
    void registerUser_shouldRejectDuplicateUsername() {
        userService.registerUser("testuser", "8001010001", "test1@example.com", "password123", List.of("CA1234BK"));

        assertThrows(IllegalArgumentException.class, () ->
                userService.registerUser("testuser", "8001010002", "test2@example.com", "password123", List.of("CB5678HM")));
    }

    @Test
    void registerUser_shouldRejectDuplicateEmail() {
        userService.registerUser("user1", "8001010003", "test@example.com", "password123", List.of("CA1234BK"));

        assertThrows(IllegalArgumentException.class, () ->
                userService.registerUser("user2", "8001010004", "test@example.com", "password123", List.of("CB5678HM")));
    }

    @Test
    void findByUsername_shouldReturnUser() {
        userService.registerUser("testuser", "8001010005", "test@example.com", "password123", List.of("CA1234BK"));

        var found = userService.findByUsername("testuser");
        assertTrue(found.isPresent());
        assertEquals("testuser", found.get().getUsername());
    }

    @Test
    void findByUsername_shouldReturnEmptyForNonExistent() {
        var found = userService.findByUsername("nonexistent");
        assertTrue(found.isEmpty());
    }

    @Test
    void registerUser_shouldSkipBlankRegistrationNumbers() {
        User user = userService.registerUser("testuser", "8001010006", "test@example.com", "password123",
                List.of("CA1234BK", "", "  "));

        assertEquals(1, user.getCars().size());
    }

    @Test
    void updateAccount_shouldChangeEmailAndEgn() {
        User user = userService.registerUser("testuser", "8001010007", "test@example.com", "password123", List.of("CA1234BK"));

        userService.updateAccount(user, "new@example.com", "9001010015");

        var updated = userService.findByUsername("testuser").orElseThrow();
        assertEquals("new@example.com", updated.getEmail());
        assertEquals("9001010015", updated.getEgn());
    }

    @Test
    void updateAccount_shouldRejectDuplicateEmailAndChangeNothing() {
        userService.registerUser("user1", "8001010008", "user1@example.com", "password123", List.of("CA1234BK"));
        User user2 = userService.registerUser("user2", "8001010009", "user2@example.com", "password123", List.of("CB5678HM"));

        assertThrows(IllegalArgumentException.class, () ->
                userService.updateAccount(user2, "user1@example.com", "9001010015"));

        var unchanged = userService.findByUsername("user2").orElseThrow();
        assertEquals("user2@example.com", unchanged.getEmail());
        assertEquals("8001010009", unchanged.getEgn());
    }

    @Test
    void updateAccount_shouldRejectBadEgnAndKeepTheNewEmailOut() {
        User user = userService.registerUser("testuser", "8001010010", "test@example.com", "password123", List.of("CA1234BK"));

        var error = assertThrows(IllegalArgumentException.class, () ->
                userService.updateAccount(user, "new@example.com", "78100740"));

        assertEquals("ЕГН трябва да е 10 цифри", error.getMessage());
        var unchanged = userService.findByUsername("testuser").orElseThrow();
        assertEquals("test@example.com", unchanged.getEmail());
        assertEquals("8001010010", unchanged.getEgn());
    }

    @Test
    void updateAccount_shouldRejectAnEgnOfSomeoneElse() {
        userService.registerUser("user1", "8001010011", "user1@example.com", "password123", List.of("CA1234BK"));
        User user2 = userService.registerUser("user2", "8001010012", "user2@example.com", "password123", List.of("CB5678HM"));

        assertThrows(IllegalArgumentException.class, () ->
                userService.updateAccount(user2, "other@example.com", "8001010011"));

        assertEquals("user2@example.com", userService.findByUsername("user2").orElseThrow().getEmail());
    }

    @Test
    void updateAccount_shouldAllowTheSameValues() {
        User user = userService.registerUser("testuser", "8001010013", "test@example.com", "password123", List.of("CA1234BK"));

        userService.updateAccount(user, "test@example.com", "8001010013");

        var updated = userService.findByUsername("testuser").orElseThrow();
        assertEquals("test@example.com", updated.getEmail());
        assertEquals("8001010013", updated.getEgn());
    }

    @Test
    void updateCars_shouldReplaceCars() {
        User user = userService.registerUser("testuser", "8001010011", "test@example.com", "password123",
                List.of("CA1234BK", "CB5678HM"));

        userService.updateCars(user, List.of("PB9999AA", "CT1111BB"));

        var updated = userService.findByUsername("testuser").orElseThrow();
        assertEquals(2, updated.getCars().size());
        assertEquals("PB9999AA", updated.getCars().get(0).getRegistrationNumber());
        assertEquals("CT1111BB", updated.getCars().get(1).getRegistrationNumber());
    }

    @Test
    void updateCars_shouldSkipBlankEntries() {
        User user = userService.registerUser("testuser", "8001010012", "test@example.com", "password123", List.of("CA1234BK"));

        userService.updateCars(user, List.of("PB9999AA", "", "  "));

        var updated = userService.findByUsername("testuser").orElseThrow();
        assertEquals(1, updated.getCars().size());
        assertEquals("PB9999AA", updated.getCars().get(0).getRegistrationNumber());
    }

    @Test
    void updateCars_shouldStoreSkipVignetteFlagPerCar() {
        User user = userService.registerUser("testuser", "8001010013", "test@example.com", "password123", List.of("CA1234BK"));

        userService.updateCars(user, List.of("CA1234BK", "PB9999AA"), List.of(true, false));

        var updated = userService.findByUsername("testuser").orElseThrow();
        assertEquals(2, updated.getCars().size());
        assertTrue(updated.getCars().get(0).isSkipVignetteCheck());
        assertFalse(updated.getCars().get(1).isSkipVignetteCheck());

        userService.updateCars(updated, List.of("CA1234BK", "PB9999AA"));

        var reset = userService.findByUsername("testuser").orElseThrow();
        assertFalse(reset.getCars().get(0).isSkipVignetteCheck());
    }

    @Test
    void registerUser_shouldNormalizeRegistrationNumbers() {
        User user = userService.registerUser("testuser", "8001010011", "test@example.com", "password123",
                List.of("cb 0001tt", "CB-0003 PP"));

        assertEquals(List.of("CB0001TT", "CB0003PP"),
                user.getCars().stream().map(c -> c.getRegistrationNumber()).toList());
    }

    @Test
    void registerUser_shouldSkipDuplicateRegistrationNumbers() {
        User user = userService.registerUser("testuser", "8001010012", "test@example.com", "password123",
                List.of("CB0001TT", "CB 0001TT"));

        assertEquals(1, user.getCars().size());
    }

    @Test
    void updateCars_shouldNormalizeAndKeepExistingCar() {
        User user = userService.registerUser("testuser", "8001010013", "test@example.com", "password123",
                List.of("CB0001TT"));
        Long carId = user.getCars().get(0).getId();

        userService.updateCars(user, List.of("CB 0001TT"));

        assertEquals(1, user.getCars().size());
        assertEquals("CB0001TT", user.getCars().get(0).getRegistrationNumber());
        assertEquals(carId, user.getCars().get(0).getId());
    }

    @Test
    void registerUser_shouldStoreCyrillicPlatesAsLatin() {
        User user = userService.registerUser("testuser", "8001010014", "test@example.com", "password123",
                List.of("СВ 0001 ТТ"));

        assertEquals("CB0001TT", user.getCars().get(0).getRegistrationNumber());
    }

    @Test
    void updateCars_shouldRejectAnInvalidPlateAndKeepTheCars() {
        User user = userService.registerUser("testuser", "8001010015", "test@example.com", "password123",
                List.of("CB0001TT"));

        assertThrows(IllegalArgumentException.class, () ->
                userService.updateCars(user, List.of("CB0001TT", "CB#0003")));

        assertEquals(List.of("CB0001TT"), user.getCars().stream().map(c -> c.getRegistrationNumber()).toList());
    }

    @Test
    void updateProfile_savesTheAccountAndTheCarsTogether() {
        User user = userService.registerUser("testuser", "8001010020", "test@example.com", "password123", List.of("CB0001TT"));

        userService.updateProfile(user, "new@example.com", "9001010015", List.of("CB 0001TT", "PB0004KA"),
                List.of(new CarOptions(false, true, false), new CarOptions(true, false, true)));

        var updated = userService.findByUsername("testuser").orElseThrow();
        assertEquals("new@example.com", updated.getEmail());
        assertEquals("9001010015", updated.getEgn());
        assertEquals(List.of("CB0001TT", "PB0004KA"), updated.getCars().stream().map(c -> c.getRegistrationNumber()).toList());
        assertEquals(List.of(false, true), updated.getCars().stream().map(c -> c.isSkipVignetteCheck()).toList());
        assertEquals(List.of(true, false), updated.getCars().stream().map(c -> c.isSkipSofiaChecks()).toList());
        assertEquals(List.of(false, true), updated.getCars().stream().map(c -> c.isZoneSticker()).toList());
    }

    @Test
    void updateProfile_aBadPlateChangesNothing_notEvenTheEmail() {
        User user = userService.registerUser("testuser", "8001010021", "test@example.com", "password123", List.of("CB0001TT"));

        assertThrows(IllegalArgumentException.class, () ->
                userService.updateProfile(user, "new@example.com", "9001010015", List.of("CB#0003"), List.of(CarOptions.DEFAULT)));

        var unchanged = userService.findByUsername("testuser").orElseThrow();
        assertEquals("test@example.com", unchanged.getEmail());
        assertEquals("8001010021", unchanged.getEgn());
        assertEquals(List.of("CB0001TT"), unchanged.getCars().stream().map(c -> c.getRegistrationNumber()).toList());
    }

    @Test
    void updateProfile_aTakenEmailChangesNoCars() {
        userService.registerUser("user1", "8001010022", "user1@example.com", "password123", List.of("CA1234BK"));
        User user2 = userService.registerUser("user2", "8001010023", "user2@example.com", "password123", List.of("CB5678HM"));

        assertThrows(IllegalArgumentException.class, () ->
                userService.updateProfile(user2, "user1@example.com", "8001010023", List.of("PB0004KA"), List.of(CarOptions.DEFAULT)));

        assertEquals(List.of("CB5678HM"), userService.findByUsername("user2").orElseThrow().getCars().stream()
                .map(c -> c.getRegistrationNumber()).toList());
    }
}
