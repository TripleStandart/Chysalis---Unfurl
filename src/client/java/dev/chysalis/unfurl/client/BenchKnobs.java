package dev.chysalis.unfurl.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.chysalis.api.client.ChysalisRender;
import dev.chysalis.unfurl.block.BenchControls;
import dev.chysalis.unfurl.block.JoineryBenchBlock;
import dev.chysalis.unfurl.block.JoineryBenchBlockEntity;
import dev.chysalis.voxel.VoxelGrid;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * Draws the moving knobs of the Joinery Bench sliders (the tracks and buttons are in the block model):
 * red = number of states, yellow = frames between two states, light blue = scrubber on the side.
 */
public final class BenchKnobs {
    private static final double VIEW = 32;
    /** A far-away spot for meshing: nothing next to it, so no knob face is culled. */
    private static final BlockPos NOWHERE = new BlockPos(0, -30000, 0);
    private static final Map<Block, ChysalisRender.Mesh> MESHES = new HashMap<>();
    private static ClientLevel meshLevel;

    private BenchKnobs() {}

    public static void init() {
        LevelRenderEvents.COLLECT_SUBMITS.register(BenchKnobs::submit);
    }

    private static Block block(String id) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(
                net.minecraft.resources.Identifier.withDefaultNamespace(id));
    }

    private static ChysalisRender.Mesh cube(ClientLevel level, Block block) {
        if (meshLevel != level) {
            MESHES.clear();
            meshLevel = level;
        }
        return MESHES.computeIfAbsent(block, b -> ChysalisRender.mesh(VoxelGrid.filled(b.defaultBlockState()),
                ChysalisRender.view(level), NOWHERE));
    }

    private static void submit(LevelRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || JoineryBenchBlockEntity.CLIENT_LOADED.isEmpty()) return;
        try {
            Vec3 cam = ctx.levelState().cameraRenderState.pos;
            for (JoineryBenchBlockEntity be : new ArrayList<>(JoineryBenchBlockEntity.CLIENT_LOADED)) {
                if (be.isRemoved() || be.getLevel() != level) continue;
                BlockPos bp = be.getBlockPos();
                if (cam.distanceToSqr(Vec3.atCenterOf(bp)) > VIEW * VIEW) continue;
                BlockState st = level.getBlockState(bp);
                if (!(st.getBlock() instanceof JoineryBenchBlock)) continue;
                Direction facing = st.getValue(JoineryBenchBlock.FACING);
                int turns = BenchControls.turns(facing);
                int states = val(bp, BenchControls.Control.STATES, be.states());
                int between = val(bp, BenchControls.Control.BETWEEN, be.between());
                int scrub = val(bp, BenchControls.Control.SCRUB, be.scrub());
                if (BenchDrag.dragged(bp, BenchControls.Control.SCRUB) == null && be.currentState() >= be.states() - 1
                        && be.currentState() > 0) {
                    scrub = be.between() + 1; // last state: the knob rests at the end of the way there
                }
                int front = light(level, bp.relative(facing));
                int side = light(level, bp.relative(facing.getCounterClockWise()));
                PoseStack pose = ctx.poseStack();
                pose.pushPose();
                pose.translate(bp.getX() - cam.x, bp.getY() - cam.y, bp.getZ() - cam.z);
                // model -> world: the blockstate's clockwise quarter turns about the block centre
                pose.translate(0.5f, 0.5f, 0.5f);
                pose.mulPose(new Matrix4f().rotationY((float) Math.toRadians(-90.0 * turns)));
                pose.translate(-0.5f, -0.5f, -0.5f);
                knob(ctx, pose, cube(level, block("red_concrete")), front,
                        BenchControls.STATES_X - 1.25, BenchControls.statesKnobY(states) - 0.75, -1.0, 2.5, 1.5, 1.0);
                knob(ctx, pose, cube(level, block("yellow_concrete")), front,
                        BenchControls.BETWEEN_X - 1.25, BenchControls.betweenKnobY(between) - 0.75, -1.0, 2.5, 1.5, 1.0);
                knob(ctx, pose, cube(level, block("light_blue_concrete")), side,
                        -1.0, BenchControls.SCRUB_Y - 1.25, BenchControls.scrubKnobZ(Math.min(scrub, between + 1), between) - 0.75,
                        1.0, 2.5, 1.5);
                pose.popPose();
            }
        } catch (RuntimeException e) {
            // decoration must never take the frame down
        }
    }

    private static int val(BlockPos bp, BenchControls.Control c, int fallback) {
        Integer d = BenchDrag.dragged(bp, c);
        return d == null ? fallback : d;
    }

    /** Packed light (block light in bits 4..7, sky light in bits 20..23) of the air in front of a face. */
    private static int light(ClientLevel level, BlockPos p) {
        int block = level.getBrightness(LightLayer.BLOCK, p), sky = level.getBrightness(LightLayer.SKY, p);
        return (block << 4) | (sky << 20);
    }

    /** A box at (x, y, z) model pixels, w x h x d pixels. */
    private static void knob(LevelRenderContext ctx, PoseStack pose, ChysalisRender.Mesh mesh, int light,
                             double x, double y, double z, double w, double h, double d) {
        pose.pushPose();
        pose.translate(x / 16, y / 16, z / 16);
        pose.scale((float) (w / 16), (float) (h / 16), (float) (d / 16));
        ChysalisRender.submit(mesh, pose, ctx.submitNodeCollector(), light);
        pose.popPose();
    }
}
