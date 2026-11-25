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
 * Opening swings the voxels up about the hinge edge and lays them against the far side (see
 * {@link Orient#trapdoorOpen}): the far edge stays at the bottom. On the upper half of a block the board
 * is turned over sideways. Placement (facing, upper / lower half from the click) is vanilla's.
 */
public class ChiseledTrapdoorBlock extends TrapDoorBlock implements EntityBlock, PieceBlock {
    public ChiseledTrapdoorBlock(Properties properties) {
        super(BlockSetType.OAK, properties);
    }

    @Override
    public VoxelGrid<BlockState> frameGrid(Design design, BlockState state, int frame) {
        return frameOf(design, state, frame);
    }

    @Override
    public net.minecraft.world.level.block.state.properties.BooleanProperty activeProperty() {
        return OPEN;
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
        if (design.animated()) return frameOf(design, state, state.getValue(OPEN) ? design.openFrame() : 0);
        VoxelGrid<BlockState> c = design.cell(0, 0, 0);
        boolean top = state.getValue(HALF) == Half.TOP;
        byte[] v = state.getValue(OPEN) ? Orient.trapdoorOpen(c.raw(), top, topY(c))
                : Orient.trapdoorClosed(c.raw(), top);
        v = Orient.toWorld(v, front(state));
        return Pieces.withVoxels(c, v);
    }

    /** One drawn frame of an animated design, in world orientation (upper half: turned over sideways). */
    public static VoxelGrid<BlockState> frameOf(Design design, BlockState state, int frame) {
        VoxelGrid<BlockState> c = design.cell(frame, 0, 0, 0);
        byte[] v = Orient.trapdoorClosed(c.raw(), state.getValue(HALF) == Half.TOP);
        return Pieces.withVoxels(c, Orient.toWorld(v, front(state)));
    }

    /** Horizontal direction (2D data value) the design's front faces (vanilla FACING points at the placer). */
    public static int front(BlockState state) {
        return state.getValue(FACING).get2DDataValue();
    }

    /** Highest occupied y of the design (the swung board is laid against the far side by this much). */
    public static int topY(VoxelGrid<BlockState> c) {
        return Math.max(0, Orient.extent(c.raw(), Voxels.AXIS_Y)[1]);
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
