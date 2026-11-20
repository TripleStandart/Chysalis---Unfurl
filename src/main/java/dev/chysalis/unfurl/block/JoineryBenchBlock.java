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
 * (right-clicks reach the item in hand, so you can build on top of the bench). The sliders and buttons
 * ({@link BenchControls}) set up and step through animation frames.
 */
public class JoineryBenchBlock extends HorizontalDirectionalBlock implements EntityBlock, dev.chysalis.api.ToolTarget {
    /**
     * Mode switch (the lever on the front): false = menu mode (right-click opens the bench screen),
     * true = building mode (right-clicks go to the item in hand, so blocks, bits and tools work on the
     * bench's top; the screen stays closed).
     */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty BUILDING =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("building");

    public JoineryBenchBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH).setValue(BUILDING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, BUILDING);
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
        InteractionResult r = control(state, level, pos, player, hit);
        if (r != null) return r;
        // building mode: the item in hand acts (places blocks on the bench, Chysalis tools ...)
        if (state.getValue(BUILDING)) return InteractionResult.PASS;
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    /**
     * Chysalis tools work on the bench in building mode (bits go onto its top, into the build frame),
     * except on the controls, which keep their click.
     */
    @Override
    public boolean acceptsChysalisTools(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, BlockHitResult hit) {
        return state.getValue(BUILDING) && BenchControls.at(state, pos, hit) == null;
    }

    /** Lever, buttons and sliders; null if the click missed them. */
    private static InteractionResult control(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BenchControls.Hit h = BenchControls.at(state, pos, hit);
        if (h == null) return null;
        switch (h.control()) {
            case LEVER -> {
                return flip(state, level, pos, player);
            }
            case TWEEN -> {
                if (!level.isClientSide() && player instanceof net.minecraft.server.level.ServerPlayer sp
                        && sp.mayBuild() && level.getBlockEntity(pos) instanceof JoineryBenchBlockEntity be) {
                    dev.chysalis.unfurl.net.BenchOps.tween(sp, (net.minecraft.server.level.ServerLevel) level, pos, be);
                }
                level.playSound(player, pos, net.minecraft.sounds.SoundEvents.STONE_BUTTON_CLICK_ON,
                        net.minecraft.sounds.SoundSource.BLOCKS, 0.3f, 1.6f);
                return InteractionResult.SUCCESS;
            }
            case PREV, NEXT -> {
                if (!level.isClientSide() && player instanceof net.minecraft.server.level.ServerPlayer sp
                        && sp.mayBuild() && level.getBlockEntity(pos) instanceof JoineryBenchBlockEntity be) {
                    dev.chysalis.unfurl.net.BenchOps.step(sp, (net.minecraft.server.level.ServerLevel) level, pos, be,
                            h.control() == BenchControls.Control.NEXT);
                }
                level.playSound(player, pos, net.minecraft.sounds.SoundEvents.STONE_BUTTON_CLICK_ON,
                        net.minecraft.sounds.SoundSource.BLOCKS, 0.3f, 1.4f);
                return InteractionResult.SUCCESS;
            }
            default -> {
                // sliders: the client grabs the knob and drags it (view locked); values arrive as payloads
                if (level.isClientSide()) UnfurlHooks.grabSlider.accept(pos, h);
                return InteractionResult.SUCCESS;
            }
        }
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
        InteractionResult r = control(state, level, pos, player, hit);
        if (r != null) return r;
        if (state.getValue(BUILDING)) return InteractionResult.PASS;
        if (level.isClientSide()) UnfurlHooks.openBench.accept(pos);
        return InteractionResult.SUCCESS;
    }

    /** Breaking the bench hands back the bits of stored animation frames. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && player instanceof net.minecraft.server.level.ServerPlayer sp
                && level.getBlockEntity(pos) instanceof JoineryBenchBlockEntity be) {
            dev.chysalis.unfurl.net.BenchOps.refundStored(sp, be);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
}
