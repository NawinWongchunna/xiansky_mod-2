package dev.ascension.rings.mixin;

import dev.ascension.rings.client.cult.CultState;
import dev.ascension.rings.client.phoenix.PhoenixState;
import dev.ascension.rings.client.wuyou.WuyouState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * ตอนอยู่ในโหมดกระบี่ (/summonsword) คลิกซ้ายเป็นของสกิลกระบี่เท่านั้น
 * -> ห้าม vanilla ตีมอน/ขุดบล็อก/แกว่งมือ (ทั้งตอนคลิกครั้งเดียวและตอนกดค้าง)
 * ตอนถือกระบี่เทพสงครามในมือ (โหมดกระบี่ในมือ) คลิกซ้ายก็เป็นของสกิลเช่นกัน
 * ตอนนั่งสมาธิบรรลุหยวนอิง ห้ามตี/ขุด/วางบล็อก/ใช้ของด้วย
 * คลิกขวาที่กระบี่เทพสงครามนรกเพลิงวิหค (ปักอยู่/รออยู่) = เก็บกระบี่
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Shadow
    public ClientPlayerInteractionManager interactionManager;

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void ascension$noAttack(CallbackInfoReturnable<Boolean> cir) {
        if (WuyouState.blocksAttack() || PhoenixState.blocksAttack() || CultState.isLocalActive()) cir.setReturnValue(false);
    }

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void ascension$noBreak(boolean breaking, CallbackInfo ci) {
        if (WuyouState.blocksAttack() || PhoenixState.blocksAttack() || CultState.isLocalActive()) {
            if (this.interactionManager != null) this.interactionManager.cancelBlockBreaking();
            ci.cancel();
        }
    }

    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void ascension$noUse(CallbackInfo ci) {
        if (CultState.isLocalActive()) {
            ci.cancel();
            return;
        }
        // คลิกขวาที่กระบี่เทพสงครามที่ปักอยู่/ลอยค้างในหลุม = เก็บกระบี่ (มือเปล่าไม่เรียก UseItemCallback จึงดักที่นี่)
        if (PhoenixState.tryRetrieve(MinecraftClient.getInstance())) ci.cancel();
    }
}
