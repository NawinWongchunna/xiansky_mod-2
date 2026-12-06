package dev.ascension.rings.client.vfx;

import dev.ascension.rings.PhoenixTimeline;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * เอฟเฟกต์ "ขุดดินจริง" ที่ประกอบจาก PhoenixEarth (ก้อนดินที่จำลองฟิสิกส์ไว้): พื้นสั่น รอยร้าวดำ ฝุ่นฟุ้งเป็นกลุ่มควันนุ่ม
 * คลื่นฝุ่นไหลเลียพื้น เศษดินกระแทกพื้นแล้วฝุ่นกระจาย รอยไหม้รอบปากหลุม ควัน/สะเก็ดไฟจากลาวาก้นหลุม
 * ทุกอย่างคำนวณจากเวลาล้วน ๆ (ไม่มีสถานะ) — ใช้ได้ทั้งตอนเรียกกระบี่ (หลุมลาวา) และตอนดิ่งปักพื้น (หลุมกระแทก)
 */
final class PhoenixDig {
    private static final float[][] SOIL_DEF = {
            {0.47f, 0.34f, 0.22f}, {0.42f, 0.31f, 0.21f}, {0.40f, 0.37f, 0.35f}, {0.33f, 0.31f, 0.31f}};
    private static final float[] GRASS_DEF = {0.36f, 0.52f, 0.20f};
    private static final float[] ASH = {0.11f, 0.08f, 0.065f};
    private static final float[] SOOT = {0.045f, 0.038f, 0.034f};
    private static final float[] LAVA = {1.00f, 0.42f, 0.08f};
    private static final float[] WARM = {1.00f, 0.58f, 0.20f};
    private static final float[] HOT = PhoenixSwordModel.HOT;

    private final PhoenixScene sc;

    PhoenixDig(PhoenixScene sc) {
        this.sc = sc;
    }

    // ------------------------------------------------------------------ ตัวช่วย

    private static double sm(double x) {
        return PhoenixEarth.sm(x);
    }

    private static double hash(double x) {
        double s = Math.sin(x * 127.1 + 311.7) * 43758.5453;
        return s - Math.floor(s);
    }

    private static double frac(double x) {
        return x - Math.floor(x);
    }

    private static float[][] soil(PhoenixScene.View v) {
        return v.soil != null ? v.soil : SOIL_DEF;
    }

    private static float[] cover(PhoenixScene.View v) {
        return v.soil != null ? v.cover : GRASS_DEF;
    }

    private double gy(PhoenixScene.View v, double x, double z, double base) {
        return v.ground == null ? base : v.ground.at(x, z);
    }

    /** สีฝุ่น: ดินผสมเทาอ่อน (ฝุ่นสว่างกว่าดินเสมอ) คูณแสงโลก — k 0..1 = สว่างขึ้นตามความสูง/อายุ */
    private static float[] dustCol(PhoenixScene.View v, double k) {
        float[][] s = soil(v);
        float r = (s[0][0] + s[1][0]) * 0.5f, g = (s[0][1] + s[1][1]) * 0.5f, b = (s[0][2] + s[1][2]) * 0.5f;
        float lf = 0.30f + 0.70f * v.light;
        float m = 0.50f + 0.18f * (float) k;
        return new float[]{(r + (0.70f - r) * m) * lf, (g + (0.66f - g) * m) * lf, (b + (0.60f - b) * m) * lf};
    }

    private void puff(Vec3d c, double half, double roll, double a, float[] col) {
        if (a <= 0.004 || half <= 0.01) return;
        sc.dust.add(new PhoenixScene.Spr(false, c, half, roll, (float) Math.min(1.0, a), col));
    }

    // ------------------------------------------------------------------ รอยดำบนพื้น (decal: โปร่งแสงปกติ ไม่ใช่แสงบวก)

    private void dv(Vec3d p, float[] col, double a, float light) {
        sc.decal.alpha = (float) a;
        sc.decal.v(p, PhoenixScene.UP, new float[]{col[0] * light, col[1] * light, col[2] * light}, 1f);
    }

    /**
     * วงรอยไหม้รอบหลุม: โปรไฟล์ off[]/alpha[] ตามรัศมีอ้างอิง (ตามรูปปากหลุมถ้า follow) ขอบนอกโปร่ง 0
     * ทุกจุดยอดวางตามความสูงพื้นจริง (+0.04) จึงแนบพื้นไม่ลอย/ไม่จม
     */
    private void ringDecal(PhoenixScene.View v, Vec3d c, boolean follow, double base, double[] off, double[] alpha, float[] col, int seg) {
        int np = off.length;
        Vec3d[][] P = new Vec3d[np][seg + 1];
        for (int i = 0; i <= seg; i++) {
            double ang = 2 * Math.PI * (i % seg) / seg;
            double r0 = follow ? PhoenixTimeline.pitRadius(0, ang) : base;
            double nz = 0.22 * Math.sin(ang * 4 + 1.0) + 0.14 * Math.sin(ang * 7 + 2.3);
            for (int k = 0; k < np; k++) {
                double r = r0 + off[k] + (k > 0 ? nz * k : 0.0);
                double x = c.x + Math.cos(ang) * r, z = c.z + Math.sin(ang) * r;
                P[k][i] = new Vec3d(x, gy(v, x, z, c.y) + 0.04, z);
            }
        }
        for (int k = 0; k < np - 1; k++)
            for (int i = 0; i < seg; i++) {
                dv(P[k][i], col, alpha[k], v.light);
                dv(P[k][i + 1], col, alpha[k], v.light);
                dv(P[k + 1][i + 1], col, alpha[k + 1], v.light);
                dv(P[k + 1][i], col, alpha[k + 1], v.light);
            }
    }

    /** รอยร้าวสีดำ (ดินแยก) — ร้าวมืดก่อน ค่อยเรืองทีหลังด้วย drawCracks ของ PhoenixScene */
    private void darkCracks(PhoenixScene.View v, PhoenixScene.CrackNet net, Vec3d c, double growth, double alpha) {
        if (growth <= 0.001 || alpha <= 0.01) return;
        double lim = growth * net.R;
        for (int li = 0; li < net.pts.size(); li++) {
            List<Double> rr = new java.util.ArrayList<>();
            Vec3d[] pts = sc.crackPts(net, li, c, lim, rr, 0.045);
            int n = pts.length;
            if (n < 2) continue;
            double ws = net.width.get(li);
            double[] hw = new double[n];
            float[] aa = new float[n];
            float[][] cc = new float[n][];
            for (int k = 0; k < n; k++) {
                double rn = rr.get(k) / net.R;
                double tip = k == n - 1 ? 0.2 : (k == n - 2 ? 0.6 : 1.0);
                if (growth >= 0.999) tip = 1.0;
                hw[k] = (0.04 + 0.19 * (1.0 - 0.8 * rn)) * ws;
                aa[k] = (float) (alpha * 0.85 * (1.0 - 0.45 * rn) * tip);
                cc[k] = new float[]{SOOT[0] * v.light, SOOT[1] * v.light, SOOT[2] * v.light};
            }
            strip(pts, hw, cc, aa);
        }
    }

    private void strip(Vec3d[] pts, double[] hw, float[][] cols, float[] alph) {
        int cnt = pts.length;
        Vec3d[] L = new Vec3d[cnt], R = new Vec3d[cnt];
        for (int i = 0; i < cnt; i++) {
            Vec3d d = pts[Math.min(cnt - 1, i + 1)].subtract(pts[Math.max(0, i - 1)]);
            Vec3d pp = PhoenixScene.UP.crossProduct(d);
            double l = pp.length();
            pp = l < 1.0e-7 ? new Vec3d(1, 0, 0) : pp.multiply(1.0 / l);
            L[i] = pts[i].add(pp.multiply(hw[i]));
            R[i] = pts[i].subtract(pp.multiply(hw[i]));
        }
        for (int i = 0; i < cnt - 1; i++) {
            decalV(L[i], cols[i], 0f);
            decalV(pts[i], cols[i], alph[i]);
            decalV(pts[i + 1], cols[i + 1], alph[i + 1]);
            decalV(L[i + 1], cols[i + 1], 0f);
            decalV(pts[i], cols[i], alph[i]);
            decalV(R[i], cols[i], 0f);
            decalV(R[i + 1], cols[i + 1], 0f);
            decalV(pts[i + 1], cols[i + 1], alph[i + 1]);
        }
    }

    private void decalV(Vec3d p, float[] col, float a) {
        sc.decal.alpha = a;
        sc.decal.v(p, PhoenixScene.UP, col, 1f);
    }

    // ------------------------------------------------------------------ ฝุ่น

    /** เสาฝุ่นที่ปะทุขึ้นจากปากหลุม: กลุ่มควันลอยขึ้นช้าลงตามแรงต้านอากาศ ขยายตัว จางหาย */
    private void dustColumn(PhoenixScene.View v, double t, Vec3d b, double t0, int n, double span, double spawnR, double vy0, double vyVar,
                            double alpha, double sizeScale, double life, long salt) {
        double wx = (hash(salt * 0.31) - 0.5) * 0.024, wz = (hash(salt * 0.57) - 0.5) * 0.024;
        for (int i = 0; i < n; i++) {
            double u = (i + 0.5) / n;
            double birth = t0 + span * Math.pow(u, 1.15) + 3.0 * hash(i * 1.3 + salt);
            double age = t - birth;
            if (age < 0 || age > life) continue;
            double ang = hash(i * 3.1 + salt) * 2 * Math.PI, rad = spawnR * Math.sqrt(hash(i * 1.7 + salt));
            double v0 = vy0 + vyVar * hash(i * 2.3 + salt), tau = 20.0;
            double e = 1.0 - Math.exp(-age / tau);
            double sp = (0.8 + 2.2 * hash(i * 4.1 + salt)) * e * sizeScale;
            double x = b.x + Math.cos(ang) * (rad + sp) + wx * age;
            double z = b.z + Math.sin(ang) * (rad + sp) + wz * age;
            double y = b.y + 0.25 + v0 * tau * e;
            double half = sizeScale * (0.65 + 0.9 * hash(i * 5.7 + salt)) + 0.035 * sizeScale * Math.pow(age, 0.95);
            double a = alpha * (0.8 + 0.4 * hash(i * 6.3 + salt)) * sm(age / 7.0) * (1.0 - sm((age - life * 0.34) / (life * 0.66)));
            double roll = hash(i * 7.7 + salt) * 2 * Math.PI + age * 0.004 * (hash(i + salt) > 0.5 ? 1 : -1);
            puff(new Vec3d(x, y, z), half, roll, a, dustCol(v, Math.min(1.0, (y - b.y) / 6.0)));
        }
    }

    /** คลื่นฝุ่นเลียพื้นแผ่ออกจากขอบหลุม (เหมือนฝุ่นจากแรงระเบิด) */
    private void dustSurge(PhoenixScene.View v, double t, Vec3d c, boolean follow, double r0, double t0, int n, double span, double speed,
                           double alpha, double sizeScale, double life, long salt) {
        for (int i = 0; i < n; i++) {
            double u = (i + 0.5) / n;
            double birth = t0 + span * Math.pow(u, 1.1) + 2.0 * hash(i * 1.9 + salt);
            double age = t - birth;
            if (age < 0 || age > life) continue;
            double ang = (i + hash(i * 2.9 + salt)) / n * 2 * Math.PI;
            double rs = (follow ? PhoenixTimeline.pitRadius(0, ang) : r0) - 0.15;
            double tau = 22.0, e = 1.0 - Math.exp(-age / tau);
            double dist = speed * (0.7 + 0.6 * hash(i * 3.3 + salt)) * tau * e;
            double x = c.x + Math.cos(ang) * (rs + dist), z = c.z + Math.sin(ang) * (rs + dist);
            double y = gy(v, x, z, c.y) + 0.20 + 0.25 * hash(i * 4.7 + salt) + 0.012 * Math.min(age, 40.0);
            double half = sizeScale * (0.8 + 0.7 * hash(i * 5.3 + salt)) + 0.045 * sizeScale * Math.min(age, 60.0);
            double a = alpha * (0.75 + 0.5 * hash(i * 6.1 + salt)) * sm(age / 5.0) * (1.0 - sm((age - life * 0.33) / (life * 0.67)));
            double roll = hash(i * 7.3 + salt) * 2 * Math.PI;
            puff(new Vec3d(x, y, z), half, roll, a, dustCol(v, 0.3));
        }
    }

    /** ควันฝุ่นบาง ๆ ที่พ่นจากรอยร้าวตอนพื้นสั่น */
    private void crackWisps(PhoenixScene.View v, double t, PhoenixScene.CrackNet net, Vec3d c, double growth, int n, double t0, double t1, long salt) {
        if (growth <= 0.01) return;
        for (int i = 0; i < n; i++) {
            double birth = t0 + (t1 - t0) * hash(i * 1.77 + salt);
            double age = t - birth;
            if (age < 0 || age > 62) continue;
            int li = (int) (hash(i * 2.13 + salt) * net.pts.size()) % net.pts.size();
            double[][] p = net.pts.get(li);
            int k = 1 + (int) (hash(i * 3.71 + salt) * (p.length - 1)) % (p.length - 1);
            if (net.rad.get(li)[k] > growth * net.R) continue;
            double x = c.x + p[k][0], z = c.z + p[k][1];
            double y = gy(v, x, z, c.y) + 0.12 + 0.013 * age;
            double half = 0.26 + 0.014 * age;
            double a = 0.17 * sm(age / 6.0) * (1.0 - sm((age - 22.0) / 38.0));
            puff(new Vec3d(x, y, z), half, hash(i * 5.3 + salt) * 6.28, a, dustCol(v, 0.2));
        }
    }

    /** ก้อนดินกระแทกพื้น → ฝุ่นแตกกระจายเป็นกลุ่ม / ตกลาวา → ประกายวาบ + ควันดำ; ก้อนใหญ่ที่กำลังบินมีฝุ่นลากหาง */
    private void clodDust(PhoenixScene.View v, PhoenixEarth.Data d, double t) {
        for (PhoenixEarth.Burst b : d.bursts) {
            double age = t - b.tick;
            if (age < 0) continue;
            if (!b.lava) {
                if (age > 34 || b.s < 0.22) continue;
                double s = Math.min(1.0, b.s);
                double a = 0.22 * s * sm(age / 2.0) * Math.pow(1.0 - age / 34.0, 1.4);
                double half = 0.30 + 0.55 * s + 0.04 * age;
                double ox = (hash(b.tick * 1.3 + b.x) - 0.5) * 0.5, oz = (hash(b.tick * 2.1 + b.z) - 0.5) * 0.5;
                puff(new Vec3d(b.x + ox, b.y + 0.15 + 0.012 * age, b.z + oz), half, hash(b.x * 3.7 + b.z) * 6.28, a, dustCol(v, 0.3));
                if (s > 0.55) puff(new Vec3d(b.x - ox, b.y + 0.28 + 0.016 * age, b.z - oz), half * 0.8, hash(b.z * 2.9 + b.x) * 6.28, a * 0.7, dustCol(v, 0.5));
            } else {
                if (age > 14) continue;
                double k = age / 14.0;
                sc.spr(new Vec3d(b.x, b.y + 0.2, b.z), 0.9 + b.s * 0.8, (float) (0.55 * (1 - k) * (1 - k)), HOT);
                double a2 = 0.20 * sm(age / 3.0) * (1 - k);
                puff(new Vec3d(b.x, b.y + 0.4 + 0.09 * age, b.z), 0.4 + 0.07 * age, hash(b.x + b.z * 7) * 6.28, a2, new float[]{0.20f * v.light, 0.17f * v.light, 0.15f * v.light});
            }
        }
        for (PhoenixEarth.Clod c : d.clods) {
            if (c.size < 0.27 || c.slump) continue;
            if (c.restTick >= 0 && t >= c.restTick) continue;
            if (c.absorbed && t >= c.absTick) continue;
            for (int q = 0; q < 1; q++) {
                double lag = 3.5 + 3.0 * q;
                double[] p = PhoenixEarth.posAt(c, t - lag);
                if (p == null) continue;
                puff(new Vec3d(p[0], p[1], p[2]), 0.18 + c.size * 0.6 + 0.02 * lag, hash(c.seed * 0.001 + q) * 6.28, 0.12 * (1.0 - lag / 8.5), dustCol(v, 0.4));
            }
        }
    }

    /** ควันดำ/เทาลอยขึ้นจากก้นหลุมลาวาเรื่อย ๆ (วนตามเวลา ใช้ต่อเนื่องข้ามเฟส) */
    private void pitSmoke(PhoenixScene.View v, Vec3d c, double clock, double inten, double spread) {
        if (inten <= 0.01) return;
        float lf = 0.35f + 0.65f * v.light;
        for (int i = 0; i < 9; i++) {
            double cyc = frac(clock * 0.0075 + hash(i * 1.9 + 4.0));
            double x = c.x + (hash(i * 2.3) - 0.5) * spread + Math.sin(clock * 0.03 + i) * 0.35 * cyc;
            double z = c.z + (hash(i * 3.1) - 0.5) * spread + Math.cos(clock * 0.027 + i) * 0.35 * cyc;
            double y = c.y - 1.2 + cyc * 7.0;
            double half = 0.55 + cyc * 1.7 + 0.3 * hash(i * 4.9);
            double a = inten * 0.20 * Math.pow(Math.sin(Math.PI * cyc), 1.2);
            float[] col = {(0.24f + 0.10f * (float) (1 - cyc)) * lf, (0.20f + 0.04f * (float) (1 - cyc)) * lf, (0.18f) * lf};
            puff(new Vec3d(x, y, z), half, hash(i * 6.1) * 6.28 + clock * 0.003, a, col);
        }
    }

    // ------------------------------------------------------------------ เรียกกระบี่ (RISE)

    private PhoenixScene.CrackNet pitNet(PhoenixScene.View v) {
        PhoenixScene.CrackNet n = new PhoenixScene.CrackNet(v.seed, 8.0, 8);
        n.rMin = PhoenixTimeline.PIT_R + 0.6;
        return n;
    }

    private PhoenixEarth.Data summon(PhoenixScene.View v) {
        if (v.cache.earth == null) v.cache.earth = PhoenixEarth.summon((int) v.seed, v.site, v.ground);
        return v.cache.earth;
    }

    private PhoenixEarth.Data crater(PhoenixScene.View v) {
        if (v.cache.crater == null) v.cache.crater = PhoenixEarth.crater((int) v.seed, v.plant, v.ground);
        return v.cache.crater;
    }

    /** ความร้อนของหลุม (0..1): เริ่มเรืองเมื่อขุดถึงชั้นลึกและเห็นลาวา */
    static double heat(double t) {
        return sm((t - (PhoenixTimeline.DIG_START + 2 * PhoenixTimeline.LAYER_GAP + 8)) / 44.0);
    }

    void rise(PhoenixScene.View v, double t) {
        PhoenixEarth.Data d = summon(v);
        Vec3d S = v.site;
        float lf = v.light;
        double grow = sm(t / PhoenixTimeline.CRACK_END);
        if (v.cache.pit == null) v.cache.pit = pitNet(v);
        // ร้าวมืดก่อน (ดินแยก) แล้วค่อยเรืองแดงตามความร้อนที่ดันขึ้น
        darkCracks(v, v.cache.pit, S, grow, sm(t / 10.0));
        double glowK = sm((t - 20.0) / (PhoenixTimeline.DIG_START + 20.0 - 20.0));
        sc.drawCracks(v.cache.pit, S, grow, 0.12 * glowK + 0.30 * heat(t), v.clock);
        // รอยไหม้/รอยดินถูกเขย่ารอบปากหลุม ค่อยเข้มขึ้นเมื่อเริ่มขุด
        double sk = sm((t - PhoenixTimeline.DIG_START) / 36.0);
        scorch(v, S, sk);
        // ฝุ่นจากรอยร้าวตอนพื้นสั่น
        crackWisps(v, t, v.cache.pit, S, grow, 18, 5.0, PhoenixTimeline.DIG_START + 24.0, 11);
        // เศษดินเม็ดเล็ก ๆ กระโดดบนพื้นก่อนระเบิด (พื้นสั่น)
        grit(v, S, t);
        // ก้อนดินที่หลุดจากบล็อกที่ถูกขุดจริง
        PhoenixEarth.drawClods(d, t, -1, sc.dirt, soil(v), cover(v), lf, v.cam);
        clodDust(v, d, t);
        // เสาฝุ่น + คลื่นฝุ่นเลียพื้น
        Vec3d mouth = new Vec3d(S.x, S.y, S.z);
        dustColumn(v, t, mouth, PhoenixTimeline.DIG_START - 2, 40, 56, 1.3, 0.22, 0.30, 0.30, 1.0, 118, 101);
        dustSurge(v, t, S, true, 0, PhoenixTimeline.DIG_START + 2, 30, 54, 0.12, 0.30, 0.9, 92, 202);
        // แสงลาวาส่องจากก้นหลุมเมื่อขุดลึกถึงชั้นลาวา
        double h = heat(t);
        lavaGlow(v, S, h, t);
        pitSmoke(v, S, v.clock, 0.85 * h, 1.6);
    }

    /** ร่องรอยของหลุมที่ขุดแล้ว (ใช้ตอน READY/LAUNCH/PLANTED/RETRIEVE) — fade 0..1, fadeT >= 0 = กำลังคืนพื้น */
    void pitState(PhoenixScene.View v, double fade, double fadeT, double inten) {
        if (fade <= 0.01) return;
        PhoenixEarth.Data d = summon(v);
        Vec3d S = v.site;
        if (v.cache.pit == null) v.cache.pit = pitNet(v);
        darkCracks(v, v.cache.pit, S, 1.0, fade);
        sc.drawCracks(v.cache.pit, S, 1.0, inten * fade, v.clock);
        scorch(v, S, fade);
        PhoenixEarth.drawClods(d, 1.0e9, fadeT, sc.dirt, soil(v), cover(v), v.light, v.cam);
        lavaGlow(v, S, fade, v.clock);
        pitSmoke(v, S, v.clock, 0.75 * fade, 1.6);
    }

    /** รอยไหม้รอบปากหลุม (ดินดำเกรียม + เถ้าจาง ๆ) */
    private void scorch(PhoenixScene.View v, Vec3d c, double k) {
        if (k <= 0.01) return;
        ringDecal(v, c, true, 0, new double[]{0.5, 0.95, 1.8, 3.4}, new double[]{0.80 * k, 0.62 * k, 0.28 * k, 0.0}, SOOT, 56);
        ringDecal(v, c, true, 0, new double[]{1.6, 3.2, 5.6}, new double[]{0.0, 0.30 * k, 0.0}, ASH, 48);
    }

    /** ลาวาก้นหลุม: แสงส้มส่องขึ้น + สะเก็ดไฟลอยขึ้น (ตัวลาวาเป็นบล็อกจริงที่เกมวาดเอง) */
    private void lavaGlow(PhoenixScene.View v, Vec3d S, double h, double clock) {
        if (h <= 0.01) return;
        double pul = 0.85 + 0.15 * Math.sin(clock * 0.17);
        sc.flat(new Vec3d(S.x, S.y - 2.9, S.z), 2.9, (float) (0.38 * h * pul), LAVA);
        sc.spr(new Vec3d(S.x, S.y + 0.4, S.z), 3.4, (float) (0.15 * h * pul), LAVA);
        sc.embers(S.add(0, -2.8, 0), 1.9, 9.0, 24, clock, 0.9 * h, 0.10, 3.0, 0.19);
    }

    /** เม็ดดินเล็กกระโดดบนพื้นระหว่างพื้นสั่น (ก่อนขุด) */
    private void grit(PhoenixScene.View v, Vec3d S, double t) {
        double a0 = 3.0, a1 = PhoenixTimeline.DIG_START + 4.0;
        if (t < a0 || t > a1 + 14) return;
        float[][] sl = soil(v);
        for (int i = 0; i < 46; i++) {
            double per = 7.0 + 6.0 * hash(i * 1.3);
            double ph = frac((t - a0) / per + hash(i * 2.9));
            double on = sm((t - a0) / 18.0) * (1.0 - sm((t - a1) / 12.0));
            if (on <= 0.01) continue;
            double ang = hash(i * 3.7) * 2 * Math.PI, rr = PhoenixTimeline.PIT_R + 0.7 + 5.0 * Math.pow(hash(i * 4.3), 0.8);
            double x = S.x + Math.cos(ang) * rr, z = S.z + Math.sin(ang) * rr;
            double hop = Math.max(0.0, Math.sin(Math.PI * Math.min(1.0, ph * 2.2))) * (0.10 + 0.30 * on) * hash(i * 5.1 + 0.3);
            double y = gy(v, x, z, S.y) + 0.04 + hop;
            double sz = 0.03 + 0.045 * hash(i * 6.9);
            float[] base = sl[0];
            float lf = v.light * (0.85f + 0.3f * (float) hash(i * 7.7));
            sc.dirt.alpha = 1f;
            gritLump(new Vec3d(x, y, z), sz, new float[]{base[0] * lf, base[1] * lf, base[2] * lf});
        }
    }

    private void gritLump(Vec3d c, double r, float[] col) {
        // เม็ดเล็ก: แปดหน้า 8 หน้านุ่ม ๆ (ปกติเล็กจนมองเป็นเม็ดฝุ่น)
        Vec3d ax = new Vec3d(r, 0, 0), ay = new Vec3d(0, r * 0.8, 0), az = new Vec3d(0, 0, r);
        sc.dirt.gem(c, ax, ay, az, col, 0f);
    }

    // ------------------------------------------------------------------ ดิ่งปักพื้น (หลุมกระแทก)

    /** หลังกระบี่ปักพื้น: เศษดินกระเด็นจากหลุมกระแทก + ฝุ่นแผ่ + รอยไหม้ (t = tick ในเฟส PLANTED; RETRIEVE ใช้ fadeT) */
    void impact(PhoenixScene.View v, double t, double fade, double fadeT) {
        if (fade <= 0.01) return;
        PhoenixEarth.Data d = crater(v);
        Vec3d P = v.plant;
        if (fadeT < 0) {
            PhoenixEarth.drawClods(d, t, -1, sc.dirt, soil(v), cover(v), v.light, v.cam);
            clodDust(v, d, t);
            dustColumn(v, t, P, 0, 22, 8, 1.3, 0.26, 0.34, 0.34, 0.85, 80, 303);
            dustSurge(v, t, P, false, 2.6, 0, 30, 10, 0.34, 0.34, 0.9, 80, 404);
        } else {
            PhoenixEarth.drawClods(d, 1.0e9, fadeT, sc.dirt, soil(v), cover(v), v.light, v.cam);
        }
        if (v.cache.hit == null) v.cache.hit = sc.hitNet(v);
        darkCracks(v, v.cache.hit, P, fadeT < 0 ? sm(t / 14.0) : 1.0, 0.9 * fade);
        double k = sm(t / 6.0) * fade;
        ringDecal(v, P, false, 2.7, new double[]{0.15, 0.7, 1.6, 3.0}, new double[]{0.75 * k, 0.55 * k, 0.24 * k, 0.0}, SOOT, 48);
    }
}
