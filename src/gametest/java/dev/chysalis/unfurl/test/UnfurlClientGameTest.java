package dev.chysalis.unfurl.test;

import dev.chysalis.api.ChysalisApi;
import dev.chysalis.unfurl.block.BenchFrame;
import dev.chysalis.unfurl.block.JoineryBenchBlock;
import dev.chysalis.unfurl.block.JoineryBenchBlockEntity;
import dev.chysalis.unfurl.block.Pieces;
import dev.chysalis.unfurl.client.BenchScreen;
import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.design.Orient;
import dev.chysalis.unfurl.design.PieceKind;
import dev.chysalis.unfurl.registry.SampleDesigns;
import dev.chysalis.unfurl.registry.UnfurlBlocks;
import dev.chysalis.voxel.VoxelGrid;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Renders the three pieces and a bench frame in a real client and takes screenshots (CI uploads them):
 * closed, open, from behind, and the bench screen.
 */
public class UnfurlClientGameTest implements FabricClientGameTest {
    static final BlockPos DOOR = new BlockPos(-1, 100, 3);
    static final BlockPos TRAPDOOR = new BlockPos(1, 100, 3);
    static final BlockPos BED = new BlockPos(3, 100, 3);
    static final BlockPos BENCH = new BlockPos(6, 100, 4);
    static final BlockPos CRUSHER = new BlockPos(8, 100, 4);

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(true).create()) {
            TestServerContext server = sp.getServer();
            server.runCommand("gamemode creative @a");
            server.runCommand("time set noon");
            server.runCommand("fill -8 100 -6 10 108 10 minecraft:air");
            server.runCommand("fill -8 99 -6 10 99 10 minecraft:smooth_stone");
            server.runOnServer(s -> build(s.overworld()));
            server.runCommand("tp @a 2.0 100 -2.5 0 20");
            ctx.waitTicks(100);
            ctx.takeScreenshot("unfurl_1_closed");

            server.runOnServer(s -> open(s.overworld()));
            ctx.waitTicks(40);
            ctx.takeScreenshot("unfurl_2_open");

            server.runCommand("tp @a 2.0 101 8.5 180 25");
            ctx.waitTicks(40);
            ctx.takeScreenshot("unfurl_3_behind");

            server.runCommand("tp @a 6.5 100 1.5 0 10");
            ctx.waitTicks(30);
            ctx.takeScreenshot("unfurl_4_bench_frame");
            ctx.setScreen(() -> new BenchScreen(BENCH));
            ctx.waitTicks(20);
            ctx.takeScreenshot("unfurl_5_bench_screen");
            ctx.setScreen(() -> null);
            // contraption mode: free frame size (W / H / D inputs), the frame outline grows
            server.runOnServer(s -> {
                if (s.overworld().getBlockEntity(BENCH) instanceof JoineryBenchBlockEntity be) {
                    be.setMode(PieceKind.CONTRAPTION);
                    be.setContraptionSize(new dev.chysalis.unfurl.design.Size(2, 2, 1));
                }
            });
            ctx.waitTicks(10);
            ctx.takeScreenshot("unfurl_5_bench_contraption_frame");
            ctx.setScreen(() -> new BenchScreen(BENCH));
            ctx.waitTicks(20);
            ctx.takeScreenshot("unfurl_5_bench_contraption_screen");
            ctx.setScreen(() -> new dev.chysalis.unfurl.client.BenchHelpScreen(null));
            ctx.waitTicks(10);
            ctx.takeScreenshot("unfurl_5_bench_guide");
            ctx.setScreen(() -> null);

            // Chysalis' Bitcrusher with a crushed door design
            server.runCommand("tp @a 8.5 100.5 2.0 10 20");
            ctx.waitTicks(80);
            ctx.takeScreenshot("unfurl_6_crusher");
            ctx.setScreen(() -> new dev.chysalis.client.CrusherScreen(CRUSHER));
            ctx.waitTicks(20);
            ctx.takeScreenshot("unfurl_7_crusher_screen");
            ctx.setScreen(() -> null);

            // the small pieces: gate (closed and open), buttons, levers, plate, ladder against a wall
            server.runOnServer(s -> smallPieces(s.overworld()));
            server.runCommand("tp @a -3.5 101 -1.5 0 25");
            ctx.waitTicks(60);
            ctx.takeScreenshot("unfurl_8_small_pieces");

            // smooth motion: animated door (turns, back easing), sliding hatch, and still pieces swinging
            server.runCommand("fill 11 100 -6 22 108 10 minecraft:air");
            server.runCommand("fill 11 99 -6 22 99 10 minecraft:smooth_stone");
            server.runOnServer(s -> motionScene(s.overworld()));
            server.runCommand("tp @a 15.5 101.2 0.0 0 30");
            ctx.waitTicks(60);
            ctx.takeScreenshot("unfurl_9_motion_closed");
            for (float f : new float[]{0.25f, 0.5f, 1f}) {
                ctx.runOnClient(mc -> dev.chysalis.unfurl.client.PieceRenderer.debugProgress = f);
                ctx.waitTicks(20); // rigs are computed off the render thread on first use
                ctx.takeScreenshot("unfurl_9_motion_" + Math.round(f * 100));
            }
            ctx.runOnClient(mc -> dev.chysalis.unfurl.client.PieceRenderer.debugProgress = null);
            ctx.waitTicks(10);

            // live: a slow (3 s) door opened from the server swings on the client (vanilla resends block
            // entity data on every state change; that used to restart the client cache and skip the swing)
            server.runOnServer(s -> {
                var lvl = s.overworld();
                BlockPos p = new BlockPos(11, 100, 3);
                lvl.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                lvl.setBlock(p.above(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                place(lvl, UnfurlBlocks.DOOR, p, UnfurlBlocks.DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH),
                        SampleDesigns.door().withMotion(new dev.chysalis.unfurl.design.Motion(false,
                                dev.chysalis.unfurl.design.Easing.LINEAR, false, false, 3000)));
            });
            ctx.waitTicks(40);
            server.runOnServer(s -> {
                var lvl = s.overworld();
                BlockPos p = new BlockPos(11, 100, 3);
                UnfurlBlocks.DOOR.setOpen(null, lvl, lvl.getBlockState(p), p, true);
            });
            ctx.waitTicks(20);
            ctx.takeScreenshot("unfurl_9_live_swing");
        }
    }

    private static void place(ServerLevel level, Block block, BlockPos pos, BlockState st, Design d) {
        level.setBlock(pos, st, Block.UPDATE_ALL);
        block.setPlacedBy(level, pos, st, null, Pieces.stackOf(d));
    }

    static void build(ServerLevel level) {
        // the player stands north of the pieces looking south: FACING south faces the designs towards them
        place(level, UnfurlBlocks.DOOR, DOOR, UnfurlBlocks.DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH),
                SampleDesigns.door());
        place(level, UnfurlBlocks.TRAPDOOR, TRAPDOOR,
                UnfurlBlocks.TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.NORTH), SampleDesigns.trapdoor());
        place(level, UnfurlBlocks.BED, BED, UnfurlBlocks.BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH),
                SampleDesigns.bed());
        level.setBlock(BENCH, UnfurlBlocks.BENCH.defaultBlockState().setValue(JoineryBenchBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        if (level.getBlockEntity(BENCH) instanceof JoineryBenchBlockEntity be) be.setMode(PieceKind.DOOR);
        Block crusher = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("chysalis", "bitcrusher"));
        level.setBlock(CRUSHER, crusher.defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(CRUSHER) instanceof net.minecraft.world.Container c) c.setItem(0, Pieces.stackOf(SampleDesigns.door()));
        // half-built door in the frame: lower cell chiseled (green), upper empty (white)
        Design d = SampleDesigns.door();
        for (BenchFrame.Cell c : BenchFrame.cells(BENCH, Direction.NORTH, PieceKind.DOOR)) {
            if (c.j() != 0) continue;
            VoxelGrid<BlockState> g = d.cells().get(c.index());
            ChysalisApi.writeBits(level, c.pos(), VoxelGrid.of(g.palette(), Orient.toWorld(g.raw(), Orient.NORTH)));
        }
    }

    static void smallPieces(ServerLevel level) {
        BlockState wall = net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState();
        for (int x = -8; x <= -1; x++) for (int y = 100; y <= 101; y++) level.setBlock(new BlockPos(x, y, 4), wall, Block.UPDATE_ALL);
        place(level, UnfurlBlocks.FENCE_GATE, new BlockPos(-8, 100, 2), UnfurlBlocks.FENCE_GATE.defaultBlockState()
                .setValue(net.minecraft.world.level.block.FenceGateBlock.FACING, Direction.NORTH), SampleDesigns.fenceGate());
        place(level, UnfurlBlocks.FENCE_GATE, new BlockPos(-7, 100, 2), UnfurlBlocks.FENCE_GATE.defaultBlockState()
                .setValue(net.minecraft.world.level.block.FenceGateBlock.FACING, Direction.NORTH)
                .setValue(net.minecraft.world.level.block.FenceGateBlock.OPEN, true), SampleDesigns.fenceGate());
        place(level, UnfurlBlocks.BUTTON, new BlockPos(-6, 101, 3), UnfurlBlocks.BUTTON.defaultBlockState()
                .setValue(net.minecraft.world.level.block.ButtonBlock.FACING, Direction.NORTH), SampleDesigns.button());
        place(level, UnfurlBlocks.BUTTON, new BlockPos(-6, 100, 2), UnfurlBlocks.BUTTON.defaultBlockState()
                .setValue(net.minecraft.world.level.block.ButtonBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR)
                .setValue(net.minecraft.world.level.block.ButtonBlock.FACING, Direction.SOUTH), SampleDesigns.button());
        place(level, UnfurlBlocks.LEVER, new BlockPos(-5, 101, 3), UnfurlBlocks.LEVER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeverBlock.FACING, Direction.NORTH), SampleDesigns.lever());
        place(level, UnfurlBlocks.LEVER, new BlockPos(-4, 101, 3), UnfurlBlocks.LEVER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeverBlock.FACING, Direction.NORTH)
                .setValue(net.minecraft.world.level.block.LeverBlock.POWERED, true), SampleDesigns.lever());
        place(level, UnfurlBlocks.PRESSURE_PLATE, new BlockPos(-3, 100, 2), UnfurlBlocks.PRESSURE_PLATE.defaultBlockState(),
                SampleDesigns.pressurePlate());
        for (int y = 100; y <= 101; y++) {
            place(level, UnfurlBlocks.LADDER, new BlockPos(-2, y, 3), UnfurlBlocks.LADDER.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LadderBlock.FACING, Direction.NORTH), SampleDesigns.ladder());
        }
    }

    static void motionScene(ServerLevel level) {
        place(level, UnfurlBlocks.FENCE_GATE, new BlockPos(21, 100, 2),
                UnfurlBlocks.FENCE_GATE.defaultBlockState().setValue(net.minecraft.world.level.block.FenceGateBlock.FACING, Direction.SOUTH),
                SampleDesigns.fenceGate());
        place(level, UnfurlBlocks.DOOR, new BlockPos(13, 100, 3),
                UnfurlBlocks.DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH), SampleDesigns.animatedDoor());
        place(level, UnfurlBlocks.TRAPDOOR, new BlockPos(15, 100, 3),
                UnfurlBlocks.TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.NORTH), SampleDesigns.slidingHatch());
        place(level, UnfurlBlocks.DOOR, new BlockPos(17, 100, 3),
                UnfurlBlocks.DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH), SampleDesigns.door());
        place(level, UnfurlBlocks.TRAPDOOR, new BlockPos(19, 100, 3),
                UnfurlBlocks.TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.NORTH), SampleDesigns.trapdoor());
        // window (right of the doors from the player's view, cells run west) and a sliding door behind them
        var face = dev.chysalis.unfurl.block.ChiseledPanelBlock.FACING;
        place(level, UnfurlBlocks.WINDOW, new BlockPos(22, 101, 4), UnfurlBlocks.WINDOW.defaultBlockState().setValue(face, Direction.SOUTH),
                SampleDesigns.window());
        place(level, UnfurlBlocks.SLIDING_DOOR, new BlockPos(16, 100, 7), UnfurlBlocks.SLIDING_DOOR.defaultBlockState().setValue(face, Direction.SOUTH),
                SampleDesigns.slidingDoor());
        // the 2 x 2 lift contraption (cells run west from x = 18): the crate slides right, then rises
        place(level, UnfurlBlocks.CONTRAPTION, new BlockPos(18, 100, 9), UnfurlBlocks.CONTRAPTION.defaultBlockState()
                .setValue(dev.chysalis.unfurl.block.ChiseledContraptionBlock.FACING, Direction.SOUTH), SampleDesigns.lift());
    }

    static void open(ServerLevel level) {
        BlockState door = level.getBlockState(DOOR);
        UnfurlBlocks.DOOR.setOpen(null, level, door, DOOR, true);
        level.setBlock(TRAPDOOR, level.getBlockState(TRAPDOOR).setValue(TrapDoorBlock.OPEN, true), Block.UPDATE_ALL);
    }
}
