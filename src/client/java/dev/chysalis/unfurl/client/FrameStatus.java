package dev.chysalis.unfurl.client;

import dev.chysalis.api.ChysalisApi;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** What a frame cell holds, as far as the client can tell (the server decides on Craft). */
enum FrameStatus {
    EMPTY(0x90FFFFFF), USABLE(0xD040E070), BLOCKED(0xD0FF4040);

    final int color;

    FrameStatus(int color) {
        this.color = color;
    }

    static FrameStatus of(Level level, BlockPos pos) {
        BlockState st = level.getBlockState(pos);
        if (st.isAir()) return EMPTY;
        if (ChysalisApi.isChiseled(st)) return USABLE;
        try {
            return ChysalisApi.whyNotChiselable(level, pos, st, true) == null ? USABLE : BLOCKED;
        } catch (RuntimeException e) {
            return BLOCKED;
        }
    }
}
