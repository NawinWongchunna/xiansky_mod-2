package dev.ascension.rings.client.vfx;

import dev.ascension.rings.CultTimeline;
import dev.ascension.rings.client.cult.CultState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * ท้องฟ้าของคัทซีนหยวนอิง — วาดเองทั้งหมด:
 *   • ดาวหลายพันดวง (สีตามอุณหภูมิ ขนาดตามความสว่าง กะพริบเบามาก ริบหรี่ใกล้ขอบฟ้า) + ทางช้างเผือก
 *     หมุนรอบขั้วฟ้าอย่างช้า ๆ แบบ time-lapse พร้อมเส้นแสงวงโคจรของดาวสว่าง (long exposure)
 *   • ชั้นเมฆลอยสูงเหนือตัวละคร (ก้อนเมฆแบนนุ่ม ๆ กระจุกเป็นหย่อม เห็นดาวตามช่อง) — ตอนคลื่นกระบี่ถึงชั้นเมฆ
 *     รอยแยกวิ่งตามทิศที่หัน เมฆถูกดันออกเป็นสองส่วนจริง ๆ ขอบรอยแยกเรืองแสง
 * ทุกอย่างคำนวณจากเวลาของ run จึงเรียบและตรงกับ server
 */
final class CultSky {
    private static final Identifier T_STAR = AscensionRenderer.tex("cult/star");
    private static final Identifier T_CLOUD = AscensionRenderer.tex("cult/cloud");
    private static final Identifier T_LINE = AscensionRenderer.tex("cult/line");

    /** ขั้วฟ้า: เอียงจากแนวนอนขึ้นไป 40° ทางทิศเหนือ (-Z) */
    private static final double LAT = Math.toRadians(40.0);
    private static final double PX = 0.0, PY = Math.sin(LAT), PZ = -Math.cos(LAT);

    /** ความเร็วหมุนของฟ้า (เรเดียน/tick) — ช้าพอให้ดูสมจริง เร็วพอให้เห็นดาวโคจร */
    private static final double OMEGA = 0.0007;
    private static final int TRAIL_STARS = 170;
    private static final int TRAIL_SEG = 8;

    // ---- ข้อมูลดาว (สร้างครั้งเดียว)
    private static boolean ready = false;
    private static int ns;
    private static float[] sx, sy, sz, sb, scr, scg, scb;
    private static int nm;
    private static float[] mx, my, mz, mb;
    private static int ng;
    private static float[] gx, gy, gz, gs;
    // ---- ข้อมูลเมฆ (ออฟเซ็ตจากศูนย์กลางฉาก)
    private static int nc;
    private static float[] cx, cz, cy, cs, cr, ct;

    private CultSky() {}

    // ------------------------------------------------------------------ ตัวช่วย

    private static double sm(double x) {
        return CultTimeline.smooth(x);
    }

    private static double vnoise(double x, double z, int seed) {
        int xi = (int) Math.floor(x), zi = (int) Math.floor(z);
        double fx = x - xi, fz = z - zi;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = h2(xi, zi, seed), b = h2(xi + 1, zi, seed), c = h2(xi, zi + 1, seed), d = h2(xi + 1, zi + 1, seed);
        return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fz;
    }

    private static double h2(int a, int b, int seed) {
        long h = a * 374761393L + b * 668265263L + seed * 2147483647L + 0x9E3779B97F4A7C15L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        h ^= h >>> 16;
        return (h & 0xFFFFFFL) / (double) 0x1000000L;
    }

    private static final class Star {
        float x, y, z, b, r, g, bl;
    }

    private static void init() {
        if (ready) return;
        ready = true;
        Random rnd = new Random(20261203L);

        // ---- ดาวพื้นหลัง: ส่วนใหญ่จาง มีไม่กี่ดวงที่สว่างมาก
        List<Star> stars = new ArrayList<>();
        for (int i = 0; i < 1250; i++) {
            Star s = new Star();
            double z = 2 * rnd.nextDouble() - 1, ph = rnd.nextDouble() * Math.PI * 2, rr = Math.sqrt(1 - z * z);
            s.x = (float) (rr * Math.cos(ph));
            s.y = (float) z;
            s.z = (float) (rr * Math.sin(ph));
            s.b = (float) Math.pow(rnd.nextDouble(), 3.0);
            double tone = rnd.nextDouble();
            double r, g, b;
            if (tone < 0.35) {
                double k = tone / 0.35;
                r = 0.66 + 0.34 * k;
                g = 0.78 + 0.22 * k;
                b = 1.0;
            } else if (tone < 0.8) {
                double k = (tone - 0.35) / 0.45;
                r = 1.0;
                g = 1.0 - 0.05 * k;
                b = 1.0 - 0.20 * k;
            } else {
                double k = (tone - 0.8) / 0.2;
                r = 1.0;
                g = 0.95 - 0.23 * k;
                b = 0.80 - 0.30 * k;
            }
            s.r = (float) r;
            s.g = (float) g;
            s.bl = (float) b;
            stars.add(s);
        }
        stars.sort(Comparator.comparingDouble((Star s) -> -s.b));
        ns = stars.size();
        sx = new float[ns];
        sy = new float[ns];
        sz = new float[ns];
        sb = new float[ns];
        scr = new float[ns];
        scg = new float[ns];
        scb = new float[ns];
        for (int i = 0; i < ns; i++) {
            Star s = stars.get(i);
            sx[i] = s.x;
            sy[i] = s.y;
            sz[i] = s.z;
            sb[i] = s.b;
            scr[i] = s.r;
            scg[i] = s.g;
            scb[i] = s.bl;
        }

        // ---- ทางช้างเผือก: แถบดาวจางหนาแน่นรอบวงกลมใหญ่ + กลุ่มหมอกบาง ๆ
        double[] n = norm(0.35, 0.80, 0.49);
        double[] e1 = norm(n[1] * 1.0 - n[2] * 0.0, -n[0] * 1.0, 0.0);   // n × (0,0,1)
        double[] e2 = {n[1] * e1[2] - n[2] * e1[1], n[2] * e1[0] - n[0] * e1[2], n[0] * e1[1] - n[1] * e1[0]};
        List<float[]> mw = new ArrayList<>();
        while (mw.size() < 1100) {
            double ph = rnd.nextDouble() * Math.PI * 2;
            double lump = 0.5 + 0.5 * Math.sin(3 * ph + 1.3) * Math.sin(5 * ph + 0.4);
            if (rnd.nextDouble() > 0.30 + 0.70 * lump) continue;
            double off = rnd.nextGaussian() * 0.12 * (0.7 + 0.5 * lump);
            double x = e1[0] * Math.cos(ph) + e2[0] * Math.sin(ph) + n[0] * off;
            double y = e1[1] * Math.cos(ph) + e2[1] * Math.sin(ph) + n[1] * off;
            double z = e1[2] * Math.cos(ph) + e2[2] * Math.sin(ph) + n[2] * off;
            double l = Math.sqrt(x * x + y * y + z * z);
            mw.add(new float[]{(float) (x / l), (float) (y / l), (float) (z / l), (float) (0.15 + 0.65 * Math.pow(rnd.nextDouble(), 2.0))});
        }
        nm = mw.size();
        mx = new float[nm];
        my = new float[nm];
        mz = new float[nm];
        mb = new float[nm];
        for (int i = 0; i < nm; i++) {
            float[] a = mw.get(i);
            mx[i] = a[0];
            my[i] = a[1];
            mz[i] = a[2];
            mb[i] = a[3];
        }
        ng = 64;
        gx = new float[ng];
        gy = new float[ng];
        gz = new float[ng];
        gs = new float[ng];
        for (int i = 0; i < ng; i++) {
            double ph = rnd.nextDouble() * Math.PI * 2;
            double off = rnd.nextGaussian() * 0.07;
            double x = e1[0] * Math.cos(ph) + e2[0] * Math.sin(ph) + n[0] * off;
            double y = e1[1] * Math.cos(ph) + e2[1] * Math.sin(ph) + n[1] * off;
            double z = e1[2] * Math.cos(ph) + e2[2] * Math.sin(ph) + n[2] * off;
            double l = Math.sqrt(x * x + y * y + z * z);
            gx[i] = (float) (x / l);
            gy[i] = (float) (y / l);
            gz[i] = (float) (z / l);
            gs[i] = (float) (0.07 + 0.07 * rnd.nextDouble());
        }

        // ---- เมฆ: กระจุกเป็นหย่อมด้วย noise (ช่องว่างให้เห็นดาว)
        List<float[]> cl = new ArrayList<>();
        int guard = 0;
        while (cl.size() < 560 && guard++ < 60000) {
            double rr = 780.0 * Math.sqrt(rnd.nextDouble()), ph = rnd.nextDouble() * Math.PI * 2;
            double x = Math.cos(ph) * rr, z = Math.sin(ph) * rr;
            double nz = 0.62 * vnoise(x / 300.0, z / 300.0, 3) + 0.38 * vnoise(x / 120.0, z / 120.0, 9);
            double dens = sm((nz - 0.34) / 0.34);
            if (rnd.nextDouble() > 0.04 + 0.96 * dens) continue;
            int layer = rnd.nextInt(3);
            cl.add(new float[]{(float) x, (float) z, (float) ((layer - 1) * 7.0 + (rnd.nextDouble() - 0.5) * 5.0),
                    (float) (55.0 + 80.0 * rnd.nextDouble()), (float) (rnd.nextDouble() * Math.PI * 2), (float) (0.35 + 0.65 * rnd.nextDouble())});
        }
        nc = cl.size();
        cx = new float[nc];
        cz = new float[nc];
        cy = new float[nc];
        cs = new float[nc];
        cr = new float[nc];
        ct = new float[nc];
        for (int i = 0; i < nc; i++) {
            float[] a = cl.get(i);
            cx[i] = a[0];
            cz[i] = a[1];
            cy[i] = a[2];
            cs[i] = a[3];
            cr[i] = a[4];
            ct[i] = a[5];
        }
    }

    private static double[] norm(double x, double y, double z) {
        double l = Math.sqrt(x * x + y * y + z * z);
        return new double[]{x / l, y / l, z / l};
    }

    // ------------------------------------------------------------------ ทางเข้า

    static void render(AscensionRenderer.Frame F, float td) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || !mc.world.getDimension().hasSkyLight()) return;
        CultState.Run pr = CultState.primary(td);
        if (pr == null) return;
        float night = CultState.nightAmount(td);
        if (night < 0.02f) return;
        init();
        double pres = CultState.presence(pr, td);
        // ท้ายฉากความมืดเลือนกลับสู่ปกติ แต่ presence ยังไม่ศูนย์ — ใช้ night เป็นตัวคุม
        double far = mc.gameRenderer.getFarPlaneDistance();
        double R = Math.max(90.0, Math.min(700.0, far * 0.8));
        drawStars(F, pr, td, night, R);
        drawClouds(F, pr, td, night);
    }

    // ------------------------------------------------------------------ ดาว

    private static void drawStars(AscensionRenderer.Frame F, CultState.Run pr, float td, float night, double R) {
        double t = pr.t(td);
        double th = OMEGA * t;
        double c = Math.cos(th), s = Math.sin(th);
        double sa = sm((night - 0.22) / 0.6);
        if (sa <= 0.003) return;
        Vec3d cam = F.cam;
        double[] v = new double[3];

        AscensionRenderer.Batch g = new AscensionRenderer.Batch(T_STAR, true, F);
        for (int i = 0; i < ns; i++) {
            rot(sx[i], sy[i], sz[i], c, s, v);
            if (v[1] < -0.06) continue;
            double ext = sm((v[1] + 0.04) / 0.30);
            double b = sb[i];
            double tw = 1.0 + 0.13 * Math.sin(t * 0.11 + i * 7.31) * (1.0 - 0.5 * v[1]);
            double a = sa * ext * (0.30 + 0.70 * Math.pow(b, 0.6)) * tw;
            if (a <= 0.01) continue;
            double half = R * (0.0021 + 0.0046 * b);
            g.tint(scr[i], scg[i], scb[i]);
            g.billboard(new Vec3d(cam.x + v[0] * R, cam.y + v[1] * R, cam.z + v[2] * R), half, 0.0, (float) Math.min(1.0, a));
        }
        // ทางช้างเผือก: ดาวจางหนาแน่น
        g.tint(0.78f, 0.84f, 1.0f);
        for (int i = 0; i < nm; i++) {
            rot(mx[i], my[i], mz[i], c, s, v);
            if (v[1] < -0.04) continue;
            double ext = sm((v[1] + 0.02) / 0.34);
            double a = sa * ext * (0.16 + 0.30 * mb[i]);
            if (a <= 0.01) continue;
            double half = R * (0.0015 + 0.0017 * mb[i]);
            g.billboard(new Vec3d(cam.x + v[0] * R, cam.y + v[1] * R, cam.z + v[2] * R), half, 0.0, (float) a);
        }
        g.end();

        // หมอกทางช้างเผือก (กลุ่มแสงนุ่มมาก ๆ)
        AscensionRenderer.Batch hz = new AscensionRenderer.Batch(T_CLOUD, true, F);
        for (int i = 0; i < ng; i++) {
            rot(gx[i], gy[i], gz[i], c, s, v);
            if (v[1] < -0.02) continue;
            double ext = sm((v[1] + 0.02) / 0.40);
            double a = sa * ext * 0.30;
            if (a <= 0.01) continue;
            hz.tint(0.34f, 0.40f, 0.70f);
            hz.billboard(new Vec3d(cam.x + v[0] * R, cam.y + v[1] * R, cam.z + v[2] * R), R * gs[i], i * 1.7, (float) a);
        }
        hz.end();

        // เส้นแสงวงโคจรของดาวสว่าง (long exposure): ยาวขึ้นเรื่อย ๆ ช่วงแรก
        double L = 0.05 * sm(t / 160.0);
        if (L <= 0.002) return;
        AscensionRenderer.Batch tr = new AscensionRenderer.Batch(T_LINE, true, F);
        double d0 = L / TRAIL_SEG;
        Vec3d[] p = new Vec3d[TRAIL_SEG + 1];
        double[] ea = new double[TRAIL_SEG + 1];
        int cnt = Math.min(TRAIL_STARS, ns);
        for (int i = 0; i < cnt; i++) {
            double b = sb[i];
            if (b < 0.12) continue;
            for (int j = 0; j <= TRAIL_SEG; j++) {
                double ang = th - j * d0;
                rot(sx[i], sy[i], sz[i], Math.cos(ang), Math.sin(ang), v);
                p[j] = new Vec3d(cam.x + v[0] * R, cam.y + v[1] * R, cam.z + v[2] * R);
                ea[j] = sm((v[1] + 0.04) / 0.30);
            }
            double w = R * (0.0010 + 0.0010 * b);
            double a0 = sa * (0.18 + 0.42 * b);
            tr.tint(scr[i], scg[i], scb[i]);
            for (int j = 0; j < TRAIL_SEG; j++) {
                Vec3d tg = p[j + 1].subtract(p[j]);
                Vec3d view = p[j].subtract(cam);
                Vec3d side = tg.crossProduct(view);
                double sl = side.length();
                if (sl < 1.0e-9) continue;
                side = side.multiply(w / sl);
                double f0 = Math.pow(1.0 - j / (double) TRAIL_SEG, 1.4), f1 = Math.pow(1.0 - (j + 1) / (double) TRAIL_SEG, 1.4);
                tr.strip(p[j].subtract(side), p[j].add(side), (float) (a0 * f0 * ea[j]),
                        p[j + 1].subtract(side), p[j + 1].add(side), (float) (a0 * f1 * ea[j + 1]));
            }
        }
        tr.end();
    }

    /** หมุนเวกเตอร์ (x,y,z) รอบขั้วฟ้า P ด้วยมุมที่ให้ cos/sin (สูตรของ Rodrigues) */
    private static void rot(double x, double y, double z, double c, double s, double[] out) {
        double cxp = PY * z - PZ * y, cyp = PZ * x - PX * z, czp = PX * y - PY * x;   // P × v
        double dot = (PX * x + PY * y + PZ * z) * (1.0 - c);
        out[0] = x * c + cxp * s + PX * dot;
        out[1] = y * c + cyp * s + PY * dot;
        out[2] = z * c + czp * s + PZ * dot;
    }

    // ------------------------------------------------------------------ ชั้นเมฆ + รอยแยก

    /** จุดที่คลื่นกระบี่ถึงชั้นเมฆ: อยู่ข้างหน้าตัวละครเท่านี้ (บล็อก) */
    static final double HIT_AHEAD = 90.0;

    private static void drawClouds(AscensionRenderer.Frame F, CultState.Run pr, float td, float night) {
        double deckA = sm((night - 0.30) / 0.45);
        if (deckA <= 0.01) return;
        double u = pr.u(td);
        double yaw = Math.toRadians(pr.yaw);
        double fwx = -Math.sin(yaw), fwz = Math.cos(yaw);        // ทิศที่หัน (รอยแยกวิ่งตามทิศนี้)
        double sdx = Math.cos(yaw), sdz = Math.sin(yaw);         // ด้านข้าง (เมฆถูกดันออกทางนี้)
        double x0 = pr.pos.x, z0 = pr.pos.z, y0 = pr.pos.y + CultTimeline.DECK_H;
        double hx = x0 + fwx * HIT_AHEAD, hz = z0 + fwz * HIT_AHEAD;

        double uh = u - CultTimeline.HIT;
        double W = 0.0, L = 0.0;
        if (u >= 0 && uh > 0) {
            W = 170.0 * CultTimeline.smoother(uh / 60.0);
            L = 1100.0 * CultTimeline.smoother(uh / 46.0);
        }
        // แสงเรืองจากต้นไม้ออร่าที่ส่องขึ้นเมฆ
        double glow = 0.0;
        if (u >= 0) {
            glow = CultTimeline.between(u, CultTimeline.BURST, CultTimeline.TREE_FULL)
                    * (1.0 - CultTimeline.between(u, CultTimeline.TREE_DISSOLVE, CultTimeline.TREE_GONE));
        }

        // เรียงไกล → ใกล้ เพื่อให้ผสมสีโปร่งแสงถูกลำดับ
        long[] keys = new long[nc];
        double[] px = new double[nc], pz = new double[nc], psz = new double[nc], pal = new double[nc];
        for (int i = 0; i < nc; i++) {
            double x = cx[i], z = cz[i], size = cs[i];
            double alpha = 1.0;
            if (L > 1.0) {
                double rx = x0 + x - hx, rz = z0 + z - hz;
                double a = rx * fwx + rz * fwz, s = rx * sdx + rz * sdz;
                double gap = 0.0;
                double aa = Math.abs(a);
                if (aa < L) gap = (W * 0.5) * (1.0 - sm((aa - 0.55 * L) / (0.45 * L)));
                if (gap > 0.0) {
                    double open = Math.min(1.0, gap / 20.0);
                    double sg = s >= 0 ? 1.0 : -1.0;
                    double s2 = s + sg * (gap + 0.6 * size * open);
                    double dsh = s2 - s;
                    x += sdx * dsh;
                    z += sdz * dsh;
                    alpha *= sm((Math.abs(s2) - gap * 0.85) / (size * 0.7 + 8.0));
                }
            }
            px[i] = x0 + x;
            pz[i] = z0 + z;
            psz[i] = size;
            pal[i] = alpha;
            double dx = px[i] - F.cam.x, dy = y0 + cy[i] - F.cam.y, dz = pz[i] - F.cam.z;
            long d2 = (long) Math.min(2.0e9, (dx * dx + dy * dy + dz * dz) * 0.25);
            keys[i] = (d2 << 10) | i;
        }
        Arrays.sort(keys);

        AscensionRenderer.Batch g = new AscensionRenderer.Batch(T_CLOUD, false, F);
        for (int k = nc - 1; k >= 0; k--) {
            int i = (int) (keys[k] & 1023L);
            double a = pal[i] * deckA * 0.95;
            if (a <= 0.01) continue;
            double h = psz[i];
            double cs = Math.cos(cr[i]), sn = Math.sin(cr[i]);
            double tone = 0.55 + 0.9 * ct[i];
            g.tint((float) (0.075 * tone), (float) (0.105 * tone), (float) (0.165 * tone));
            g.quad(new Vec3d(px[i], y0 + cy[i], pz[i]), new Vec3d(cs * h, 0, sn * h), new Vec3d(-sn * h, 0, cs * h), (float) Math.min(1.0, a));
        }
        g.end();

        // แสงเรืองสีหยกบนเมฆแถวใต้ต้นไม้ออร่า
        if (glow > 0.01) {
            AscensionRenderer.Batch ad = new AscensionRenderer.Batch(T_CLOUD, true, F);
            for (int i = 0; i < nc; i++) {
                double dxh = px[i] - x0, dzh = pz[i] - z0;
                double d = Math.sqrt(dxh * dxh + dzh * dzh);
                double fall = 1.0 - sm(d / 520.0);
                double a = 0.55 * glow * fall * pal[i] * deckA;
                if (a <= 0.01) continue;
                double h = psz[i] * 0.9;
                double cs = Math.cos(cr[i]), sn = Math.sin(cr[i]);
                ad.tint(0.20f, 0.85f, 0.62f);
                ad.quad(new Vec3d(px[i], y0 + cy[i] + 4.0, pz[i]), new Vec3d(cs * h, 0, sn * h), new Vec3d(-sn * h, 0, cs * h), (float) Math.min(1.0, a));
            }
            ad.end();
        }

        // ขอบรอยแยกเรืองแสง
        if (L > 8.0 && W > 4.0) drawEdges(F, hx, hz, y0, fwx, fwz, sdx, sdz, W, L, uh, deckA);
    }

    private static void drawEdges(AscensionRenderer.Frame F, double hx, double hz, double y0, double fwx, double fwz,
                                  double sdx, double sdz, double W, double L, double uh, double deckA) {
        double fade = (1.0 - sm((uh - 80.0) / 160.0)) * deckA;
        if (fade <= 0.01) return;
        AscensionRenderer.Batch g = new AscensionRenderer.Batch(T_LINE, true, F);
        int n = 44;
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < n; i++) {
                double a0 = -L + 2.0 * L * i / n, a1 = -L + 2.0 * L * (i + 1) / n;
                double g0 = edgeGap(a0, W, L), g1 = edgeGap(a1, W, L);
                Vec3d c0 = new Vec3d(hx + fwx * a0 + sdx * side * g0, y0 - 6.0, hz + fwz * a0 + sdz * side * g0);
                Vec3d c1 = new Vec3d(hx + fwx * a1 + sdx * side * g1, y0 - 6.0, hz + fwz * a1 + sdz * side * g1);
                double w0 = 7.0 + 7.0 * (g0 / (W * 0.5 + 1e-6)), w1 = 7.0 + 7.0 * (g1 / (W * 0.5 + 1e-6));
                float al0 = (float) (0.55 * fade * (1.0 - Math.pow(Math.abs(a0) / L, 2.0)) * Math.min(1.0, g0 / 6.0));
                float al1 = (float) (0.55 * fade * (1.0 - Math.pow(Math.abs(a1) / L, 2.0)) * Math.min(1.0, g1 / 6.0));
                g.tint(1.0f, 0.92f, 0.62f);
                g.strip(c0.add(sdx * w0, 0, sdz * w0), c0.subtract(sdx * w0, 0, sdz * w0), al0,
                        c1.add(sdx * w1, 0, sdz * w1), c1.subtract(sdx * w1, 0, sdz * w1), al1);
            }
        }
        g.end();
    }

    private static double edgeGap(double a, double W, double L) {
        double aa = Math.abs(a);
        if (aa >= L) return 0.0;
        return (W * 0.5) * (1.0 - sm((aa - 0.55 * L) / (0.45 * L)));
    }
}
