package dev.ascension.rings.client.vfx;

import dev.ascension.rings.AscensionConfig;
import dev.ascension.rings.WuyouTimeline;
import dev.ascension.rings.client.vfx.WuyouFx.Pose;
import dev.ascension.rings.client.wuyou.WuyouState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * VFX สกิล K กระบี่เบิกจักรพรรดิไค · ทะเลโลหิต น้ำตานอง โลกสีเลือด
 * <ol>
 *   <li>เบิก: กระบี่เอกชูเหนือหัวแล้วฟันแหวกฟ้า (เส้นแสงแดงตามรอยฟัน) กระบี่ 72 เล่มไหลขึ้นไปเรียงเป็นวงล้อรัศมีหลังตัว</li>
 *   <li>ฟ้าเป็นสีเลือด จันทร์โลหิตดวงใหญ่ขึ้นบนฟ้า มงกุฎจักรพรรดิ (มี่ยนกวน: แผ่นมงกุฎ + สายลูกปัด 24 สาย) ลอยลงมาเหนือหัว</li>
 *   <li>ลูกปัดปลายสายหลั่ง "น้ำตาเลือด" เป็นสายยาวตกลงมา — ทะเลโลหิตไหลท่วมจากตัวผู้ร่ายออกไปทุกทิศ (ผิวน้ำคลื่น สะท้อนจันทร์โลหิต)</li>
 *   <li>คงอยู่: ฝนเลือดโปรย → ลดระดับ ฟ้าคืนสี</li>
 * </ol>
 * ไม่มีบล็อกถูกแก้ไขจริง ทะเลเป็นภาพ: ระนาบผิวน้ำที่ระดับเดียวกับตัวผู้ร่ายซึ่งภูมิประเทศที่สูงกว่าจะบังเอง (เห็นเหมือนน้ำท่วมที่ลุ่ม)
 */
final class WuyouBlood {
    private static final Vec3d UP = WuyouRenderer.UP, FX = WuyouRenderer.FX, FZ = WuyouRenderer.FZ;
    private static final int OP = WuyouTimeline.BLOOD_OPEN;

    private static final float[] CRIM = {0.95f, 0.08f, 0.06f};
    private static final float[] CRIM_L = {1.00f, 0.42f, 0.30f};
    private static final float[] DEEP = {0.40f, 0.02f, 0.04f};
    private static final float[] BEAD = {0.88f, 0.05f, 0.06f};
    private static final float[] MOON_A = {0.82f, 0.06f, 0.05f};
    private static final float[] MOON_B = {1.00f, 0.27f, 0.16f};

    private static final int STRINGS = 12;
    private static final int BEADS = 9;

    private WuyouBlood() {}

    private static double sm(double x) {
        return WuyouTimeline.smoother(x);
    }

    private static double h(int i, int k) {
        return WuyouTimeline.hash(i * 31 + k, 4242);
    }

    // ------------------------------------------------------------------ วาด

    static void draw(WuyouState.Run r, PlayerEntity p, ClientWorld world) {
        try {
            WuyouRenderer.tint(0.97f, 0.10f, 0.07f);
            drawAll(r, p);
        } finally {
            WuyouRenderer.untint();
        }
    }

    private static void drawAll(WuyouState.Run r, PlayerEntity p) {
        final Mesh SOLID = WuyouRenderer.SOLID, GLOW = WuyouRenderer.GLOW;
        final double T = WuyouRenderer.T;
        final float TD = WuyouRenderer.TD;
        final double t = r.ticks + TD;
        final double R = AscensionConfig.get().wuyouBloodRadius;
        final int floodEnd = WuyouTimeline.bloodFloodEnd(), holdEnd = WuyouTimeline.bloodHoldEnd();
        final float fade = (float) (1.0 - sm((t - holdEnd) / WuyouTimeline.BLOOD_DRAIN));
        if (fade <= 0.01f) return;
        final Vec3d c = r.start;
        final Vec3d dir = r.dir;
        final Vec3d side = new Vec3d(-dir.z, 0, dir.x);
        final Vec3d cam = WuyouRenderer.F.cam;
        final double rise = sm((t - 6.0) / (OP + 24.0));
        final float k = (float) (rise * fade);
        final double seaR = WuyouTimeline.bloodSea(t, R);
        final double seaLvl = WuyouTimeline.lerp(-0.7, 0.95, sm((t - OP) / (WuyouTimeline.BLOOD_FLOOD * 1.15))) - (1.0 - fade) * 2.6;
        final double seaY = c.y + seaLvl;
        final Vec3d moon = c.add(dir.multiply(55)).add(0, 92, 0);
        final float al = (float) Math.min(1.0, fade * 1.6);

        // ---- กระบี่เล่มเอก: ชู → ฟันแหวกฟ้า → ลอยค้างหน้าตัว
        Vec3d hand = p != null ? WuyouState.hand(p, TD) : c.add(0, 1.4, 0);
        Pose hero;
        if (t < OP - 14) {
            double e = sm(t / (OP - 14.0));
            Vec3d guard = Mesh.lerp(hand, c.add(0, 3.3, 0).add(dir.multiply(0.4)), e);
            Vec3d a = WuyouFx.norm(Mesh.lerp(dir.add(0, 0.35, 0), UP, e));
            hero = WuyouFx.flying(guard, a, WuyouTimeline.lerp(0.9, 2.0, e), 0.25 * e);
            WuyouRenderer.flare(hero.tip(), 1.0 + 6.0 * e, T * 0.06, 0.45f * (float) e);
        } else {
            double u = t < OP ? sm((t - (OP - 14.0)) / 14.0) : 1.0;
            double th = WuyouTimeline.lerp(Math.toRadians(112), Math.toRadians(-14), u);
            Vec3d pivot = c.add(0, 2.3, 0).add(dir.multiply(0.3));
            if (t < OP + 22) {
                // รอยฟัน: ริบบิ้นแสงตามปลายกระบี่ตลอดมุมที่ฟันผ่าน
                double rho = WuyouSwordModel.LEN * 2.0 * 0.82;
                int n = 14;
                Vec3d[] pts = new Vec3d[n];
                for (int i = 0; i < n; i++) {
                    double ang = WuyouTimeline.lerp(Math.toRadians(112), th, i / (n - 1.0));
                    pts[i] = pivot.add(dir.multiply(Math.cos(ang) * rho)).add(0, Math.sin(ang) * rho, 0);
                }
                float sa = (float) (t < OP ? 1.0 : 1.0 - sm((t - OP) / 22.0)) * fade;
                Vec3d wide = WuyouRenderer.wideToCam(pts[n - 1].subtract(pts[0]), pivot);
                GLOW.alpha = 0.20f * sa;
                GLOW.ribbonSmooth(pts, wide, 0.10, 2.6, CRIM, 1f);
                GLOW.alpha = 0.50f * sa;
                GLOW.ribbonSmooth(pts, wide, 0.04, 1.0, CRIM_L, 1f);
                GLOW.alpha = 0.85f * sa;
                GLOW.ribbonSmooth(pts, wide, 0.02, 0.28, WuyouFx.WHITE, 1f);
                GLOW.alpha = 1f;
            }
            if (t < OP + 12) {
                // ฟันถึงจุดสุด: ประกาย + วงคลื่น + แฉกแสงแดง
                double age = Math.max(0.0, t - OP);
                float a = (float) (t < OP ? sm((t - (OP - 6.0)) / 6.0) : 1.0 - age / 12.0);
                Vec3d tipP = pivot.add(dir.multiply(Math.cos(th) * 6.0)).add(0, Math.sin(th) * 6.0, 0);
                WuyouRenderer.flare(tipP, 10.0 + 14.0 * a, age * 0.3, a);
                WuyouRenderer.rays(tipP, 18.0 + age, 1.6, 16, age * 0.05, a * 0.8f);
            }
            if (t < OP) {
                Vec3d a = WuyouFx.norm(dir.multiply(Math.cos(th)).add(0, Math.sin(th), 0));
                hero = WuyouFx.flying(pivot, a, 2.0, 0.25);
            } else {
                double s = WuyouTimeline.lerp(2.0, 1.7, sm((t - OP) / 20.0));
                Vec3d a = WuyouFx.norm(dir.multiply(Math.cos(Math.toRadians(38))).add(0, Math.sin(Math.toRadians(38)), 0));
                Vec3d guard = c.add(0, 1.9 + 0.15 * Math.sin(T * 0.08), 0).add(dir.multiply(1.5));
                hero = WuyouFx.flying(guard, a, s, 0.25);
            }
        }
        WuyouFx.draw(SOLID, GLOW, hero, T, 2, al);
        WuyouRenderer.softGlow(hero.mid(), 3.2 * hero.s + 2.0, 0.22f * al);

        // ---- วงล้อกระบี่ 72 เล่ม (รัศมีหลังตัว ปลายกระบี่ชี้ออกรอบวง)
        Vec3d wc = c.add(0, 13, 0).subtract(dir.multiply(6.5));
        Vec3d feet = p != null ? p.getLerpedPos(TD) : c;
        double yawDeg = p != null ? MathHelper.lerpAngleDegrees(TD, p.prevBodyYaw, p.bodyYaw) : 0.0;
        double spin = T * 0.010;
        for (int i = 0; i < WuyouTimeline.SWORDS; i++) {
            double u = WuyouTimeline.clamp01((t - 4.0 - i * 0.28) / 20.0);
            double phi = i * Math.PI * 2 / WuyouTimeline.SWORDS + spin;
            Vec3d rad = side.multiply(Math.cos(phi)).add(0, Math.sin(phi), 0);
            Vec3d tan = side.multiply(-Math.sin(phi)).add(0, Math.cos(phi), 0);
            double s = 1.15 * (0.4 + 0.6 * fade);
            Pose wp = new Pose(wc.add(rad.multiply(5.0)), rad, tan, s);
            Pose pose = u >= 1.0 ? wp : WuyouFx.lerp(WuyouFx.haloPose(i, feet, yawDeg, T), wp, sm(u));
            double d = pose.o.distanceTo(cam);
            if (d > 170.0) continue;
            WuyouFx.draw(SOLID, null, pose, T, d < 40.0 ? 1 : 0, al);
        }
        float wa = (float) (sm((t - 8.0) / 24.0) * fade);
        if (wa > 0.01f) {
            WuyouRenderer.softGlow(wc, 17.0, 0.22f * wa);
            WuyouRenderer.softRing(wc, side, UP, 5.0, 0.35f * wa);
            WuyouRenderer.softRing(wc, side, UP, 8.6, 0.22f * wa);
        }

        // ---- จันทร์โลหิต
        if (k > 0.01f) {
            double rm = 15.0 * (0.6 + 0.4 * rise);
            Vec3d cr = WuyouRenderer.F.camRight, cu = WuyouRenderer.F.camUp;
            boolean old = GLOW.twoSided;
            GLOW.twoSided = true;
            GLOW.alpha = 0.55f * k;
            GLOW.disc(moon, cr, cu, rm, 0, Math.PI * 2, 40, MOON_A, 1f);
            GLOW.alpha = 0.30f * k;
            GLOW.disc(moon.add(cr.multiply(-rm * 0.18)).add(cu.multiply(rm * 0.2)), cr, cu, rm * 0.72, 0, Math.PI * 2, 32, MOON_B, 1f);
            GLOW.alpha = 1f;
            GLOW.twoSided = old;
            WuyouRenderer.softRing(moon, cr, cu, rm * 1.06, 0.50f * k);
            WuyouRenderer.softGlow(moon, rm * 2.8, 0.34f * k);
            WuyouRenderer.rays(moon, rm * 3.8, 2.6, 22, T * 0.002, 0.22f * k);
        }

        // ---- มงกุฎจักรพรรดิ + น้ำตาเลือดจากสายลูกปัด
        crown(r, c, dir, side, seaY, seaR, t, T, rise, fade, al);

        // ---- ทะเลโลหิต
        if (seaR > 1.5) {
            float sa = (float) Math.min(1.0, fade * 1.1);
            sea(c, seaY, seaR, t, moon, sa);
            WuyouRenderer.softRing(new Vec3d(c.x, seaY + 0.7, c.z), FX, FZ, Math.max(0.1, seaR - 1.2), 0.30f * k);
            // หมอกเลือดที่หน้าคลื่น
            if (t < floodEnd + 24) {
                float ma = (float) (t <= floodEnd ? 1.0 : 1.0 - (t - floodEnd) / 24.0) * fade;
                for (int i = 0; i < 28; i++) {
                    double ang = Math.PI * 2 * i / 28 + h(i, 5) * 0.3;
                    double d = seaR + (h(i, 6) - 0.5) * 2.0;
                    Vec3d base = new Vec3d(c.x + Math.cos(ang) * d, seaY + 0.4, c.z + Math.sin(ang) * d);
                    if (base.squaredDistanceTo(cam) > 200.0 * 200.0) continue;
                    WuyouRenderer.softPillar(base, 3.5 + 3.0 * h(i, 7), 2.8, 0.26f * ma);
                    WuyouRenderer.softGlow(base.add(0, 0.8, 0), 3.0, 0.22f * ma);
                }
            }
        }

        // ---- ฝนเลือดรอบกล้อง (เฉพาะตอนกล้องอยู่ในเขตทะเล)
        if (t > OP && cam.squaredDistanceTo(c.x, cam.y, c.z) < (seaR + 8.0) * (seaR + 8.0)) {
            float ra = 0.34f * k * (float) sm((t - OP) / 30.0);
            for (int i = 0; i < 72; i++) {
                double ang = h(i, 31) * Math.PI * 2, rad = 3.0 + 27.0 * Math.sqrt(h(i, 32));
                double y = cam.y + 22.0 - ((T * 1.5 + h(i, 33) * 40.0) % 40.0);
                Vec3d base = new Vec3d(cam.x + Math.cos(ang) * rad, y, cam.z + Math.sin(ang) * rad);
                WuyouRenderer.softPillar(base, 3.2, 0.07, ra);
            }
        }
    }

    // ------------------------------------------------------------------ มงกุฎ (มี่ยนกวน)

    private static void crown(WuyouState.Run r, Vec3d c, Vec3d dir, Vec3d side, double seaY, double seaR, double t, double T,
                              double rise, float fade, float al) {
        final Mesh SOLID = WuyouRenderer.SOLID;
        double sc = sm((t - 12.0) / 40.0);
        if (sc < 0.02) return;
        double drop = (1.0 - sm((t - OP * 0.4) / (OP * 1.1))) * 38.0;
        Vec3d cc = c.add(dir.multiply(10.0)).add(0, 66.0 + drop, 0);
        double tilt = 0.10;
        Vec3d zAx = WuyouFx.norm(dir.multiply(Math.cos(tilt)).add(0, -Math.sin(tilt), 0));
        Vec3d yAx = WuyouFx.norm(new Vec3d(0, Math.cos(tilt), 0).add(dir.multiply(Math.sin(tilt))));
        Vec3d xAx = side;
        float oa = SOLID.alpha;
        float os = SOLID.spec;
        SOLID.alpha = al;

        // แผ่นมงกุฎ + แผ่นทองด้านบน + หมวกทรงกระบอกใต้แผ่น
        SOLID.spec = 0f;
        SOLID.box(cc, xAx.multiply(14.0 * sc), yAx.multiply(0.7 * sc), zAx.multiply(20.0 * sc), DEEP, 0.25f);
        SOLID.box(cc.subtract(yAx.multiply(3.0 * sc)), xAx.multiply(6.3 * sc), yAx.multiply(2.3 * sc), zAx.multiply(8.0 * sc), DEEP, 0.2f);
        SOLID.spec = 0.55f;
        SOLID.box(cc.add(yAx.multiply(0.74 * sc)), xAx.multiply(10.6 * sc), yAx.multiply(0.12 * sc), zAx.multiply(16.6 * sc), WuyouFx.GOLD, 0.30f);
        SOLID.box(cc.subtract(yAx.multiply(1.2 * sc)), xAx.multiply(6.6 * sc), yAx.multiply(0.30 * sc), zAx.multiply(8.3 * sc), WuyouFx.GOLD, 0.30f);
        SOLID.spec = 0f;

        // สายลูกปัด 12 สายหน้า + 12 สายหลัง
        Vec3d bx = new Vec3d(0.62 * sc, 0, 0), by = new Vec3d(0, 0.62 * sc, 0), bz = new Vec3d(0, 0, 0.62 * sc);
        float streamIn = (float) sm((t - OP) / 36.0);
        for (int side2 = 0; side2 < 2; side2++) {
            double zOff = (side2 == 0 ? 19.2 : -19.2) * sc;
            for (int s = 0; s < STRINGS; s++) {
                double x = (-12.1 + s * (24.2 / (STRINGS - 1))) * sc;
                Vec3d prev = cc.add(xAx.multiply(x)).add(zAx.multiply(zOff)).subtract(yAx.multiply(0.7 * sc));
                int id = side2 * STRINGS + s;
                Vec3d bottom = prev;
                for (int b = 0; b < BEADS; b++) {
                    double sway = 0.9 * Math.sin(T * 0.05 + id * 0.7 + b * 0.35) * (b / (double) BEADS) * sc;
                    Vec3d pos = prev.subtract(0, (b == 0 ? 1.4 : 3.1) * sc, 0).add(dir.multiply(sway));
                    SOLID.limb(prev, pos, 0.11 * sc, 0.11 * sc, WuyouFx.GOLD, 0.35f);
                    boolean last = b == BEADS - 1;
                    float[] col = (b % 4 == 3) ? WuyouFx.GOLD : BEAD;
                    if (last) {
                        SOLID.sphere(pos, 0.95 * sc, 6, BEAD, 1f);
                    } else {
                        SOLID.box(pos, bx, by, bz, col, col == BEAD ? 0.7f : 0.3f);
                    }
                    prev = pos;
                    bottom = pos;
                }
                // น้ำตาเลือด: สายยาวจากลูกปัดปลายสายลงถึงผิวทะเล + ระลอกที่จุดตก
                double hgt = bottom.y - seaY;
                if (streamIn > 0.01f && hgt > 1.0) {
                    float pulse = (float) (0.65 + 0.35 * Math.sin(T * 0.21 + id * 1.9));
                    WuyouRenderer.softPillar(new Vec3d(bottom.x, seaY, bottom.z), hgt, 0.62, 0.34f * streamIn * pulse * fade);
                    WuyouRenderer.softPillar(new Vec3d(bottom.x, seaY, bottom.z), hgt, 0.20, 0.55f * streamIn * pulse * fade);
                    double dd = Math.hypot(bottom.x - c.x, bottom.z - c.z);
                    if (dd < seaR) {
                        double ph = (T * 0.045 + id * 0.37) % 1.0;
                        Vec3d lp = new Vec3d(bottom.x, seaY + 0.6, bottom.z);
                        WuyouRenderer.softRing(lp, FX, FZ, 0.6 + ph * 3.4, 0.50f * (float) (1.0 - ph) * streamIn * fade);
                        WuyouRenderer.softGlow(lp.add(0, 0.5, 0), 1.9, 0.34f * streamIn * fade);
                    }
                }
            }
        }
        SOLID.alpha = oa;
        SOLID.spec = os;

        // แสงเรืองรอบมงกุฎ
        WuyouRenderer.softGlow(cc, 30.0 * sc + 4.0, 0.26f * (float) sc * fade);
    }

    // ------------------------------------------------------------------ ทะเลโลหิต

    /**
     * ผิวทะเล: ตาราง polar (ถี่ใกล้กลาง) คลื่นซ้อนสามชั้น + สันคลื่นหน้าคลื่น; สีคำนวณเองทีละจุด (เฟรสเนล: เห็นเฉียงสะท้อนฟ้าแดง
     * มองจากบนลงมืดเข้ม + แสงสะท้อนจันทร์โลหิต) แล้วส่งเข้าเมชแบบเรืองเต็ม (emis=1) จึงไม่โดนแสงจำลองทับ
     */
    private static void sea(Vec3d c, double seaY, double R, double t, Vec3d moon, float alpha) {
        if (R < 1.5 || alpha < 0.02f) return;
        final Mesh SOLID = WuyouRenderer.SOLID, GLOW = WuyouRenderer.GLOW;
        final Vec3d cam = WuyouRenderer.F.cam;
        final int NR = 30, NA = 64;
        final double crestW = 2.4 + 0.02 * R;
        Vec3d[][] P = new Vec3d[NR + 1][NA];
        Vec3d[][] N = new Vec3d[NR + 1][NA];
        float[][][] C = new float[NR + 1][NA][];
        float[][] A = new float[NR + 1][NA];
        for (int i = 0; i <= NR; i++) {
            double rr = R * Math.pow(i / (double) NR, 1.25);
            for (int j = 0; j < NA; j++) {
                double a = Math.PI * 2 * j / NA, ca = Math.cos(a), sa = Math.sin(a);
                double x = c.x + ca * rr, z = c.z + sa * rr;
                double ph1 = 0.55 * rr - 0.11 * t + 0.8 * Math.sin(a * 3.0);
                double ph2 = 0.9 * x + 0.7 * z + 0.07 * t;
                double ph3 = 0.37 * x - 1.1 * z - 0.05 * t;
                double cr = (R - 2.5 - rr) / crestW;
                double crest = 0.8 / (1.0 + cr * cr);
                double y = seaY + 0.22 * Math.sin(ph1) + 0.14 * Math.sin(ph2) + 0.10 * Math.sin(ph3) + crest;
                double gr = 0.22 * 0.55 * Math.cos(ph1) + 1.6 * cr / (crestW * (1.0 + cr * cr) * (1.0 + cr * cr));
                double gx = gr * ca + 0.14 * 0.9 * Math.cos(ph2) + 0.10 * 0.37 * Math.cos(ph3);
                double gz = gr * sa + 0.14 * 0.7 * Math.cos(ph2) - 0.10 * 1.1 * Math.cos(ph3);
                Vec3d p = new Vec3d(x, y, z);
                Vec3d n = new Vec3d(-gx, 1.0, -gz).normalize();
                Vec3d tv = cam.subtract(p);
                double dl = tv.length();
                tv = dl < 1.0e-6 ? UP : tv.multiply(1.0 / dl);
                double nt = n.dotProduct(tv);
                double fres = 1.0 - Math.min(1.0, Math.max(0.0, nt));
                double fr = fres * fres * Math.sqrt(fres);
                double kk = 0.12 + 0.78 * fr;
                double rr0 = 0.20 + (0.85 - 0.20) * kk, rg = 0.0 + (0.10 - 0.0) * kk, rb = 0.015 + (0.07 - 0.015) * kk;
                // แสงสะท้อนจันทร์โลหิต
                Vec3d rv = n.multiply(2.0 * nt).subtract(tv);
                Vec3d md = moon.subtract(p).normalize();
                double sp = Math.max(0.0, rv.dotProduct(md));
                double sp2 = sp * sp, sp4 = sp2 * sp2, sp8 = sp4 * sp4;
                double spec = sp8 * sp8 * sp8;
                rr0 += 1.10 * spec + 0.45 * crest;
                rg += 0.50 * spec + 0.03 * crest;
                rb += 0.38 * spec + 0.03 * crest;
                C[i][j] = new float[]{(float) Math.min(1.0, rr0), (float) Math.min(1.0, rg), (float) Math.min(1.0, rb)};
                A[i][j] = (float) (alpha * 0.90 * WuyouTimeline.clamp01((R - rr) / 1.5));
                P[i][j] = p;
                N[i][j] = n;
            }
        }
        boolean oldTwo = SOLID.twoSided;
        float oldA = SOLID.alpha, oldS = SOLID.spec;
        SOLID.twoSided = true;
        SOLID.spec = 0f;
        for (int i = 0; i < NR; i++) {
            for (int j = 0; j < NA; j++) {
                int j2 = (j + 1) % NA;
                int[][] q = {{i, j}, {i + 1, j}, {i + 1, j2}, {i, j2}};
                for (int[] v : q) {
                    SOLID.alpha = A[v[0]][v[1]];
                    SOLID.v(P[v[0]][v[1]], N[v[0]][v[1]], C[v[0]][v[1]], 1f);
                }
            }
        }
        SOLID.twoSided = oldTwo;
        SOLID.alpha = oldA;
        SOLID.spec = oldS;

        // ประกายแดงเรืองเบา ๆ บนผิวน้ำรอบ ๆ กล้อง (ให้ผิวมีชีวิตเวลาเดินอยู่ในทะเล)
        for (int i = 0; i < 26; i++) {
            double ang = h(i, 41) * Math.PI * 2, rad = 2.0 + 26.0 * Math.sqrt(h(i, 42));
            double x = cam.x + Math.cos(ang) * rad, z = cam.z + Math.sin(ang) * rad;
            if (Math.hypot(x - c.x, z - c.z) > R - 2.0) continue;
            double tw = 0.5 + 0.5 * Math.sin(t * 0.17 + i * 2.3);
            WuyouRenderer.softGlow(new Vec3d(x, seaY + 0.55, z), 0.9 + 0.5 * tw, 0.16f * (float) tw * alpha);
        }
        GLOW.alpha = 1f;
    }
}
