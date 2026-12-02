package dev.ascension.rings.client.cult;

import net.minecraft.util.math.Vec3d;

/**
 * กล้องสคริปต์ของคัทซีนนั่งสมาธิ: โคจรรอบตัวละครจากด้านหน้า → ดันเข้าตอนทารกวิญญาณลืมตา → ถอยไกลและเงยขึ้นเห็นต้นไม้ออร่าทั้งต้น
 * (คีย์เฟรมเรียบแบบ Catmull-Rom ให้ความเร็วกล้องต่อเนื่อง ไม่กระตุกตามจุดคีย์)
 */
public final class CultCamera {
    //                                 t     az(องศา)  รัศมี  สูงกล้อง  สูงจุดมอง
    private static final double[][] KEYS = {
            {0, 24, 6.0, 1.7, 1.1},
            {50, 54, 7.5, 2.2, 1.3},
            {120, 108, 8.6, 1.8, 1.9},
            {170, 160, 9.0, 1.4, 2.3},
            {200, 186, 5.2, 1.0, 2.6},
            {236, 200, 13.0, 2.6, 32.0},
            {290, 214, 34.0, 6.0, 86.0},
            {330, 227, 54.0, 8.0, 112.0},
            {430, 262, 64.0, 10.0, 118.0},
            {500, 288, 66.0, 10.0, 110.0},
    };

    /** ตำแหน่งและมุมกล้อง (yaw/pitch แบบ Minecraft: yaw 0 = ทิศใต้ +Z, pitch ลบ = เงยขึ้น) */
    public static final class Cam {
        public Vec3d pos = Vec3d.ZERO;
        public float yaw, pitch;
    }

    private CultCamera() {}

    private static double cr(double p0, double p1, double p2, double p3, double u) {
        double u2 = u * u, u3 = u2 * u;
        return 0.5 * ((2 * p1) + (-p0 + p2) * u + (2 * p0 - 5 * p1 + 4 * p2 - p3) * u2 + (-p0 + 3 * p1 - 3 * p2 + p3) * u3);
    }

    /** ค่าคีย์ column (1..4) ที่เวลา t */
    private static double sample(double t, int col) {
        int n = KEYS.length;
        if (t <= KEYS[0][0]) return KEYS[0][col];
        if (t >= KEYS[n - 1][0]) return KEYS[n - 1][col];
        int i = 0;
        while (i < n - 2 && t > KEYS[i + 1][0]) i++;
        double u = (t - KEYS[i][0]) / (KEYS[i + 1][0] - KEYS[i][0]);
        double p0 = KEYS[Math.max(0, i - 1)][col], p1 = KEYS[i][col], p2 = KEYS[i + 1][col], p3 = KEYS[Math.min(n - 1, i + 2)][col];
        return cr(p0, p1, p2, p3, u);
    }

    public static Cam compute(Vec3d seat, float seatYaw, double t) {
        double az = Math.toRadians(seatYaw + sample(t, 1));
        double radius = Math.max(3.4, sample(t, 2));
        double camH = sample(t, 3);
        double tgtH = sample(t, 4);
        // ตั้งแต่ตอนออร่าพุ่ง ลอยตามตัวไปเรื่อย ๆ ให้ภาพไม่นิ่งเกินไป
        double bob = 0.25 * Math.sin(t * 0.045);
        Cam c = new Cam();
        c.pos = new Vec3d(seat.x - Math.sin(az) * radius, seat.y + camH + bob, seat.z + Math.cos(az) * radius);
        double dx = seat.x - c.pos.x, dz = seat.z - c.pos.z;
        double dy = seat.y + tgtH - c.pos.y;
        c.yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        c.pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        return c;
    }

    /** ผสมมุม (องศา) แบบเลือกทางสั้น */
    public static float lerpAngle(float a, float b, float k) {
        float d = ((b - a) % 360f + 540f) % 360f - 180f;
        return a + d * k;
    }
}
