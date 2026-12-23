package bg.hermes.service.polling;

import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class SofiaTrafficParserTest {

    // --- fines: 204 (empty body) means none; otherwise a JSON array as the site's own script reads it

    @Test
    void fines_emptyBodyMeansNoFines() {
        assertThat(SofiaTrafficParser.fines(null)).isEqualTo(new PresenceResult(false, null, false, null));
        assertThat(SofiaTrafficParser.fines("  ").present()).isFalse();
        assertThat(SofiaTrafficParser.fines("[]").present()).isFalse();
    }

    @Test
    void fines_describesEveryFineWithTheTotal() {
        String body = """
                [{"fish":"1234567890","regnum":"CB1234AB","dtMateus":"2026-12-01","sum":"50.00","code":"9876543210"},
                 {"fish":"1234567891","regnum":"CB1234AB","dtMateus":"2026-11-20","sum":20,"code":"9876543211"}]""";

        PresenceResult r = SofiaTrafficParser.fines(body);

        assertThat(r.present()).isTrue();
        assertThat(r.error()).isFalse();
        assertThat(r.description()).isEqualTo(
                "2 глоби, общо 70.00 €: №1234567890 от 01.12.2026 - 50.00 €; №1234567891 от 20.11.2026 - 20.00 €");
    }

    @Test
    void fines_aFineWithoutDateOrSumIsStillReported() {
        PresenceResult r = SofiaTrafficParser.fines("[{\"fish\":\"1\"}]");

        assertThat(r.present()).isTrue();
        assertThat(r.description()).startsWith("1 глоба").contains("№1");
    }

    @Test
    void fines_somethingThatIsNotJsonIsAnErrorNotAnAllClear() {
        PresenceResult r = SofiaTrafficParser.fines("<html>maintenance</html>");

        assertThat(r.error()).isTrue();
        assertThat(r.present()).isFalse();
    }

    // --- clamp: {"status":"NOT_FOUND",...} means none

    @Test
    void clamp_notFoundMeansNoClamp() {
        assertThat(SofiaTrafficParser.clamp("{\"status\":\"NOT_FOUND\",\"disablePayBtn\":true}").present()).isFalse();
    }

    @Test
    void clamp_aClampedCarIsReportedWithTheDateAndTheFineInEuro() {
        PresenceResult r = SofiaTrafficParser.clamp(
                "{\"status\":\"FOUND\",\"clampId\":5,\"clampDate\":\"2026-12-09 10:30:00\",\"dueFine\":5000,\"lat\":\"42.7\",\"lon\":\"23.3\"}");

        assertThat(r.present()).isTrue();
        assertThat(r.description()).isEqualTo("Автомобилът е със скоба от 09.12.2026 10:30, глоба 50.00 €");
    }

    @Test
    void clamp_aPaidFineIsNotAClamp() {
        assertThat(SofiaTrafficParser.clamp("{\"status\":\"FINE_PAID\"}").present()).isFalse();
    }

    @Test
    void clamp_aClampWithoutDetailsIsStillReported() {
        PresenceResult r = SofiaTrafficParser.clamp("{\"status\":\"FOUND\"}");

        assertThat(r.present()).isTrue();
        assertThat(r.description()).isEqualTo("Автомобилът е със скоба");
    }

    @Test
    void clamp_withoutAStatusIsAnError() {
        assertThat(SofiaTrafficParser.clamp("{}").error()).isTrue();
        assertThat(SofiaTrafficParser.clamp("").error()).isTrue();
        assertThat(SofiaTrafficParser.clamp("nope").error()).isTrue();
    }

    // --- towing: {"datetimeChecked":...} alone means none

    @Test
    void towing_onlyTheCheckTimeMeansNotTowed() {
        assertThat(SofiaTrafficParser.towing("{\"datetimeChecked\":\"2026-12-09 23:48:10\"}").present()).isFalse();
    }

    @Test
    void towing_aLicensePlateInTheAnswerMeansTowed_withWhereToGo() {
        PresenceResult r = SofiaTrafficParser.towing("{\"datetimeChecked\":\"2026-12-09 23:48:10\",\"licensePlate\":\"CB1234AB\","
                + "\"penaltyCarparkLocationDescription\":\"ул. Тест 1\",\"penaltyCarparkContactInfo\":\"02 123 456\"}");

        assertThat(r.present()).isTrue();
        assertThat(r.description()).isEqualTo("Автомобилът е репатриран. Паркинг: ул. Тест 1. Телефон: 02 123 456");
    }

    @Test
    void towing_otherFieldsWithoutALicensePlateAreNotTowing() {
        assertThat(SofiaTrafficParser.towing("{\"datetimeChecked\":\"2026-12-09 23:48:10\",\"note\":\"x\"}").present()).isFalse();
    }

    @Test
    void towing_notJsonIsAnError() {
        assertThat(SofiaTrafficParser.towing("").error()).isTrue();
        assertThat(SofiaTrafficParser.towing("<html>").error()).isTrue();
    }

    // --- the electronic parking-zone sticker: vignetteStatusCode, as the site's own script reads it

    @Test
    void sticker_publishedIsValidUntilTheEndOfItsLastDay() {
        var r = SofiaTrafficParser.sticker("{\"vignetteStatusCode\":\"PUBLISHED\",\"dateFrom\":\"2026-01-01\",\"dateTo\":\"2026-12-31\",\"regNum\":\"CB1234AB\",\"vignetteNum\":\"77\"}");

        assertThat(r.error()).isFalse();
        assertThat(r.valid()).isTrue();
        assertThat(r.expiryDate()).isEqualTo(LocalDateTime.of(2026, 12, 31, 23, 59));
    }

    @Test
    void sticker_expiredKeepsItsEndDate() {
        var r = SofiaTrafficParser.sticker("{\"vignetteStatusCode\":\"EXPIRED\",\"dateTo\":\"2026-03-31\"}");

        assertThat(r.valid()).isFalse();
        assertThat(r.error()).isFalse();
        assertThat(r.expiryDate()).isEqualTo(LocalDateTime.of(2026, 3, 31, 23, 59));
    }

    @Test
    void sticker_waitingForPaymentIsNotYetValid() {
        var r = SofiaTrafficParser.sticker("{\"vignetteStatusCode\":\"EXPECT_PAYMENT\",\"dateFrom\":\"2026-12-10\"}");

        assertThat(r.valid()).isFalse();
        assertThat(r.error()).isFalse();
    }

    @Test
    void sticker_noAnswerMeansThereIsNoSticker() {
        assertThat(SofiaTrafficParser.sticker(null).valid()).isFalse();
        assertThat(SofiaTrafficParser.sticker("").error()).isFalse();
        assertThat(SofiaTrafficParser.sticker("[]").error()).isFalse();
    }

    @Test
    void sticker_anUnknownStatusOrNonsenseIsAnError() {
        assertThat(SofiaTrafficParser.sticker("{\"vignetteStatusCode\":\"WHATEVER\"}").error()).isTrue();
        assertThat(SofiaTrafficParser.sticker("<html>").error()).isTrue();
    }
}
