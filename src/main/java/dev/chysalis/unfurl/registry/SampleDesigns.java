package dev.chysalis.unfurl.registry;

import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.design.PieceKind;
import dev.chysalis.voxel.VoxelGrid;
import dev.chysalis.voxel.Voxels;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Ready-made designs for the creative tab, so the blocks can be tried without building first. */
public final class SampleDesigns {
    private SampleDesigns() {}

    public static List<Design> all() {
        return List.of(door(), animatedDoor(), trapdoor(), slidingHatch(), window(), slidingDoor(), lift(), bed(), fenceGate(), button(), lever(), pressurePlate(), ladder());
    }

    /** Spruce posts, two oak rails and a middle stile (standing, facing the builder). */
    public static Design fenceGate() {
        BlockState spruce = Blocks.SPRUCE_PLANKS.defaultBlockState(), oak = Blocks.OAK_PLANKS.defaultBlockState();
        VoxelGrid<BlockState> g = VoxelGrid.empty();
        fill(g, spruce, 0, 0, 6, 2, 16, 10);
        fill(g, spruce, 14, 0, 6, 16, 16, 10);
        fill(g, oak, 2, 5, 7, 14, 8, 9);
        fill(g, oak, 2, 11, 7, 14, 14, 9);
        fill(g, oak, 7, 5, 7, 9, 14, 9);
        return new Design(PieceKind.FENCE_GATE, List.of(g));
    }

    /** A small birch block against the wall (far side). */
    public static Design button() {
        VoxelGrid<BlockState> g = VoxelGrid.empty();
        fill(g, Blocks.BIRCH_PLANKS.defaultBlockState(), 5, 6, 0, 11, 10, 2);
        fill(g, Blocks.DARK_OAK_PLANKS.defaultBlockState(), 6, 7, 2, 10, 9, 3);
        return new Design(PieceKind.BUTTON, List.of(g));
    }

    /** Cobblestone base on the wall, an oak handle slanting up with a red knob (off position). */
    public static Design lever() {
        VoxelGrid<BlockState> g = VoxelGrid.empty();
        fill(g, Blocks.COBBLESTONE.defaultBlockState(), 5, 3, 0, 11, 13, 2);
        BlockState oak = Blocks.OAK_PLANKS.defaultBlockState();
        for (int i = 0; i < 7; i++) fill(g, oak, 7, 8 + i * 5 / 7, 2 + i, 9, 10 + i * 5 / 7, 3 + i);
        fill(g, Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState(), 6, 12, 9, 10, 15, 12);
        return new Design(PieceKind.LEVER, List.of(g));
    }

    /** A thin oak plate with a spruce rim. */
    public static Design pressurePlate() {
        VoxelGrid<BlockState> g = VoxelGrid.empty();
        fill(g, Blocks.SPRUCE_PLANKS.defaultBlockState(), 1, 0, 1, 15, 1, 15);
        fill(g, Blocks.OAK_PLANKS.defaultBlockState(), 2, 0, 2, 14, 1, 14);
        return new Design(PieceKind.PRESSURE_PLATE, List.of(g));
    }

    /** Two spruce rails with four oak rungs, against the wall (far side). */
    public static Design ladder() {
        BlockState spruce = Blocks.SPRUCE_PLANKS.defaultBlockState(), oak = Blocks.OAK_PLANKS.defaultBlockState();
        VoxelGrid<BlockState> g = VoxelGrid.empty();
        fill(g, spruce, 2, 0, 0, 4, 16, 3);
        fill(g, spruce, 12, 0, 0, 14, 16, 3);
        for (int y : new int[]{2, 6, 10, 14}) fill(g, oak, 4, y, 1, 12, y + 1, 3);
        return new Design(PieceKind.LADDER, List.of(g));
    }

    /** Oak door panel on the front side, a glass window in the upper half. */
    public static Design door() {
        BlockState oak = Blocks.OAK_PLANKS.defaultBlockState();
        BlockState glass = Blocks.GLASS.defaultBlockState();
        VoxelGrid<BlockState> lower = VoxelGrid.empty(), upper = VoxelGrid.empty();
        fill(lower, oak, 0, 0, 13, 16, 16, 16);
        fill(upper, oak, 0, 0, 13, 16, 16, 16);
        fill(upper, glass, 3, 4, 13, 13, 13, 16);
        // a small handle on the side away from the hinge
        fill(lower, Blocks.IRON_BLOCK.defaultBlockState(), 12, 14, 12, 14, 16, 13);
        return new Design(PieceKind.DOOR, List.of(lower, upper));
    }

    /**
     * The sample door as a two-state animation: open = both halves turned a quarter turn (the leaf along the
     * hinge side, the handle facing into the block). Moves smoothly with a slight overshoot (back, out).
     */
    public static Design animatedDoor() {
        Design closed = door();
        List<VoxelGrid<BlockState>> open = new java.util.ArrayList<>();
        for (VoxelGrid<BlockState> g : closed.cells()) {
            open.add(VoxelGrid.of(g.palette(), dev.chysalis.voxel.VoxelTransforms.rotate(g.raw(), dev.chysalis.voxel.Voxels.AXIS_Y, 3)));
        }
        return new Design(PieceKind.DOOR, closed.cells(), new Design.Animation(2, 0, List.of(closed.cells(), open)),
                new dev.chysalis.unfurl.design.Motion(true, dev.chysalis.unfurl.design.Easing.BACK, false, true, 500));
    }

    /**
     * A hatch of two leaves: opening slides the front (oak) leaf back over the spruce one. Smooth, cubic in-out.
     */
    public static Design slidingHatch() {
        BlockState spruce = Blocks.SPRUCE_PLANKS.defaultBlockState(), oak = Blocks.OAK_PLANKS.defaultBlockState();
        VoxelGrid<BlockState> closed = VoxelGrid.empty(), open = VoxelGrid.empty();
        fill(closed, spruce, 0, 0, 0, 16, 2, 8);
        fill(closed, oak, 0, 0, 8, 16, 2, 16);
        fill(open, spruce, 0, 0, 0, 16, 2, 8);
        fill(open, oak, 0, 2, 0, 16, 4, 8);
        return new Design(PieceKind.TRAPDOOR, List.of(closed), new Design.Animation(2, 0, List.of(List.of(closed), List.of(open))),
                new dev.chysalis.unfurl.design.Motion(true, dev.chysalis.unfurl.design.Easing.CUBIC, true, true, 600));
    }

    /** Two spruce-framed glass sashes; opened, the left one slides behind the right one. */
    public static Design window() {
        BlockState spruce = Blocks.SPRUCE_PLANKS.defaultBlockState(), glass = Blocks.GLASS.defaultBlockState();
        List<VoxelGrid<BlockState>> cells = new java.util.ArrayList<>();
        for (int n = 0; n < 2; n++) {
            VoxelGrid<BlockState> g = VoxelGrid.empty();
            fill(g, spruce, 0, 0, 7, 16, 16, 9);
            fill(g, glass, 2, 2, 7, 14, 14, 9);
            cells.add(g);
        }
        return dev.chysalis.unfurl.design.Sliding.withDerivedOpen(new Design(PieceKind.WINDOW, cells, null,
                new dev.chysalis.unfurl.design.Motion(true, dev.chysalis.unfurl.design.Easing.QUAD, true, true, 700)));
    }

    /** Two dark oak leaves with windows above; opened, the left leaf slides behind the right one. */
    public static Design slidingDoor() {
        BlockState wood = Blocks.DARK_OAK_PLANKS.defaultBlockState(), glass = Blocks.GLASS.defaultBlockState();
        VoxelGrid<BlockState>[] c = new VoxelGrid[4];
        for (int n = 0; n < 4; n++) {
            c[n] = VoxelGrid.empty();
            fill(c[n], wood, 0, 0, 7, 16, 16, 10);
        }
        for (int i = 0; i < 2; i++) fill(c[2 + i], glass, 3, 3, 7, 13, 13, 10);
        fill(c[0], Blocks.IRON_BLOCK.defaultBlockState(), 13, 14, 10, 15, 16, 11); // a recessed pull on the front
        return dev.chysalis.unfurl.design.Sliding.withDerivedOpen(new Design(PieceKind.SLIDING_DOOR, List.of(c), null,
                new dev.chysalis.unfurl.design.Motion(true, dev.chysalis.unfurl.design.Easing.SINE, true, true, 900)));
    }

    /**
     * A contraption two blocks wide and two high: a stone base under both cells and an oak crate that slides
     * from the left cell to the right one (state 2), then rises into the upper right cell (state 3).
     */
    public static Design lift() {
        BlockState stone = Blocks.SMOOTH_STONE.defaultBlockState(), oak = Blocks.OAK_PLANKS.defaultBlockState();
        dev.chysalis.unfurl.design.Size size = new dev.chysalis.unfurl.design.Size(2, 2, 1);
        List<List<VoxelGrid<BlockState>>> frames = new java.util.ArrayList<>();
        int[][] crate = {{0, 0}, {1, 0}, {1, 1}}; // cell (i, j) of the crate per state
        for (int[] c : crate) {
            List<VoxelGrid<BlockState>> f = new java.util.ArrayList<>();
            for (int n = 0; n < size.cells(); n++) f.add(VoxelGrid.empty());
            for (int i = 0; i < 2; i++) fill(f.get(size.index(i, 0, 0)), stone, 0, 0, 0, 16, 2, 16);
            VoxelGrid<BlockState> g = f.get(size.index(c[0], c[1], 0));
            fill(g, oak, 3, c[1] == 0 ? 2 : 0, 3, 13, c[1] == 0 ? 12 : 10, 13);
            frames.add(f);
        }
        return new Design(PieceKind.CONTRAPTION, frames.get(0), new Design.Animation(3, 0, frames),
                new dev.chysalis.unfurl.design.Motion(true, dev.chysalis.unfurl.design.Easing.QUAD, true, true, 500), size);
    }

    /** Spruce slab with a birch cross. */
    public static Design trapdoor() {
        VoxelGrid<BlockState> g = VoxelGrid.empty();
        fill(g, Blocks.SPRUCE_PLANKS.defaultBlockState(), 0, 0, 0, 16, 3, 16);
        BlockState birch = Blocks.BIRCH_PLANKS.defaultBlockState();
        fill(g, birch, 7, 0, 0, 9, 3, 16);
        fill(g, birch, 0, 0, 7, 16, 3, 9);
        return new Design(PieceKind.TRAPDOOR, List.of(g));
    }

    /** Oak frame on four legs, red blanket, white pillow and a headboard. */
    public static Design bed() {
        BlockState oak = Blocks.OAK_PLANKS.defaultBlockState();
        BlockState red = Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState();
        BlockState white = Blocks.WOOL.white().defaultBlockState();
        VoxelGrid<BlockState> foot = VoxelGrid.empty(), head = VoxelGrid.empty();
        for (VoxelGrid<BlockState> g : List.of(foot, head)) {
            fill(g, oak, 0, 3, 0, 16, 5, 16);
            fill(g, red, 1, 5, 0, 15, 9, 16);
        }
        // legs at the outer corners
        fill(foot, oak, 0, 0, 13, 3, 3, 16);
        fill(foot, oak, 13, 0, 13, 16, 3, 16);
        fill(head, oak, 0, 0, 0, 3, 3, 3);
        fill(head, oak, 13, 0, 0, 16, 3, 3);
        // pillow and headboard at the back of the head cell
        fill(head, white, 2, 9, 3, 14, 11, 9);
        fill(head, oak, 0, 3, 0, 16, 15, 2);
        return new Design(PieceKind.BED, List.of(foot, head));
    }

    private static void fill(VoxelGrid<BlockState> g, BlockState m, int x0, int y0, int z0, int x1, int y1, int z1) {
        int mi = g.materialIndex(m);
        for (int z = z0; z < z1; z++)
            for (int y = y0; y < y1; y++)
                for (int x = x0; x < x1; x++) g.set(Voxels.index(x, y, z), mi);
    }
}
