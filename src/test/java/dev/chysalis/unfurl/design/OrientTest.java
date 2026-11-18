package dev.chysalis.unfurl.design;

import dev.chysalis.voxel.VoxelTransforms;
import dev.chysalis.voxel.Voxels;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
