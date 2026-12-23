package bg.hermes.service.polling;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Asks the Sofia Traffic services for fines (plate and owner's ЕГН), a wheel clamp and a tow (plate only). */
@Component
public class SofiaTrafficClient {

    private static final Logger log = LoggerFactory.getLogger(SofiaTrafficClient.class);

    private final RestClient restClient;
    private final String paymentSite;
    private final String parkingSite;

    @Autowired
    public SofiaTrafficClient(RestClient.Builder builder) {
        this(builder, "https://pay.sofiatraffic.bg", "https://www.sofiatraffic.bg/bg/parking");
    }

    SofiaTrafficClient(RestClient.Builder builder, String paymentSite, String parkingSite) {
        this.restClient = builder.build();
        this.paymentSite = paymentSite;
        this.parkingSite = parkingSite;
    }

    /** The fines are asked on the trailing-slash address: without the slash the site redirects. */
    public PresenceResult fines(String plate, String egn) {
        if (egn == null || egn.isBlank()) {
            return PresenceResult.failed("No EGN to check the fines with");
        }
        log.info("Checking Sofia fines for {}", plate);
        PresenceResult result = ask(plate, () -> SofiaTrafficParser.fines(restClient.get()
                .uri(paymentSite + "/parking/fines/?regNum={plate}&identNum={egn}", plate, egn)
                .retrieve().body(String.class)));
        // an error message can quote the address, and the address holds the ЕГН
        return result.error() && result.errorMessage() != null
                ? PresenceResult.failed(result.errorMessage().replace(egn, "***")) : result;
    }

    public PresenceResult clamp(String plate) {
        log.info("Checking wheel clamp for {}", plate);
        return ask(plate, () -> SofiaTrafficParser.clamp(get(parkingSite + "/clamp/{plate}", plate)));
    }

    public PresenceResult towing(String plate) {
        log.info("Checking towing for {}", plate);
        return ask(plate, () -> SofiaTrafficParser.towing(get(parkingSite + "/towing/{plate}", plate)));
    }

    public StickerResult sticker(String plate) {
        log.info("Checking the zone sticker for {}", plate);
        try {
            return SofiaTrafficParser.sticker(get(parkingSite + "/sticker/{plate}", plate));
        } catch (Exception e) {
            log.warn("Sofia Traffic check failed for {}: {}", plate, e.getMessage());
            return new StickerResult(false, null, true, e.getMessage());
        }
    }

    private String get(String url, String plate) {
        return restClient.get().uri(url, plate).retrieve().body(String.class);
    }

    private PresenceResult ask(String plate, java.util.function.Supplier<PresenceResult> request) {
        try {
            return request.get();
        } catch (Exception e) {
            log.warn("Sofia Traffic check failed for {}: {}", plate, e.getMessage());
            return PresenceResult.failed(e.getMessage());
        }
    }
}
