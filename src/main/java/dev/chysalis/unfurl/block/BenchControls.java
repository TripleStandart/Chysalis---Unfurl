package dev.chysalis.unfurl.block;

import dev.chysalis.unfurl.design.Design;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The physical controls on the Joinery Bench, in model space (the model as drawn for facing = north; the
 * blockstate turns it). Front (north) face: mode lever, "states" slider, "frames between" slider. Side
 * (west face as modelled, on the right of someone facing the front): the frame scrubber and the previous / next state
 * buttons, and the tween button between them. One class for hit tests (server and client) and knob positions (renderer).
 */
public final class BenchControls {
    public enum Control { LEVER, STATES, BETWEEN, SCRUB, PREV, NEXT, TWEEN }

    /** A control's area on a model face, in model pixels: u along the face, v up. */
    record Area(Control c, Direction face, double u0, double u1, double v0, double v1) {
        boolean contains(Direction f, double u, double v) {
            return f == face && u >= u0 && u <= u1 && v >= v0 && v <= v1;
        }
    }

    // front face (model north, z = 0): u = model x; west face (model x = 0): u = model z
    public static final double STATES_X = 7, BETWEEN_X = 3, TRACK_Y0 = 2, TRACK_Y1 = 13;
    public static final double SCRUB_Y = 10, SCRUB_Z0 = 3, SCRUB_Z1 = 13;

    private static final Area[] AREAS = {
            new Area(Control.LEVER, Direction.NORTH, 10.5, 14.5, 4.5, 13.5),
            new Area(Control.STATES, Direction.NORTH, STATES_X - 1.5, STATES_X + 1.5, TRACK_Y0 - 1, TRACK_Y1 + 1),
            new Area(Control.BETWEEN, Direction.NORTH, BETWEEN_X - 1.5, BETWEEN_X + 1.5, TRACK_Y0 - 1, TRACK_Y1 + 1),
            new Area(Control.SCRUB, Direction.WEST, SCRUB_Z0 - 1, SCRUB_Z1 + 1, SCRUB_Y - 1.5, SCRUB_Y + 1.5),
            new Area(Control.PREV, Direction.WEST, 1.5, 5.5, 2.5, 6.5),
            new Area(Control.NEXT, Direction.WEST, 10.5, 14.5, 2.5, 6.5),
            new Area(Control.TWEEN, Direction.WEST, 6, 10, 2.5, 6.5),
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

    // ---- values <-> knob positions --------------------------------------------------------------------

    public static int statesFrom(double v) {
        return clamp(2 + (int) Math.round((v - TRACK_Y0) / (TRACK_Y1 - TRACK_Y0) * (Design.Animation.MAX_STATES - 2)),
                2, Design.Animation.MAX_STATES);
    }

    public static int betweenFrom(double v) {
        return clamp((int) Math.round((v - TRACK_Y0) / (TRACK_Y1 - TRACK_Y0) * Design.Animation.MAX_BETWEEN), 0,
                Design.Animation.MAX_BETWEEN);
    }

    /** Scrub position 0..between+1 (0 = current state, between+1 = next state) from the u of a click. */
    public static int scrubFrom(double u, int between) {
        return clamp((int) Math.round((u - SCRUB_Z0) / (SCRUB_Z1 - SCRUB_Z0) * (between + 1)), 0, between + 1);
    }

    public static double statesKnobY(int states) {
        return TRACK_Y0 + (states - 2) / (double) (Design.Animation.MAX_STATES - 2) * (TRACK_Y1 - TRACK_Y0);
    }

    public static double betweenKnobY(int between) {
        return TRACK_Y0 + between / (double) Design.Animation.MAX_BETWEEN * (TRACK_Y1 - TRACK_Y0);
    }

    public static double scrubKnobZ(int scrub, int between) {
        return SCRUB_Z0 + scrub / (double) (between + 1) * (SCRUB_Z1 - SCRUB_Z0);
    }

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
