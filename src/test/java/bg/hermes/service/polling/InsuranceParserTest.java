package bg.hermes.service.polling;

import bg.hermes.service.polling.InsurancePollingClient.InsuranceResult;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/** Pins how the answer page of the guarantee fund is read. The pages are hand-made from what the parser looks for. */
class InsuranceParserTest {

    private InsuranceResult parse(String html) {
        return InsuranceParser.parse(html, "CB0001TT");
    }

    private static String page(String resultInner) {
        return "<html><body><div id=\"other\">x</div><div id=\"printresult\">" + resultInner + "</div></body></html>";
    }

    private static final String TABLE = """
            <table class="success-results">
              <tr><th>Застраховател</th><th>Полица</th></tr>
              <tr><td><a href="/c/dzi">ДЗИ - Общо застраховане</a></td><td>123</td></tr>
              <tr><td><a id="noprint" href="/pdf">Изтегли PDF</a></td></tr>
            </table>""";

    @Test
    void anEmptyAnswerIsAnError() {
        assertThat(parse("")).isEqualTo(new InsuranceResult(false, null, null, true, "Empty response body"));
        assertThat(parse(null)).isEqualTo(new InsuranceResult(false, null, null, true, "Empty response body"));
    }

    @Test
    void aPageWithoutTheResultSectionIsAnError() {
        assertThat(parse("<html><body>captcha</body></html>"))
                .isEqualTo(new InsuranceResult(false, null, null, true, "Missing result section in HTML"));
    }

    @Test
    void noValidPolicyIsNotAnError() {
        assertThat(parse(page("За този автомобил няма валидна застраховка")))
                .isEqualTo(new InsuranceResult(false, null, null, false, null));
    }

    @Test
    void aValidPolicyGivesTheCompanyFromTheFirstDataRowAndTheDateAtEndOfDay() {
        InsuranceResult result = parse(page("Има валидна застраховка до 31.12.2026" + TABLE));

        assertThat(result.valid()).isTrue();
        assertThat(result.error()).isFalse();
        assertThat(result.company()).isEqualTo("ДЗИ - Общо застраховане");
        assertThat(result.expiryDate()).isEqualTo(LocalDateTime.of(2026, 12, 31, 23, 59, 59));
    }

    @Test
    void aTimeAfterTheDateIsKept() {
        assertThat(parse(page("Застраховката е валидна до 01.10.2026 г. 23:59 ч." + TABLE)).expiryDate())
                .isEqualTo(LocalDateTime.of(2026, 10, 1, 23, 59));
    }

    @Test
    void theDateAfterTheKeywordWinsOverOtherDates() {
        assertThat(parse(page("Полица от 01.01.2026, валидна до 31.05.2026, издадена на 15.12.2025" + TABLE)).expiryDate())
                .isEqualTo(LocalDateTime.of(2026, 5, 31, 23, 59, 59));
    }

    @Test
    void withoutAKeywordTheLastDateInTheTextIsTheExpiry() {
        assertThat(parse(page("Валидна полица 01.01.2026 31.05.2026" + TABLE)).expiryDate())
                .isEqualTo(LocalDateTime.of(2026, 5, 31, 23, 59, 59));
    }

    @Test
    void aValidPolicyWithoutADateHasNoExpiry() {
        InsuranceResult result = parse(page("Има валидна застраховка" + TABLE));

        assertThat(result.valid()).isTrue();
        assertThat(result.expiryDate()).isNull();
    }

    @Test
    void theCompanyIsFoundInPlainTextWhenThereIsNoTable() {
        assertThat(parse(page("Има валидна застраховка. застрахователна компания: ЗАД Алианц България, до 31.12.2026")).company())
                .isEqualTo("ЗАД Алианц България");
    }

    @Test
    void theCompanyIsTheCellTextWhenItHasNoLink() {
        String table = "<table class=\"success-results\"><tr><td>Лев Инс</td></tr></table>";

        assertThat(parse(page("Има валидна застраховка до 31.12.2026" + table)).company()).isEqualTo("Лев Инс");
    }

    @Test
    void textThatSaysNothingKnownIsNotAnErrorAndNotValid() {
        assertThat(parse(page("Услугата е временно недостъпна")))
                .isEqualTo(new InsuranceResult(false, null, null, false, null));
    }
}
