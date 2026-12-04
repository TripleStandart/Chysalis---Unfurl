package dev.chysalis.unfurl.design;

/**
 * What a chiseled design becomes, and the size of its build frame in blocks.
 * Width runs to the builder's right, height up, depth away from the builder.
 */
public enum PieceKind {
    DOOR(1, 2, 1),
    TRAPDOOR(1, 1, 1),
    BED(1, 1, 2),
    FENCE_GATE(1, 1, 1),
    BUTTON(1, 1, 1),
    LEVER(1, 1, 1),
    PRESSURE_PLATE(1, 1, 1),
    LADDER(1, 1, 1),
    WINDOW(2, 1, 1),
    SLIDING_DOOR(2, 2, 1),
    /** Free-size piece with any number of states, toggled by clicking it. */
    CONTRAPTION(1, 1, 1);

    public final int width, height, depth;

    PieceKind(int width, int height, int depth) {
        this.width = width;
        this.height = height;
        this.depth = depth;
    }

    /** Sliding pieces: the left half slides over (behind) the right half when opened. */
    public boolean sliding() {
        return this == WINDOW || this == SLIDING_DOOR;
    }

    /** Only contraptions take the size set on the bench; the vanilla kinds keep their fixed frame. */
    public boolean resizable() {
        return this == CONTRAPTION;
    }

    public Size size() {
        return Size.of(this);
    }

    public int cells() {
        return width * height * depth;
    }

    /** Index of cell (i, j, k) in a design's cell list. */
    public int index(int i, int j, int k) {
        return i + width * (j + height * k);
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public static PieceKind byId(String id) {
        for (PieceKind k : values()) if (k.id().equals(id)) return k;
        return null;
    }

    public static PieceKind byOrdinal(int i) {
        PieceKind[] v = values();
        return v[Math.floorMod(i, v.length)];
    }
}
