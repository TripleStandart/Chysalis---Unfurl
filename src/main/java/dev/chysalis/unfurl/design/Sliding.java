package dev.chysalis.unfurl.design;

import dev.chysalis.voxel.VoxelGrid;
import dev.chysalis.voxel.Voxels;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * The open look of a still sliding window / door: in every row the left half's bits slide one block to
 * the right, set back (away from the builder) by their own thickness so they pass behind the right half.
 * If there is no room behind, they pass in front; if neither fits they overlap (the right half wins).
 * The result is a two-state animation, so it moves smoothly like any drawn one. Designs built with their
 * own open state are used as they are.
 */
public final class Sliding {
    private Sliding() {}

    public static Design withDerivedOpen(Design d) {
        if (!d.kind().sliding() || d.animated()) return d;
        PieceKind k = d.kind();
        List<VoxelGrid<BlockState>> open = new ArrayList<>();
        for (int n = 0; n < k.cells(); n++) open.add(VoxelGrid.empty());
        // one shift for the whole piece, so a leaf over several rows stays one rigid body
        List<byte[]> lefts = new ArrayList<>(), rights = new ArrayList<>();
        for (int j = 0; j < k.height; j++) {
            lefts.add(d.cell(0, j, 0).raw());
            rights.add(d.cell(1, j, 0).raw());
        }
        int dz = setBack(lefts, rights);
        for (int j = 0; j < k.height; j++) {
            VoxelGrid<BlockState> left = d.cell(0, j, 0), right = d.cell(1, j, 0);
            VoxelGrid<BlockState> out = right.copy();
            byte[] raw = left.raw();
            for (int i = 0; i < Voxels.SIZE; i++) {
                int m = raw[i] & 0xFF;
                if (m == 0) continue;
                int x = Voxels.x(i), y = Voxels.y(i), z = Voxels.z(i) + dz;
                if (z < 0 || z > 15) continue;
                int idx = Voxels.index(x, y, z);
                if (out.raw()[idx] != 0) continue;
                out.set(idx, out.materialIndex(left.palette().get(m - 1)));
            }
            open.set(k.index(1, j, 0), out);
        }
        return new Design(k, d.cells(), new Design.Animation(2, 0, List.of(d.cells(), open)), d.motion());
    }

    /**
     * z shift of the left halves: back by their thickness, else forward, else 0 (canonical z = 0 is the far
     * side). One value for all rows.
     */
    static int setBack(List<byte[]> lefts, List<byte[]> rights) {
        int lo = 16, hi = -1;
        for (byte[] l : lefts) {
            int[] e = Orient.extent(l, Voxels.AXIS_Z);
            if (e[0] < 0) continue;
            lo = Math.min(lo, e[0]);
            hi = Math.max(hi, e[1]);
        }
        if (hi < 0) return 0;
        int t = hi - lo + 1;
        for (int dz : new int[]{-t, t}) {
            if (lo + dz < 0 || hi + dz > 15) continue;
            boolean clear = true;
            for (int j = 0; j < lefts.size(); j++) clear &= !overlaps(lefts.get(j), rights.get(j), dz);
            if (clear) return dz;
        }
        return lo - t >= 0 ? -t : hi + t <= 15 ? t : 0;
    }

    private static boolean overlaps(byte[] left, byte[] right, int dz) {
        for (int i = 0; i < Voxels.SIZE; i++) {
            if (left[i] == 0) continue;
            int z = Voxels.z(i) + dz;
            if (right[Voxels.index(Voxels.x(i), Voxels.y(i), z)] != 0) return true;
        }
        return false;
    }
}
