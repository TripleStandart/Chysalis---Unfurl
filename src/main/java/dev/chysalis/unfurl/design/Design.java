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
 * in the canonical orientation (see {@link Orient}), indexed by {@link PieceKind#index}.
 *
 * <p>Immutable by convention: the grids are copied in and must not be modified. The same record backs the
 * item component and the block entities of every placed part.
 */
public record Design(PieceKind kind, List<VoxelGrid<BlockState>> cells) {

    public Design {
        if (cells.size() != kind.cells()) {
            throw new IllegalArgumentException(kind + " needs " + kind.cells() + " cells, got " + cells.size());
        }
        cells = List.copyOf(cells);
    }

    public VoxelGrid<BlockState> cell(int i, int j, int k) {
        return cells.get(kind.index(i, j, k));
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

    public int bitCount() {
        int n = 0;
        for (VoxelGrid<BlockState> g : cells) n += g.filledCount();
        return n;
    }

    // ------------------------------------------------------------------------------------------------

    private static final Codec<PieceKind> KIND = Codec.STRING.comapFlatMap(
            s -> {
                PieceKind k = PieceKind.byId(s);
                return k != null ? DataResult.success(k) : DataResult.error(() -> "unknown piece kind " + s);
            },
            PieceKind::id);

    public static final Codec<Design> CODEC = RecordCodecBuilder.<Design>create(i -> i.group(
            KIND.fieldOf("kind").forGetter(Design::kind),
            ChysalisApi.GRID_CODEC.listOf().fieldOf("cells").forGetter(Design::cells)
    ).apply(i, (kind, cells) -> new Design(kind, fit(kind, cells))));

    public static final StreamCodec<ByteBuf, Design> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

    /** Pads / trims a cell list read from disk so a damaged entry can't throw. */
    private static List<VoxelGrid<BlockState>> fit(PieceKind kind, List<VoxelGrid<BlockState>> cells) {
        List<VoxelGrid<BlockState>> out = new ArrayList<>(cells.subList(0, Math.min(cells.size(), kind.cells())));
        while (out.size() < kind.cells()) out.add(VoxelGrid.empty());
        return out;
    }
}
