package dev.chysalis.unfurl.design;

import dev.chysalis.voxel.Voxels;

/**
 * Voxel remaps for the small pieces (fence gate, button, lever, pressure plate, ladder). Canonical space as
 * built on the bench: x to the builder's right, y up, z = 0 the far side (away from the builder), so for
 * pieces that hang on something (buttons, levers, ladders) the far side z = 0 is the wall.
 * Remaps move filled voxels only; voxels moved outside the cell are dropped, overlaps keep the first.
 */
public final class PieceLooks {
    private PieceLooks() {}

    @FunctionalInterface
    interface Map3 {
        /** New coordinates of voxel (x, y, z), or null to drop it. */
        int[] at(int x, int y, int z);
    }

    static byte[] remap(byte[] v, Map3 f) {
        byte[] out = new byte[Voxels.SIZE];
        for (int i = 0; i < Voxels.SIZE; i++) {
            if (v[i] == 0) continue;
            int[] p = f.at(Voxels.x(i), Voxels.y(i), Voxels.z(i));
            if (p == null || !Voxels.inside(p[0], p[1], p[2])) continue;
            int j = Voxels.index(p[0], p[1], p[2]);
            if (out[j] == 0) out[j] = v[i];
        }
        return out;
    }

    /** Wall-mounted canonical (wall at z = 0) turned to lie on the floor (wall side down, the top away). */
    public static byte[] onFloor(byte[] v) {
        return remap(v, (x, y, z) -> new int[]{x, z, 15 - y});
    }

    /** Wall-mounted canonical turned to hang from the ceiling (wall side up). */
    public static byte[] onCeiling(byte[] v) {
        return remap(v, (x, y, z) -> new int[]{x, 15 - z, y});
    }

    /**
     * Open fence gate: the left half (x 0..7) turns about its outer edge into the far half along the left
     * side, the right half likewise along the right side (like vanilla gate leaves, swinging away).
     */
    public static byte[] gateOpen(byte[] v) {
        int zmin = Orient.extent(v, Voxels.AXIS_Z)[0];
        int z0 = Math.max(0, zmin);
        return remap(v, (x, y, z) -> x < 8 ? new int[]{z - z0, y, 7 - x} : new int[]{15 - (z - z0), y, x - 8});
    }

    /** Pressed button: pushed one voxel into the wall. */
    public static byte[] pressed(byte[] v) {
        return remap(v, (x, y, z) -> new int[]{x, y, Math.max(0, z - 1)});
    }

    /** Pulled lever: flipped upside down (the handle points the other way). */
    public static byte[] pulled(byte[] v) {
        return remap(v, (x, y, z) -> new int[]{x, 15 - y, z});
    }

    /** Stepped-on pressure plate: one voxel lower. */
    public static byte[] stepped(byte[] v) {
        return remap(v, (x, y, z) -> new int[]{x, Math.max(0, y - 1), z});
    }
}
