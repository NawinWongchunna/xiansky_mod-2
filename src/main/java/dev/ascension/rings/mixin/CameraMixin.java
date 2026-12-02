package dev.ascension.rings.mixin;

import dev.ascension.rings.client.cult.CultCamera;
import dev.ascension.rings.client.cult.CultState;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import net.minecraft.world.RaycastContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** กล้องคัทซีนนั่งสมาธิบรรลุหยวนอิง: โคจร/ดันเข้า/ถอยไกลเงยดูต้นไม้ออร่า (ผสมกับกล้องปกติตอนเข้า-ออก) */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Shadow
    protected abstract void setPos(Vec3d pos);

    @Shadow
    public abstract float getYaw();

    @Shadow
    public abstract float getPitch();

    @Shadow
    public abstract Vec3d getPos();

    @Inject(method = "update", at = @At("TAIL"))
    private void ascension$cutscene(BlockView area, Entity focused, boolean thirdPerson, boolean inverseView,
                                    float tickDelta, CallbackInfo ci) {
        float w = CultState.cameraWeight(tickDelta);
        if (w <= 0.001f || focused == null) return;
        CultState.Run run = CultState.local();
        if (run == null) return;

        double t = run.ticks + tickDelta;
        CultCamera.Cam cam = CultCamera.compute(run.pos, run.yaw, t);

        // กันกล้องทะลุภูมิประเทศ: ยิงเรย์จากหัวผู้ร่ายไปจุดกล้อง ถ้าชนให้ถอยเข้ามาที่จุดชน
        Vec3d eye = run.pos.add(0, 1.1, 0);
        Vec3d target = cam.pos;
        HitResult hit = focused.getWorld().raycast(new RaycastContext(eye, target,
                RaycastContext.ShapeType.VISUAL, RaycastContext.FluidHandling.NONE, focused));
        if (hit.getType() != HitResult.Type.MISS) {
            target = eye.add(hit.getPos().subtract(eye).multiply(0.92));
        }

        Vec3d from = getPos();
        float yaw0 = getYaw(), pitch0 = getPitch();
        setPos(from.add(target.subtract(from).multiply(w)));
        setRotation(CultCamera.lerpAngle(yaw0, cam.yaw, w), pitch0 + (cam.pitch - pitch0) * w);
    }
}
