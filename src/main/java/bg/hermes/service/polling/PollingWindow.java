package bg.hermes.service.polling;

import org.springframework.stereotype.Component;

import java.time.LocalTime;
import java.time.ZoneId;

/** The hours of the day (Sofia time) in which the scheduled polling may call the external services. */
@Component
public class PollingWindow {

    private static final LocalTime START = LocalTime.of(8, 0);
    private static final LocalTime END = LocalTime.of(18, 0);
    public static final String ZONE_ID = "Europe/Sofia";

    public boolean isOpen() {
        return isOpen(LocalTime.now(ZoneId.of(ZONE_ID)));
    }

    public boolean isOpen(LocalTime time) {
        return !time.isBefore(START) && time.isBefore(END);
    }
}
