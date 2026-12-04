package dev.chysalis.unfurl.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.chysalis.api.client.ChysalisRender;
import dev.chysalis.unfurl.block.ChiseledDoorBlock;
import dev.chysalis.unfurl.block.ChiseledTrapdoorBlock;
import dev.chysalis.unfurl.block.PieceBlock;
import dev.chysalis.unfurl.block.PieceBlockEntity;
import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.design.Orient;
import dev.chysalis.voxel.VoxelGrid;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Draws placed doors, trapdoors and beds every frame from meshes built once per block state (through
 * Chysalis' public rendering API). Nothing waits for a chunk re-mesh, so opening and closing is instant
 * and can be animated: for a short swing the closed mesh is turned about the hinge edge and shifted
 * against the hinge side, the same motion {@link Orient#doorOpen} / {@link Orient#trapdoorOpen} bake into
 * the open voxels, so the last frame lines up with the open mesh exactly.
 */
public class PieceRenderer implements BlockEntityRenderer<PieceBlockEntity, PieceRenderer.State> {
    /** Swing time in milliseconds (vanilla-ish, door animation mods use 200..400). */
    static final long SWING_MS = 260;

    public static class State extends BlockEntityRenderState {
        ChysalisRender.Mesh mesh;   // still: the current state's mesh
        StillMotion.Rig still;      // still design moving between its looks
        java.util.List<ChysalisRender.Mesh> stillMeshes; // one per rigid part, local space
        float t;                    // 0 closed .. 1 open
        java.util.List<MotionRig.Placed> placed; // smooth motion: meshes with their transforms
    }

    /** Per block entity client cache (kept in PieceBlockEntity.clientCache). */
    static final class Cache {
        Design design;
        /** Static meshes per (state, neighbour states): glass seams depend on the other door half. */
        final Map<java.util.List<BlockState>, ChysalisRender.Mesh> meshes = new HashMap<>();
        /** Still designs: the rig (null = no motion) and part meshes per closed state. */
        final Map<BlockState, java.util.Optional<StillMotion.Rig>> stillRigs = new HashMap<>();
        final Map<BlockState, java.util.List<ChysalisRender.Mesh>> stillMeshes = new HashMap<>();
        /** Animated designs: frame meshes per (closed state, frame). */
        final Map<FrameKey, ChysalisRender.Mesh> frames = new HashMap<>();
        BlockState shown;
        float from, to = -1;
        long start;
        long duration = SWING_MS;
        /** Contraptions step between neighbouring states: a move lasts duration x the distance travelled. */
        boolean stepped;
        float span = 1;
        dev.chysalis.unfurl.design.Motion motion = dev.chysalis.unfurl.design.Motion.DEFAULT;
    }

    /**
     * Test hook (client game test): when set, animated pieces are drawn at this point of their motion
     * (0 closed .. 1 open, before easing) instead of following the clock.
     */
    public static volatile Float debugProgress;

    record FrameKey(BlockState closed, int frame) {}

    /** Playback time per drawn frame of an animated design (the whole opening takes at least SWING_MS). */
    static final long FRAME_MS = 55;


    public PieceRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(PieceBlockEntity be, State state, float partialTick, Vec3 cameraPos,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTick, cameraPos, crumbling);
        state.mesh = null;
        state.still = null;
        state.stillMeshes = null;
        state.placed = null;
        Design d = be.design();
        BlockState st = be.getBlockState();
        if (d == null || be.getLevel() == null || !(st.getBlock() instanceof PieceBlock)) return;
        Cache c = be.clientCache instanceof Cache cc && cc.design == d ? cc : null;
        if (c == null) {
            c = new Cache();
            c.design = d;
            c.motion = d.motion();
            if (d.animated() && !c.motion.smooth()) {
                c.duration = c.motion.durationMs() > 0 ? c.motion.durationMs() : Math.max(SWING_MS, d.openFrame() * FRAME_MS);
            } else {
                c.duration = c.motion.duration(Math.max(1, d.keyStates() - 1), SWING_MS);
            }
            if (d.kind().resizable()) {
                // the duration setting is per step; auto: 320 ms per step
                c.stepped = true;
                int steps = Math.max(1, d.keyStates() - 1);
                c.duration = c.motion.durationMs() > 0 ? (long) c.motion.durationMs() * steps : c.motion.duration(steps, SWING_MS);
            }
            be.clientCache = c;
        }
        PieceBlock block = (PieceBlock) st.getBlock();
        var view = ChysalisRender.view(be.getLevel());
        float open = block.openAmount(st, d);
        long now = System.currentTimeMillis();
        if (c.shown == null || open < 0 || !sameExceptOpen(c.shown, st)) {
            c.span = 1;
            c.to = open; // first frame or a different piece state: no swing
            c.from = open;
            c.start = 0;
        } else if (open != c.to) {
            c.from = current(c, now); // (re)start from wherever the swing is now
            c.to = open;
            c.start = now;
            c.span = c.stepped ? Math.max(0.05f, Math.abs(c.to - c.from)) : 1;
        }
        c.shown = st;
        float t = current(c, now);
        boolean animating = open >= 0 && c.start != 0 && now - c.start < moveMs(c) && t != open;
        Float dbg = debugProgress;
        if (dbg != null && open >= 0) {
            t = (float) c.motion.ease(dbg);
            animating = true;
        }
        if (open >= 0 && AnimatedDoorsCompat.LOADED) {
            // AnimatedDoors installed and swinging this block: follow it (its duration, easing, linked
            // double doors) and drop Unfurl's own swing for this change
            Float ad = AnimatedDoorsCompat.openAmount(be.getBlockPos(), st);
            if (ad != null) {
                c.start = 0;
                t = ad;
                animating = ad != open;
            }
        }
        if (d.animated() && open >= 0 && c.motion.smooth() && animating) {
            BlockState anchorClosed = block.closedState(block.pieceCells(st, d).get(0).state());
            MotionRig rig = rig(d, anchorClosed);
            if (rig != null) {
                if (!block.isAnchor(st, be)) return; // the anchor draws the whole piece while it moves
                state.placed = rig.pose(t, view, be.getBlockPos());
                return;
            }
            // still computing: show the drawn frames meanwhile
        }
        if (d.animated() && open >= 0) {
            // drawn animation: show the frame for this point of the opening (the last frame is the open look)
            BlockState closedState = block.closedState(st);
            int f = Math.round(Math.max(0, Math.min(1, animating ? t : open)) * d.openFrame());
            int cell = be.cell();
            state.mesh = c.frames.computeIfAbsent(new FrameKey(closedState, f),
                    k -> ChysalisRender.mesh(block.frameGrid(d, new PieceBlock.PieceCell(0, 0, 0, k.closed(), cell), k.frame()), view, be.getBlockPos(),
                            otherHalf(k.closed(), o -> frameGrid(d, o, k.frame()))));
            return;
        }
        if (animating && !d.animated()) {
            // still design: rigid parts turn about their hinge lines / slide (StillMotion)
            BlockState closedState = block.closedState(st);
            StillMotion.Rig rig = c.stillRigs.computeIfAbsent(closedState, k -> java.util.Optional.ofNullable(StillMotion.of(d, k))).orElse(null);
            if (rig != null) {
                var pos = be.getBlockPos();
                state.stillMeshes = c.stillMeshes.computeIfAbsent(closedState, k -> {
                    var nb = otherHalf(k, o -> {
                        StillMotion.Rig r = StillMotion.of(d, o);
                        return r == null ? null : r.local();
                    });
                    java.util.List<ChysalisRender.Mesh> ms = new java.util.ArrayList<>();
                    for (StillMotion.Part part : rig.parts()) ms.add(ChysalisRender.mesh(rig.partGrid(part), view, pos, nb));
                    return ms;
                });
                state.still = rig;
                state.t = t;
                return;
            }
        }
        PieceBlockEntity.Baked b = be.baked(st);
        if (b == null) return;
        var level = be.getLevel();
        var pos = be.getBlockPos();
        java.util.List<BlockState> key = java.util.Arrays.asList(st, level.getBlockState(pos.above()), level.getBlockState(pos.below()),
                level.getBlockState(pos.north()), level.getBlockState(pos.south()), level.getBlockState(pos.east()), level.getBlockState(pos.west()));
        state.mesh = c.meshes.computeIfAbsent(key, k -> ChysalisRender.mesh(b.grid(), view, pos));
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.mesh != null) {
            ChysalisRender.submit(state.mesh, pose, collector, state.lightCoords);
            return;
        }
        if (state.placed != null) {
            for (MotionRig.Placed p : state.placed) {
                pose.pushPose();
                pose.mulPose(p.transform());
                ChysalisRender.submit(p.mesh(), pose, collector, state.lightCoords);
                pose.popPose();
            }
            return;
        }
        StillMotion.Rig rig = state.still;
        if (rig == null || state.stillMeshes == null) return;
        pose.pushPose();
        pose.mulPose(rig.toBlock());
        for (int i = 0; i < rig.parts().size(); i++) {
            pose.pushPose();
            pose.mulPose(rig.parts().get(i).at(state.t));
            ChysalisRender.submit(state.stillMeshes.get(i), pose, collector, state.lightCoords);
            pose.popPose();
        }
        pose.popPose();
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    // ------------------------------------------------------------------ swing maths

    record RigKey(Design design, BlockState anchorClosed) {}

    /** Smooth motion rigs, shared by all blocks of a piece (render thread only; small LRU). */
    private static final Map<RigKey, java.util.concurrent.CompletableFuture<MotionRig>> RIGS =
            new java.util.LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<RigKey, java.util.concurrent.CompletableFuture<MotionRig>> e) {
                    return size() > 64;
                }
            };

    /** The rig if it is ready (starts computing it otherwise). */
    static MotionRig rig(Design d, BlockState anchorClosed) {
        return RIGS.computeIfAbsent(new RigKey(d, anchorClosed), k -> MotionRig.build(k.design(), k.anchorClosed())).getNow(null);
    }

    static BlockState closed(BlockState st) {
        return st.getBlock() instanceof PieceBlock pb ? pb.closedState(st) : st;
    }

    static boolean sameExceptOpen(BlockState a, BlockState b) {
        return a.getBlock() == b.getBlock() && closed(a) == closed(b);
    }

    /** Length of the move in progress. */
    private static long moveMs(Cache c) {
        return Math.max(1, (long) (c.duration * c.span));
    }

    private static float current(Cache c, long now) {
        if (c.start == 0) return c.to;
        float p = Math.min(1f, (now - c.start) / (float) moveMs(c));
        float e = (float) c.motion.ease(p); // the design's easing (may overshoot: back, elastic)
        return c.from + (c.to - c.from) * e;
    }

    /**
     * The other half of a door in the same space as this half (it swings / animates along), so glass
     * between the halves joins without a seam; no neighbours (air) for single-block pieces.
     */
    static Map<net.minecraft.core.Direction, VoxelGrid<BlockState>> otherHalf(BlockState closed,
                                                                             java.util.function.Function<BlockState, VoxelGrid<BlockState>> grid) {
        if (!(closed.getBlock() instanceof ChiseledDoorBlock)) return Map.of();
        boolean upper = closed.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER;
        BlockState other = closed.setValue(DoorBlock.HALF, upper ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
        try {
            VoxelGrid<BlockState> g = grid.apply(other);
            return g == null ? Map.of() : Map.of(upper ? net.minecraft.core.Direction.DOWN : net.minecraft.core.Direction.UP, g);
        } catch (RuntimeException e) {
            return Map.of();
        }
    }

    /** Frame f of an animated design for a placed piece (world orientation). */
    static VoxelGrid<BlockState> frameGrid(Design d, BlockState closed, int f) {
        return ((PieceBlock) closed.getBlock()).frameGrid(d, closed, f);
    }
}
