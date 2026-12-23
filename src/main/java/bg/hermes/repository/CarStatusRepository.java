package bg.hermes.repository;

import bg.hermes.model.CarStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CarStatusRepository extends JpaRepository<CarStatus, Long> {

    Optional<CarStatus> findByCarId(Long carId);
}
