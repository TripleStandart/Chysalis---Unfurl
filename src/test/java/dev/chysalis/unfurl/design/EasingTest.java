package dev.chysalis.unfurl.design;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EasingTest {
    @Test
    void endpoints() {
        for (Easing e : Easing.values()) {
            for (int m = 0; m < 4; m++) {
                boolean in = (m & 1) != 0, out = (m & 2) != 0;
                assertEquals(0, e.apply(0, in, out), 1e-9, e + " " + m);
                assertEquals(1, e.apply(1, in, out), 1e-9, e + " " + m);
            }
        }
    }

    @Test
    void inOutIsSymmetric() {
        for (Easing e : Easing.values()) {
            assertEquals(0.5, e.apply(0.5, true, true), 1e-9, e.toString());
            for (double t = 0.05; t < 1; t += 0.1) {
                assertEquals(1 - e.apply(1 - t, true, true), e.apply(t, true, true), 1e-9, e + " " + t);
            }
        }
    }

    @Test
    void inIsSlowAtTheStartOutAtTheEnd() {
        for (Easing e : new Easing[]{Easing.SINE, Easing.QUAD, Easing.CUBIC, Easing.QUART, Easing.EXPO, Easing.CIRC}) {
            assertTrue(e.apply(0.25, true, false) < 0.25, e.toString());
            assertTrue(e.apply(0.75, false, true) > 0.75, e.toString());
        }
        assertEquals(0.3, Easing.CUBIC.apply(0.3, false, false), 1e-12); // neither = linear
    }

    @Test
    void backOvershoots() {
        double min = 1, max = 0;
        for (double t = 0; t <= 1; t += 0.01) {
            min = Math.min(min, Easing.BACK.apply(t, true, false));
            max = Math.max(max, Easing.BACK.apply(t, false, true));
        }
        assertTrue(min < 0 && max > 1);
    }

    @Test
    void motionPacks() {
        Motion m = new Motion(false, Easing.BOUNCE, false, true, 800);
        assertEquals(m, Motion.unpack(m.pack()));
        assertEquals(Motion.DEFAULT, Motion.unpack(Motion.DEFAULT.pack()));
    }
}
