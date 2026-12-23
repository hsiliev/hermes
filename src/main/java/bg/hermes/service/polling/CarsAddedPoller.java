package bg.hermes.service.polling;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Queues newly saved cars for polling once the transaction that saved them has committed. */
@Component
public class CarsAddedPoller {

    private final PollingQueue queue;

    public CarsAddedPoller(PollingQueue queue) {
        this.queue = queue;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void poll(CarsAdded event) {
        queue.submit(event.carIds(), false);
    }
}
