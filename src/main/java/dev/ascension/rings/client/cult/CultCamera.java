package dev.ascension.rings.client.cult;

import dev.ascension.rings.CultTimeline;
import net.minecraft.util.math.Vec3d;

/**
 * กล้องสคริปต์ของคัทซีนหยวนอิง
 *
 * ด่าน 1: เดินวนช้า ๆ รอบตัวละครจากด้านหน้า ค่อย ๆ ถอยและเงยขึ้นให้เห็นเสาออร่า/ท้องฟ้าดาว (ต่อเนื่องไม่จำกัดเวลา)
 * ด่าน 2: ถอยดูร่างลอย → ดันเข้าใกล้ลูกแก้วชนกัน → ถอยไกลเงยดูต้นไม้ออร่า → ไต่ขึ้นเหนือเมฆ
 *         → ดิ่งลงมาหน้าตัวละครเร็วมาก (ผ่านชั้นเมฆ) แล้วจับใบหน้า → ถอยออกดูต้นไม้ใบหญ้าโต
 *         → วนไปด้านหลังมองตามคลื่นกระบี่พุ่งขึ้นฟ้าแหวกเมฆ → ถอยไกลดูท้องฟ้าที่เปิดออก
 * (คีย์เฟรมเรียบแบบ Catmull-Rom ให้ความเร็วกล้องต่อเนื่อง ไม่กระตุกตามจุดคีย์)
 */
public final class CultCamera {
    /** ตำแหน่งและมุมกล้อง (yaw/pitch แบบ Minecraft: yaw 0 = ทิศใต้ +Z, pitch ลบ = เงยขึ้น) */
    public static final class Cam {
        public Vec3d pos = Vec3d.ZERO;
        public float yaw, pitch;
    }

    private static final double DIVE_TOP_H = 215.0;

    private CultCamera() {}

    private static double cr(double p0, double p1, double p2, double p3, double u) {
        double u2 = u * u, u3 = u2 * u;
        return 0.5 * ((2 * p1) + (-p0 + p2) * u + (2 * p0 - 5 * p1 + 4 * p2 - p3) * u2 + (-p0 + 3 * p1 - 3 * p2 + p3) * u3);
    }

    /** ค่าคีย์ column (1..5) ที่เวลา t — คีย์เรียงตามเวลาใน col 0 */
    private static double sample(double[][] k, double t, int col) {
        int n = k.length;
        if (t <= k[0][0]) return k[0][col];
        if (t >= k[n - 1][0]) return k[n - 1][col];
        int i = 0;
        while (i < n - 2 && t > k[i + 1][0]) i++;
        double u = (t - k[i][0]) / (k[i + 1][0] - k[i][0]);
        return cr(k[Math.max(0, i - 1)][col], k[i][col], k[i + 1][col], k[Math.min(n - 1, i + 2)][col], u);
    }

    /** กล้องด่าน 1 (t = tick นับจากเริ่ม): {az°, รัศมี, สูงกล้อง, สูงจุดมอง, ระยะไปข้างหน้าของจุดมอง} */
    private static double[] stage1(double t) {
        double az = 24.0 + 0.11 * t;
        double rad = 6.4 + 1.6 * CultTimeline.smooth(t / 240.0) + 0.25 * Math.sin(t * 0.02);
        double camH = 1.3 - 0.5 * CultTimeline.smooth((t - 120.0) / 200.0) + 0.12 * Math.sin(t * 0.017);
        double tgt = 1.1 + 3.4 * CultTimeline.smooth((t - 120.0) / 320.0);
        return new double[]{az, rad, camH, tgt, 0.0};
    }

    /** ความสูงใบหน้าของตัวละคร (เทียบพื้นที่นั่ง) ที่เวลา u ของด่าน 2 */
    public static double faceH(double u) {
        return 1.62 - 0.64 * CultTimeline.seat(u) + CultTimeline.rise(u) - 0.05;
    }

    private static double pulse(double t, double at, double len) {
        if (t < at || t > at + len) return 0.0;
        double k = (t - at) / len;
        return (1 - k) * (1 - k);
    }

    public static Cam compute(CultState.Run r, float td) {
        double yaw = Math.toRadians(r.yaw);
        Vec3d fw = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
        double az, rad, camH, tgt, fwd;
        double shake = 0.0;
        if (r.adv < 0) {
            double[] p = stage1(r.t(td));
            az = p[0];
            rad = p[1];
            camH = p[2];
            tgt = p[3];
            fwd = p[4];
        } else {
            double u = r.u(td);
            double[] p1 = stage1(r.advAt);
            double a0 = p1[0];
            double face = 360.0 * Math.round((a0 + 70.0) / 360.0);
            double d = face >= a0 ? 1.0 : -1.0;
            double span = face - a0;
            double fh394 = faceH(CultTimeline.FACE);

            if (u < CultTimeline.DIVE) {
                double[][] k = {
                        {0, a0, p1[1], p1[2], p1[3], 0},
                        {50, a0 + span * 0.12, 7.6, 1.0, 2.4, 0},
                        {110, a0 + span * 0.25, 8.4, 0.7, 3.7, 0},
                        {176, a0 + span * 0.50, 4.6, 3.3, 4.0, 0},
                        {204, a0 + span * 0.55, 5.2, 3.6, 4.4, 0},
                        {236, a0 + span * 0.62, 16.0, 5.0, 26.0, 0},
                        {290, a0 + span * 0.72, 38.0, 10.0, 72.0, 0},
                        {330, a0 + span * 0.82, 56.0, 20.0, 108.0, 0},
                        {352, a0 + span * 0.93, 32.0, 120.0, 70.0, 0},
                        {CultTimeline.DIVE, face, 8.0, DIVE_TOP_H, 4.0, 0},
                };
                az = sample(k, u, 1);
                rad = Math.max(2.0, sample(k, u, 2));
                camH = sample(k, u, 3);
                tgt = sample(k, u, 4);
                fwd = sample(k, u, 5);
            } else if (u < CultTimeline.FACE) {
                // ดิ่งจากฟ้าลงหน้าตัวละคร: เร่งแล้วเบรกท้าย ๆ ให้ภาพจบนิ่งที่ใบหน้า
                double x = (u - CultTimeline.DIVE) / (double) (CultTimeline.FACE - CultTimeline.DIVE);
                double s = CultTimeline.smooth(Math.pow(x, 1.6));
                az = face;
                rad = 8.0 + (2.3 - 8.0) * s;
                camH = DIVE_TOP_H + (fh394 + 0.05 - DIVE_TOP_H) * s;
                tgt = 4.0 + (fh394 - 4.0) * s;
                fwd = 0.0;
            } else if (u < CultTimeline.STAND) {
                double k = CultTimeline.smooth((u - CultTimeline.FACE) / (double) (CultTimeline.STAND - CultTimeline.FACE));
                az = face + d * 10.0 * k;
                rad = 2.3 + 0.5 * k;
                double fh = faceH(u);
                camH = fh + 0.05;
                tgt = fh;
                fwd = 0.0;
            } else {
                double fh440 = faceH(CultTimeline.STAND);
                double[][] k = {
                        {CultTimeline.STAND, face + d * 10, 2.8, fh440 + 0.05, fh440, 0},
                        {470, face + d * 40, 14.0, 4.0, 3.0, 0},
                        {CultTimeline.SLASH_ARM, face + d * 196, 9.0, 1.5, 5.0, 10},
                        {CultTimeline.SLASH, face + d * 204, 9.5, 1.3, 9.0, 18},
                        {CultTimeline.HIT, face + d * 207, 11.0, 1.0, 120.0, 60},
                        {590, face + d * 212, 12.0, 1.2, 140.0, 70},
                        {640, face + d * 218, 18.0, 2.5, 150.0, 80},
                        {CultTimeline.TOTAL, face + d * 226, 28.0, 6.0, 80.0, 40},
                };
                az = sample(k, u, 1);
                rad = Math.max(2.0, sample(k, u, 2));
                camH = sample(k, u, 3);
                tgt = sample(k, u, 4);
                fwd = sample(k, u, 5);
            }
            shake = 0.28 * pulse(u, CultTimeline.FUSE, 26) + 0.55 * pulse(u, CultTimeline.BURST, 30)
                    + 0.45 * pulse(u, CultTimeline.FACE - 2, 10) + 0.30 * pulse(u, CultTimeline.HIT, 26);
        }

        double a = Math.toRadians(r.yaw + az);
        Vec3d seat = r.pos;
        Vec3d pos = new Vec3d(seat.x - Math.sin(a) * rad, seat.y + camH, seat.z + Math.cos(a) * rad);
        Vec3d look = new Vec3d(seat.x + fw.x * fwd, seat.y + tgt, seat.z + fw.z * fwd);
        if (shake > 0.0) {
            double tt = r.t(td);
            pos = pos.add(Math.sin(tt * 2.9) * shake * 0.6, Math.sin(tt * 3.7 + 1.0) * shake * 0.5, Math.sin(tt * 3.1 + 2.0) * shake * 0.6);
            look = look.add(Math.sin(tt * 2.3) * shake * 0.3, Math.sin(tt * 2.7 + 0.5) * shake * 0.25, 0);
        }
        Cam c = new Cam();
        c.pos = pos;
        double dx = look.x - pos.x, dz = look.z - pos.z, dy = look.y - pos.y;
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
