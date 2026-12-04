package dev.chysalis.unfurl.design;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Size of a build frame / design in blocks: width to the builder's right, height up, depth away from the
 * builder. Cells are indexed x first, then y, then z ({@link #index}).
 */
public record Size(int w, int h, int d) {
    /** Hard limit per axis (servers may allow less, see UnfurlConfig). */
    public static final int MAX = 16;

    public Size {
        w = clamp(w);
        h = clamp(h);
        d = clamp(d);
    }

    private static int clamp(int v) {
        return Math.max(1, Math.min(MAX, v));
    }

    public static Size of(PieceKind kind) {
        return new Size(kind.width, kind.height, kind.depth);
    }

    public int cells() {
        return w * h * d;
    }

    public int index(int i, int j, int k) {
        return i + w * (j + h * k);
    }

    public boolean contains(int i, int j, int k) {
        return i >= 0 && j >= 0 && k >= 0 && i < w && j < h && k < d;
    }

    /** Size along axis a (0 = width, 1 = height, 2 = depth). */
    public int axis(int a) {
        return a == 0 ? w : a == 1 ? h : d;
    }

    public Size withAxis(int a, int v) {
        return new Size(a == 0 ? v : w, a == 1 ? v : h, a == 2 ? v : d);
    }

    public static final Codec<Size> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("w").forGetter(Size::w),
            Codec.INT.fieldOf("h").forGetter(Size::h),
            Codec.INT.fieldOf("d").forGetter(Size::d)
    ).apply(i, Size::new));

    /** Packs into one int (5 bits per axis) for the bench payload. */
    public int pack() {
        return w | h << 5 | d << 10;
    }

    public static Size unpack(int v) {
        return new Size(v & 31, v >> 5 & 31, v >> 10 & 31);
    }
}
