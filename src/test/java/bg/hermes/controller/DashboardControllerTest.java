package bg.hermes.controller;

import bg.hermes.model.CheckType;
import bg.hermes.model.Car;
import bg.hermes.model.CarStatus;
import bg.hermes.model.User;
import bg.hermes.repository.CarRepository;
import bg.hermes.service.UserService;
import bg.hermes.service.polling.CaptchaDependenciesHealth;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class DashboardControllerTest {

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private CarRepository carRepository;

    @MockitoBean
    private CaptchaDependenciesHealth captchaHealth;

    private MockMvc mockMvc;
    private User user;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        user = new User();
        user.setId(1L);
        user.setUsername("testuser");
        user.setEmail("test@example.com");
        user.setEgn("1234567890");
        user.setPassword("encoded");

        when(userService.findByUsername("testuser")).thenReturn(Optional.of(user));
    }

    @Test
    @WithMockUser(username = "testuser")
    void dashboard_populatesModelAttributes() throws Exception {
        Car car = new Car();
        car.setRegistrationNumber("CA1234AB");

        when(carRepository.findByOwnerId(1L)).thenReturn(List.of(car));
        when(captchaHealth.isAvailable()).thenReturn(true);

        mockMvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard"))
                .andExpect(model().attribute("user", user))
                .andExpect(model().attributeExists("cars"))
                .andExpect(model().attribute("captchaDepsMissing", false));
    }

    @Test
    @WithMockUser(username = "testuser")
    void dashboard_setsCaptchaDepsMissing_whenDependenciesUnavailable() throws Exception {
        when(carRepository.findByOwnerId(1L)).thenReturn(List.of());
        when(captchaHealth.isAvailable()).thenReturn(false);

        mockMvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("captchaDepsMissing", true));
    }

    @Test
    @WithMockUser(username = "testuser")
    void dashboard_showsCarWithAllValidStatuses() throws Exception {
        Car car = new Car();
        car.setRegistrationNumber("CB5678CD");
        CarStatus status = new CarStatus();
        status.check(CheckType.INSURANCE).setStatus(CarStatus.Status.VALID);
        status.setExpiry(CheckType.INSURANCE, LocalDateTime.now().plusMonths(6));
        status.setInsuranceCompany("Allianz");
        status.check(CheckType.INSPECTION).setStatus(CarStatus.Status.VALID);
        status.setExpiry(CheckType.INSPECTION, LocalDateTime.now().plusMonths(3));
        status.check(CheckType.VIGNETTE).setStatus(CarStatus.Status.VALID);
        status.setExpiry(CheckType.VIGNETTE, LocalDateTime.now().plusDays(14));
        status.check(CheckType.OBLIGATIONS).setStatus(CarStatus.Status.VALID);
        car.setStatus(status);

        when(carRepository.findByOwnerId(1L)).thenReturn(List.of(car));
        when(captchaHealth.isAvailable()).thenReturn(true);

        mockMvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard"))
                .andExpect(model().attributeExists("cars"));
    }

    @Test
    @WithMockUser(username = "testuser")
    void dashboard_showsCarWithAllInvalidStatuses() throws Exception {
        Car car = new Car();
        car.setRegistrationNumber("CC9999EF");
        CarStatus status = new CarStatus();
        status.check(CheckType.INSURANCE).setStatus(CarStatus.Status.INVALID);
        status.check(CheckType.INSPECTION).setStatus(CarStatus.Status.INVALID);
        status.check(CheckType.VIGNETTE).setStatus(CarStatus.Status.INVALID);
        status.check(CheckType.OBLIGATIONS).setStatus(CarStatus.Status.INVALID);
        status.setObligationsDescription("Unpaid fine: 200 BGN");
        car.setStatus(status);

        when(carRepository.findByOwnerId(1L)).thenReturn(List.of(car));
        when(captchaHealth.isAvailable()).thenReturn(true);

        mockMvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard"))
                .andExpect(model().attributeExists("cars"));
    }

    @Test
    @WithMockUser(username = "testuser")
    void dashboard_showsCarWithAllErrorStatuses() throws Exception {
        Car car = new Car();
        car.setRegistrationNumber("CD1111GH");
        CarStatus status = new CarStatus();
        status.check(CheckType.INSURANCE).setStatus(CarStatus.Status.ERROR);
        status.check(CheckType.INSURANCE).setLastError("Connection timeout");
        status.check(CheckType.INSPECTION).setStatus(CarStatus.Status.ERROR);
        status.check(CheckType.INSPECTION).setLastError("Service unavailable");
        status.check(CheckType.VIGNETTE).setStatus(CarStatus.Status.ERROR);
        status.check(CheckType.VIGNETTE).setLastError("Parse error");
        status.check(CheckType.OBLIGATIONS).setStatus(CarStatus.Status.ERROR);
        status.check(CheckType.OBLIGATIONS).setLastError("Authentication failed");
        car.setStatus(status);

        when(carRepository.findByOwnerId(1L)).thenReturn(List.of(car));
        when(captchaHealth.isAvailable()).thenReturn(true);

        mockMvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard"))
                .andExpect(model().attributeExists("cars"));
    }

    @Test
    @WithMockUser(username = "testuser")
    void dashboard_showsCarWithNullStatuses() throws Exception {
        // Car that has never been polled — status is null
        Car car = new Car();
        car.setRegistrationNumber("CE2222IJ");

        when(carRepository.findByOwnerId(1L)).thenReturn(List.of(car));
        when(captchaHealth.isAvailable()).thenReturn(true);

        mockMvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard"))
                .andExpect(model().attributeExists("cars"));
    }

    @Test
    @WithMockUser(username = "testuser")
    void dashboard_showsMultipleCarsWithMixedStatuses() throws Exception {
        Car car1 = new Car();
        car1.setRegistrationNumber("CF3333KL");
        CarStatus status1 = new CarStatus();
        status1.check(CheckType.INSURANCE).setStatus(CarStatus.Status.VALID);
        status1.check(CheckType.INSPECTION).setStatus(CarStatus.Status.INVALID);
        status1.check(CheckType.VIGNETTE).setStatus(CarStatus.Status.ERROR);
        status1.check(CheckType.OBLIGATIONS).setStatus(CarStatus.Status.VALID);
        car1.setStatus(status1);

        Car car2 = new Car();
        car2.setRegistrationNumber("CG4444MN");
        // no status yet

        when(carRepository.findByOwnerId(1L)).thenReturn(List.of(car1, car2));
        when(captchaHealth.isAvailable()).thenReturn(true);

        mockMvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard"))
                .andExpect(model().attributeExists("cars"));
    }

    private static Car car(String plate, CheckType... invalid) {
        Car car = new Car();
        car.setRegistrationNumber(plate);
        CarStatus status = new CarStatus();
        for (CheckType type : invalid) {
            status.check(type).setStatus(CarStatus.Status.INVALID);
        }
        status.check(CheckType.INSURANCE).setStatus(
                java.util.Arrays.asList(invalid).contains(CheckType.INSURANCE) ? CarStatus.Status.INVALID : CarStatus.Status.VALID);
        status.setExpiry(CheckType.INSURANCE, LocalDateTime.now().plusDays(300));
        car.setStatus(status);
        return car;
    }

    @Test
    @WithMockUser(username = "testuser")
    @SuppressWarnings("unchecked")
    void dashboard_listsTheCarsThatNeedMostAttentionFirstAndKeepsTheOrderOtherwise() throws Exception {
        when(carRepository.findByOwnerId(1L)).thenReturn(List.of(
                car("A1111AA"), car("B2222BB", CheckType.INSPECTION), car("C3333CC"),
                car("D4444DD", CheckType.INSPECTION, CheckType.VIGNETTE), car("E5555EE", CheckType.INSPECTION)));
        when(captchaHealth.isAvailable()).thenReturn(true);

        var cars = (List<CarView>) mockMvc.perform(get("/dashboard")).andReturn().getModelAndView().getModel().get("cars");

        org.assertj.core.api.Assertions.assertThat(cars).extracting(CarView::plate)
                .containsExactly("D4444DD", "B2222BB", "E5555EE", "A1111AA", "C3333CC");
    }

    @Test
    @WithMockUser(username = "testuser")
    void dashboard_marksTheDashboardLinkAsTheCurrentPage() throws Exception {
        when(carRepository.findByOwnerId(1L)).thenReturn(List.of());
        when(captchaHealth.isAvailable()).thenReturn(true);

        String html = mockMvc.perform(get("/dashboard")).andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html)
                .containsPattern("href=\"/dashboard\"[^>]*aria-current=\"page\"")
                .doesNotContainPattern("href=\"/profile\"[^>]*aria-current");
    }

    @Test
    @WithMockUser(username = "testuser")
    void dashboard_siteLinkIsAnIconWithAnAccessibleName() throws Exception {
        Car car = new Car();
        car.setRegistrationNumber("CB5678CD");
        car.setStatus(new CarStatus());
        when(carRepository.findByOwnerId(1L)).thenReturn(List.of(car));
        when(captchaHealth.isAvailable()).thenReturn(true);

        String html = mockMvc.perform(get("/dashboard")).andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html)
                .containsPattern("class=\"site-link\"[^>]*aria-label=\"Провери на сайта\"")
                .doesNotContain(">Провери на сайта</a>");
    }

    @Test
    @WithMockUser(username = "testuser")
    void dashboard_sofiaGroupIsFoldedWhenClearAndOpenWhenThereIsAProblem() throws Exception {
        Car clear = new Car();
        clear.setRegistrationNumber("CB1111AA");
        CarStatus ok = new CarStatus();
        for (CheckType t : CheckType.values()) {
            ok.check(t).setStatus(CarStatus.Status.VALID);
        }
        clear.setStatus(ok);
        Car fined = new Car();
        fined.setRegistrationNumber("CB2222BB");
        CarStatus bad = new CarStatus();
        for (CheckType t : CheckType.values()) {
            bad.check(t).setStatus(CarStatus.Status.VALID);
        }
        bad.check(CheckType.FINES).setStatus(CarStatus.Status.INVALID);
        fined.setStatus(bad);
        when(carRepository.findByOwnerId(1L)).thenReturn(List.of(clear, fined));
        when(captchaHealth.isAvailable()).thenReturn(true);

        String html = mockMvc.perform(get("/dashboard")).andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html)
                .contains("<details class=\"group\">")
                .contains("<details class=\"group\" open")
                .contains("Всичко е наред")
                .contains("Има глоби");
    }
}
