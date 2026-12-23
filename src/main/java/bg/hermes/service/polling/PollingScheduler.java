package bg.hermes.service.polling;

import bg.hermes.model.Car;
import bg.hermes.repository.CarRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

/** Queues every car for polling once a day and when the application starts inside the polling window. */
@Component
public class PollingScheduler {

    private static final Logger log = LoggerFactory.getLogger(PollingScheduler.class);

    private final CarRepository carRepository;
    private final PollingQueue queue;
    private final PollingWindow window;

    public PollingScheduler(CarRepository carRepository, PollingQueue queue, PollingWindow window) {
        this.carRepository = carRepository;
        this.queue = queue;
        this.window = window;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        if (window.isOpen()) {
            log.info("Application started within polling hours, queueing the cars");
            pollAllCars();
        } else {
            log.info("Application started outside polling hours (08:00-18:00), skipping initial poll");
        }
    }

    @Scheduled(cron = "${hermes.polling.cron}", zone = PollingWindow.ZONE_ID)
    public void pollAllCars() {
        if (!window.isOpen()) {
            log.debug("Outside polling hours (08:00-18:00), skipping");
            return;
        }
        List<Long> ids = carRepository.findAll().stream().map(Car::getId).toList();
        log.info("Queueing {} cars for the scheduled status polling", ids.size());
        queue.submit(ids, true);
    }

    /** A wheel clamp or a tow cannot wait for the daily poll: every two hours, at any hour. */
    @Scheduled(fixedRateString = "${hermes.polling.frequent-minutes:120}", initialDelayString = "${hermes.polling.frequent-initial-delay-minutes:5}",
            timeUnit = TimeUnit.MINUTES)
    public void pollClampAndTowing() {
        List<Long> ids = carRepository.findAll().stream().map(Car::getId).toList();
        log.info("Queueing {} cars for the clamp and towing check", ids.size());
        queue.submitFrequent(ids);
    }
}
