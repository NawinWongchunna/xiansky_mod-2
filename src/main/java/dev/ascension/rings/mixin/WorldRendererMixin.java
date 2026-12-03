package dev.ascension.rings.mixin;

import dev.ascension.rings.client.cult.CultState;
import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** คัทซีนหยวนอิง: ซ่อนเมฆ vanilla (เราวาดชั้นเมฆเองที่แหวกเป็นสองส่วนได้ในตอนท้าย) */
@Mixin(WorldRenderer.class)
public abstract class WorldRendererMixin {
    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
    private void ascension$noClouds(CallbackInfo ci) {
        if (CultState.hideClouds()) ci.cancel();
    }
}
