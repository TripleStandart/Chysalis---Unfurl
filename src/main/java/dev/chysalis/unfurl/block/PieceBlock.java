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

    /**
     * One block of a placed piece, relative to the piece's anchor block. cell: index of its cell in the
     * design when the block state can't tell (contraptions keep it in the block entity), else -1.
     */
    record PieceCell(int dx, int dy, int dz, BlockState state, int cell) {
        public PieceCell(int dx, int dy, int dz, BlockState state) {
            this(dx, dy, dz, state, -1);
        }
    }

    /** This part's voxels; blocks that keep their cell in the block entity override this. */
    default VoxelGrid<BlockState> worldGrid(Design design, BlockState state, PieceBlockEntity be) {
        return worldGrid(design, state);
    }

    /** Frame f of one block of the piece (see {@link #pieceCells(BlockState, Design)}). */
    default VoxelGrid<BlockState> frameGrid(Design design, PieceCell cell, int frame) {
        return frameGrid(design, cell.state(), frame);
    }

    /** All blocks of the piece for its anchor's state and design (the size of a contraption is in the design). */
    default java.util.List<PieceCell> pieceCells(BlockState anchor, Design design) {
        return pieceCells(anchor);
    }

    /** The anchor test for blocks that keep their cell in the block entity. */
    default boolean isAnchor(BlockState state, PieceBlockEntity be) {
        return isAnchor(state);
    }

    /**
     * Where the piece is along its motion: 0 = first state (closed), 1 = last state (open), -1 for pieces
     * that don't move (beds, ladders).
     */
    default float openAmount(BlockState state, Design design) {
        var p = activeProperty();
        return p == null ? -1 : state.getValue(p) ? 1 : 0;
    }

    /** The state at the start of the motion (closed / first state). */
    default BlockState closedState(BlockState state) {
        var p = activeProperty();
        return p == null ? state : state.setValue(p, false);
    }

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
