package dev.chysalis.unfurl.client.mixin.compat;

import dev.chysalis.unfurl.block.PieceBlock;
import dev.chysalis.unfurl.block.PieceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * AnimatedDoors hides an animating door from chunk meshing (the section sees air) and draws it itself.
 * For a chiseled piece that also drops the piece's block entity from the section, so Unfurl's renderer
 * stopped drawing it until the section was meshed again: the door vanished for a moment on every
 * open / close. Pieces are never hidden; Unfurl draws them (following AnimatedDoors' open amount) and
 * AnimatedDoors' own copy is the empty block model.
 */
@Pseudo
@Mixin(targets = "de.miraculixx.animated_doors.client.animation.AnimationManager", remap = false)
public abstract class AnimatedDoorsHideMixin {
    @Inject(method = "shouldHide(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z",
            at = @At("HEAD"), cancellable = true, require = 0)
    private static void unfurl$keepPiece(BlockPos pos, BlockState state, CallbackInfoReturnable<Boolean> cir) {
        if (state != null && state.getBlock() instanceof PieceBlock || pos != null && PieceBlockEntity.pieceAt(pos)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "shouldHide(Lnet/minecraft/core/BlockPos;)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private static void unfurl$keepPieceAt(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (pos != null && PieceBlockEntity.pieceAt(pos)) cir.setReturnValue(false);
    }
}
