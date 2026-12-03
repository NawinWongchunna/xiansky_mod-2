package dev.ascension.rings.client.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.ascension.rings.CultTimeline;
import dev.ascension.rings.client.cult.CultState;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.PlantBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * ภาพคัทซีน "บรรลุขั้นหยวนอิง" (ปุ่ม O) — วาดเองทั้งหมดด้วยแสง/ริบบิ้นนุ่ม ๆ ไม่มีบล็อกเหลี่ยม ไม่มีวงเวท
 *
 *   ด่าน 1  พลังธรรมชาติไหลเข้าตัว: สายปราณวิ่งจากต้นไม้/ใบไม้/หญ้าจริงรอบตัว (สุ่มจากบล็อกในโลก) เข้าตันเถียน
 *           คลื่นแสงวิ่งเข้าหาตัวไปตามผิวดิน → เสาออร่านุ่ม ๆ พุ่งขึ้นฟ้าสูงขึ้นเรื่อย ๆ
 *   ด่าน 2  ร่างลอย → ลูกแก้วเขียว(ไม้/ชีวิต) กับแดง(โลหิต) โคจรเร็วขึ้นเข้าหากัน → ชนกันหลอมเป็นหยวนอิง
 *           → ออร่าธรรมชาติระเบิด (เปลือกคลื่น + คลื่นบนผิวดิน + เศษใบไม้) เสากว้างขึ้นแล้วแตกเป็นต้นไม้สายฟ้าเต็มฟ้า
 *           → กล้องดิ่งลงหน้า → คลื่นชีวิตแผ่ไปตามพื้น → ร่างลงยืน ต้นไม้ออร่าสลาย
 *           → คลื่นกระบี่ฟาดขึ้นฟ้าชนชั้นเมฆ (ท้องฟ้าดาว/เมฆอยู่ใน {@link CultSky}) → แสงส่องผ่านรอยแยก
 *
 * ทุกอย่างคำนวณจากเวลาของ run (tick + partial tick) จึงตรงกับ server และเฟรมเรียบ ผู้เล่นคนอื่นที่อยู่ใกล้ก็เห็นเหมือนกัน
 */
public final class CultRenderer {
    private static final Identifier T_GLOW = AscensionRenderer.tex("wuyou/glow");
    private static final Identifier T_RING = AscensionRenderer.tex("wuyou/shock_ring");
    private static final Identifier T_RAY = AscensionRenderer.tex("wuyou/ray");
    private static final Identifier T_FLARE = AscensionRenderer.tex("wuyou/flare");
    private static final Identifier T_LINE = AscensionRenderer.tex("cult/line");
    private static final Identifier T_SPARK = AscensionRenderer.tex("cult/spark");

    private static final float[] JADE = {0.30f, 1.00f, 0.80f};
    private static final float[] CYAN = {0.60f, 1.00f, 1.00f};
    private static final float[] GREEN = {0.30f, 1.00f, 0.62f};
    private static final float[] LIME = {0.72f, 1.00f, 0.40f};
    private static final float[] GOLD = {1.00f, 0.80f, 0.32f};
    private static final float[] WHITE = {1.00f, 1.00f, 0.96f};
    private static final float[] TEAL = {0.18f, 0.80f, 0.74f};
    private static final float[] RED = {1.00f, 0.20f, 0.10f};
    private static final float[] EMBER = {1.00f, 0.52f, 0.22f};

    private static final Vec3d UP = new Vec3d(0, 1, 0);

    private static final MeshRender.Lit SOUL_LIT = new MeshRender.Lit(0.92f, 1.35f, new float[]{0.40f, 1.0f, 0.92f});
    private static final MeshRender.Lit ORB_G_LIT = new MeshRender.Lit(0.95f, 1.5f, new float[]{0.45f, 1.0f, 0.55f});
    private static final MeshRender.Lit ORB_R_LIT = new MeshRender.Lit(0.95f, 1.5f, new float[]{1.0f, 0.30f, 0.16f});
    private static final MeshRender.Lit SHELL_LIT = new MeshRender.Lit(0.30f, 2.2f, new float[]{0.55f, 1.0f, 0.55f});
    private static final Mesh SOUL = new Mesh();
    private static final Mesh ORB_G = new Mesh();
    private static final Mesh ORB_R = new Mesh();
    private static final Mesh SHELL = new Mesh();

    private static final double GH = 56.0;      // ครึ่งความกว้างตารางความสูงพื้น (บล็อก)
    private static final double GSTEP = 2.0;

    /** ข้อมูลต่อ run ที่คำนวณครั้งเดียว */
    private static final class Fx {
        final CultTree tree;
        final long seed;
        Vec3d[] src = new Vec3d[0];
        int[] srcType = new int[0];
        boolean srcReady = false;
        double[][] hgt;
        double ox, oz;
        boolean hReady = false;

        Fx(long seed) {
            this.seed = seed;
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

    private static double pulse(double t, double at, double len) {
        if (t < at || t > at + len) return 0;
        double k = (t - at) / len;
        return (1 - k) * (1 - k);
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

    // ------------------------------------------------------------------ พื้นดิน / แหล่งพลัง (อ่านจากโลกจริง)

    private static double topY(ClientWorld w, int x, int z, double fallback) {
        if (!w.isChunkLoaded(x >> 4, z >> 4)) return fallback;
        return w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    private static void ensureTerrain(Fx fx, Vec3d c) {
        if (fx.hReady) return;
        ClientWorld w = MinecraftClient.getInstance().world;
        if (w == null) return;
        fx.ox = Math.floor(c.x) - GH;
        fx.oz = Math.floor(c.z) - GH;
        int n = (int) (2 * GH / GSTEP) + 1;
        fx.hgt = new double[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                fx.hgt[i][j] = topY(w, (int) Math.floor(fx.ox + i * GSTEP), (int) Math.floor(fx.oz + j * GSTEP), c.y);
            }
        }
        fx.hReady = true;
    }

    /** ความสูงผิวดินที่ (x,z) — ประมาณแบบ bilinear จากตารางที่สุ่มไว้ (ให้วงแหวนไหลตามภูมิประเทศเนียน ๆ) */
    private static double groundY(Fx fx, double x, double z, double fallback) {
        if (!fx.hReady || fx.hgt == null) return fallback;
        int n = fx.hgt.length;
        double gx = (x - fx.ox) / GSTEP, gz = (z - fx.oz) / GSTEP;
        gx = Math.max(0.0, Math.min(n - 1.001, gx));
        gz = Math.max(0.0, Math.min(n - 1.001, gz));
        int i = (int) gx, j = (int) gz;
        double fxr = gx - i, fzr = gz - j;
        double a = fx.hgt[i][j], b = fx.hgt[i + 1][j], c = fx.hgt[i][j + 1], d = fx.hgt[i + 1][j + 1];
        return (a + (b - a) * fxr) + ((c + (d - c) * fxr) - (a + (b - a) * fxr)) * fzr;
    }

    private static void ensureSources(Fx fx, Vec3d c) {
        if (fx.srcReady) return;
        ClientWorld w = MinecraftClient.getInstance().world;
        if (w == null) return;
        fx.srcReady = true;
        Random rnd = new Random(fx.seed ^ 0x5DEECE66DL);
        List<Vec3d> pts = new ArrayList<>();
        List<Integer> types = new ArrayList<>();
        for (int tries = 0; tries < 900 && pts.size() < 90; tries++) {
            double ang = rnd.nextDouble() * Math.PI * 2, d = 3.0 + 24.0 * Math.sqrt(rnd.nextDouble());
            int x = (int) Math.floor(c.x + Math.cos(ang) * d), z = (int) Math.floor(c.z + Math.sin(ang) * d);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            int top = w.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z);
            BlockState below = w.getBlockState(new BlockPos(x, top - 1, z));
            if (below.getBlock() instanceof LeavesBlock) {
                pts.add(new Vec3d(x + 0.5, top - 0.2, z + 0.5));
                types.add(0);
            } else {
                BlockState at = w.getBlockState(new BlockPos(x, top, z));
                if (at.getBlock() instanceof PlantBlock) {
                    pts.add(new Vec3d(x + 0.5, top + 0.3, z + 0.5));
                    types.add(1);
                }
            }
        }
        // ไม่มีพืชใกล้ ๆ (ทะเลทราย/มหาสมุทร/ถ้ำ): ดึงพลังจากผืนดินเอง
        if (pts.size() < 24) {
            for (int i = 0; i < 40; i++) {
                double ang = rnd.nextDouble() * Math.PI * 2, d = 4.0 + 18.0 * rnd.nextDouble();
                double x = c.x + Math.cos(ang) * d, z = c.z + Math.sin(ang) * d;
                pts.add(new Vec3d(x, topY(w, (int) Math.floor(x), (int) Math.floor(z), c.y) + 0.1, z));
                types.add(2);
            }
        }
        fx.src = pts.toArray(new Vec3d[0]);
        fx.srcType = new int[types.size()];
        for (int i = 0; i < fx.srcType.length; i++) fx.srcType[i] = types.get(i);
    }

    /** วงแหวนไหลตามผิวดิน (แถบนุ่มวางตามความสูงภูมิประเทศ) */
    private static void groundRing(Fx fx, Vec3d c, double r, double halfW, float a, float[] col) {
        if (r <= 0.3 || a <= 0.004f || !fx.hReady) return;
        int n = (int) Math.max(28, Math.min(130, r * 3.4));
        Vec3d pl = null, pr = null;
        for (int i = 0; i <= n; i++) {
            double ang = i * (Math.PI * 2 / n);
            double cs = Math.cos(ang), sn = Math.sin(ang);
            double xi = c.x + cs * (r - halfW), zi = c.z + sn * (r - halfW);
            double xo = c.x + cs * (r + halfW), zo = c.z + sn * (r + halfW);
            Vec3d l = new Vec3d(xi, groundY(fx, xi, zi, c.y) + 0.16, zi);
            Vec3d rr = new Vec3d(xo, groundY(fx, xo, zo, c.y) + 0.16, zo);
            if (pl != null) strip(pl, pr, a, l, rr, a, col);
            pl = l;
            pr = rr;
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
        for (Mesh m : new Mesh[]{SOUL, ORB_G, ORB_R, SHELL}) {
            m.clear();
            m.twoSided = true;
            m.alpha = 1f;
        }

        AscensionRenderer.beginWorldState();
        CultSky.render(F, TD);            // ดาว/ทางช้างเผือก/ชั้นเมฆ — วาดก่อน เอฟเฟกต์แสงทับทีหลัง

        for (CultState.Run r : CultState.RUNS.values()) {
            float pres = CultState.presence(r, TD);
            if (pres <= 0.003f) continue;
            if (F.cam.distanceTo(r.pos) > 900.0) continue;
            if (r.fx == null) r.fx = new Fx(r.uuid.getLeastSignificantBits() ^ (r.uuid.getMostSignificantBits() * 31L));
            drawRun(r, pres, (Fx) r.fx);
        }

        flushSprites(false);
        flushSprites(true);
        flushStrips();
        MeshRender.draw(F, SHELL, SHELL_LIT, 1f, true, 0.9f);
        MeshRender.draw(F, ORB_G, ORB_G_LIT, 1f, true, 0.7f);
        MeshRender.draw(F, ORB_R, ORB_R_LIT, 1f, true, 0.7f);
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
        double t = r.t(TD);
        double u = r.u(TD);                         // -1 = ด่าน 1
        Vec3d c = r.pos;
        double yaw = Math.toRadians(r.yaw);
        Vec3d fw = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3d rt = new Vec3d(Math.cos(yaw), 0, Math.sin(yaw));
        double rise = CultState.rise(r.uuid, TD);
        Vec3d body = c.add(0, rise, 0);
        double skip = r.endAt >= 0 ? 1.0 - CultTimeline.smooth((t - r.endAt) / 24.0) : 1.0;

        ensureTerrain(fx, c);
        ensureSources(fx, c);

        gatherStreams(fx, body, t, u, pres);
        groundWaves(fx, c, t, u, pres);
        bodyGlow(body, t, u, pres);
        column(body, t, u, pres);
        if (u >= 0) {
            orbs(body, fw, rt, u, pres);
            soul(r, body, fw, rt, u, (float) skip);
            burst(fx, c, body, r, u, pres);
            distantPillars(c, u, pres);
            tree(c, u, pres, fx.tree);
            growthWave(fx, c, r, u, pres);
            slash(c, fw, rt, u, pres);
        }
    }

    // ------------------------------------------------------------------ ด่าน 1: พลังธรรมชาติไหลเข้าตัว

    private static void gatherStreams(Fx fx, Vec3d body, double t, double u, float pres) {
        double k = CultTimeline.smooth(t / 70.0) * pres;
        if (u >= 0) k *= 1.0 - bt(u, CultTimeline.FUSE - 14, CultTimeline.FUSE + 6);
        if (k <= 0.01 || fx.src.length == 0) return;
        Vec3d T0 = body.add(0, 0.95, 0);
        int active = (int) Math.ceil(fx.src.length * CultTimeline.smooth(t / 260.0));
        int SEG = 12;
        for (int i = 0; i < active && i < fx.src.length; i++) {
            Vec3d S = fx.src[i];
            int type = fx.srcType[i];
            double P = 44 + 40 * hash(i, 21);
            double head = ((t + P * hash(i, 22)) % P) / P;           // 0 = ที่ต้นทาง, 1 = ถึงตัว
            Vec3d d = T0.subtract(S);
            double Lh = Math.sqrt(d.x * d.x + d.z * d.z) + 0.001;
            Vec3d perp = new Vec3d(-d.z / Lh, 0, d.x / Lh);
            double sgn = hash(i, 23) < 0.5 ? 1.0 : -1.0;
            double swirl = 0.26 * Lh * sgn, arc = 0.16 * Lh + 1.2;
            float[] col = type == 0 ? GREEN : (type == 1 ? LIME : GOLD);
            Vec3d[] p = new Vec3d[SEG];
            double[] w = new double[SEG];
            float[] al = new float[SEG];
            int cnt = 0;
            for (int j = 0; j < SEG; j++) {
                double s = head - 0.26 * j / (SEG - 1.0);
                if (s < 0) break;
                double e = Math.pow(s, 1.35);
                double bulge = Math.sin(Math.PI * e);
                Vec3d pt = S.add(d.multiply(e)).add(perp.multiply(swirl * bulge)).add(0, arc * bulge, 0);
                p[cnt] = pt;
                double fadeIn = CultTimeline.smooth(s / 0.10), fadeOut = 1.0 - CultTimeline.smooth((s - 0.90) / 0.10);
                al[cnt] = (float) (Math.pow(1.0 - j / (SEG - 1.0), 1.3) * fadeIn * fadeOut * 0.80 * k);
                w[cnt] = 0.17 * (1.0 - 0.75 * j / (SEG - 1.0)) + 0.03;
                cnt++;
            }
            if (cnt < 3) continue;
            ribbon(java.util.Arrays.copyOf(p, cnt), java.util.Arrays.copyOf(w, cnt), java.util.Arrays.copyOf(al, cnt), col);
            bb(T_FLARE, p[0], 0.22, 0, al[0] * 0.8f, col, true);
        }
    }

    /** คลื่นแสงบางวิ่งเข้าหาตัวไปตามผิวดิน */
    private static void groundWaves(Fx fx, Vec3d c, double t, double u, float pres) {
        double k = CultTimeline.smooth((t - 20.0) / 80.0) * pres;
        if (u >= 0) k *= 1.0 - bt(u, CultTimeline.FUSE - 20, CultTimeline.FUSE);
        if (k <= 0.01) return;
        for (int j = 0; j < 4; j++) {
            double s = ((t + j * 15.0) % 60.0) / 60.0;
            double r = 1.6 + 19.0 * (1.0 - Math.pow(s, 0.9));
            float a = (float) (Math.sin(Math.PI * s) * 0.42 * k);
            groundRing(fx, c, r, 0.55, a, j % 2 == 0 ? GREEN : JADE);
        }
    }

    private static void bodyGlow(Vec3d body, double t, double u, float pres) {
        double k = CultTimeline.smooth(t / 90.0) * pres;
        if (u >= 0) k *= 1.0 - bt(u, CultTimeline.STAND + 10, CultTimeline.STAND + 40);
        if (k <= 0.01) return;
        double g = 0.20 + 0.25 * CultTimeline.smooth(t / 500.0);
        bb(T_GLOW, body.add(0, 0.95, 0), 1.7 + 0.2 * Math.sin(t * 0.09), 0, (float) (g * k), JADE, true);
        if (u >= CultTimeline.DIVE) {
            // แสงหลังศีรษะตอนกล้องจับหน้า (เหมือนไฟแบ็กไลต์)
            double hk = bt(u, CultTimeline.DIVE, CultTimeline.FACE) * (1.0 - bt(u, CultTimeline.STAND, CultTimeline.STAND + 30));
            bb(T_GLOW, body.add(0, 1.0, 0), 1.5, 0, (float) (0.28 * hk * pres), CYAN, true);
        }
    }

    // ------------------------------------------------------------------ เสาออร่าพุ่งขึ้นฟ้า

    private static void column(Vec3d body, double t, double u, float pres) {
        double g1 = CultTimeline.smoother((t - 140.0) / 180.0);
        if (g1 <= 0.003) return;
        double amp = 0.26 + 0.28 * bt(t, 300, 900);
        double wid = 0.30;
        if (u >= 0) {
            amp += 0.30 * bt(u, 40, CultTimeline.FUSE);
            double burst = CultTimeline.smoother((u - CultTimeline.BURST) / 20.0);
            amp += (1.0 - Math.min(1.0, amp)) * burst;
            wid = 0.30 + 0.70 * burst;
            double fade = 1.0 - bt(u, CultTimeline.TREE_DISSOLVE, CultTimeline.TREE_GONE);
            amp *= fade;
            wid = 0.30 + (wid - 0.30) * fade;
        }
        if (amp <= 0.01) return;
        Vec3d base = body.add(0, 1.3, 0);
        double H = 720.0 * g1;
        float K = (float) (pres * amp * (0.9 + 0.1 * Math.sin(t * 0.55)));
        pillar(base, H, 11.0 * wid, 0.14f * K, 0.03f * K, TEAL);
        pillar(base, H, 4.2 * wid, 0.34f * K, 0.10f * K, JADE);
        pillar(base, H, 1.5 * wid, 0.70f * K, 0.30f * K, CYAN);
        pillar(base, H, 0.55 * wid, 0.95f * K, 0.55f * K, WHITE);
        // เกลียวสายฟ้ารอบเสา
        double hmax = Math.min(H, 170.0);
        for (int s = 0; s < 6; s++) {
            int n = 40;
            Vec3d[] p = new Vec3d[n];
            double[] w = new double[n];
            float[] al = new float[n];
            for (int i = 0; i < n; i++) {
                double v = i / (n - 1.0);
                double ang = s * (Math.PI * 2 / 6) + v * 9.0 - t * 0.22;
                double rad = (0.9 + 1.3 * Math.sin(v * 7.0 + s + t * 0.1) * 0.5 + 0.6 + 1.2 * v) * (0.4 + 0.6 * wid);
                p[i] = base.add(Math.cos(ang) * rad, hmax * v, Math.sin(ang) * rad);
                w[i] = (0.30 + 0.25 * (1.0 - v)) * (0.5 + 0.5 * wid);
                al[i] = (float) ((0.35 + 0.35 * Math.sin(t * 0.7 + i * 0.9 + s)) * (1.0 - 0.6 * v) * K);
            }
            ribbon(p, w, al, s % 2 == 0 ? CYAN : GREEN);
        }
        // วงแหวนนุ่มไล่ขึ้นไปตามเสา (วงแนวนอนจริง: คลื่นแรงดันไล่ขึ้นฟ้า)
        for (int i = 0; i < 8; i++) {
            double age = ((t * 1.0) % 64.0) - i * 8.0;
            if (age < 0 || age > 52) continue;
            double k = age / 52.0;
            flatRing(base.add(0, Math.min(H, 7.0 * age), 0), (1.4 + 3.6 * k) * (0.5 + 0.5 * wid), age * 0.05,
                    (float) ((1 - k) * 0.40 * K), i % 2 == 0 ? CYAN : GOLD);
        }
        bb(T_GLOW, base, (4.0 + 5.0 * wid) + 1.5 * Math.sin(t * 0.2), 0, 0.50f * K, JADE, true);
        bb(T_FLARE, base.add(0, 0.8, 0), 3.0 + 4.0 * wid, t * 0.01, 0.42f * K, WHITE, true);
    }

    /** เสาแสงเล็กไกล ๆ รอบขอบฟ้า (ตามภาพอ้างอิง) — โผล่ตอนต้นไม้ออร่าเต็มฟ้า */
    private static void distantPillars(Vec3d c, double u, float pres) {
        for (int i = 0; i < 6; i++) {
            double st = 250 + i * 9;
            double g = CultTimeline.smoother(bt(u, st, st + 46)) * (1.0 - bt(u, CultTimeline.TREE_DISSOLVE, CultTimeline.TREE_GONE));
            if (g <= 0.01) continue;
            double az = i * (Math.PI * 2 / 6) + 0.35 + 0.25 * hash(i, 31);
            double rad = 135 + 55 * hash(i, 32);
            Vec3d b = c.add(Math.cos(az) * rad, -5.0, Math.sin(az) * rad);
            float K = (float) (g * pres * (0.8 + 0.2 * Math.sin(u * 0.3 + i * 1.7)));
            double H = (70 + 60 * hash(i, 33)) * g;
            pillar(b, H, 5.0, 0.16f * K, 0.02f * K, CYAN);
            pillar(b, H, 1.4, 0.55f * K, 0.08f * K, WHITE);
            bb(T_GLOW, b.add(0, 3, 0), 12, 0, 0.45f * K, CYAN, true);
        }
    }

    // ------------------------------------------------------------------ ด่าน 2: ลูกแก้วเขียว-แดงโคจรเข้าประสาน

    private static Vec3d orbPos(Vec3d E, Vec3d fw, Vec3d rt, double u, int which) {
        double x = Math.max(0.0, Math.min(1.0, (u - CultTimeline.ORB_IN) / (double) (CultTimeline.FUSE - CultTimeline.ORB_IN)));
        double rev = x + 5.0 * x * x * x;
        double th = Math.PI * 2 * rev + which * Math.PI;
        double R = 3.4 * Math.pow(1.0 - x, 1.6) + 0.10;
        double psi = 1.3 * x;
        double tau = 0.85 + 0.25 * x;
        Vec3d A = rt.multiply(Math.cos(psi)).add(fw.multiply(Math.sin(psi)));
        Vec3d Bh = fw.multiply(Math.cos(psi)).subtract(rt.multiply(Math.sin(psi)));
        Vec3d B = UP.multiply(Math.cos(tau)).add(Bh.multiply(Math.sin(tau)));
        return E.add(A.multiply(R * Math.cos(th))).add(B.multiply(R * Math.sin(th)));
    }

    private static void orbs(Vec3d body, Vec3d fw, Vec3d rt, double u, float pres) {
        if (u < CultTimeline.ORB_IN - 2 || u > CultTimeline.FUSE + 40) return;
        Vec3d E = body.add(0, 1.05, 0).add(fw.multiply(0.5));
        double x = Math.max(0.0, Math.min(1.0, (u - CultTimeline.ORB_IN) / (double) (CultTimeline.FUSE - CultTimeline.ORB_IN)));
        double env = bt(u, CultTimeline.ORB_IN - 2, CultTimeline.ORB_IN + 12) * (1.0 - bt(u, CultTimeline.FUSE - 2, CultTimeline.FUSE + 2)) * pres;
        if (env > 0.01) {
            double size = 0.20 + 0.10 * x;
            for (int w = 0; w < 2; w++) {
                float[] col = w == 0 ? GREEN : RED;
                float[] rim = w == 0 ? new float[]{0.55f, 1.0f, 0.62f} : new float[]{1.0f, 0.50f, 0.28f};
                Mesh m = w == 0 ? ORB_G : ORB_R;
                Vec3d p = orbPos(E, fw, rt, u, w);
                m.alpha = (float) env;
                m.sphere(p, size, 12, rim, 1f);
                m.alpha = (float) (env * 0.30);
                m.sphere(p, size * 1.9, 12, col, 1f);
                m.alpha = 1f;
                bb(T_GLOW, p, 1.5 + 0.9 * x, 0, (float) (0.62 * env), col, true);
                bb(T_FLARE, p, 0.7 + 0.5 * x, u * 0.05, (float) (0.8 * env), WHITE, true);
                // ทางเดินของลูกแก้ว: หางนุ่มตามวงโคจรที่ผ่านมา
                int SEG = 16;
                Vec3d[] tp = new Vec3d[SEG];
                double[] tw = new double[SEG];
                float[] ta = new float[SEG];
                for (int j = 0; j < SEG; j++) {
                    tp[j] = orbPos(E, fw, rt, u - j * 1.15, w);
                    double f = 1.0 - j / (SEG - 1.0);
                    tw[j] = (0.12 + 0.34 * x) * (0.25 + 0.75 * f);
                    ta[j] = (float) (Math.pow(f, 1.4) * 0.85 * env);
                }
                ribbon(tp, tw, ta, col);
            }
            // สายฟ้ากระโดดระหว่างลูกแก้วสองลูกเมื่อใกล้ชนกัน
            double near = bt(x, 0.55, 1.0);
            if (near > 0.02) {
                Vec3d a = orbPos(E, fw, rt, u, 0), b = orbPos(E, fw, rt, u, 1);
                int n = 9;
                Vec3d[] p = new Vec3d[n];
                double[] w = new double[n];
                float[] al = new float[n];
                int seed = (int) (u * 2.5);
                double len = a.distanceTo(b);
                for (int i = 0; i < n; i++) {
                    double s = i / (n - 1.0), env2 = Math.sin(Math.PI * s);
                    p[i] = lerp(a, b, s).add((hash(i, seed) - 0.5) * 0.45 * len * env2, (hash(i, seed + 7) - 0.5) * 0.45 * len * env2,
                            (hash(i, seed + 13) - 0.5) * 0.45 * len * env2);
                    w[i] = 0.10 + 0.08 * env2;
                    al[i] = (float) (0.8 * near * env * (0.5 + 0.5 * env2));
                }
                ribbon(p, w, al, WHITE);
            }
        }
        // หลอมรวม: วาบแสงตรงจุดชน + คลื่นกระแทกวงกลมออกจากจุดนั้น
        double a = u - CultTimeline.FUSE;
        if (a >= 0 && a < 40) {
            double k = Math.min(1.0, a / 24.0);
            bb(T_GLOW, E, 2.0 + 16.0 * k, 0, (float) (Math.pow(1.0 - k, 2.0) * 0.95 * pres), WHITE, true);
            bb(T_GLOW, E, 1.2 + 7.0 * k, 0, (float) (Math.pow(1.0 - k, 1.6) * 0.8 * pres), GOLD, true);
            bb(T_FLARE, E, 1.0 + 9.0 * k, u * 0.04, (float) (Math.pow(1.0 - k, 1.6) * 0.9 * pres), WHITE, true);
            for (int i = 0; i < 2; i++) {
                double age = a - i * 5;
                if (age < 0 || age > 30) continue;
                double kk = age / 30.0;
                flatRing(E, 0.8 + 15.0 * Math.pow(kk, 0.8), 0, (float) (Math.pow(1 - kk, 1.5) * 0.7 * pres), i == 0 ? WHITE : (i == 1 ? GREEN : RED));
            }
        }
    }

    // ------------------------------------------------------------------ หยวนอิง

    private static Vec3d P(Vec3d o, Vec3d R, Vec3d Fw, double s, double a, double b, double c) {
        return o.add(R.multiply(a * s)).add(UP.multiply(b * s)).add(Fw.multiply(c * s));
    }

    private static void soul(CultState.Run r, Vec3d body, Vec3d fw, Vec3d rt, double u, float skip) {
        double born = bt(u, CultTimeline.FUSE, CultTimeline.BURST);
        double back = bt(u, CultTimeline.STAND - 10, CultTimeline.STAND + 26);
        double env = bt(u, CultTimeline.FUSE, CultTimeline.FUSE + 14) * (1.0 - bt(u, CultTimeline.STAND + 14, CultTimeline.STAND + 42)) * skip;
        if (env <= 0.01) return;
        double hold = 1.0 + 0.10 * pulse(u, CultTimeline.BURST, 24) + 0.04 * Math.sin(u * 0.1);
        double s = (0.14 + 1.26 * born) * hold * (1.0 - 0.88 * back);
        // เกิดที่จุดชนหน้าท้อง แล้วลอยขึ้นไปนั่งเหนือศีรษะ; ตอนจบหลอมกลับเข้าตัว
        double y = 0.85 + (2.30 - 0.85) * born + 0.07 * Math.sin(u * 0.09) - 1.45 * back;
        Vec3d o = body.add(0, y, 0).add(fw.multiply(0.5 * (1.0 - born) * (1.0 - back)));
        float a = (float) env;

        // เส้นแสงเชื่อมระหว่างศีรษะผู้บำเพ็ญกับทารกวิญญาณ
        double tether = bt(u, CultTimeline.FUSE + 6, CultTimeline.BURST) * (1.0 - bt(u, CultTimeline.STAND - 10, CultTimeline.STAND + 10));
        if (tether > 0.01) {
            Vec3d top = body.add(0, 1.25, 0);
            pillar(top, Math.max(0.1, o.y - top.y), 0.16, (float) (0.55 * tether * a), (float) (0.30 * tether * a), CYAN);
        }

        // ---- ตัวทารกวิญญาณ (ผิวโปร่งแสงแบบเฟรสเนล: เมช GLOW ถูกวาดด้วย edgeBoost)
        float[] bodyC = {1.0f, 0.93f, 0.72f}, rim = {0.55f, 1.0f, 0.95f}, core = {1f, 1f, 0.95f};
        SOUL.twoSided = true;
        SOUL.alpha = a;
        SOUL.sphere(P(o, rt, fw, s, 0, 0.66, 0.02), 0.175 * s, 10, bodyC, 0.78f);            // ศีรษะ
        SOUL.sphere(P(o, rt, fw, s, 0, 0.84, 0.0), 0.06 * s, 6, core, 1f);                  // มวยผม
        SOUL.limb(P(o, rt, fw, s, 0, 0.52, 0), P(o, rt, fw, s, 0, 0.16, 0), 0.085 * s, 0.15 * s, bodyC, 0.70f);  // ลำตัว
        SOUL.limb(P(o, rt, fw, s, 0, 0.16, 0), P(o, rt, fw, s, 0, 0.03, 0.02), 0.15 * s, 0.12 * s, bodyC, 0.70f);
        for (int sd = -1; sd <= 1; sd += 2) {
            // ขาไขว้ขัดสมาธิ
            SOUL.limb(P(o, rt, fw, s, 0.10 * sd, 0.05, 0), P(o, rt, fw, s, 0.30 * sd, 0.06, 0.16), 0.075 * s, 0.06 * s, bodyC, 0.70f);
            SOUL.limb(P(o, rt, fw, s, 0.30 * sd, 0.06, 0.16), P(o, rt, fw, s, -0.07 * sd, 0.04, 0.27), 0.06 * s, 0.05 * s, bodyC, 0.70f);
            // แขนประสานมือตรงตันเถียน
            SOUL.limb(P(o, rt, fw, s, 0.16 * sd, 0.44, 0), P(o, rt, fw, s, 0.25 * sd, 0.25, 0.06), 0.05 * s, 0.045 * s, bodyC, 0.70f);
            SOUL.limb(P(o, rt, fw, s, 0.25 * sd, 0.25, 0.06), P(o, rt, fw, s, 0.03 * sd, 0.12, 0.23), 0.045 * s, 0.04 * s, bodyC, 0.70f);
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
        bb(T_RING, head, 0.95 * s, u * 0.01, 0.55f * a, GOLD, true);                          // รัศมีหลังศีรษะ
        bb(T_RING, head, 1.35 * s, -u * 0.014, 0.28f * a, JADE, true);
        double ek = bt(u, CultTimeline.BURST, CultTimeline.BURST + 8) * (1.0 - bt(u, CultTimeline.STAND, CultTimeline.STAND + 30));
        if (ek > 0.01) {
            // ลืมตา: ดวงตาสองจุดเรืองแสง + ลำแสงฉายรอบตัว
            for (int sd = -1; sd <= 1; sd += 2) {
                bb(T_FLARE, P(o, rt, fw, s, 0.07 * sd, 0.68, 0.17), 0.22 * s, 0, (float) (ek * a), WHITE, true);
            }
            double rays = ek * a;
            for (int k = 0; k < 12; k++) {
                double phi = u * 0.012 + k * (Math.PI * 2 / 12) + (hash(k, 77) - 0.5) * 0.5;
                double ln = s * 3.4 * (0.55 + 0.45 * hash(k, 78));
                double cs = Math.cos(phi), sn = Math.sin(phi);
                Vec3d dir = F.camRight.multiply(cs).add(F.camUp.multiply(sn));
                Vec3d perp = F.camRight.multiply(-sn).add(F.camUp.multiply(cs));
                spr(T_RAY, chest.add(dir.multiply(ln * 0.5)), perp.multiply(0.16 * s), dir.multiply(-ln * 0.5), (float) (0.55 * rays), GOLD, true);
            }
        }
    }

    // ------------------------------------------------------------------ ออร่าธรรมชาติระเบิด

    private static void burst(Fx fx, Vec3d c, Vec3d body, CultState.Run r, double u, float pres) {
        double a = u - CultTimeline.BURST;
        if (a < 0 || a > 90) return;
        double blast = r.blastR > 0f ? r.blastR : 18.0;
        Vec3d mid = body.add(0, 1.3, 0);

        // เปลือกคลื่นพลังชีวิตขยายออกเป็นทรงกลมโปร่ง (ขอบเรือง)
        double k = Math.min(1.0, a / 22.0);
        double shellA = Math.pow(Math.max(0.0, 1.0 - a / 34.0), 1.5) * 0.55 * pres;
        if (shellA > 0.01) {
            double rad = 1.5 + blast * CultTimeline.smooth(k);
            SHELL.alpha = (float) shellA;
            SHELL.sphere(mid, rad, 20, new float[]{0.45f, 1.0f, 0.5f}, 1f);
            SHELL.alpha = (float) (shellA * 0.6);
            SHELL.sphere(mid, rad * 0.86, 18, new float[]{1.0f, 0.9f, 0.45f}, 1f);
            SHELL.alpha = 1f;
        }
        // วงคลื่นแนวนอนจากตัวผู้บำเพ็ญ
        for (int i = 0; i < 3; i++) {
            double age = a - i * 5;
            if (age < 0 || age > 36) continue;
            double kk = age / 36.0;
            float al = (float) (Math.pow(1 - kk, 1.5) * 0.85 * pres);
            flatRing(mid, 2.0 + (blast * 2.2) * Math.pow(kk, 0.8), 0, al, i == 0 ? WHITE : (i == 1 ? LIME : GOLD));
        }
        // คลื่นบนผิวดินที่ไหลตามภูมิประเทศ (แนวเดียวกับที่คนถูกผลัก)
        for (int i = 0; i < 3; i++) {
            double age = a - i * 4;
            if (age < 0 || age > 40) continue;
            double kk = age / 40.0;
            double rr = 1.5 + blast * 1.35 * Math.pow(kk, 0.78);
            float al = (float) (Math.pow(1 - kk, 1.3) * 0.75 * pres);
            groundRing(fx, c, rr, 0.9 + 1.4 * kk, al, i == 1 ? GOLD : GREEN);
        }
        // แสงวาบ
        double fk = Math.min(1.0, a / 22.0);
        bb(T_GLOW, mid, 4.0 + 26.0 * fk, 0, (float) (Math.pow(1 - fk, 2.0) * 0.9 * pres), WHITE, true);
        bb(T_FLARE, mid, 3.0 + 12.0 * fk, 0, (float) (Math.pow(1 - fk, 2.0) * 0.8 * pres), LIME, true);

        // เศษใบไม้/ประกายพลังชีวิตพุ่งออกรอบตัว
        for (int i = 0; i < 72; i++) {
            double az = hash(i, 91) * Math.PI * 2, el = (hash(i, 92) - 0.35) * 1.1;
            Vec3d dir = new Vec3d(Math.cos(az) * Math.cos(el), Math.sin(el), Math.sin(az) * Math.cos(el));
            double sp = 0.4 + 0.9 * hash(i, 93);
            double travel = blast * 1.05 * (1.0 - Math.exp(-a / 9.0)) * sp;
            Vec3d p = mid.add(dir.multiply(travel)).add(0, -0.0016 * a * a * (0.5 + hash(i, 94)), 0);
            float al = (float) (Math.pow(Math.max(0.0, 1.0 - a / 48.0), 1.2) * 0.9 * pres);
            float[] col = i % 3 == 0 ? GOLD : (i % 3 == 1 ? LIME : GREEN);
            bb(T_SPARK, p, 0.18 + 0.30 * hash(i, 95), hash(i, 96) * 6.28 + a * (0.1 + 0.2 * hash(i, 97)), al, col, true);
        }
    }

    // ------------------------------------------------------------------ ต้นไม้สายฟ้า

    private static final float[][] HUE = {{0.62f, 1.00f, 1.00f}, {0.30f, 1.00f, 0.62f}, {1.00f, 0.80f, 0.30f}};
    private static final double TREE_START = 204.0;
    private static final float[] LEVEL_A = {1.0f, 0.95f, 0.85f, 0.75f, 0.66f};

    private static void tree(Vec3d c, double u, float pres, CultTree tr) {
        if (u < TREE_START) return;
        double dis = bt(u, CultTimeline.TREE_DISSOLVE, CultTimeline.TREE_GONE);
        if (dis >= 0.999) return;
        for (CultTree.Line l : tr.lines) {
            if (l.dissolve < dis) continue;
            drawLine(l, c, u, pres);
        }
        // ประกายทองรูปเสี้ยวลอยในทรงพุ่ม
        for (CultTree.Arc a : tr.arcs) {
            double st = 270 + 70 * hash((int) (a.phase * 100), 5);
            double k = bt(u, st, st + 40) * pres * (1.0 - dis);
            if (k <= 0.01) continue;
            double flick = 0.55 + 0.45 * Math.sin(u * 0.35 + a.phase * 3.0);
            Vec3d p = c.add(a.x + Math.sin(u * a.drift + a.phase) * 3.0, a.y + Math.cos(u * a.drift * 1.3 + a.phase) * 2.0, a.z + Math.cos(u * a.drift + a.phase) * 3.0);
            bb(T_SPARK, p, a.size, a.phase + u * a.spin * 0.05, (float) (0.9 * k * flick), GOLD, true);
            bb(T_GLOW, p, a.size * 0.9, 0, (float) (0.22 * k * flick), GOLD, true);
        }
        // แสงฟุ้งกลางทรงพุ่ม
        double gk = bt(u, 290, 340) * pres * (1.0 - dis);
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

    // ------------------------------------------------------------------ คลื่นชีวิต (ต้นไม้ใบหญ้าโต)

    /** เวลา u ที่คลื่นชีวิตไปถึงรัศมีสัดส่วน q (0..1) — กลับค่าของ growRadius ด้วยการหาแบบแบ่งครึ่ง */
    private static double growTime(double q) {
        double lo = 0.0, hi = 1.0;
        for (int i = 0; i < 14; i++) {
            double m = 0.5 * (lo + hi);
            if (CultTimeline.smoother(m) < q) lo = m;
            else hi = m;
        }
        return CultTimeline.GROW_START + CultTimeline.GROW_DUR * 0.5 * (lo + hi);
    }

    private static void growthWave(Fx fx, Vec3d c, CultState.Run r, double u, float pres) {
        double maxR = r.growR;
        if (maxR <= 0.5 || u < CultTimeline.GROW_START) return;
        double end = CultTimeline.GROW_START + CultTimeline.GROW_DUR;
        double fade = 1.0 - bt(u, end - 10, end + 36);
        if (fade <= 0.01) return;
        double R = CultTimeline.growRadius(u, maxR);
        // หน้าคลื่นเรืองแสง + แถบแสงตามหลัง
        float k = (float) (pres * fade);
        groundRing(fx, c, R, 0.9, 0.85f * k, LIME);
        groundRing(fx, c, R, 2.4, 0.30f * k, GREEN);
        for (int i = 1; i <= 3; i++) {
            double rr = R - i * 3.6;
            if (rr <= 0.5) break;
            groundRing(fx, c, rr, 1.3, (float) (0.38 * k / i), i == 2 ? GOLD : GREEN);
        }
        // ประกายชีวิตลอยขึ้นจากพื้นตรงที่คลื่นเพิ่งผ่าน
        for (int i = 0; i < 90; i++) {
            double q = 0.04 + 0.96 * hash(i, 41);
            double tu = growTime(q);
            double age = u - tu;
            if (age < 0 || age > 46) continue;
            double ang = hash(i, 42) * Math.PI * 2;
            double rr = q * maxR;
            double x = c.x + Math.cos(ang) * rr, z = c.z + Math.sin(ang) * rr;
            double y = groundY(fx, x, z, c.y) + 0.2 + age * 0.04 + 0.15 * Math.sin(age * 0.2 + i);
            float al = (float) (Math.sin(Math.PI * age / 46.0) * 0.85 * k);
            bb(T_FLARE, new Vec3d(x, y, z), 0.12 + 0.16 * hash(i, 43), 0, al, i % 3 == 0 ? GOLD : LIME, true);
        }
    }

    // ------------------------------------------------------------------ คลื่นกระบี่ฟาดขึ้นฟ้า

    private static void slash(Vec3d c, Vec3d fw, Vec3d rt, double u, float pres) {
        double s0 = CultTimeline.SLASH, hit = CultTimeline.HIT;
        double deckY = c.y + CultTimeline.DECK_H;
        Vec3d H = new Vec3d(c.x + fw.x * CultSky.HIT_AHEAD, deckY, c.z + fw.z * CultSky.HIT_AHEAD);
        Vec3d S = c.add(0, 1.3, 0).add(fw.multiply(0.7));
        Vec3d toHit = H.subtract(S);
        double sHit = toHit.length();
        Vec3d D = toHit.multiply(1.0 / sHit);
        Vec3d N = UP.subtract(D.multiply(D.y)).normalize();         // ตั้งฉากกับทิศพุ่ง (ในระนาบตั้ง)

        // ---- ง้างกระบี่: ประกายรวมที่มือขวาก่อนฟัน
        double charge = bt(u, CultTimeline.SLASH_ARM, s0) * (1.0 - bt(u, s0, s0 + 8));
        if (charge > 0.01) {
            Vec3d hand = S.add(0, 0.5, 0).add(rt.multiply(0.35));
            bb(T_GLOW, hand, 0.9 + 0.8 * charge, 0, (float) (0.55 * charge * pres), JADE, true);
            bb(T_FLARE, hand, 0.5 + 0.5 * charge, u * 0.08, (float) (0.7 * charge * pres), WHITE, true);
        }

        // ---- ตัวคลื่น
        double x = (u - s0) / (hit - s0);
        if (x >= 0.0) {
            double dist;
            if (x < 1.0) dist = sHit * Math.pow(x, 1.15);
            else dist = sHit + (u - hit) * 7.5;
            double life = 1.0 - bt(u, hit + 14, hit + 54);
            if (life > 0.01 && dist < 760.0) {
                float K = (float) (pres * life);
                drawCrescent(S, D, N, rt, dist, 1.0, K, u);
                for (int i = 1; i <= 3; i++) drawCrescent(S, D, N, rt, dist - i * 7.0, 0.55 / i, K * 0.7f, u);
                // เส้นแสงที่คลื่นลากไว้ข้างหลัง
                int n = 18;
                Vec3d[] p = new Vec3d[n];
                double[] w = new double[n];
                float[] al = new float[n];
                for (int i = 0; i < n; i++) {
                    double f = i / (n - 1.0);
                    p[i] = S.add(D.multiply(dist * (1.0 - 0.55 * f)));
                    w[i] = 0.45 * (1.0 - 0.7 * f) + dist * 0.0012;
                    al[i] = (float) (Math.pow(1.0 - f, 1.2) * 0.6 * K);
                }
                ribbon(p, w, al, WHITE);
            }
        }

        // ---- ถึงชั้นเมฆ: วาบแสง + คลื่นกระแทกวิ่งไปตามชั้นเมฆ + แสงส่องลงผ่านรอยแยก
        double a = u - hit;
        if (a >= 0 && a < 130) {
            Vec3d hp = H.add(0, -4.0, 0);
            double k = Math.min(1.0, a / 28.0);
            float K = (float) pres;
            bb(T_GLOW, hp, 10.0 + 110.0 * k, 0, (float) (Math.pow(1.0 - k, 1.8) * 0.85 * K), WHITE, true);
            bb(T_GLOW, hp, 6.0 + 60.0 * k, 0, (float) (Math.pow(1.0 - k, 1.4) * 0.7 * K), GOLD, true);
            bb(T_FLARE, hp, 8.0 + 70.0 * k, 0.3, (float) (Math.pow(1.0 - k, 1.5) * 0.9 * K), WHITE, true);
            for (int i = 0; i < 3; i++) {
                double age = a - i * 6;
                if (age < 0 || age > 54) continue;
                double kk = age / 54.0;
                flatRing(hp, 8.0 + 320.0 * Math.pow(kk, 0.75), 0, (float) (Math.pow(1 - kk, 1.4) * 0.65 * K), i == 1 ? GOLD : CYAN);
            }
            // แสงดาว/แสงจันทร์ส่องลงมาผ่านรอยแยกเป็นลำกว้างนุ่ม ๆ
            double beam = bt(a, 10, 40) * (1.0 - bt(a, 80, 130));
            if (beam > 0.01) {
                Vec3d low = new Vec3d(H.x, c.y + 2.0, H.z);
                double h = deckY - low.y - 2.0;
                pillar(low, h, 26.0, (float) (0.05 * beam * K), (float) (0.13 * beam * K), CYAN);
                pillar(low, h, 9.0, (float) (0.09 * beam * K), (float) (0.22 * beam * K), WHITE);
            }
        }
    }

    /** เสี้ยวคลื่นกระบี่: ริบบิ้นโค้งในระนาบตั้งฉากทิศพุ่ง ปลายทั้งสองข้างเรียวและตามหลัง ขอบนอกฮาโลสีหยก แกนขาว */
    private static void drawCrescent(Vec3d S, Vec3d D, Vec3d N, Vec3d rt, double dist, double scale, float K, double u) {
        if (dist <= 0.5 || K <= 0.004f) return;
        Vec3d center = S.add(D.multiply(dist));
        double Rw = (6.5 + 0.085 * dist) * scale;
        double Wmax = (1.7 + 0.022 * dist) * scale;
        int n = 30;
        Vec3d[] p = new Vec3d[n];
        double[] wc = new double[n], wh = new double[n];
        float[] ac = new float[n], ah = new float[n];
        for (int i = 0; i < n; i++) {
            double f = -1.0 + 2.0 * i / (n - 1.0);
            double lag = Rw * 0.55 * f * f;
            p[i] = center.add(rt.multiply(Rw * f)).add(D.multiply(-lag)).add(N.multiply(0.22 * Rw * f));
            double prof = Math.pow(Math.max(0.0, 1.0 - f * f), 0.9);
            wc[i] = Wmax * 0.45 * prof + 0.05;
            wh[i] = Wmax * 1.9 * prof + 0.1;
            double flick = 0.85 + 0.15 * Math.sin(u * 0.9 + i * 0.8);
            ac[i] = (float) Math.min(1.0, K * prof * 1.2 * flick);
            ah[i] = (float) Math.min(1.0, K * prof * 0.40);
        }
        ribbon(p, wh, ah, JADE);
        ribbon(p, wc, ac, WHITE);
        if (scale >= 0.99) {
            bb(T_GLOW, center, Rw * 0.9, 0, 0.32f * K, CYAN, true);
            bb(T_FLARE, center, Rw * 0.5, u * 0.03, 0.40f * K, WHITE, true);
        }
    }
}
