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

    // ------------------------------------------------------------------ doors and trapdoors
    //
    // Opening is the physical swing about the hinge edge, then a shift that lays the swung part flat against
    // the hinge side inside the block (a vanilla door or trapdoor does the same with its 3-voxel panel).
    // The faces keep their sense: what pointed at the player before keeps pointing the way it would after a
    // real swing, the handle stays at the free edge. Client animation uses the same hinge and shift
    // (see the client PieceRenderer), so the last animation frame equals the open voxels.

    /** Lowest / highest occupied coordinate along an axis, or {-1, -1} for an empty grid. */
    public static int[] extent(byte[] v, int axis) {
        int lo = 16, hi = -1;
        for (int i = 0; i < Voxels.SIZE; i++) {
            if (v[i] == 0) continue;
            int c = axis == Voxels.AXIS_X ? Voxels.x(i) : axis == Voxels.AXIS_Y ? Voxels.y(i) : Voxels.z(i);
            if (c < lo) lo = c;
            if (c > hi) hi = c;
        }
        return hi < 0 ? new int[]{-1, -1} : new int[]{lo, hi};
    }

    /**
     * Which side of a door design carries the handle. The handle is what sticks out of the panel: the
     * voxels outside the panel's main depth layers (each cell's z layers holding at least half as many
     * voxels as its fullest layer). More of them on the builder's left (x < 8) than on the right means the
     * design was built with its handle on the left, so its natural hinge is on the right. Symmetric designs
     * (no handle found) count as handle on the right (hinge left), like before.
     */
    public static boolean handleOnLeft(java.util.List<byte[]> cells) {
        int left = 0, right = 0;
        for (byte[] v : cells) {
            int[] perZ = new int[16];
            for (int i = 0; i < Voxels.SIZE; i++) if (v[i] != 0) perZ[Voxels.z(i)]++;
            int max = 0;
            for (int n : perZ) max = Math.max(max, n);
            if (max == 0) continue;
            for (int i = 0; i < Voxels.SIZE; i++) {
                if (v[i] == 0 || perZ[Voxels.z(i)] * 2 >= max) continue;
                int x = Voxels.x(i);
                if (x < 8) left++;
                else right++;
            }
        }
        return left > right;
    }

    /**
     * A door design turned into the convention below (hinge on the builder's left, handle on the right):
     * designs built with the handle on the left are mirrored. Then the vanilla hinge side decides the rest,
     * and the handle always ends up on the side opposite the hinge.
     */
    public static byte[] doorCanonical(byte[] cell, boolean handleOnLeft) {
        return handleOnLeft ? VoxelTransforms.mirror(cell, Voxels.AXIS_X) : cell;
    }

    /**
     * Closed door cell in local space (before facing): the design has its hinge on the builder's left
     * (x = 0) and its front at +z; a right-hinged door is the mirror image.
     */
    public static byte[] doorClosed(byte[] canonical, boolean rightHinge) {
        return rightHinge ? VoxelTransforms.mirror(canonical, Voxels.AXIS_X) : canonical.clone();
    }

    /**
     * Open door cell in local space. Left hinge: swing about the front-left vertical edge, the free edge goes
     * back (x' = z - zmin, z' = 15 - x), so the panel lies along the hinge side with the hinge end at the
     * front, as vanilla. zmin = the back-most (lowest) occupied z over the whole design (both halves
     * shift the same). Right hinge: the mirror image.
     */
    public static byte[] doorOpen(byte[] canonical, boolean rightHinge, int zmin) {
        int zm = Math.max(0, zmin);
        byte[] v = remap(canonical, (x, y, z, o) -> {
            o[0] = z - zm;
            o[1] = y;
            o[2] = 15 - x;
        });
        return rightHinge ? VoxelTransforms.mirror(v, Voxels.AXIS_X) : v;
    }

    /**
     * Closed trapdoor cell in local space (before facing). The design lies on the floor with its hinge along
     * the far edge (z = 0). On the upper half the board is turned over sideways (half a turn about the
     * front-back axis), so the hinge stays at the far edge.
     */
    public static byte[] trapdoorClosed(byte[] canonical, boolean top) {
        return top ? VoxelTransforms.rotate(canonical, Voxels.AXIS_Z, 2) : canonical.clone();
    }

    /**
     * Open trapdoor cell in local space: swung up about the far bottom edge, so the far edge stays at the
     * bottom and the board stands against the far side (y' = z, z' = ymax - y); what was its underside now
     * faces the player. The upper half opens the same way turned half about the front-back axis (as vanilla).
     */
    public static byte[] trapdoorOpen(byte[] canonical, boolean top, int ymax) {
        int ym = Math.max(0, ymax);
        byte[] v = remap(canonical, (x, y, z, o) -> {
            o[0] = x;
            o[1] = z;
            o[2] = ym - y;
        });
        return top ? VoxelTransforms.rotate(v, Voxels.AXIS_Z, 2) : v;
    }

    /** Moves every filled voxel (only those: the mappings are not onto the whole cube); outside = dropped. */
    private static byte[] remap(byte[] v, VoxelTransforms.Mapping fn) {
        byte[] out = new byte[Voxels.SIZE];
        int[] d = new int[3];
        for (int i = 0; i < Voxels.SIZE; i++) {
            if (v[i] == 0) continue;
            fn.map(Voxels.x(i), Voxels.y(i), Voxels.z(i), d);
            if (Voxels.inside(d[0], d[1], d[2])) out[Voxels.index(d[0], d[1], d[2])] = v[i];
        }
        return out;
    }
}
