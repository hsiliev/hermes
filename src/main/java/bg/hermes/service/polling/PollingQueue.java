package bg.hermes.service.polling;

import bg.hermes.model.Car;
import bg.hermes.repository.CarRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Every poll of the external services goes through this queue: one worker takes one car at a time, so the
 * delays between requests (which keep Hermes under the services' rate limits) hold however many triggers fire
 * at once (the daily schedule, a restart, a user adding a car).
 * <p>
 * A car that is already waiting is not queued twice, and a car checked within the last
 * {@code hermes.polling.min-interval-minutes} is not polled again.
 */
@Service
public class PollingQueue {

    private static final Logger log = LoggerFactory.getLogger(PollingQueue.class);

    private final CarRepository carRepository;
    private final CarStatusService carStatusService;
    private final PollingWindow window;
    private final Duration minInterval;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "car-polling");
        thread.setDaemon(true);
        return thread;
    });

    /** Car id to "only inside the polling window", for the cars that are waiting for the worker. */
    private final Map<Long, Boolean> waiting = new ConcurrentHashMap<>();

    /** Car ids waiting for the two-hour clamp and towing check. */
    private final Set<Long> waitingFrequent = ConcurrentHashMap.newKeySet();

    @Autowired
    public PollingQueue(CarRepository carRepository,
                        CarStatusService carStatusService,
                        PollingWindow window,
                        @Value("${hermes.polling.min-interval-minutes:30}") long minIntervalMinutes) {
        this.carRepository = carRepository;
        this.carStatusService = carStatusService;
        this.window = window;
        this.minInterval = Duration.ofMinutes(minIntervalMinutes);
    }

    /**
     * @param onlyInsideWindow true for the scheduled polling, which must stop when the window closes;
     *                         false when a person asked for it, which is polled at any hour
     */
    public void submit(Collection<Long> carIds, boolean onlyInsideWindow) {
        for (Long id : carIds) {
            Boolean queuedAs = waiting.putIfAbsent(id, onlyInsideWindow);
            if (queuedAs == null) {
                worker.execute(() -> poll(id));
            } else if (queuedAs && !onlyInsideWindow) {
                waiting.replace(id, true, false); // a person's request must not be dropped with the scheduled one
            }
        }
    }

    /**
     * The clamp and towing check: light, one request each, so it is not held back by the polling window or the
     * minimum interval. It still runs on the same worker, after whatever is already waiting.
     */
    public void submitFrequent(Collection<Long> carIds) {
        for (Long id : carIds) {
            if (waitingFrequent.add(id)) {
                worker.execute(() -> pollFrequent(id));
            }
        }
    }

    private void pollFrequent(Long id) {
        waitingFrequent.remove(id);
        try {
            carRepository.findById(id).ifPresent(carStatusService::pollFrequentAndNotify);
        } catch (Exception e) {
            log.error("Error checking clamp and towing for car {}: {}", id, e.getMessage(), e);
        }
    }

    @PreDestroy
    public void stop() {
        worker.shutdownNow();
    }

    private void poll(Long id) {
        boolean onlyInsideWindow = waiting.remove(id);
        if (onlyInsideWindow && !window.isOpen()) {
            log.info("Polling window is closed, skipping car {}", id);
            return;
        }
        try {
            carRepository.findById(id).ifPresent(this::pollUnlessCheckedRecently);
        } catch (Exception e) {
            log.error("Error polling status for car {}: {}", id, e.getMessage(), e);
        }
    }

    private void pollUnlessCheckedRecently(Car car) {
        var status = car.getStatus();
        if (status != null && status.getLastChecked() != null
                && status.getLastChecked().isAfter(LocalDateTime.now().minus(minInterval))) {
            log.info("Car {} was checked at {}, skipping", car.getRegistrationNumber(), status.getLastChecked());
            return;
        }
        carStatusService.pollAndNotify(car);
    }
}
