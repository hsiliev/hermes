package bg.hermes.polling;

import bg.hermes.model.Car;
import bg.hermes.repository.CarRepository;
import bg.hermes.service.polling.PollingQueue;
import bg.hermes.service.polling.PollingScheduler;
import bg.hermes.service.polling.PollingWindow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.Mockito.*;

class PollingSchedulerTest {

    private CarRepository carRepository;
    private PollingQueue queue;
    private PollingWindow window;
    private PollingScheduler scheduler;

    @BeforeEach
    void setUp() {
        carRepository = mock(CarRepository.class);
        queue = mock(PollingQueue.class);
        window = mock(PollingWindow.class);
        scheduler = new PollingScheduler(carRepository, queue, window);
        Car a = new Car();
        a.setId(1L);
        Car b = new Car();
        b.setId(2L);
        when(carRepository.findAll()).thenReturn(List.of(a, b));
    }

    @Test
    void queuesEveryCarAsScheduled_insideThePollingWindow() {
        when(window.isOpen()).thenReturn(true);

        scheduler.pollAllCars();

        verify(queue).submit(List.of(1L, 2L), true);
    }

    @Test
    void queuesNothing_outsideThePollingWindow() {
        when(window.isOpen()).thenReturn(false);

        scheduler.pollAllCars();

        verifyNoInteractions(queue);
    }

    @Test
    void startupPollsOnlyInsideTheWindow() {
        when(window.isOpen()).thenReturn(false);
        scheduler.onStartup();
        verifyNoInteractions(queue);

        when(window.isOpen()).thenReturn(true);
        scheduler.onStartup();
        verify(queue).submit(List.of(1L, 2L), true);
    }

    @Test
    void clampAndTowingAreQueuedAtAnyHour() {
        when(window.isOpen()).thenReturn(false);

        scheduler.pollClampAndTowing();

        verify(queue).submitFrequent(List.of(1L, 2L));
    }
}
