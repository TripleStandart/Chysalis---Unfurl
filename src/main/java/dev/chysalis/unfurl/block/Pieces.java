package dev.chysalis.unfurl.block;

import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.registry.UnfurlComponents;
import dev.chysalis.unfurl.registry.UnfurlItems;
import dev.chysalis.voxel.VoxelGrid;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/** Behaviour shared by the chiseled door, trapdoor and bed blocks. */
public final class Pieces {
    private Pieces() {}

    public static VoxelShape shape(BlockGetter level, BlockPos pos, BlockState state) {
        return level.getBlockEntity(pos) instanceof PieceBlockEntity be ? be.shape(state) : Shapes.block();
    }

    /** Click / outline shape: the bounding box of the part's voxels (exact collision stays in {@link #shape}). */
    public static VoxelShape outline(BlockGetter level, BlockPos pos, BlockState state) {
        return level.getBlockEntity(pos) instanceof PieceBlockEntity be ? be.outline(state) : Shapes.block();
    }

    /** The item carrying the whole design (only one part of a multi-block piece should call this). */
    public static List<ItemStack> drops(LootParams.Builder params) {
        BlockEntity be = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (be instanceof PieceBlockEntity pbe && pbe.design() != null) {
            return List.of(stackOf(pbe.design()));
        }
        return List.of();
    }

    public static ItemStack stackOf(Design d) {
        ItemStack stack = new ItemStack(UnfurlItems.forKind(d.kind()));
        stack.set(UnfurlComponents.DESIGN, d);
        return stack;
    }

    /** Gives every part of a freshly placed piece the item's design. */
    public static void applyDesign(Level level, ItemStack stack, BlockPos... parts) {
        if (level.isClientSide()) return;
        Design d = stack.get(UnfurlComponents.DESIGN);
        if (d == null) return;
        for (BlockPos p : parts) {
            if (level.getBlockEntity(p) instanceof PieceBlockEntity be) be.setDesign(d);
        }
    }

    /** Mining speed follows the main material (a door carved from obsidian stays hard to break). */
    public static float destroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos, float fallback) {
        if (level.getBlockEntity(pos) instanceof PieceBlockEntity be && be.design() != null) {
            BlockState main = be.design().mainMaterial();
            if (main != null) return main.getDestroyProgress(player, level, pos);
        }
        return fallback;
    }

    /** Copy of a canonical cell grid with new voxel data (palette kept). */
    public static VoxelGrid<BlockState> withVoxels(VoxelGrid<BlockState> g, byte[] vox) {
        return VoxelGrid.of(g.palette(), vox);
    }
}
