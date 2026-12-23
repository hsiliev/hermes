package bg.hermes.model;

import bg.hermes.model.CarStatus.Status;
import jakarta.persistence.Embeddable;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * What is known about one check of a car (see {@link CheckType}). Stored inside the car_statuses row;
 * {@link CarStatus} maps the same four attributes to each check's own columns.
 */
@Embeddable
public class CheckState {

    /** The days a check can fail before the page and the emails treat it as a problem that needs the owner's attention. */
    public static final int WARNING_DAYS = 5;

    /** null = UNKNOWN (not checked yet). */
    private Status status;
    private int failureCount;
    private String lastError;
    /** An INVALID-state email was sent; used to send the follow-up "fixed" email once it is VALID again. */
    private boolean notifiedInvalid;
    /** When the current streak of failed checks began; null while the check works. */
    private LocalDateTime failingSince;

    public void failed(String message, LocalDateTime at) {
        if (failingSince == null) {
            failingSince = at;
        }
        failureCount = Math.max(0, failureCount) + 1;
        lastError = message;
        status = Status.ERROR;
    }

    public void succeeded(Status result) {
        status = result;
        failureCount = 0;
        lastError = null;
        failingSince = null;
    }

    public void reset() {
        status = null;
        failureCount = 0;
        lastError = null;
        notifiedInvalid = false;
        failingSince = null;
    }

    /** Calendar days since the current streak of failures began; 0 when the check works. */
    public long daysFailing(LocalDateTime now) {
        return failingSince == null ? 0 : ChronoUnit.DAYS.between(failingSince.toLocalDate(), now.toLocalDate());
    }

    public boolean failingLong(LocalDateTime now) {
        return failingSince != null && daysFailing(now) >= WARNING_DAYS;
    }

    public LocalDateTime getFailingSince() {
        return failingSince;
    }

    public void setFailingSince(LocalDateTime failingSince) {
        this.failingSince = failingSince;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public int getFailureCount() {
        return failureCount;
    }

    public void setFailureCount(int failureCount) {
        this.failureCount = failureCount;
    }

    public String getLastError() {
        return lastError;
    }

    public void setLastError(String lastError) {
        this.lastError = lastError;
    }

    public boolean isNotifiedInvalid() {
        return notifiedInvalid;
    }

    public void setNotifiedInvalid(boolean notifiedInvalid) {
        this.notifiedInvalid = notifiedInvalid;
    }
}
