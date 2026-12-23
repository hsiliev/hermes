package bg.hermes.polling;

import bg.hermes.service.polling.PollingWindow;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

class PollingWindowTest {

    private final PollingWindow window = new PollingWindow();

    @Test
    void opensAtEightAndClosesAtSix() {
        assertThat(window.isOpen(LocalTime.of(7, 59))).isFalse();
        assertThat(window.isOpen(LocalTime.of(8, 0))).isTrue();
        assertThat(window.isOpen(LocalTime.of(17, 59))).isTrue();
        assertThat(window.isOpen(LocalTime.of(18, 0))).isFalse();
    }
}
