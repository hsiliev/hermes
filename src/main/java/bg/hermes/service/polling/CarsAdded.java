package bg.hermes.service.polling;

import java.util.List;

/** Published when cars were saved; their status is polled once the saving transaction has committed. */
public record CarsAdded(List<Long> carIds) {
}
