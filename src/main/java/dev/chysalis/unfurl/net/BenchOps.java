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
            case BenchPayload.MODE -> {
                PieceKind k = PieceKind.byOrdinal(p.arg());
                if (k != bench.mode()) resetAnimation(player, level, p.pos(), bench);
                bench.setMode(k);
            }
            case BenchPayload.SET_STATES -> setLayout(player, level, p.pos(), bench, p.arg(), bench.between());
            case BenchPayload.SET_BETWEEN -> setLayout(player, level, p.pos(), bench, bench.states(), p.arg());
            case BenchPayload.SCRUB -> scrub(player, level, p.pos(), bench, p.arg());
            case BenchPayload.PREV -> prev(player, level, p.pos(), bench);
            case BenchPayload.NEXT -> next(player, level, p.pos(), bench);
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

    // ------------------------------------------------------------------ animation frames

    /** The frame's cells as they are, empty cells allowed (for storing an animation frame). */
    public record Raw(List<VoxelGrid<BlockState>> cells, List<BlockPos> used, Component error) {}

    public static Raw captureRaw(ServerLevel level, BlockPos benchPos, PieceKind kind, ServerPlayer player) {
        BlockState benchState = level.getBlockState(benchPos);
        if (!(benchState.getBlock() instanceof JoineryBenchBlock)) return new Raw(null, List.of(), Component.empty());
        Direction facing = benchState.getValue(JoineryBenchBlock.FACING);
        int front = facing.get2DDataValue();
        List<VoxelGrid<BlockState>> cells = new ArrayList<>();
        for (int n = 0; n < kind.cells(); n++) cells.add(VoxelGrid.empty());
        List<BlockPos> used = new ArrayList<>();
        for (BenchFrame.Cell c : BenchFrame.cells(benchPos, facing, kind)) {
            BlockPos wp = c.pos();
            BlockState st = level.getBlockState(wp);
            if (player != null && !level.mayInteract(player, wp)) return new Raw(null, List.of(), Component.translatable("unfurl.msg.protected"));
            if (st.isAir()) continue;
            VoxelGrid<BlockState> g = ChysalisApi.readBits(level, wp, true);
            if (g == null) {
                Component why = ChysalisApi.whyNotChiselable(level, wp, st, true);
                return new Raw(null, List.of(), Component.translatable("unfurl.msg.cant_use", st.getBlock().getName(),
                        why == null ? Component.empty() : why));
            }
            used.add(wp);
            VoxelGrid<BlockState> canon = VoxelGrid.of(g.palette(), Orient.toCanonical(g.raw(), front));
            canon.normalize();
            cells.set(c.index(), canon);
        }
        return new Raw(cells, used, null);
    }

    /** Puts canonical cells into the build frame (the cells must be empty / air already). */
    static void placeFrame(ServerLevel level, BlockPos benchPos, PieceKind kind, List<VoxelGrid<BlockState>> cells) {
        BlockState benchState = level.getBlockState(benchPos);
        Direction facing = benchState.getValue(JoineryBenchBlock.FACING);
        int front = facing.get2DDataValue();
        for (BenchFrame.Cell c : BenchFrame.cells(benchPos, facing, kind)) {
            VoxelGrid<BlockState> g = cells.get(c.index());
            if (g == null || g.filledCount() == 0) continue;
            if (!level.getBlockState(c.pos()).isAir()) continue; // never overwrite something that isn't ours
            ChysalisApi.writeBits(level, c.pos(), VoxelGrid.of(g.palette(), Orient.toWorld(g.raw(), front)));
        }
    }

    static java.util.Map<BlockState, Integer> counts(List<VoxelGrid<BlockState>> cells) {
        java.util.Map<BlockState, Integer> out = new java.util.LinkedHashMap<>();
        for (VoxelGrid<BlockState> g : cells) {
            int[] c = g.counts();
            for (int m = 1; m < c.length; m++) if (c[m] > 0) out.merge(g.palette().get(m - 1), c[m], Integer::sum);
        }
        return out;
    }

    static List<VoxelGrid<BlockState>> copyOf(List<VoxelGrid<BlockState>> cells) {
        List<VoxelGrid<BlockState>> out = new ArrayList<>();
        for (VoxelGrid<BlockState> g : cells) out.add(g.copy());
        return out;
    }

    /**
     * Shows another frame in the build frame: what is built now is stored as the current frame, the target
     * frame comes out of storage. A frame that was never drawn starts as a copy of the current one (in
     * survival that copy costs its bits, since it becomes real blocks). Returns false (and tells the player)
     * if it can't.
     */
    public static boolean showFrame(ServerPlayer player, ServerLevel level, BlockPos benchPos, JoineryBenchBlockEntity bench, int target) {
        target = Math.max(0, Math.min(bench.frameCount() - 1, target));
        if (target == bench.frame()) return true;
        Raw cur = captureRaw(level, benchPos, bench.mode(), player);
        if (cur.cells() == null) {
            actionBar(player, cur.error());
            return false;
        }
        List<VoxelGrid<BlockState>> next = bench.stored().get(target);
        java.util.Map<BlockState, Integer> cost = null;
        if (next == null) {
            next = copyOf(cur.cells());
            if (ChysalisApi.paysBits(player)) {
                cost = counts(cur.cells());
                Component miss = ChysalisApi.missingBits(player, cost);
                if (miss != null) {
                    actionBar(player, Component.translatable("unfurl.msg.frame_copy_cost", miss));
                    return false;
                }
            }
        }
        for (BlockPos wp : cur.used()) level.setBlock(wp, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        bench.stored().put(bench.frame(), cur.cells());
        bench.stored().remove(target);
        placeFrame(level, benchPos, bench.mode(), next);
        if (cost != null) ChysalisApi.takeBits(player, cost);
        bench.setAnimation(bench.states(), bench.between(), target);
        status(player, bench);
        level.playSound(null, benchPos, net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.6f, 1.2f);
        return true;
    }

    /** Scrub slider: shows absolute frame {@code target} (the client keeps it within one state's span). */
    static void scrub(ServerPlayer player, ServerLevel level, BlockPos pos, JoineryBenchBlockEntity bench, int target) {
        showFrame(player, level, pos, bench, target);
    }

    /** Previous / next state button: back to the start of this state (if between frames) or one state on. */
    public static void step(ServerPlayer player, ServerLevel level, BlockPos pos, JoineryBenchBlockEntity bench, boolean forward) {
        if (forward) next(player, level, pos, bench);
        else prev(player, level, pos, bench);
    }

    static void prev(ServerPlayer player, ServerLevel level, BlockPos pos, JoineryBenchBlockEntity bench) {
        int s = bench.currentState();
        int target = bench.scrub() > 0 ? s : s - 1;
        if (target < 0) {
            status(player, bench);
            return;
        }
        showFrame(player, level, pos, bench, target * (bench.between() + 1));
    }

    static void next(ServerPlayer player, ServerLevel level, BlockPos pos, JoineryBenchBlockEntity bench) {
        int s = bench.currentState() + 1;
        if (s >= bench.states()) {
            status(player, bench);
            return;
        }
        showFrame(player, level, pos, bench, s * (bench.between() + 1));
    }

    /** The bench is broken: stored frames' bits go back to the player (what is built stays as blocks). */
    public static void refundStored(ServerPlayer player, JoineryBenchBlockEntity bench) {
        java.util.Map<BlockState, Integer> refund = new java.util.LinkedHashMap<>();
        for (List<VoxelGrid<BlockState>> f : bench.stored().values()) counts(f).forEach((m, n) -> refund.merge(m, n, Integer::sum));
        bench.stored().clear();
        if (!refund.isEmpty() && ChysalisApi.paysBits(player)) ChysalisApi.giveBits(player, refund);
    }

    /**
     * New number of states / frames between: stored frames keep their place (state s, in-between k);
     * frames that no longer exist are dropped and their bits handed back. If the frame on show would be
     * dropped, its state is shown first.
     */
    static void setLayout(ServerPlayer player, ServerLevel level, BlockPos pos, JoineryBenchBlockEntity bench, int states, int between) {
        states = Math.max(2, Math.min(Design.Animation.MAX_STATES, states));
        between = Math.max(0, Math.min(Design.Animation.MAX_BETWEEN, between));
        if (states == bench.states() && between == bench.between()) return;
        int ob = bench.between();
        int cs = bench.frame() / (ob + 1), ck = bench.frame() % (ob + 1);
        if (cs >= states || ck > between) {
            if (!showFrame(player, level, pos, bench, Math.min(cs, states - 1) * (ob + 1))) return;
            cs = bench.frame() / (ob + 1);
            ck = 0;
        }
        java.util.Map<Integer, List<VoxelGrid<BlockState>>> moved = new java.util.TreeMap<>();
        java.util.Map<BlockState, Integer> refund = new java.util.LinkedHashMap<>();
        for (var e : bench.stored().entrySet()) {
            int s = e.getKey() / (ob + 1), k = e.getKey() % (ob + 1);
            if (s < states && k <= between) moved.put(s * (between + 1) + k, e.getValue());
            else counts(e.getValue()).forEach((m, n) -> refund.merge(m, n, Integer::sum));
        }
        bench.stored().clear();
        bench.stored().putAll(moved);
        if (!refund.isEmpty() && ChysalisApi.paysBits(player)) ChysalisApi.giveBits(player, refund);
        bench.setAnimation(states, between, cs * (between + 1) + ck);
        status(player, bench);
    }

    /** Drops the animation (mode change): stored frames' bits back, frame 0 = what is built now. */
    static void resetAnimation(ServerPlayer player, ServerLevel level, BlockPos pos, JoineryBenchBlockEntity bench) {
        java.util.Map<BlockState, Integer> refund = new java.util.LinkedHashMap<>();
        for (List<VoxelGrid<BlockState>> f : bench.stored().values()) counts(f).forEach((m, n) -> refund.merge(m, n, Integer::sum));
        bench.stored().clear();
        if (!refund.isEmpty() && player != null && ChysalisApi.paysBits(player)) ChysalisApi.giveBits(player, refund);
        bench.setAnimation(bench.states(), bench.between(), 0);
    }

    static void status(ServerPlayer player, JoineryBenchBlockEntity bench) {
        int s = bench.currentState();
        boolean last = s >= bench.states() - 1;
        actionBar(player, Component.translatable(last ? "unfurl.bench.anim_status_last" : "unfurl.bench.anim_status",
                s + 1, bench.states(), bench.scrub(), bench.between() + 1, bench.between()));
    }

    /** Animated craft: every frame (missing in-betweens copied from the frame before), state 0 as the still look. */
    static void craftAnimated(ServerPlayer player, ServerLevel level, BlockPos benchPos, JoineryBenchBlockEntity bench) {
        Raw cur = captureRaw(level, benchPos, bench.mode(), player);
        if (cur.cells() == null) {
            actionBar(player, cur.error());
            return;
        }
        int n = bench.frameCount();
        List<List<VoxelGrid<BlockState>>> frames = new ArrayList<>();
        List<VoxelGrid<BlockState>> last = null;
        for (int f = 0; f < n; f++) {
            List<VoxelGrid<BlockState>> fr = f == bench.frame() ? cur.cells() : bench.stored().get(f);
            if (fr == null) fr = last == null ? null : copyOf(last);
            frames.add(fr);
            if (fr != null) last = fr;
        }
        // frames before the first drawn one: copy the first drawn frame
        List<VoxelGrid<BlockState>> first = null;
        for (List<VoxelGrid<BlockState>> fr : frames) if (fr != null) { first = fr; break; }
        for (int f = 0; f < n; f++) if (frames.get(f) == null) frames.set(f, copyOf(first));
        // frame 0 is also the still look (item icon, placement): every cell needs bits there
        List<BenchFrame.Cell> layout = BenchFrame.cells(benchPos, level.getBlockState(benchPos).getValue(JoineryBenchBlock.FACING), bench.mode());
        for (BenchFrame.Cell c : layout) {
            if (frames.get(0).get(c.index()).filledCount() == 0) {
                actionBar(player, Component.translatable("unfurl.msg.empty_cell_first",
                        Component.translatable("unfurl.cell." + bench.mode().id() + "." + c.index())));
                return;
            }
        }
        for (int st = 0; st < bench.states(); st++) {
            int bits = 0;
            for (VoxelGrid<BlockState> g : frames.get(st * (bench.between() + 1))) bits += g.filledCount();
            if (bits == 0) {
                actionBar(player, Component.translatable("unfurl.msg.empty_state", st + 1));
                return;
            }
        }
        Design design = new Design(bench.mode(), frames.get(0),
                new Design.Animation(bench.states(), bench.between(), frames));
        for (BlockPos wp : cur.used()) level.setBlock(wp, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        bench.stored().clear();
        bench.setAnimation(bench.states(), bench.between(), 0);
        ItemStack out = Pieces.stackOf(design);
        if (!player.getInventory().add(out)) dropAt(player, out);
        level.playSound(null, benchPos, SoundType.WOOD.getPlaceSound(), SoundSource.BLOCKS, 1.0f, 0.8f);
        actionBar(player, Component.translatable("unfurl.msg.crafted_anim", out.getHoverName(), bench.states(), n));
    }

    /**
     * Turns the frame's contents into a design item. The blocks are used up: their bits now live in the
     * design (breaking the placed piece gives the item back, not bits).
     */
    static void craft(ServerPlayer player, ServerLevel level, BlockPos benchPos, JoineryBenchBlockEntity bench) {
        if (!player.mayBuild()) return;
        if (bench.animating()) {
            craftAnimated(player, level, benchPos, bench);
            return;
        }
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

    static void actionBar(net.minecraft.world.entity.player.Player player, Component msg) {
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
