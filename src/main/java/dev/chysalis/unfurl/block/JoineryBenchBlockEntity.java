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
 * The bench's settings: what the frame builds (door, trapdoor, bed) and whether its outline is shown.
 * Planned: captured states / animation frames of multi-state pieces will live here too.
 */
public class JoineryBenchBlockEntity extends BlockEntity {
    /** Benches loaded on the client, for the frame outline (client thread only). */
    public static final Set<JoineryBenchBlockEntity> CLIENT_LOADED = Collections.newSetFromMap(new WeakHashMap<>());

    private PieceKind mode = PieceKind.DOOR;
    private boolean showFrame = true;

    public JoineryBenchBlockEntity(BlockPos pos, BlockState state) {
        super(UnfurlBlocks.BENCH_ENTITY, pos, state);
    }

    public PieceKind mode() {
        return mode;
    }

    public boolean showFrame() {
        return showFrame;
    }

    public void setMode(PieceKind mode) {
        this.mode = mode;
        changed();
    }

    public void setShowFrame(boolean show) {
        this.showFrame = show;
        changed();
    }

    private void changed() {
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
        output.putBoolean("show_frame", showFrame);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        PieceKind k = PieceKind.byId(input.getStringOr("mode", "door"));
        mode = k == null ? PieceKind.DOOR : k;
        showFrame = input.getBooleanOr("show_frame", true);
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
