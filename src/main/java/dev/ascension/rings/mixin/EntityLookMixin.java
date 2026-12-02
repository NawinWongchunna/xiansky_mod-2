package dev.ascension.rings.mixin;

import dev.ascension.rings.client.cult.CultState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** ระหว่างนั่งสมาธิ ผู้เล่นเองหมุนมุมมองด้วยเมาส์ไม่ได้ (กล้องสคริปต์ดูตัวละครด้านหน้า ตัวละครนั่งหันทิศเดิม) */
@Mixin(Entity.class)
public abstract class EntityLookMixin {
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
    private void ascension$lockLook(double cursorDeltaX, double cursorDeltaY, CallbackInfo ci) {
        if (!CultState.lookLocked()) return;
        if ((Object) this == MinecraftClient.getInstance().player) ci.cancel();
    }
}
