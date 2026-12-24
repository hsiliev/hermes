package bg.hermes.service.polling;

import bg.hermes.model.Car;
import bg.hermes.model.CarStatus;
import bg.hermes.model.CarStatus.Status;
import bg.hermes.model.CheckType;
import bg.hermes.repository.CarStatusRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

import java.time.LocalDateTime;

import static bg.hermes.model.CheckType.INSPECTION;
import static bg.hermes.model.CheckType.INSURANCE;
import static bg.hermes.model.CheckType.CLAMP;
import static bg.hermes.model.CheckType.FINES;
import static bg.hermes.model.CheckType.TOWING;
import static bg.hermes.model.CheckType.OBLIGATIONS;
import static bg.hermes.model.CheckType.STICKER;
import static bg.hermes.model.CheckType.VIGNETTE;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class CarPollingService {

    private static final Logger log = LoggerFactory.getLogger(CarPollingService.class);

    // Defaults can be overridden via properties for tests
    private final int minDelaySeconds;
    private final int maxDelaySeconds;

    /** A renewal is looked for when the policy is this close to its end, the same window as the reminder. */
    private final int daysBeforeExpiry;

    private final CarStatusRepository carStatusRepository;
    private final InsurancePollingClient insuranceClient;
    private final InspectionPollingClient inspectionClient;
    private final VignettePollingClient vignetteClient;
    private final ObligationsPollingClient obligationsClient;
    private final SofiaTrafficClient sofiaClient;
    private final CaptchaDependenciesHealth captchaHealth;

    public CarPollingService(CarStatusRepository carStatusRepository,
                             InsurancePollingClient insuranceClient,
                             InspectionPollingClient inspectionClient,
                             VignettePollingClient vignetteClient,
                             ObligationsPollingClient obligationsClient,
                             SofiaTrafficClient sofiaClient,
                             CaptchaDependenciesHealth captchaHealth,
                             @Value("${polling.delay.min-seconds:10}") int minDelaySeconds,
                             @Value("${polling.delay.max-seconds:30}") int maxDelaySeconds,
                             @Value("${hermes.notification.days-before-expiry:14}") int daysBeforeExpiry) {
        this.daysBeforeExpiry = daysBeforeExpiry;
        this.carStatusRepository = carStatusRepository;
        this.insuranceClient = insuranceClient;
        this.inspectionClient = inspectionClient;
        this.vignetteClient = vignetteClient;
        this.obligationsClient = obligationsClient;
        this.sofiaClient = sofiaClient;
        this.captchaHealth = captchaHealth;
        this.minDelaySeconds = Math.max(0, minDelaySeconds);
        this.maxDelaySeconds = Math.max(this.minDelaySeconds, maxDelaySeconds);
    }

    /**
     * Builds the status for a given car.
     * <p>
     * Deliberately not transactional: the checks sleep and call external services for minutes, and a transaction
     * around them would hold the car_statuses row locks (and a connection) the whole time. Only the final save is
     * a short transaction of its own.
     *
     * @param car Car to check status for
     * @return true if status already existed before this build, false if it was created now (first time)
     */
    public boolean buildCarStatus(Car car) {
        String regNumber = car.getRegistrationNumber();
        log.info("Polling status for car: {}", regNumber);

        var existingStatusOpt = carStatusRepository.findByCarId(car.getId());
        // a row made only by the two-hour clamp check has no lastChecked: the daily poll has not seen this car yet
        boolean statusAlreadyExists = existingStatusOpt.isPresent() && existingStatusOpt.get().getLastChecked() != null;
        CarStatus status = existingStatusOpt
                .orElseGet(() -> {
                    log.debug("Creating new CarStatus for car: {}", regNumber);
                    CarStatus newStatus = new CarStatus();
                    newStatus.setCar(car);
                    return newStatus;
                });

        checkInsurance(status, regNumber);
        checkInspection(status, regNumber);
        checkVignette(status, car);
        String egn = car.getOwner() != null ? car.getOwner().getEgn() : null;
        checkObligations(status, regNumber, egn);
        checkDailySofia(status, car, egn);

        status.setLastChecked(LocalDateTime.now());
        carStatusRepository.save(status);
        car.setStatus(status);
        log.info("Saved updated status for car: {}", regNumber);

        return statusAlreadyExists;
    }

    private void checkInsurance(CarStatus status, String regNumber) {
        var insurance = insuranceClient.check(regNumber);
        record(status, regNumber, INSURANCE, insurance.error(), insurance.errorMessage(),
                insurance.valid() ? Status.VALID : Status.INVALID, insurance.expiryDate());
        randomDelay();
        if (!insurance.error()) {
            status.setInsuranceCompany(insurance.company());
            checkRenewal(status, regNumber, insurance);
        }
    }

    private void checkInspection(CarStatus status, String regNumber) {
        if (!captchaHealth.isAvailable()) {
            log.info("Skipping inspection check for {} due to missing components: {}", regNumber, String.join(", ", captchaHealth.missingComponents()));
            return;
        }
        var inspection = inspectionClient.check(regNumber);
        record(status, regNumber, INSPECTION, inspection.error(), inspection.errorMessage(),
                inspection.valid() ? Status.VALID : Status.INVALID, inspection.expiryDate());
        randomDelay();
    }

    private void checkVignette(CarStatus status, Car car) {
        String regNumber = car.getRegistrationNumber();
        if (!car.isChecked(VIGNETTE)) {
            // Clear any previous vignette data so it does not show up in notifications
            status.check(VIGNETTE).reset();
            status.setExpiry(VIGNETTE, null);
            log.info("Skipping vignette check for {} (disabled for this car)", regNumber);
            return;
        }
        var vignette = vignetteClient.check(regNumber);
        record(status, regNumber, VIGNETTE, vignette.error(), vignette.errorMessage(),
                vignette.valid() ? Status.VALID : Status.INVALID, vignette.expiryDate());
        randomDelay();
    }

    private void checkObligations(CarStatus status, String regNumber, String egn) {
        var obligations = obligationsClient.check(egn, regNumber);
        // VALID = no obligations; INVALID = obligations present
        record(status, regNumber, OBLIGATIONS, obligations.error(), obligations.errorMessage(),
                obligations.hasObligations() ? Status.INVALID : Status.VALID, null);
        if (!obligations.error()) {
            status.setObligationsDescription(obligations.description());
        }
        randomDelay();
    }

    /** The Sofia checks of the daily poll; the clamp and the tow have their own, two-hourly one. */
    private void checkDailySofia(CarStatus status, Car car, String egn) {
        String regNumber = car.getRegistrationNumber();
        if (car.isChecked(FINES)) {
            recordPresence(status, regNumber, FINES, sofiaClient.fines(regNumber, egn));
        }
        if (car.isChecked(STICKER)) {
            randomDelay();
            var sticker = sofiaClient.sticker(regNumber);
            record(status, regNumber, STICKER, sticker.error(), sticker.errorMessage(),
                    sticker.valid() ? Status.VALID : Status.INVALID, sticker.expiryDate());
        }
    }

    /**
     * For a policy that ends soon, asks for the one valid right after its last minute. An answer means the coverage
     * goes on without a gap. A failed request keeps what was known, so it never hides an expiry.
     */
    private void checkRenewal(CarStatus status, String regNumber, InsurancePollingClient.InsuranceResult current) {
        LocalDateTime expiry = current.expiryDate();
        if (!current.valid() || expiry == null || !expiry.isBefore(LocalDateTime.now().plusDays(daysBeforeExpiry))) {
            status.clearInsuranceRenewal();
            return;
        }
        var next = insuranceClient.checkAt(regNumber, expiry.plusMinutes(1));
        if (next.error()) {
            log.warn("Car {} insurance renewal check failed: {}", regNumber, next.errorMessage());
        } else if (next.valid() && next.expiryDate() != null && next.expiryDate().isAfter(expiry)) {
            status.setInsuranceRenewal(new CarStatus.Renewal(next.expiryDate(), next.company()));
            log.info("Car {} insurance is renewed until {}", regNumber, next.expiryDate());
        } else {
            status.clearInsuranceRenewal();
        }
        randomDelay();
    }

    /**
     * The two-hour poll: the wheel clamp and the tow of one car. Saves into the same status row as the daily poll
     * (both run on the queue's one worker, so they never overwrite each other) and leaves the daily poll's
     * "last checked" time alone.
     *
     * @return true when one of them was found and the owner has not been told yet
     */
    public boolean checkClampAndTowing(Car car) {
        String regNumber = car.getRegistrationNumber();
        if (!car.isChecked(CLAMP)) {
            log.info("Skipping clamp and towing for {} (Sofia checks are off for this car)", regNumber);
            return false;
        }
        log.info("Checking clamp and towing for car: {}", regNumber);
        CarStatus status = carStatusRepository.findByCarId(car.getId()).orElseGet(() -> {
            CarStatus created = new CarStatus();
            created.setCar(car);
            return created;
        });
        recordPresence(status, regNumber, CLAMP, sofiaClient.clamp(regNumber));
        randomDelay();
        recordPresence(status, regNumber, TOWING, sofiaClient.towing(regNumber));
        boolean newFinding = status.check(CLAMP).getStatus() == Status.INVALID && !status.check(CLAMP).isNotifiedInvalid()
                || status.check(TOWING).getStatus() == Status.INVALID && !status.check(TOWING).isNotifiedInvalid();
        status.setFrequentChecked(LocalDateTime.now());
        carStatusRepository.save(status);
        car.setStatus(status);
        return newFinding;
    }

    /** Stores the outcome of a check that asks "is there something?" (INVALID = there is) with what was found. */
    private void recordPresence(CarStatus status, String regNumber, CheckType type, PresenceResult result) {
        record(status, regNumber, type, result.error(), result.errorMessage(),
                result.present() ? Status.INVALID : Status.VALID, null);
        if (!result.error()) {
            status.setDescription(type, result.description());
        }
    }

    /** Stores one check's outcome: an error counts as a failure, anything else replaces the status and expiry. */
    private void record(CarStatus status, String regNumber, CheckType type, boolean error, String errorMessage,
                        Status result, LocalDateTime expiry) {
        var state = status.check(type);
        if (error) {
            state.failed(errorMessage, LocalDateTime.now());
            log.warn("Car {} {} check failed (consecutive={}): {}", regNumber, type, state.getFailureCount(), errorMessage);
            return;
        }
        state.succeeded(result);
        if (type.expires()) {
            status.setExpiry(type, expiry);
        }
        log.info("Car {} {}: {}, expiry={}", regNumber, type, result, expiry);
    }

    void randomDelay() {
        try {
            int delaySeconds = (maxDelaySeconds <= 0 && minDelaySeconds <= 0)
                    ? 0
                    : ThreadLocalRandom.current().nextInt(minDelaySeconds, maxDelaySeconds + 1);
            log.info("Waiting {} seconds before next request", delaySeconds);
            Thread.sleep(delaySeconds * 1000L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Polling delay interrupted");
        }
    }
}
