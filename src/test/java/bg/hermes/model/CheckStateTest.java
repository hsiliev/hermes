package bg.hermes.model;

import bg.hermes.model.CarStatus.Status;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class CheckStateTest {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 1, 8, 0);

    @Test
    void newCheckIsUnknown() {
        CheckState state = new CheckState();

        assertThat(state.getStatus()).isNull();
        assertThat(state.getFailureCount()).isZero();
        assertThat(state.isNotifiedInvalid()).isFalse();
    }

    @Test
    void failedChecksCountUpAndKeepTheLastMessage() {
        CheckState state = new CheckState();

        state.failed("timeout", T0);
        state.failed("captcha", T0.plusDays(1));

        assertThat(state.getStatus()).isEqualTo(Status.ERROR);
        assertThat(state.getFailureCount()).isEqualTo(2);
        assertThat(state.getLastError()).isEqualTo("captcha");
    }

    @Test
    void aSuccessfulCheckClearsTheFailures() {
        CheckState state = new CheckState();
        state.failed("timeout", T0);

        state.succeeded(Status.VALID);

        assertThat(state.getStatus()).isEqualTo(Status.VALID);
        assertThat(state.getFailureCount()).isZero();
        assertThat(state.getLastError()).isNull();
    }

    @Test
    void resetForgetsEverythingIncludingTheNotificationFlag() {
        CheckState state = new CheckState();
        state.succeeded(Status.INVALID);
        state.setNotifiedInvalid(true);
        state.failed("x", T0);

        state.reset();

        assertThat(state.getStatus()).isNull();
        assertThat(state.getFailureCount()).isZero();
        assertThat(state.getLastError()).isNull();
        assertThat(state.isNotifiedInvalid()).isFalse();
    }

    @Test
    void theFailureStreakStartsAtTheFirstFailureAndIsKeptWhileItContinues() {
        CheckState state = new CheckState();

        state.failed("a", T0);
        state.failed("b", T0.plusDays(2));

        assertThat(state.getFailingSince()).isEqualTo(T0);
        assertThat(state.daysFailing(T0.plusDays(3).plusHours(5))).isEqualTo(3);
    }

    @Test
    void daysFailingCountsCalendarDaysAndIsZeroWhenNothingFails() {
        CheckState state = new CheckState();
        assertThat(state.daysFailing(T0)).isZero();

        state.failed("a", LocalDateTime.of(2026, 12, 1, 23, 50));

        assertThat(state.daysFailing(LocalDateTime.of(2026, 12, 2, 0, 10))).isEqualTo(1);
    }

    @Test
    void aSuccessEndsTheStreakAndTheNextFailureStartsANewOne() {
        CheckState state = new CheckState();
        state.failed("a", T0);

        state.succeeded(Status.VALID);
        assertThat(state.getFailingSince()).isNull();
        assertThat(state.daysFailing(T0.plusDays(9))).isZero();

        state.failed("b", T0.plusDays(10));
        assertThat(state.getFailingSince()).isEqualTo(T0.plusDays(10));
    }

    @Test
    void resetEndsTheStreak() {
        CheckState state = new CheckState();
        state.failed("a", T0);

        state.reset();

        assertThat(state.getFailingSince()).isNull();
    }

    @Test
    void aLongStreakIsOneThatLastedAtLeastFiveDays() {
        CheckState state = new CheckState();
        state.failed("a", T0);

        assertThat(state.failingLong(T0.plusDays(4))).isFalse();
        assertThat(state.failingLong(T0.plusDays(5))).isTrue();
    }
}
