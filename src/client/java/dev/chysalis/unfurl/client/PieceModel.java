package dev.chysalis.unfurl.client;

import dev.chysalis.api.client.ChysalisRender;
import dev.chysalis.unfurl.Unfurl;
import dev.chysalis.unfurl.block.PieceBlock;
import dev.chysalis.voxel.VoxelGrid;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.function.Predicate;

/**
 * Terrain model of chiseled doors, trapdoors and beds: wraps the empty JSON model and emits the part's
 * voxel grid (from the block entity's render data, already oriented for the block state) through
 * Chysalis' public rendering API. Opening a door changes the block state, so the chunk re-meshes with the open grid.
 */
public final class PieceModel extends WrapperBlockStateModel {
    private static volatile boolean warned;

    private PieceModel(BlockStateModel wrapped) {
        super(wrapped);
    }

    public static void register() {
        ModelLoadingPlugin.register(ctx -> ctx.modifyBlockModelAfterBake().register((model, context) ->
                context.state().getBlock() instanceof PieceBlock ? new PieceModel(model) : model));
    }

    @Override
    @SuppressWarnings("unchecked")
    public void emitQuads(QuadEmitter emitter, BlockAndTintGetter blockView, BlockPos pos, BlockState state,
                          RandomSource random, Predicate<@Nullable Direction> cullTest) {
        try {
            Object data = blockView.getBlockEntityRenderData(pos);
            if (data instanceof VoxelGrid<?> g) {
                ChysalisRender.emitBlock((VoxelGrid<BlockState>) g, emitter, blockView, pos, cullTest::test);
            }
        } catch (Throwable t) {
            // never break the chunk build because of one block
            if (!warned) {
                warned = true;
                Unfurl.LOG.error("Unfurl: could not draw the piece at {}", pos, t);
            }
        }
    }
}
