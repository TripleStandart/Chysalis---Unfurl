package dev.chysalis.unfurl.net;

import dev.chysalis.api.ChysalisApi;
import dev.chysalis.unfurl.block.BenchFrame;
import dev.chysalis.unfurl.block.JoineryBenchBlock;
import dev.chysalis.unfurl.block.JoineryBenchBlockEntity;
import dev.chysalis.unfurl.block.Pieces;
import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.design.Orient;
import dev.chysalis.unfurl.design.PieceKind;
import dev.chysalis.unfurl.design.Size;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
                if (!BenchFrame.attached(bench.frameSize(), bench.offset())) bench.setOffset(BenchFrame.Offset.ZERO);
            }
            case BenchPayload.MOVE_FRAME -> moveFrame(player, level, p.pos(), bench, p.arg());
            case BenchPayload.SET_SIZE -> setSize(player, level, p.pos(), bench, Size.unpack(p.arg()));
            case BenchPayload.ADD_STATE -> addState(player, level, p.pos(), bench);
            case BenchPayload.REMOVE_STATE -> removeState(player, level, p.pos(), bench);
            case BenchPayload.SET_STATES -> setLayout(player, level, p.pos(), bench, p.arg(), bench.between());
            case BenchPayload.SET_BETWEEN -> setLayout(player, level, p.pos(), bench, bench.states(), p.arg());
            case BenchPayload.SCRUB -> scrub(player, level, p.pos(), bench, p.arg());
            case BenchPayload.PREV -> prev(player, level, p.pos(), bench);
            case BenchPayload.NEXT -> next(player, level, p.pos(), bench);
            case BenchPayload.TWEEN -> tween(player, level, p.pos(), bench);
            case BenchPayload.TOGGLE_FRAME -> bench.setShowFrame(!bench.showFrame());
            case BenchPayload.SET_MOTION -> bench.setMotion(dev.chysalis.unfurl.design.Motion.unpack(p.arg()));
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
        return capture(level, benchPos, kind, Size.of(kind), BenchFrame.Offset.ZERO, player);
    }

    public static Capture capture(ServerLevel level, BlockPos benchPos, JoineryBenchBlockEntity bench, ServerPlayer player) {
        return capture(level, benchPos, bench.mode(), bench.frameSize(), bench.offset(), player);
    }

    public static Capture capture(ServerLevel level, BlockPos benchPos, PieceKind kind, Size size, BenchFrame.Offset off,
                                  ServerPlayer player) {
        BlockState benchState = level.getBlockState(benchPos);
        if (!(benchState.getBlock() instanceof JoineryBenchBlock)) return Capture.fail(Component.empty());
        Direction facing = benchState.getValue(JoineryBenchBlock.FACING);
        int front = facing.get2DDataValue();

        List<VoxelGrid<BlockState>> cells = new ArrayList<>();
        for (int n = 0; n < size.cells(); n++) cells.add(null);
        List<BlockPos> used = new ArrayList<>();
        for (BenchFrame.Cell c : BenchFrame.cells(benchPos, facing, size, off)) {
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
            if (canon.normalize() == 0 && !kind.resizable()) {
                return Capture.fail(Component.translatable("unfurl.msg.empty_cell", cellName(kind, size, c.index())));
            }
            cells.set(c.index(), canon);
        }
        if (kind.resizable() && used.isEmpty()) return Capture.fail(Component.translatable("unfurl.msg.empty_frame"));
        return new Capture(new Design(kind, cells, null, null, size), used, null);
    }

    // ------------------------------------------------------------------ animation frames

    /** The frame's cells as they are, empty cells allowed (for storing an animation frame). */
    public record Raw(List<VoxelGrid<BlockState>> cells, List<BlockPos> used, Component error) {}

    public static Raw captureRaw(ServerLevel level, BlockPos benchPos, JoineryBenchBlockEntity bench, ServerPlayer player) {
        BlockState benchState = level.getBlockState(benchPos);
        if (!(benchState.getBlock() instanceof JoineryBenchBlock)) return new Raw(null, List.of(), Component.empty());
        Direction facing = benchState.getValue(JoineryBenchBlock.FACING);
        int front = facing.get2DDataValue();
        Size size = bench.frameSize();
        List<VoxelGrid<BlockState>> cells = new ArrayList<>();
        for (int n = 0; n < size.cells(); n++) cells.add(VoxelGrid.empty());
        List<BlockPos> used = new ArrayList<>();
        for (BenchFrame.Cell c : BenchFrame.cells(benchPos, facing, size, bench.offset())) {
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
    static void placeFrame(ServerLevel level, BlockPos benchPos, JoineryBenchBlockEntity bench, List<VoxelGrid<BlockState>> cells) {
        BlockState benchState = level.getBlockState(benchPos);
        Direction facing = benchState.getValue(JoineryBenchBlock.FACING);
        int front = facing.get2DDataValue();
        for (BenchFrame.Cell c : BenchFrame.cells(benchPos, facing, bench.frameSize(), bench.offset())) {
            if (c.index() >= cells.size()) continue;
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
     * Bit accounting of an animation. It is one object in poses, worth per material the most any frame uses
     * ({@link Design#maxCounts}). The frame in the world was paid with the normal Chysalis tools; the bench's
     * pool holds the bits the stored frames need beyond it. After a change, the pool must be
     * value(all frames) - bits(frame in the world now); the difference to what is held is charged or
     * refunded. Returns false (nothing changed, player told) if the player can't pay.
     *
     * @param value   value of all frames after the change
     * @param removed bits taken out of the world by the change (they go into the bench)
     * @param shown   bits of the frame in the world after the change
     */
    static boolean settle(ServerPlayer player, JoineryBenchBlockEntity bench, Map<BlockState, Integer> value,
                          Map<BlockState, Integer> removed, Map<BlockState, Integer> shown) {
        Map<BlockState, Integer> held = new LinkedHashMap<>(bench.pool());
        removed.forEach((m, n) -> held.merge(m, n, Integer::sum));
        shown.forEach((m, n) -> held.merge(m, -n, Integer::sum));
        Map<BlockState, Integer> need = new LinkedHashMap<>();
        value.forEach((m, n) -> need.merge(m, n, Integer::sum));
        shown.forEach((m, n) -> need.merge(m, -n, Integer::sum));
        need.replaceAll((m, n) -> Math.max(0, n));
        Map<BlockState, Integer> charge = new LinkedHashMap<>(), refund = new LinkedHashMap<>();
        java.util.Set<BlockState> keys = new java.util.LinkedHashSet<>(need.keySet());
        keys.addAll(held.keySet());
        for (BlockState m : keys) {
            int d = need.getOrDefault(m, 0) - held.getOrDefault(m, 0);
            if (d > 0) charge.put(m, d);
            else if (d < 0) refund.put(m, -d);
        }
        boolean pays = player != null && ChysalisApi.paysBits(player);
        if (pays && !charge.isEmpty()) {
            Component miss = ChysalisApi.missingBits(player, charge);
            if (miss != null) {
                actionBar(player, Component.translatable("unfurl.msg.frame_copy_cost", miss));
                return false;
            }
            ChysalisApi.takeBits(player, charge);
        }
        if (pays && !refund.isEmpty()) ChysalisApi.giveBits(player, refund);
        need.values().removeIf(n -> n <= 0);
        bench.setPool(need);
        return true;
    }

    /** All frames of the bench with the world frame (cells) in its place. */
    static java.util.Collection<List<VoxelGrid<BlockState>>> allFrames(JoineryBenchBlockEntity bench, List<VoxelGrid<BlockState>> world) {
        Map<Integer, List<VoxelGrid<BlockState>>> all = new java.util.TreeMap<>(bench.stored());
        all.put(bench.frame(), world);
        return all.values();
    }

    /**
     * Shows another frame in the build frame: what is built now is stored as the current frame, the target
     * frame comes out of storage. A frame that was never drawn starts as a copy of the current one (free:
     * it adds no material to the animation). Returns false (and tells the player) if it can't.
     */
    public static boolean showFrame(ServerPlayer player, ServerLevel level, BlockPos benchPos, JoineryBenchBlockEntity bench, int target) {
        target = Math.max(0, Math.min(bench.frameCount() - 1, target));
        if (target == bench.frame()) return true;
        Raw cur = captureRaw(level, benchPos, bench, player);
        if (cur.cells() == null) {
            actionBar(player, cur.error());
            return false;
        }
        List<VoxelGrid<BlockState>> next = bench.stored().get(target);
        if (next == null) next = copyOf(cur.cells());
        List<List<VoxelGrid<BlockState>>> frames = new ArrayList<>(allFrames(bench, cur.cells()));
        frames.add(next);
        if (!settle(player, bench, Design.maxCounts(frames), counts(cur.cells()), counts(next))) return false;
        for (BlockPos wp : cur.used()) level.setBlock(wp, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        bench.stored().put(bench.frame(), cur.cells());
        bench.stored().remove(target);
        placeFrame(level, benchPos, bench, next);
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

    /**
     * Tweening: fills every in-between frame from the states around it ({@link dev.chysalis.unfurl.design.Tween}).
     * States are kept; in-between frames are replaced (also hand-drawn ones). If an in-between frame is on
     * show, its state is shown first. Settles the bits like any other change.
     */
    public static void tween(ServerPlayer player, ServerLevel level, BlockPos pos, JoineryBenchBlockEntity bench) {
        int b = bench.between();
        if (b == 0) {
            actionBar(player, Component.translatable("unfurl.msg.tween_none"));
            return;
        }
        int s = bench.currentState();
        if (bench.frame() != s * (b + 1) && !showFrame(player, level, pos, bench, s * (b + 1))) return;
        Raw cur = captureRaw(level, pos, bench, player);
        if (cur.cells() == null) {
            actionBar(player, cur.error());
            return;
        }
        List<List<VoxelGrid<BlockState>>> keys = new ArrayList<>();
        List<VoxelGrid<BlockState>> last = null;
        Map<Integer, List<VoxelGrid<BlockState>>> made = new java.util.TreeMap<>();
        for (int st = 0; st < bench.states(); st++) {
            int f = st * (b + 1);
            List<VoxelGrid<BlockState>> fr = f == bench.frame() ? cur.cells() : bench.stored().get(f);
            if (fr == null) {
                fr = copyOf(last != null ? last : cur.cells());
                made.put(f, fr); // a state never drawn: keep the copy it was tweened from
            }
            keys.add(fr);
            last = fr;
        }
        for (int st = 0; st + 1 < bench.states(); st++) {
            var mid = dev.chysalis.unfurl.design.Tweening.between(bench.frameSize(), bench.mode().sliding(), keys.get(st), keys.get(st + 1), b);
            for (int k = 0; k < mid.size(); k++) made.put(st * (b + 1) + 1 + k, mid.get(k));
        }
        Map<Integer, List<VoxelGrid<BlockState>>> all = new java.util.TreeMap<>(bench.stored());
        all.putAll(made);
        all.put(bench.frame(), cur.cells());
        Map<BlockState, Integer> w = counts(cur.cells());
        if (!settle(player, bench, Design.maxCounts(all.values()), w, w)) return;
        bench.stored().putAll(made);
        bench.setChanged();
        actionBar(player, Component.translatable("unfurl.msg.tweened", (bench.states() - 1) * b));
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8f, 1.2f);
    }

    /** The bench is broken: stored frames' bits go back to the player (what is built stays as blocks). */
    public static void refundStored(ServerPlayer player, JoineryBenchBlockEntity bench) {
        Map<BlockState, Integer> refund = new LinkedHashMap<>(bench.pool());
        bench.stored().clear();
        bench.setPool(Map.of());
        if (!refund.isEmpty() && player != null && ChysalisApi.paysBits(player)) ChysalisApi.giveBits(player, refund);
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
        Raw cur = captureRaw(level, pos, bench, player);
        if (cur.cells() == null) {
            actionBar(player, cur.error());
            return;
        }
        java.util.Map<Integer, List<VoxelGrid<BlockState>>> moved = new java.util.TreeMap<>();
        for (var e : bench.stored().entrySet()) {
            int s = e.getKey() / (ob + 1), k = e.getKey() % (ob + 1);
            if (s < states && k <= between) moved.put(s * (between + 1) + k, e.getValue());
        }
        List<List<VoxelGrid<BlockState>>> frames = new ArrayList<>(moved.values());
        frames.add(cur.cells());
        Map<BlockState, Integer> w = counts(cur.cells());
        // dropping frames never costs (the value can only fall), so this can't fail
        settle(player, bench, Design.maxCounts(frames), w, w);
        bench.stored().clear();
        bench.stored().putAll(moved);
        bench.setAnimation(states, between, cs * (between + 1) + ck);
        status(player, bench);
    }

    /** Drops the animation (mode change): stored frames' bits back, frame 0 = what is built now. */
    static void resetAnimation(ServerPlayer player, ServerLevel level, BlockPos pos, JoineryBenchBlockEntity bench) {
        refundStored(player, bench);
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
        Raw cur = captureRaw(level, benchPos, bench, player);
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
        if (!bench.mode().resizable()) {
            for (BenchFrame.Cell c : bench.frameCells()) {
                if (frames.get(0).get(c.index()).filledCount() == 0) {
                    actionBar(player, Component.translatable("unfurl.msg.empty_cell_first",
                            cellName(bench.mode(), bench.frameSize(), c.index())));
                    return;
                }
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
                new Design.Animation(bench.states(), bench.between(), frames), bench.motion(), bench.frameSize());
        // the design takes the world frame and the pool; settle so it holds exactly its value
        if (!settle(player, bench, design.value(), Map.of(), counts(cur.cells()))) return;
        bench.setPool(Map.of());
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
        Capture cap = capture(level, benchPos, bench, player);
        if (cap.design() == null) {
            actionBar(player, cap.error());
            return;
        }
        for (BlockPos wp : cap.used()) level.setBlock(wp, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        ItemStack out = Pieces.stackOf(dev.chysalis.unfurl.design.Sliding.withDerivedOpen(cap.design().withMotion(bench.motion())));
        if (!player.getInventory().add(out)) dropAt(player, out);
        level.playSound(null, benchPos, SoundType.WOOD.getPlaceSound(), SoundSource.BLOCKS, 1.0f, 0.8f);
        actionBar(player, Component.translatable("unfurl.msg.crafted", out.getHoverName()));
    }

    /** Name of a frame cell for messages: "Lower half" for a door, "cell 2, 1, 1" in a contraption frame. */
    public static Component cellName(PieceKind kind, Size size, int index) {
        if (!kind.resizable()) return Component.translatable("unfurl.cell." + kind.id() + "." + index);
        int i = index % size.w(), j = (index / size.w()) % size.h(), k = index / (size.w() * size.h());
        return Component.translatable("unfurl.cell.contraption", i + 1, j + 1, k + 1);
    }

    // ------------------------------------------------------------------ frame position and size

    /** Something in the way of the frame: false if p can't be taken (the player is told). */
    private static boolean free(ServerPlayer player, ServerLevel level, BlockPos p) {
        if (!level.mayInteract(player, p) || level.isOutsideBuildHeight(p)) {
            actionBar(player, Component.translatable("unfurl.msg.protected"));
            return false;
        }
        BlockState st = level.getBlockState(p);
        if (st.isAir() || st.canBeReplaced()) return true;
        actionBar(player, Component.translatable("unfurl.msg.frame_blocked", st.getBlock().getName()));
        return false;
    }

    /** What a frame cell holds while the frame moves: a plain block state or the bits of a chiseled block. */
    private record Moving(int index, BlockState state, VoxelGrid<BlockState> bits) {}

    /**
     * Moves the frame one block along a canonical axis, its contents with it. The frame must stay attached
     * to the bench and the cells it moves into must be free.
     */
    static void moveFrame(ServerPlayer player, ServerLevel level, BlockPos pos, JoineryBenchBlockEntity bench, int dir) {
        if (!player.mayBuild() || dir < 0 || dir > 5) return;
        Size size = bench.frameSize();
        BenchFrame.Offset from = bench.offset(), to = from.plus(dir / 2, dir % 2 == 0 ? 1 : -1);
        if (!BenchFrame.attached(size, to)) {
            actionBar(player, Component.translatable("unfurl.msg.frame_detached"));
            return;
        }
        Direction facing = level.getBlockState(pos).getValue(JoineryBenchBlock.FACING);
        List<BenchFrame.Cell> a = BenchFrame.cells(pos, facing, size, from), b = BenchFrame.cells(pos, facing, size, to);
        java.util.Set<BlockPos> old = new java.util.HashSet<>();
        for (BenchFrame.Cell c : a) old.add(c.pos());
        for (BenchFrame.Cell c : b) if (!old.contains(c.pos()) && !free(player, level, c.pos())) return;
        List<Moving> moving = new ArrayList<>();
        for (BenchFrame.Cell c : a) {
            BlockState st = level.getBlockState(c.pos());
            if (st.isAir()) continue;
            if (!level.mayInteract(player, c.pos())) {
                actionBar(player, Component.translatable("unfurl.msg.protected"));
                return;
            }
            if (ChysalisApi.isChiseled(st)) {
                VoxelGrid<BlockState> g = ChysalisApi.readBits(level, c.pos(), true);
                if (g == null) {
                    actionBar(player, Component.translatable("unfurl.msg.cant_move", st.getBlock().getName()));
                    return;
                }
                moving.add(new Moving(c.index(), null, g));
            } else if (!st.hasBlockEntity()) {
                moving.add(new Moving(c.index(), st, null));
            } else {
                actionBar(player, Component.translatable("unfurl.msg.cant_move", st.getBlock().getName()));
                return;
            }
        }
        for (BenchFrame.Cell c : b) {
            if (!old.contains(c.pos()) && !level.getBlockState(c.pos()).isAir()) level.destroyBlock(c.pos(), true, player);
        }
        for (Moving m : moving) level.setBlock(a.get(m.index()).pos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        for (Moving m : moving) {
            BlockPos t = b.get(m.index()).pos();
            if (m.state() != null) level.setBlock(t, m.state(), Block.UPDATE_ALL);
            else ChysalisApi.writeBits(level, t, m.bits());
        }
        bench.setOffset(to);
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.25f, 1.6f);
    }

    /**
     * Contraption frame size. Cells added must be free, cells dropped must be empty (in the world and in
     * every stored frame); the frame must stay attached to the bench and within the server's limit.
     */
    static void setSize(ServerPlayer player, ServerLevel level, BlockPos pos, JoineryBenchBlockEntity bench, Size want) {
        if (!player.mayBuild() || !bench.mode().resizable()) return;
        Size cur = bench.frameSize();
        if (want.equals(cur)) return;
        int max = dev.chysalis.unfurl.UnfurlConfig.maxFrameSize();
        if (want.w() > max || want.h() > max || want.d() > max) {
            actionBar(player, Component.translatable("unfurl.msg.frame_too_big", max));
            return;
        }
        if (!BenchFrame.attached(want, bench.offset())) {
            actionBar(player, Component.translatable("unfurl.msg.frame_detached"));
            return;
        }
        Direction facing = level.getBlockState(pos).getValue(JoineryBenchBlock.FACING);
        java.util.Set<BlockPos> oldPos = new java.util.HashSet<>(), newPos = new java.util.HashSet<>();
        for (BenchFrame.Cell c : BenchFrame.cells(pos, facing, cur, bench.offset())) oldPos.add(c.pos());
        List<BenchFrame.Cell> next = BenchFrame.cells(pos, facing, want, bench.offset());
        for (BenchFrame.Cell c : next) newPos.add(c.pos());
        for (BlockPos p : oldPos) {
            if (!newPos.contains(p) && !level.getBlockState(p).isAir()) {
                actionBar(player, Component.translatable("unfurl.msg.resize_not_empty"));
                return;
            }
        }
        for (BlockPos p : newPos) if (!oldPos.contains(p) && !free(player, level, p)) return;
        // stored frames: same cells under the new indexing; refused if a dropped cell has bits in any frame
        Map<Integer, List<VoxelGrid<BlockState>>> remapped = new java.util.TreeMap<>();
        for (var e : bench.stored().entrySet()) {
            List<VoxelGrid<BlockState>> f = remap(e.getValue(), cur, want);
            if (f == null) {
                actionBar(player, Component.translatable("unfurl.msg.resize_frames"));
                return;
            }
            remapped.put(e.getKey(), f);
        }
        for (BlockPos p : newPos) {
            if (!oldPos.contains(p) && !level.getBlockState(p).isAir()) level.destroyBlock(p, true, player);
        }
        bench.stored().clear();
        bench.stored().putAll(remapped);
        bench.setContraptionSize(want);
    }

    /** A frame's cells for another frame size, or null if a cell that would be dropped holds bits. */
    static List<VoxelGrid<BlockState>> remap(List<VoxelGrid<BlockState>> cells, Size from, Size to) {
        List<VoxelGrid<BlockState>> out = new ArrayList<>();
        for (int n = 0; n < to.cells(); n++) out.add(VoxelGrid.empty());
        for (int k = 0; k < from.d(); k++)
            for (int j = 0; j < from.h(); j++)
                for (int i = 0; i < from.w(); i++) {
                    int idx = from.index(i, j, k);
                    VoxelGrid<BlockState> g = idx < cells.size() ? cells.get(idx) : null;
                    if (g == null) continue;
                    if (to.contains(i, j, k)) out.set(to.index(i, j, k), g);
                    else if (g.filledCount() > 0) return null;
                }
        return out;
    }

    // ------------------------------------------------------------------ adding / removing states

    /**
     * Inserts a state right after the current one, as a copy of it, and shows the copy (copies are free).
     * The frames between the current state and the next one now lead from the copy to the next state.
     */
    static void addState(ServerPlayer player, ServerLevel level, BlockPos pos, JoineryBenchBlockEntity bench) {
        if (!player.mayBuild()) return;
        if (bench.states() >= Design.Animation.MAX_STATES) {
            actionBar(player, Component.translatable("unfurl.msg.states_max", Design.Animation.MAX_STATES));
            return;
        }
        int b = bench.between(), s = bench.currentState(), step = b + 1;
        if (bench.scrub() != 0 && !showFrame(player, level, pos, bench, s * step)) return;
        Raw cur = captureRaw(level, pos, bench, player);
        if (cur.cells() == null) {
            actionBar(player, cur.error());
            return;
        }
        Map<Integer, List<VoxelGrid<BlockState>>> moved = new java.util.TreeMap<>();
        for (var e : bench.stored().entrySet()) {
            int fs = e.getKey() / step, k = e.getKey() % step;
            moved.put(fs > s || (fs == s && k > 0) ? e.getKey() + step : e.getKey(), e.getValue());
        }
        moved.put(s * step, cur.cells()); // the original stays as state s; the world now shows the copy
        List<List<VoxelGrid<BlockState>>> frames = new ArrayList<>(moved.values());
        frames.add(cur.cells());
        Map<BlockState, Integer> w = counts(cur.cells());
        if (!settle(player, bench, Design.maxCounts(frames), w, w)) return;
        bench.stored().clear();
        bench.stored().putAll(moved); // the world keeps its blocks: they are the copy, shown as the new state
        bench.setAnimation(bench.states() + 1, b, (s + 1) * step);
        status(player, bench);
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.6f, 1.4f);
    }

    /** Deletes the current state (and the frames leading from it); shows the state before it. */
    static void removeState(ServerPlayer player, ServerLevel level, BlockPos pos, JoineryBenchBlockEntity bench) {
        if (!player.mayBuild()) return;
        if (bench.states() <= 2) {
            actionBar(player, Component.translatable("unfurl.msg.states_min"));
            return;
        }
        int b = bench.between(), d = bench.currentState(), step = b + 1, last = bench.states() - 1;
        int target = d > 0 ? d - 1 : 1;
        if (!showFrame(player, level, pos, bench, target * step)) return;
        Raw cur = captureRaw(level, pos, bench, player);
        if (cur.cells() == null) {
            actionBar(player, cur.error());
            return;
        }
        Map<Integer, List<VoxelGrid<BlockState>>> moved = new java.util.TreeMap<>();
        for (var e : bench.stored().entrySet()) {
            int fs = e.getKey() / step, k = e.getKey() % step;
            if (fs == d) continue;                        // the state and the frames leading on from it
            if (d == last && fs == d - 1 && k > 0) continue; // frames leading into a removed last state
            moved.put(fs > d ? e.getKey() - step : e.getKey(), e.getValue());
        }
        int shown = target > d ? (target - 1) * step : target * step;
        List<List<VoxelGrid<BlockState>>> frames = new ArrayList<>(moved.values());
        frames.add(cur.cells());
        Map<BlockState, Integer> w = counts(cur.cells());
        settle(player, bench, Design.maxCounts(frames), w, w); // dropping frames never costs
        bench.stored().clear();
        bench.stored().putAll(moved);
        bench.setAnimation(bench.states() - 1, b, shown);
        status(player, bench);
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.6f, 0.9f);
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
