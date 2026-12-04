package dev.chysalis.unfurl.design;

/**
 * A rotation about a fixed line parallel to the x or y axis, in voxel units (voxel centres at +0.5).
 * The open looks of still doors, trapdoors and fence gates are quarter turns about such lines (the board's
 * mid-thickness at its hinge edge), so animating with these hinges keeps the hinge in place and ends
 * exactly on the open voxels. Pure Java, unit-tested against {@link Orient} and {@link PieceLooks}.
 */
public record Hinge(double px, double py, double pz, int axis, double degrees) {
    /** Left-hinged door leaf (local space): Orient.doorOpen with this zmin. Right hinge: {@link #mirrorX()}. */
    public static Hinge door(int zmin) {
        return new Hinge((16 - zmin) / 2.0, 0, (16 + zmin) / 2.0, 1, 90);
    }

    /** Lower trapdoor (local space): Orient.trapdoorOpen with this ymax. Upper half: {@link #flipY()}. */
    public static Hinge trapdoor(int ymax) {
        double h = (ymax + 1) / 2.0;
        return new Hinge(0, h, h, 0, -90);
    }

    /** Left leaf of a fence gate (x 0..7): PieceLooks.gateOpen. */
    public static Hinge gateLeft(int z0) {
        return new Hinge((8 - z0) / 2.0, 0, (8 + z0) / 2.0, 1, 90);
    }

    /** Right leaf of a fence gate (x 8..15): PieceLooks.gateOpen. */
    public static Hinge gateRight(int z0) {
        return new Hinge((24 + z0) / 2.0, 0, (8 + z0) / 2.0, 1, -90);
    }

    /** The mirror image across x = 8 (right-hinged doors). */
    public Hinge mirrorX() {
        return new Hinge(16 - px, py, pz, axis, -degrees);
    }

    /** Half a turn about the front-back axis (upper-half trapdoors). */
    public Hinge flipY() {
        return new Hinge(16 - px, 16 - py, pz, axis, -degrees);
    }

    /** Where a point goes at fraction t (same convention as JOML rotationX / rotationY). */
    public double[] apply(double x, double y, double z, double t) {
        double a = Math.toRadians(degrees * t), c = Math.cos(a), s = Math.sin(a);
        double dx = x - px, dy = y - py, dz = z - pz;
        if (axis == 1) return new double[]{px + dx * c + dz * s, y, pz - dx * s + dz * c};
        return new double[]{x, py + dy * c - dz * s, pz + dy * s + dz * c};
    }
}
