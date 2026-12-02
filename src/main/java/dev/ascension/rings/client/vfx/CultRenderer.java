package dev.ascension.rings.client.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.ascension.rings.CultTimeline;
import dev.ascension.rings.client.cult.CultState;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * ภาพคัทซีน "นั่งสมาธิบรรลุขั้นหยวนอิง" (ปุ่ม O) — วาดเองทั้งหมดด้วยแสง/ริบบิ้นนุ่ม ๆ ไม่มีบล็อกเหลี่ยม
 *
 *   ค่ายกลลายยันต์ใต้เท้า → สายปราณไหลวนเข้าตันเถียน → ทารกวิญญาณโปร่งแสง (Fresnel: กลางจาง ขอบสว่าง) ก่อตัวเหนือศีรษะ
 *   → ลืมตา คลื่นกระแทก → เสาแสงหลายชั้นพุ่งทะลุฟ้า → แตกเป็น "ต้นไม้สายฟ้า" ปกคลุมท้องฟ้า (กิ่งเศษส่วน กะพริบแบบไฟฟ้า
 *   ประกายทองรูปเสี้ยว ม่านสายฟ้าห้อยลง) + เสาแสงไกลรอบขอบฟ้า + เมฆพายุ/เมฆทองขอบฟ้า → สลายเป็นละอองแสง ทารกวิญญาณหลอมกลับเข้าตัว
 *
 * ทุกอย่างคำนวณจากเวลาของ run (tick + partial tick) จึงตรงกับ server และเฟรมเรียบ ผู้เล่นคนอื่นที่อยู่ใกล้ก็เห็นเหมือนกัน
 */
public final class CultRenderer {
    private static final Identifier T_GLOW = AscensionRenderer.tex("wuyou/glow");
    private static final Identifier T_RING = AscensionRenderer.tex("wuyou/shock_ring");
    private static final Identifier T_RAY = AscensionRenderer.tex("wuyou/ray");
    private static final Identifier T_FLARE = AscensionRenderer.tex("wuyou/flare");
    private static final Identifier T_CLOUD = AscensionRenderer.tex("cult/cloud");
    private static final Identifier T_FORM = AscensionRenderer.tex("cult/formation");
    private static final Identifier T_LINE = AscensionRenderer.tex("cult/line");
    private static final Identifier T_SPARK = AscensionRenderer.tex("cult/spark");

    private static final float[] JADE = {0.30f, 1.00f, 0.80f};
    private static final float[] CYAN = {0.60f, 1.00f, 1.00f};
    private static final float[] GREEN = {0.30f, 1.00f, 0.62f};
    private static final float[] GOLD = {1.00f, 0.80f, 0.32f};
    private static final float[] WHITE = {1.00f, 1.00f, 0.96f};
    private static final float[] STORM = {0.07f, 0.15f, 0.16f};
    private static final float[] TEAL = {0.18f, 0.80f, 0.74f};
    private static final float[] EMBER = {1.00f, 0.62f, 0.26f};

    private static final Vec3d UP = new Vec3d(0, 1, 0);

    private static final MeshRender.Lit SOUL_LIT = new MeshRender.Lit(0.92f, 1.35f, new float[]{0.40f, 1.0f, 0.92f});
    private static final Mesh SOUL = new Mesh();

    /** ข้อมูลต่อ run ที่คำนวณครั้งเดียว */
    private static final class Fx {
        final CultTree tree;

        Fx(long seed) {
            tree = new CultTree(seed);
        }
    }

    // ---- ข้อมูลเฟรมปัจจุบัน
    private static AscensionRenderer.Frame F;
    private static float TD;

    // ---- คิวภาพแสงแบบแผ่น
    private static final class Spr {
        Identifier tex;
        Vec3d c, r, u;
        float a, tr, tg, tb;
        boolean add;
    }

    private static final List<Spr> SPR = new ArrayList<>();

    // ---- คิวริบบิ้น (ใช้ภาพ "เส้นนุ่ม" ภาพเดียว): l0 r0 a0 l1 r1 a1 tint (17 ค่าต่อเส้น)
    private static final int SS = 17;
    private static double[] SB = new double[SS * 8192];
    private static int sbN = 0;

    private CultRenderer() {}

    // ------------------------------------------------------------------ ตัวช่วย

    private static double bt(double t, double a, double b) {
        return CultTimeline.between(t, a, b);
    }

    private static double hash(int a, int b) {
        long h = a * 374761393L + b * 668265263L + 0x9E3779B97F4A7C15L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        h ^= h >>> 16;
        return (h & 0xFFFFFFL) / (double) 0x1000000L;
    }

    private static Vec3d lerp(Vec3d a, Vec3d b, double k) {
        return a.add(b.subtract(a).multiply(k));
    }

    private static void spr(Identifier tex, Vec3d c, Vec3d right, Vec3d up, float a, float[] col, boolean add) {
        if (a <= 0.004f) return;
        Spr s = new Spr();
        s.tex = tex;
        s.c = c;
        s.r = right;
        s.u = up;
        s.a = Math.min(1f, a);
        s.tr = col[0];
        s.tg = col[1];
        s.tb = col[2];
        s.add = add;
        SPR.add(s);
    }

    /** หันเข้ากล้อง */
    private static void bb(Identifier tex, Vec3d c, double half, double roll, float a, float[] col, boolean add) {
        if (a <= 0.004f || half <= 0.005) return;
        double cs = Math.cos(roll), sn = Math.sin(roll);
        Vec3d right = F.camRight.multiply(cs).add(F.camUp.multiply(sn)).multiply(half);
        Vec3d up = F.camUp.multiply(cs).subtract(F.camRight.multiply(sn)).multiply(half);
        spr(tex, c, right, up, a, col, add);
    }

    /** วงแหวนนุ่มวางบนระนาบแนวนอน: r = รัศมีเส้นสว่าง (ภาพวงสว่างสุดที่ 80% ของขอบ) */
    private static void flatRing(Vec3d c, double r, double spin, float a, float[] col) {
        if (r <= 0.05 || a <= 0.004f) return;
        double h = r / 0.80;
        spr(T_RING, c, new Vec3d(Math.cos(spin) * h, 0, Math.sin(spin) * h), new Vec3d(-Math.sin(spin) * h, 0, Math.cos(spin) * h), a, col, true);
    }

    private static void strip(Vec3d l0, Vec3d r0, float a0, Vec3d l1, Vec3d r1, float a1, float[] col) {
        if (a0 <= 0.004f && a1 <= 0.004f) return;
        if ((sbN + 1) * SS > SB.length) SB = java.util.Arrays.copyOf(SB, SB.length * 2);
        int o = sbN * SS;
        SB[o] = l0.x;
        SB[o + 1] = l0.y;
        SB[o + 2] = l0.z;
        SB[o + 3] = r0.x;
        SB[o + 4] = r0.y;
        SB[o + 5] = r0.z;
        SB[o + 6] = a0;
        SB[o + 7] = l1.x;
        SB[o + 8] = l1.y;
        SB[o + 9] = l1.z;
        SB[o + 10] = r1.x;
        SB[o + 11] = r1.y;
        SB[o + 12] = r1.z;
        SB[o + 13] = a1;
        SB[o + 14] = col[0];
        SB[o + 15] = col[1];
        SB[o + 16] = col[2];
        sbN++;
    }

    /** ริบบิ้นเรียบหันเข้ากล้องตามเส้นทาง p (กว้าง w[i], ทึบ a[i]) */
    private static void ribbon(Vec3d[] p, double[] w, float[] a, float[] col) {
        int n = p.length;
        if (n < 2) return;
        Vec3d[] L = new Vec3d[n], R = new Vec3d[n];
        for (int i = 0; i < n; i++) {
            Vec3d tg = p[Math.min(n - 1, i + 1)].subtract(p[Math.max(0, i - 1)]);
            Vec3d side = tg.crossProduct(p[i].subtract(F.cam));
            double sl = side.length();
            side = sl < 1.0e-8 ? F.camRight : side.multiply(1.0 / sl);
            Vec3d half = side.multiply(w[i] * 0.5);
            L[i] = p[i].subtract(half);
            R[i] = p[i].add(half);
        }
        for (int i = 0; i + 1 < n; i++) strip(L[i], R[i], a[i], L[i + 1], R[i + 1], a[i + 1], col);
    }

    /** เสาแสงตั้งตรง: แถบตั้งหันเข้ากล้อง alpha ไล่จากโคน a0 ไปยอด a1 (หลายช่วงให้ไล่เฉดนุ่ม) */
    private static void pillar(Vec3d base, double height, double halfW, float a0, float a1, float[] col) {
        if (height <= 0.2 || halfW <= 0.01) return;
        Vec3d toCam = F.cam.subtract(base);
        Vec3d hor = new Vec3d(toCam.x, 0, toCam.z);
        Vec3d right = hor.lengthSquared() < 1.0e-8 ? F.camRight : UP.crossProduct(hor).normalize();
        right = right.multiply(halfW);
        int seg = 5;
        for (int i = 0; i < seg; i++) {
            double u0 = i / (double) seg, u1 = (i + 1) / (double) seg;
            // เฉดไม่เป็นเส้นตรง: เข้มช่วงล่างแล้วค่อย ๆ จาง
            float f0 = (float) (1.0 - Math.pow(u0, 0.75)), f1 = (float) (1.0 - Math.pow(u1, 0.75));
            float al0 = a1 + (a0 - a1) * f0, al1 = a1 + (a0 - a1) * f1;
            Vec3d b0 = base.add(0, height * u0, 0), b1 = base.add(0, height * u1, 0);
            strip(b0.subtract(right), b0.add(right), al0, b1.subtract(right), b1.add(right), al1, col);
        }
    }

    // ------------------------------------------------------------------ ทางเข้า

    public static void render(WorldRenderContext ctx) {
        if (CultState.RUNS.isEmpty()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return;
        TD = ctx.tickDelta();
        F = AscensionRenderer.makeFrame(ctx);
        SPR.clear();
        sbN = 0;
        SOUL.clear();
        SOUL.twoSided = true;
        SOUL.alpha = 1f;

        for (CultState.Run r : CultState.RUNS.values()) {
            float pres = CultState.presence(r, TD);
            if (pres <= 0.003f) continue;
            if (F.cam.distanceTo(r.pos) > 900.0) continue;
            if (r.fx == null) r.fx = new Fx(r.uuid.getLeastSignificantBits() ^ (r.uuid.getMostSignificantBits() * 31L));
            drawRun(r, pres, (Fx) r.fx);
        }

        AscensionRenderer.beginWorldState();
        // 1) เมฆพายุ (ผสมสีธรรมดา) 2) แสงบวกทั้งหมด 3) ริบบิ้น/สายฟ้า 4) ทารกวิญญาณ 5) ประกาย
        flushSprites(false);
        flushSprites(true);
        flushStrips();
        MeshRender.draw(F, SOUL, SOUL_LIT, 1f, true, 0.62f);
        RenderSystem.defaultBlendFunc();
        AscensionRenderer.endWorldState();
    }

    private static void flushSprites(boolean additive) {
        Map<Identifier, List<Spr>> by = new java.util.LinkedHashMap<>();
        for (Spr s : SPR) if (s.add == additive) by.computeIfAbsent(s.tex, k -> new ArrayList<>()).add(s);
        for (Map.Entry<Identifier, List<Spr>> en : by.entrySet()) {
            AscensionRenderer.Batch g = new AscensionRenderer.Batch(en.getKey(), additive, F);
            for (Spr s : en.getValue()) {
                g.tint(s.tr, s.tg, s.tb);
                g.quad(s.c, s.r, s.u, s.a);
            }
            g.end();
        }
    }

    private static void flushStrips() {
        if (sbN == 0) return;
        AscensionRenderer.Batch g = new AscensionRenderer.Batch(T_LINE, true, F);
        for (int i = 0; i < sbN; i++) {
            int o = i * SS;
            g.tint((float) SB[o + 14], (float) SB[o + 15], (float) SB[o + 16]);
            g.strip(new Vec3d(SB[o], SB[o + 1], SB[o + 2]), new Vec3d(SB[o + 3], SB[o + 4], SB[o + 5]), (float) SB[o + 6],
                    new Vec3d(SB[o + 7], SB[o + 8], SB[o + 9]), new Vec3d(SB[o + 10], SB[o + 11], SB[o + 12]), (float) SB[o + 13]);
        }
        g.end();
    }

    // ------------------------------------------------------------------ ฉากของหนึ่ง run

    private static void drawRun(CultState.Run r, float pres, Fx fx) {
        double t = r.ticks + TD;
        Vec3d c = r.pos;
        double skip = r.endAt >= 0 ? 1.0 - CultTimeline.smooth((t - r.endAt) / 24.0) : 1.0;
        formation(c, t, pres);
        inflow(c, t, pres);
        motes(c, t, pres);
        soul(r, c, t, (float) skip);
        awaken(c, t, pres);
        pillars(c, t, pres);
        tree(c, t, pres, fx.tree);
        clouds(c, t, pres);
    }

    // ------------------------------------------------------------------ 1) ค่ายกลใต้เท้า

    private static void formation(Vec3d c, double t, float pres) {
        double in = bt(t, 0, 40);
        float a = (float) (in * pres);
        if (a <= 0.004f) return;
        double surge = 1.0 + 1.1 * pulse(t, CultTimeline.AWAKEN, 30) + 0.5 * pulse(t, CultTimeline.ASCEND, 40);
        double R = 3.3 + 1.2 * bt(t, 30, 170) + 1.8 * bt(t, 170, 215);
        double spin = t * 0.011;
        Vec3d p = c.add(0, 0.045, 0);
        float breath = (float) (0.88 + 0.12 * Math.sin(t * 0.09));
        double h = R;
        spr(T_FORM, p, new Vec3d(Math.cos(spin) * h, 0, Math.sin(spin) * h), new Vec3d(-Math.sin(spin) * h, 0, Math.cos(spin) * h),
                (float) (0.80 * a * breath * surge), JADE, true);
        double s2 = -t * 0.019 + 0.8;
        double h2 = R * 0.60;
        spr(T_FORM, p.add(0, 0.015, 0), new Vec3d(Math.cos(s2) * h2, 0, Math.sin(s2) * h2), new Vec3d(-Math.sin(s2) * h2, 0, Math.cos(s2) * h2),
                (float) (0.55 * a * surge), GOLD, true);
        // แสงฟุ้งใต้ตัว
        bb(T_GLOW, c.add(0, 0.25, 0), R * 0.9, 0, (float) (0.30 * a * surge), JADE, true);
        // คลื่นกระเพื่อมไล่ออกจากตัวบนพื้นตามจังหวะรวมปราณ
        double gk = bt(t, 36, 80) * (1.0 - bt(t, CultTimeline.AWAKEN, CultTimeline.AWAKEN + 12));
        for (int i = 0; i < 7; i++) {
            double age = t - 40 - i * 26;
            if (age < 0 || age > 40) continue;
            double k = age / 40.0;
            flatRing(c.add(0, 0.06, 0), 1.6 + 14.0 * k, 0, (float) (Math.pow(1 - k, 1.6) * 0.55 * gk * pres), CYAN);
        }
    }

    private static double pulse(double t, double at, double len) {
        if (t < at || t > at + len) return 0;
        double k = (t - at) / len;
        return (1 - k) * (1 - k);
    }

    // ------------------------------------------------------------------ 2) สายปราณไหลวนเข้าตันเถียน

    private static void inflow(Vec3d c, double t, float pres) {
        double k = bt(t, 28, 90) * (1.0 - 0.88 * bt(t, CultTimeline.AWAKEN - 4, CultTimeline.AWAKEN + 16))
                + 0.55 * bt(t, CultTimeline.ASCEND, CultTimeline.ASCEND + 50) * (1.0 - bt(t, 380, 430));
        k *= pres;
        if (k <= 0.01) return;
        Vec3d target = c.add(0, 0.65 + 1.7 * bt(t, 60, 170), 0);
        int N = 38, SEG = 11;
        for (int i = 0; i < N; i++) {
            double P = 44 + 26 * hash(i, 1);
            double u = ((t + P * hash(i, 2)) % P) / P;          // 0 = ไกล, 1 = ถึงตัว
            double az = hash(i, 3) * 6.2832;
            double dir = hash(i, 4) < 0.5 ? 1.0 : -1.0;
            double h0 = 1.0 + 10.0 * hash(i, 5);
            double r0 = 8.0 + 20.0 * hash(i, 6);
            float[] col = i % 4 == 0 ? GOLD : (i % 3 == 0 ? CYAN : JADE);
            Vec3d[] p = new Vec3d[SEG];
            double[] w = new double[SEG];
            float[] al = new float[SEG];
            int cnt = 0;
            for (int j = 0; j < SEG; j++) {
                double uu = u - 0.20 * j / (SEG - 1.0);
                if (uu < 0) break;
                double s = 1.0 - uu;                                                // 1 ไกล -> 0 ใกล้
                double rad = 0.9 + r0 * Math.pow(Math.max(0, s), 1.25);
                double ang = az + dir * 3.4 * (1.0 - s);
                double y = target.y - c.y + (h0 - (target.y - c.y)) * Math.pow(Math.max(0, s), 1.1);
                p[cnt] = c.add(Math.cos(ang) * rad, y, Math.sin(ang) * rad);
                double fadeIn = CultTimeline.smooth(uu / 0.12), fadeOut = 1.0 - CultTimeline.smooth((uu - 0.86) / 0.14);
                al[cnt] = (float) (Math.pow(1.0 - j / (SEG - 1.0), 1.3) * fadeIn * fadeOut * 0.85 * k);
                w[cnt] = 0.20 * (1.0 - 0.8 * j / (SEG - 1.0)) + 0.03;
                cnt++;
            }
            if (cnt < 3) continue;
            ribbon(java.util.Arrays.copyOf(p, cnt), java.util.Arrays.copyOf(w, cnt), java.util.Arrays.copyOf(al, cnt), col);
            // หัวดาวหาง
            bb(T_FLARE, p[0], 0.26, 0, (float) (al[0] * 0.9), col, true);
        }
    }

    // ------------------------------------------------------------------ 3) ละอองแสงลอยขึ้น

    private static void motes(Vec3d c, double t, float pres) {
        double k = bt(t, 24, 80) * pres;
        if (k <= 0.01) return;
        double H = 9.0 + 34.0 * bt(t, CultTimeline.ASCEND, CultTimeline.ASCEND + 70);
        int N = 80;
        for (int i = 0; i < N; i++) {
            double per = 70 + 70 * hash(i, 11);
            double u = ((t + per * hash(i, 12)) % per) / per;
            double rad = 0.7 + 5.5 * hash(i, 13);
            double ang = hash(i, 14) * 6.2832 + t * 0.012 / Math.max(0.6, rad * 0.4);
            Vec3d p = c.add(Math.cos(ang) * rad, 0.2 + H * u * (0.4 + hash(i, 15)), Math.sin(ang) * rad);
            float al = (float) (Math.sin(Math.PI * u) * 0.75 * k);
            bb(T_FLARE, p, 0.07 + 0.12 * hash(i, 16), 0, al, i % 3 == 0 ? GOLD : JADE, true);
        }
    }

    // ------------------------------------------------------------------ 4) ทารกวิญญาณ

    private static Vec3d P(Vec3d o, Vec3d R, Vec3d Fw, double s, double a, double b, double c) {
        return o.add(R.multiply(a * s)).add(UP.multiply(b * s)).add(Fw.multiply(c * s));
    }

    private static void soul(CultState.Run r, Vec3d c, double t, float skip) {
        double born = bt(t, 56, 170);
        double back = bt(t, CultTimeline.FADE, CultTimeline.FADE + 42);
        double env = bt(t, 52, 96) * (1.0 - bt(t, CultTimeline.FADE + 26, CultTimeline.FADE + 58)) * skip;
        if (env <= 0.01) return;
        double yaw = Math.toRadians(r.yaw);
        Vec3d fw = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3d rt = new Vec3d(Math.cos(yaw), 0, Math.sin(yaw));
        double hold = 1.0 + 0.10 * pulse(t, CultTimeline.AWAKEN, 24) + 0.04 * Math.sin(t * 0.1);
        double s = (0.14 + 1.26 * born) * hold * (1.0 - 0.88 * back);
        double y = 0.62 + 1.78 * born + 0.07 * Math.sin(t * 0.09) - 1.55 * back;
        Vec3d o = c.add(0, y, 0);
        float a = (float) env;

        // เส้นแสงเชื่อมระหว่างศีรษะผู้บำเพ็ญกับทารกวิญญาณ
        double tether = bt(t, 60, 120) * (1.0 - bt(t, CultTimeline.FADE, CultTimeline.FADE + 30));
        if (tether > 0.01) {
            pillar(c.add(0, 1.25, 0), Math.max(0.1, y - 1.25), 0.16, (float) (0.55 * tether * a), (float) (0.30 * tether * a), CYAN);
        }

        // ---- ตัวทารกวิญญาณ (ผิวโปร่งแสงแบบเฟรสเนล: เมช GLOW ถูกวาดด้วย edgeBoost)
        float[] body = {1.0f, 0.93f, 0.72f}, rim = {0.55f, 1.0f, 0.95f}, core = {1f, 1f, 0.95f};
        SOUL.twoSided = true;
        SOUL.alpha = a;
        SOUL.sphere(P(o, rt, fw, s, 0, 0.66, 0.02), 0.175 * s, 10, body, 0.78f);            // ศีรษะ
        SOUL.sphere(P(o, rt, fw, s, 0, 0.84, 0.0), 0.06 * s, 6, core, 1f);                  // มวยผม
        SOUL.limb(P(o, rt, fw, s, 0, 0.52, 0), P(o, rt, fw, s, 0, 0.16, 0), 0.085 * s, 0.15 * s, body, 0.70f);  // ลำตัว
        SOUL.limb(P(o, rt, fw, s, 0, 0.16, 0), P(o, rt, fw, s, 0, 0.03, 0.02), 0.15 * s, 0.12 * s, body, 0.70f);
        for (int sd = -1; sd <= 1; sd += 2) {
            // ขาไขว้ขัดสมาธิ
            SOUL.limb(P(o, rt, fw, s, 0.10 * sd, 0.05, 0), P(o, rt, fw, s, 0.30 * sd, 0.06, 0.16), 0.075 * s, 0.06 * s, body, 0.70f);
            SOUL.limb(P(o, rt, fw, s, 0.30 * sd, 0.06, 0.16), P(o, rt, fw, s, -0.07 * sd, 0.04, 0.27), 0.06 * s, 0.05 * s, body, 0.70f);
            // แขนประสานมือตรงตันเถียน
            SOUL.limb(P(o, rt, fw, s, 0.16 * sd, 0.44, 0), P(o, rt, fw, s, 0.25 * sd, 0.25, 0.06), 0.05 * s, 0.045 * s, body, 0.70f);
            SOUL.limb(P(o, rt, fw, s, 0.25 * sd, 0.25, 0.06), P(o, rt, fw, s, 0.03 * sd, 0.12, 0.23), 0.045 * s, 0.04 * s, body, 0.70f);
        }
        SOUL.sphere(P(o, rt, fw, s, 0, 0.115, 0.24), 0.06 * s, 6, core, 1f);                // มือประสาน
        SOUL.sphere(P(o, rt, fw, s, 0, 0.30, 0.06), 0.07 * s, 8, core, 1f);                 // แก่นพลังกลางอก
        SOUL.alpha = a * 0.28f;
        SOUL.sphere(P(o, rt, fw, s, 0, 0.36, 0.05), 0.64 * s, 14, rim, 1f);                 // เปลือกออร่ารอบตัว (ขอบเรือง)
        SOUL.alpha = a;

        // ---- แสงประกอบ
        Vec3d chest = P(o, rt, fw, s, 0, 0.32, 0.05);
        Vec3d head = P(o, rt, fw, s, 0, 0.66, 0.02);
        bb(T_GLOW, chest, 1.9 * s, 0, 0.60f * a, GOLD, true);
        bb(T_GLOW, chest, 3.4 * s, 0, 0.22f * a, JADE, true);
        bb(T_RING, head, 0.95 * s, t * 0.01, 0.55f * a, GOLD, true);                          // รัศมีหลังศีรษะ
        bb(T_RING, head, 1.35 * s, -t * 0.014, 0.28f * a, JADE, true);
        double ek = bt(t, CultTimeline.AWAKEN, CultTimeline.AWAKEN + 8) * (1.0 - bt(t, CultTimeline.FADE, CultTimeline.FADE + 30));
        if (ek > 0.01) {
            // ลืมตา: ดวงตาสองจุดเรืองแสง + ลำแสงฉายรอบตัว
            for (int sd = -1; sd <= 1; sd += 2) {
                bb(T_FLARE, P(o, rt, fw, s, 0.07 * sd, 0.68, 0.17), 0.22 * s, 0, (float) (ek * a), WHITE, true);
            }
            double rays = ek * a;
            for (int k = 0; k < 12; k++) {
                double phi = t * 0.012 + k * (Math.PI * 2 / 12) + (hash(k, 77) - 0.5) * 0.5;
                double ln = s * 3.4 * (0.55 + 0.45 * hash(k, 78));
                double cs = Math.cos(phi), sn = Math.sin(phi);
                Vec3d dir = F.camRight.multiply(cs).add(F.camUp.multiply(sn));
                Vec3d perp = F.camRight.multiply(-sn).add(F.camUp.multiply(cs));
                spr(T_RAY, chest.add(dir.multiply(ln * 0.5)), perp.multiply(0.16 * s), dir.multiply(-ln * 0.5), (float) (0.55 * rays), GOLD, true);
            }
        }
    }

    // ------------------------------------------------------------------ 5) ตอนลืมตา: คลื่นกระแทก

    private static void awaken(Vec3d c, double t, float pres) {
        double tt = t - CultTimeline.AWAKEN;
        if (tt < 0 || tt > 56) return;
        Vec3d soul = c.add(0, 2.4, 0);
        for (int i = 0; i < 3; i++) {
            double age = tt - i * 5;
            if (age < 0 || age > 34) continue;
            double k = age / 34.0;
            float a = (float) (Math.pow(1 - k, 1.5) * 0.85 * pres);
            flatRing(soul, 2.0 + 46.0 * Math.pow(k, 0.8), 0, a, i == 0 ? WHITE : (i == 1 ? CYAN : GOLD));
            flatRing(c.add(0, 0.08, 0), 3.0 + 70.0 * Math.pow(k, 0.85), 0, a * 0.8f, i == 1 ? GOLD : CYAN);
        }
        double k = Math.min(1.0, tt / 22.0);
        bb(T_GLOW, soul, 4.0 + 26.0 * k, 0, (float) (Math.pow(1 - k, 2.0) * 0.9 * pres), WHITE, true);
    }

    // ------------------------------------------------------------------ 6) เสาแสงพุ่งทะลุฟ้า + เสาแสงไกลรอบขอบฟ้า

    private static void pillars(Vec3d c, double t, float pres) {
        Vec3d base = c.add(0, CultTree.BASE_Y, 0);
        double grow = CultTimeline.smoother(bt(t, CultTimeline.ASCEND, CultTimeline.ASCEND + 46));
        if (grow > 0.003) {
            double H = 720.0 * grow;
            float K = (float) (pres * (0.88 + 0.12 * Math.sin(t * 0.55)));
            pillar(base, H, 11.0, 0.14f * K, 0.03f * K, TEAL);
            pillar(base, H, 4.2, 0.34f * K, 0.10f * K, JADE);
            pillar(base, H, 1.5, 0.70f * K, 0.30f * K, CYAN);
            pillar(base, H, 0.55, 0.95f * K, 0.55f * K, WHITE);
            // เกลียวสายฟ้ารอบเสา
            for (int s = 0; s < 6; s++) {
                int n = 40;
                Vec3d[] p = new Vec3d[n];
                double[] w = new double[n];
                float[] al = new float[n];
                double hmax = Math.min(H, 170.0);
                for (int i = 0; i < n; i++) {
                    double u = i / (n - 1.0);
                    double ang = s * (Math.PI * 2 / 6) + u * 9.0 - t * 0.22;
                    double rad = 0.9 + 1.3 * Math.sin(u * 7.0 + s + t * 0.1) * 0.5 + 0.6 + 1.2 * u;
                    p[i] = base.add(Math.cos(ang) * rad, hmax * u, Math.sin(ang) * rad);
                    w[i] = 0.30 + 0.25 * (1.0 - u);
                    al[i] = (float) ((0.35 + 0.35 * Math.sin(t * 0.7 + i * 0.9 + s)) * (1.0 - 0.6 * u) * K);
                }
                ribbon(p, w, al, s % 2 == 0 ? CYAN : GREEN);
            }
            // วงแหวนไล่ขึ้นไปตามเสา
            for (int i = 0; i < 8; i++) {
                double age = ((t - CultTimeline.ASCEND) - i * 8.0);
                if (age < 0 || age > 52) continue;
                double k = age / 52.0;
                flatRing(base.add(0, Math.min(H, 7.0 * age), 0), 1.4 + 3.6 * k, age * 0.05, (float) ((1 - k) * 0.42 * K), i % 2 == 0 ? CYAN : GOLD);
            }
            // แสงฟุ้งที่โคน
            bb(T_GLOW, base, 9.0 + 2.0 * Math.sin(t * 0.2), 0, 0.55f * K, JADE, true);
            bb(T_FLARE, base.add(0, 1.0, 0), 7.0, t * 0.01, 0.50f * K, WHITE, true);
        }

        // เสาแสงเล็กไกล ๆ รอบขอบฟ้า (ตามภาพอ้างอิง)
        for (int i = 0; i < 6; i++) {
            double st = 250 + i * 9;
            double g = CultTimeline.smoother(bt(t, st, st + 46));
            if (g <= 0.01) continue;
            double az = i * (Math.PI * 2 / 6) + 0.35 + 0.25 * hash(i, 31);
            double rad = 135 + 55 * hash(i, 32);
            Vec3d b = c.add(Math.cos(az) * rad, -5.0, Math.sin(az) * rad);
            float K = (float) (g * pres * (0.8 + 0.2 * Math.sin(t * 0.3 + i * 1.7)));
            double H = (70 + 60 * hash(i, 33)) * g;
            pillar(b, H, 5.0, 0.16f * K, 0.02f * K, CYAN);
            pillar(b, H, 1.4, 0.55f * K, 0.08f * K, WHITE);
            bb(T_GLOW, b.add(0, 3, 0), 12, 0, 0.45f * K, CYAN, true);
        }
    }

    // ------------------------------------------------------------------ 7) ต้นไม้สายฟ้า

    private static final float[][] HUE = {{0.62f, 1.00f, 1.00f}, {0.30f, 1.00f, 0.62f}, {1.00f, 0.80f, 0.30f}};
    private static final double TREE_START = 204.0;
    private static final float[] LEVEL_A = {1.0f, 0.95f, 0.85f, 0.75f, 0.66f};

    private static void tree(Vec3d c, double t, float pres, CultTree tr) {
        if (t < TREE_START) return;
        double dis = bt(t, CultTimeline.FADE - 5, CultTimeline.TOTAL - 10);
        for (CultTree.Line l : tr.lines) {
            if (l.dissolve < dis) continue;
            drawLine(l, c, t, pres);
        }
        // ประกายทองรูปเสี้ยวลอยในทรงพุ่ม
        for (CultTree.Arc a : tr.arcs) {
            double st = 270 + 70 * hash((int) (a.phase * 100), 5);
            double k = bt(t, st, st + 40) * pres;
            if (k <= 0.01) continue;
            double flick = 0.55 + 0.45 * Math.sin(t * 0.35 + a.phase * 3.0);
            Vec3d p = c.add(a.x + Math.sin(t * a.drift + a.phase) * 3.0, a.y + Math.cos(t * a.drift * 1.3 + a.phase) * 2.0, a.z + Math.cos(t * a.drift + a.phase) * 3.0);
            bb(T_SPARK, p, a.size, a.phase + t * a.spin * 0.05, (float) (0.9 * k * flick), GOLD, true);
            bb(T_GLOW, p, a.size * 0.9, 0, (float) (0.22 * k * flick), GOLD, true);
        }
        // แสงฟุ้งกลางทรงพุ่ม
        double gk = bt(t, 290, 340) * pres;
        bb(T_GLOW, c.add(0, tr.crownY + 20, 0), 110, 0, (float) (0.22 * gk), JADE, true);
        bb(T_GLOW, c.add(0, tr.crownY + 6, 0), 46, 0, (float) (0.30 * gk), CYAN, true);
    }

    private static void drawLine(CultTree.Line l, Vec3d c, double t, float pres) {
        double f = Math.max(0.0, Math.min(1.0, (t - l.t0) / l.dur));
        if (f <= 0.0) return;
        double fe = 1.0 - (1.0 - f) * (1.0 - f);
        double V = fe * (l.n - 1);
        int last = (int) Math.floor(V);
        double frac = V - last;
        boolean partial = frac > 0.001 && last < l.n - 1;
        int cnt = last + 1 + (partial ? 1 : 0);
        if (cnt < 2) return;
        double seg = Math.sqrt(sq(l.x[1] - l.x[0]) + sq(l.y[1] - l.y[0]) + sq(l.z[1] - l.z[0]));
        double amp = seg * 0.07 + 0.06;
        Vec3d[] p = new Vec3d[cnt];
        double[] wc = new double[cnt], wh = new double[cnt];
        float[] ac = new float[cnt], ah = new float[cnt];
        for (int i = 0; i < cnt; i++) {
            int k0 = Math.min(i, l.n - 1);
            double x = l.x[k0], y = l.y[k0], z = l.z[k0];
            if (partial && i == last + 1) {
                x = l.x[last] + (l.x[last + 1] - l.x[last]) * frac;
                y = l.y[last] + (l.y[last + 1] - l.y[last]) * frac;
                z = l.z[last] + (l.z[last + 1] - l.z[last]) * frac;
            }
            if (i > 0) {
                // สั่นแบบประกายไฟฟ้า
                x += Math.sin(t * 0.41 + l.phase * 2.0 + i * 2.17) * amp;
                y += Math.sin(t * 0.37 + l.phase + i * 1.31) * amp * 0.6;
                z += Math.sin(t * 0.33 + l.phase * 3.0 + i * 1.9) * amp;
            }
            p[i] = c.add(x, y, z);
            double u2 = k0 / (double) (l.n - 1);
            double ptT = l.t0 + l.dur * u2;
            double age = Math.max(0.0, t - ptT);
            double head = Math.exp(-age / 8.0);
            double fl = 0.5 + 0.5 * Math.sin(t * 0.5 + l.phase + i * 1.37 + 5.0 * Math.sin(t * 0.11 + l.phase));
            double a = (0.48 + 0.52 * fl) * (1.0 + 1.7 * head) * LEVEL_A[l.level] * (1.0 - 0.5 * u2 * u2) * pres;
            double dist = p[i].distanceTo(F.cam);
            double w = Math.max(l.width * (1.0 - 0.5 * u2), dist * (l.level == 0 ? 0.0019 : 0.0012));
            wc[i] = w;
            wh[i] = Math.max(w * 4.4, dist * 0.0045);
            ac[i] = (float) Math.min(1.0, a);
            ah[i] = (float) Math.min(1.0, a * 0.22);
        }
        float[] hc = HUE[l.hue];
        float[] core = {hc[0] + (1f - hc[0]) * 0.58f, hc[1] + (1f - hc[1]) * 0.58f, hc[2] + (1f - hc[2]) * 0.58f};
        if (l.level <= 2) ribbon(p, wh, ah, hc);   // ฮาโลเฉพาะกิ่งใหญ่ (กิ่งเล็กหนาแน่นพอจะเรืองรวมกันเอง) ประหยัดจุดยอด
        ribbon(p, wc, ac, core);
        // หัวการเติบโต: แสงวาบที่ปลายที่กำลังยืด
        if (f < 0.999 && l.level <= 2) {
            bb(T_FLARE, p[cnt - 1], 0.8 + 0.5 * (2 - l.level) + p[cnt - 1].distanceTo(F.cam) * 0.004, 0, (float) (0.85 * pres), hc, true);
        }
    }

    private static double sq(double v) {
        return v * v;
    }

    // ------------------------------------------------------------------ 8) เมฆพายุ + เมฆทองขอบฟ้า

    private static void clouds(Vec3d c, double t, float pres) {
        double dark = bt(t, 70, 200) * pres;
        double warm = bt(t, 215, 300) * pres;
        double spin = t * 0.0016;
        if (dark > 0.02) {
            for (int i = 0; i < 28; i++) {
                double az = hash(i, 41) * 6.2832 + spin * (0.6 + hash(i, 42));
                double rad = 55 + 190 * hash(i, 43);
                double y = 85 + 150 * hash(i, 44);
                double size = 46 + 70 * hash(i, 45);
                Vec3d p = c.add(Math.cos(az) * rad, y, Math.sin(az) * rad);
                bb(T_CLOUD, p, size, hash(i, 46) * 6.28, (float) (0.50 * dark), STORM, false);
            }
        }
        if (warm > 0.02) {
            for (int i = 0; i < 20; i++) {
                double az = hash(i, 51) * 6.2832 + spin * 0.5;
                double rad = 175 + 90 * hash(i, 52);
                double y = 8 + 70 * hash(i, 53);
                double size = 38 + 60 * hash(i, 54);
                Vec3d p = c.add(Math.cos(az) * rad, y, Math.sin(az) * rad);
                bb(T_CLOUD, p, size, hash(i, 55) * 6.28, (float) (0.20 * warm * (0.7 + 0.3 * Math.sin(t * 0.05 + i))), EMBER, true);
            }
        }
    }
}
