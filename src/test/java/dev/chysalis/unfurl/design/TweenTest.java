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

    /** Moves every voxel centre of the rigid part by fraction f and checks it lands on material m in target. */
    static void landsOn(Tween.Volume a, Tween.Rigid r, double f, Tween.Volume target, int m) {
        double[] rot = r.rotation(f);
        for (int c : r.cells()) {
            double x = c % a.w() + 0.5 - r.pivot()[0], y = (c / a.w()) % a.h() + 0.5 - r.pivot()[1], z = c / (a.w() * a.h()) + 0.5 - r.pivot()[2];
            double nx = rot[0] * x + rot[1] * y + rot[2] * z + r.pivot()[0] + f * r.slide()[0];
            double ny = rot[3] * x + rot[4] * y + rot[5] * z + r.pivot()[1] + f * r.slide()[1];
            double nz = rot[6] * x + rot[7] * y + rot[8] * z + r.pivot()[2] + f * r.slide()[2];
            int i = target.idx((int) Math.floor(nx), (int) Math.floor(ny), (int) Math.floor(nz));
            assertEquals(m, target.v()[i], "voxel " + c + " -> " + nx + "," + ny + "," + nz);
        }
    }

    @Test
    void rigidSlideIsContinuous() {
        Tween.Volume a = vol(32, 16, 16), b = vol(32, 16, 16);
        box(a, 1, 0, 0, 7, 16, 16, 9);   // a sash in the left cell
        box(b, 1, 16, 0, 7, 32, 16, 9);  // slid into the right cell
        Tween.Plan p = Tween.plan(a, b);
        assertEquals(1, p.rigid().size());
        assertTrue(p.fullyRigid());
        Tween.Rigid r = p.rigid().get(0);
        assertEquals(0, r.angle(), 1e-9);
        assertEquals(16, r.slide()[0], 1e-6);
        landsOn(a, r, 1, b, 1);
        assertEquals(0, count(p.frame(0.5, false), 1)); // nothing morphs
    }

    @Test
    void rigidSwingTurnsAboutTheHinge() {
        Tween.Volume a = vol(16, 16, 16), b = vol(16, 16, 16);
        box(a, 1, 0, 0, 13, 16, 16, 16);  // closed leaf along the front
        box(b, 1, 0, 0, 0, 3, 16, 16);    // open along the left side
        Tween.Plan p = Tween.plan(a, b);
        assertEquals(1, p.rigid().size());
        Tween.Rigid r = p.rigid().get(0);
        assertEquals(Math.PI / 2, r.angle(), 1e-6);
        assertEquals(1, Math.abs(r.axis()[1]), 1e-6); // about a vertical axis
        landsOn(a, r, 1, b, 1);
        landsOn(a, r, 0, a, 1);
    }

    @Test
    void handleFollowsTheLeaf() {
        Tween.Volume a = vol(16, 16, 16), b = vol(16, 16, 16);
        box(a, 1, 0, 0, 13, 16, 16, 16);  // leaf along the front
        box(a, 2, 12, 7, 11, 14, 9, 13);  // handle behind it, near the free edge
        // open along the left side, turned so the handle side faces into the block (x' = 16 - z, z' = x)
        box(b, 1, 0, 0, 0, 3, 16, 16);
        box(b, 2, 3, 7, 12, 5, 9, 14);
        Tween.Plan p = Tween.plan(a, b);
        assertEquals(2, p.rigid().size());
        Tween.Rigid leaf = p.rigid().get(0), handle = p.rigid().get(1);
        assertEquals(Math.PI / 2, leaf.angle(), 1e-6);
        assertEquals(leaf.angle(), handle.angle(), 1e-9);
        for (int k = 0; k < 3; k++) {
            assertEquals(leaf.pivot()[k], handle.pivot()[k], 1.0);
            assertEquals(leaf.axis()[k], handle.axis()[k], 1e-9);
        }
        landsOn(a, leaf, 1, b, 1);
        landsOn(a, handle, 1, b, 2);
    }

    @Test
    void touchingSashesSlideApart() {
        Tween.Volume a = vol(32, 16, 16), b = vol(32, 16, 16);
        box(a, 1, 0, 0, 7, 32, 16, 9);   // two sashes of one material, touching at the block border
        box(b, 1, 16, 0, 5, 32, 16, 9);  // open: the left one behind the right one, touching it
        Tween.Plan p = Tween.plan(a, b, true);
        assertTrue(p.fullyRigid());
        assertEquals(2, p.rigid().size());
        boolean slid = false, still = false;
        for (Tween.Rigid r : p.rigid()) {
            if (Math.abs(r.slide()[0] - 16) < 1e-6 && Math.abs(r.slide()[2] + 2) < 1e-6) slid = true;
            if (Math.abs(r.slide()[0]) < 1e-6 && Math.abs(r.slide()[2]) < 1e-6) still = true;
        }
        assertTrue(slid && still);
    }
}
