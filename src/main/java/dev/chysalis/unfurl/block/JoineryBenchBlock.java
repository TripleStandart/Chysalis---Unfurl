package dev.chysalis.unfurl.block;

import dev.chysalis.unfurl.UnfurlHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The Joinery Bench. Build a door, trapdoor or bed life-size in the frame on top of it with the normal
 * Chysalis tools, then press Craft in the bench screen: the frame's blocks become one design item.
 * The bench faces the player who placed it; the frame is laid out from that player's point of view.
 * The lever on its front switches between menu mode (right-click opens the screen) and building mode
 * (right-clicks reach the item in hand, so you can build on top of the bench).
 */
public class JoineryBenchBlock extends HorizontalDirectionalBlock implements EntityBlock {
    /**
     * Mode switch (the lever on the front): false = menu mode (right-click opens the bench screen),
     * true = building mode (right-clicks go to the item in hand, so blocks, bits and tools work on the
     * bench's top; the screen stays closed).
     */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty BUILDING =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("building");

    /** Lever area on the front face in model pixels (x along the face from its left as modelled, y up). */
    private static final double LEVER_X0 = 10.5, LEVER_X1 = 14.5, LEVER_Y0 = 4.5, LEVER_Y1 = 13.5;

    public JoineryBenchBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH).setValue(BUILDING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, BUILDING);
    }

    /** True if the click hit the lever on the front face. */
    static boolean onLever(BlockState state, BlockPos pos, BlockHitResult hit) {
        net.minecraft.core.Direction front = state.getValue(FACING);
        if (hit.getDirection() != front) return false;
        net.minecraft.world.phys.Vec3 p = hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
        // the model's +x axis points to FACING's clockwise neighbour (blockstate y-rotation)
        net.minecraft.core.Direction ax = front.getClockWise();
        double u = ((p.x - 0.5) * ax.getStepX() + (p.z - 0.5) * ax.getStepZ() + 0.5) * 16, v = p.y * 16;
        return u >= LEVER_X0 && u <= LEVER_X1 && v >= LEVER_Y0 && v <= LEVER_Y1;
    }

    private static InteractionResult flip(BlockState state, Level level, BlockPos pos, Player player) {
        if (!level.isClientSide()) {
            BlockState next = state.cycle(BUILDING);
            level.setBlock(pos, next, Block.UPDATE_ALL);
            level.playSound(null, pos, net.minecraft.sounds.SoundEvents.LEVER_CLICK, net.minecraft.sounds.SoundSource.BLOCKS,
                    0.3f, next.getValue(BUILDING) ? 0.6f : 0.5f);
            if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
                sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket(
                        net.minecraft.network.chat.Component.translatable(
                                next.getValue(BUILDING) ? "unfurl.bench.mode_build" : "unfurl.bench.mode_menu")));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level level, BlockPos pos,
                                          Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (onLever(state, pos, hit)) return flip(state, level, pos, player);
        // building mode: the item in hand acts (places blocks on the bench, Chysalis tools ...)
        if (state.getValue(BUILDING)) return InteractionResult.PASS;
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new JoineryBenchBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (onLever(state, pos, hit)) return flip(state, level, pos, player);
        if (state.getValue(BUILDING)) return InteractionResult.PASS;
        if (level.isClientSide()) UnfurlHooks.openBench.accept(pos);
        return InteractionResult.SUCCESS;
    }
}
