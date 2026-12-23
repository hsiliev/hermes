package bg.hermes.polling;

import bg.hermes.model.Car;
import bg.hermes.service.notification.NotificationService;
import bg.hermes.service.polling.CarPollingService;
import bg.hermes.service.polling.CarStatusService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CarStatusServiceTest {

    private CarPollingService carPollingService;
    private NotificationService notificationService;

    private CarStatusService service;

    @BeforeEach
    void setUp() {
        carPollingService = mock(CarPollingService.class);
        notificationService = mock(NotificationService.class);
        service = new CarStatusService(carPollingService, notificationService);
    }

    @Test
    void pollAndNotify_sendsNotifyCarOwner_whenStatusExisted() {
        Car car = new Car();
        car.setRegistrationNumber("CA1111AA");

        when(carPollingService.buildCarStatus(car)).thenReturn(true);

        service.pollAndNotify(car);

        verify(notificationService).notifyFixedServices(car);
        verify(notificationService).notifyCarOwner(car);
        verify(notificationService, never()).sendFirstSuccessfulPollEmail(any());
    }

    @Test
    void pollAndNotify_sendsFirstSuccessfulEmail_whenNewStatusCreated() {
        Car car = new Car();
        car.setRegistrationNumber("CA2222BB");

        when(carPollingService.buildCarStatus(car)).thenReturn(false);

        service.pollAndNotify(car);

        verify(notificationService).sendFirstSuccessfulPollEmail(car);
        verify(notificationService, never()).notifyCarOwner(any());
    }

    @Test
    void pollFrequentAndNotify_tellsTheOwnerOnlyOfANewFinding() {
        Car car = new Car();
        when(carPollingService.checkClampAndTowing(car)).thenReturn(true);

        service.pollFrequentAndNotify(car);

        verify(notificationService).notifyFixedServices(car);
        verify(notificationService).notifyCarOwner(car);
    }

    @Test
    void pollFrequentAndNotify_staysQuietWhenNothingIsNew() {
        Car car = new Car();
        when(carPollingService.checkClampAndTowing(car)).thenReturn(false);

        service.pollFrequentAndNotify(car);

        verify(notificationService).notifyFixedServices(car);
        verify(notificationService, never()).notifyCarOwner(any());
    }
}
