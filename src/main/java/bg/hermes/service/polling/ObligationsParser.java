package bg.hermes.service.polling;

import bg.hermes.service.polling.ObligationsPollingClient.ApiResponse;
import bg.hermes.service.polling.ObligationsPollingClient.ObligationsData;
import bg.hermes.service.polling.ObligationsPollingClient.ObligationsResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Turns the answer of the obligations service into a result: no HTTP, so it can be tested on built answers. */
final class ObligationsParser {

    private static final Logger log = LoggerFactory.getLogger(ObligationsParser.class);

    private ObligationsParser() {
    }

    static ObligationsResult parse(ApiResponse api, String registrationNumber) {
        if (api == null || api.obligationsData() == null || api.obligationsData().isEmpty()) {
            log.info("No obligations (empty API response) for {}", registrationNumber);
            return new ObligationsResult(false, null, false, null);
        }

        int total = 0;
        boolean anyError = false;
        for (ObligationsData d : api.obligationsData()) {
            anyError = anyError || d.errorReadingData();
            if (d.obligations() != null) {
                total += d.obligations().size();
            }
        }

        if (anyError) {
            log.warn("Obligations API reported reading error for {}", registrationNumber);
        }

        if (total <= 0) {
            log.info("No obligations found for {}", registrationNumber);
            return new ObligationsResult(false, null, false, null);
        }

        String description = "Намерени задължения: " + total + ": " + api.obligationsData();
        return new ObligationsResult(true, description, false, null);
    }
}
