package dev.chysalis.unfurl.block;

import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.design.Orient;
import dev.chysalis.unfurl.design.PieceKind;
import dev.chysalis.unfurl.design.PieceLooks;
import dev.chysalis.voxel.VoxelGrid;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.List;

/**
 * A fence gate made from a chiseled design (vanilla gate behaviour). Built standing, facing you; opening
 * swings the left and right halves into the far half along the sides ({@link PieceLooks#gateOpen}).
 */
public class ChiseledFenceGateBlock extends net.minecraft.world.level.block.FenceGateBlock implements EntityBlock, PieceBlock {
    public ChiseledFenceGateBlock(Properties properties) {
        super(net.minecraft.world.level.block.state.properties.WoodType.OAK, properties);
    }

    @Override
    public PieceKind kind() {
        return PieceKind.FENCE_GATE;
    }

    @Override
    public BooleanProperty activeProperty() {
        return OPEN;
    }

    /** The second look of a still design (open / pressed / pulled). */
    static byte[] activeLook(byte[] v) {
        return PieceLooks.gateOpen(v);
    }

    static byte[] orient(byte[] v, BlockState state) {
        return Orient.toWorld(v, state.getValue(FACING).getOpposite().get2DDataValue());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PieceBlockEntity(pos, state);
    }

    @Override
    public VoxelGrid<BlockState> worldGrid(Design design, BlockState state) {
        BooleanProperty p = activeProperty();
        boolean active = p != null && state.getValue(p);
        if (design.animated()) return frameGrid(design, state, active ? design.openFrame() : 0);
        VoxelGrid<BlockState> c = design.cell(0, 0, 0);
        byte[] v = active ? activeLook(c.raw()) : c.raw();
        return Pieces.withVoxels(c, orient(v, state));
    }

    @Override
    public VoxelGrid<BlockState> frameGrid(Design design, BlockState state, int frame) {
        VoxelGrid<BlockState> c = design.cell(frame, 0, 0, 0);
        return Pieces.withVoxels(c, orient(c.raw(), state));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Pieces.outline(level, pos, state);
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
