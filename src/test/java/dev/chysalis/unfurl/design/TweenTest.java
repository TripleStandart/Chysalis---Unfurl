package dev.chysalis.unfurl.design;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TweenTest {
    static Tween.Volume vol(int w, int h, int d) {
        return new Tween.Volume(w, h, d, new int[w * h * d]);
    }

    static void box(Tween.Volume v, int m, int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int z = z0; z < z1; z++) for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) v.v()[v.idx(x, y, z)] = m;
    }

    static int count(int[] f, int m) {
        int n = 0;
        for (int c : f) if (c == m) n++;
        return n;
    }

    static double[] centre(Tween.Volume v, int[] f) {
        double sx = 0, sz = 0;
        int n = 0;
        for (int i = 0; i < f.length; i++) {
            if (f[i] == 0) continue;
            sx += i % v.w();
            sz += i / (v.w() * v.h());
            n++;
        }
        return new double[]{sx / n, sz / n};
    }

    @Test
    void slideMovesHalfWay() {
        Tween.Volume a = vol(16, 16, 16), b = vol(16, 16, 16);
        box(a, 1, 0, 0, 0, 4, 4, 4);
        box(b, 1, 8, 0, 0, 12, 4, 4);
        List<int[]> mid = Tween.between(a, b, 1);
        assertEquals(1, mid.size());
        int[] f = mid.get(0);
        assertEquals(64, count(f, 1));
        assertEquals(1, f[a.idx(4, 0, 0)]);
        assertEquals(0, f[a.idx(0, 0, 0)]);
    }

    @Test
    void hingedLeafSwingsInsteadOfMelting() {
        // a panel along x at the near side (z 13..15) swings about x = 0 into a panel along z at x 0..2
        Tween.Volume a = vol(16, 16, 16), b = vol(16, 16, 16);
        box(a, 1, 0, 0, 13, 16, 16, 16);
        box(b, 1, 0, 0, 0, 3, 16, 16);
        List<int[]> frames = Tween.between(a, b, 3);
        assertEquals(3, frames.size());
        for (int[] f : frames) {
            int n = count(f, 1);
            assertTrue(n > 768 * 0.7 && n < 768 * 1.4, "voxel count stays about the same: " + n);
        }
        double[] c = centre(a, frames.get(1)); // half way: diagonal, centre between the two panels
        assertTrue(c[0] > 2.5 && c[0] < 9 && c[1] > 7 && c[1] < 14, "half-way centre " + c[0] + "," + c[1]);
    }

    @Test
    void newMaterialGrows() {
        Tween.Volume a = vol(16, 16, 16), b = vol(16, 16, 16);
        box(a, 1, 6, 6, 6, 10, 10, 10);
        box(b, 1, 6, 6, 6, 10, 10, 10);
        box(b, 2, 0, 0, 0, 16, 2, 16);
        List<int[]> frames = Tween.between(a, b, 3);
        assertEquals(64, count(frames.get(0), 1)); // unchanged part stays
        int n1 = count(frames.get(0), 2), n3 = count(frames.get(2), 2);
        assertTrue(n1 <= n3 && n3 <= 512, "grows towards the floor slab: " + n1 + " .. " + n3);
    }
}
