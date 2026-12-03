package dev.ascension.rings.mixin;

import dev.ascension.rings.client.cult.CultState;
import dev.ascension.rings.client.nine.NineStepState;
import dev.ascension.rings.client.wuyou.WuyouState;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** ท่าทางตัวทั้งตัว: นั่งสมาธิ (ลดตัวลงพื้น) + ลอยตัว + เอนหลังตอนฟาดคลื่นกระบี่ / เอนตัวตอนพุ่ง (V) / โน้มตัวตอนขี่กระบี่ (Z) */
@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerRendererMixin {
    @Inject(method = "setupTransforms(Lnet/minecraft/client/network/AbstractClientPlayerEntity;Lnet/minecraft/client/util/math/MatrixStack;FFF)V",
            at = @At("TAIL"))
    private void ascension$lean(AbstractClientPlayerEntity player, MatrixStack matrices, float animationProgress, float bodyYaw, float tickDelta, CallbackInfo ci) {
        // ร่างลอยขึ้นจากพื้นขณะนั่งสมาธิ (ด่าน 2 ของคัทซีนหยวนอิง)
        float rise = CultState.rise(player.getUuid(), tickDelta);
        if (rise > 0.001f) matrices.translate(0.0, rise, 0.0);
        float seat = CultState.seated(player.getUuid(), tickDelta);
        if (seat > 0f) {
            // นั่งขัดสมาธิ: ลดตัวลงมาจนสะโพกแตะพื้น
            matrices.translate(0.0, -0.64 * seat, 0.0);
            return;
        }
        float[] sl = CultState.slashArm(player.getUuid(), tickDelta);
        if (sl != null && sl[2] > 0.01f) {
            // ฟาดคลื่นกระบี่ขึ้นฟ้า: เอนหลังเล็กน้อยตอนเหวี่ยงแขนขึ้น
            matrices.translate(0.0, 0.9, 0.0);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(13.0f * sl[2]));
            matrices.translate(0.0, -0.9, 0.0);
        }
        float[] sw = NineStepState.stepWalk(player.getUuid(), tickDelta);
        if (sw != null) {
            // เอนตัวไปข้างหน้าเล็กน้อยและโยกตามจังหวะก้าว
            float lean = (10.0f + 5.0f * (float) Math.sin(Math.PI * sw[0])) * sw[2];
            matrices.translate(0.0, 0.9, 0.0);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-lean));
            matrices.translate(0.0, -0.9, 0.0);
        }
        float rl = WuyouState.rideLean(player.getUuid(), tickDelta);
        if (rl > 0.01f) {
            // ขี่กระบี่ (Z): โน้มตัวไปข้างหน้าตามความเร็ว
            matrices.translate(0.0, 0.9, 0.0);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-rl));
            matrices.translate(0.0, -0.9, 0.0);
        }
        float k = NineStepState.dashPose(player.getUuid(), tickDelta);
        if (k <= 0f) return;
        matrices.translate(0.0, 0.9, 0.0);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-72.0f * k));
        matrices.translate(0.0, -0.9, 0.0);
    }
}
