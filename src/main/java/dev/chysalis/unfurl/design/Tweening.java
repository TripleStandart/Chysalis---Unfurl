package dev.chysalis.unfurl.design;

import dev.chysalis.voxel.VoxelGrid;
import dev.chysalis.voxel.Voxels;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * {@link Tween} for design frames: the cells of a piece are joined into one volume (so parts may move from
 * one cell into another), tweened, and split back into cells. Cells sit side by side as built: width to the
 * right, height up, depth away from the builder (canonical z = 0 is the far side of a cell).
 */
public final class Tweening {
    private Tweening() {}

    /** n in-between frames (canonical cells) from key frame a to key frame b. */
    public static List<List<VoxelGrid<BlockState>>> between(PieceKind kind, List<VoxelGrid<BlockState>> a,
                                                            List<VoxelGrid<BlockState>> b, int n) {
        return between(Size.of(kind), kind.sliding(), a, b, n);
    }

    /** n in-between frames for a frame of the given size (sliding: parts are split at block borders). */
    public static List<List<VoxelGrid<BlockState>>> between(Size size, boolean sliding, List<VoxelGrid<BlockState>> a,
                                                            List<VoxelGrid<BlockState>> b, int n) {
        List<BlockState> mats = new ArrayList<>();
        Tween.Volume va = join(size, a, mats), vb = join(size, b, mats);
        List<List<VoxelGrid<BlockState>>> out = new ArrayList<>();
        for (int[] f : Tween.between(va, vb, n, sliding)) out.add(split(size, new Tween.Volume(va.w(), va.h(), va.d(), f), mats));
        return out;
    }

    /** The tween plan from key frame a to key frame b over all cells of the piece (canonical space). */
    public static Tween.Plan plan(PieceKind kind, List<VoxelGrid<BlockState>> a, List<VoxelGrid<BlockState>> b) {
        return plan(Size.of(kind), kind.sliding(), a, b);
    }

    public static Tween.Plan plan(Design d, List<VoxelGrid<BlockState>> a, List<VoxelGrid<BlockState>> b) {
        return plan(d.size(), d.kind().sliding(), a, b);
    }

    public static Tween.Plan plan(Size size, boolean sliding, List<VoxelGrid<BlockState>> a, List<VoxelGrid<BlockState>> b) {
        List<BlockState> mats = new ArrayList<>();
        return Tween.plan(join(size, a, mats), join(size, b, mats), sliding);
    }

    private static int zOff(Size size, int k) {
        return 16 * (size.d() - 1 - k);
    }

    static Tween.Volume join(Size size, List<VoxelGrid<BlockState>> cells, List<BlockState> mats) {
        Tween.Volume v = new Tween.Volume(16 * size.w(), 16 * size.h(), 16 * size.d(),
                new int[16 * size.w() * 16 * size.h() * 16 * size.d()]);
        for (int k = 0; k < size.d(); k++) for (int j = 0; j < size.h(); j++) for (int i = 0; i < size.w(); i++) {
            VoxelGrid<BlockState> g = cells.get(size.index(i, j, k));
            if (g == null) continue;
            byte[] raw = g.raw();
            int[] map = new int[g.palette().size() + 1];
            for (int m = 0; m < g.palette().size(); m++) {
                BlockState st = g.palette().get(m);
                int id = mats.indexOf(st);
                if (id < 0) {
                    mats.add(st);
                    id = mats.size() - 1;
                }
                map[m + 1] = id + 1;
            }
            for (int idx = 0; idx < Voxels.SIZE; idx++) {
                int m = raw[idx] & 0xFF;
                if (m == 0) continue;
                int x = Voxels.x(idx) + 16 * i, y = Voxels.y(idx) + 16 * j, z = Voxels.z(idx) + zOff(size, k);
                v.v()[v.idx(x, y, z)] = map[m];
            }
        }
        return v;
    }

    static List<VoxelGrid<BlockState>> split(Size size, Tween.Volume v, List<BlockState> mats) {
        List<VoxelGrid<BlockState>> cells = new ArrayList<>();
        for (int n = 0; n < size.cells(); n++) cells.add(VoxelGrid.empty());
        for (int k = 0; k < size.d(); k++) for (int j = 0; j < size.h(); j++) for (int i = 0; i < size.w(); i++) {
            VoxelGrid<BlockState> g = cells.get(size.index(i, j, k));
            for (int idx = 0; idx < Voxels.SIZE; idx++) {
                int x = Voxels.x(idx) + 16 * i, y = Voxels.y(idx) + 16 * j, z = Voxels.z(idx) + zOff(size, k);
                int m = v.v()[v.idx(x, y, z)];
                if (m != 0) g.set(idx, g.materialIndex(mats.get(m - 1)));
            }
        }
        return cells;
    }
}
