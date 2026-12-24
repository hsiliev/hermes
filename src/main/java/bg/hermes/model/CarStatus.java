package bg.hermes.model;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

/**
 * The latest known result of every {@link CheckType} for one car. Each check has its own {@link CheckState}
 * (status, consecutive failures, last error, "notified as invalid" flag), reached through {@link #check(CheckType)}.
 */
@Entity
@Table(name = "car_statuses")
public class CarStatus {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "car_id", nullable = false, unique = true)
    private Car car;

    // The attribute overrides keep the column names of the original flat table.
    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "status", column = @Column(name = "insurance_status")),
            @AttributeOverride(name = "failureCount", column = @Column(name = "insurance_failure_count", nullable = false)),
            @AttributeOverride(name = "lastError", column = @Column(name = "last_insurance_error", length = 2000)),
            @AttributeOverride(name = "notifiedInvalid", column = @Column(name = "insurance_notified_invalid")),
            @AttributeOverride(name = "failingSince", column = @Column(name = "insurance_failing_since"))
    })
    private CheckState insurance = new CheckState();

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "status", column = @Column(name = "inspection_status")),
            @AttributeOverride(name = "failureCount", column = @Column(name = "inspection_failure_count", nullable = false)),
            @AttributeOverride(name = "lastError", column = @Column(name = "last_inspection_error", length = 2000)),
            @AttributeOverride(name = "notifiedInvalid", column = @Column(name = "inspection_notified_invalid")),
            @AttributeOverride(name = "failingSince", column = @Column(name = "inspection_failing_since"))
    })
    private CheckState inspection = new CheckState();

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "status", column = @Column(name = "vignette_status")),
            @AttributeOverride(name = "failureCount", column = @Column(name = "vignette_failure_count", nullable = false)),
            @AttributeOverride(name = "lastError", column = @Column(name = "last_vignette_error", length = 2000)),
            @AttributeOverride(name = "notifiedInvalid", column = @Column(name = "vignette_notified_invalid")),
            @AttributeOverride(name = "failingSince", column = @Column(name = "vignette_failing_since"))
    })
    private CheckState vignette = new CheckState();

    /** VALID = no obligations; INVALID = obligations present; ERROR = failed check; null = UNKNOWN. */
    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "status", column = @Column(name = "obligations_status")),
            @AttributeOverride(name = "failureCount", column = @Column(name = "obligations_failure_count", nullable = false)),
            @AttributeOverride(name = "lastError", column = @Column(name = "last_obligations_error", length = 2000)),
            @AttributeOverride(name = "notifiedInvalid", column = @Column(name = "obligations_notified_invalid")),
            @AttributeOverride(name = "failingSince", column = @Column(name = "obligations_failing_since"))
    })
    private CheckState obligations = new CheckState();


    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "status", column = @Column(name = "fines_status")),
            @AttributeOverride(name = "failureCount", column = @Column(name = "fines_failure_count", nullable = false)),
            @AttributeOverride(name = "lastError", column = @Column(name = "last_fines_error", length = 2000)),
            @AttributeOverride(name = "notifiedInvalid", column = @Column(name = "fines_notified_invalid")),
            @AttributeOverride(name = "failingSince", column = @Column(name = "fines_failing_since"))
    })
    private CheckState fines = new CheckState();

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "status", column = @Column(name = "clamp_status")),
            @AttributeOverride(name = "failureCount", column = @Column(name = "clamp_failure_count", nullable = false)),
            @AttributeOverride(name = "lastError", column = @Column(name = "last_clamp_error", length = 2000)),
            @AttributeOverride(name = "notifiedInvalid", column = @Column(name = "clamp_notified_invalid")),
            @AttributeOverride(name = "failingSince", column = @Column(name = "clamp_failing_since"))
    })
    private CheckState clamp = new CheckState();

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "status", column = @Column(name = "towing_status")),
            @AttributeOverride(name = "failureCount", column = @Column(name = "towing_failure_count", nullable = false)),
            @AttributeOverride(name = "lastError", column = @Column(name = "last_towing_error", length = 2000)),
            @AttributeOverride(name = "notifiedInvalid", column = @Column(name = "towing_notified_invalid")),
            @AttributeOverride(name = "failingSince", column = @Column(name = "towing_failing_since"))
    })
    private CheckState towing = new CheckState();

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "status", column = @Column(name = "sticker_status")),
            @AttributeOverride(name = "failureCount", column = @Column(name = "sticker_failure_count", nullable = false)),
            @AttributeOverride(name = "lastError", column = @Column(name = "last_sticker_error", length = 2000)),
            @AttributeOverride(name = "notifiedInvalid", column = @Column(name = "sticker_notified_invalid")),
            @AttributeOverride(name = "failingSince", column = @Column(name = "sticker_failing_since"))
    })
    private CheckState sticker = new CheckState();

    private LocalDateTime insuranceExpiryDate;
    private LocalDateTime inspectionExpiryDate;
    private LocalDateTime vignetteExpiryDate;
    private LocalDateTime stickerExpiryDate;

    private String insuranceCompany;

    /** The policy that takes over from the expiring one without a gap; null when none was found. */
    private LocalDateTime insuranceRenewalExpiryDate;
    private String insuranceRenewalCompany;
    /** The owner was told about the renewal: it is said once. */
    @Column(nullable = false)
    private boolean insuranceRenewalNotified;

    @Column(length = 2000)
    private String obligationsDescription;
    @Column(length = 2000)
    private String finesDescription;
    @Column(length = 2000)
    private String clampDescription;
    @Column(length = 2000)
    private String towingDescription;

    private LocalDateTime lastChecked;
    /** When the two-hourly clamp and towing check last ran; {@code lastChecked} is the daily poll. */
    private LocalDateTime frequentChecked;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Car getCar() {
        return car;
    }

    public void setCar(Car car) {
        this.car = car;
    }

    public CheckState check(CheckType type) {
        return switch (type) {
            case INSURANCE -> insurance;
            case INSPECTION -> inspection;
            case VIGNETTE -> vignette;
            case OBLIGATIONS -> obligations;
            case FINES -> fines;
            case CLAMP -> clamp;
            case TOWING -> towing;
            case STICKER -> sticker;
        };
    }

    public Status status(CheckType type) {
        return check(type).getStatus();
    }

    /** The expiry date of a check, or null when unknown or when the check has no expiry (obligations). */
    public LocalDateTime expiry(CheckType type) {
        return switch (type) {
            case INSURANCE -> insuranceExpiryDate;
            case INSPECTION -> inspectionExpiryDate;
            case VIGNETTE -> vignetteExpiryDate;
            case STICKER -> stickerExpiryDate;
            case OBLIGATIONS, FINES, CLAMP, TOWING -> null;
        };
    }

    public void setExpiry(CheckType type, LocalDateTime expiry) {
        switch (type) {
            case INSURANCE -> insuranceExpiryDate = expiry;
            case INSPECTION -> inspectionExpiryDate = expiry;
            case VIGNETTE -> vignetteExpiryDate = expiry;
            case STICKER -> stickerExpiryDate = expiry;
            case OBLIGATIONS, FINES, CLAMP, TOWING -> throw new IllegalArgumentException(type + " has no expiry date");
        }
    }

    public String getInsuranceCompany() {
        return insuranceCompany;
    }

    public void setInsuranceCompany(String insuranceCompany) {
        this.insuranceCompany = insuranceCompany;
    }

    /** The policy found to follow the current one without a gap, if any. */
    public Optional<Renewal> insuranceRenewal() {
        return Optional.ofNullable(insuranceRenewalExpiryDate)
                .map(until -> new Renewal(until, insuranceRenewalCompany));
    }

    /** The insurance is valid now and goes on with another policy: there is nothing for the owner to do. */
    public boolean insuranceRenewed() {
        return status(CheckType.INSURANCE) == Status.VALID && insuranceRenewal().isPresent();
    }

    public boolean isInsuranceRenewalNotified() {
        return insuranceRenewalNotified;
    }

    public void setInsuranceRenewalNotified(boolean insuranceRenewalNotified) {
        this.insuranceRenewalNotified = insuranceRenewalNotified;
    }

    public void setInsuranceRenewal(Renewal renewal) {
        insuranceRenewalExpiryDate = renewal.until();
        insuranceRenewalCompany = renewal.company();
    }

    public void clearInsuranceRenewal() {
        insuranceRenewalExpiryDate = null;
        insuranceRenewalCompany = null;
        insuranceRenewalNotified = false;
    }

    /** What was found, for a check without an expiry date (null when nothing, or for the ones that expire). */
    public String description(CheckType type) {
        return switch (type) {
            case OBLIGATIONS -> obligationsDescription;
            case FINES -> finesDescription;
            case CLAMP -> clampDescription;
            case TOWING -> towingDescription;
            default -> null;
        };
    }

    public void setDescription(CheckType type, String description) {
        switch (type) {
            case OBLIGATIONS -> obligationsDescription = description;
            case FINES -> finesDescription = description;
            case CLAMP -> clampDescription = description;
            case TOWING -> towingDescription = description;
            default -> throw new IllegalArgumentException(type + " has no description");
        }
    }

    public String getObligationsDescription() {
        return obligationsDescription;
    }

    public void setObligationsDescription(String obligationsDescription) {
        this.obligationsDescription = obligationsDescription;
    }

    public LocalDateTime getLastChecked() {
        return lastChecked;
    }

    public LocalDateTime getFrequentChecked() {
        return frequentChecked;
    }

    public void setFrequentChecked(LocalDateTime frequentChecked) {
        this.frequentChecked = frequentChecked;
    }

    public void setLastChecked(LocalDateTime lastChecked) {
        this.lastChecked = lastChecked;
    }

    public LocalDateTime getInsuranceExpiryDate() {
        return insuranceExpiryDate;
    }

    public LocalDateTime getInspectionExpiryDate() {
        return inspectionExpiryDate;
    }

    public LocalDateTime getVignetteExpiryDate() {
        return vignetteExpiryDate;
    }

    /** A following insurance policy; {@code company} may be unknown. */
    public record Renewal(LocalDateTime until, String company) {
        public Renewal {
            Objects.requireNonNull(until);
        }
    }

    public enum Status {
        VALID,
        INVALID,
        ERROR
    }
}
