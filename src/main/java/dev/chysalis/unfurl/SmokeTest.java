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
        door(level, base);
        trapdoor(level, base.offset(4, 0, 0));
        bed(level, base.offset(8, 0, 0));
        bench(level, base.offset(0, 0, 6));
        animationValue();
        crusher(level, base.offset(0, 0, 12));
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
