package dev.chysalis.unfurl.block;

import dev.chysalis.unfurl.design.Orient;
import dev.chysalis.unfurl.design.PieceKind;
import dev.chysalis.unfurl.design.Size;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a Joinery Bench's build frame is: by default on top of the bench, extending to the builder's right
 * (width), up (height) and away from the builder (depth). The builder stands in front of the bench, which
 * faces them. The frame can be moved (offset, in canonical cell units from the block above the bench) as
 * long as it stays attached to the bench ({@link #attached}).
 */
public final class BenchFrame {
    private BenchFrame() {}

    /** One cell of the frame: its index in the design and its world position. */
    public record Cell(int i, int j, int k, int index, BlockPos pos) {}

    /** Canonical offset of the frame's first cell from the block above the bench. */
    public record Offset(int x, int y, int z) {
        public static final Offset ZERO = new Offset(0, 0, 0);

        public Offset plus(int a, int s) {
            return new Offset(x + (a == 0 ? s : 0), y + (a == 1 ? s : 0), z + (a == 2 ? s : 0));
        }

        public int pack() {
            return (x + 32 & 63) | (y + 32 & 63) << 6 | (z + 32 & 63) << 12;
        }

        public static Offset unpack(int v) {
            return new Offset((v & 63) - 32, (v >> 6 & 63) - 32, (v >> 12 & 63) - 32);
        }
    }

    public static List<Cell> cells(BlockPos bench, Direction facing, PieceKind kind) {
        return cells(bench, facing, Size.of(kind), Offset.ZERO);
    }

    public static List<Cell> cells(BlockPos bench, Direction facing, Size size, Offset off) {
        List<Cell> out = new ArrayList<>(size.cells());
        BlockPos origin = bench.above();
        int front = facing.get2DDataValue();
        for (int k = 0; k < size.d(); k++)
            for (int j = 0; j < size.h(); j++)
                for (int i = 0; i < size.w(); i++) {
                    int[] o = Orient.cellOffset(i + off.x(), j + off.y(), k + off.z(), front);
                    out.add(new Cell(i, j, k, size.index(i, j, k), origin.offset(o[0], o[1], o[2])));
                }
        return out;
    }

    /** The bench itself in frame coordinates (canonical, from the block above it). */
    static final int BX = 0, BY = -1, BZ = 0;

    /**
     * A frame stays attached to the bench: it doesn't cover the bench and at least one of its cells
     * touches a face of the bench.
     */
    public static boolean attached(Size s, Offset o) {
        if (inBox(s, o, BX, BY, BZ)) return false;
        return inBox(s, o, BX + 1, BY, BZ) || inBox(s, o, BX - 1, BY, BZ) || inBox(s, o, BX, BY + 1, BZ)
                || inBox(s, o, BX, BY - 1, BZ) || inBox(s, o, BX, BY, BZ + 1) || inBox(s, o, BX, BY, BZ - 1);
    }

    static boolean inBox(Size s, Offset o, int x, int y, int z) {
        return s.contains(x - o.x(), y - o.y(), z - o.z());
    }
}
