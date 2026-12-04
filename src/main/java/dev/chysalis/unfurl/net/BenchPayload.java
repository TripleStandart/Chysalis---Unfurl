package dev.chysalis.unfurl.net;

import dev.chysalis.unfurl.Unfurl;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: a button in the Joinery Bench screen. The server checks distance and everything else. */
public record BenchPayload(BlockPos pos, int op, int arg) implements CustomPacketPayload {
    public static final int MODE = 1, TOGGLE_FRAME = 2, CRAFT = 3;
    /** Animation controls: states / frames-between slider values, scrub position, previous / next state. */
    public static final int SET_STATES = 4, SET_BETWEEN = 5, SCRUB = 6, PREV = 7, NEXT = 8;
    /** Fill the in-between frames from the states (tweening). */
    public static final int TWEEN = 9;
    /** Motion settings (arg = Motion#pack). */
    public static final int SET_MOTION = 10;
    /** Move the frame one block (arg = axis * 2 + (0 = +, 1 = -), canonical axes: right, up, away). */
    public static final int MOVE_FRAME = 11;
    /** Contraption frame size (arg = Size#pack). */
    public static final int SET_SIZE = 12;
    /** Insert a state after the current one, copying it / delete the current state. */
    public static final int ADD_STATE = 13, REMOVE_STATE = 14;

    public static final Type<BenchPayload> TYPE = new Type<>(Unfurl.id("bench"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BenchPayload> CODEC =
            StreamCodec.ofMember(BenchPayload::write, BenchPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeVarInt(op);
        buf.writeVarInt(arg);
    }

    private static BenchPayload read(RegistryFriendlyByteBuf buf) {
        return new BenchPayload(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
