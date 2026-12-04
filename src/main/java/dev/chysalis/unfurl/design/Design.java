package dev.chysalis.unfurl.design;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.chysalis.api.ChysalisApi;
import dev.chysalis.voxel.VoxelGrid;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A captured chiseled design: what it becomes ({@link PieceKind}) and one voxel grid per cell of its frame,
 * in the canonical orientation (see {@link Orient}), indexed by {@link Size#index} (the kind's fixed size, or the bench's size for a contraption).
 *
 * <p>Immutable by convention: the grids are copied in and must not be modified. The same record backs the
 * item component and the block entities of every placed part.
 */
public record Design(PieceKind kind, List<VoxelGrid<BlockState>> cells, Animation animation, Motion motion, Size size) {

    /**
     * Frames of an animated design, drawn on the bench: {@code states} key states with {@code between}
     * in-between frames from each state to the next. Frame f holds one canonical grid per cell; frame 0 is
     * state 0 (= {@link #cells}), state s is frame {@code s * (between + 1)}. Doors and trapdoors use state 0
     * as closed and state 1 as open and play the frames between them when they open / close.
     */
    public record Animation(int states, int between, List<List<VoxelGrid<BlockState>>> frames) {
        public static final int MAX_STATES = 8, MAX_BETWEEN = 15;

        public Animation {
            frames = frames.stream().map(List::copyOf).toList();
        }

        public static int frameCount(int states, int between) {
            return (states - 1) * (between + 1) + 1;
        }

        public int stateFrame(int s) {
            return s * (between + 1);
        }
    }

    public Design(PieceKind kind, List<VoxelGrid<BlockState>> cells) {
        this(kind, cells, null, null, null);
    }

    public Design(PieceKind kind, List<VoxelGrid<BlockState>> cells, Animation animation, Motion motion) {
        this(kind, cells, animation, motion, null);
    }

    public Design(PieceKind kind, List<VoxelGrid<BlockState>> cells, Animation animation) {
        this(kind, cells, animation, null, null);
    }

    /** The same design moving another way. */
    public Design withMotion(Motion m) {
        return new Design(kind, cells, animation, m, size);
    }

    /** Number of key states (1 for a still design). */
    public int keyStates() {
        return animation == null ? 1 : animation.states();
    }

    /** Frame index of key state s. */
    public int stateFrame(int s) {
        return animation == null ? 0 : animation.stateFrame(s);
    }

    /**
     * Motion of designs saved before 0.6 (no motion field): still designs and key-state-only animations move
     * smoothly; animations with in-between frames keep playing their frames as they did.
     */
    static Motion legacyMotion(Animation a) {
        return a != null && a.between() > 0 ? new Motion(false, Easing.LINEAR, false, false, 0) : Motion.DEFAULT;
    }

    public Design {
        if (size == null || !kind.resizable()) size = Size.of(kind);
        if (cells.size() != size.cells()) {
            throw new IllegalArgumentException(kind + " " + size + " needs " + size.cells() + " cells, got " + cells.size());
        }
        cells = List.copyOf(cells);
        if (animation != null && (animation.frames().size() != Animation.frameCount(animation.states(), animation.between())
                || animation.states() < 2 || !framesFit(animation, cells.size()))) {
            animation = null;
        }
        if (motion == null) motion = Motion.DEFAULT;
    }

    private static boolean framesFit(Animation a, int cells) {
        for (List<VoxelGrid<BlockState>> f : a.frames()) if (f.size() != cells) return false;
        return true;
    }

    public boolean animated() {
        return animation != null;
    }

    /** Number of frames (1 for a still design). */
    public int frameCount() {
        return animation == null ? 1 : animation.frames().size();
    }

    /** Cell (i, j, k) of frame f (frame 0 / still designs: {@link #cells}). */
    public VoxelGrid<BlockState> cell(int frame, int i, int j, int k) {
        if (animation == null || frame <= 0) return cell(i, j, k);
        List<VoxelGrid<BlockState>> f = animation.frames().get(Math.min(frame, animation.frames().size() - 1));
        return f.get(size.index(i, j, k));
    }

    /**
     * Frame index of the "open" look of an animated design: the last state (states in between are key
     * frames the opening passes through). 0 for still designs.
     */
    public int openFrame() {
        return animation == null ? 0 : animation.frames().size() - 1;
    }

    public VoxelGrid<BlockState> cell(int i, int j, int k) {
        return cells.get(size.index(i, j, k));
    }

    /** Material with the most bits over all cells (for the item name), or null if empty. */
    public BlockState mainMaterial() {
        Map<BlockState, Integer> counts = materialCounts();
        BlockState best = null;
        int bestN = 0;
        for (var e : counts.entrySet()) {
            if (e.getValue() > bestN) {
                best = e.getKey();
                bestN = e.getValue();
            }
        }
        return best;
    }

    /** Bits per material over all cells, in first-seen order. */
    public Map<BlockState, Integer> materialCounts() {
        Map<BlockState, Integer> out = new java.util.LinkedHashMap<>();
        for (VoxelGrid<BlockState> g : cells) {
            int[] c = g.counts();
            for (int m = 1; m < c.length; m++) {
                if (c[m] > 0) out.merge(g.palette().get(m - 1), c[m], Integer::sum);
            }
        }
        return out;
    }

    /**
     * What the piece is worth in bits, per material. An animation is one object in different poses, so it
     * is worth, per material, the most bits any of its frames uses (copied or tweened frames cost nothing).
     */
    public Map<BlockState, Integer> value() {
        return animation == null ? materialCounts() : maxCounts(animation.frames());
    }

    /** Total bits the piece is worth (sum of {@link #value()}). */
    public int bitCount() {
        int n = 0;
        for (int c : value().values()) n += c;
        return n;
    }

    /** Bits per material of one frame (all its cells). */
    public static Map<BlockState, Integer> counts(List<VoxelGrid<BlockState>> frame) {
        Map<BlockState, Integer> out = new java.util.LinkedHashMap<>();
        for (VoxelGrid<BlockState> g : frame) {
            if (g == null) continue;
            int[] c = g.counts();
            for (int m = 1; m < c.length; m++) if (c[m] > 0) out.merge(g.palette().get(m - 1), c[m], Integer::sum);
        }
        return out;
    }

    /** Per material, the most bits any of the frames uses. */
    public static Map<BlockState, Integer> maxCounts(java.util.Collection<List<VoxelGrid<BlockState>>> frames) {
        Map<BlockState, Integer> out = new java.util.LinkedHashMap<>();
        for (List<VoxelGrid<BlockState>> f : frames) counts(f).forEach((m, n) -> out.merge(m, n, Math::max));
        return out;
    }

    // ------------------------------------------------------------------------------------------------

    private static final Codec<PieceKind> KIND = Codec.STRING.comapFlatMap(
            s -> {
                PieceKind k = PieceKind.byId(s);
                return k != null ? DataResult.success(k) : DataResult.error(() -> "unknown piece kind " + s);
            },
            PieceKind::id);

    private static final Codec<Animation> ANIMATION = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("states").forGetter(Animation::states),
            Codec.INT.fieldOf("between").forGetter(Animation::between),
            ChysalisApi.GRID_CODEC.listOf().listOf().fieldOf("frames").forGetter(Animation::frames)
    ).apply(i, Animation::new));

    public static final Codec<Design> CODEC = RecordCodecBuilder.<Design>create(i -> i.group(
            KIND.fieldOf("kind").forGetter(Design::kind),
            ChysalisApi.GRID_CODEC.listOf().fieldOf("cells").forGetter(Design::cells),
            ANIMATION.optionalFieldOf("animation").forGetter(d -> java.util.Optional.ofNullable(d.animation())),
            Motion.CODEC.optionalFieldOf("motion").forGetter(d -> java.util.Optional.of(d.motion())),
            Size.CODEC.optionalFieldOf("size").forGetter(d -> d.kind().resizable() ? java.util.Optional.of(d.size()) : java.util.Optional.empty())
    ).apply(i, (kind, cells, anim, motion, sz) -> {
        Size size = kind.resizable() ? sz.orElse(Size.of(kind)) : Size.of(kind);
        Animation a = anim.map(x -> fitAnim(size, x)).orElse(null);
        return new Design(kind, fit(size, cells), a, motion.orElseGet(() -> legacyMotion(a)), size);
    }));

    private static Animation fitAnim(Size size, Animation a) {
        List<List<VoxelGrid<BlockState>>> frames = new ArrayList<>();
        for (List<VoxelGrid<BlockState>> f : a.frames()) frames.add(fit(size, f));
        return new Animation(a.states(), a.between(), frames);
    }

    public static final StreamCodec<ByteBuf, Design> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

    /** Pads / trims a cell list read from disk so a damaged entry can't throw. */
    private static List<VoxelGrid<BlockState>> fit(Size size, List<VoxelGrid<BlockState>> cells) {
        List<VoxelGrid<BlockState>> out = new ArrayList<>(cells.subList(0, Math.min(cells.size(), size.cells())));
        while (out.size() < size.cells()) out.add(VoxelGrid.empty());
        return out;
    }
}
