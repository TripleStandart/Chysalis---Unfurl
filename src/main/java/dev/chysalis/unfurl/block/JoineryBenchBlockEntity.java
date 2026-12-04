package dev.chysalis.unfurl.block;

import dev.chysalis.unfurl.design.PieceKind;
import dev.chysalis.unfurl.registry.UnfurlBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The bench's settings: what the frame builds (door, trapdoor, bed) and whether its outline is shown,
 * plus the animation being drawn: number of states, frames between two states, the frame shown in the
 * build frame right now, and every other frame (canonical cells, kept here while another frame is in the
 * world). Only the small settings are sent to clients; the stored frames stay on the server.
 */
public class JoineryBenchBlockEntity extends BlockEntity {
    /** Benches loaded on the client, for the frame outline (client thread only). */
    public static final Set<JoineryBenchBlockEntity> CLIENT_LOADED = Collections.newSetFromMap(new WeakHashMap<>());

    private PieceKind mode = PieceKind.DOOR;
    /** Size of a contraption frame (the vanilla kinds keep their own size). */
    private dev.chysalis.unfurl.design.Size contraptionSize = new dev.chysalis.unfurl.design.Size(1, 1, 1);
    /** Where the frame is, relative to the block above the bench (canonical cell units). */
    private BenchFrame.Offset offset = BenchFrame.Offset.ZERO;
    /** Client: the server's largest contraption frame per axis (sent with the settings). */
    private int maxSize = dev.chysalis.unfurl.UnfurlConfig.DEFAULT_MAX_FRAME;
    private boolean showFrame = true;
    private int states = 2, between = 0, frame = 0;
    /** How crafted pieces move (smooth / frames, easing, duration). Synced: the screen shows it. */
    private dev.chysalis.unfurl.design.Motion motion = dev.chysalis.unfurl.design.Motion.DEFAULT;
    /** Frames not in the world right now: frame index -> canonical cells (server). */
    private final java.util.Map<Integer, java.util.List<dev.chysalis.voxel.VoxelGrid<BlockState>>> stored = new java.util.TreeMap<>();

    private static final com.mojang.serialization.Codec<java.util.Map<Integer, java.util.List<dev.chysalis.voxel.VoxelGrid<BlockState>>>> FRAMES =
            com.mojang.serialization.Codec.unboundedMap(com.mojang.serialization.Codec.STRING.xmap(Integer::parseInt, String::valueOf),
                    dev.chysalis.api.ChysalisApi.GRID_CODEC.listOf());

    public JoineryBenchBlockEntity(BlockPos pos, BlockState state) {
        super(UnfurlBlocks.BENCH_ENTITY, pos, state);
    }

    public PieceKind mode() {
        return mode;
    }

    /** Size of the build frame for the current mode. */
    public dev.chysalis.unfurl.design.Size frameSize() {
        return mode.resizable() ? contraptionSize : dev.chysalis.unfurl.design.Size.of(mode);
    }

    public BenchFrame.Offset offset() {
        return offset;
    }

    /** The build frame's cells in the world (bench must be in the level). */
    public java.util.List<BenchFrame.Cell> frameCells() {
        BlockState st = getBlockState();
        net.minecraft.core.Direction facing = st.hasProperty(JoineryBenchBlock.FACING)
                ? st.getValue(JoineryBenchBlock.FACING) : net.minecraft.core.Direction.NORTH;
        return BenchFrame.cells(worldPosition, facing, frameSize(), offset);
    }

    public void setContraptionSize(dev.chysalis.unfurl.design.Size s) {
        contraptionSize = s;
        changed();
    }

    public void setOffset(BenchFrame.Offset o) {
        offset = o;
        changed();
    }

    /** Largest contraption frame per axis (server: config; client: as sent). */
    public int maxSize() {
        return level != null && !level.isClientSide() ? dev.chysalis.unfurl.UnfurlConfig.maxFrameSize() : maxSize;
    }

    public boolean showFrame() {
        return showFrame;
    }

    public void setMode(PieceKind mode) {
        this.mode = mode;
        changed();
    }

    public int states() { return states; }

    public int between() { return between; }

    /** Frame shown in the build frame (0 = state 0). */
    public int frame() { return frame; }

    public int frameCount() {
        return dev.chysalis.unfurl.design.Design.Animation.frameCount(states, between);
    }

    /** State the current frame belongs to (the state at or before it). */
    public int currentState() {
        return frame / (between + 1);
    }

    /** Position of the current frame between its state (0) and the next state (between + 1). */
    public int scrub() {
        return frame % (between + 1);
    }

    /** True once the bench is used for an animation (another frame was ever shown). */
    public boolean animating() {
        return !stored.isEmpty() || frame != 0;
    }

    /** Bits the bench holds for its stored frames (see BenchOps.settle). */
    private final java.util.Map<BlockState, Integer> pool = new java.util.LinkedHashMap<>();

    private record PoolEntry(BlockState state, int count) {}

    private static final com.mojang.serialization.Codec<java.util.List<PoolEntry>> POOL = com.mojang.serialization.codecs.RecordCodecBuilder
            .<PoolEntry>create(i -> i.group(
                    BlockState.CODEC.fieldOf("state").forGetter(PoolEntry::state),
                    com.mojang.serialization.Codec.INT.fieldOf("count").forGetter(PoolEntry::count)
            ).apply(i, PoolEntry::new)).listOf();

    public java.util.Map<BlockState, Integer> pool() {
        return java.util.Collections.unmodifiableMap(pool);
    }

    public void setPool(java.util.Map<BlockState, Integer> p) {
        pool.clear();
        p.forEach((m, n) -> { if (n > 0) pool.put(m, n); });
        setChanged();
    }

    public java.util.Map<Integer, java.util.List<dev.chysalis.voxel.VoxelGrid<BlockState>>> stored() {
        return stored;
    }

    /** Server: new layout + shown frame; stored frames are already re-indexed by the caller. */
    public void setAnimation(int states, int between, int frame) {
        this.states = states;
        this.between = between;
        this.frame = frame;
        changed();
    }

    public dev.chysalis.unfurl.design.Motion motion() {
        return motion;
    }

    public void setMotion(dev.chysalis.unfurl.design.Motion m) {
        this.motion = m;
        changed();
    }

    public void setShowFrame(boolean show) {
        this.showFrame = show;
        changed();
    }

    public void changed() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            BlockState st = getBlockState();
            level.sendBlockUpdated(worldPosition, st, st, Block.UPDATE_ALL);
        }
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        if (level.isClientSide()) CLIENT_LOADED.add(this);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        CLIENT_LOADED.remove(this);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("mode", mode.id());
        output.store("frame_size", dev.chysalis.unfurl.design.Size.CODEC, contraptionSize);
        output.putInt("frame_offset", offset.pack());
        output.putBoolean("show_frame", showFrame);
        output.putInt("anim_states", states);
        output.putInt("anim_between", between);
        output.putInt("anim_frame", frame);
        output.store("motion", dev.chysalis.unfurl.design.Motion.CODEC, motion);
        if (!stored.isEmpty()) output.store("anim_frames", FRAMES, stored);
        java.util.List<PoolEntry> pl = new java.util.ArrayList<>();
        pool.forEach((m, n) -> pl.add(new PoolEntry(m, n)));
        output.store("anim_pool", POOL, pl);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        PieceKind k = PieceKind.byId(input.getStringOr("mode", "door"));
        mode = k == null ? PieceKind.DOOR : k;
        showFrame = input.getBooleanOr("show_frame", true);
        contraptionSize = input.read("frame_size", dev.chysalis.unfurl.design.Size.CODEC).orElse(new dev.chysalis.unfurl.design.Size(1, 1, 1));
        offset = BenchFrame.Offset.unpack(input.getIntOr("frame_offset", BenchFrame.Offset.ZERO.pack()));
        maxSize = input.getIntOr("max_size", maxSize);
        states = Math.max(2, Math.min(dev.chysalis.unfurl.design.Design.Animation.MAX_STATES, input.getIntOr("anim_states", 2)));
        between = Math.max(0, Math.min(dev.chysalis.unfurl.design.Design.Animation.MAX_BETWEEN, input.getIntOr("anim_between", 0)));
        frame = Math.max(0, Math.min(frameCount() - 1, input.getIntOr("anim_frame", 0)));
        motion = input.read("motion", dev.chysalis.unfurl.design.Motion.CODEC).orElse(dev.chysalis.unfurl.design.Motion.DEFAULT);
        stored.clear();
        input.read("anim_frames", FRAMES).ifPresent(stored::putAll);
        pool.clear();
        var pl = input.read("anim_pool", POOL);
        if (pl.isPresent()) {
            for (PoolEntry e : pl.get()) pool.merge(e.state(), e.count(), Integer::sum);
        } else {
            // saved by 0.4.0, which charged every stored frame in full: that is what the bench holds
            for (var f : stored.values()) dev.chysalis.unfurl.design.Design.counts(f).forEach((m, n) -> pool.merge(m, n, Integer::sum));
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = saveWithoutMetadata(registries);
        tag.remove("anim_pool");
        tag.remove("anim_frames"); // clients only need the settings; frames stay on the server
        tag.putInt("max_size", dev.chysalis.unfurl.UnfurlConfig.maxFrameSize());
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
