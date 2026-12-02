package dev.ascension.rings.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.RaycastContext;

/** จุดที่เล็งตามเมาส์ (ใช้กับสกิลกระบี่และเก้าก้าว): ยิงเรย์จากตาไปตามทิศที่มอง ไม่ชนอะไรก็ไล่หาพื้นผิวภูมิประเทศ */
public final class Aim {
    /** ระยะเล็งไกลสุด (บล็อก) */
    public static final double MAX = 320.0;

    private Aim() {}

    public static Vec3d compute(MinecraftClient mc, float td) {
        if (mc.player == null || mc.world == null) return null;
        ClientWorld w = mc.world;
        Vec3d eye = mc.player.getCameraPosVec(td);
        Vec3d look = mc.player.getRotationVec(td);
        double max = MAX;
        HitResult h = w.raycast(new RaycastContext(eye, eye.add(look.multiply(max)),
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
        if (h.getType() == HitResult.Type.BLOCK) return h.getPos();
        for (double d = 3.0; d <= max; d += 3.0) {
            Vec3d p = eye.add(look.multiply(d));
            int bx = (int) Math.floor(p.x), bz = (int) Math.floor(p.z);
            if (!w.isChunkLoaded(bx >> 4, bz >> 4)) break;
            double top = w.getTopY(Heightmap.Type.MOTION_BLOCKING, bx, bz);
            if (p.y <= top) return new Vec3d(p.x, top, p.z);
        }
        Vec3d flat = new Vec3d(look.x, 0, look.z);
        flat = flat.lengthSquared() < 1.0e-4 ? new Vec3d(0, 0, 1) : flat.normalize();
        double x = eye.x + flat.x * 80, z = eye.z + flat.z * 80;
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        double y = w.isChunkLoaded(bx >> 4, bz >> 4) ? w.getTopY(Heightmap.Type.MOTION_BLOCKING, bx, bz) : mc.player.getY();
        return new Vec3d(x, y, z);
    }
}
