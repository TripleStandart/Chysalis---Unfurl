package dev.chysalis.unfurl.client;

import dev.chysalis.api.client.ChysalisRender;
import dev.chysalis.unfurl.block.BenchFrame;
import dev.chysalis.unfurl.block.JoineryBenchBlock;
import dev.chysalis.unfurl.block.JoineryBenchBlockEntity;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Outlines the build frame of nearby Joinery Benches: white = empty cell, green = usable, red = a block
 * that can't go into a design. Thin bars just outside the cell edges, so they never hide the build.
 */
public final class FrameOverlay {
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final double VIEW = 24;

    /** Outline meshes per bench, rebuilt when the frame's boxes (colours) change. */
    private static final java.util.Map<BlockPos, ChysalisRender.Mesh> MESHES = new java.util.HashMap<>();
    private static final java.util.Map<BlockPos, List<ChysalisRender.Box>> LAST_BOXES = new java.util.HashMap<>();
    private static ClientLevel meshLevel;

    private FrameOverlay() {}

    public static void init() {
        LevelRenderEvents.COLLECT_SUBMITS.register(FrameOverlay::submit);
    }

    private static void submit(LevelRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || JoineryBenchBlockEntity.CLIENT_LOADED.isEmpty()) return;
        try {
            if (meshLevel != level) {
                MESHES.clear();
                LAST_BOXES.clear();
                meshLevel = level;
            }
            if (MESHES.size() > 64) {
                MESHES.clear();
                LAST_BOXES.clear();
            }
            Vec3 cam = ctx.levelState().cameraRenderState.pos;
            BlockAndTintGetter tl = ChysalisRender.view(level);
            for (JoineryBenchBlockEntity be : new ArrayList<>(JoineryBenchBlockEntity.CLIENT_LOADED)) {
                if (be.isRemoved() || be.getLevel() != level || !be.showFrame()) continue;
                BlockPos bp = be.getBlockPos();
                if (cam.distanceToSqr(Vec3.atCenterOf(bp)) > VIEW * VIEW) continue;
                BlockState st = level.getBlockState(bp);
                if (!(st.getBlock() instanceof JoineryBenchBlock)) continue;
                Direction facing = st.getValue(JoineryBenchBlock.FACING);
                List<ChysalisRender.Box> boxes = new ArrayList<>();
                for (BenchFrame.Cell c : BenchFrame.cells(bp, facing, be.frameSize(), be.offset())) {
                    BlockPos p = c.pos();
                    int color = FrameStatus.of(level, p).color;
                    double x = p.getX() - bp.getX(), y = p.getY() - bp.getY(), z = p.getZ() - bp.getZ();
                    boxes.add(new ChysalisRender.Box(x, y, z, x + 1, y + 1, z + 1, color));
                }
                ChysalisRender.Mesh mesh = MESHES.get(bp);
                if (mesh == null || !boxes.equals(LAST_BOXES.get(bp))) {
                    // rebuild only when a cell's colour changed
                    mesh = ChysalisRender.outline(tl, boxes, 0.012f);
                    MESHES.put(bp.immutable(), mesh);
                    LAST_BOXES.put(bp.immutable(), boxes);
                }
                ChysalisRender.submitAt(mesh, ctx.submitNodeCollector(), ctx.poseStack(), cam,
                        bp.getX(), bp.getY(), bp.getZ(), FULL_BRIGHT);
            }
        } catch (RuntimeException e) {
            // an overlay must never take the frame down
        }
    }
}
