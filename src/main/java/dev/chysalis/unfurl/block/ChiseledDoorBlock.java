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
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * A door made from a chiseled design. Vanilla's DoorBlock does everything a door does (two halves, hinge
 * side from the neighbours, opening by hand and redstone, sounds, villagers, mob pathing); this class only
 * swaps the 3/16 panel for the design's voxels.
 *
 * <p>The design is built with the hinge on the builder's left. A right-hinged door is the mirror image.
 * Opening turns the voxels a quarter turn about the block's vertical centre line, which is exactly how a
 * vanilla door's open shape relates to its closed one, so a thin panel ends up along the hinge side.
 */
public class ChiseledDoorBlock extends DoorBlock implements EntityBlock, PieceBlock {
    public ChiseledDoorBlock(Properties properties) {
        super(BlockSetType.OAK, properties);
    }

    @Override
    public PieceKind kind() {
        return PieceKind.DOOR;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PieceBlockEntity(pos, state);
    }

    @Override
    public VoxelGrid<BlockState> worldGrid(Design design, BlockState state) {
        VoxelGrid<BlockState> c = design.cell(0, state.getValue(HALF) == DoubleBlockHalf.UPPER ? 1 : 0, 0);
        boolean right = state.getValue(HINGE) == DoorHingeSide.RIGHT;
        byte[] v = c.raw();
        if (right) v = VoxelTransforms.mirror(v, Voxels.AXIS_X);
        // closed panel (front) -> along the hinge side: left hinge turns clockwise seen from above
        if (state.getValue(OPEN)) v = VoxelTransforms.rotate(v, Voxels.AXIS_Y, right ? 1 : 3);
        // the design's front faces the player who placed it (vanilla FACING = their view direction)
        v = Orient.toWorld(v, state.getValue(FACING).getOpposite().get2DDataValue());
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
        Pieces.applyDesign(level, stack, pos, pos.above());
    }

    /** Only the lower half drops the item (the upper half is removed with it, like vanilla's loot table). */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? Pieces.drops(params) : List.of();
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return Pieces.destroyProgress(state, player, level, pos, super.getDestroyProgress(state, player, level, pos));
    }
}
