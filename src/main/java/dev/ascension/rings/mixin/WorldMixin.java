package dev.ascension.rings.mixin;

import dev.ascension.rings.client.cult.CultState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * คัทซีนหยวนอิง: ปิดฝน/ฟ้าผ่าของ vanilla ฝั่ง client เท่านั้น ระหว่างฉาก
 *
 * หมายเหตุ: เมธอดที่ World "ประกาศเอง" เท่านั้นถึงจะ @Inject ได้ (getRainGradient / getThunderGradient)
 * ส่วนมุมฟ้า (getSkyAngle) กับความสว่างดาว (getStarBrightness) ย้ายไปอยู่ใน ClientWorldSkyMixin แล้ว
 * เพราะ getSkyAngle เป็น default method ของ LunarWorldView และ getStarBrightness อยู่ใน ClientWorld
 */
@Mixin(World.class)
public abstract class WorldMixin {
    @Inject(method = "getRainGradient", at = @At("RETURN"), cancellable = true)
    private void ascension$rain(float delta, CallbackInfoReturnable<Float> cir) {
        if (!((Object) this instanceof ClientWorld)) return;
        float k = CultState.nightAmount(delta);
        if (k > 0f) cir.setReturnValue(cir.getReturnValue() * (1f - k));
    }

    @Inject(method = "getThunderGradient", at = @At("RETURN"), cancellable = true)
    private void ascension$thunder(float delta, CallbackInfoReturnable<Float> cir) {
        if (!((Object) this instanceof ClientWorld)) return;
        float k = CultState.nightAmount(delta);
        if (k > 0f) cir.setReturnValue(cir.getReturnValue() * (1f - k));
    }
}
