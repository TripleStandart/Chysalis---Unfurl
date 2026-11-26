package dev.chysalis.unfurl.block;

import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.design.PieceKind;
import dev.chysalis.voxel.VoxelGrid;
import net.minecraft.world.level.block.state.BlockState;

/** A block that shows one cell of a chiseled {@link Design}. */
public interface PieceBlock {
    PieceKind kind();

    /** This part's voxels in world orientation for the given block state. */
    VoxelGrid<BlockState> worldGrid(Design design, BlockState state);

    /** One drawn frame of an animated design in world orientation for this state (frame 0 = inactive look). */
    VoxelGrid<BlockState> frameGrid(Design design, BlockState state, int frame);

    /** One block of a placed piece, relative to the piece's anchor block. */
    record PieceCell(int dx, int dy, int dz, BlockState state) {}

    /**
     * True for the block that draws the whole piece while it moves smoothly (parts may cross from one block
     * into another); the other blocks of the piece hide meanwhile. Single-block pieces: always.
     */
    default boolean isAnchor(BlockState state) {
        return true;
    }

    /** All blocks of the piece for its anchor's state (anchor first). Single-block pieces: just this one. */
    default java.util.List<PieceCell> pieceCells(BlockState anchor) {
        return java.util.List.of(new PieceCell(0, 0, 0, anchor));
    }

    /** The property that switches the piece between its two looks (open / powered), or null (beds, ladders). */
    default net.minecraft.world.level.block.state.properties.BooleanProperty activeProperty() {
        return null;
    }
}
