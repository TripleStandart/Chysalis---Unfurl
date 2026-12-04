package dev.chysalis.unfurl.block;

import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.design.Orient;
import dev.chysalis.unfurl.design.PieceKind;
import dev.chysalis.unfurl.design.Size;
import dev.chysalis.unfurl.registry.UnfurlComponents;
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
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/**
 * A contraption: a free-size piece (the bench's frame size) with any number of key states. Every block of
 * the piece is one of these; which cell of the design it shows is kept in its block entity (a piece can
 * have up to 16 x 16 x 16 cells, too many for a block state property). All blocks share FACING and STATE.
 * Right-click steps to the next state; after the last state the piece runs back to the first. Breaking any
 * block breaks the whole piece; the anchor (cell 0) drops the item.
 *
 * <p>Placement is respectful: every block of the piece must be free.
 */
public class ChiseledContraptionBlock extends HorizontalDirectionalBlock implements EntityBlock, PieceBlock {
    public static final IntegerProperty STATE = IntegerProperty.create("state", 0, Design.Animation.MAX_STATES - 1);

    public ChiseledContraptionBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(STATE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STATE);
    }

    @Override
    public PieceKind kind() {
        return PieceKind.CONTRAPTION;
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

    static int[] ijk(Size s, int cell) {
        int i = cell % s.w(), j = (cell / s.w()) % s.h(), k = cell / (s.w() * s.h());
        return new int[]{i, j, k};
    }

    private static BlockPos offset(BlockState st, int i, int j, int k) {
        int[] o = Orient.cellOffset(i, j, k, front(st));
        return new BlockPos(o[0], o[1], o[2]);
    }

    /** Anchor (cell 0) of the piece this block belongs to. */
    public static BlockPos anchorPos(BlockPos pos, BlockState st, Size size, int cell) {
        int[] c = ijk(size, Math.max(0, Math.min(size.cells() - 1, cell)));
        return pos.subtract(offset(st, c[0], c[1], c[2]));
    }

    static List<PieceCell> cells(BlockState anchor, Size size) {
        List<PieceCell> out = new ArrayList<>(size.cells());
        for (int k = 0; k < size.d(); k++)
            for (int j = 0; j < size.h(); j++)
                for (int i = 0; i < size.w(); i++) {
                    BlockPos o = offset(anchor, i, j, k);
                    out.add(new PieceCell(o.getX(), o.getY(), o.getZ(), anchor, size.index(i, j, k)));
                }
        return out;
    }

    @Override
    public List<PieceCell> pieceCells(BlockState anchor, Design design) {
        return cells(anchor, design == null ? new Size(1, 1, 1) : design.size());
    }

    @Override
    public boolean isAnchor(BlockState state, PieceBlockEntity be) {
        return be.cell() == 0;
    }

    @Override
    public float openAmount(BlockState state, Design design) {
        int n = design == null ? 1 : design.keyStates();
        if (n < 2) return -1;
        return Math.min(state.getValue(STATE), n - 1) / (float) (n - 1);
    }

    @Override
    public BlockState closedState(BlockState state) {
        return state.setValue(STATE, 0);
    }

    private static VoxelGrid<BlockState> grid(Design design, BlockState state, int cell, int frame) {
        int[] c = ijk(design.size(), Math.max(0, Math.min(design.size().cells() - 1, cell)));
        VoxelGrid<BlockState> g = design.cell(frame, c[0], c[1], c[2]);
        return Pieces.withVoxels(g, Orient.toWorld(g.raw(), front(state)));
    }

    private static int frameOf(Design design, BlockState state) {
        return design.stateFrame(Math.min(state.getValue(STATE), design.keyStates() - 1));
    }

    @Override
    public VoxelGrid<BlockState> worldGrid(Design design, BlockState state) {
        return grid(design, state, 0, frameOf(design, state));
    }

    @Override
    public VoxelGrid<BlockState> worldGrid(Design design, BlockState state, PieceBlockEntity be) {
        return grid(design, state, be.cell(), frameOf(design, state));
    }

    @Override
    public VoxelGrid<BlockState> frameGrid(Design design, BlockState state, int frame) {
        return grid(design, state, 0, frame);
    }

    @Override
    public VoxelGrid<BlockState> frameGrid(Design design, PieceCell cell, int frame) {
        return grid(design, cell.state(), Math.max(0, cell.cell()), frame);
    }

    // ------------------------------------------------------------------ placing and breaking

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState st = defaultBlockState().setValue(FACING, ctx.getHorizontalDirection());
        Design d = ctx.getItemInHand().get(UnfurlComponents.DESIGN);
        if (d == null) return null;
        Level level = ctx.getLevel();
        for (PieceCell c : cells(st, d.size())) {
            BlockPos p = ctx.getClickedPos().offset(c.dx(), c.dy(), c.dz());
            if (level.isOutsideBuildHeight(p)) return null;
            if (c.cell() != 0 && !level.getBlockState(p).canBeReplaced(ctx)) return null;
            if (c.cell() != 0 && ctx.getPlayer() != null && !level.mayInteract(ctx.getPlayer(), p)) return null;
        }
        return st;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide()) return;
        Design d = stack.get(UnfurlComponents.DESIGN);
        if (d == null) return;
        List<PieceCell> cells = cells(state, d.size());
        // the others first, all knowing their cell, then the designs (the cascade check needs both)
        for (PieceCell c : cells) {
            BlockPos p = pos.offset(c.dx(), c.dy(), c.dz());
            if (c.cell() != 0) level.setBlock(p, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            if (level.getBlockEntity(p) instanceof PieceBlockEntity be) be.setCell(c.cell());
        }
        for (PieceCell c : cells) {
            if (level.getBlockEntity(pos.offset(c.dx(), c.dy(), c.dz())) instanceof PieceBlockEntity be) be.setDesign(d);
        }
    }

    /** A block whose neighbour in the piece is gone goes too (the rest follows); STATE follows the piece. */
    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction dir,
                                     BlockPos neighborPos, BlockState neighborState, RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof PieceBlockEntity be) || be.design() == null) return state;
        Size size = be.design().size();
        int[] c = ijk(size, be.cell());
        BlockPos rel = neighborPos.subtract(pos);
        for (int a = 0; a < 3; a++) {
            for (int s = -1; s <= 1; s += 2) {
                int ni = c[0] + (a == 0 ? s : 0), nj = c[1] + (a == 1 ? s : 0), nk = c[2] + (a == 2 ? s : 0);
                if (!size.contains(ni, nj, nk)) continue;
                BlockPos o = offset(state, ni, nj, nk).subtract(offset(state, c[0], c[1], c[2]));
                if (!o.equals(rel)) continue;
                boolean ours = neighborState.is(this) && neighborState.getValue(FACING) == state.getValue(FACING)
                        && level.getBlockEntity(neighborPos) instanceof PieceBlockEntity nb
                        && (nb.design() == null || nb.cell() == size.index(ni, nj, nk));
                if (!ours) return Blocks.AIR.defaultBlockState();
                return state.setValue(STATE, neighborState.getValue(STATE));
            }
        }
        return state;
    }

    /** Only the anchor drops the item (the other blocks are removed with it). */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        BlockEntity be = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        return be instanceof PieceBlockEntity pbe && pbe.cell() == 0 ? Pieces.drops(params) : List.of();
    }

    /** All positions of the piece this block belongs to. */
    public List<BlockPos> positions(Level level, BlockPos pos, BlockState st) {
        if (!(level.getBlockEntity(pos) instanceof PieceBlockEntity be) || be.design() == null) return List.of(pos);
        Size size = be.design().size();
        BlockPos a = anchorPos(pos, st, size, be.cell());
        List<BlockPos> out = new ArrayList<>();
        for (PieceCell c : cells(st, size)) out.add(a.offset(c.dx(), c.dy(), c.dz()));
        return out;
    }

    // ------------------------------------------------------------------ states

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof PieceBlockEntity be) || be.design() == null) return InteractionResult.PASS;
        int n = be.design().keyStates();
        if (n < 2) return InteractionResult.PASS;
        setState(level, pos, state, (state.getValue(STATE) + 1) % n);
        return InteractionResult.SUCCESS;
    }

    /** Server: moves the whole piece to key state s. */
    public void setState(Level level, BlockPos pos, BlockState state, int s) {
        if (level.isClientSide() || s == state.getValue(STATE)) return;
        for (BlockPos p : positions(level, pos, state)) {
            BlockState b = level.getBlockState(p);
            if (b.is(this)) level.setBlock(p, b.setValue(STATE, s), Block.UPDATE_CLIENTS);
        }
        level.playSound(null, pos, s != 0 ? BlockSetType.OAK.trapdoorOpen() : BlockSetType.OAK.trapdoorClose(),
                SoundSource.BLOCKS, 1.0f, 0.9f + level.getRandom().nextFloat() * 0.1f);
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
