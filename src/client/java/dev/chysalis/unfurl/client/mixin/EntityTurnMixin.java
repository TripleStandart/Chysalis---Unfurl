package dev.chysalis.unfurl.client.mixin;

import dev.chysalis.unfurl.client.BenchDrag;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While a Joinery Bench slider is held, mouse movement drags the knob instead of turning the view
 * (the view stays locked until the use button is released).
 */
@Mixin(Entity.class)
public abstract class EntityTurnMixin {
    @Inject(method = "turn(DD)V", at = @At("HEAD"), cancellable = true)
    private void unfurl$dragSlider(double yRot, double xRot, CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer && BenchDrag.active()) {
            BenchDrag.mouse(yRot, xRot);
            ci.cancel();
        }
    }
}
