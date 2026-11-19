package dev.chysalis.unfurl;

import net.minecraft.core.BlockPos;

import java.util.function.Consumer;

/** Calls from common code into the client, set by UnfurlClient (no-ops on a dedicated server). */
public final class UnfurlHooks {
    private UnfurlHooks() {}

    public static volatile Consumer<BlockPos> openBench = pos -> {};
    /** Client clicked a slider on the bench: start dragging its knob. */
    public static volatile java.util.function.BiConsumer<BlockPos, dev.chysalis.unfurl.block.BenchControls.Hit> grabSlider = (pos, hit) -> {};
}
