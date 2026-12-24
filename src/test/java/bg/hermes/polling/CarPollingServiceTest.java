package bg.hermes.polling;

import bg.hermes.model.CheckType;
import bg.hermes.model.Car;
import bg.hermes.model.CarStatus;
import bg.hermes.model.User;
import bg.hermes.repository.CarStatusRepository;
import bg.hermes.service.polling.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.anyString;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CarPollingServiceTest {

    private CarStatusRepository carStatusRepository;
    private InsurancePollingClient insuranceClient;
    private InspectionPollingClient inspectionClient;
    private VignettePollingClient vignetteClient;
    private ObligationsPollingClient obligationsClient;
    private CaptchaDependenciesHealth captchaHealth;
    private SofiaTrafficClient sofiaClient;

    private CarPollingService service;

    private Car car;

    @BeforeEach
    void setUp() {
        carStatusRepository = mock(CarStatusRepository.class);
        insuranceClient = mock(InsurancePollingClient.class);
        inspectionClient = mock(InspectionPollingClient.class);
        vignetteClient = mock(VignettePollingClient.class);
        obligationsClient = mock(ObligationsPollingClient.class);
        captchaHealth = mock(CaptchaDependenciesHealth.class);
        sofiaClient = mock(SofiaTrafficClient.class);
        when(sofiaClient.fines(anyString(), any())).thenReturn(new PresenceResult(false, null, false, null));
        when(sofiaClient.clamp(anyString())).thenReturn(new PresenceResult(false, null, false, null));
        when(sofiaClient.towing(anyString())).thenReturn(new PresenceResult(false, null, false, null));

        when(insuranceClient.checkAt(anyString(), any())).thenReturn(noPolicy());

        // Use zero delays to make tests effectively immediate
        service = new CarPollingService(
                carStatusRepository,
                insuranceClient,
                inspectionClient,
                vignetteClient,
                obligationsClient,
                sofiaClient,
                captchaHealth,
                0,
                0,
                14
        );

        car = new Car();
        car.setId(1L);
        car.setRegistrationNumber("CA1234AB");
        User owner = new User();
        owner.setEgn("8001010000");
        car.setOwner(owner);
    }

    @Test
    void buildCarStatus_createsNewStatusAndMapsAllSuccess() {
        when(carStatusRepository.findByCarId(1L)).thenReturn(Optional.empty());
        when(captchaHealth.isAvailable()).thenReturn(true);

        // Successful results from all clients
        when(insuranceClient.check("CA1234AB")).thenReturn(new InsurancePollingClient.InsuranceResult(true, LocalDateTime.now().plusDays(5), "ABC Ins", false, null));
        when(inspectionClient.check("CA1234AB")).thenReturn(new InspectionPollingClient.InspectionResult(true, LocalDateTime.now().plusDays(10), false, null));
        when(vignetteClient.check("CA1234AB")).thenReturn(new VignettePollingClient.VignetteResult(true, LocalDateTime.now().plusDays(20), false, null));
        when(obligationsClient.check("8001010000", "CA1234AB")).thenReturn(new ObligationsPollingClient.ObligationsResult(false, null, false, null));

        ArgumentCaptor<CarStatus> saved = ArgumentCaptor.forClass(CarStatus.class);
        when(carStatusRepository.save(saved.capture())).thenAnswer(inv -> inv.getArgument(0));

        boolean existed = service.buildCarStatus(car);

        assertThat(existed).isFalse();
        CarStatus status = saved.getValue();
        assertThat(status.check(CheckType.INSURANCE).getStatus()).isEqualTo(CarStatus.Status.VALID);
        assertThat(status.check(CheckType.INSPECTION).getStatus()).isEqualTo(CarStatus.Status.VALID);
        assertThat(status.check(CheckType.VIGNETTE).getStatus()).isEqualTo(CarStatus.Status.VALID);
        // Obligations: VALID means no obligations
        assertThat(status.check(CheckType.OBLIGATIONS).getStatus()).isEqualTo(CarStatus.Status.VALID);

        assertThat(status.check(CheckType.INSURANCE).getFailureCount()).isZero();
        assertThat(status.check(CheckType.INSPECTION).getFailureCount()).isZero();
        assertThat(status.check(CheckType.VIGNETTE).getFailureCount()).isZero();
        assertThat(status.check(CheckType.OBLIGATIONS).getFailureCount()).isZero();

        assertThat(status.check(CheckType.INSURANCE).getLastError()).isNull();
        assertThat(status.check(CheckType.INSPECTION).getLastError()).isNull();
        assertThat(status.check(CheckType.VIGNETTE).getLastError()).isNull();
        assertThat(status.check(CheckType.OBLIGATIONS).getLastError()).isNull();

        assertThat(status.getLastChecked()).isNotNull();
        assertThat(car.getStatus()).isSameAs(status);
        verify(carStatusRepository).save(any(CarStatus.class));
    }

    @Test
    void buildCarStatus_incrementsFailureCountersAndSetsError() {
        // Prepare existing status with some previous counts
        CarStatus existing = new CarStatus();
        existing.setLastChecked(LocalDateTime.now().minusDays(1)); // polled by the daily poll before
        existing.setId(10L);
        existing.setCar(car);
        existing.check(CheckType.INSURANCE).setFailureCount(2);
        existing.check(CheckType.INSPECTION).setFailureCount(1);
        existing.check(CheckType.VIGNETTE).setFailureCount(0);
        existing.check(CheckType.OBLIGATIONS).setFailureCount(4);

        when(carStatusRepository.findByCarId(1L)).thenReturn(Optional.of(existing));
        when(captchaHealth.isAvailable()).thenReturn(true);

        when(insuranceClient.check("CA1234AB")).thenReturn(new InsurancePollingClient.InsuranceResult(false, null, null, true, "network"));
        when(inspectionClient.check("CA1234AB")).thenReturn(new InspectionPollingClient.InspectionResult(false, null, true, "captcha"));
        when(vignetteClient.check("CA1234AB")).thenReturn(new VignettePollingClient.VignetteResult(false, null, true, "api"));
        when(obligationsClient.check("8001010000", "CA1234AB")).thenReturn(new ObligationsPollingClient.ObligationsResult(false, null, true, "down"));

        ArgumentCaptor<CarStatus> saved = ArgumentCaptor.forClass(CarStatus.class);
        when(carStatusRepository.save(saved.capture())).thenAnswer(inv -> inv.getArgument(0));

        boolean existed = service.buildCarStatus(car);

        assertThat(existed).isTrue();
        CarStatus status = saved.getValue();
        assertThat(status.check(CheckType.INSURANCE).getStatus()).isEqualTo(CarStatus.Status.ERROR);
        assertThat(status.check(CheckType.INSPECTION).getStatus()).isEqualTo(CarStatus.Status.ERROR);
        assertThat(status.check(CheckType.VIGNETTE).getStatus()).isEqualTo(CarStatus.Status.ERROR);
        assertThat(status.check(CheckType.OBLIGATIONS).getStatus()).isEqualTo(CarStatus.Status.ERROR);

        assertThat(status.check(CheckType.INSURANCE).getFailureCount()).isEqualTo(3);
        assertThat(status.check(CheckType.INSPECTION).getFailureCount()).isEqualTo(2);
        assertThat(status.check(CheckType.VIGNETTE).getFailureCount()).isEqualTo(1);
        assertThat(status.check(CheckType.OBLIGATIONS).getFailureCount()).isEqualTo(5);

        assertThat(status.check(CheckType.INSURANCE).getLastError()).isEqualTo("network");
        assertThat(status.check(CheckType.INSPECTION).getLastError()).isEqualTo("captcha");
        assertThat(status.check(CheckType.VIGNETTE).getLastError()).isEqualTo("api");
        assertThat(status.check(CheckType.OBLIGATIONS).getLastError()).isEqualTo("down");
    }

    @Test
    void buildCarStatus_skipsInspectionWhenCaptchaUnavailable() {
        when(carStatusRepository.findByCarId(1L)).thenReturn(Optional.empty());
        when(captchaHealth.isAvailable()).thenReturn(false);

        when(insuranceClient.check("CA1234AB")).thenReturn(new InsurancePollingClient.InsuranceResult(true, LocalDateTime.now().plusDays(1), "ABC", false, null));
        when(vignetteClient.check("CA1234AB")).thenReturn(new VignettePollingClient.VignetteResult(true, LocalDateTime.now().plusDays(1), false, null));
        when(obligationsClient.check("8001010000", "CA1234AB")).thenReturn(new ObligationsPollingClient.ObligationsResult(false, null, false, null));

        ArgumentCaptor<CarStatus> saved = ArgumentCaptor.forClass(CarStatus.class);
        when(carStatusRepository.save(saved.capture())).thenAnswer(inv -> inv.getArgument(0));

        service.buildCarStatus(car);

        CarStatus status = saved.getValue();
        assertThat(status.check(CheckType.INSPECTION).getStatus()).isNull(); // not touched
        assertThat(status.check(CheckType.INSPECTION).getFailureCount()).isZero();
        assertThat(status.check(CheckType.INSPECTION).getLastError()).isNull();
    }

    @Test
    void buildCarStatus_skipsVignetteCheckAndClearsVignetteData_whenDisabledForCar() {
        car.setSkipVignetteCheck(true);
        CarStatus existing = new CarStatus();
        existing.setCar(car);
        existing.check(CheckType.VIGNETTE).setStatus(CarStatus.Status.INVALID);
        existing.setExpiry(CheckType.VIGNETTE, LocalDateTime.now().plusDays(3));
        existing.check(CheckType.VIGNETTE).setFailureCount(4);
        existing.check(CheckType.VIGNETTE).setLastError("boom");
        existing.check(CheckType.VIGNETTE).setNotifiedInvalid(true);
        when(carStatusRepository.findByCarId(1L)).thenReturn(Optional.of(existing));
        when(captchaHealth.isAvailable()).thenReturn(false);
        when(insuranceClient.check("CA1234AB")).thenReturn(new InsurancePollingClient.InsuranceResult(true, LocalDateTime.now().plusDays(5), "ABC Ins", false, null));
        when(obligationsClient.check("8001010000", "CA1234AB")).thenReturn(new ObligationsPollingClient.ObligationsResult(false, null, false, null));
        when(carStatusRepository.save(any(CarStatus.class))).thenAnswer(inv -> inv.getArgument(0));

        service.buildCarStatus(car);

        verifyNoInteractions(vignetteClient);
        assertThat(existing.check(CheckType.VIGNETTE).getStatus()).isNull();
        assertThat(existing.getVignetteExpiryDate()).isNull();
        assertThat(existing.check(CheckType.VIGNETTE).getFailureCount()).isZero();
        assertThat(existing.check(CheckType.VIGNETTE).getLastError()).isNull();
        assertThat(existing.check(CheckType.VIGNETTE).isNotifiedInvalid()).isFalse();
    }

    @Test
    void buildCarStatus_recordsTheFinesWithTheirDescription() {
        when(carStatusRepository.findByCarId(1L)).thenReturn(Optional.empty());
        when(captchaHealth.isAvailable()).thenReturn(false);
        when(insuranceClient.check("CA1234AB")).thenReturn(new InsurancePollingClient.InsuranceResult(true, LocalDateTime.now().plusDays(50), "X", false, null));
        when(vignetteClient.check("CA1234AB")).thenReturn(new VignettePollingClient.VignetteResult(true, LocalDateTime.now().plusDays(50), false, null));
        when(obligationsClient.check("8001010000", "CA1234AB")).thenReturn(new ObligationsPollingClient.ObligationsResult(false, null, false, null));
        when(sofiaClient.fines("CA1234AB", "8001010000")).thenReturn(new PresenceResult(true, "1 глоба, общо 50.00 €: №1", false, null));
        ArgumentCaptor<CarStatus> saved = ArgumentCaptor.forClass(CarStatus.class);
        when(carStatusRepository.save(saved.capture())).thenAnswer(inv -> inv.getArgument(0));

        service.buildCarStatus(car);

        CarStatus status = saved.getValue();
        assertThat(status.check(CheckType.FINES).getStatus()).isEqualTo(CarStatus.Status.INVALID);
        assertThat(status.description(CheckType.FINES)).isEqualTo("1 глоба, общо 50.00 €: №1");
        verify(sofiaClient, never()).clamp(anyString());   // clamp and towing have their own two-hour poll
    }

    @Test
    void checkClampAndTowing_recordsBothAndReportsANewFinding() {
        when(carStatusRepository.findByCarId(1L)).thenReturn(Optional.empty());
        when(sofiaClient.clamp("CA1234AB")).thenReturn(new PresenceResult(true, "Автомобилът е със скоба", false, null));
        ArgumentCaptor<CarStatus> saved = ArgumentCaptor.forClass(CarStatus.class);
        when(carStatusRepository.save(saved.capture())).thenAnswer(inv -> inv.getArgument(0));

        boolean newFinding = service.checkClampAndTowing(car);

        assertThat(newFinding).isTrue();
        CarStatus status = saved.getValue();
        assertThat(status.check(CheckType.CLAMP).getStatus()).isEqualTo(CarStatus.Status.INVALID);
        assertThat(status.description(CheckType.CLAMP)).isEqualTo("Автомобилът е със скоба");
        assertThat(status.check(CheckType.TOWING).getStatus()).isEqualTo(CarStatus.Status.VALID);
        assertThat(status.getLastChecked()).as("the daily poll's time is not touched").isNull();
        assertThat(status.getFrequentChecked()).as("the two-hourly time is stamped").isNotNull();
        verify(sofiaClient, never()).fines(anyString(), any());
    }

    @Test
    void checkClampAndTowing_doesNotReportAFindingTheOwnerWasAlreadyTold() {
        CarStatus existing = new CarStatus();
        existing.check(CheckType.CLAMP).setStatus(CarStatus.Status.INVALID);
        existing.check(CheckType.CLAMP).setNotifiedInvalid(true);
        when(carStatusRepository.findByCarId(1L)).thenReturn(Optional.of(existing));
        when(sofiaClient.clamp("CA1234AB")).thenReturn(new PresenceResult(true, "Автомобилът е със скоба", false, null));

        assertThat(service.checkClampAndTowing(car)).isFalse();
    }

    @Test
    void checkClampAndTowing_aFailedCheckKeepsTheOldAnswerAsAFailure() {
        CarStatus existing = new CarStatus();
        existing.check(CheckType.TOWING).setStatus(CarStatus.Status.VALID);
        when(carStatusRepository.findByCarId(1L)).thenReturn(Optional.of(existing));
        when(sofiaClient.towing("CA1234AB")).thenReturn(new PresenceResult(false, null, true, "down"));

        assertThat(service.checkClampAndTowing(car)).isFalse();

        assertThat(existing.check(CheckType.TOWING).getStatus()).isEqualTo(CarStatus.Status.ERROR);
        assertThat(existing.check(CheckType.TOWING).getLastError()).isEqualTo("down");
    }

    @Test
    void buildCarStatus_aRowMadeByTheClampCheckAloneIsStillAFirstPoll() {
        CarStatus onlyClamp = new CarStatus();
        onlyClamp.setCar(car);
        when(carStatusRepository.findByCarId(1L)).thenReturn(Optional.of(onlyClamp));
        when(captchaHealth.isAvailable()).thenReturn(false);
        when(insuranceClient.check("CA1234AB")).thenReturn(new InsurancePollingClient.InsuranceResult(true, LocalDateTime.now().plusDays(50), "X", false, null));
        when(vignetteClient.check("CA1234AB")).thenReturn(new VignettePollingClient.VignetteResult(true, LocalDateTime.now().plusDays(50), false, null));
        when(obligationsClient.check("8001010000", "CA1234AB")).thenReturn(new ObligationsPollingClient.ObligationsResult(false, null, false, null));

        assertThat(service.buildCarStatus(car)).isFalse();
    }

    @Test
    void buildCarStatus_checksTheZoneStickerOnlyForACarThatHasOne() {
        when(carStatusRepository.findByCarId(1L)).thenReturn(Optional.empty());
        when(captchaHealth.isAvailable()).thenReturn(false);
        when(insuranceClient.check("CA1234AB")).thenReturn(new InsurancePollingClient.InsuranceResult(true, LocalDateTime.now().plusDays(50), "X", false, null));
        when(vignetteClient.check("CA1234AB")).thenReturn(new VignettePollingClient.VignetteResult(true, LocalDateTime.now().plusDays(50), false, null));
        when(obligationsClient.check("8001010000", "CA1234AB")).thenReturn(new ObligationsPollingClient.ObligationsResult(false, null, false, null));
        LocalDateTime until = LocalDateTime.now().plusDays(90);
        when(sofiaClient.sticker("CA1234AB")).thenReturn(new StickerResult(true, until, false, null));
        ArgumentCaptor<CarStatus> saved = ArgumentCaptor.forClass(CarStatus.class);
        when(carStatusRepository.save(saved.capture())).thenAnswer(inv -> inv.getArgument(0));

        service.buildCarStatus(car);
        verify(sofiaClient, never()).sticker(anyString());

        car.setZoneSticker(true);
        service.buildCarStatus(car);

        CarStatus status = saved.getValue();
        assertThat(status.check(CheckType.STICKER).getStatus()).isEqualTo(CarStatus.Status.VALID);
        assertThat(status.expiry(CheckType.STICKER)).isEqualTo(until);
    }

    @Test
    void sofiaChecksSwitchedOff_skipFinesClampAndTowing() {
        when(carStatusRepository.findByCarId(1L)).thenReturn(Optional.empty());
        when(captchaHealth.isAvailable()).thenReturn(false);
        when(insuranceClient.check("CA1234AB")).thenReturn(new InsurancePollingClient.InsuranceResult(true, LocalDateTime.now().plusDays(50), "X", false, null));
        when(vignetteClient.check("CA1234AB")).thenReturn(new VignettePollingClient.VignetteResult(true, LocalDateTime.now().plusDays(50), false, null));
        when(obligationsClient.check("8001010000", "CA1234AB")).thenReturn(new ObligationsPollingClient.ObligationsResult(false, null, false, null));
        when(carStatusRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        car.setSkipSofiaChecks(true);

        service.buildCarStatus(car);
        boolean found = service.checkClampAndTowing(car);

        assertThat(found).isFalse();
        verify(sofiaClient, never()).fines(anyString(), any());
        verify(sofiaClient, never()).clamp(anyString());
        verify(sofiaClient, never()).towing(anyString());
    }

    private static InsurancePollingClient.InsuranceResult noPolicy() {
        return new InsurancePollingClient.InsuranceResult(false, null, null, false, null);
    }

    /** A car whose insurance ends at {@code expiry}; the other checks are fine. */
    private CarStatus insuredUntil(LocalDateTime expiry) {
        CarStatus existing = new CarStatus();
        existing.setCar(car);
        when(carStatusRepository.findByCarId(1L)).thenReturn(Optional.of(existing));
        when(insuranceClient.check("CA1234AB")).thenReturn(new InsurancePollingClient.InsuranceResult(true, expiry, "Old", false, null));
        when(vignetteClient.check("CA1234AB")).thenReturn(new VignettePollingClient.VignetteResult(true, LocalDateTime.now().plusDays(50), false, null));
        when(obligationsClient.check("8001010000", "CA1234AB")).thenReturn(new ObligationsPollingClient.ObligationsResult(false, null, false, null));
        return existing;
    }

    @Test
    void anExpiringPolicy_isLookedUpRightAfterItsLastMinute() {
        LocalDateTime expiry = LocalDateTime.now().plusDays(5).withHour(23).withMinute(59);
        CarStatus status = insuredUntil(expiry);
        when(insuranceClient.checkAt("CA1234AB", expiry.plusMinutes(1)))
                .thenReturn(new InsurancePollingClient.InsuranceResult(true, expiry.plusYears(1), "New", false, null));

        service.buildCarStatus(car);

        assertThat(status.getInsuranceExpiryDate()).isEqualTo(expiry);
        assertThat(status.insuranceRenewal().map(CarStatus.Renewal::until)).contains(expiry.plusYears(1));
        assertThat(status.insuranceRenewal().map(CarStatus.Renewal::company)).contains("New");
    }

    @Test
    void aFailedRenewalLookupKeepsWhatWasKnown_andNoPolicyClearsIt() {
        LocalDateTime expiry = LocalDateTime.now().plusDays(5);
        CarStatus status = insuredUntil(expiry);
        status.setInsuranceRenewal(new CarStatus.Renewal(expiry.plusYears(1), "New"));
        status.setInsuranceRenewalNotified(true);
        when(insuranceClient.checkAt(anyString(), any()))
                .thenReturn(new InsurancePollingClient.InsuranceResult(false, null, null, true, "down"));

        service.buildCarStatus(car);
        assertThat(status.insuranceRenewal().map(CarStatus.Renewal::until)).contains(expiry.plusYears(1));
        assertThat(status.isInsuranceRenewalNotified()).isTrue();

        when(insuranceClient.checkAt(anyString(), any())).thenReturn(noPolicy());
        service.buildCarStatus(car);
        assertThat(status.insuranceRenewal()).isEmpty();
        assertThat(status.isInsuranceRenewalNotified()).isFalse();
    }

    @Test
    void aPolicyFarFromItsEnd_isNotLookedUpAgain() {
        insuredUntil(LocalDateTime.now().plusDays(50));

        service.buildCarStatus(car);

        verify(insuranceClient, never()).checkAt(anyString(), any());
    }

    @Test
    void onlyAPolicyThatLastsLongerCountsAsARenewal() {
        LocalDateTime expiry = LocalDateTime.now().plusDays(5);
        CarStatus status = insuredUntil(expiry);
        for (LocalDateTime until : new LocalDateTime[]{expiry, null}) {
            when(insuranceClient.checkAt(anyString(), any()))
                    .thenReturn(new InsurancePollingClient.InsuranceResult(true, until, "New", false, null));

            service.buildCarStatus(car);

            assertThat(status.insuranceRenewal()).isEmpty();
        }
    }

    @Test
    void noRenewalIsLookedUpWithoutAValidPolicyWithAnEndDate() {
        insuredUntil(null);
        service.buildCarStatus(car);
        when(insuranceClient.check("CA1234AB")).thenReturn(
                new InsurancePollingClient.InsuranceResult(false, LocalDateTime.now().plusDays(5), null, false, null));
        service.buildCarStatus(car);

        verify(insuranceClient, never()).checkAt(anyString(), any());
    }

    @Test
    void theObligationsDescriptionIsStored() {
        CarStatus status = insuredUntil(LocalDateTime.now().plusDays(50));
        when(obligationsClient.check("8001010000", "CA1234AB"))
                .thenReturn(new ObligationsPollingClient.ObligationsResult(true, "1 фиш", false, null));

        service.buildCarStatus(car);

        assertThat(status.getObligationsDescription()).isEqualTo("1 фиш");
    }
}
