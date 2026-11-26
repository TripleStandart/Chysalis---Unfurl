package dev.chysalis.unfurl.block;

import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.design.Orient;
import dev.chysalis.unfurl.design.PieceKind;
import dev.chysalis.voxel.VoxelGrid;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/**
 * A sliding piece several blocks wide: the 2-wide window and the 2 x 2 sliding door. Every block of the
 * piece is one of these with its PART (cell index, 0 = bottom left as seen by the player who placed it,
 * the anchor). Right-click or a redstone signal opens all parts; breaking one breaks the whole piece,
 * like a door. The design's front faces the player who placed it, cells run to their right and up.
 *
 * <p>The open look is the design's last state: built on the bench, or derived for still designs
 * ({@link dev.chysalis.unfurl.design.Sliding}: the left half slides behind the right one). Smooth
 * motion draws the sash crossing from one block into the other.
 */
public class ChiseledPanelBlock extends HorizontalDirectionalBlock implements EntityBlock, PieceBlock {
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 3);
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    private final PieceKind kind;

    public ChiseledPanelBlock(Properties properties, PieceKind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, false)
                .setValue(POWERED, false).setValue(PART, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, OPEN, POWERED, PART);
    }

    @Override
    public PieceKind kind() {
        return kind;
    }

    @Override
    public BooleanProperty activeProperty() {
        return OPEN;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PieceBlockEntity(pos, state);
    }

    // ------------------------------------------------------------------ geometry

    /** Horizontal direction (2D data value) the design's front faces: towards the placing player. */
    public static int front(BlockState state) {
        return state.getValue(FACING).getOpposite().get2DDataValue();
    }

    private int part(BlockState st) {
        return Math.min(st.getValue(PART), kind.cells() - 1);
    }

    /** Offset of cell (i, j) from the anchor for this facing. */
    private static BlockPos offset(BlockState st, int i, int j) {
        int[] o = Orient.cellOffset(i, j, 0, front(st));
        return new BlockPos(o[0], o[1], o[2]);
    }

    public BlockPos anchorPos(BlockPos pos, BlockState st) {
        int n = part(st);
        return pos.subtract(offset(st, n % kind.width, n / kind.width));
    }

    @Override
    public boolean isAnchor(BlockState state) {
        return state.getValue(PART) == 0;
    }

    @Override
    public List<PieceCell> pieceCells(BlockState anchor) {
        List<PieceCell> out = new ArrayList<>();
        for (int j = 0; j < kind.height; j++) {
            for (int i = 0; i < kind.width; i++) {
                BlockPos o = offset(anchor, i, j);
                out.add(new PieceCell(o.getX(), o.getY(), o.getZ(), anchor.setValue(PART, i + kind.width * j)));
            }
        }
        return out;
    }

    private List<BlockPos> positions(BlockPos pos, BlockState st) {
        BlockPos a = anchorPos(pos, st);
        List<BlockPos> out = new ArrayList<>();
        for (PieceCell c : pieceCells(st)) out.add(a.offset(c.dx(), c.dy(), c.dz()));
        return out;
    }

    @Override
    public VoxelGrid<BlockState> worldGrid(Design design, BlockState state) {
        return frameGrid(design, state, state.getValue(OPEN) ? design.openFrame() : 0);
    }

    @Override
    public VoxelGrid<BlockState> frameGrid(Design design, BlockState state, int frame) {
        int n = part(state);
        VoxelGrid<BlockState> c = design.cell(frame, n % kind.width, n / kind.width, 0);
        return Pieces.withVoxels(c, Orient.toWorld(c.raw(), front(state)));
    }

    // ------------------------------------------------------------------ placing and breaking

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState st = defaultBlockState().setValue(FACING, ctx.getHorizontalDirection());
        Level level = ctx.getLevel();
        boolean powered = false;
        for (PieceCell c : pieceCells(st)) {
            BlockPos p = ctx.getClickedPos().offset(c.dx(), c.dy(), c.dz());
            if (level.isOutsideBuildHeight(p)) return null;
            if ((c.dx() != 0 || c.dy() != 0 || c.dz() != 0) && !level.getBlockState(p).canBeReplaced(ctx)) return null;
            powered |= level.hasNeighborSignal(p);
        }
        return st.setValue(POWERED, powered).setValue(OPEN, powered);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide()) return;
        List<BlockPos> all = new ArrayList<>();
        for (PieceCell c : pieceCells(state)) {
            BlockPos p = pos.offset(c.dx(), c.dy(), c.dz());
            all.add(p);
            if (c.state().getValue(PART) != 0) level.setBlock(p, c.state(), Block.UPDATE_ALL);
        }
        Pieces.applyDesign(level, stack, all.toArray(new BlockPos[0]));
    }

    /** A part whose neighbour in the piece is gone goes too (the rest follows); open / powered follow the piece. */
    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction dir,
                                     BlockPos neighborPos, BlockState neighborState, RandomSource random) {
        int n = part(state), i = n % kind.width, j = n / kind.width;
        Direction right = state.getValue(FACING).getClockWise(); // the placing player's right (cell i + 1)
        int ni = i, nj = j;
        if (dir == right) ni++;
        else if (dir == right.getOpposite()) ni--;
        else if (dir == Direction.UP) nj++;
        else if (dir == Direction.DOWN) nj--;
        else return super.updateShape(state, level, ticks, pos, dir, neighborPos, neighborState, random);
        if (ni < 0 || nj < 0 || ni >= kind.width || nj >= kind.height) {
            return super.updateShape(state, level, ticks, pos, dir, neighborPos, neighborState, random);
        }
        if (!neighborState.is(this) || neighborState.getValue(PART) != ni + kind.width * nj
                || neighborState.getValue(FACING) != state.getValue(FACING)) {
            return Blocks.AIR.defaultBlockState();
        }
        return state.setValue(OPEN, neighborState.getValue(OPEN)).setValue(POWERED, neighborState.getValue(POWERED));
    }

    /** Only the anchor drops the item (the other parts are removed with it). */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return state.getValue(PART) == 0 ? Pieces.drops(params) : List.of();
    }

    // ------------------------------------------------------------------ opening

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        setOpen(level, pos, state, !state.getValue(OPEN), state.getValue(POWERED));
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, Orientation orientation, boolean moved) {
        if (level.isClientSide()) return;
        boolean powered = false;
        for (BlockPos p : positions(pos, state)) powered |= level.hasNeighborSignal(p);
        if (powered != state.getValue(POWERED)) setOpen(level, pos, state, powered, powered);
    }

    private void setOpen(Level level, BlockPos pos, BlockState state, boolean open, boolean powered) {
        if (level.isClientSide()) return;
        for (BlockPos p : positions(pos, state)) {
            BlockState s = level.getBlockState(p);
            if (s.is(this)) level.setBlock(p, s.setValue(OPEN, open).setValue(POWERED, powered), Block.UPDATE_CLIENTS);
        }
        if (open != state.getValue(OPEN)) {
            level.playSound(null, pos, open ? BlockSetType.OAK.trapdoorOpen() : BlockSetType.OAK.trapdoorClose(),
                    SoundSource.BLOCKS, 1.0f, 0.9f + level.getRandom().nextFloat() * 0.1f);
        }
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return state.getValue(OPEN) && type == PathComputationType.LAND;
    }

    // ------------------------------------------------------------------ shapes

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
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return Pieces.destroyProgress(state, player, level, pos, super.getDestroyProgress(state, player, level, pos));
    }
}
