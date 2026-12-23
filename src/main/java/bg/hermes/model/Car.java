package bg.hermes.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;

@Entity
@Table(name = "cars")
public class Car {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Column(nullable = false)
    private String registrationNumber;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "user_id", nullable = false)
    private User owner;

    @OneToOne(mappedBy = "car", cascade = CascadeType.ALL, orphanRemoval = true)
    private CarStatus status;

    @Column(nullable = false)
    private boolean skipVignetteCheck;

    @Column(nullable = false)
    private boolean skipSofiaChecks;

    @Column(nullable = false)
    private boolean zoneSticker;

    /** Whether this car's owner wants the check: the one place that knows the per-car options. */
    public boolean isChecked(CheckType type) {
        return switch (type) {
            case VIGNETTE -> !skipVignetteCheck;
            case FINES, CLAMP, TOWING -> !skipSofiaChecks;
            case STICKER -> zoneSticker;
            default -> true;
        };
    }

    public boolean isSkipSofiaChecks() {
        return skipSofiaChecks;
    }

    public void setSkipSofiaChecks(boolean skipSofiaChecks) {
        this.skipSofiaChecks = skipSofiaChecks;
    }

    public boolean isZoneSticker() {
        return zoneSticker;
    }

    public void setZoneSticker(boolean zoneSticker) {
        this.zoneSticker = zoneSticker;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getRegistrationNumber() {
        return registrationNumber;
    }

    public void setRegistrationNumber(String registrationNumber) {
        this.registrationNumber = registrationNumber;
    }

    public User getOwner() {
        return owner;
    }

    public void setOwner(User owner) {
        this.owner = owner;
    }

    public CarStatus getStatus() {
        return status;
    }

    public void setStatus(CarStatus status) {
        this.status = status;
    }

    public boolean isSkipVignetteCheck() {
        return skipVignetteCheck;
    }

    public void setSkipVignetteCheck(boolean skipVignetteCheck) {
        this.skipVignetteCheck = skipVignetteCheck;
    }
}
