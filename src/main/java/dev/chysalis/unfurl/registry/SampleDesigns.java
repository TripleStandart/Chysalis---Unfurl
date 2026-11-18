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
        return List.of(door(), trapdoor(), bed());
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
