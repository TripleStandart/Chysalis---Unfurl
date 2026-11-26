package dev.chysalis.unfurl.client;

import dev.chysalis.api.client.ChysalisRender;
import dev.chysalis.unfurl.Unfurl;
import dev.chysalis.unfurl.block.PieceBlock;
import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.design.Tween;
import dev.chysalis.voxel.VoxelGrid;
import dev.chysalis.voxel.Voxels;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Smooth motion of a placed animated piece: the key states of the design, in world orientation, joined over
 * all blocks of the piece, and for every step from one key state to the next the {@link Tween.Plan}. Each
 * rigid part is drawn as its own mesh with a continuous transform (turn about its pivot, slide), so a sash
 * glides and a leaf swings instead of hopping voxel by voxel. Bits that change shape are drawn from the
 * plan's morph at a few steps.
 *
 * <p>The plans are pure Java and computed off the render thread ({@link #build}); meshes are made on the
 * render thread on first use and kept.
 */
final class MotionRig {
    /** Morph steps per segment for the non-rigid rest. */
    static final int MORPH_STEPS = 8;

    /** A 16^3 piece of a part or of the morphing rest, at block offset (cx, cy, cz) from the volume origin. */
    record Chunk(int cx, int cy, int cz, VoxelGrid<BlockState> grid) {}

    /** One drawable: a mesh and where to put it relative to the anchor block. */
    record Placed(ChysalisRender.Mesh mesh, Matrix4f transform) {}

    static final class Segment {
        final Tween.Plan plan;
        final List<List<Chunk>> parts = new ArrayList<>();
        List<List<ChysalisRender.Mesh>> partMeshes;
        final Map<Integer, List<Placed>> morph = new HashMap<>();

        Segment(Tween.Plan plan) {
            this.plan = plan;
        }
    }

    final int ox, oy, oz; // volume origin relative to the anchor block, in blocks
    final int nx, ny, nz; // volume size in blocks
    final List<BlockState> mats;
    final List<Segment> segments = new ArrayList<>();

    private MotionRig(int ox, int oy, int oz, int nx, int ny, int nz, List<BlockState> mats) {
        this.ox = ox;
        this.oy = oy;
        this.oz = oz;
        this.nx = nx;
        this.ny = ny;
        this.nz = nz;
        this.mats = mats;
    }

    /** Starts computing the rig of a design for a piece whose anchor is in this closed state. */
    static CompletableFuture<MotionRig> build(Design d, BlockState closedAnchor) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return compute(d, closedAnchor);
            } catch (RuntimeException e) {
                Unfurl.LOG.warn("Unfurl: no smooth motion for this design", e);
                return null;
            }
        });
    }

    static MotionRig compute(Design d, BlockState closedAnchor) {
        if (!(closedAnchor.getBlock() instanceof PieceBlock pb) || !d.animated()) return null;
        List<PieceBlock.PieceCell> cells = pb.pieceCells(closedAnchor);
        int x0 = 0, y0 = 0, z0 = 0, x1 = 0, y1 = 0, z1 = 0;
        for (PieceBlock.PieceCell c : cells) {
            x0 = Math.min(x0, c.dx()); y0 = Math.min(y0, c.dy()); z0 = Math.min(z0, c.dz());
            x1 = Math.max(x1, c.dx()); y1 = Math.max(y1, c.dy()); z1 = Math.max(z1, c.dz());
        }
        List<BlockState> mats = new ArrayList<>();
        MotionRig rig = new MotionRig(x0, y0, z0, x1 - x0 + 1, y1 - y0 + 1, z1 - z0 + 1, mats);
        List<Tween.Volume> keys = new ArrayList<>();
        for (int s = 0; s < d.keyStates(); s++) {
            Tween.Volume v = new Tween.Volume(16 * rig.nx, 16 * rig.ny, 16 * rig.nz, new int[4096 * rig.nx * rig.ny * rig.nz]);
            for (PieceBlock.PieceCell c : cells) {
                VoxelGrid<BlockState> g = pb.frameGrid(d, c.state(), d.stateFrame(s));
                if (g != null) rig.write(v, g, c.dx() - x0, c.dy() - y0, c.dz() - z0);
            }
            keys.add(v);
        }
        for (int s = 0; s + 1 < keys.size(); s++) {
            Segment seg = new Segment(Tween.plan(keys.get(s), keys.get(s + 1), d.kind().sliding()));
            for (Tween.Rigid r : seg.plan.rigid()) seg.parts.add(rig.chunks(keys.get(s), r.cells(), r.material()));
            rig.segments.add(seg);
        }
        return rig;
    }

    private void write(Tween.Volume v, VoxelGrid<BlockState> g, int bx, int by, int bz) {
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
        for (int i = 0; i < Voxels.SIZE; i++) {
            int m = raw[i] & 0xFF;
            if (m == 0) continue;
            v.v()[v.idx(Voxels.x(i) + 16 * bx, Voxels.y(i) + 16 * by, Voxels.z(i) + 16 * bz)] = map[m];
        }
    }

    /** Voxels (volume indices) of one material, cut into 16^3 chunks. */
    private List<Chunk> chunks(Tween.Volume v, int[] cells, int material) {
        Map<Long, VoxelGrid<BlockState>> by = new HashMap<>();
        BlockState st = mats.get(material - 1);
        for (int c : cells) {
            int x = c % v.w(), y = (c / v.w()) % v.h(), z = c / (v.w() * v.h());
            long key = BlockPos.asLong(x >> 4, y >> 4, z >> 4);
            VoxelGrid<BlockState> g = by.computeIfAbsent(key, k -> VoxelGrid.empty());
            g.set(Voxels.index(x & 15, y & 15, z & 15), g.materialIndex(st));
        }
        List<Chunk> out = new ArrayList<>();
        by.forEach((k, g) -> out.add(new Chunk(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k), g)));
        return out;
    }

    /** A whole volume frame (material ids) cut into chunks. */
    private List<Chunk> chunks(Tween.Volume shape, int[] frame) {
        Map<Long, VoxelGrid<BlockState>> by = new HashMap<>();
        for (int i = 0; i < frame.length; i++) {
            if (frame[i] == 0) continue;
            int x = i % shape.w(), y = (i / shape.w()) % shape.h(), z = i / (shape.w() * shape.h());
            long key = BlockPos.asLong(x >> 4, y >> 4, z >> 4);
            VoxelGrid<BlockState> g = by.computeIfAbsent(key, k -> VoxelGrid.empty());
            g.set(Voxels.index(x & 15, y & 15, z & 15), g.materialIndex(mats.get(frame[i] - 1)));
        }
        List<Chunk> out = new ArrayList<>();
        by.forEach((k, g) -> out.add(new Chunk(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k), g)));
        return out;
    }

    /** Glass between chunks of the same part joins: each chunk sees its neighbours in the part. */
    private static List<ChysalisRender.Mesh> meshes(List<Chunk> chunks, BlockAndTintGetter view, BlockPos pos) {
        List<ChysalisRender.Mesh> out = new ArrayList<>();
        for (Chunk c : chunks) {
            Map<Direction, VoxelGrid<BlockState>> nb = new HashMap<>();
            for (Chunk o : chunks) {
                for (Direction dir : Direction.values()) {
                    if (o.cx() == c.cx() + dir.getStepX() && o.cy() == c.cy() + dir.getStepY() && o.cz() == c.cz() + dir.getStepZ()) {
                        nb.put(dir, o.grid());
                    }
                }
            }
            out.add(ChysalisRender.mesh(c.grid(), view, pos, nb));
        }
        return out;
    }

    /**
     * What to draw at position u along the whole motion (0 = first key state, 1 = last; values a little
     * outside come from overshooting easings and carry the first / last step on).
     */
    List<Placed> pose(double u, BlockAndTintGetter view, BlockPos pos) {
        List<Placed> out = new ArrayList<>();
        if (segments.isEmpty()) return out;
        double x = u * segments.size();
        int si = (int) Math.max(0, Math.min(segments.size() - 1, Math.floor(x)));
        double f = x - si;
        Segment seg = segments.get(si);
        if (seg.partMeshes == null) {
            seg.partMeshes = new ArrayList<>();
            for (List<Chunk> p : seg.parts) seg.partMeshes.add(meshes(p, view, pos));
        }
        List<Tween.Rigid> rigid = seg.plan.rigid();
        for (int p = 0; p < rigid.size(); p++) {
            Tween.Rigid r = rigid.get(p);
            Matrix4f m = transform(r, f);
            List<Chunk> chunks = seg.parts.get(p);
            List<ChysalisRender.Mesh> meshes = seg.partMeshes.get(p);
            for (int c = 0; c < chunks.size(); c++) {
                Chunk ch = chunks.get(c);
                out.add(new Placed(meshes.get(c), new Matrix4f(m).translate(ch.cx(), ch.cy(), ch.cz())));
            }
        }
        if (!seg.plan.fullyRigid()) {
            int q = (int) Math.round(Math.max(0, Math.min(1, f)) * MORPH_STEPS);
            List<Placed> rest = seg.morph.computeIfAbsent(q, k -> {
                Tween.Volume shape = new Tween.Volume(16 * nx, 16 * ny, 16 * nz, new int[0]);
                List<Chunk> chunks = chunks(shape, seg.plan.frame(k / (double) MORPH_STEPS, false));
                List<ChysalisRender.Mesh> ms = meshes(chunks, view, pos);
                List<Placed> l = new ArrayList<>();
                for (int c = 0; c < chunks.size(); c++) {
                    Chunk ch = chunks.get(c);
                    l.add(new Placed(ms.get(c), new Matrix4f().translation(ox + ch.cx(), oy + ch.cy(), oz + ch.cz())));
                }
                return l;
            });
            out.addAll(rest);
        }
        return out;
    }

    /** Volume voxel units -> anchor block units: T(origin) T((pivot + f slide) / 16) R(f) T(-pivot / 16). */
    Matrix4f transform(Tween.Rigid r, double f) {
        double[] p = r.pivot(), s = r.slide(), rot = r.rotation(f);
        Matrix4f m = new Matrix4f().translation(
                (float) (ox + (p[0] + f * s[0]) / 16.0),
                (float) (oy + (p[1] + f * s[1]) / 16.0),
                (float) (oz + (p[2] + f * s[2]) / 16.0));
        Matrix4f rm = new Matrix4f(
                (float) rot[0], (float) rot[3], (float) rot[6], 0,
                (float) rot[1], (float) rot[4], (float) rot[7], 0,
                (float) rot[2], (float) rot[5], (float) rot[8], 0,
                0, 0, 0, 1);
        return m.mul(rm).translate((float) (-p[0] / 16.0), (float) (-p[1] / 16.0), (float) (-p[2] / 16.0));
    }
}
