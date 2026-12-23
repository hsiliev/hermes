package bg.hermes.service.polling;

import bg.hermes.model.Car;
import bg.hermes.service.notification.NotificationService;
import org.springframework.stereotype.Service;

@Service
public class CarStatusService {

    private final CarPollingService carPollingService;
    private final NotificationService notificationService;

    public CarStatusService(CarPollingService carPollingService,
                            NotificationService notificationService) {
         this.carPollingService = carPollingService;
         this.notificationService = notificationService;
     }

    public void pollAndNotify(Car car) {
        boolean existed = carPollingService.buildCarStatus(car);

        notificationService.notifyFixedServices(car);

        if (existed) {
            notificationService.notifyCarOwner(car);
        } else {
            notificationService.sendFirstSuccessfulPollEmail(car);
        }
    }

    /** The two-hour poll: tells the owner at once when a clamp or a tow is found, and when it is gone. */
    public void pollFrequentAndNotify(Car car) {
        boolean newFinding = carPollingService.checkClampAndTowing(car);

        notificationService.notifyFixedServices(car);

        if (newFinding) {
            notificationService.notifyCarOwner(car);
        }
    }
}
