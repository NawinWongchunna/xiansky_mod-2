package dev.ascension.rings.mixin;

import dev.ascension.rings.client.cult.CultState;
import dev.ascension.rings.client.nine.NineStepState;
import dev.ascension.rings.client.wuyou.WuyouState;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** FOV punch ระหว่าง cutscene / สกิล */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void ascension$fov(Camera camera, float tickDelta, boolean changingFov, CallbackInfoReturnable<Double> cir) {
        float cb = CultState.fovBoost(tickDelta);
        if (cb > 0.01f) {
            cir.setReturnValue(cir.getReturnValue() + cb);
            return;
        }
        float nb = NineStepState.fovBoost(tickDelta);
        if (nb > 0.01f) {
            cir.setReturnValue(cir.getReturnValue() + nb);
            return;
        }
        float wb = WuyouState.fovBoost(tickDelta);
        if (wb > 0.01f) cir.setReturnValue(cir.getReturnValue() + wb);
    }
}
