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

    /** The property that switches the piece between its two looks (open / powered), or null (beds, ladders). */
    default net.minecraft.world.level.block.state.properties.BooleanProperty activeProperty() {
        return null;
    }
}
