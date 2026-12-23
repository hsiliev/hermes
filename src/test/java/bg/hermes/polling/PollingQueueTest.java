package bg.hermes.polling;

import bg.hermes.model.Car;
import bg.hermes.model.CarStatus;
import bg.hermes.repository.CarRepository;
import bg.hermes.service.polling.CarStatusService;
import bg.hermes.service.polling.PollingQueue;
import bg.hermes.service.polling.PollingWindow;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PollingQueueTest {

    private static final long MARKER = 999L;

    private CarRepository carRepository;
    private CarStatusService carStatusService;
    private PollingWindow window;
    private PollingQueue queue;

    @BeforeEach
    void setUp() {
        carRepository = mock(CarRepository.class);
        carStatusService = mock(CarStatusService.class);
        window = mock(PollingWindow.class);
        when(window.isOpen()).thenReturn(true);
        queue = new PollingQueue(carRepository, carStatusService, window, 30);
        car(MARKER, null);
    }

    @AfterEach
    void tearDown() {
        queue.stop();
    }

    private Car car(long id, LocalDateTime lastChecked) {
        Car car = new Car();
        car.setId(id);
        car.setRegistrationNumber("CAR" + id);
        if (lastChecked != null) {
            CarStatus status = new CarStatus();
            status.setLastChecked(lastChecked);
            car.setStatus(status);
        }
        when(carRepository.findById(id)).thenReturn(Optional.of(car));
        return car;
    }

    /** The queue is first in, first out with one worker: once the marker car is polled, everything before it is done. */
    private void drain() {
        queue.submit(List.of(MARKER), false);
        verify(carStatusService, timeout(3000)).pollAndNotify(argThat(c -> c.getId() == MARKER));
    }

    private void verifyPolled(long id, int times) {
        verify(carStatusService, times(times)).pollAndNotify(argThat(c -> c.getId() == id));
    }

    @Test
    void pollsACarOnlyOnceWhileItIsWaiting() throws Exception {
        Car first = car(1, null);
        Car second = car(2, null);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(inv -> {
            release.await(3, TimeUnit.SECONDS);
            return null;
        }).when(carStatusService).pollAndNotify(first);

        queue.submit(List.of(1L), false); // keeps the worker busy
        queue.submit(List.of(2L), false);
        queue.submit(List.of(2L), true);
        release.countDown();
        drain();

        verifyPolled(2, 1);
    }

    @Test
    void pollsOneCarAtATime() {
        AtomicInteger running = new AtomicInteger();
        AtomicInteger most = new AtomicInteger();
        doAnswer(inv -> {
            most.accumulateAndGet(running.incrementAndGet(), Math::max);
            Thread.sleep(20);
            running.decrementAndGet();
            return null;
        }).when(carStatusService).pollAndNotify(any());
        for (long id = 1; id <= 5; id++) car(id, null);

        queue.submit(List.of(1L, 2L, 3L, 4L, 5L), false);
        drain();

        assertThat(most).hasValue(1);
    }

    @Test
    void skipsACarCheckedRecentlyButPollsNewAndStaleOnes() {
        car(1, LocalDateTime.now().minusMinutes(5));
        car(2, null);
        car(3, LocalDateTime.now().minusHours(2));

        queue.submit(List.of(1L, 2L, 3L), false);
        drain();

        verifyPolled(1, 0);
        verifyPolled(2, 1);
        verifyPolled(3, 1);
    }

    @Test
    void scheduledPollsStopWhenTheWindowCloses_butRequestedOnesStillRun() {
        when(window.isOpen()).thenReturn(false);
        car(1, null);
        car(2, null);

        queue.submit(List.of(1L), true);
        queue.submit(List.of(2L), false);
        drain();

        verifyPolled(1, 0);
        verifyPolled(2, 1);
    }

    @Test
    void aRequestedPollIsNotLostBehindAScheduledOneForTheSameCar() throws Exception {
        when(window.isOpen()).thenReturn(false);
        Car busy = car(1, null);
        car(2, null);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(inv -> {
            release.await(3, TimeUnit.SECONDS);
            return null;
        }).when(carStatusService).pollAndNotify(busy);

        queue.submit(List.of(1L), false);
        queue.submit(List.of(2L), true);  // scheduled, outside the window: would be skipped
        queue.submit(List.of(2L), false); // the user asked for it
        release.countDown();
        drain();

        verifyPolled(2, 1);
    }

    @Test
    void aFailingPollDoesNotStopTheNextCars() {
        car(1, null);
        car(2, null);
        doThrow(new IllegalStateException("boom")).when(carStatusService).pollAndNotify(argThat(c -> c.getId() == 1));

        queue.submit(List.of(1L, 2L), false);
        drain();

        verifyPolled(2, 1);
    }

    @Test
    void frequentPollingIgnoresTheMinimumIntervalAndTheWindow() {
        Car recentlyChecked = car(7, LocalDateTime.now().minusMinutes(1));
        when(window.isOpen()).thenReturn(false);

        queue.submitFrequent(List.of(7L));

        verify(carStatusService, timeout(3000)).pollFrequentAndNotify(recentlyChecked);
        verify(carStatusService, never()).pollAndNotify(recentlyChecked);
    }
}
