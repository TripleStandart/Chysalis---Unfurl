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
 * Opening swings the voxels about the hinge edge and lays them against the hinge side (see
 * {@link Orient#doorOpen}): the handle stays at the free edge. A design built with its handle on the left
 * is mirrored into that convention first ({@link Orient#handleOnLeft}). Placement: facing from the player's
 * view and neighbour pairing as vanilla; otherwise the hinge goes opposite the design's handle (sneak = the
 * other side).
 */
public class ChiseledDoorBlock extends DoorBlock implements EntityBlock, PieceBlock {
    public ChiseledDoorBlock(Properties properties) {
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
    public boolean isAnchor(BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER;
    }

    @Override
    public List<PieceCell> pieceCells(BlockState anchor) {
        return List.of(new PieceCell(0, 0, 0, anchor.setValue(HALF, DoubleBlockHalf.LOWER)),
                new PieceCell(0, 1, 0, anchor.setValue(HALF, DoubleBlockHalf.UPPER)));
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
        if (design.animated()) return frameOf(design, state, state.getValue(OPEN) ? design.openFrame() : 0);
        VoxelGrid<BlockState> c = design.cell(0, state.getValue(HALF) == DoubleBlockHalf.UPPER ? 1 : 0, 0);
        boolean right = state.getValue(HINGE) == DoorHingeSide.RIGHT;
        byte[] d = canonical(design, c);
        byte[] v = state.getValue(OPEN) ? Orient.doorOpen(d, right, backZ(design)) : Orient.doorClosed(d, right);
        // the design's front faces the player who placed it (vanilla FACING = their view direction)
        v = Orient.toWorld(v, front(state));
        return Pieces.withVoxels(c, v);
    }

    /** Horizontal direction (2D data value) the design's front faces. */
    public static int front(BlockState state) {
        return state.getValue(FACING).getOpposite().get2DDataValue();
    }

    /**
     * Placement: facing as vanilla (the player's view). Hinge: vanilla's neighbour rules still win (a door
     * next to another door pairs up); otherwise the design decides: the hinge goes opposite the handle, so
     * the door looks exactly as it was built. Sneaking while placing puts the hinge on the other side
     * (the mirrored door).
     */
    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext ctx) {
        BlockState st = super.getStateForPlacement(ctx);
        if (st == null) return null;
        Design design = ctx.getItemInHand().get(dev.chysalis.unfurl.registry.UnfurlComponents.DESIGN);
        if (design == null || ctx.getPlayer() == null) return st;
        // does the click side decide vanilla's hinge here? ask again with the click mirrored about the centre
        net.minecraft.world.phys.Vec3 hit = ctx.getClickLocation();
        net.minecraft.world.phys.Vec3 c = net.minecraft.world.phys.Vec3.atCenterOf(ctx.getClickedPos());
        net.minecraft.world.phys.Vec3 flipped = new net.minecraft.world.phys.Vec3(2 * c.x - hit.x, hit.y, 2 * c.z - hit.z);
        var hr = new net.minecraft.world.phys.BlockHitResult(flipped, ctx.getClickedFace(), ctx.getClickedPos(), false);
        BlockState other = super.getStateForPlacement(new net.minecraft.world.item.context.BlockPlaceContext(
                ctx.getPlayer(), ctx.getHand(), ctx.getItemInHand(), hr));
        if (other == null || other.getValue(HINGE) == st.getValue(HINGE)) return st; // neighbours decided
        boolean naturalRight = Orient.handleOnLeft(cellsOf(design));
        boolean right = naturalRight != ctx.getPlayer().isSecondaryUseActive();
        return st.setValue(HINGE, right ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT);
    }

    private static List<byte[]> cellsOf(Design design) {
        List<byte[]> cells = new java.util.ArrayList<>();
        for (VoxelGrid<BlockState> g : design.cells()) cells.add(g.raw());
        return cells;
    }

    /**
     * One drawn frame of an animated design for this part, in world orientation: no swing maths, the frame
     * is shown as drawn (handle convention and hinge mirror as for still designs).
     */
    public static VoxelGrid<BlockState> frameOf(Design design, BlockState state, int frame) {
        int j = state.getValue(HALF) == DoubleBlockHalf.UPPER ? 1 : 0;
        VoxelGrid<BlockState> c = design.cell(frame, 0, j, 0);
        boolean handleLeft = Orient.handleOnLeft(cellsOf(design));
        byte[] v = Orient.doorClosed(Orient.doorCanonical(c.raw(), handleLeft), state.getValue(HINGE) == DoorHingeSide.RIGHT);
        return Pieces.withVoxels(c, Orient.toWorld(v, front(state)));
    }

    /** A cell of the design with the handle on the builder's right (see {@link Orient#handleOnLeft}). */
    public static byte[] canonical(Design design, VoxelGrid<BlockState> cell) {
        return Orient.doorCanonical(cell.raw(), Orient.handleOnLeft(cellsOf(design)));
    }

    /** Back-most occupied z over both halves, so both halves swing and shift together. */
    public static int backZ(Design design) {
        int lo = 16;
        for (VoxelGrid<BlockState> g : design.cells()) {
            int[] e = Orient.extent(g.raw(), Voxels.AXIS_Z);
            if (e[0] >= 0) lo = Math.min(lo, e[0]);
        }
        return lo > 15 ? 0 : lo;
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
