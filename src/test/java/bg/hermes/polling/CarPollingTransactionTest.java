package bg.hermes.polling;

import bg.hermes.model.CheckType;
import bg.hermes.model.Car;
import bg.hermes.model.CarStatus;
import bg.hermes.model.User;
import bg.hermes.repository.CarRepository;
import bg.hermes.repository.CarStatusRepository;
import bg.hermes.repository.UserRepository;
import bg.hermes.service.polling.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Not @Transactional on purpose: polling sleeps and calls external services, so it must not hold a transaction
 * (and the row locks of car_statuses) open while it does; only the final save is transactional.
 */
@SpringBootTest
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:pollingtx")
class CarPollingTransactionTest {

    @Autowired
    private CarPollingService service;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private CarRepository carRepository;
    @Autowired
    private CarStatusRepository carStatusRepository;

    @MockitoBean
    private InsurancePollingClient insuranceClient;
    @MockitoBean
    private InspectionPollingClient inspectionClient;
    @MockitoBean
    private VignettePollingClient vignetteClient;
    @MockitoBean
    private ObligationsPollingClient obligationsClient;
    @MockitoBean
    private CaptchaDependenciesHealth captchaHealth;

    @AfterEach
    void cleanUp() {
        userRepository.deleteAll();
    }

    @Test
    void buildCarStatus_callsExternalServicesWithoutATransactionAndThenSavesTheStatus() {
        User user = new User();
        user.setUsername("tx");
        user.setEgn("8001010030");
        user.setEmail("tx@example.com");
        user.setPassword("x");
        Car car = new Car();
        car.setRegistrationNumber("CA1234BK");
        user.addCar(car);
        userRepository.save(user);
        Car saved = carRepository.findAll().get(0);

        AtomicBoolean transactionActive = new AtomicBoolean(true);
        when(captchaHealth.isAvailable()).thenReturn(false);
        when(insuranceClient.check(any())).thenAnswer(inv -> {
            transactionActive.set(TransactionSynchronizationManager.isActualTransactionActive());
            return new InsurancePollingClient.InsuranceResult(true, LocalDateTime.now().plusDays(5), "Ins", false, null);
        });
        when(insuranceClient.checkAt(any(), any())).thenReturn(new InsurancePollingClient.InsuranceResult(false, null, null, false, null));
        when(vignetteClient.check(any())).thenReturn(new VignettePollingClient.VignetteResult(true, LocalDateTime.now().plusDays(5), false, null));
        when(obligationsClient.check(any(), any())).thenReturn(new ObligationsPollingClient.ObligationsResult(false, null, false, null));

        service.buildCarStatus(saved);
        boolean existedAfterFirstPoll = service.buildCarStatus(saved);

        assertThat(transactionActive).isFalse();
        assertThat(existedAfterFirstPoll).isTrue();
        assertThat(carStatusRepository.findByCarId(saved.getId()))
                .hasValueSatisfying(s -> assertThat(s.check(CheckType.INSURANCE).getStatus()).isEqualTo(CarStatus.Status.VALID));
        assertThat(carStatusRepository.count()).isEqualTo(1);
    }
}
