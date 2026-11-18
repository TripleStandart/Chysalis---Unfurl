package dev.chysalis.unfurl.design;

import dev.chysalis.voxel.VoxelTransforms;
import dev.chysalis.voxel.Voxels;

/**
 * Orientation maths between a design's canonical frame and the world.
 *
 * <p>Canonical frame: the design as built on a Joinery Bench whose front faces south, seen by a builder
 * standing south of it looking north. So inside a cell x runs to the builder's right (east), y up and
 * the design's front faces +z (towards the builder). Cell (i, j, k) of the design sits at offset
 * (i, j, -k) from the frame origin: k counts away from the builder.
 *
 * <p>"front" is a horizontal direction as a Minecraft 2D data value (south 0, west 1, north 2, east 3).
 * Chysalis' Y rotation turns south into east (counter-clockwise seen from above), so a design whose front
 * should face {@code front} is rotated {@link #turns(int)} times.
 */
public final class Orient {
    private Orient() {}

    public static final int SOUTH = 0, WEST = 1, NORTH = 2, EAST = 3;

    /** Quarter turns (Chysalis Y rotation) that make the canonical front face {@code front}. */
    public static int turns(int front) {
        return Math.floorMod(-front, 4);
    }

    /** Canonical voxels -> world voxels for a design whose front faces {@code front}. */
    public static byte[] toWorld(byte[] canonical, int front) {
        return VoxelTransforms.rotate(canonical, Voxels.AXIS_Y, turns(front));
    }

    /** World voxels -> canonical voxels (inverse of {@link #toWorld}). */
    public static byte[] toCanonical(byte[] world, int front) {
        return VoxelTransforms.rotate(world, Voxels.AXIS_Y, -turns(front));
    }

    /** World offset {dx, dy, dz} of canonical cell (i, j, k) from the frame origin. */
    public static int[] cellOffset(int i, int j, int k, int front) {
        int dx = i, dz = -k;
        for (int t = turns(front); t > 0; t--) {
            int nx = dz, nz = -dx;
            dx = nx;
            dz = nz;
        }
        return new int[]{dx, j, dz};
    }
}
