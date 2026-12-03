package dev.ascension.rings.mixin;

import dev.ascension.rings.client.cult.CultState;
import dev.ascension.rings.client.wuyou.WuyouState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** ท้องฟ้า/เมฆ เปลี่ยนสีตามสกิล: ทะเลโลหิต = แดงเข้ม, คัทซีนหยวนอิง = ฟ้ากลางคืนสีน้ำเงินเข้ม (ดาว/ชั้นเมฆวาดเองใน CultSky) */
@Mixin(ClientWorld.class)
public abstract class ClientWorldMixin {
    @Unique
    private static final Vec3d BLOOD_SKY = new Vec3d(0.50, 0.015, 0.03);
    @Unique
    private static final Vec3d BLOOD_CLOUD = new Vec3d(0.62, 0.05, 0.06);
    @Unique
    private static final Vec3d CULT_SKY = new Vec3d(0.010, 0.028, 0.072);
    @Unique
    private static final Vec3d CULT_CLOUD = new Vec3d(0.30, 0.255, 0.19);

    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void ascension$sky(Vec3d cameraPos, float tickDelta, CallbackInfoReturnable<Vec3d> cir) {
        float kc = CultState.skyIntensity(tickDelta);
        float kb = WuyouState.bloodSky(tickDelta);
        if (kc <= 0f && kb <= 0f) return;
        Vec3d c = cir.getReturnValue().multiply(1.0 - kc).add(CULT_SKY.multiply(kc));
        cir.setReturnValue(c.multiply(1.0 - kb).add(BLOOD_SKY.multiply(kb)));
    }

    @Inject(method = "getCloudsColor", at = @At("RETURN"), cancellable = true)
    private void ascension$clouds(float tickDelta, CallbackInfoReturnable<Vec3d> cir) {
        float kc = CultState.skyIntensity(tickDelta);
        float kb = WuyouState.bloodSky(tickDelta);
        if (kc <= 0f && kb <= 0f) return;
        Vec3d c = cir.getReturnValue().multiply(1.0 - kc * 0.85).add(CULT_CLOUD.multiply(kc));
        cir.setReturnValue(c.multiply(1.0 - kb * 0.9).add(BLOOD_CLOUD.multiply(kb)));
    }
}
