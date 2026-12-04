package dev.chysalis.unfurl.design;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SizeTest {
    @Test
    void packRoundTrip() {
        for (int w = 1; w <= Size.MAX; w += 3)
            for (int h = 1; h <= Size.MAX; h += 5)
                for (int d = 1; d <= Size.MAX; d += 7) {
                    Size s = new Size(w, h, d);
                    assertEquals(s, Size.unpack(s.pack()));
                }
    }

    @Test
    void clampsAndIndexes() {
        assertEquals(new Size(1, 16, 1), new Size(0, 40, -3));
        Size s = new Size(3, 2, 4);
        assertEquals(24, s.cells());
        boolean[] seen = new boolean[s.cells()];
        for (int k = 0; k < 4; k++) for (int j = 0; j < 2; j++) for (int i = 0; i < 3; i++) seen[s.index(i, j, k)] = true;
        for (boolean b : seen) assertTrue(b);
        assertEquals(Size.of(PieceKind.DOOR).index(0, 1, 0), PieceKind.DOOR.index(0, 1, 0));
        assertFalse(s.contains(3, 0, 0));
        assertEquals(new Size(3, 5, 4), s.withAxis(1, 5));
    }

    @Test
    void onlyContraptionsResize() {
        for (PieceKind k : PieceKind.values()) assertEquals(k == PieceKind.CONTRAPTION, k.resizable());
    }
}
