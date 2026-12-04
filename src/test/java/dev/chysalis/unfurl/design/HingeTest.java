package dev.chysalis.unfurl.design;

import dev.chysalis.voxel.VoxelTransforms;
import dev.chysalis.voxel.Voxels;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class HingeTest {
    /** Each filled voxel's centre turned by the hinge at t = 1, as a voxel array. */
    static byte[] turn(byte[] v, Hinge h) {
        byte[] out = new byte[Voxels.SIZE];
        for (int i = 0; i < Voxels.SIZE; i++) {
            if (v[i] == 0) continue;
            double[] p = h.apply(Voxels.x(i) + 0.5, Voxels.y(i) + 0.5, Voxels.z(i) + 0.5, 1);
            int x = (int) Math.floor(p[0] + 1e-6), y = (int) Math.floor(p[1] + 1e-6), z = (int) Math.floor(p[2] + 1e-6);
            if (Voxels.inside(x, y, z)) out[Voxels.index(x, y, z)] = v[i];
        }
        return out;
    }

    static byte[] box(int x0, int y0, int z0, int x1, int y1, int z1, Random r) {
        byte[] v = new byte[Voxels.SIZE];
        for (int z = z0; z < z1; z++) for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) v[Voxels.index(x, y, z)] = (byte) (1 + r.nextInt(3));
        return v;
    }

    @Test
    void doorHingeEndsOnTheOpenVoxels() {
        Random r = new Random(1);
        for (int zmin : new int[]{13, 10, 6, 0}) {
            byte[] leaf = box(0, 0, zmin, 16, 16, 16, r);
            assertArrayEquals(Orient.doorOpen(leaf, false, zmin), turn(leaf, Hinge.door(zmin)), "left " + zmin);
            byte[] mirrored = Orient.doorClosed(leaf, true);
            assertArrayEquals(Orient.doorOpen(leaf, true, zmin), turn(mirrored, Hinge.door(zmin).mirrorX()), "right " + zmin);
        }
    }

    @Test
    void doorHingeStaysInsideTheBlockAllTheWay() {
        // a hinge, not a corner pivot plus slide: the hinge end of the leaf never moves
        Hinge h = Hinge.door(13);
        double[] hingeEnd = {1.5, 8, 14.5};
        for (double t = 0; t <= 1; t += 0.1) {
            double[] p = h.apply(hingeEnd[0], hingeEnd[1], hingeEnd[2], t);
            assertEquals(1.5, p[0], 1e-9);
            assertEquals(14.5, p[2], 1e-9);
        }
    }

    @Test
    void trapdoorHingeEndsOnTheOpenVoxels() {
        Random r = new Random(2);
        for (int ymax : new int[]{2, 5, 15}) {
            byte[] board = box(0, 0, 0, 16, ymax + 1, 16, r);
            assertArrayEquals(Orient.trapdoorOpen(board, false, ymax), turn(board, Hinge.trapdoor(ymax)), "lower " + ymax);
            byte[] top = Orient.trapdoorClosed(board, true);
            assertArrayEquals(Orient.trapdoorOpen(board, true, ymax), turn(top, Hinge.trapdoor(ymax).flipY()), "upper " + ymax);
        }
    }

    @Test
    void gateLeavesEndOnTheOpenVoxels() {
        Random r = new Random(3);
        for (int z0 : new int[]{6, 7, 0}) {
            byte[] gate = box(0, 4, z0, 16, 12, Math.min(16, z0 + 3), r);
            byte[] left = gate.clone(), right = gate.clone();
            for (int i = 0; i < Voxels.SIZE; i++) {
                if (Voxels.x(i) < 8) right[i] = 0;
                else left[i] = 0;
            }
            byte[] expected = PieceLooks.gateOpen(gate);
            byte[] got = turn(left, Hinge.gateLeft(z0));
            byte[] gr = turn(right, Hinge.gateRight(z0));
            for (int i = 0; i < Voxels.SIZE; i++) if (got[i] == 0) got[i] = gr[i];
            assertArrayEquals(expected, got, "z0 " + z0);
        }
    }
}
