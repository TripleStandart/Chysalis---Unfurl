package dev.chysalis.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.chysalis.voxel.VoxelGrid;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Predicate;

/**
 * Unfurl's door into Chysalis' renderer. This class ships in the Unfurl jar but lives in Chysalis' package,
 * so it can use the package-private mesher (BakedShape: seamless textures from the material's real model,
 * greedy faces, culling against neighbours) instead of duplicating it. Fabric loads every mod with the
 * same class loader, so package-private access works across the two jars.
 *
 * <p>If Chysalis renames these internals, Unfurl stops compiling (on purpose: a visible break instead of a
 * silent one). A public rendering API in Chysalis would replace this class.
 */
public final class UnfurlBridge {
    private UnfurlBridge() {}

    /** Emits a world-oriented voxel grid into the chunk mesh exactly like a chiseled block. */
    public static void emitGrid(VoxelGrid<BlockState> grid, QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos,
                                Predicate<Direction> cullTest) {
        BakedShape shape = BakedShape.of(grid, level, pos);
        if (shape != null) shape.emit(emitter, level, pos, cullTest);
    }

    /** An outline box (block units) to draw with {@link #outline}. */
    public record Box(double x0, double y0, double z0, double x1, double y1, double z1, int argb) {}

    /**
     * Translucent mesh of thin bars along the 12 edges of each box, in a flat colour. Null if the
     * translucent render type isn't available (unusual resource packs).
     */
    public static List<ChiselMesh.Group> outline(BlockAndTintGetter level, List<Box> boxes, float thickness) {
        RenderType rt = WorldOverlays.translucent(level);
        if (rt == null) return null;
        MaterialAppearance white = MaterialAppearance.get(Blocks.SNOW_BLOCK.defaultBlockState(), level, BlockPos.ZERO);
        if (white.faces[0].isEmpty()) return null;
        MaterialAppearance.Layer layer = white.faces[0].get(0);
        float u = layer.u(0.5f, 0.5f), v = layer.v(0.5f, 0.5f);
        MeshBuilder mb = new MeshBuilder();
        float t = thickness;
        for (Box b : boxes) {
            float x0 = (float) b.x0(), y0 = (float) b.y0(), z0 = (float) b.z0();
            float x1 = (float) b.x1(), y1 = (float) b.y1(), z1 = (float) b.z1();
            float[] xs = {x0, x1}, ys = {y0, y1}, zs = {z0, z1};
            for (float y : ys) for (float z : zs) bar(mb, rt, u, v, b.argb(), x0 - t, y - t, z - t, x1 + t, y + t, z + t);
            for (float x : xs) for (float z : zs) bar(mb, rt, u, v, b.argb(), x - t, y0 - t, z - t, x + t, y1 + t, z + t);
            for (float x : xs) for (float y : ys) bar(mb, rt, u, v, b.argb(), x - t, y - t, z0 - t, x + t, y + t, z1 + t);
        }
        return mb.build();
    }

    /** A solid box, both windings (seen from inside and outside alike). */
    private static void bar(MeshBuilder mb, RenderType rt, float u, float v, int c,
                            float x0, float y0, float z0, float x1, float y1, float z1) {
        float[][] faces = {
                {x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0},
                {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0},
                {x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, 0, 0, -1},
                {x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1},
                {x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0},
                {x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, 1, 0, 0},
        };
        for (float[] f : faces) {
            for (int k = 0; k < 4; k++) mb.vertex(rt, f[k * 3], f[k * 3 + 1], f[k * 3 + 2], u, v, c, f[12], f[13], f[14]);
            for (int k = 3; k >= 0; k--) mb.vertex(rt, f[k * 3], f[k * 3 + 1], f[k * 3 + 2], u, v, c, -f[12], -f[13], -f[14]);
        }
    }

    /** Submits a mesh built in block units at world position (ox, oy, oz). */
    public static void draw(SubmitNodeCollector collector, PoseStack ps, Vec3 cam, double ox, double oy, double oz,
                            List<ChiselMesh.Group> groups, int light) {
        if (groups == null || groups.isEmpty()) return;
        ps.pushPose();
        ps.translate(ox - cam.x, oy - cam.y, oz - cam.z);
        for (ChiselMesh.Group g : groups) {
            collector.submitCustomGeometry(ps, g.renderType(), (pose, vc) -> g.emit(pose, vc, light));
        }
        ps.popPose();
    }
}
