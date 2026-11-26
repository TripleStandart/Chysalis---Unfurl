package dev.chysalis.unfurl.design;

import java.util.Locale;

/**
 * Easing curves for piece motion. Each type is one curve; ease-in and ease-out switch which ends of the
 * motion get it: both = in-out (slow start and end), in only = slow start, out only = slow end,
 * neither = linear. All curves map 0 to 0 and 1 to 1; back, elastic and bounce overshoot in between.
 * Pure Java (unit-tested).
 */
public enum Easing {
    LINEAR, SINE, QUAD, CUBIC, QUART, EXPO, CIRC, BACK, ELASTIC, BOUNCE;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Easing byId(String id) {
        for (Easing e : values()) if (e.id().equals(id)) return e;
        return SINE;
    }

    public static Easing byOrdinal(int i) {
        Easing[] v = values();
        return v[Math.floorMod(i, v.length)];
    }

    /** Eased progress for linear progress t in [0, 1]. */
    public double apply(double t, boolean in, boolean out) {
        t = Math.max(0, Math.min(1, t));
        if (this == LINEAR || (!in && !out)) return t;
        if (in && out) return t < 0.5 ? easeIn(2 * t) / 2 : 1 - easeIn(2 - 2 * t) / 2;
        if (in) return easeIn(t);
        return 1 - easeIn(1 - t);
    }

    /** The ease-in form of the curve (slow start); the other forms are built from it. */
    double easeIn(double t) {
        return switch (this) {
            case LINEAR -> t;
            case SINE -> 1 - Math.cos(t * Math.PI / 2);
            case QUAD -> t * t;
            case CUBIC -> t * t * t;
            case QUART -> t * t * t * t;
            case EXPO -> t <= 0 ? 0 : Math.pow(2, 10 * t - 10);
            case CIRC -> 1 - Math.sqrt(1 - t * t);
            case BACK -> {
                double c1 = 1.70158, c3 = c1 + 1;
                yield c3 * t * t * t - c1 * t * t;
            }
            case ELASTIC -> {
                if (t <= 0) yield 0;
                if (t >= 1) yield 1;
                yield -Math.pow(2, 10 * t - 10) * Math.sin((t * 10 - 10.75) * (2 * Math.PI / 3));
            }
            case BOUNCE -> 1 - bounceOut(1 - t);
        };
    }

    private static double bounceOut(double t) {
        double n1 = 7.5625, d1 = 2.75;
        if (t < 1 / d1) return n1 * t * t;
        if (t < 2 / d1) return n1 * (t -= 1.5 / d1) * t + 0.75;
        if (t < 2.5 / d1) return n1 * (t -= 2.25 / d1) * t + 0.9375;
        return n1 * (t -= 2.625 / d1) * t + 0.984375;
    }
}
