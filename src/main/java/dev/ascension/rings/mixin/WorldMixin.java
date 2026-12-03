package dev.ascension.rings.mixin;

import dev.ascension.rings.client.cult.CultState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * คัทซีนหยวนอิง: ท้องฟ้า "ค่อย ๆ เป็นกลางคืน" ฝั่ง client เท่านั้น (ไม่แตะเวลาจริงของเซิร์ฟเวอร์)
 * เลื่อนมุมฟ้าเข้าหาเที่ยงคืน → ดวงอาทิตย์ลับขอบฟ้า พระจันทร์ขึ้น แสง/หมอก/สีฟ้ามืดลงเองตามสูตรของเกม
 * ปิดฝน/ฟ้าผ่าและดาวของ vanilla (เราวาดดาวหมุนเอง) ระหว่างฉาก
 */
@Mixin(World.class)
public abstract class WorldMixin {
    @Inject(method = "getSkyAngle", at = @At("RETURN"), cancellable = true)
    private void ascension$night(float tickDelta, CallbackInfoReturnable<Float> cir) {
        if (!((Object) this instanceof ClientWorld)) return;
        float k = CultState.nightAmount(tickDelta);
        if (k <= 0f) return;
        float a = cir.getReturnValue();
        cir.setReturnValue(a + (0.5f - a) * k);
    }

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

    @Inject(method = "getStarBrightness", at = @At("RETURN"), cancellable = true)
    private void ascension$stars(float tickDelta, CallbackInfoReturnable<Float> cir) {
        if (!((Object) this instanceof ClientWorld)) return;
        float k = CultState.nightAmount(tickDelta);
        if (k > 0f) cir.setReturnValue(cir.getReturnValue() * (1f - k));
    }
}
