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
 * A button made from a chiseled design (vanilla wooden button: 30 ticks). Built against the far side (the
 * wall); placed on walls, floors and ceilings like vanilla. Pressed: pushed one voxel into the wall.
 */
public class ChiseledButtonBlock extends net.minecraft.world.level.block.ButtonBlock implements EntityBlock, PieceBlock {
    public ChiseledButtonBlock(Properties properties) {
        super(net.minecraft.world.level.block.state.properties.BlockSetType.OAK, 30, properties);
    }

    @Override
    public PieceKind kind() {
        return PieceKind.BUTTON;
    }

    @Override
    public BooleanProperty activeProperty() {
        return POWERED;
    }

    /** The second look of a still design (open / pressed / pulled). */
    static byte[] activeLook(byte[] v) {
        return PieceLooks.pressed(v);
    }

    static byte[] orient(byte[] v, BlockState state) {
        return orientAttached(v, state);
    }

    /** Canonical (wall at z = 0) to world: turned onto the floor / ceiling, then to the facing. */
    static byte[] orientAttached(byte[] v, BlockState state) {
        var face = state.getValue(FACE);
        var facing = state.getValue(FACING);
        if (face == net.minecraft.world.level.block.state.properties.AttachFace.FLOOR) {
            return Orient.toWorld(PieceLooks.onFloor(v), facing.getOpposite().get2DDataValue());
        }
        if (face == net.minecraft.world.level.block.state.properties.AttachFace.CEILING) {
            return Orient.toWorld(PieceLooks.onCeiling(v), facing.getOpposite().get2DDataValue());
        }
        return Orient.toWorld(v, facing.get2DDataValue());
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
        return Shapes.empty();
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
