package dev.ascension.rings.mixin;

import dev.ascension.rings.client.cult.CultState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.LunarWorldView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * คัทซีนหยวนอิง: ท้องฟ้า "ค่อย ๆ เป็นกลางคืน" ฝั่ง client เท่านั้น (ไม่แตะเวลาจริงของเซิร์ฟเวอร์)
 * เลื่อนมุมฟ้าเข้าหาเที่ยงคืน → ดวงอาทิตย์ลับขอบฟ้า พระจันทร์ขึ้น แสง/หมอก/สีฟ้ามืดลงเองตามสูตรของเกม
 * และปิดดาวของ vanilla (เราวาดดาวหมุนเอง) ระหว่างฉาก
 *
 * ทำไมไม่ @Inject "getSkyAngle" ตรง ๆ:
 *   getSkyAngle(F)F เป็น default method ของ LunarWorldView (ClientWorld ไม่ได้ประกาศเอง)
 *   Mixin หาเมธอดที่สืบทอดมาไม่เจอ จึง error "Multi-target reference conflict"
 *   วิธีแก้: override ใน ClientWorld แล้วเรียกของเดิมผ่าน LunarWorldView.super
 *
 * ทำไม getStarBrightness ใช้ชื่อ method_23787:
 *   Yarn 1.20.1+build.10 ยังไม่ได้ตั้งชื่อเมธอดนี้ (Yarn รุ่นใหม่กว่าเรียก getStarBrightness)
 *   ใช้ชื่อ intermediary แทน ซึ่ง Loom รองรับ
 */
@Mixin(ClientWorld.class)
public abstract class ClientWorldSkyMixin implements LunarWorldView {
    @Override
    public float getSkyAngle(float tickDelta) {
        float a = LunarWorldView.super.getSkyAngle(tickDelta);
        float k = CultState.nightAmount(tickDelta);
        return k > 0f ? a + (0.5f - a) * k : a;
    }

    @Inject(method = "method_23787", at = @At("RETURN"), cancellable = true)
    private void ascension$stars(float tickDelta, CallbackInfoReturnable<Float> cir) {
        float k = CultState.nightAmount(tickDelta);
        if (k > 0f) cir.setReturnValue(cir.getReturnValue() * (1f - k));
    }
}
