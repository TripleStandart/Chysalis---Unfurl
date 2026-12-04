package dev.chysalis.unfurl.net;

import dev.chysalis.unfurl.design.Size;
import dev.chysalis.voxel.VoxelGrid;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BenchRemapTest {
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static List cells(Size s, int filledIndex) {
        List out = new ArrayList();
        for (int n = 0; n < s.cells(); n++) {
            VoxelGrid g = VoxelGrid.empty();
            if (n == filledIndex) g.set(0, g.materialIndex("m"));
            out.add(g);
        }
        return out;
    }

    @Test
    @SuppressWarnings("unchecked")
    void keepsCellsByPosition() {
        Size from = new Size(2, 1, 1), to = new Size(2, 2, 1);
        var out = BenchOps.remap(cells(from, 1), from, to);
        assertNotNull(out);
        assertEquals(4, out.size());
        assertEquals(1, ((VoxelGrid<?>) out.get(to.index(1, 0, 0))).filledCount());
        assertEquals(0, ((VoxelGrid<?>) out.get(to.index(1, 1, 0))).filledCount());
    }

    @Test
    @SuppressWarnings("unchecked")
    void refusesToDropBits() {
        Size from = new Size(2, 1, 1), to = new Size(1, 1, 1);
        assertNull(BenchOps.remap(cells(from, 1), from, to));
        assertNotNull(BenchOps.remap(cells(from, 0), from, to));
    }
}
