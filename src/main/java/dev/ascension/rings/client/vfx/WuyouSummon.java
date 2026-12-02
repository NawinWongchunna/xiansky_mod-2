package dev.ascension.rings.client.vfx;

import dev.ascension.rings.WuyouTimeline;
import dev.ascension.rings.client.vfx.WuyouFx.Pose;
import dev.ascension.rings.client.wuyou.WuyouState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

/**
 * ฉากเรียก/เก็บกระบี่ (ปุ่ม L): รอยแหวกมิติสวรรค์ "ค่อย ๆ เปิด" บนฟ้าไกลข้างหน้า (รอยขีดบาง ๆ → รอยแยกเรืองแสง)
 * แล้วกระบี่ไร้กังวลเล่มเดียวพุ่งออกมา บินวนเป็นเกลียวลงมาอยู่ในมือ
 * ทุกอย่างเป็นภาพแสงนุ่ม (ไล่เฉดถึงขอบ ไม่มีขอบแข็ง) ไม่ใช้แผ่นโปร่งแสงเรียบ ๆ
 * เก็บกระบี่ = เล่นย้อน: กระบี่หลุดจากมือ บินกลับเข้ารอยแหวก แล้วรอยแหวกปิด
 */
final class WuyouSummon {
    private static final double RIFT_H = 17.0;                 // ครึ่งความสูงของแผ่นรอยแหวก (บล็อก)
    private static final double RIFT_ASPECT = 256.0 / 384.0;   // กว้าง/สูง ของภาพ
    private static final double S_FAR = 3.0;                   // ขนาดกระบี่ตอนอยู่ไกลที่รอยแหวก (ให้เห็นชัด)

    private WuyouSummon() {}

    private static double sm(double x) {
        return WuyouTimeline.smoother(x);
    }

    static void draw(WuyouState.Summon s, PlayerEntity p) {
        final float TD = WuyouRenderer.TD;
        final double T = WuyouRenderer.T;
        final boolean on = s.on;
        final double t = s.ticks + TD;
        final int OUT = on ? WuyouTimeline.SUMMON_OUT : WuyouTimeline.DISMISS_OUT;
        final int FLY = on ? WuyouTimeline.SUMMON_FLY : WuyouTimeline.DISMISS_FLY;
        final Vec3d rc = s.rift;

        // ---- รอยแหวก: เปิดค่อย ๆ แล้วปิดหลังกระบี่ออก/เข้าไปแล้ว
        double open = on
                ? sm(t / WuyouTimeline.SUMMON_OPEN) * (1.0 - sm((t - (OUT + 16)) / 18.0))
                : sm(t / WuyouTimeline.DISMISS_OPEN) * (1.0 - sm((t - (OUT + FLY - 2)) / 16.0));
        drawRift(rc, open, T, on ? t / WuyouTimeline.SUMMON_OPEN : t / WuyouTimeline.DISMISS_OPEN);

        // ---- กระบี่เล่มเดียว
        Pose hand = WuyouStance.handPose(p, TD, T);
        double f = (t - OUT) / FLY;
        double e = ease(WuyouTimeline.clamp01(f));
        double g = on ? e : 1.0 - e;                           // 0 = ที่รอยแหวก, 1 = ที่มือ

        boolean swordInHand = on ? f >= 1.0 : f < 0.0;
        boolean swordFlying = f >= 0.0 && f < 1.0;
        if (swordInHand) {
            WuyouFx.draw(WuyouRenderer.SOLID, WuyouRenderer.GLOW, hand, T, 2, 1f);
            WuyouRenderer.spriteBB(WuyouRenderer.TEX_GLOW, hand.mid(), 1.2, 0, 0.18f);
        } else if (swordFlying) {
            float al = (float) (on ? WuyouTimeline.clamp01(f * 9.0) : WuyouTimeline.clamp01((1.0 - f) * 7.0));
            Pose q = poseAt(g, rc, hand, s.right);
            WuyouFx.draw(WuyouRenderer.SOLID, WuyouRenderer.GLOW, q, T, 2, al);
            drawTrail(g, on, rc, hand, s.right, q, al, T);
            WuyouRenderer.flare(q.tip(), 0.8 + 0.5 * q.s, T * 0.06, 0.55f * al);
            WuyouRenderer.spriteBB(WuyouRenderer.TEX_GLOW, q.mid(), 0.9 + 1.4 * q.s, 0, 0.35f * al);
        }

        // ---- จังหวะพิเศษ
        double emerge = on ? t - OUT : t - (OUT + FLY);        // เวลาตั้งแต่กระบี่โผล่ / เข้ารอยแหวก
        if (emerge >= 0 && emerge < 18) {
            double k = emerge / 18.0;
            WuyouRenderer.spriteBB(WuyouRenderer.TEX_RING, rc, RIFT_H * (0.25 + 1.5 * sm(k)), 0, (float) (0.75 * (1.0 - k)));
            WuyouRenderer.spriteBB(WuyouRenderer.TEX_GLOW, rc, RIFT_H * (0.9 - 0.3 * k), 0, (float) (0.55 * (1.0 - k)));
            WuyouRenderer.flare(rc, RIFT_H * 0.55, T * 0.03, (float) (0.6 * (1.0 - k)));
        }
        double atHand = on ? t - (OUT + FLY) : t - OUT;        // เวลาตั้งแต่กระบี่ถึงมือ / ออกจากมือ
        if (atHand >= 0 && atHand < 16) {
            double k = atHand / 16.0;
            Vec3d hc = hand.o;
            WuyouRenderer.spriteBB(WuyouRenderer.TEX_RING, hc, 0.35 + 2.2 * sm(k), 0, (float) (0.95 * (1.0 - k)));
            WuyouRenderer.spriteBB(WuyouRenderer.TEX_GLOW, hc, 1.6 * (1.0 - 0.5 * k), 0, (float) (0.85 * (1.0 - k)));
            WuyouRenderer.flare(hc, 1.8 * (1.0 - 0.4 * k), T * 0.08, (float) (0.7 * (1.0 - k)));
        }
    }

    /** ออกตัวช้า พุ่งเร่ง แล้วชะลอลงมือ */
    private static double ease(double f) {
        return 0.5 * sm(f) + 0.5 * (1.0 - Math.pow(1.0 - f, 2.0));
    }

    // ------------------------------------------------------------------ เส้นทางบินจากรอยแหวกลงมือ

    /** ตำแหน่งการ์ดของกระบี่ที่พารามิเตอร์ g (0 = รอยแหวก, 1 = มือ): โค้งเบเซียร์ + เกลียวที่ค่อย ๆ หายไป */
    private static Vec3d path(Vec3d rc, Vec3d hand, Vec3d right, double g) {
        g = WuyouTimeline.clamp01(g);
        Vec3d dir = hand.subtract(rc);
        Vec3d ctrl = rc.add(dir.multiply(0.42)).add(0, 7.0, 0).add(right.multiply(7.0));
        Vec3d pt = WuyouRenderer.bez(rc, ctrl, hand, g);
        double amp = 2.8 * Math.sin(Math.PI * g) * (1.0 - g);
        Vec3d r = WuyouFx.norm(dir.crossProduct(WuyouFx.UP));
        Vec3d u = WuyouFx.norm(r.crossProduct(dir));
        double ang = g * 9.5;
        return pt.add(r.multiply(Math.cos(ang) * amp)).add(u.multiply(Math.sin(ang) * amp));
    }

    private static Pose poseAt(double g, Vec3d rc, Pose hand, Vec3d right) {
        Vec3d o = path(rc, hand.o, right, g);
        Vec3d d = path(rc, hand.o, right, g + 0.012).subtract(path(rc, hand.o, right, g - 0.012));
        double s = WuyouTimeline.lerp(S_FAR, hand.s, sm(Math.pow(WuyouTimeline.clamp01(g), 0.7)));
        Pose q = WuyouFx.flying(o, WuyouFx.norm(d), s, g * 7.0);
        double bl = sm((g - 0.78) / 0.22);
        return bl > 0.0 ? WuyouFx.lerp(q, hand, bl) : q;
    }

    /** หางแสงนุ่ม: ริบบิ้นบาง 3 ชั้น + ก้อนแสงฟุ้งเรียงตามทางที่เพิ่งผ่าน */
    private static void drawTrail(double g, boolean on, Vec3d rc, Pose hand, Vec3d right, Pose now, float al, double T) {
        final int n = 16;
        Vec3d[] pts = new Vec3d[n];
        double step = 0.030;
        for (int k = 0; k < n; k++) {
            double gk = on ? g - k * step : g + k * step;
            gk = WuyouTimeline.clamp01(gk);
            pts[k] = poseAt(gk, rc, hand, right).mid();
        }
        Vec3d wide = WuyouRenderer.wideToCam(WuyouFx.norm(pts[0].subtract(pts[n - 1])), pts[n / 2]);
        double w = 0.35 + 0.45 * now.s;
        Mesh glow = WuyouRenderer.GLOW;
        glow.alpha = 0.20f * al;
        glow.ribbonSmooth(pts, wide, w * 2.4, 0.0, WuyouFx.GOLD, 1f);
        glow.alpha = 0.45f * al;
        glow.ribbonSmooth(pts, wide, w, 0.0, WuyouFx.PALE, 1f);
        glow.alpha = 0.85f * al;
        glow.ribbonSmooth(pts, wide, w * 0.35, 0.0, WuyouFx.WHITE, 1f);
        glow.alpha = 1f;
        for (int k = 1; k < n; k += 2) {
            float a = (float) (0.55 * (1.0 - k / (double) n)) * al;
            WuyouRenderer.spriteBB(WuyouRenderer.TEX_GLOW, pts[k], (0.7 + 0.9 * now.s) * (1.0 - 0.6 * k / n), 0, a);
        }
    }

    // ------------------------------------------------------------------ รอยแหวกมิติ (ภาพแสงนุ่ม ๆ)

    private static void drawRift(Vec3d rc, double open, double T, double openRaw) {
        if (open < 0.004) return;
        Vec3d toCam = WuyouRenderer.F.cam.subtract(rc);
        Vec3d h = new Vec3d(toCam.x, 0, toCam.z);
        if (h.lengthSquared() < 1.0e-6) h = new Vec3d(0, 0, 1);
        Vec3d right = WuyouFx.UP.crossProduct(h).normalize();      // หันหน้าเข้าหากล้องในแนวนอน
        double breath = 1.0 + 0.018 * Math.sin(T * 0.17);
        double H = RIFT_H * breath;
        Vec3d R = right.multiply(H * RIFT_ASPECT), U = WuyouFx.UP.multiply(H);

        // แสงฟุ้งไกลรอบรอยแหวก (ใหญ่ ๆ จาง ๆ)
        WuyouRenderer.spriteBB(WuyouRenderer.TEX_GLOW, rc, H * (0.55 + 1.05 * open), 0, (float) (0.30 * open));
        WuyouRenderer.spriteBB(WuyouRenderer.TEX_GLOW, rc, H * 0.55 * open, 0, (float) (0.22 * open));

        // ลำแสงบาง ๆ แผ่ออกจากรอยแหวก
        final int rays = 8;
        Vec3d camDir = WuyouRenderer.F.cam.subtract(rc);
        for (int k = 0; k < rays; k++) {
            double ang = k * Math.PI * 2 / rays + T * 0.006 * (k % 2 == 0 ? 1 : -1) + WuyouTimeline.hash(k, 21) * 0.5;
            Vec3d d = right.multiply(Math.cos(ang) * 0.7).add(WuyouFx.UP.multiply(Math.sin(ang)));
            d = WuyouFx.norm(d);
            double L = H * (0.9 + 0.9 * WuyouTimeline.hash(k, 22)) * (0.25 + 0.75 * open);
            Vec3d perp = WuyouFx.norm(d.crossProduct(camDir));
            float a = (float) (0.40 * open * (0.55 + 0.45 * Math.sin(T * 0.09 + k * 1.7)));
            WuyouRenderer.sprite(WuyouRenderer.TEX_RAY, rc.add(d.multiply(L)), perp.multiply(L * 0.22), d.multiply(-L), a);
        }

        // ตัวรอยแหวก: ภาพ 12 เฟรม ผสมสองเฟรมที่ติดกันตามระดับการเปิด → เปิดลื่นต่อเนื่อง
        double fr = open * (WuyouRenderer.RIFT_FRAMES - 1);
        int k0 = Math.min(WuyouRenderer.RIFT_FRAMES - 1, (int) Math.floor(fr));
        int k1 = Math.min(WuyouRenderer.RIFT_FRAMES - 1, k0 + 1);
        double mix = fr - k0;
        float master = (float) Math.min(1.0, 0.25 + open * 6.0);
        WuyouRenderer.sprite(WuyouRenderer.TEX_RIFT[k0], rc, R, U, (float) (1.0 - mix) * master);
        if (k1 != k0) WuyouRenderer.sprite(WuyouRenderer.TEX_RIFT[k1], rc, R, U, (float) mix * master);

        // คลื่นแสงเป็นวงขยายออกตอนฟ้าเริ่มแตก
        if (openRaw > 0 && openRaw < 1.0) {
            double k = openRaw;
            WuyouRenderer.spriteBB(WuyouRenderer.TEX_RING, rc, H * (0.2 + 1.7 * sm(k)), 0, (float) (0.5 * (1.0 - k) * Math.min(1.0, openRaw * 5.0)));
        }

        // ละอองแสงลอยขึ้นจากขอบรอยแหวก
        final int motes = 30;
        for (int k = 0; k < motes; k++) {
            double life = (T * 0.011 + WuyouTimeline.hash(k, 31)) % 1.0;
            double y = (WuyouTimeline.hash(k, 32) - 0.5) * 2.0 * H * 0.78 * open;
            double tt = Math.min(1.0, Math.abs(y) / (H * 0.88));
            double hw = H * 0.30 * open * Math.pow(Math.max(0.0, 1.0 - Math.pow(tt, 1.7)), 0.85);
            double sgn = WuyouTimeline.hash(k, 33) < 0.5 ? -1.0 : 1.0;
            double x = sgn * (hw + life * H * 0.12);
            Vec3d pos = rc.add(right.multiply(x)).add(0, y + life * H * 0.22, 0);
            double size = (0.35 + 0.55 * WuyouTimeline.hash(k, 34)) * (1.0 - 0.5 * life) * (0.5 + 0.5 * open);
            float a = (float) (0.9 * open * Math.sin(Math.PI * life));
            WuyouRenderer.spriteBB(WuyouRenderer.TEX_GLOW, pos, size, 0, a);
        }
    }
}
