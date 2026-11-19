package dev.chysalis.unfurl.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * AnimatedDoors (Miraculixx, client mod) animates every DoorBlock / TrapDoorBlock, chiseled ones included,
 * but draws the block's (empty) JSON model, so Unfurl draws the swing itself and only takes the open
 * amount from AnimatedDoors: same speed, easing and linked double doors as vanilla doors. Without the mod,
 * or if its classes changed, Unfurl's own swing is used.
 */
public final class AnimatedDoorsCompat {
    public static final boolean LOADED = FabricLoader.getInstance().isModLoaded("animated_doors");
    private static boolean broken;

    private AnimatedDoorsCompat() {}

    /** 0 closed .. 1 open while AnimatedDoors animates this block, null when it doesn't. */
    public static Float openAmount(BlockPos pos, BlockState state) {
        if (!LOADED || broken) return null;
        try {
            return Api.openAmount(pos, state);
        } catch (LinkageError | RuntimeException e) {
            broken = true;
            dev.chysalis.unfurl.Unfurl.LOG.warn("Unfurl: AnimatedDoors integration disabled ({})", e.toString());
            return null;
        }
    }

    private static final class Api {
        static Float openAmount(BlockPos pos, BlockState state) {
            var a = de.miraculixx.animated_doors.client.animation.AnimationManager.animationAt(pos, state);
            if (a == null || a.isFinished(net.minecraft.util.Util.getNanos())) return null;
            return a.openAmount(net.minecraft.util.Util.getNanos());
        }
    }
}
