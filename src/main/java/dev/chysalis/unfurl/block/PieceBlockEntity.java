package dev.chysalis.unfurl.block;

import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.registry.UnfurlBlocks;
import dev.chysalis.voxel.BoxMesher;
import dev.chysalis.voxel.VoxelGrid;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One placed part of a chiseled door, trapdoor or bed. Every part keeps the whole {@link Design} (so any
 * part can drop the full item) and shows its own cell, oriented for the current block state: facing,
 * hinge, open / closed and half all come from vanilla's state, and the voxels follow.
 *
 * <p>The oriented grid and its collision shape are cached per block state (a door has a handful of
 * states it actually visits). Shape and render queries can come from other threads, hence the
 * concurrent map and the immutable design.
 */
public class PieceBlockEntity extends BlockEntity implements dev.chysalis.api.BitHolder {
    private static final String KEY = "unfurl_design";

    /** Oriented voxels of this part for one block state, and their exact shape. */
    public record Baked(VoxelGrid<BlockState> grid, VoxelShape shape, VoxelShape box) {}

    private volatile Design design;
    /** Contraptions: index of this block's cell in the design (other pieces: from the block state). */
    private volatile int cell;
    /** Client only: meshes and swing state of Unfurl's block entity renderer (opaque here, client classes). */
    public transient Object clientCache;
    private final Map<BlockState, Baked> cache = new ConcurrentHashMap<>();

    /**
     * Client: positions of loaded pieces (any thread may ask). Door animation mods that hide animating
     * blocks from chunk meshing would also drop the piece's block entity from the section and with it
     * Unfurl's renderer; the compat mixin keeps these positions visible.
     */
    public static final java.util.Set<Long> CLIENT_POSITIONS = ConcurrentHashMap.newKeySet();

    public PieceBlockEntity(BlockPos pos, BlockState state) {
        super(UnfurlBlocks.PIECE_ENTITY, pos, state);
    }

    @Override
    public void setLevel(net.minecraft.world.level.Level level) {
        super.setLevel(level);
        if (level.isClientSide()) CLIENT_POSITIONS.add(worldPosition.asLong());
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide()) CLIENT_POSITIONS.remove(worldPosition.asLong());
    }

    /** True if a piece is loaded at this position on the client. */
    public static boolean pieceAt(BlockPos pos) {
        return CLIENT_POSITIONS.contains(pos.asLong());
    }

    public Design design() {
        return design;
    }

    public int cell() {
        return cell;
    }

    /** Server, before {@link #setDesign}: which cell of the design this block shows. */
    public void setCell(int cell) {
        this.cell = cell;
        cache.clear();
        setChanged();
    }

    /** Server: stores the design, then syncs it to clients (which re-mesh the chunk). */
    public void setDesign(Design d) {
        this.design = d;
        cache.clear();
        setChanged();
        if (level != null) {
            BlockState st = getBlockState();
            level.sendBlockUpdated(worldPosition, st, st, Block.UPDATE_ALL);
        }
    }

    /** The voxels and shape of this part in the given state, or null if there is no design yet. */
    public Baked baked(BlockState state) {
        Design d = design;
        if (d == null || !(state.getBlock() instanceof PieceBlock pb)) return null;
        Baked b = cache.get(state);
        if (b == null) {
            VoxelGrid<BlockState> g = pb.worldGrid(d, state, this);
            b = new Baked(g, buildShape(g), boundingBox(g));
            if (cache.size() > 64) cache.clear();
            cache.put(state, b);
        }
        return b;
    }

    /** Exact shape for the state; a full block while the design is missing so the block stays breakable. */
    public VoxelShape shape(BlockState state) {
        Baked b = baked(state);
        return b == null ? Shapes.block() : b.shape();
    }

    /** Outline / click shape: exact collision, but the click target. */
    public VoxelShape outline(BlockState state) {
        Baked b = baked(state);
        return b == null ? Shapes.block() : b.box();
    }

    /**
     * Bounding box of the voxels (inside the block): what the crosshair hits. Gaps and holes in a design
     * still count as the piece, so a one-voxel gap is not a miss.
     */
    static VoxelShape boundingBox(VoxelGrid<BlockState> g) {
        byte[] v = g.raw();
        int x0 = 16, y0 = 16, z0 = 16, x1 = -1, y1 = -1, z1 = -1;
        for (int i = 0; i < v.length; i++) {
            if (v[i] == 0) continue;
            int x = dev.chysalis.voxel.Voxels.x(i), y = dev.chysalis.voxel.Voxels.y(i), z = dev.chysalis.voxel.Voxels.z(i);
            x0 = Math.min(x0, x); y0 = Math.min(y0, y); z0 = Math.min(z0, z);
            x1 = Math.max(x1, x); y1 = Math.max(y1, y); z1 = Math.max(z1, z);
        }
        if (x1 < 0) return Shapes.empty();
        return Shapes.box(x0 / 16.0, y0 / 16.0, z0 / 16.0, (x1 + 1) / 16.0, (y1 + 1) / 16.0, (z1 + 1) / 16.0);
    }

    static VoxelShape buildShape(VoxelGrid<BlockState> g) {
        List<BoxMesher.Box> boxes = BoxMesher.boxes(g.raw());
        if (boxes.isEmpty()) return Shapes.empty();
        if (boxes.size() == 1 && boxes.get(0).volume() == 4096) return Shapes.block();
        VoxelShape s = Shapes.empty();
        for (BoxMesher.Box b : boxes) {
            s = Shapes.joinUnoptimized(s, Shapes.box(b.x0() / 16.0, b.y0() / 16.0, b.z0() / 16.0,
                    b.x1() / 16.0, b.y1() / 16.0, b.z1() / 16.0), BooleanOp.OR);
        }
        return s.optimize();
    }

    /**
     * Read by Chysalis' terrain mesher (and Unfurl's own model wrapper) on chunk builder threads: the voxel
     * grid of this part as it looks right now. A VoxelGrid also lets neighbouring chiseled blocks cull the
     * faces they share with it. Overrides Fabric's RenderDataBlockEntity#getRenderData (no @Override so a
     * package move can't break the build).
     */
    public Object getRenderData() { // also lets neighbouring chiseled blocks cull against this part
        Baked b = baked(getBlockState());
        return b == null ? null : b.grid();
    }

    /** Chysalis: the bits of this part as it is now (Propagate, Jade-style lookups). */
    @Override
    public java.util.Map<BlockState, Integer> chysalisBits() {
        Baked b = baked(getBlockState());
        return b == null || b.grid() == null ? java.util.Map.of()
                : dev.chysalis.unfurl.design.Design.counts(java.util.List.of(b.grid()));
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        Design d = design;
        if (d != null) output.store(KEY, Design.CODEC, d);
        if (cell != 0) output.putInt("unfurl_cell", cell);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        int c = input.getIntOr("unfurl_cell", 0);
        if (c != cell) {
            cell = c;
            cache.clear();
        }
        Design loaded = input.read(KEY, Design.CODEC).orElse(null);
        // Vanilla resends a block entity's data whenever its block state changes (every open / close). Keep
        // the same Design object when nothing changed: client caches (meshes, the running swing) are tied to
        // it, and replacing it reset the animation on every toggle.
        if (design != null && design.equals(loaded)) return;
        design = loaded;
        cache.clear();
        // client: new data arrived, re-mesh the chunk section
        if (level != null && level.isClientSide()) {
            BlockState st = getBlockState();
            level.sendBlockUpdated(worldPosition, st, st, Block.UPDATE_ALL);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
