package dev.chysalis.unfurl.design;

import dev.chysalis.voxel.VoxelTransforms;
import dev.chysalis.voxel.Voxels;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrientTest {
    /** Voxels with z in [z0, z1), everything else empty. */
    private static byte[] slabZ(int z0, int z1) {
        byte[] v = new byte[Voxels.SIZE];
        for (int z = z0; z < z1; z++)
            for (int y = 0; y < 16; y++)
                for (int x = 0; x < 16; x++) v[Voxels.index(x, y, z)] = 1;
        return v;
    }

    private static byte[] slabX(int x0, int x1) {
        byte[] v = new byte[Voxels.SIZE];
        for (int z = 0; z < 16; z++)
            for (int y = 0; y < 16; y++)
                for (int x = x0; x < x1; x++) v[Voxels.index(x, y, z)] = 1;
        return v;
    }

    private static byte[] slabY(int y0, int y1) {
        byte[] v = new byte[Voxels.SIZE];
        for (int z = 0; z < 16; z++)
            for (int y = y0; y < y1; y++)
                for (int x = 0; x < 16; x++) v[Voxels.index(x, y, z)] = 1;
        return v;
    }

    @Test
    void canonicalIsSouth() {
        byte[] front = slabZ(13, 16);
        assertArrayEquals(front, Orient.toWorld(front, Orient.SOUTH));
        assertArrayEquals(new int[]{0, 0, -1}, Orient.cellOffset(0, 0, 1, Orient.SOUTH));
        assertArrayEquals(new int[]{1, 0, 0}, Orient.cellOffset(1, 0, 0, Orient.SOUTH));
    }

    @Test
    void frontTurnsToTheRequestedSide() {
        byte[] front = slabZ(13, 16); // the design's front face, canonical +z
        assertArrayEquals(slabZ(0, 3), Orient.toWorld(front, Orient.NORTH));
        assertArrayEquals(slabX(13, 16), Orient.toWorld(front, Orient.EAST));
        assertArrayEquals(slabX(0, 3), Orient.toWorld(front, Orient.WEST));
    }

    @Test
    void cellsFollowTheFront() {
        // "away from the builder" is the opposite of the front
        assertArrayEquals(new int[]{0, 0, 1}, Orient.cellOffset(0, 0, 1, Orient.NORTH));
        assertArrayEquals(new int[]{-1, 0, 0}, Orient.cellOffset(0, 0, 1, Orient.EAST));
        assertArrayEquals(new int[]{1, 0, 0}, Orient.cellOffset(0, 0, 1, Orient.WEST));
        // "to the builder's right": builder faces north when the front is south, so right = east
        assertArrayEquals(new int[]{0, 0, -1}, Orient.cellOffset(1, 0, 0, Orient.EAST));
        assertArrayEquals(new int[]{-1, 0, 0}, Orient.cellOffset(1, 0, 0, Orient.NORTH));
    }

    @Test
    void roundTrip() {
        byte[] v = new byte[Voxels.SIZE];
        v[Voxels.index(1, 2, 3)] = 4;
        v[Voxels.index(15, 0, 9)] = 2;
        for (int f = 0; f < 4; f++) assertArrayEquals(v, Orient.toCanonical(Orient.toWorld(v, f), f));
    }

    @Test
    void doorOpensAlongTheLeftHingeSide() {
        // closed panel at the front, left hinge = west (x = 0) in the canonical frame
        assertArrayEquals(slabX(0, 3), VoxelTransforms.rotate(slabZ(13, 16), Voxels.AXIS_Y, 3));
        assertArrayEquals(slabX(13, 16), VoxelTransforms.rotate(slabZ(13, 16), Voxels.AXIS_Y, 1));
    }

    @Test
    void trapdoorOpensAgainstTheBack() {
        assertArrayEquals(slabZ(0, 3), VoxelTransforms.rotate(slabY(0, 3), Voxels.AXIS_X, 3));
    }

    @Test
    void kindIndex() {
        assertEquals(1, PieceKind.DOOR.index(0, 1, 0));
        assertEquals(1, PieceKind.BED.index(0, 0, 1));
        assertEquals(2, PieceKind.BED.cells());
    }

    // ---- doors and trapdoors (handle / thick edge must not jump when opening) ----

    /** A door panel at the front (z 13..15) with a knob voxel at the builder's right, sticking out back. */
    private static byte[] doorWithKnob() {
        byte[] v = slabZ(13, 16);
        v[Voxels.index(13, 8, 12)] = 1; // knob near the free (right) edge
        return v;
    }

    @Test
    void leftDoorOpensWithHingeAtFrontAndKnobAtTheBack() {
        byte[] d = doorWithKnob();
        int zmin = Orient.extent(d, Voxels.AXIS_Z)[0];
        assertEquals(12, zmin);
        byte[] open = Orient.doorOpen(d, false, zmin);
        // panel against the hinge side (west, x small): front panel voxel at the hinge end stays at the front
        assertEquals(1, open[Voxels.index(1, 0, 15)], "hinge end stays at the front");
        assertEquals(0, open[Voxels.index(14, 0, 15)], "nothing left on the far side");
        // knob: x 13 -> z' = 2 (back, free edge), z 12 -> x' = 0
        assertEquals(1, open[Voxels.index(0, 8, 2)], "knob moves with the free edge");
        assertEquals(Orient.extent(d, Voxels.AXIS_X)[1] - Orient.extent(d, Voxels.AXIS_X)[0],
                Orient.extent(open, Voxels.AXIS_Z)[1] - Orient.extent(open, Voxels.AXIS_Z)[0]);
    }

    @Test
    void rightDoorIsTheMirrorImage() {
        byte[] d = doorWithKnob();
        int zmin = Orient.extent(d, Voxels.AXIS_Z)[0];
        assertArrayEquals(VoxelTransforms.mirror(Orient.doorOpen(d, false, zmin), Voxels.AXIS_X), Orient.doorOpen(d, true, zmin));
        byte[] closed = Orient.doorClosed(d, true);
        assertEquals(1, closed[Voxels.index(2, 8, 12)], "right hinge: knob on the left");
    }

    @Test
    void trapdoorThickFarEdgeEndsAtTheBottom() {
        byte[] d = slabY(0, 2);
        for (int x = 0; x < 16; x++) d[Voxels.index(x, 2, 0)] = 1; // thicker row along the far (hinge) edge
        int ymax = Orient.extent(d, Voxels.AXIS_Y)[1];
        byte[] open = Orient.trapdoorOpen(d, false, ymax);
        // far edge row (z 0) -> bottom (y' 0); stands against the far side (z' small)
        assertEquals(1, open[Voxels.index(5, 0, 0)], "thick row at the bottom");
        assertEquals(1, open[Voxels.index(5, 0, 2)], "...and it is the thick part");
        assertEquals(0, open[Voxels.index(5, 15, 0)], "the thin free edge is at the top");
        assertEquals(1, open[Voxels.index(5, 15, 2)]);
        assertEquals(0, open[Voxels.index(5, 8, 8)], "nothing in the middle of the block");
    }

    @Test
    void topTrapdoorKeepsHingeFar() {
        byte[] d = slabY(0, 2);
        byte[] closed = Orient.trapdoorClosed(d, true);
        assertEquals(1, closed[Voxels.index(3, 15, 3)]);
        assertEquals(0, closed[Voxels.index(3, 0, 3)]);
        byte[] open = Orient.trapdoorOpen(d, true, 1);
        assertEquals(1, open[Voxels.index(3, 8, 0)]);
        assertEquals(0, open[Voxels.index(3, 8, 8)]);
    }

    @Test
    void handleSideIsFoundFromWhatSticksOut() {
        byte[] right = doorWithKnob();                    // knob at x 13
        byte[] left = VoxelTransforms.mirror(right, Voxels.AXIS_X);
        assertFalse(Orient.handleOnLeft(java.util.List.of(right, slabZ(13, 16))));
        assertTrue(Orient.handleOnLeft(java.util.List.of(left, slabZ(13, 16))));
        assertFalse(Orient.handleOnLeft(java.util.List.of(slabZ(13, 16))), "no handle: hinge stays left");
        // a left-handled design becomes the right-handled convention, so the handle swings with the free edge
        byte[] canon = Orient.doorCanonical(left, true);
        assertArrayEquals(right, canon);
        byte[] open = Orient.doorOpen(canon, false, 12);
        assertEquals(1, open[Voxels.index(0, 8, 2)], "handle at the back after opening");
    }
}
