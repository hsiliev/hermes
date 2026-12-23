package bg.hermes.service;

import java.util.List;

/** What the owner chose for one car besides its plate: which optional checks are off, and the zone sticker on. */
public record CarOptions(boolean skipVignette, boolean skipSofia, boolean zoneSticker) {

    public static final CarOptions DEFAULT = new CarOptions(false, false, false);

    /** The options of entry {@code i} of three lists as the profile form sends them; a missing entry is the default. */
    public static CarOptions at(int i, List<Boolean> skipVignette, List<Boolean> skipSofia, List<Boolean> zoneSticker) {
        return new CarOptions(flag(skipVignette, i), flag(skipSofia, i), flag(zoneSticker, i));
    }

    private static boolean flag(List<Boolean> flags, int i) {
        return flags != null && i < flags.size() && Boolean.TRUE.equals(flags.get(i));
    }
}
