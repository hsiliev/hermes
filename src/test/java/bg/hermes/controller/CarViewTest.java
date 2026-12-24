package bg.hermes.controller;

import bg.hermes.model.Car;
import bg.hermes.model.CarStatus;
import bg.hermes.model.CarStatus.Status;
import bg.hermes.model.CheckType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class CarViewTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 9, 12, 0);

    private Car car;
    private CarStatus status;

    @BeforeEach
    void setUp() {
        car = new Car();
        car.setRegistrationNumber("CB0001TT");
        status = new CarStatus();
        car.setStatus(status);
        allValid();
    }

    private void allValid() {
        status.check(CheckType.INSURANCE).setStatus(Status.VALID);
        status.setExpiry(CheckType.INSURANCE, NOW.plusDays(200));
        status.check(CheckType.INSPECTION).setStatus(Status.VALID);
        status.setExpiry(CheckType.INSPECTION, NOW.plusDays(200));
        status.check(CheckType.VIGNETTE).setStatus(Status.VALID);
        status.setExpiry(CheckType.VIGNETTE, NOW.plusDays(200));
        status.check(CheckType.OBLIGATIONS).setStatus(Status.VALID);
        status.check(CheckType.FINES).setStatus(Status.VALID);
        status.check(CheckType.CLAMP).setStatus(Status.VALID);
        status.check(CheckType.TOWING).setStatus(Status.VALID);
    }

    private CarView view() {
        return CarView.of(car, NOW, 14);
    }

    private CheckView check(int index) {
        return view().checks().get(index);
    }

    @Test
    void everythingValid_saysAllIsFine() {
        assertThat(view().verdict()).isEqualTo("Всичко е наред");
        assertThat(view().tone()).isEqualTo(Tone.OK);
        assertThat(view().checks()).extracting(CheckView::tone).containsOnly(Tone.OK);
        assertThat(check(0).title()).isEqualTo("Застраховка ГО");
        assertThat(check(0).state()).isEqualTo("Валидна");
        assertThat(check(0).date()).isEqualTo("до 27.06.2027");
    }

    @Test
    void validButExpiringWithinThreshold_warnsWithDaysLeft() {
        status.setExpiry(CheckType.INSURANCE, NOW.plusDays(9));

        assertThat(check(0).tone()).isEqualTo(Tone.SOON);
        assertThat(check(0).state()).isEqualTo("Изтича след 9 дни");
        assertThat(view().verdict()).isEqualTo("1 за внимание");
        assertThat(view().tone()).isEqualTo(Tone.SOON);
    }

    @Test
    void expiringToday_saysToday() {
        status.setExpiry(CheckType.INSPECTION, NOW.plusHours(3));

        assertThat(check(1).state()).isEqualTo("Изтича днес");
    }

    @Test
    void invalidService_isAProblemAndOutranksWarnings() {
        status.check(CheckType.INSURANCE).setStatus(Status.INVALID);
        status.setExpiry(CheckType.INSURANCE, null);
        status.setExpiry(CheckType.VIGNETTE, NOW.plusDays(3));

        assertThat(check(0).tone()).isEqualTo(Tone.BAD);
        assertThat(check(0).state()).isEqualTo("Липсва или е изтекла");
        assertThat(check(0).date()).isEmpty();
        assertThat(view().verdict()).isEqualTo("2 за внимание");
        assertThat(view().tone()).isEqualTo(Tone.BAD);
    }

    @Test
    void obligations_showTheirDescription() {
        status.check(CheckType.OBLIGATIONS).setStatus(Status.INVALID);
        status.setObligationsDescription("Глоба 50 лв.");

        assertThat(check(3).tone()).isEqualTo(Tone.BAD);
        assertThat(check(3).state()).isEqualTo("Има задължения");
        assertThat(check(3).detail()).isEqualTo("Глоба 50 лв.");
    }

    @Test
    void skippedVignette_isOffAndDoesNotCountAgainstTheCar() {
        car.setSkipVignetteCheck(true);
        status.check(CheckType.VIGNETTE).setStatus(null);

        assertThat(check(2).tone()).isEqualTo(Tone.OFF);
        assertThat(check(2).state()).isEqualTo("Не се проверява");
        assertThat(view().verdict()).isEqualTo("Всичко е наред");
    }

    @Test
    void failedOrMissingChecks_areUnknownNotProblems() {
        status.check(CheckType.INSURANCE).setStatus(Status.ERROR);
        status.check(CheckType.INSPECTION).setStatus(null);

        assertThat(check(0).tone()).isEqualTo(Tone.UNKNOWN);
        assertThat(check(0).state()).isEqualTo("Не успяхме да проверим");
        assertThat(check(1).state()).isEqualTo("Още не е проверен");
        assertThat(view().tone()).isEqualTo(Tone.OK);
    }

    @Test
    void carNeverPolled_hasNoChecks() {
        car.setStatus(null);

        assertThat(view().verdict()).isEqualTo("Още не е проверен");
        assertThat(view().tone()).isEqualTo(Tone.UNKNOWN);
        assertThat(view().checks()).isEmpty();
    }

    @Test
    void plateIsTheRegistrationNumber() {
        assertThat(view().plate()).isEqualTo("CB0001TT");
    }

    private void failingFor(CheckType type, int days, String error) {
        var state = status.check(type);
        state.failed(error, NOW.minusDays(days));
        state.failed(error, NOW.minusHours(1));
    }

    @Test
    void aCheckThatCannotBeReadSaysHowLongAndKeepsTheErrorInTheDetails() {
        failingFor(CheckType.OBLIGATIONS, 3, "сайтът не отговори");

        CheckView check = check(3);

        assertThat(check.tone()).isEqualTo(Tone.UNKNOWN);
        assertThat(check.state()).isEqualTo("Не успяхме да проверим");
        assertThat(check.trouble().headline()).isEqualTo("Проблем от 3 дни.");
        assertThat(check.trouble().advice()).isEqualTo("Проверката не успя. Хермес пробва отново всеки ден.");
        assertThat(check.trouble().details())
                .containsExactly("Последна грешка: сайтът не отговори", "Неуспешни проверки подред: 2");
        assertThat(view().verdict()).isEqualTo("Всичко е наред");
    }

    @Test
    void afterFiveDaysTheProblemNeedsAttentionAndTheOwnerIsToldToCheckByHand() {
        failingFor(CheckType.INSPECTION, 5, "кодът не се разпознава");

        CheckView check = check(1);

        assertThat(check.tone()).isEqualTo(Tone.SOON);
        assertThat(check.trouble().headline()).isEqualTo("Проблем от 5 дни.");
        assertThat(check.trouble().advice()).isEqualTo("Проверката не успя. Проверете ръчно на сайта.");
        assertThat(view().verdict()).isEqualTo("1 за внимание");
        assertThat(view().tone()).isEqualTo(Tone.SOON);
    }

    @Test
    void theDaysReadNaturally() {
        failingFor(CheckType.INSURANCE, 0, "x");
        assertThat(check(0).trouble().headline()).isEqualTo("Проблем от днес.");

        failingFor(CheckType.VIGNETTE, 1, "x");
        assertThat(check(2).trouble().headline()).isEqualTo("Проблем от 1 ден.");
    }

    @Test
    void aWorkingCheckHasNoTrouble() {
        assertThat(view().checks()).extracting(CheckView::trouble).containsOnlyNulls();
    }

    @Test
    void theReasonIsPlainBulgarianWhateverTheTechnicalError() {
        failingFor(CheckType.INSURANCE, 1, "ALTCHA challenge solve failed");
        failingFor(CheckType.INSPECTION, 1, "CAPTCHA or endpoint flow failed after attempts");
        failingFor(CheckType.VIGNETTE, 1, "Empty response body");
        failingFor(CheckType.OBLIGATIONS, 1, "I/O error on GET request: Read timed out");

        assertThat(check(0).trouble().advice()).startsWith("Не успяхме да решим защитата на сайта.");
        assertThat(check(1).trouble().advice()).startsWith("Не успяхме да решим защитата на сайта.");
        assertThat(check(2).trouble().advice()).startsWith("Сайтът върна неочакван отговор.");
        assertThat(check(3).trouble().advice()).startsWith("Сайтът не отговори.");
        assertThat(check(0).trouble().details()).contains("Последна грешка: ALTCHA challenge solve failed");
    }

    @Test
    void fines_showTheirDescriptionAndCountAgainstTheCar() {
        status.check(CheckType.FINES).setStatus(Status.INVALID);
        status.setDescription(CheckType.FINES, "1 глоба, общо 50.00 €: №1");

        CheckView fines = view().checks().stream().filter(c -> c.title().equals("Глоби")).findFirst().orElseThrow();
        assertThat(fines.tone()).isEqualTo(Tone.BAD);
        assertThat(fines.state()).isEqualTo("Има глоби");
        assertThat(fines.detail()).isEqualTo("1 глоба, общо 50.00 €: №1");
        assertThat(view().verdict()).isEqualTo("1 за внимание");
    }

    @Test
    void clampAndTowing_sayWhenTheCarHasOne() {
        status.check(CheckType.CLAMP).setStatus(Status.INVALID);
        status.check(CheckType.TOWING).setStatus(Status.INVALID);

        assertThat(view().checks()).filteredOn(c -> c.tone() == Tone.BAD)
                .extracting(CheckView::state).containsExactly("Със скоба", "Репатриран");
    }

    @Test
    void cleanClampAndTowing_sayThereIsNone() {
        assertThat(view().checks()).extracting(CheckView::state).contains("Няма скоба", "Не е репатриран");
    }

    @Test
    void sofiaGroup_holdsTheThreeSofiaChecksAndGeneralHoldsTheRest() {
        assertThat(view().sofia().name()).isEqualTo("София");
        assertThat(view().sofia().checks()).extracting(CheckView::title).containsExactly("Глоби", "Скоба", "Репатриране");
        assertThat(view().general()).extracting(CheckView::title)
                .containsExactly("Застраховка ГО", "Технически преглед", "Винетка", "Задължения");
    }

    @Test
    void sofiaGroup_isFoldedAndFineWhenAllIsClear() {
        assertThat(view().sofia().summary()).isEqualTo("Всичко е наред");
        assertThat(view().sofia().tone()).isEqualTo(Tone.OK);
        assertThat(view().sofia().open()).isFalse();
    }

    @Test
    void sofiaGroup_opensAndNamesTheProblem() {
        status.check(CheckType.FINES).setStatus(Status.INVALID);

        assertThat(view().sofia().summary()).isEqualTo("Има глоби");
        assertThat(view().sofia().tone()).isEqualTo(Tone.BAD);
        assertThat(view().sofia().open()).isTrue();
    }

    @Test
    void sofiaGroup_countsSeveralProblems() {
        status.check(CheckType.CLAMP).setStatus(Status.INVALID);
        status.check(CheckType.TOWING).setStatus(Status.INVALID);

        assertThat(view().sofia().summary()).isEqualTo("2 за внимание");
    }

    @Test
    void sofiaGroup_saysWhenNothingHasBeenCheckedYet() {
        status.check(CheckType.FINES).setStatus(null);

        assertThat(view().sofia().summary()).isEqualTo("Още не е проверено");
        assertThat(view().sofia().tone()).isEqualTo(Tone.UNKNOWN);
        assertThat(view().sofia().open()).isFalse();
    }

    @Test
    void aCarNotCheckedYetHasNoSofiaGroup() {
        car.setStatus(null);

        assertThat(view().sofia()).isNull();
        assertThat(view().general()).isEmpty();
    }

    @Test
    void footer_showsStoredUtcTimesInSofiaTime_todayAsWordAndOlderWithTheDate() {
        status.setLastChecked(LocalDateTime.of(2026, 12, 8, 6, 4));       // 08:04 in Sofia
        status.setFrequentChecked(LocalDateTime.of(2026, 12, 9, 5, 15));  // 07:15 in Sofia

        CarView view = CarView.of(car, NOW, 30);

        assertThat(view.lastChecked()).isEqualTo("08.12.2026 08:04");
        assertThat(view.frequentChecked()).isEqualTo("днес 07:15");
    }

    @Test
    void footer_yesterdayIsAWordToo_andAMissingTimeIsEmpty() {
        status.setFrequentChecked(LocalDateTime.of(2026, 12, 8, 21, 50));  // 23:50 in Sofia

        CarView view = CarView.of(car, NOW, 30);

        assertThat(view.frequentChecked()).isEqualTo("вчера 23:50");
        assertThat(view.lastChecked()).isEmpty();
    }

    @Test
    void footer_aTimeAfterMidnightInSofiaCountsAsTheNextDay() {
        status.setFrequentChecked(LocalDateTime.of(2026, 12, 8, 22, 30));  // 00:30 on the 9th in Sofia

        assertThat(CarView.of(car, NOW, 30).frequentChecked()).isEqualTo("днес 00:30");
    }

    @Test
    void footer_usesSummerTimeInSummer() {
        status.setLastChecked(LocalDateTime.of(2026, 7, 1, 6, 0));         // UTC+3 in July

        assertThat(CarView.of(car, LocalDateTime.of(2026, 7, 9, 12, 0), 30).lastChecked()).isEqualTo("01.07.2026 09:00");
    }

    @Test
    void anExpiringButRenewedInsurance_needsNoAttention() {
        status.setExpiry(CheckType.INSURANCE, NOW.plusDays(5));
        status.setInsuranceRenewal(new CarStatus.Renewal(NOW.plusDays(370), "New Ins"));

        assertThat(view().verdict()).isEqualTo("Всичко е наред");
        assertThat(check(0).state()).isEqualTo("Подновена");
        assertThat(check(0).date()).isEqualTo("до 14.12.2027");
    }
}
