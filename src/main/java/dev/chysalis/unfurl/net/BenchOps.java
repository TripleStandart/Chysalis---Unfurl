package dev.chysalis.unfurl.net;

import dev.chysalis.api.ChysalisApi;
import dev.chysalis.unfurl.block.BenchFrame;
import dev.chysalis.unfurl.block.JoineryBenchBlock;
import dev.chysalis.unfurl.block.JoineryBenchBlockEntity;
import dev.chysalis.unfurl.block.Pieces;
import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.design.Orient;
import dev.chysalis.unfurl.design.PieceKind;
import dev.chysalis.voxel.VoxelGrid;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Server side of the Joinery Bench screen. */
public final class BenchOps {
    private static final double MAX_DIST = 8.0;

    private BenchOps() {}

    public static void handle(ServerPlayer player, BenchPayload p) {
        if (player.isSpectator()) return;
        ServerLevel level = (ServerLevel) player.level();
        if (player.getEyePosition().distanceToSqr(Vec3.atCenterOf(p.pos())) > MAX_DIST * MAX_DIST) return;
        if (!(level.getBlockEntity(p.pos()) instanceof JoineryBenchBlockEntity bench)) return;
        switch (p.op()) {
            case BenchPayload.MODE -> bench.setMode(PieceKind.byOrdinal(p.arg()));
            case BenchPayload.TOGGLE_FRAME -> bench.setShowFrame(!bench.showFrame());
            case BenchPayload.CRAFT -> craft(player, level, p.pos(), bench);
            default -> {}
        }
    }

    /** Result of reading a bench frame: a design and the blocks it used, or an error to show. */
    public record Capture(Design design, List<BlockPos> used, Component error) {
        static Capture fail(Component error) {
            return new Capture(null, List.of(), error);
        }
    }

    /**
     * Reads the frame into a design. Each cell may hold a chiseled block, a plain chiselable block (full,
     * slab, stair...) or air, but no cell may end up empty. player: for protection checks (null = none).
     */
    public static Capture capture(ServerLevel level, BlockPos benchPos, PieceKind kind, ServerPlayer player) {
        BlockState benchState = level.getBlockState(benchPos);
        if (!(benchState.getBlock() instanceof JoineryBenchBlock)) return Capture.fail(Component.empty());
        Direction facing = benchState.getValue(JoineryBenchBlock.FACING);
        int front = facing.get2DDataValue();

        List<VoxelGrid<BlockState>> cells = new ArrayList<>();
        for (int n = 0; n < kind.cells(); n++) cells.add(null);
        List<BlockPos> used = new ArrayList<>();
        for (BenchFrame.Cell c : BenchFrame.cells(benchPos, facing, kind)) {
            BlockPos wp = c.pos();
            BlockState st = level.getBlockState(wp);
            if (player != null && !level.mayInteract(player, wp)) {
                return Capture.fail(Component.translatable("unfurl.msg.protected"));
            }
            VoxelGrid<BlockState> g;
            if (st.isAir()) {
                g = VoxelGrid.empty();
            } else {
                g = ChysalisApi.readBits(level, wp, true);
                if (g == null) {
                    Component why = ChysalisApi.whyNotChiselable(level, wp, st, true);
                    return Capture.fail(Component.translatable("unfurl.msg.cant_use", st.getBlock().getName(),
                            why == null ? Component.empty() : why));
                }
                used.add(wp);
            }
            VoxelGrid<BlockState> canon = VoxelGrid.of(g.palette(), Orient.toCanonical(g.raw(), front));
            if (canon.normalize() == 0) {
                return Capture.fail(Component.translatable("unfurl.msg.empty_cell",
                        Component.translatable("unfurl.cell." + kind.id() + "." + c.index())));
            }
            cells.set(c.index(), canon);
        }
        return new Capture(new Design(kind, cells), used, null);
    }

    /**
     * Turns the frame's contents into a design item. The blocks are used up: their bits now live in the
     * design (breaking the placed piece gives the item back, not bits).
     */
    static void craft(ServerPlayer player, ServerLevel level, BlockPos benchPos, JoineryBenchBlockEntity bench) {
        if (!player.mayBuild()) return;
        Capture cap = capture(level, benchPos, bench.mode(), player);
        if (cap.design() == null) {
            actionBar(player, cap.error());
            return;
        }
        for (BlockPos wp : cap.used()) level.setBlock(wp, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        ItemStack out = Pieces.stackOf(cap.design());
        if (!player.getInventory().add(out)) dropAt(player, out);
        level.playSound(null, benchPos, SoundType.WOOD.getPlaceSound(), SoundSource.BLOCKS, 1.0f, 0.8f);
        actionBar(player, Component.translatable("unfurl.msg.crafted", out.getHoverName()));
    }

    private static void actionBar(net.minecraft.world.entity.player.Player player, Component msg) {
        if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
            sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket(msg));
        }
    }

    private static void dropAt(net.minecraft.world.entity.player.Player player, net.minecraft.world.item.ItemStack stack) {
        var e = new net.minecraft.world.entity.item.ItemEntity(player.level(), player.getX(), player.getY() + 0.5, player.getZ(), stack);
        e.setNoPickUpDelay();
        player.level().addFreshEntity(e);
    }
}
