package dev.chysalis.unfurl.block;

import dev.chysalis.unfurl.design.Orient;
import dev.chysalis.unfurl.design.PieceKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a Joinery Bench's build frame is: on top of the bench, extending to the builder's right (width),
 * up (height) and away from the builder (depth). The builder stands in front of the bench, which faces them.
 */
public final class BenchFrame {
    private BenchFrame() {}

    /** One cell of the frame: its index in the design and its world position. */
    public record Cell(int i, int j, int k, int index, BlockPos pos) {}

    public static List<Cell> cells(BlockPos bench, Direction facing, PieceKind kind) {
        List<Cell> out = new ArrayList<>(kind.cells());
        BlockPos origin = bench.above();
        int front = facing.get2DDataValue();
        for (int k = 0; k < kind.depth; k++)
            for (int j = 0; j < kind.height; j++)
                for (int i = 0; i < kind.width; i++) {
                    int[] o = Orient.cellOffset(i, j, k, front);
                    out.add(new Cell(i, j, k, kind.index(i, j, k), origin.offset(o[0], o[1], o[2])));
                }
        return out;
    }
}
