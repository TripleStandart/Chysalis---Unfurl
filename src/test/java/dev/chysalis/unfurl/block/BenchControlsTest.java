package dev.chysalis.unfurl.block;

import dev.chysalis.unfurl.design.Design;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BenchControlsTest {
    @Test
    void statesKnobRoundTrips() {
        for (int s = 2; s <= Design.Animation.MAX_STATES; s++) {
            assertEquals(s, BenchControls.statesFrom(BenchControls.statesKnobY(s)));
        }
        assertEquals(2, BenchControls.statesFrom(-5));
        assertEquals(Design.Animation.MAX_STATES, BenchControls.statesFrom(40));
    }

    @Test
    void betweenKnobRoundTrips() {
        for (int b = 0; b <= Design.Animation.MAX_BETWEEN; b++) {
            assertEquals(b, BenchControls.betweenFrom(BenchControls.betweenKnobY(b)));
        }
    }

    @Test
    void scrubCoversCurrentToNextState() {
        for (int between = 0; between <= Design.Animation.MAX_BETWEEN; between++) {
            for (int k = 0; k <= between + 1; k++) {
                assertEquals(k, BenchControls.scrubFrom(BenchControls.scrubKnobZ(k, between), between));
            }
            assertEquals(0, BenchControls.scrubFrom(0, between));
            assertEquals(between + 1, BenchControls.scrubFrom(16, between));
        }
    }

    @Test
    void frameLayout() {
        assertEquals(2, Design.Animation.frameCount(2, 0));
        assertEquals(5, Design.Animation.frameCount(2, 3));
        assertEquals(9, Design.Animation.frameCount(3, 3));
    }
}
