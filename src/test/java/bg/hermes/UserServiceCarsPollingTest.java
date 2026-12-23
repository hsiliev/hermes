package bg.hermes;

import bg.hermes.model.User;
import bg.hermes.repository.UserRepository;
import bg.hermes.service.UserService;
import bg.hermes.service.polling.CarStatusService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Not @Transactional on purpose: the cars update must really commit, because polling is expected to run afterwards.
 */
@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:carspolling",
        "hermes.cars.update.polling.enabled=true"
})
class UserServiceCarsPollingTest {

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private CarStatusService carStatusService;

    @AfterEach
    void cleanUp() {
        userRepository.deleteAll();
    }

    @Test
    void updateCars_shouldPollNewCarsOutsideTheUpdateTransaction() {
        User user = userService.registerUser("poller", "8001010020", "poller@example.com", "password123",
                List.of("CA1234BK"));
        AtomicBoolean pollingRanInTransaction = new AtomicBoolean(true);
        doAnswer(inv -> {
            pollingRanInTransaction.set(TransactionSynchronizationManager.isActualTransactionActive());
            return null;
        }).when(carStatusService).pollAndNotify(any());

        userService.updateCars(user, List.of("CA1234BK", "CB 0001TT"));

        verify(carStatusService, timeout(5000)).pollAndNotify(argThat(car -> car.getRegistrationNumber().equals("CB0001TT")));
        verify(carStatusService, times(1)).pollAndNotify(any()); // the already known car is not polled again
        assertFalse(pollingRanInTransaction.get(), "polling must not hold the update transaction (and its row locks) open");
    }
}
