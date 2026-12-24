package bg.hermes.service.notification;

import bg.hermes.controller.Tone;
import bg.hermes.model.Car;
import bg.hermes.model.CarStatus;
import bg.hermes.model.CarStatus.Status;
import bg.hermes.model.CheckType;
import bg.hermes.model.User;
import bg.hermes.repository.CarStatusRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final DateTimeFormatter EXPIRY_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final EmailService emailService;
    private final CarStatusRepository carStatusRepository;
    private final EmailRenderer renderer;

    @Value("${hermes.notification.days-before-expiry:14}")
    private int daysBeforeExpiry;

    @Value("${hermes.base-url:http://localhost:8080}")
    private String baseUrl = "http://localhost:8080";

    public NotificationService(EmailService emailService, CarStatusRepository carStatusRepository, EmailRenderer renderer) {
        this.emailService = emailService;
        this.carStatusRepository = carStatusRepository;
        this.renderer = renderer;
    }

    private boolean sendMail(String to, String subject, String text, EmailView view) {
        return emailService.send(to, subject, text, renderer.render(view));
    }

    private EmailView dashboardView(String heading, String intro, List<Notice> notices, String closing) {
        return new EmailView(heading, intro, notices, closing, "Отвори Хермес", baseUrl + "/dashboard");
    }

    @Async
    public void notifyCarOwner(Car car) {
        List<Notice> notices = buildNotices(car);
        if (!notices.isEmpty()) {
            User owner = car.getOwner();
            if (owner != null && owner.getEmail() != null && !owner.getEmail().isBlank()) {
                boolean sent = sendNotificationEmail(owner.getEmail(), notices);
                markNotified(car, notices, sent);
            } else {
                log.warn("Skipping notification for car {} due to missing owner email", car.getRegistrationNumber());
            }
        }
    }

    /**
     * Remembers what was just sent: invalid services, so we can later send a "fixed" email, and an announced
     * insurance renewal, so it is not said again. The renewal is said only once, so it counts only when sent.
     */
    private void markNotified(Car car, List<Notice> notices, boolean sent) {
        var status = car.getStatus();
        if (status == null) {
            return;
        }
        boolean changed = false;
        for (CheckType type : checksOf(car)) {
            var state = status.check(type);
            if (state.getStatus() == Status.INVALID && !state.isNotifiedInvalid()) {
                state.setNotifiedInvalid(true);
                changed = true;
            }
        }
        if (sent && status.insuranceRenewed() && notices.contains(renewalNotice(car.getRegistrationNumber(), status))) {
            status.setInsuranceRenewalNotified(true);
            changed = true;
        }
        if (changed) {
            carStatusRepository.save(status);
        }
    }

    /** The checks that apply to the car: all of them, except the ones switched off for the car. */
    private static List<CheckType> checksOf(Car car) {
        return Arrays.stream(CheckType.values())
                .filter(car::isChecked)
                .toList();
    }

    List<Notice> buildNotices(Car car) {
        CarStatus status = car.getStatus();
        if (status == null) {
            return List.of();
        }
        List<Notice> notices = new ArrayList<>();
        String plate = car.getRegistrationNumber();
        LocalDateTime threshold = LocalDateTime.now().plusDays(daysBeforeExpiry);

        for (CheckType type : checksOf(car)) {
            Notice notice;
            if (type == CheckType.INSURANCE && status.insuranceRenewed()) {
                notice = status.isInsuranceRenewalNotified() ? null : renewalNotice(plate, status);
            } else if (type.expires()) {
                notice = expiryNotice(plate, type, status.status(type), status.expiry(type), threshold);
            } else {
                notice = presenceNotice(plate, type, status.status(type), status.description(type));
            }
            if (notice != null) {
                notices.add(notice);
            }
        }
        notices.addAll(failingNotices(plate, status, checksOf(car), LocalDateTime.now()));
        return notices;
    }

    private static Notice renewalNotice(String plate, CarStatus status) {
        var renewal = status.insuranceRenewal().orElseThrow();
        String company = renewal.company() == null ? "" : " (" + renewal.company() + ")";
        return new Notice(plate, Tone.OK, String.format(CheckType.INSURANCE.expiryMessage(),
                status.getInsuranceExpiryDate().format(EXPIRY_FORMAT))
                + ", но намерихме нова полица без прекъсване" + company
                + ", валидна до " + renewal.until().format(EXPIRY_FORMAT));
    }

    /** Only real problems (INVALID) or a valid item that expires soon; ERROR/unknown are covered by the failing warning. */
    private static Notice expiryNotice(String plate, CheckType type, Status status, LocalDateTime expiry,
                                       LocalDateTime threshold) {
        if (status == Status.INVALID) {
            return new Notice(plate, Tone.BAD, type.missingMessage());
        }
        if (expiry != null && expiry.isBefore(threshold)) {
            return new Notice(plate, Tone.SOON, String.format(type.expiryMessage(), expiry.format(EXPIRY_FORMAT)));
        }
        return null;
    }

    /** INVALID means something is present (obligations, fines, a clamp, a tow); VALID means none; ERROR/unknown give no notice. */
    private static Notice presenceNotice(String plate, CheckType type, Status status, String description) {
        if (status != Status.INVALID) {
            return null;
        }
        return new Notice(plate, Tone.BAD, type.presence().notice() + (description != null ? description : ""));
    }

    /** One notice per check that has been failing long enough that the owner should look at the site by hand. */
    private static List<Notice> failingNotices(String plate, CarStatus status, List<CheckType> checks, LocalDateTime now) {
        return checks.stream()
                .filter(type -> status.check(type).failingLong(now))
                .map(type -> new Notice(plate, Tone.SOON, "Внимание: не успяхме да проверим " + type.noun() + " от "
                        + status.check(type).daysFailing(now) + " дни. Проверете ръчно на сайта."))
                .toList();
    }

    public void sendPasswordResetEmail(String email, String resetLink) {
        String subject = "Хермес ⚚ - Възстановяване на парола";
        String body = "За да възстановите паролата си, моля кликнете на следния линк:\n\n"
                + resetLink + "\n\nАко не сте поискали смяна на парола, моля игнорирайте този имейл.\n\nПоздрави,\nХермес ⚚";
        sendMail(email, subject, body, new EmailView("Възстановяване на парола",
                "За да възстановите паролата си, моля натиснете бутона.", List.of(),
                "Ако не сте поискали смяна на парола, моля игнорирайте този имейл.", "Смени паролата", resetLink));
    }

    /**
     * Sends a one-time notification to the user when a car is successfully polled for the first time.
     */
    @Async
    public void sendFirstSuccessfulPollEmail(Car car) {
        String email = car.getOwner().getEmail();
        if (email == null || email.isBlank()) {
            log.warn("Cannot send first successful poll email, owner email is null or blank for car {}", car.getId());
            return;
        }
        List<Notice> notices = buildNotices(car);
        String subject = "Хермес ⚚ - Успешна първа проверка";
        String body = "Здравейте,\n\n" +
                "Успешно извършихме първа проверка за автомобила с регистрационен номер " +
                car.getRegistrationNumber() + ". От този момент ще получавате известия при промени и изтичащи срокове.\n\n" +
                notices.stream().map(Notice::textLine).collect(Collectors.joining()) +
                "Поздрави,\nХермес ⚚";
        boolean sent = sendMail(email, subject, body, dashboardView("Успешна първа проверка",
                "Успешно извършихме първа проверка за автомобила " + car.getRegistrationNumber()
                        + ". От този момент ще получавате известия при промени и изтичащи срокове.",
                notices, null));
        markNotified(car, notices, sent);
    }

    /**
     * After a poll: tells the owner about services that were reported as invalid before and are valid again,
     * and clears their flags (saved before the email goes out, so a failure cannot make it repeat).
     */
    public void notifyFixedServices(Car car) {
        var status = car.getStatus();
        if (status == null) {
            return;
        }
        List<String> fixed = new ArrayList<>();
        for (CheckType type : checksOf(car)) {
            var state = status.check(type);
            if (state.isNotifiedInvalid() && state.getStatus() == Status.VALID) {
                fixed.add(type.fixedMessage());
                state.setNotifiedInvalid(false);
            }
        }
        if (!fixed.isEmpty()) {
            carStatusRepository.save(status);
            sendFixEmail(car, fixed.toArray(new String[0]));
        }
    }

    @Async
    public void sendFixEmail(Car car, String[] fixedServices) {
        String email = car.getOwner() != null ? car.getOwner().getEmail() : null;
        if (email == null || email.isBlank() || fixedServices == null || fixedServices.length == 0) {
            return;
        }
        String subject = "Хермес ⚚ - Проблемът е отстранен";
        StringBuilder body = new StringBuilder();
        body.append("Здравейте,\n\n");
        body.append("За автомобила с регистрационен номер ").append(car.getRegistrationNumber()).append(" следните проблеми бяха отстранени:\n\n");
        for (String s : fixedServices) {
            body.append("- ").append(s).append("\n");
        }
        body.append("\nПоздрави,\nХермес ⚚");
        List<Notice> notices = Arrays.stream(fixedServices)
                .map(message -> new Notice(car.getRegistrationNumber(), Tone.OK, message)).toList();
        sendMail(email, subject, body.toString(), dashboardView("Проблемът е отстранен",
                "За автомобила " + car.getRegistrationNumber() + " следните проблеми бяха отстранени:", notices, null));
    }

    private boolean sendNotificationEmail(String email, List<Notice> notices) {
        String closing = notices.stream().allMatch(n -> n.tone() == Tone.OK)
                ? "Не е нужно да правите нищо."
                : "Моля, предприемете необходимите действия.";
        String subject = "Хермес ⚚ - Напомняне за автомобил";
        String body = "Здравейте,\n\nИмате следните напомняния:\n\n"
                + notices.stream().map(Notice::textLine).collect(Collectors.joining())
                + "\n" + closing + "\n\nПоздрави,\nХермес ⚚";
        return sendMail(email, subject, body, dashboardView("Напомняне за автомобил", "Имате следните напомняния:", notices,
                closing));
    }
}
