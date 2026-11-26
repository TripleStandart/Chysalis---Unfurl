package dev.chysalis.unfurl.design;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * How a piece moves between its looks.
 *
 * <ul>
 *   <li>{@code smooth}: animated designs move every cluster of bits that keeps its shape (a door leaf, a
 *   sliding sash, a lever arm) continuously from one key state to the next: turning about its pivot and
 *   sliding, not snapping to the voxel grid. Bits that change shape in between morph in steps. Drawn
 *   in-between frames are not needed (and not shown). Still doors / trapdoors swing as before.</li>
 *   <li>{@code frames}: the drawn (or tweened) frames are shown one after another.</li>
 * </ul>
 * Easing shapes the timing of either style; {@code durationMs} 0 = automatic.
 */
public record Motion(boolean smooth, Easing easing, boolean easeIn, boolean easeOut, int durationMs) {
    public static final Motion DEFAULT = new Motion(true, Easing.SINE, true, true, 0);
    /** Duration steps offered on the bench (0 = auto). */
    public static final int[] DURATIONS = {0, 150, 250, 400, 600, 800, 1000, 1500, 2000, 3000};

    public Motion {
        if (easing == null) easing = Easing.SINE;
        durationMs = Math.max(0, Math.min(10000, durationMs));
    }

    public double ease(double t) {
        return easing.apply(t, easeIn, easeOut);
    }

    /** Duration in ms, auto: per key-state step (segments) and at least the vanilla-ish swing time. */
    public long duration(int segments, long autoMin) {
        if (durationMs > 0) return durationMs;
        return Math.max(autoMin, 320L * Math.max(1, segments));
    }

    public int durationIndex() {
        for (int i = 0; i < DURATIONS.length; i++) if (DURATIONS[i] == durationMs) return i;
        return 0;
    }

    /** Packs the settings into one int for the bench payload. */
    public int pack() {
        return (smooth ? 1 : 0) | (easeIn ? 2 : 0) | (easeOut ? 4 : 0) | (easing.ordinal() << 3) | (durationIndex() << 8);
    }

    public static Motion unpack(int p) {
        int di = Math.max(0, Math.min(DURATIONS.length - 1, (p >> 8) & 0xFF));
        return new Motion((p & 1) != 0, Easing.byOrdinal((p >> 3) & 0x1F), (p & 2) != 0, (p & 4) != 0, DURATIONS[di]);
    }

    public static final Codec<Motion> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("smooth", true).forGetter(Motion::smooth),
            Codec.STRING.xmap(Easing::byId, Easing::id).optionalFieldOf("easing", Easing.SINE).forGetter(Motion::easing),
            Codec.BOOL.optionalFieldOf("ease_in", true).forGetter(Motion::easeIn),
            Codec.BOOL.optionalFieldOf("ease_out", true).forGetter(Motion::easeOut),
            Codec.INT.optionalFieldOf("duration_ms", 0).forGetter(Motion::durationMs)
    ).apply(i, Motion::new));
}
