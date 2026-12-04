package dev.chysalis.unfurl.block;

import dev.chysalis.unfurl.design.Size;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BenchFrameTest {
    private static BenchFrame.Offset o(int x, int y, int z) {
        return new BenchFrame.Offset(x, y, z);
    }

    @Test
    void attachedMeansTouchingNotCovering() {
        Size one = new Size(1, 1, 1);
        assertTrue(BenchFrame.attached(one, o(0, 0, 0)));   // on top
        assertTrue(BenchFrame.attached(one, o(1, -1, 0)));  // right of it
        assertTrue(BenchFrame.attached(one, o(-1, -1, 0))); // left
        assertTrue(BenchFrame.attached(one, o(0, -1, 1)));  // behind
        assertTrue(BenchFrame.attached(one, o(0, -2, 0)));  // under
        assertFalse(BenchFrame.attached(one, o(0, -1, 0))); // the bench itself
        assertFalse(BenchFrame.attached(one, o(1, 0, 0)));  // diagonal: no face shared
        assertFalse(BenchFrame.attached(one, o(0, 1, 0)));  // floating above
        Size wide = new Size(3, 2, 1);
        assertTrue(BenchFrame.attached(wide, o(-2, 0, 0)));
        assertFalse(BenchFrame.attached(wide, o(-1, -1, 0))); // covers the bench
        assertTrue(BenchFrame.attached(wide, o(1, -1, 0)));
        assertTrue(BenchFrame.attached(wide, o(-3, -2, 0)));  // its right column beside the bench
    }

    @Test
    void offsetPacks() {
        for (int x = -20; x <= 20; x += 5)
            for (int y = -20; y <= 20; y += 4)
                for (int z = -20; z <= 20; z += 3) assertEquals(o(x, y, z), BenchFrame.Offset.unpack(o(x, y, z).pack()));
    }
}
