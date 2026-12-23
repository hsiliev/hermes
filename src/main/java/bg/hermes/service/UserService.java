package bg.hermes.service;

import bg.hermes.model.Car;
import bg.hermes.model.Egn;
import bg.hermes.model.PlateNumber;
import bg.hermes.model.User;
import bg.hermes.repository.UserRepository;
import bg.hermes.repository.CarRepository;
import bg.hermes.service.polling.CarsAdded;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final CarRepository carRepository;

    private static final Logger log = LoggerFactory.getLogger(UserService.class);
    private final ApplicationEventPublisher events;

    @Value("${hermes.registration.polling.enabled:true}")
    private boolean pollingAfterRegistrationEnabled;

    @Value("${hermes.cars.update.polling.enabled:true}")
    private boolean pollingAfterCarsUpdateEnabled;

    public UserService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       ApplicationEventPublisher events,
                       CarRepository carRepository
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.events = events;
        this.carRepository = carRepository;
    }

    @Transactional
    public User registerUser(String username, String egn, String email, String password, List<String> registrationNumbers) {
        if (userRepository.existsByUsername(username)) {
            throw new IllegalArgumentException("Username already exists");
        }
        egn = Egn.parse(egn).value();
        if (userRepository.existsByEgn(egn)) {
            throw new IllegalArgumentException("ЕГН вече съществува");
        }
        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Email already exists");
        }

        User user = new User();
        user.setUsername(username);
        user.setEgn(egn);
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(password));

        for (PlateNumber plate : distinctPlates(registrationNumbers)) {
            Car car = new Car();
            car.setRegistrationNumber(plate.value());
            user.addCar(car);
        }

        User saved = userRepository.save(user);

        if (pollingAfterRegistrationEnabled) {
            pollAfterCommit(saved.getCars());
        } else {
            log.info("Skipping initial car status polling after registration (hermes.registration.polling.enabled=false) for user {}", username);
        }

        return saved;
    }

    // Polling is slow (captchas, delays between requests), so it runs asynchronously after the transaction commits:
    // the request neither waits for it nor holds row locks while it runs, and a polling failure cannot roll back the save.
    private void pollAfterCommit(List<Car> cars) {
        events.publishEvent(new CarsAdded(cars.stream().map(Car::getId).toList()));
    }

    private static List<PlateNumber> distinctPlates(List<String> registrationNumbers) {
        return registrationNumbers.stream()
                .map(PlateNumber::parse)
                .flatMap(Optional::stream)
                .distinct()
                .toList();
    }

    public Optional<User> findByUsername(String username) {
        return userRepository.findByUsername(username);
    }

    public Optional<User> findByEmail(String email) {
        return userRepository.findByEmail(email);
    }

    @Transactional
    public void updatePassword(User user, String newPassword) {
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    /**
     * The profile page's one save: the email, the ЕГН and the cars together. Everything is checked first (the plates
     * here, the email and ЕГН in {@link #updateAccount}), so one bad value saves nothing.
     */
    @Transactional
    public void updateProfile(User user, String newEmail, String newEgn,
                              List<String> registrationNumbers, List<CarOptions> options) {
        registrationNumbers.forEach(PlateNumber::parse); // throws for a bad plate before anything is changed
        updateAccount(user, newEmail, newEgn);
        updateCarsWithOptions(user, registrationNumbers, options);
    }

    /** Changes the email and the ЕГН together: both are checked first, so a bad one leaves the other unchanged. */
    @Transactional
    public void updateAccount(User user, String newEmail, String newEgn) {
        String egn = Egn.parse(newEgn).value();
        if (userRepository.existsByEmail(newEmail) && !user.getEmail().equals(newEmail)) {
            throw new IllegalArgumentException("Email already exists");
        }
        if (userRepository.existsByEgn(egn) && !egn.equals(user.getEgn())) {
            throw new IllegalArgumentException("ЕГН вече съществува");
        }
        user.setEmail(newEmail);
        user.setEgn(egn);
        userRepository.save(user);
    }

    @Transactional
    public void updateCars(User user, List<String> registrationNumbers) {
        updateCars(user, registrationNumbers, List.of());
    }

    /** Plates with only the vignette flag (aligned by index; missing entries are false). */
    @Transactional
    public void updateCars(User user, List<String> registrationNumbers, List<Boolean> skipVignetteChecks) {
        List<CarOptions> options = new ArrayList<>();
        for (int i = 0; i < registrationNumbers.size(); i++) {
            options.add(CarOptions.at(i, skipVignetteChecks, null, null));
        }
        updateCarsWithOptions(user, registrationNumbers, options);
    }

    /**
     * @param options per-entry choices aligned by index with {@code registrationNumbers};
     *                missing entries are the defaults
     */
    @Transactional
    public void updateCarsWithOptions(User user, List<String> registrationNumbers, List<CarOptions> options) {
        // Parse everything first, so an invalid plate changes nothing. The first entry of a plate wins.
        Map<PlateNumber, CarOptions> wanted = new LinkedHashMap<>();
        for (int i = 0; i < registrationNumbers.size(); i++) {
            CarOptions chosen = options != null && i < options.size() ? options.get(i) : CarOptions.DEFAULT;
            PlateNumber.parse(registrationNumbers.get(i)).ifPresent(plate -> wanted.putIfAbsent(plate, chosen));
        }

        Map<String, Car> existingCars = carRepository.findByOwnerId(user.getId()).stream()
                .collect(Collectors.toMap(Car::getRegistrationNumber, car -> car, (first, duplicate) -> first));

        user.getCars().clear();

        List<Car> addedCars = new ArrayList<>();
        wanted.forEach((plate, chosen) -> {
            Car car = existingCars.get(plate.value());
            if (car == null) {
                car = new Car();
                car.setRegistrationNumber(plate.value());
                addedCars.add(car);
            }
            car.setSkipVignetteCheck(chosen.skipVignette());
            car.setSkipSofiaChecks(chosen.skipSofia());
            car.setZoneSticker(chosen.zoneSticker());
            user.addCar(car);
        });
        carRepository.saveAll(user.getCars());
        userRepository.save(user);

        if (!addedCars.isEmpty()) {
            if (pollingAfterCarsUpdateEnabled) {
                pollAfterCommit(addedCars);
            } else {
                log.info("Skipping car status polling after cars update (hermes.cars.update.polling.enabled=false) for user {}",
                        user.getUsername());
            }
        }
    }
}
