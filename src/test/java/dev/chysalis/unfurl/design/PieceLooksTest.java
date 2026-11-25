package dev.chysalis.unfurl.design;

import dev.chysalis.voxel.Voxels;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PieceLooksTest {
    static byte[] box(int x0, int y0, int z0, int x1, int y1, int z1) {
        byte[] v = new byte[Voxels.SIZE];
        for (int z = z0; z < z1; z++) for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) v[Voxels.index(x, y, z)] = 1;
        return v;
    }

    static int count(byte[] v) {
        int n = 0;
        for (byte b : v) if (b != 0) n++;
        return n;
    }

    @Test
    void wallPieceLiesOnTheFloor() {
        byte[] v = box(5, 6, 0, 11, 10, 2); // against the wall (z = 0)
        byte[] f = PieceLooks.onFloor(v);
        assertEquals(count(v), count(f));
        assertEquals(1, Orient.extent(f, Voxels.AXIS_Y)[1]); // two voxels thick, on the floor
        byte[] c = PieceLooks.onCeiling(v);
        assertEquals(14, Orient.extent(c, Voxels.AXIS_Y)[0]);
    }

    @Test
    void gateLeavesSwingToTheSides() {
        byte[] v = box(0, 0, 6, 16, 16, 10);
        byte[] o = PieceLooks.gateOpen(v);
        assertEquals(count(v), count(o));
        int[] z = Orient.extent(o, Voxels.AXIS_Z);
        assertEquals(0, z[0]);
        assertEquals(7, z[1]); // both leaves in the far half
        assertEquals(0, o[Voxels.index(8, 5, 3)]); // the middle is free
    }

    @Test
    void pressedPulledStepped() {
        byte[] b = box(5, 6, 0, 11, 10, 3);
        assertEquals(1, Orient.extent(PieceLooks.pressed(b), Voxels.AXIS_Z)[1]);
        byte[] l = box(7, 8, 2, 9, 15, 4);
        assertEquals(7, Orient.extent(PieceLooks.pulled(l), Voxels.AXIS_Y)[1]);
        byte[] p = box(1, 1, 1, 15, 2, 15);
        assertEquals(0, Orient.extent(PieceLooks.stepped(p), Voxels.AXIS_Y)[0]);
    }
}
