package dev.chysalis.unfurl.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The mode lever on the Joinery Bench's front, in model space (the model as drawn for facing = north; the
 * blockstate turns it). Everything else (animation, frame size and position) is in the bench screen.
 */
public final class BenchControls {
    public enum Control { LEVER }

    /** A control's area on a model face, in model pixels: u along the face, v up. */
    record Area(Control c, Direction face, double u0, double u1, double v0, double v1) {
        boolean contains(Direction f, double u, double v) {
            return f == face && u >= u0 && u <= u1 && v >= v0 && v <= v1;
        }
    }

    private static final Area[] AREAS = {
            new Area(Control.LEVER, Direction.NORTH, 10.5, 14.5, 4.5, 13.5),
    };

    private BenchControls() {}

    /** Click in model space: face, u, v (pixels). */
    public record Hit(Control control, double u, double v) {}

    /** The control under a click on the bench, or null. */
    public static Hit at(BlockState state, BlockPos pos, BlockHitResult hit) {
        Direction facing = state.getValue(JoineryBenchBlock.FACING);
        int turns = turns(facing);
        Direction face = hit.getDirection();
        if (face.getAxis().isVertical()) return null;
        for (int t = 0; t < turns; t++) face = face.getCounterClockWise();
        Vec3 p = hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
        double x = p.x, z = p.z;
        for (int t = 0; t < turns; t++) { // world -> model: undo the clockwise blockstate turn
            double nx = z, nz = 1 - x;
            x = nx;
            z = nz;
        }
        double u = (face == Direction.NORTH || face == Direction.SOUTH ? x : z) * 16, v = p.y * 16;
        for (Area a : AREAS) if (a.contains(face, u, v)) return new Hit(a.c(), u, v);
        return null;
    }

    /** Quarter turns (clockwise from above) of the blockstate model for a facing. */
    public static int turns(Direction facing) {
        return switch (facing) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
    }
}
