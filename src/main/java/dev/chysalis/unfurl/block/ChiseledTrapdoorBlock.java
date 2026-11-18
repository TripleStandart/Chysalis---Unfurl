package dev.chysalis.unfurl.block;

import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.design.Orient;
import dev.chysalis.unfurl.design.PieceKind;
import dev.chysalis.voxel.VoxelGrid;
import dev.chysalis.voxel.VoxelTransforms;
import dev.chysalis.voxel.Voxels;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * A trapdoor made from a chiseled design (vanilla TrapDoorBlock behaviour, design voxels).
 *
 * <p>The design is built lying closed, with the hinge along the far edge (away from the builder), the way
 * a trapdoor hangs from a wall in front of you. Vanilla's FACING points from the hinge to the free edge.
 * Opening swings the voxels up against the hinge side (a quarter turn about the left-right axis); a
 * trapdoor on the upper half of a block is the design flipped upside down.
 */
public class ChiseledTrapdoorBlock extends TrapDoorBlock implements EntityBlock, PieceBlock {
    public ChiseledTrapdoorBlock(Properties properties) {
        super(BlockSetType.OAK, properties);
    }

    @Override
    public PieceKind kind() {
        return PieceKind.TRAPDOOR;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PieceBlockEntity(pos, state);
    }

    @Override
    public VoxelGrid<BlockState> worldGrid(Design design, BlockState state) {
        VoxelGrid<BlockState> c = design.cell(0, 0, 0);
        byte[] v = c.raw();
        if (state.getValue(OPEN)) {
            // bottom -> back (hinge side): three of Chysalis' X turns (each turns bottom towards the front)
            v = VoxelTransforms.rotate(v, Voxels.AXIS_X, 3);
        } else if (state.getValue(HALF) == Half.TOP) {
            v = VoxelTransforms.mirror(v, Voxels.AXIS_Y);
        }
        v = Orient.toWorld(v, state.getValue(FACING).get2DDataValue());
        return Pieces.withVoxels(c, v);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Pieces.shape(level, pos, state);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Pieces.shape(level, pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        Pieces.applyDesign(level, stack, pos);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return Pieces.drops(params);
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return Pieces.destroyProgress(state, player, level, pos, super.getDestroyProgress(state, player, level, pos));
    }
}
