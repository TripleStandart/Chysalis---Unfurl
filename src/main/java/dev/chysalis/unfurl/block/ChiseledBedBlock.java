package dev.chysalis.unfurl.block;

import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.design.Orient;
import dev.chysalis.unfurl.design.PieceKind;
import dev.chysalis.voxel.VoxelGrid;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * A bed made from a chiseled design. Extending vanilla's BedBlock keeps sleeping, respawn points, skipping
 * the night, villagers and the nether explosion working, since vanilla checks for bed blocks by class.
 *
 * <p>The design is built two blocks deep: the foot nearest the builder, the head behind it. Placed, the
 * head points away from the player, like a vanilla bed.
 */
public class ChiseledBedBlock extends BedBlock implements EntityBlock, PieceBlock {
    public ChiseledBedBlock(Properties properties) {
        super(DyeColor.WHITE, properties);
    }

    @Override
    public VoxelGrid<BlockState> frameGrid(Design design, BlockState state, int frame) {
        return worldGrid(design, state);
    }

    @Override
    public PieceKind kind() {
        return PieceKind.BED;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PieceBlockEntity(pos, state);
    }

    @Override
    public VoxelGrid<BlockState> worldGrid(Design design, BlockState state) {
        VoxelGrid<BlockState> c = design.cell(0, 0, state.getValue(PART) == BedPart.HEAD ? 1 : 0);
        return Pieces.withVoxels(c, Orient.toWorld(c.raw(), state.getValue(FACING).getOpposite().get2DDataValue()));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Pieces.outline(level, pos, state); // bounding box: easy to click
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
        Pieces.applyDesign(level, stack, pos, pos.relative(state.getValue(FACING)));
    }

    /** Only the head drops the item (the foot is removed with it, like vanilla's loot table). */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return state.getValue(PART) == BedPart.HEAD ? Pieces.drops(params) : List.of();
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return Pieces.destroyProgress(state, player, level, pos, super.getDestroyProgress(state, player, level, pos));
    }
}
