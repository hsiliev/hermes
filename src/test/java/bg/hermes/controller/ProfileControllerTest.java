package bg.hermes.controller;

import bg.hermes.model.User;
import bg.hermes.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class ProfileControllerTest {

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private UserService userService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(SecurityMockMvcConfigurers.springSecurity()).build();
        User user = new User();
        user.setId(1L);
        user.setUsername("testuser");
        when(userService.findByUsername("testuser")).thenReturn(Optional.of(user));
    }

    @Test
    @WithMockUser(username = "testuser")
    void saveProfile_savesEverythingTogetherAndConfirms() throws Exception {
        mockMvc.perform(post("/profile").with(csrf()).param("email", "new@example.com").param("egn", "9001010015")
                        .param("registrationNumbers", "CB0001TT", "PB0004KA").param("skipVignetteChecks", "false", "true")
                        .param("skipSofiaChecks", "true", "false").param("zoneStickers", "false", "true"))
                .andExpect(redirectedUrl("/profile"))
                .andExpect(flash().attribute("success", "Профилът е запазен."));

        verify(userService).updateProfile(any(), eq("new@example.com"), eq("9001010015"),
                eq(java.util.List.of("CB0001TT", "PB0004KA")), eq(java.util.List.of(new bg.hermes.service.CarOptions(false, true, false),
                        new bg.hermes.service.CarOptions(true, false, true))));
    }

    @Test
    @WithMockUser(username = "testuser")
    void saveProfile_showsTheProblemInsteadOfFailing() throws Exception {
        doThrow(new IllegalArgumentException("Невалиден регистрационен номер: CB#1"))
                .when(userService).updateProfile(any(), any(), any(), any(), any());

        mockMvc.perform(post("/profile").with(csrf()).param("email", "new@example.com").param("egn", "9001010015")
                        .param("registrationNumbers", "CB#1"))
                .andExpect(redirectedUrl("/profile"))
                .andExpect(flash().attribute("error", "Невалиден регистрационен номер: CB#1"));
    }

    @Test
    @WithMockUser(username = "testuser")
    void profile_hasOneFormAndOneSaveButton() throws Exception {
        String html = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/profile"))
                .andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html)
                .containsOnlyOnce("<form action=\"/profile\" method=\"post\"")
                .containsOnlyOnce("type=\"submit\" class=\"btn\">Запази<")
                .doesNotContain("Запази номерата").doesNotContain("Запази промените");
    }

    @Test
    @WithMockUser(username = "testuser")
    void profile_marksTheProfileLinkAsTheCurrentPage() throws Exception {
        String html = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/profile"))
                .andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html)
                .containsPattern("href=\"/profile\"[^>]*aria-current=\"page\"")
                .doesNotContainPattern("href=\"/dashboard\"[^>]*aria-current");
    }

    @Test
    @WithMockUser(username = "testuser")
    void profile_showsEachPlateNumberAsAPlateField() throws Exception {
        String html = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/profile"))
                .andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html)
                .containsPattern("class=\"plate-field\"[^>]*>\\s*<input[^>]*data-plate")
                .contains("plate-error");
    }

    @Test
    @WithMockUser(username = "testuser")
    void profile_offersTheChecksOfEachCarAsSwitches_andKeepsTheirFlagsAligned() throws Exception {
        String html = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/profile"))
                .andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html)
                .contains("class=\"opts\"").contains("Стикер за зона").contains("София: глоби, скоба, репатриране")
                .contains("name=\"skipSofiaChecks\"").contains("name=\"zoneStickers\"")
                .contains("id=\"carRowTemplate\"");
        // one row per car in the list, and the same markup once more in the "add a plate" template
        org.assertj.core.api.Assertions.assertThat(html.split("name=\"zoneStickers\"", -1).length - 1)
                .isEqualTo(html.split("name=\"registrationNumbers\"", -1).length - 1);
    }

    @Test
    @WithMockUser(username = "testuser")
    void profile_zoneStickerSwitchIsOffByDefault_andVignetteAndSofiaAreOn() throws Exception {
        String html = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/profile"))
                .andReturn().getResponse().getContentAsString();
        String template = html.substring(html.indexOf("id=\"carRowTemplate\""));

        org.assertj.core.api.Assertions.assertThat(inputTag(template, "zoneStickers")).doesNotContain("checked");
        org.assertj.core.api.Assertions.assertThat(inputTag(template, "skipSofiaChecks")).contains("checked");
        org.assertj.core.api.Assertions.assertThat(inputTag(template, "skipVignetteChecks")).contains("checked");
    }

    @Test
    @WithMockUser(username = "testuser")
    void profile_showsNoStrayCarRowOutsideTheCarsPanel() throws Exception {
        String html = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/profile"))
                .andReturn().getResponse().getContentAsString();
        String afterCars = html.substring(html.indexOf("Данни за профила"));

        org.assertj.core.api.Assertions.assertThat(afterCars.replaceAll("(?s)<template.*?</template>", ""))
                .doesNotContain("class=\"car-opt\"").doesNotContain("name=\"registrationNumbers\"");
    }

    private static String inputTag(String html, String field) {
        int at = html.indexOf("data-field=\"" + field + "\"");
        return html.substring(html.lastIndexOf("<input", at), html.indexOf('>', at));
    }
}
