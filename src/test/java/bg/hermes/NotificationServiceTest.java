package bg.hermes;

import bg.hermes.model.CheckType;
import bg.hermes.model.Car;
import bg.hermes.model.CarStatus;
import bg.hermes.model.User;
import bg.hermes.service.notification.EmailService;
import bg.hermes.service.notification.NotificationService;
import bg.hermes.repository.CarStatusRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class NotificationServiceTest {

    private EmailService emailService;
    private NotificationService notificationService;
    private CarStatusRepository carStatusRepository;

    @BeforeEach
    void setUp() {
        emailService = mock(EmailService.class);
        org.mockito.Mockito.when(emailService.send(anyString(), anyString(), anyString(), anyString())).thenReturn(true);
        carStatusRepository = mock(CarStatusRepository.class);
        notificationService = new NotificationService(emailService, carStatusRepository, new bg.hermes.service.notification.EmailRenderer());
    }

    @Test
    void notifyCarOwner_shouldSendEmail_whenNotificationsExistAndEmailPresent() {
        // Arrange
        User owner = new User();
        owner.setEmail("user@example.com");

        Car car = new Car();
        car.setRegistrationNumber("CA1234AB");
        car.setOwner(owner);

        CarStatus status = new CarStatus();
        status.check(CheckType.INSURANCE).setStatus(bg.hermes.model.CarStatus.Status.INVALID); // triggers a notification line
        car.setStatus(status);

        // Act
        notificationService.notifyCarOwner(car);

        // Assert
        verify(emailService, times(1))
                .send(eq("user@example.com"), eq("Хермес ⚚ - Напомняне за автомобил"), contains("Застраховка ГО липсва"), contains("Застраховка ГО липсва"));
        verifyNoMoreInteractions(emailService);
    }

    @Test
    void notifyCarOwner_shouldNotSendEmail_onErrorOrUnknownStatuses_beforeFiveFailures() {
        // Arrange
        User owner = new User();
        owner.setEmail("user@example.com");

        Car car = new Car();
        car.setRegistrationNumber("CA9999ZZ");
        car.setOwner(owner);

        CarStatus status = new CarStatus();
        // ERROR/UNKNOWN should not immediately generate lines; also below 5 failures
        status.check(CheckType.INSURANCE).setStatus(bg.hermes.model.CarStatus.Status.ERROR);
        status.check(CheckType.INSPECTION).setStatus(null); // UNKNOWN
        status.check(CheckType.VIGNETTE).setStatus(bg.hermes.model.CarStatus.Status.ERROR);
        status.check(CheckType.OBLIGATIONS).setStatus(null); // UNKNOWN
        status.check(CheckType.INSURANCE).setFailureCount(3);
        status.check(CheckType.INSPECTION).setFailureCount(0);
        status.check(CheckType.VIGNETTE).setFailureCount(4);
        status.check(CheckType.OBLIGATIONS).setFailureCount(1);
        car.setStatus(status);

        // Act
        notificationService.notifyCarOwner(car);

        // Assert: no email is sent because there are no INVALID/expiring items and failures < 5
        verifyNoInteractions(emailService);
    }

    @Test
    void notifyCarOwner_shouldSendEmail_whenAServiceHasBeenFailingForFiveDays() {
        // Arrange
        User owner = new User();
        owner.setEmail("user@example.com");

        Car car = new Car();
        car.setRegistrationNumber("CA5555AA");
        car.setOwner(owner);

        CarStatus status = new CarStatus();
        // Keep statuses ERROR/UNKNOWN so no other lines appear, but set failure threshold to 5
        status.check(CheckType.INSURANCE).setStatus(bg.hermes.model.CarStatus.Status.ERROR);
        status.check(CheckType.INSURANCE).failed("x", java.time.LocalDateTime.now().minusDays(5)); // triggers the warning
        car.setStatus(status);

        // Act
        notificationService.notifyCarOwner(car);

        // Assert: email is sent and contains the special 5-failures warning line
        verify(emailService, times(1))
                .send(eq("user@example.com"), eq("Хермес ⚚ - Напомняне за автомобил"),
                        contains("Внимание: не успяхме да проверим застраховка ГО от 5 дни"), contains("от 5 дни"));
        verifyNoMoreInteractions(emailService);
    }

    @Test
    void notifyCarOwner_shouldNotSendEmail_whenNoNotifications() {
        // Arrange
        User owner = new User();
        owner.setEmail("user@example.com");

        Car car = new Car();
        car.setRegistrationNumber("CA1234AB");
        car.setOwner(owner);

        CarStatus status = new CarStatus();
        status.check(CheckType.INSURANCE).setStatus(bg.hermes.model.CarStatus.Status.VALID);
        status.check(CheckType.INSPECTION).setStatus(bg.hermes.model.CarStatus.Status.VALID);
        status.check(CheckType.VIGNETTE).setStatus(bg.hermes.model.CarStatus.Status.VALID);
        status.check(CheckType.OBLIGATIONS).setStatus(bg.hermes.model.CarStatus.Status.VALID);
        // Expiry dates far in the future so no warnings are generated
        status.setExpiry(CheckType.INSURANCE, java.time.LocalDateTime.now().plusYears(5));
        status.setExpiry(CheckType.INSPECTION, java.time.LocalDateTime.now().plusYears(5));
        status.setExpiry(CheckType.VIGNETTE, java.time.LocalDateTime.now().plusYears(5));
        car.setStatus(status);

        // Act
        notificationService.notifyCarOwner(car);

        // Assert
        verifyNoInteractions(emailService);
    }

    @Test
    void sendPasswordResetEmail_shouldDelegateToEmailService() {
        // Act
        notificationService.sendPasswordResetEmail("user@example.com", "http://reset/link");

        // Assert
        verify(emailService).send(eq("user@example.com"), eq("Хермес ⚚ - Възстановяване на парола"), contains("http://reset/link"), contains("href=\"http://reset/link\""));
        verifyNoMoreInteractions(emailService);
    }

    @Test
    void sendFirstSuccessfulPollEmail_shouldSkip_whenOwnerEmailMissing() {
        // Arrange
        User owner = new User();
        owner.setEmail("");
        Car car = new Car();
        car.setOwner(owner);
        car.setRegistrationNumber("CA0000AA");

        // Act
        notificationService.sendFirstSuccessfulPollEmail(car);

        // Assert
        verifyNoInteractions(emailService);
    }

    @Test
    void sendFirstSuccessfulPollEmail_shouldDelegate_whenOwnerEmailPresent() {
        // Arrange
        User owner = new User();
        owner.setEmail("user@example.com");
        Car car = new Car();
        car.setOwner(owner);
        car.setRegistrationNumber("CA0000AA");

        CarStatus status = new CarStatus();
        status.check(CheckType.INSURANCE).setStatus(bg.hermes.model.CarStatus.Status.INVALID); // ensures body includes some notification lines
        car.setStatus(status);

        // Act
        notificationService.sendFirstSuccessfulPollEmail(car);

        // Assert
        verify(emailService).send(eq("user@example.com"), eq("Хермес ⚚ - Успешна първа проверка"), anyString(), contains("<html"));
        verifyNoMoreInteractions(emailService);
    }

    @Test
    void notifyCarOwner_shouldOmitVignette_whenVignetteCheckSkipped() {
        User owner = new User();
        owner.setEmail("user@example.com");

        Car car = new Car();
        car.setRegistrationNumber("CA1234AB");
        car.setOwner(owner);
        car.setSkipVignetteCheck(true);

        CarStatus status = new CarStatus();
        status.check(CheckType.INSURANCE).setStatus(CarStatus.Status.INVALID);
        status.check(CheckType.VIGNETTE).setStatus(CarStatus.Status.INVALID);
        status.check(CheckType.VIGNETTE).setFailureCount(5);
        car.setStatus(status);

        notificationService.notifyCarOwner(car);

        var body = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(emailService).send(eq("user@example.com"), anyString(), body.capture(), contains("<html"));
        org.assertj.core.api.Assertions.assertThat(body.getValue())
                .contains("Застраховка ГО липсва")
                .doesNotContainIgnoringCase("винетка");
        org.assertj.core.api.Assertions.assertThat(status.check(CheckType.VIGNETTE).isNotifiedInvalid()).isFalse();
    }

    @Test
    void notifyCarOwner_shouldNotSendEmail_whenOnlyVignetteIsInvalidAndCheckSkipped() {
        User owner = new User();
        owner.setEmail("user@example.com");

        Car car = new Car();
        car.setRegistrationNumber("CA1234AB");
        car.setOwner(owner);
        car.setSkipVignetteCheck(true);

        CarStatus status = new CarStatus();
        status.check(CheckType.VIGNETTE).setStatus(CarStatus.Status.INVALID);
        car.setStatus(status);

        notificationService.notifyCarOwner(car);

        verifyNoInteractions(emailService);
    }

    @Test
    void notifyFixedServices_sendsTheFixEmailAndClearsTheFlagsOfServicesThatAreValidAgain() {
        User owner = new User();
        owner.setEmail("user@example.com");
        Car car = new Car();
        car.setRegistrationNumber("CA1234AB");
        car.setOwner(owner);
        CarStatus status = new CarStatus();
        status.check(CheckType.INSURANCE).setStatus(CarStatus.Status.VALID);
        status.check(CheckType.INSURANCE).setNotifiedInvalid(true);
        status.check(CheckType.INSPECTION).setStatus(CarStatus.Status.INVALID);   // still a problem: stays flagged
        status.check(CheckType.INSPECTION).setNotifiedInvalid(true);
        car.setStatus(status);

        notificationService.notifyFixedServices(car);

        assertThat(status.check(CheckType.INSURANCE).isNotifiedInvalid()).isFalse();
        assertThat(status.check(CheckType.INSPECTION).isNotifiedInvalid()).isTrue();
        verify(carStatusRepository).save(status);
        var body = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(emailService).send(eq("user@example.com"), eq("Хермес ⚚ - Проблемът е отстранен"), body.capture(), contains("<html"));
        assertThat(body.getValue()).contains("Застраховка ГО вече е валидна").doesNotContain("Технически преглед");
    }

    @Test
    void notifyFixedServices_ignoresTheVignetteWhenItIsSwitchedOffForTheCar() {
        User owner = new User();
        owner.setEmail("user@example.com");
        Car car = new Car();
        car.setOwner(owner);
        car.setSkipVignetteCheck(true);
        CarStatus status = new CarStatus();
        status.check(CheckType.VIGNETTE).setStatus(CarStatus.Status.VALID);
        status.check(CheckType.VIGNETTE).setNotifiedInvalid(true);
        car.setStatus(status);

        notificationService.notifyFixedServices(car);

        verifyNoInteractions(emailService, carStatusRepository);
    }

    @Test
    void notifyFixedServices_doesNothingWhenNothingWasFlagged() {
        Car car = new Car();
        car.setStatus(new CarStatus());

        notificationService.notifyFixedServices(car);
        car.setStatus(null);
        notificationService.notifyFixedServices(car);

        verifyNoInteractions(emailService, carStatusRepository);
    }

    @Test
    void notifyCarOwner_reportsFinesClampAndTowing() {
        User owner = new User();
        owner.setEmail("user@example.com");
        Car car = new Car();
        car.setRegistrationNumber("CB1234AB");
        car.setOwner(owner);
        CarStatus status = new CarStatus();
        status.check(CheckType.FINES).setStatus(CarStatus.Status.INVALID);
        status.setDescription(CheckType.FINES, "1 глоба, общо 50.00 €: №1");
        status.check(CheckType.CLAMP).setStatus(CarStatus.Status.INVALID);
        status.setDescription(CheckType.CLAMP, "Автомобилът е със скоба");
        status.check(CheckType.TOWING).setStatus(CarStatus.Status.INVALID);
        status.setDescription(CheckType.TOWING, "Автомобилът е репатриран");
        car.setStatus(status);

        notificationService.notifyCarOwner(car);

        verify(emailService).send(eq("user@example.com"), anyString(),
                org.mockito.ArgumentMatchers.argThat(text -> text.contains("Глоби в София: 1 глоба, общо 50.00 €: №1")
                        && text.contains("Автомобилът е със скоба") && text.contains("Автомобилът е репатриран")),
                anyString());
    }

    @Test
    void aRenewedInsurance_isAnnouncedOnceAndNotRemindedAgain() {
        User owner = new User();
        owner.setEmail("user@example.com");
        Car car = new Car();
        car.setRegistrationNumber("CA1234AB");
        car.setOwner(owner);
        CarStatus status = new CarStatus();
        status.check(CheckType.INSURANCE).setStatus(bg.hermes.model.CarStatus.Status.VALID);
        status.setExpiry(CheckType.INSURANCE, java.time.LocalDateTime.now().plusDays(5));
        status.setInsuranceRenewal(new CarStatus.Renewal(java.time.LocalDateTime.now().plusDays(370), "New Ins"));
        car.setStatus(status);
        org.springframework.test.util.ReflectionTestUtils.setField(notificationService, "daysBeforeExpiry", 14);

        notificationService.notifyCarOwner(car);
        notificationService.notifyCarOwner(car);

        verify(emailService, times(1))
                .send(eq("user@example.com"), anyString(), contains("намерихме нова полица без прекъсване (New Ins)"),
                        contains("Не е нужно да правите нищо."));
        verifyNoMoreInteractions(emailService);
        assertThat(status.isInsuranceRenewalNotified()).isTrue();
        verify(carStatusRepository).save(status);
    }

    @Test
    void aRenewalMailThatCouldNotBeSent_isTriedAgain() {
        User owner = new User();
        owner.setEmail("user@example.com");
        Car car = new Car();
        car.setRegistrationNumber("CA1234AB");
        car.setOwner(owner);
        CarStatus status = new CarStatus();
        status.check(CheckType.INSURANCE).setStatus(bg.hermes.model.CarStatus.Status.VALID);
        status.setExpiry(CheckType.INSURANCE, java.time.LocalDateTime.now().plusDays(5));
        status.setInsuranceRenewal(new CarStatus.Renewal(java.time.LocalDateTime.now().plusDays(370), "New Ins"));
        car.setStatus(status);
        org.springframework.test.util.ReflectionTestUtils.setField(notificationService, "daysBeforeExpiry", 14);
        org.mockito.Mockito.when(emailService.send(anyString(), anyString(), anyString(), anyString())).thenReturn(false);

        notificationService.notifyCarOwner(car);

        assertThat(status.isInsuranceRenewalNotified()).isFalse();
    }

    @Test
    void aReportedProblemIsRememberedOnce() {
        User owner = new User();
        owner.setEmail("user@example.com");
        Car car = new Car();
        car.setRegistrationNumber("CA1234AB");
        car.setOwner(owner);
        CarStatus status = new CarStatus();
        status.check(CheckType.INSURANCE).setStatus(bg.hermes.model.CarStatus.Status.INVALID);
        car.setStatus(status);

        notificationService.notifyCarOwner(car);
        notificationService.notifyCarOwner(car);

        assertThat(status.check(CheckType.INSURANCE).isNotifiedInvalid()).isTrue();
        verify(carStatusRepository, times(1)).save(status);
    }
}
