package dev.chysalis.unfurl;

import dev.chysalis.api.ChysalisApi;
import dev.chysalis.unfurl.block.BenchFrame;
import dev.chysalis.unfurl.block.JoineryBenchBlock;
import dev.chysalis.unfurl.block.PieceBlockEntity;
import dev.chysalis.unfurl.block.Pieces;
import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.design.Orient;
import dev.chysalis.unfurl.design.PieceKind;
import dev.chysalis.unfurl.net.BenchOps;
import dev.chysalis.unfurl.registry.SampleDesigns;
import dev.chysalis.unfurl.registry.UnfurlBlocks;
import dev.chysalis.voxel.VoxelGrid;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/**
 * Server smoke test, only active when the environment variable UNFURL_SMOKETEST=1 is set (CI runs a dev
 * server with it): places each piece the way an item would, opens doors and trapdoors, captures a design
 * from a bench frame, logs "UNFURL SMOKE: PASS" or the failures, then stops the server.
 */
public final class SmokeTest {
    private final List<String> failures = new ArrayList<>();

    private SmokeTest() {}

    public static void register() {
        if (!"1".equals(System.getenv("UNFURL_SMOKETEST"))) return;
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            SmokeTest t = new SmokeTest();
            try {
                t.run(server.overworld());
            } catch (Throwable e) {
                Unfurl.LOG.error("UNFURL SMOKE: exception", e);
                t.failures.add("exception: " + e);
            }
            if (t.failures.isEmpty()) Unfurl.LOG.info("UNFURL SMOKE: PASS");
            else Unfurl.LOG.error("UNFURL SMOKE: FAIL {}", t.failures);
            server.halt(false);
        });
    }

    private void check(boolean ok, String what) {
        if (ok) Unfurl.LOG.info("UNFURL SMOKE: ok   {}", what);
        else {
            Unfurl.LOG.error("UNFURL SMOKE: FAIL {}", what);
            failures.add(what);
        }
    }

    private void run(ServerLevel level) {
        level.getChunk(0, 0);
        BlockPos base = new BlockPos(2, 200, 2);
        motion(level);
        panels(level, base.offset(12, 0, 0));
        door(level, base);
        trapdoor(level, base.offset(4, 0, 0));
        bed(level, base.offset(8, 0, 0));
        bench(level, base.offset(0, 0, 6));
        animationValue();
        smallPieces(level, base.offset(0, 0, 18));
        tweening();
        rain();
        wrenchMove(level, base.offset(0, 0, 24));
        crusher(level, base.offset(0, 0, 12));
        contraption(level, base.offset(0, 0, 30));
    }

    /** The 2 x 2 lift contraption: placing, cells, states, codec, tween plan, breaking; a moved bench frame. */
    private void contraption(ServerLevel level, BlockPos pos) {
        var C = UnfurlBlocks.CONTRAPTION;
        Design lift = SampleDesigns.lift();
        BlockState st = C.defaultBlockState().setValue(dev.chysalis.unfurl.block.ChiseledContraptionBlock.FACING, Direction.NORTH);
        level.setBlock(pos, st, Block.UPDATE_ALL);
        C.setPlacedBy(level, pos, st, null, Pieces.stackOf(lift));
        BlockPos[] cells = {pos, pos.east(), pos.above(), pos.above().east()}; // facing north: right = east
        boolean all = true;
        for (int n = 0; n < 4; n++) {
            all &= level.getBlockState(cells[n]).is(C) && level.getBlockEntity(cells[n]) instanceof PieceBlockEntity be
                    && be.cell() == n && be.design() != null && be.design().size().equals(lift.size());
        }
        check(all, "contraption: four blocks with their cells");
        check(!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(cells[3]).getCollisionShape(level, cells[3]).isEmpty(), "contraption: state 1 crate bottom left");
        C.setState(level, pos, level.getBlockState(pos), 1);
        check(level.getBlockState(cells[3]).getValue(dev.chysalis.unfurl.block.ChiseledContraptionBlock.STATE) == 1,
                "contraption: all blocks follow the state");
        AABB r = bounds(level.getBlockState(cells[1]).getCollisionShape(level, cells[1]));
        check(r.maxY > 0.7, "contraption: state 2 crate bottom right " + r);
        C.setState(level, pos, level.getBlockState(pos), 2);
        check(!level.getBlockState(cells[3]).getCollisionShape(level, cells[3]).isEmpty(), "contraption: state 3 crate top right");

        var ops = level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        var enc = Design.CODEC.encodeStart(ops, lift).getOrThrow();
        Design back = Design.CODEC.parse(ops, enc).getOrThrow();
        check(back.size().equals(lift.size()) && back.keyStates() == 3 && sameVoxels(back, lift), "contraption: codec keeps size and states");
        var plan = dev.chysalis.unfurl.design.Tweening.plan(lift, lift.animation().frames().get(0), lift.animation().frames().get(1));
        boolean slide = false;
        for (var rg : plan.rigid()) if (rg.angle() == 0 && Math.abs(rg.slide()[0] - 16) < 1e-6) slide = true;
        check(slide, "contraption: the crate slides one block right as one body");

        level.setBlock(cells[1], net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        boolean gone = true;
        for (BlockPos c : cells) gone &= level.getBlockState(c).isAir();
        check(gone, "contraption: breaking one block breaks the whole piece");

        // a contraption frame moved off the top of the bench: one cell beside it, to the builder's right
        BlockPos bench = pos.offset(6, 0, 0);
        level.setBlock(bench, UnfurlBlocks.BENCH.defaultBlockState().setValue(JoineryBenchBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        var size = new dev.chysalis.unfurl.design.Size(1, 1, 1);
        var off = new BenchFrame.Offset(1, -1, 0);
        check(BenchFrame.attached(size, off), "bench frame: beside the bench counts as attached");
        check(!BenchFrame.attached(size, new BenchFrame.Offset(0, -1, 0)), "bench frame: covering the bench is refused");
        check(!BenchFrame.attached(size, new BenchFrame.Offset(2, -1, 0)), "bench frame: a gap to the bench is refused");
        List<BenchFrame.Cell> fc = BenchFrame.cells(bench, Direction.SOUTH, size, off);
        check(fc.size() == 1 && fc.get(0).pos().equals(bench.east()),
                "bench frame: the moved cell is beside the bench " + fc.get(0).pos());
        ChysalisApi.writeBits(level, fc.get(0).pos(), SampleDesigns.trapdoor().cells().get(0).copy());
        BenchOps.Capture cap = BenchOps.capture(level, bench, PieceKind.CONTRAPTION, size, off, null);
        check(cap.design() != null && cap.design().kind() == PieceKind.CONTRAPTION && cap.design().size().equals(size),
                "bench frame: captures a contraption from the moved frame (" + cap.error() + ")");
        benchOps(level, pos.offset(14, 0, 0));
    }

    /** The bench screen's operations through the payload handler: mode, size, moving the frame, adding a state. */
    private void benchOps(ServerLevel level, BlockPos pos) {
        level.setBlock(pos, UnfurlBlocks.BENCH.defaultBlockState().setValue(JoineryBenchBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        if (!(level.getBlockEntity(pos) instanceof dev.chysalis.unfurl.block.JoineryBenchBlockEntity be)) {
            check(false, "bench ops: bench entity");
            return;
        }
        var player = net.fabricmc.fabric.api.entity.FakePlayer.get(level);
        player.setPos(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 3.5);
        java.util.function.BiConsumer<Integer, Integer> op = (o, a) ->
                BenchOps.handle(player, new dev.chysalis.unfurl.net.BenchPayload(pos, o, a));
        op.accept(dev.chysalis.unfurl.net.BenchPayload.MODE, PieceKind.CONTRAPTION.ordinal());
        check(be.mode() == PieceKind.CONTRAPTION, "bench ops: contraption mode");
        op.accept(dev.chysalis.unfurl.net.BenchPayload.SET_SIZE, new dev.chysalis.unfurl.design.Size(2, 1, 1).pack());
        check(be.frameSize().equals(new dev.chysalis.unfurl.design.Size(2, 1, 1)), "bench ops: resized to 2 x 1 x 1 " + be.frameSize());
        op.accept(dev.chysalis.unfurl.net.BenchPayload.SET_SIZE, new dev.chysalis.unfurl.design.Size(16, 1, 1).pack());
        check(be.frameSize().w() == 2, "bench ops: bigger than the server limit is refused");
        BlockPos first = be.frameCells().get(0).pos();
        level.setBlock(first, net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
        op.accept(dev.chysalis.unfurl.net.BenchPayload.MOVE_FRAME, 1); // left (the builder faces north: west)
        BlockPos moved = be.frameCells().get(0).pos();
        check(be.offset().x() == -1 && moved.equals(first.west()) && level.getBlockState(moved).is(net.minecraft.world.level.block.Blocks.OAK_PLANKS),
                "bench ops: frame moved left with its contents " + be.offset());
        op.accept(dev.chysalis.unfurl.net.BenchPayload.MOVE_FRAME, 2); // up: no longer touching the bench
        check(be.offset().y() == 0, "bench ops: a frame detached from the bench is refused");
        op.accept(dev.chysalis.unfurl.net.BenchPayload.MOVE_FRAME, 3); // down: would swallow the bench
        check(be.offset().y() == 0, "bench ops: a frame covering the bench is refused");
        int states = be.states();
        op.accept(dev.chysalis.unfurl.net.BenchPayload.ADD_STATE, 0);
        check(be.states() == states + 1 && be.currentState() == 1 && level.getBlockState(moved).is(net.minecraft.world.level.block.Blocks.OAK_PLANKS),
                "bench ops: added state shows a copy (" + be.states() + " states, at " + be.currentState() + ")");
        op.accept(dev.chysalis.unfurl.net.BenchPayload.REMOVE_STATE, 0);
        check(be.states() == states && be.currentState() == 0, "bench ops: removed the state again");
    }

    private void placePiece(ServerLevel level, BlockPos pos, BlockState st, Design d) {
        level.setBlock(pos, st, Block.UPDATE_ALL);
        st.getBlock().setPlacedBy(level, pos, st, null, Pieces.stackOf(d));
    }

    /** Fence gate, button, lever, pressure plate, ladder: placed with a design, second look differs. */
    private void smallPieces(ServerLevel level, BlockPos base) {
        BlockState stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        for (int x = 0; x < 12; x++) level.setBlock(base.offset(x, -1, 0), stone, Block.UPDATE_ALL);
        // gate
        BlockPos g = base;
        BlockState gate = UnfurlBlocks.FENCE_GATE.defaultBlockState().setValue(net.minecraft.world.level.block.FenceGateBlock.FACING, Direction.NORTH);
        placePiece(level, g, gate, SampleDesigns.fenceGate());
        check(level.getBlockEntity(g) instanceof PieceBlockEntity be && be.design() != null, "gate: has design");
        AABB gc = bounds(level.getBlockState(g).getCollisionShape(level, g));
        level.setBlock(g, level.getBlockState(g).setValue(net.minecraft.world.level.block.FenceGateBlock.OPEN, true), Block.UPDATE_ALL);
        AABB go = bounds(level.getBlockState(g).getCollisionShape(level, g));
        check(gc.maxX - gc.minX > 0.9 && go.maxX - go.minX > 0.9 && !gc.equals(go), "gate: opening moves the leaves " + gc + " -> " + go);
        // button on the floor
        BlockPos b = base.offset(2, 0, 0);
        BlockState button = UnfurlBlocks.BUTTON.defaultBlockState()
                .setValue(net.minecraft.world.level.block.ButtonBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR)
                .setValue(net.minecraft.world.level.block.ButtonBlock.FACING, Direction.NORTH);
        placePiece(level, b, button, SampleDesigns.button());
        AABB bo = bounds(level.getBlockState(b).getShape(level, b));
        check(bo.maxY < 0.35 && bo.maxX - bo.minX < 0.6, "button: lies on the floor " + bo);
        check(level.getBlockState(b).getCollisionShape(level, b).isEmpty(), "button: no collision");
        level.setBlock(b, level.getBlockState(b).setValue(net.minecraft.world.level.block.ButtonBlock.POWERED, true), Block.UPDATE_ALL);
        AABB bp = bounds(level.getBlockState(b).getShape(level, b));
        check(bp.maxY < bo.maxY, "button: pressed sinks " + bo + " -> " + bp);
        // lever on a wall (stone to the north, lever facing south)
        BlockPos l = base.offset(4, 0, 0);
        level.setBlock(l.north(), stone, Block.UPDATE_ALL);
        BlockState lever = UnfurlBlocks.LEVER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeverBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.WALL)
                .setValue(net.minecraft.world.level.block.LeverBlock.FACING, Direction.SOUTH);
        placePiece(level, l, lever, SampleDesigns.lever());
        AABB lo = bounds(level.getBlockState(l).getShape(level, l));
        check(lo.minZ < 0.05 && lo.maxZ < 0.9, "lever: against the north wall " + lo);
        level.setBlock(l, level.getBlockState(l).setValue(net.minecraft.world.level.block.LeverBlock.POWERED, true), Block.UPDATE_ALL);
        AABB lp = bounds(level.getBlockState(l).getShape(level, l));
        check(!lo.equals(lp), "lever: pulled looks different " + lo + " -> " + lp);
        // plate
        BlockPos pl = base.offset(6, 0, 0);
        placePiece(level, pl, UnfurlBlocks.PRESSURE_PLATE.defaultBlockState(), SampleDesigns.pressurePlate());
        AABB po = bounds(level.getBlockState(pl).getShape(level, pl));
        check(po.maxY <= 0.07 && po.maxX - po.minX > 0.8, "plate: thin on the floor " + po);
        // ladder against a wall to the north
        BlockPos la = base.offset(8, 0, 0);
        level.setBlock(la.north(), stone, Block.UPDATE_ALL);
        placePiece(level, la, UnfurlBlocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, Direction.SOUTH),
                SampleDesigns.ladder());
        AABB lc = bounds(level.getBlockState(la).getCollisionShape(level, la));
        check(lc.minZ < 0.05 && lc.maxZ < 0.25 && lc.maxY > 0.9, "ladder: rails against the north wall " + lc);
        check(level.getBlockState(la).is(net.minecraft.tags.BlockTags.CLIMBABLE), "ladder: climbable");
    }

    /** Tweening a door from closed-panel to a panel turned to the side keeps its bits roughly. */
    private void tweening() {
        Design d = SampleDesigns.door();
        List<VoxelGrid<BlockState>> open = new ArrayList<>();
        for (VoxelGrid<BlockState> c : d.cells()) {
            open.add(VoxelGrid.of(c.palette(), Orient.doorOpen(c.raw(), false, Orient.extent(c.raw(), dev.chysalis.voxel.Voxels.AXIS_Z)[0])));
        }
        var mid = dev.chysalis.unfurl.design.Tweening.between(PieceKind.DOOR, d.cells(), open, 3);
        check(mid.size() == 3, "tween: three in-between frames");
        int total = d.bitCount();
        for (int i = 0; i < mid.size(); i++) {
            int n = Design.counts(mid.get(i)).values().stream().mapToInt(Integer::intValue).sum();
            check(n > total * 0.6 && n < total * 1.5, "tween: frame " + (i + 1) + " keeps about the bits (" + n + " of " + total + ")");
        }
    }

    /** Rain stops at chiseled blocks and at doors / trapdoors, not at buttons. */
    private void rain() {
        var pred = net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING.isOpaque();
        Block chiseled = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("chysalis", "chiseled"));
        check(pred.test(chiseled.defaultBlockState()), "rain: stops at chiseled blocks (Chysalis >= 0.3.8)");
        check(pred.test(UnfurlBlocks.DOOR.defaultBlockState()), "rain: stops at chiseled doors");
        check(pred.test(UnfurlBlocks.TRAPDOOR.defaultBlockState()), "rain: stops at chiseled trapdoors");
        check(!pred.test(UnfurlBlocks.BUTTON.defaultBlockState()), "rain: passes buttons");
    }

    /** Chysalis wrench on a box: bits slide from one block into the next (test uses an internal class). */
    private void wrenchMove(ServerLevel level, BlockPos a) {
        BlockPos b = a.east();
        level.setBlock(b, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        VoxelGrid<BlockState> half = VoxelGrid.empty();
        int stone = half.materialIndex(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        for (int i = 0; i < dev.chysalis.voxel.Voxels.SIZE; i++) if (dev.chysalis.voxel.Voxels.x(i) < 8) half.set(i, stone);
        ChysalisApi.writeBits(level, a, half);
        var player = net.fabricmc.fabric.api.entity.FakePlayer.get(level);
        boolean ok = dev.chysalis.logic.RegionOps.move(player, level, a, b, 12, 0, 0);
        int na = ChysalisApi.bitCounts(level, a).values().stream().mapToInt(Integer::intValue).sum();
        int nb = ChysalisApi.bitCounts(level, b).values().stream().mapToInt(Integer::intValue).sum();
        check(ok && na == 1024 && nb == 1024, "wrench: box move carries bits into the next block (" + na + " + " + nb + ")");
        boolean refused = !dev.chysalis.logic.RegionOps.move(player, level, a, b, 16, 0, 0);
        check(refused, "wrench: a move that would push bits out of the box is refused");
    }

    /** Motion settings: saved with the design; old items keep their way of moving; samples move as rigid bodies. */
    private void motion(ServerLevel level) {
        var ops = level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        Design door = SampleDesigns.animatedDoor();
        var tag = Design.CODEC.encodeStart(ops, door).getOrThrow();
        Design back = Design.CODEC.parse(ops, tag).getOrThrow();
        check(back.motion().equals(door.motion()) && back.motion().easing() == dev.chysalis.unfurl.design.Easing.BACK,
                "motion: saved and loaded " + back.motion());
        // a 0.5 design: an animation with frames between and no motion field keeps playing its frames
        Design sample = SampleDesigns.door();
        Design framesAnim = new Design(sample.kind(), sample.cells(), new Design.Animation(2, 1, List.of(sample.cells(), sample.cells(), sample.cells())));
        var old = (net.minecraft.nbt.CompoundTag) Design.CODEC.encodeStart(ops, framesAnim).getOrThrow();
        old.remove("motion");
        check(!Design.CODEC.parse(ops, old).getOrThrow().motion().smooth(), "motion: old frame animations keep their frames");
        var oldStill = (net.minecraft.nbt.CompoundTag) Design.CODEC.encodeStart(ops, sample).getOrThrow();
        oldStill.remove("motion");
        check(Design.CODEC.parse(ops, oldStill).getOrThrow().motion().equals(dev.chysalis.unfurl.design.Motion.DEFAULT),
                "motion: old still designs get the default");

        var plan = dev.chysalis.unfurl.design.Tweening.plan(door.kind(), door.animation().frames().get(0), door.animation().frames().get(1));
        check(plan.fullyRigid() && plan.rigid().size() == 3, "motion: door leaf, window and handle move rigidly (" + plan.rigid().size() + ")");
        boolean together = true;
        for (var r : plan.rigid()) {
            var lead = plan.rigid().get(0);
            together &= Math.abs(r.angle() - lead.angle()) < 1e-6 && Math.abs(r.axis()[1] - lead.axis()[1]) < 1e-6
                    && Math.abs(r.pivot()[0] - lead.pivot()[0]) < 1.0 && Math.abs(r.pivot()[2] - lead.pivot()[2]) < 1.0;
        }
        check(together, "motion: window and handle turn with the leaf");
        Design hatch = SampleDesigns.slidingHatch();
        var hp = dev.chysalis.unfurl.design.Tweening.plan(hatch.kind(), hatch.animation().frames().get(0), hatch.animation().frames().get(1));
        boolean slides = false;
        for (var r : hp.rigid()) {
            if (r.angle() == 0 && Math.abs(r.slide()[1] - 2) < 1e-6 && Math.abs(r.slide()[2] + 8) < 1e-6) slides = true;
        }
        check(hp.fullyRigid() && slides, "motion: hatch leaf slides back and up");
    }

    /** Window (2 x 1) and sliding door (2 x 2): placing, opening together, breaking together, sliding motion. */
    private void panels(ServerLevel level, BlockPos pos) {
        var W = UnfurlBlocks.WINDOW;
        BlockState st = W.defaultBlockState().setValue(dev.chysalis.unfurl.block.ChiseledPanelBlock.FACING, Direction.NORTH);
        level.setBlock(pos, st, Block.UPDATE_ALL);
        W.setPlacedBy(level, pos, st, null, Pieces.stackOf(SampleDesigns.window()));
        BlockState right = level.getBlockState(pos.east()); // facing north: the player's right is east
        check(right.is(W) && right.getValue(dev.chysalis.unfurl.block.ChiseledPanelBlock.PART) == 1, "window: right half placed");
        check(level.getBlockEntity(pos.east()) instanceof PieceBlockEntity be && be.design() != null, "window: right half has design");
        check(!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty(), "window: closed left sash is solid");
        level.setBlock(pos, level.getBlockState(pos).setValue(dev.chysalis.unfurl.block.ChiseledPanelBlock.OPEN, true), Block.UPDATE_ALL);
        check(level.getBlockState(pos.east()).getValue(dev.chysalis.unfurl.block.ChiseledPanelBlock.OPEN), "window: right half opens along");
        check(level.getBlockState(pos).getCollisionShape(level, pos).isEmpty(), "window: open, the left half is free");
        AABB r = bounds(level.getBlockState(pos.east()).getCollisionShape(level, pos.east()));
        check(r.maxZ - r.minZ > 0.2, "window: open, both sashes in the right half " + r);
        level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        check(level.getBlockState(pos.east()).isAir(), "window: breaking one half breaks the other");

        BlockPos d = pos.offset(0, 0, 3);
        var S = UnfurlBlocks.SLIDING_DOOR;
        BlockState ds = S.defaultBlockState().setValue(dev.chysalis.unfurl.block.ChiseledPanelBlock.FACING, Direction.NORTH);
        level.setBlock(d, ds, Block.UPDATE_ALL);
        S.setPlacedBy(level, d, ds, null, Pieces.stackOf(SampleDesigns.slidingDoor()));
        boolean all = true;
        BlockPos[] cells = {d, d.east(), d.above(), d.above().east()};
        for (int n = 0; n < 4; n++) {
            BlockState c = level.getBlockState(cells[n]);
            all &= c.is(S) && c.getValue(dev.chysalis.unfurl.block.ChiseledPanelBlock.PART) == n;
        }
        check(all, "sliding door: four parts in place");
        Design sd = SampleDesigns.slidingDoor();
        var plan = dev.chysalis.unfurl.design.Tweening.plan(sd.kind(), sd.animation().frames().get(0), sd.animation().frames().get(1));
        boolean slides = plan.fullyRigid();
        boolean leaf = false;
        for (var rg : plan.rigid()) {
            if (rg.angle() == 0 && Math.abs(rg.slide()[0] - 16) < 1e-6 && Math.abs(rg.slide()[2] + 4) < 1e-6) leaf = true;
        }
        check(slides && leaf, "sliding door: the left leaf slides one block right and back as one body");
    }

    /** An animation is worth, per material, the most any frame uses (copies are free). */
    private void animationValue() {
        Design sample = SampleDesigns.door();
        List<VoxelGrid<BlockState>> less = new ArrayList<>();
        for (VoxelGrid<BlockState> g : sample.cells()) less.add(g.copy());
        less.set(1, VoxelGrid.empty());
        Design anim = new Design(sample.kind(), sample.cells(),
                new Design.Animation(2, 1, List.of(sample.cells(), less, sample.cells())));
        check(anim.value().equals(sample.materialCounts()), "animation: value = most of each material in any frame "
                + anim.value() + " vs " + sample.materialCounts());
        check(anim.bitCount() == sample.bitCount(), "animation: three frames cost the bits of one");
    }

    /** Chysalis' Bitcrusher takes design items through hoppers and turns them into their bits. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void crusher(ServerLevel level, BlockPos pos) {
        Block crusher = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("chysalis", "bitcrusher"));
        if (crusher == null || crusher == net.minecraft.world.level.block.Blocks.AIR) {
            check(false, "crusher: Chysalis has no bitcrusher (needs Chysalis >= 0.3.5)");
            return;
        }
        level.setBlock(pos, crusher.defaultBlockState(), Block.UPDATE_ALL);
        ItemStack design = Pieces.stackOf(SampleDesigns.door());
        check(SampleDesigns.door().value().equals(ChysalisApi.bitsOf(design)),
                "crusher: design item reports its bits " + ChysalisApi.bitsOf(design));
        if (!(level.getBlockEntity(pos) instanceof net.minecraft.world.WorldlyContainer c)) {
            check(false, "crusher: block entity is a container");
            return;
        }
        check(c.canPlaceItemThroughFace(0, design, Direction.UP), "crusher: hopper may insert a design from above");
        check(!c.canPlaceItemThroughFace(0, new ItemStack(net.minecraft.world.item.Items.STICK), Direction.UP),
                "crusher: refuses things without bits");
        c.setItem(0, design.copy());
        BlockState st = level.getBlockState(pos);
        net.minecraft.world.level.block.entity.BlockEntityTicker ticker =
                st.getTicker(level, ((net.minecraft.world.level.block.entity.BlockEntity) c).getType());
        check(ticker != null, "crusher: ticks");
        if (ticker == null) return;
        for (int i = 0; i < 200 && !c.getItem(0).isEmpty(); i++) {
            ticker.tick(level, pos, level.getBlockState(pos), (net.minecraft.world.level.block.entity.BlockEntity) c);
        }
        check(c.getItem(0).isEmpty(), "crusher: crushed the design");
    }

    private static AABB bounds(VoxelShape s) {
        return s.isEmpty() ? new AABB(0, 0, 0, 0, 0, 0) : s.bounds();
    }

    private void door(ServerLevel level, BlockPos pos) {
        ItemStack stack = Pieces.stackOf(SampleDesigns.door());
        BlockState st = UnfurlBlocks.DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
        level.setBlock(pos, st, Block.UPDATE_ALL);
        UnfurlBlocks.DOOR.setPlacedBy(level, pos, st, null, stack);
        BlockState up = level.getBlockState(pos.above());
        check(up.is(UnfurlBlocks.DOOR) && up.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER, "door: upper half placed");
        check(level.getBlockEntity(pos) instanceof PieceBlockEntity be && be.design() != null, "door: lower has design");
        check(level.getBlockEntity(pos.above()) instanceof PieceBlockEntity be && be.design() != null, "door: upper has design");
        // FACING north = player looked north, so the panel (design front) is on the south side
        AABB closed = bounds(level.getBlockState(pos).getShape(level, pos));
        check(closed.minZ >= 0.74 && closed.maxX > 0.99, "door: closed panel on the player's side " + closed);
        UnfurlBlocks.DOOR.setOpen(null, level, level.getBlockState(pos), pos, true);
        BlockState open = level.getBlockState(pos);
        check(open.getValue(DoorBlock.OPEN), "door: opened");
        AABB o = bounds(open.getShape(level, pos));
        check(o.maxX <= 0.26 && o.maxZ > 0.99, "door: open panel along the left (west) side " + o);
        check(level.getBlockState(pos.above()).getValue(DoorBlock.OPEN), "door: upper half opened too");
    }

    private void trapdoor(ServerLevel level, BlockPos pos) {
        ItemStack stack = Pieces.stackOf(SampleDesigns.trapdoor());
        BlockState st = UnfurlBlocks.TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.SOUTH);
        level.setBlock(pos, st, Block.UPDATE_ALL);
        UnfurlBlocks.TRAPDOOR.setPlacedBy(level, pos, st, null, stack);
        AABB closed = bounds(level.getBlockState(pos).getShape(level, pos));
        check(closed.maxY < 0.25 && closed.maxY > 0.1, "trapdoor: closed on the bottom " + closed);
        level.setBlock(pos, level.getBlockState(pos).setValue(TrapDoorBlock.OPEN, true), Block.UPDATE_ALL);
        AABB open = bounds(level.getBlockState(pos).getShape(level, pos));
        // FACING south: hinge on the north side, the open panel stands against it
        check(open.maxZ < 0.25 && open.maxY > 0.99, "trapdoor: open against the hinge side " + open);
    }

    private void bed(ServerLevel level, BlockPos pos) {
        ItemStack stack = Pieces.stackOf(SampleDesigns.bed());
        BlockState st = UnfurlBlocks.BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST);
        level.setBlock(pos, st, Block.UPDATE_ALL);
        UnfurlBlocks.BED.setPlacedBy(level, pos, st, null, stack);
        BlockState head = level.getBlockState(pos.east());
        check(head.is(UnfurlBlocks.BED) && head.getValue(BedBlock.PART) == BedPart.HEAD, "bed: head placed");
        check(level.getBlockEntity(pos.east()) instanceof PieceBlockEntity be && be.design() != null, "bed: head has design");
        // the headboard is at the far end of the head cell: east side for a bed facing east
        AABB h = bounds(head.getShape(level, pos.east()));
        check(h.maxY > 0.9, "bed: headboard is tall " + h);
        AABB f = bounds(level.getBlockState(pos).getShape(level, pos));
        check(f.maxY < 0.6, "bed: foot is low " + f);
    }

    private void bench(ServerLevel level, BlockPos pos) {
        // facing south = the canonical orientation, so the captured design must equal the sample
        level.setBlock(pos, UnfurlBlocks.BENCH.defaultBlockState().setValue(JoineryBenchBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        Design sample = SampleDesigns.door();
        for (BenchFrame.Cell c : BenchFrame.cells(pos, Direction.SOUTH, PieceKind.DOOR)) {
            ChysalisApi.writeBits(level, c.pos(), sample.cells().get(c.index()).copy());
        }
        BenchOps.Capture cap = BenchOps.capture(level, pos, PieceKind.DOOR, null);
        check(cap.design() != null, "bench: captured (" + cap.error() + ")");
        if (cap.design() != null) {
            check(sameVoxels(cap.design(), sample), "bench: captured voxels match the built door");
            check(cap.used().size() == 2, "bench: both cells used");
        }

        // a bench facing east: the frame and the voxels turn with it
        BlockPos east = pos.offset(4, 0, 0);
        level.setBlock(east, UnfurlBlocks.BENCH.defaultBlockState().setValue(JoineryBenchBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
        for (BenchFrame.Cell c : BenchFrame.cells(east, Direction.EAST, PieceKind.DOOR)) {
            VoxelGrid<BlockState> g = sample.cells().get(c.index());
            ChysalisApi.writeBits(level, c.pos(), VoxelGrid.of(g.palette(), Orient.toWorld(g.raw(), Orient.EAST)));
        }
        BenchOps.Capture cap2 = BenchOps.capture(level, east, PieceKind.DOOR, null);
        check(cap2.design() != null && sameVoxels(cap2.design(), sample), "bench: east-facing frame captures the same design");

        BenchOps.Capture empty = BenchOps.capture(level, pos.offset(8, 0, 0), PieceKind.DOOR, null);
        check(empty.design() == null, "bench: no bench, no design");
    }

    private static boolean sameVoxels(Design a, Design b) {
        for (int i = 0; i < a.cells().size(); i++) {
            VoxelGrid<BlockState> x = a.cells().get(i), y = b.cells().get(i);
            for (int v = 0; v < 4096; v++) {
                if (x.material(v) != y.material(v)) return false;
            }
        }
        return true;
    }
}
