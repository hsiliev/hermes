package bg.hermes.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EgnTest {

    @Test
    void acceptsTenDigits() {
        assertThat(Egn.parse("8001010000").value()).isEqualTo("8001010000");
    }

    @Test
    void rejectsMissingValue() {
        assertThatThrownBy(() -> Egn.parse(null)).isInstanceOf(IllegalArgumentException.class).hasMessage("ЕГН е задължително");
        assertThatThrownBy(() -> Egn.parse("  ")).isInstanceOf(IllegalArgumentException.class).hasMessage("ЕГН е задължително");
    }

    @Test
    void rejectsAnythingButTenDigits() {
        assertThatThrownBy(() -> Egn.parse("123")).isInstanceOf(IllegalArgumentException.class).hasMessage("ЕГН трябва да е 10 цифри");
        assertThatThrownBy(() -> Egn.parse("80010100AB")).isInstanceOf(IllegalArgumentException.class).hasMessage("ЕГН трябва да е 10 цифри");
    }
}
