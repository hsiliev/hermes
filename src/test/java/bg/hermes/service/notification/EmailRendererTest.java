package bg.hermes.service.notification;

import bg.hermes.controller.Tone;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EmailRendererTest {

    private final EmailRenderer renderer = new EmailRenderer();

    private String render(List<Notice> notices) {
        return renderer.render(new EmailView("Напомняне за автомобил", "Имате следните напомняния:", notices,
                "Моля, предприемете необходимите действия.", "Отвори Хермес", "https://hermes.example/dashboard"));
    }

    @Test
    void showsThePlateTheMessageAndABadgeWithASymbolPerNotice() {
        String html = render(List.of(
                new Notice("CB0001TT", Tone.BAD, "Винетка липсва или е невалидна"),
                new Notice("CB0001TT", Tone.SOON, "Застраховка ГО изтича на 18.12.2026 23:10")));

        assertThat(html).contains("CB0001TT", "Винетка липсва или е невалидна", "Застраховка ГО изтича на 18.12.2026 23:10")
                .contains("#c0392b", "✕").contains("#f0a020", "!");
    }

    @Test
    void theButtonLinksToTheGivenAddress() {
        assertThat(render(List.of())).contains("href=\"https://hermes.example/dashboard\"").contains("Отвори Хермес");
    }

    @Test
    void textFromTheOutsideIsEscaped() {
        String html = render(List.of(new Notice("CB1", Tone.BAD, "Има задължения: <script>alert(1)</script>")));

        assertThat(html).doesNotContain("<script>").contains("&lt;script&gt;");
    }

    @Test
    void anEmailWithoutNoticesHasNoRows() {
        assertThat(render(List.of())).doesNotContain("class=\"notice\"");
    }
}
