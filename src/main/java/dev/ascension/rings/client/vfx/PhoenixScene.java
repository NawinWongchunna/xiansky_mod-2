package dev.ascension.rings.client.vfx;

import dev.ascension.rings.PhoenixTimeline;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * ฉาก VFX ของกระบี่เทพสงครามนรกเพลิงวิหค — สร้างเมชทึบ (ตัวกระบี่) + เมชเรืองแสง (เปลวไฟ/รอยร้าว/วงคลื่น/นกเพลิง) + รายการสไปรต์
 * จาก "เฟส + เวลา" ล้วน ๆ (ไม่แตะ OpenGL) ทุกอย่างเป็นแถบนุ่ม (ขอบโปร่ง 0) ไม่มีสี่เหลี่ยมแข็ง
 * PhoenixRenderer เป็นตัวส่งเมช/สไปรต์ไปวาดจริง
 */
final class PhoenixScene {
    private static final float[] HOT = PhoenixSwordModel.HOT, FLAME = PhoenixSwordModel.FLAME, EMBER = PhoenixSwordModel.EMBER,
            CRIMSON = PhoenixSwordModel.CRIMSON, GOLD = PhoenixSwordModel.GOLD, RED_D = PhoenixSwordModel.RED_D;
    private static final float[] LAVA = {1.00f, 0.42f, 0.08f};
    private static final float[] WARM = {1.00f, 0.58f, 0.20f};
    static final Vec3d UP = new Vec3d(0, 1, 0), DOWN = new Vec3d(0, -1, 0);

    // ------------------------------------------------------------------ ข้อมูลเข้า/ออก

    static final class Spr {
        final boolean flat;
        final Vec3d c;
        final double size, roll;
        final float a, r, g, b;

        Spr(boolean flat, Vec3d c, double size, double roll, float a, float[] col) {
            this.flat = flat;
            this.c = c;
            this.size = size;
            this.roll = roll;
            this.a = a;
            this.r = col[0];
            this.g = col[1];
            this.b = col[2];
        }
    }

    /** รอยร้าวบนพื้น (เส้นหักแตกกิ่ง) สร้างครั้งเดียวต่อกระบี่จาก seed */
    static final class CrackNet {
        final List<double[][]> pts = new ArrayList<>();
        final List<double[]> rad = new ArrayList<>();
        final List<Double> width = new ArrayList<>();
        final double R;

        CrackNet(long seed, double R, int mains) {
            this.R = R;
            Random rng = new Random(seed);
            for (int i = 0; i < mains; i++) {
                double ang = (i + (rng.nextDouble() - 0.5) * 0.7) * 2 * Math.PI / mains;
                line(rng, 0.4 * Math.cos(ang), 0.4 * Math.sin(ang), ang, 0.9, 1.5, R * (0.60 + 0.40 * rng.nextDouble()), 1.0, true);
            }
        }

        private void line(Random rng, double x, double z, double ang, double s0, double s1, double maxLen, double w, boolean branch) {
            List<double[]> p = new ArrayList<>();
            p.add(new double[]{x, z});
            double len = 0;
            while (len < maxLen && p.size() < 34) {
                double step = s0 + rng.nextDouble() * (s1 - s0);
                ang += (rng.nextDouble() - 0.5) * 0.55;
                x += Math.cos(ang) * step;
                z += Math.sin(ang) * step;
                len += step;
                p.add(new double[]{x, z});
                if (branch && p.size() > 4 && pts.size() < 70 && rng.nextDouble() < 0.22) {
                    double ba = ang + (rng.nextBoolean() ? 1 : -1) * (0.5 + rng.nextDouble() * 0.6);
                    line(rng, x, z, ba, 0.7, 1.1, maxLen * 0.35 * (0.5 + rng.nextDouble()), w * 0.6, false);
                }
            }
            double[][] arr = p.toArray(new double[0][]);
            double[] r = new double[arr.length];
            for (int i = 0; i < arr.length; i++) r[i] = Math.hypot(arr[i][0], arr[i][1]);
            pts.add(arr);
            rad.add(r);
            width.add(w);
        }
    }

    static final class Cache {
        CrackNet pit, hit;
    }

    static final class View {
        int phase, param;
        /** tick ในเฟสนี้ (รวมเศษเฟรม) / เวลาสัมบูรณ์ของ client */
        double t, clock;
        Vec3d site, plant, cam, hand;
        float cdx, cdz;
        long seed;
        Cache cache = new Cache();
    }

    static final class Pose {
        Vec3d o, a, w;
        float heat = 1f, unfurl = 1f, glow = 1f, alpha = 1f, wingFire = 0f;
    }

    // ------------------------------------------------------------------ ผลลัพธ์

    final Mesh solid = new Mesh();
    final Mesh glow = new Mesh();
    final List<Spr> sprites = new ArrayList<>();
    float swordAlpha = 1f;
    Vec3d swordCenter = null;

    // ------------------------------------------------------------------ ตัวช่วยคณิต

    static double clamp01(double x) {
        return x < 0 ? 0 : Math.min(x, 1);
    }

    static double sm(double x) {
        x = clamp01(x);
        return x * x * (3 - 2 * x);
    }

    static double lerp(double a, double b, double k) {
        return a + (b - a) * k;
    }

    static Vec3d lerp(Vec3d a, Vec3d b, double k) {
        return a.add(b.subtract(a).multiply(k));
    }

    private static double frac(double x) {
        return x - Math.floor(x);
    }

    private static double hash(double x) {
        return frac(Math.sin(x * 127.1 + 311.7) * 43758.5453);
    }

    private static double wrap(double x) {
        return x - 2 * Math.PI * Math.round(x / (2 * Math.PI));
    }

    private static float[] mix(float[] a, float[] b, double k) {
        return Mesh.mix(a, b, k);
    }

    private static Vec3d unit(Vec3d v) {
        double l = v.length();
        return l < 1.0e-9 ? v : v.multiply(1.0 / l);
    }

    private static Vec3d camNormal(View v, Vec3d at) {
        Vec3d n = v.cam.subtract(at);
        return n.lengthSquared() < 1.0e-6 ? UP : unit(n);
    }

    /** สีเปลวตามความยาวแถบ u (0 = โคน ร้อนขาว → ปลายแดงเลือดหมู) */
    private static float[] flameCol(double u) {
        return mix(mix(HOT, FLAME, PhoenixSwordModel.ss(0.0, 0.28, u)), mix(EMBER, CRIMSON, PhoenixSwordModel.ss(0.45, 1.0, u)), PhoenixSwordModel.ss(0.22, 0.62, u));
    }

    private void spr(Vec3d c, double size, float a, float[] col) {
        if (a <= 0.004f || size <= 0.001) return;
        sprites.add(new Spr(false, c, size, 0, Math.min(1f, a), col));
    }

    private void spr(Vec3d c, double size, double roll, float a, float[] col) {
        if (a <= 0.004f || size <= 0.001) return;
        sprites.add(new Spr(false, c, size, roll, Math.min(1f, a), col));
    }

    private void flat(Vec3d c, double size, float a, float[] col) {
        if (a <= 0.004f || size <= 0.001) return;
        sprites.add(new Spr(true, c, size, 0, Math.min(1f, a), col));
    }

    // ------------------------------------------------------------------ แถบนุ่ม (ขอบโปร่ง 0 สองข้าง)

    private void softStrip(Vec3d[] pts, double[] hw, Vec3d nrm, float[][] cols, float[] alph) {
        int cnt = pts.length;
        if (cnt < 2) return;
        Vec3d[] L = new Vec3d[cnt], R = new Vec3d[cnt];
        for (int i = 0; i < cnt; i++) {
            Vec3d d = pts[Math.min(cnt - 1, i + 1)].subtract(pts[Math.max(0, i - 1)]);
            Vec3d pp = nrm.crossProduct(d);
            pp = pp.lengthSquared() < 1.0e-14 ? new Vec3d(1, 0, 0) : unit(pp);
            L[i] = pts[i].add(pp.multiply(hw[i]));
            R[i] = pts[i].subtract(pp.multiply(hw[i]));
        }
        float old = glow.alpha;
        for (int i = 0; i < cnt - 1; i++) {
            va(L[i], nrm, cols[i], 0f);
            va(pts[i], nrm, cols[i], alph[i]);
            va(pts[i + 1], nrm, cols[i + 1], alph[i + 1]);
            va(L[i + 1], nrm, cols[i + 1], 0f);
            va(pts[i], nrm, cols[i], alph[i]);
            va(R[i], nrm, cols[i], 0f);
            va(R[i + 1], nrm, cols[i + 1], 0f);
            va(pts[i + 1], nrm, cols[i + 1], alph[i + 1]);
        }
        glow.alpha = old;
    }

    private void va(Vec3d p, Vec3d n, float[] c, float al) {
        glow.alpha = al;
        glow.v(p, n, c, 1f);
    }

    /** เปลวหนึ่งสาย: จุด pts, ครึ่งกว้างตามจุด, alpha ตามจุด, สีตามความยาว */
    private void flameStrip(Vec3d[] pts, double[] hw, Vec3d nrm, float[] alph, double heat) {
        float[][] cols = new float[pts.length][];
        for (int i = 0; i < pts.length; i++) {
            double u = i / (pts.length - 1.0);
            cols[i] = flameCol(Math.max(0.0, u - 0.25 * (heat - 0.5)));
        }
        softStrip(pts, hw, nrm, cols, alph);
    }

    private void ringStrip(Vec3d c, double rBase, double hw, int seg, boolean pit, float[] col, float al, double clock, double flick) {
        Vec3d[] ps = new Vec3d[seg + 1];
        double[] ww = new double[seg + 1];
        float[][] cc = new float[seg + 1][];
        float[] aa = new float[seg + 1];
        for (int i = 0; i <= seg; i++) {
            double ang = 2 * Math.PI * (i % seg) / seg;
            double r = pit ? PhoenixTimeline.pitRadius(0, ang) + rBase : rBase;
            ps[i] = c.add(Math.cos(ang) * r, 0, Math.sin(ang) * r);
            ww[i] = hw;
            cc[i] = col;
            aa[i] = (float) (al * (1.0 - flick + flick * (0.5 + 0.5 * Math.sin(clock * 0.31 + ang * 5.0))));
        }
        softStrip(ps, ww, UP, cc, aa);
    }

    // ------------------------------------------------------------------ รอยร้าว

    private void drawCracks(CrackNet net, Vec3d c, double growth, double inten, double clock) {
        if (growth <= 0.001 || inten <= 0.01) return;
        double lim = growth * net.R;
        double y = c.y + 0.07;
        for (int li = 0; li < net.pts.size(); li++) {
            double[][] p = net.pts.get(li);
            double[] r = net.rad.get(li);
            double ws = net.width.get(li);
            List<Vec3d> vis = new ArrayList<>();
            List<Double> rr = new ArrayList<>();
            for (int k = 0; k < p.length; k++) {
                if (r[k] <= lim) {
                    vis.add(new Vec3d(c.x + p[k][0], y, c.z + p[k][1]));
                    rr.add(r[k]);
                } else {
                    if (k > 0 && r[k] > r[k - 1] && r[k - 1] <= lim) {
                        double f = (lim - r[k - 1]) / (r[k] - r[k - 1]);
                        vis.add(new Vec3d(c.x + p[k - 1][0] + (p[k][0] - p[k - 1][0]) * f, y, c.z + p[k - 1][1] + (p[k][1] - p[k - 1][1]) * f));
                        rr.add(lim);
                    }
                    break;
                }
            }
            int n = vis.size();
            if (n < 2) continue;
            Vec3d[] pts = vis.toArray(new Vec3d[0]);
            double[] hwW = new double[n], hwC = new double[n];
            float[][] cw = new float[n][], cc = new float[n][];
            float[] aw = new float[n], ac = new float[n];
            for (int k = 0; k < n; k++) {
                double fl = 0.78 + 0.22 * Math.sin(clock * 0.23 + k * 0.9 + li * 1.7);
                double edge = 1.0 - 0.55 * (rr.get(k) / net.R);
                double tip = k == n - 1 ? 0.15 : (k == n - 2 ? 0.55 : 1.0);
                if (growth >= 0.999) tip = 1.0;
                hwW[k] = 0.30 * ws;
                hwC[k] = 0.085 * ws;
                cw[k] = mix(EMBER, CRIMSON, rr.get(k) / net.R);
                cc[k] = mix(HOT, FLAME, rr.get(k) / net.R);
                aw[k] = (float) (inten * 0.34 * fl * edge * tip);
                ac[k] = (float) (inten * 0.95 * fl * edge * tip);
            }
            softStrip(pts, hwW, UP, cw, aw);
            softStrip(pts, hwC, UP, cc, ac);
        }
    }

    // ------------------------------------------------------------------ สะเก็ดไฟลอยขึ้น (ไม่มีสถานะ: คำนวณจากเวลา)

    private void embers(Vec3d base, double radius, double height, int n, double clock, double a, double speed, double seed, double size) {
        if (a <= 0.01) return;
        for (int i = 0; i < n; i++) {
            double u0 = hash(i + seed), u1 = hash(i * 1.7 + 3.1 + seed), u2 = hash(i * 2.3 + 7.7 + seed), u3 = hash(i * 0.9 + 1.3 + seed);
            double ang = u0 * 2 * Math.PI, rad = radius * Math.sqrt(u1);
            double cyc = frac(clock * speed * (0.6 + 0.8 * u2) / height + u3);
            double sway = 0.5 * Math.sin(clock * 0.07 + i) * cyc;
            Vec3d p = new Vec3d(base.x + Math.cos(ang) * rad * (1 + 0.4 * cyc) + sway,
                    base.y + cyc * height,
                    base.z + Math.sin(ang) * rad * (1 + 0.4 * cyc) + Math.cos(clock * 0.06 + i) * 0.4 * cyc);
            double al = a * Math.sin(Math.PI * cyc) * (0.65 + 0.35 * Math.sin(clock * 0.5 + i * 3.1));
            spr(p, size * (0.6 + 0.8 * u2) * (1 - 0.5 * cyc), (float) al, cyc < 0.55 ? WARM : mix(WARM, CRIMSON, (cyc - 0.55) * 1.6));
        }
    }

    /** เสาไฟพวยพุ่งจากพื้นขึ้นฟ้า (เปลวนุ่มหลายสายหันเข้ากล้อง) */
    private void spout(View v, Vec3d base, double height, int n, double clock, double alpha, double spread, double width) {
        if (alpha <= 0.01) return;
        for (int k = 0; k < n; k++) {
            int N = 14;
            double ph = k * 1.31, ang = ph * 2.1;
            Vec3d[] ps = new Vec3d[N];
            double[] hw = new double[N];
            float[] aa = new float[N];
            Vec3d off = new Vec3d(Math.cos(ang) * spread * (0.3 + 0.7 * hash(k)), 0, Math.sin(ang) * spread * (0.3 + 0.7 * hash(k)));
            for (int i = 0; i < N; i++) {
                double u = i / (N - 1.0);
                double sway = Math.sin(clock * 0.16 + u * 4.0 + ph) * 0.5 * u * u * (1 + spread * 0.1);
                ps[i] = base.add(off.multiply(1.0 - 0.4 * u)).add(sway, height * u * (0.7 + 0.3 * hash(k + 5)), Math.cos(clock * 0.13 + u * 3.3 + ph) * 0.4 * u * u);
                hw[i] = width * Math.sin(Math.PI * Math.min(1.0, u * 0.85 + 0.12)) * (1.0 - 0.45 * u);
                aa[i] = (float) (alpha * 0.9 * Math.pow(1.0 - u, 1.1));
            }
            flameStrip(ps, hw, camNormal(v, ps[N / 2]), aa, 0.5);
        }
    }

    // ------------------------------------------------------------------ ท่าของกระบี่

    private static Vec3d ortho(Vec3d w, Vec3d a) {
        Vec3d r = w.subtract(a.multiply(a.dotProduct(w)));
        if (r.lengthSquared() < 1.0e-6) {
            r = a.crossProduct(Math.abs(a.y) < 0.9 ? UP : new Vec3d(1, 0, 0));
        }
        return unit(r);
    }

    private static Vec3d rotY(Vec3d w, double ang) {
        double c = Math.cos(ang), s = Math.sin(ang);
        return new Vec3d(w.x * c - w.z * s, 0, w.x * s + w.z * c);
    }

    /** เส้นทางบิน K ครั้งที่ 2 (อยู่ในระนาบตั้งที่ผ่านหลุมกับจุดปัก) */
    static final class Flight {
        final Vec3d g0, A, G, H, W0, Wf;
        final double hd, alpha, beta0, ang0, dAng, hdist, dy;

        Flight(View v) {
            Vec3d S = v.site, P = v.plant;
            g0 = S.add(0, PhoenixTimeline.READY_H, 0);
            double dx = P.x - S.x, dz = P.z - S.z;
            hd = Math.hypot(dx, dz);
            H = hd < 0.5 ? new Vec3d(-v.cdx, 0, -v.cdz) : new Vec3d(dx / hd, 0, dz / hd);
            double apexY = Math.max(S.y, P.y) + PhoenixTimeline.APEX_H;
            A = new Vec3d(S.x + dx * 0.45, apexY, S.z + dz * 0.45);
            G = new Vec3d(P.x, P.y - PhoenixTimeline.SINK + PhoenixTimeline.BLADE_LEN, P.z);
            W0 = new Vec3d(v.cdz, 0, -v.cdx);
            Vec3d wf = new Vec3d(H.z, 0, -H.x);
            if (wf.dotProduct(W0) < 0) wf = wf.multiply(-1);
            Wf = wf;
            alpha = Math.atan2(hd * 0.45, A.y - (g0.y + 1.6));
            hdist = hd * 0.55;
            dy = Math.max(1.0, A.y - G.y);
            beta0 = betaTan(0.04);
            ang0 = Math.atan2(W0.z, W0.x);
            dAng = wrap(Math.atan2(Wf.z, Wf.x) - ang0);
        }

        double betaTan(double u) {
            return Math.atan2(6.0 * u * (1.0 - u) * hdist, 1.8 * Math.pow(Math.max(u, 1.0e-4), 0.8) * dy);
        }

        Vec3d pos(double t) {
            final double WR = PhoenixTimeline.WRENCH, UE = PhoenixTimeline.UP_END, FE = PhoenixTimeline.FLIP_END, IM = PhoenixTimeline.IMPACT;
            Vec3d p1 = g0.add(0, 1.6, 0);
            if (t < WR) return g0.add(0, 1.6 * sm(t / WR), 0);
            if (t < UE) {
                double u = (t - WR) / (UE - WR);
                return lerp(p1, A, 1 - (1 - u) * (1 - u));
            }
            if (t < FE) {
                double u = (t - UE) / (FE - UE);
                return A.add(0, 0.9 * Math.sin(Math.PI * u), 0);
            }
            double u = Math.min(1.0, (t - FE) / (IM - FE));
            double he = u * u * (3 - 2 * u), ve = Math.pow(u, 1.8);
            return new Vec3d(A.x + (G.x - A.x) * he, A.y + (G.y - A.y) * ve, A.z + (G.z - A.z) * he);
        }

        double theta(double t) {
            final double WR = PhoenixTimeline.WRENCH, UE = PhoenixTimeline.UP_END, FE = PhoenixTimeline.FLIP_END, IM = PhoenixTimeline.IMPACT;
            if (t < WR) return 0.0;
            if (t < UE) return (Math.PI - alpha) * sm((t - WR - 2) / 14.0);
            if (t < FE) return lerp(Math.PI - alpha, 2 * Math.PI + beta0, sm((t - UE) / (FE - UE)));
            double u = Math.min(1.0, (t - FE) / (IM - FE));
            return 2 * Math.PI + (u < 0.04 ? beta0 : betaTan(u));
        }

        Pose pose(double t) {
            Pose p = new Pose();
            p.o = pos(t);
            double th = theta(t);
            p.a = DOWN.multiply(Math.cos(th)).add(H.multiply(Math.sin(th)));
            double ang = ang0 + dAng * sm(t / 24.0);
            p.w = ortho(new Vec3d(Math.cos(ang), 0, Math.sin(ang)), p.a);
            if (t < PhoenixTimeline.WRENCH) {
                double amp = 0.05 + 0.14 * sm(t / PhoenixTimeline.WRENCH);
                p.o = p.o.add(Math.sin(t * 5.1) * amp, Math.sin(t * 6.3 + 1) * amp * 0.6, Math.cos(t * 4.7) * amp);
            }
            p.wingFire = (float) sm((t - (PhoenixTimeline.UP_END - 6)) / 10.0);
            return p;
        }
    }

    private Pose risePose(View v, double t) {
        if (t < PhoenixTimeline.EMERGE_START - 2) return null;
        Pose p = new Pose();
        double e = sm((t - PhoenixTimeline.EMERGE_START) / (PhoenixTimeline.EMERGE_END - PhoenixTimeline.EMERGE_START));
        double h = PhoenixTimeline.HIDDEN_H + (PhoenixTimeline.READY_H - PhoenixTimeline.HIDDEN_H) * e;
        p.o = v.site.add(0, h, 0);
        p.a = DOWN;
        p.w = new Vec3d(v.cdz, 0, -v.cdx);
        p.unfurl = (float) sm((t - PhoenixTimeline.UNFURL_START) / (PhoenixTimeline.UNFURL_END - PhoenixTimeline.UNFURL_START));
        p.heat = (float) lerp(0.25, 0.85, e);
        p.glow = (float) sm((t - PhoenixTimeline.IGNITE_START) / (PhoenixTimeline.RISE_TOTAL - PhoenixTimeline.IGNITE_START));
        p.wingFire = (float) (0.45 * sm((t - PhoenixTimeline.UNFURL_START - 10) / 40.0));
        return p;
    }

    private Pose readyPose(View v) {
        Pose p = new Pose();
        p.o = v.site.add(0, PhoenixTimeline.READY_H + 0.04 * Math.sin(v.clock * 0.11), 0);
        p.a = DOWN;
        p.w = new Vec3d(v.cdz, 0, -v.cdx);
        p.heat = (float) (0.9 + 0.1 * Math.sin(v.clock * 0.09));
        p.wingFire = 0.45f;
        return p;
    }

    private Pose plantedPose(View v, double t) {
        Flight f = new Flight(v);
        Pose p = new Pose();
        double rec = 0.45 * Math.exp(-t / 4.0) * Math.cos(t * 1.4);
        p.o = f.G.add(Math.sin(t * 1.9) * 0.05 * Math.exp(-t / 9.0), rec, 0);
        p.a = DOWN;
        p.w = f.Wf;
        p.heat = 1f;
        p.wingFire = (float) (0.55 + 0.25 * Math.exp(-t / 30.0));
        return p;
    }

    private Pose retrievePose(View v, double t) {
        Pose p = new Pose();
        Vec3d base;
        Vec3d wBase;
        if (v.param == 1) {
            Flight f = new Flight(v);
            base = f.G;
            wBase = f.Wf;
        } else {
            base = v.site.add(0, PhoenixTimeline.READY_H, 0);
            wBase = new Vec3d(v.cdz, 0, -v.cdx);
        }
        double lift = 1.5 * sm(t / 20.0) + 3.2 * sm((t - 14) / 50.0);
        double shake = t < 18 ? 0.07 * Math.sin(t * 4.3) * (1 - t / 18.0) : 0.0;
        p.o = base.add(shake, lift, shake * 0.7);
        p.a = DOWN;
        p.w = rotY(wBase, sm(t / 70.0) * Math.PI * 2.5);
        p.heat = 1f;
        p.glow = 1f;
        p.wingFire = 0.7f;
        p.alpha = (float) (1.0 - sm((t - 46) / 26.0));
        return p;
    }

    // ------------------------------------------------------------------ ชิ้นส่วน VFX

    /** ปีกไฟแผ่ออกสองข้างของการ์ด (แผ่นเปลวนุ่ม 7 สายต่อข้าง) */
    private void wingFire(View v, Vec3d o, Vec3d a, Vec3d w, double clock, float inten) {
        if (inten <= 0.01f) return;
        for (int sd = -1; sd <= 1; sd += 2) {
            for (int i = 0; i < 7; i++) {
                double f = i / 6.0;
                double gam = Math.toRadians(-8 + 78 * f);
                Vec3d dir = unit(w.multiply(sd * Math.cos(gam)).subtract(a.multiply(Math.sin(gam))));
                double len = (2.3 + 1.5 * Math.sin(Math.PI * (0.18 + 0.7 * (1 - Math.abs(f - 0.4))))) * (0.9 + 0.1 * Math.sin(clock * 0.2 + i));
                int N = 12;
                Vec3d[] ps = new Vec3d[N];
                double[] hw = new double[N];
                float[] aa = new float[N];
                Vec3d start = o.add(w.multiply(sd * 0.18)).subtract(a.multiply(0.05));
                for (int k = 0; k < N; k++) {
                    double u = k / (N - 1.0);
                    double bend = -0.5 * u * u;
                    double flick = Math.sin(clock * 0.19 + u * 5.0 + i * 1.3 + sd) * 0.12 * u;
                    ps[k] = start.add(dir.multiply(len * u)).add(a.multiply(-bend * 0.9 + flick)).add(unit(a.crossProduct(w)).multiply(Math.sin(clock * 0.13 + i + u * 3.0) * 0.12 * u));
                    hw[k] = 0.27 * Math.sin(Math.PI * Math.min(1.0, u * 0.9 + 0.1)) * (1.0 - 0.55 * u);
                    aa[k] = (float) (inten * 0.62 * Math.pow(1.0 - u, 1.0));
                }
                flameStrip(ps, hw, camNormal(v, ps[N / 2]), aa, 0.7);
            }
        }
    }

    private void emitSword(View v, Pose p) {
        PhoenixSwordModel.build(solid, p.o, p.a, p.w, 1.0, v.clock, p.heat, p.unfurl);
        if (p.glow > 0.01f) PhoenixSwordModel.glow(glow, p.o, p.a, p.w, 1.0, v.clock, p.glow);
        wingFire(v, p.o, p.a, p.w, v.clock, p.wingFire * p.alpha);
        swordAlpha = p.alpha;
        swordCenter = p.o.add(p.a.multiply(1.3));
        if (p.glow > 0.05f) {
            spr(swordCenter, 4.2, (float) (0.20 * p.glow * p.alpha * (0.85 + 0.15 * Math.sin(v.clock * 0.2))), WARM);
        }
    }

    /** ฟื้นพื้นที่หลุม: รอยร้าว + ขอบหลุมเรืองแดง + ลาวาก้นหลุม + สะเก็ดไฟลอยขึ้น */
    private void pitFx(View v, double grow, double inten, double split, double fade) {
        if (fade <= 0.01) return;
        if (v.cache.pit == null) v.cache.pit = new CrackNet(v.seed, 16.0, 11);
        drawCracks(v.cache.pit, v.site, grow, inten * fade, v.clock);
        if (split <= 0.001) return;
        double pul = 0.85 + 0.15 * Math.sin(v.clock * 0.17);
        ringStrip(v.site.add(0, 0.08, 0), -0.1, 0.45, 56, true, EMBER, (float) (0.85 * split * fade * pul), v.clock, 0.35);
        ringStrip(v.site.add(0, 0.09, 0), -0.25, 0.14, 56, true, HOT, (float) (0.75 * split * fade * pul), v.clock, 0.4);
        flat(new Vec3d(v.site.x, v.site.y - 3.0, v.site.z), 3.4, (float) (0.62 * split * fade * pul), LAVA);
        spr(v.site.add(0, 1.5, 0), 3.6, (float) (0.22 * split * fade * pul), LAVA);
        embers(v.site.add(0, -2.8, 0), 2.1, 10.0, 26, v.clock, 0.95 * split * fade, 0.10, 3.0, 0.20);
    }

    /** กระบี่โผล่ขึ้นพร้อมก้อนไฟที่ด้ามรอบปาก */
    private void hitFx(View v, double t) {
        if (v.cache.hit == null) v.cache.hit = new CrackNet(v.seed * 31 + 7, 17.0, 12);
        double grow = sm(t / 14.0);
        double inten = lerp(1.0, 0.5, sm(t / 70.0)) * (0.88 + 0.12 * Math.sin(v.clock * 0.13));
        drawCracks(v.cache.hit, v.plant, grow, inten, v.clock);
    }

    // ------------------------------------------------------------------ แต่ละเฟส

    void build(View v) {
        solid.clear();
        glow.clear();
        sprites.clear();
        solid.twoSided = false;
        glow.twoSided = true;
        swordAlpha = 1f;
        swordCenter = null;
        switch (v.phase) {
            case PhoenixTimeline.RISE -> buildRise(v);
            case PhoenixTimeline.READY -> buildReady(v);
            case PhoenixTimeline.LAUNCH -> buildLaunch(v);
            case PhoenixTimeline.PLANTED -> buildPlanted(v);
            case PhoenixTimeline.RETRIEVE -> buildRetrieve(v);
            default -> { }
        }
    }

    private void buildRise(View v) {
        double t = v.t;
        double grow = sm(t / PhoenixTimeline.CRACK_END);
        double split = sm((t - PhoenixTimeline.SPLIT_START) / (PhoenixTimeline.SPLIT_END - PhoenixTimeline.SPLIT_START));
        pitFx(v, grow, sm(t / 12.0), split, 1.0);
        // แฟลชตอนพื้นแยก
        double fk = t - PhoenixTimeline.SPLIT_START;
        if (fk >= 0 && fk < 12) spr(v.site.add(0, 1.2, 0), 8.0 * (1 - fk / 12.0) + 2.0, (float) (0.7 * (1 - fk / 12.0)), HOT);
        // ไฟพุ่งจากรอยแยกตอนเริ่มโผล่
        double sk = sm((t - PhoenixTimeline.EMERGE_START) / 20.0) * (1.0 - sm((t - PhoenixTimeline.UNFURL_END) / 14.0));
        spout(v, v.site.add(0, -2.5, 0), 6.0, 5, v.clock, 0.55 * sk, 1.4, 0.55);
        Pose p = risePose(v, t);
        if (p != null) emitSword(v, p);
        // ไอร้อนก่อนโผล่: แสงวูบที่ปากหลุม
        spr(v.site.add(0, 0.6, 0), 5.0, (float) (0.28 * split), LAVA);
    }

    private void buildReady(View v) {
        pitFx(v, 1.0, 0.82 + 0.12 * Math.sin(v.clock * 0.1), 1.0, 1.0);
        emitSword(v, readyPose(v));
        spout(v, v.site.add(0, -2.5, 0), 5.0, 4, v.clock, 0.35, 1.2, 0.5);
    }

    private void buildLaunch(View v) {
        double t = v.t;
        pitFx(v, 1.0, 0.8, 1.0, 1.0);
        Flight f = new Flight(v);
        // ชักออกจากหลุม: ไฟระเบิดขึ้นจากปาก + วงคลื่นบนพื้น
        double wk = t - (PhoenixTimeline.WRENCH - 3);
        if (wk >= 0 && wk < 26) {
            double k = wk / 26.0;
            spr(v.site.add(0, 1.8, 0), 9.0 * (1 - k) + 2.0, (float) (0.9 * (1 - k)), HOT);
            double rr = 1.0 + wk * 0.55;
            ringStrip(v.site.add(0, 0.18, 0), rr, 0.45 + 0.02 * wk, 56, false, FLAME, (float) (0.85 * (1 - k) * (1 - k)), v.clock, 0.0);
            spout(v, v.site, 11.0, 7, v.clock, 0.9 * (1 - k), 1.9, 0.75);
        }
        // รอยไฟลากหลังกระบี่ (สุ่มตำแหน่งย้อนหลังตามสูตรเดียวกับท่า)
        if (t > PhoenixTimeline.WRENCH - 2) {
            int n = 26;
            Vec3d[] pts = new Vec3d[n];
            double[] hw = new double[n];
            float[] aa = new float[n];
            Vec3d tail = f.pos(t);
            for (int k = 0; k < n; k++) {
                double tk = Math.max(PhoenixTimeline.WRENCH - 2, t - k * 0.9);
                Pose pk = f.pose(tk);
                pts[k] = pk.o.add(pk.a.multiply(-0.4 - 0.6 * k * 0.04));
                double u = k / (n - 1.0);
                hw[k] = (0.75 - 0.6 * u) * (t < PhoenixTimeline.UP_END ? 1.0 : 1.15);
                aa[k] = (float) (0.85 * Math.pow(1.0 - u, 1.3) * sm((t - PhoenixTimeline.WRENCH + 2) / 4.0));
            }
            flameStrip(pts, hw, camNormal(v, pts[n / 2]), aa, 0.5);
            Vec3d[] pts2 = new Vec3d[n];
            double[] hw2 = new double[n];
            float[] aa2 = new float[n];
            for (int k = 0; k < n; k++) {
                pts2[k] = pts[k];
                hw2[k] = hw[k] * 2.3;
                aa2[k] = aa[k] * 0.28f;
            }
            flameStrip(pts2, hw2, camNormal(v, pts[n / 2]), aa2, 0.3);
            spr(tail, 6.0, (float) (0.35 * sm((t - PhoenixTimeline.WRENCH) / 6.0)), WARM);
        }
        // เงาเตือนบนพื้นจุดปักตอนดิ่งลง
        double dk = sm((t - PhoenixTimeline.FLIP_END) / (PhoenixTimeline.IMPACT - PhoenixTimeline.FLIP_END));
        if (dk > 0.01) {
            flat(v.plant.add(0, 0.12, 0), 4.0 + 8.0 * dk, (float) (0.55 * dk), LAVA);
            ringStrip(v.plant.add(0, 0.14, 0), 3.8 - 2.0 * dk, 0.16 + 0.1 * dk, 48, false, FLAME, (float) (0.6 * dk), v.clock, 0.2);
        }
        emitSword(v, f.pose(t));
    }

    private void buildPlanted(View v) {
        double t = v.t;
        pitFx(v, 1.0, 0.55, 1.0, 1.0);
        hitFx(v, t);
        Vec3d P = v.plant;
        // แฟลชแรงกระแทก
        if (t < 16) {
            double k = t / 16.0;
            spr(P.add(0, 1.6, 0), 20.0 * (1 - k) + 3.0, (float) (1.0 * (1 - k) * (1 - k)), HOT);
        }
        // วงคลื่นไฟบนพื้น 3 ชั้น
        for (int j = 0; j < 3; j++) {
            double age = t - j * 3.0;
            if (age < 0 || age > 22) continue;
            double k = age / 22.0;
            double r = 1.4 + age * 1.15;
            ringStrip(P.add(0, 0.16, 0), r, 0.55 + age * 0.09, 64, false, j == 0 ? HOT : (j == 1 ? FLAME : EMBER), (float) (0.95 * (1 - k) * (1 - k)), v.clock, 0.0);
        }
        flat(P.add(0, 0.1, 0), 12.0 * sm(t / 8.0) + 4.0, (float) (0.5 * (1.0 - sm(t / 50.0)) + 0.18), LAVA);
        // เสาไฟพุ่งจากรอยกระแทก
        double pk = 1.0 - sm(t / 38.0);
        spout(v, P, 12.0 * (0.5 + 0.5 * pk), 9, v.clock, 0.95 * pk, 2.0, 0.8);
        // นกเพลิงลอยขึ้นจากรอยกระแทกแล้วสลาย
        double life = (t - 4.0) / (PhoenixTimeline.IMPACT_FX - 4.0);
        if (life > 0 && life < 1) spirit(v, P, life);
        // เผาไหม้ค้างต่อเนื่อง
        double burn = 0.8 + 0.2 * Math.sin(v.clock * 0.12);
        embers(P.add(0, 0.3, 0), 1.9, 7.5, 30, v.clock, 0.85 * sm(t / 10.0), 0.09, 9.0, 0.19);
        flat(P.add(0, 0.12, 0), 4.6, (float) (0.32 * burn), LAVA);
        emitSword(v, plantedPose(v, t));
    }

    private void buildRetrieve(View v) {
        double t = v.t;
        double fade = 1.0 - sm((t - 8) / 52.0);
        pitFx(v, 1.0, 0.55 * fade, 1.0, fade);
        if (v.param == 1) {
            if (v.cache.hit == null) v.cache.hit = new CrackNet(v.seed * 31 + 7, 17.0, 12);
            drawCracks(v.cache.hit, v.plant, 1.0, 0.5 * fade, v.clock);
            embers(v.plant.add(0, 0.3, 0), 1.9, 7.5, 26, v.clock, 0.8 * fade, 0.09, 9.0, 0.19);
        }
        Pose p = retrievePose(v, t);
        // เกลียวไฟพันตัวกระบี่
        double hk = sm((t - 12) / 8.0) * (1.0 - sm((t - 54) / 14.0));
        if (hk > 0.01) helix(v, p.o, p.a, hk);
        // ฟ้าผ่าแสงรอบด้ามตอนเริ่มสลาย
        double dk = sm((t - 44) / 6.0) * (1.0 - sm((t - 70) / 8.0));
        if (dk > 0.01) spr(p.o.add(p.a.multiply(1.2)), 6.0, (float) (0.5 * dk), HOT);
        emitSword(v, p);
        // สะเก็ดไฟไหลเข้ามือผู้เล่น
        if (v.hand != null) emberFlow(v, p, t);
    }

    private void helix(View v, Vec3d o, Vec3d a, double alpha) {
        Vec3d e1 = unit(a.crossProduct(Math.abs(a.y) < 0.9 ? UP : new Vec3d(1, 0, 0)));
        Vec3d e2 = unit(a.crossProduct(e1));
        double L = PhoenixTimeline.BLADE_LEN + 1.8;
        for (int s = 0; s < 3; s++) {
            int N = 44;
            Vec3d[] ps = new Vec3d[N];
            double[] hw = new double[N];
            float[] aa = new float[N];
            for (int i = 0; i < N; i++) {
                double u = i / (N - 1.0);
                double ang = s * 2 * Math.PI / 3 + v.clock * 0.22 + u * Math.PI * 5.0;
                double r = 0.85 * (1.0 - 0.25 * u) + 0.08 * Math.sin(u * 9 + v.clock * 0.2);
                ps[i] = o.add(a.multiply(-1.3 + L * u)).add(e1.multiply(Math.cos(ang) * r)).add(e2.multiply(Math.sin(ang) * r));
                hw[i] = 0.17 * Math.sin(Math.PI * Math.min(1.0, u * 0.92 + 0.06));
                aa[i] = (float) (alpha * 0.9 * Math.sin(Math.PI * u));
            }
            flameStrip(ps, hw, camNormal(v, ps[N / 2]), aa, 0.8);
        }
    }

    private void emberFlow(View v, Pose p, double t) {
        final int M = 64;
        for (int k = 0; k < M; k++) {
            double ts = 34 + 30 * hash(k * 1.3), dur = 18 + 10 * hash(k * 2.1 + 4);
            double tau = (t - ts) / dur;
            if (tau < 0 || tau > 1) continue;
            Vec3d start = p.o.add(p.a.multiply(-1.2 + 4.9 * hash(k * 3.7 + 1)));
            Vec3d ctrl = lerp(start, v.hand, 0.5).add((hash(k + 11) - 0.5) * 4.0, 2.5 + 2.5 * hash(k + 17), (hash(k + 23) - 0.5) * 4.0);
            double e = sm(tau);
            Vec3d q0 = lerp(start, ctrl, e), q1 = lerp(ctrl, v.hand, e);
            Vec3d pos = lerp(q0, q1, e);
            double al = Math.pow(Math.sin(Math.PI * tau), 0.6) * 0.95;
            spr(pos, 0.26 * (1 - 0.5 * tau), (float) al, tau < 0.7 ? WARM : mix(WARM, HOT, (tau - 0.7) / 0.3));
        }
        double bk = sm((t - 60) / 8.0) * (1.0 - sm((t - 72) / 8.0));
        if (bk > 0.01) spr(v.hand, 1.6 * bk + 0.4, (float) (0.8 * bk), HOT);
    }

    // ------------------------------------------------------------------ นกเพลิง (ลอยขึ้นจากรอยกระแทกแล้วสลาย)

    private void spirit(View v, Vec3d base, double life) {
        double env = sm(life / 0.22) * (1.0 - sm((life - 0.6) / 0.4));
        if (env <= 0.01) return;
        double s = 2.3;
        Vec3d F = new Vec3d(v.cdx, 0, v.cdz);
        Vec3d R = F.crossProduct(UP);
        double rise = 1.0 - Math.pow(1.0 - life, 2.0);
        Vec3d C = base.add(0, s * (0.8 + 9.0 * rise), 0);
        double flap = 0.55 + 0.45 * Math.sin(life * 2 * Math.PI * 1.7 + 0.4);
        Vec3d cn = camNormal(v, C);

        // ลำตัว+คอ+หัว
        Vec3d[] spine = {loc(C, R, UP, F, s, 0, 0.0, -0.45), loc(C, R, UP, F, s, 0, 0.7, -0.12), loc(C, R, UP, F, s, 0, 1.55, 0.08), loc(C, R, UP, F, s, 0, 2.35, 0.32), loc(C, R, UP, F, s, 0, 3.0, 0.62)};
        Vec3d[] sp = Mesh.smoothPath(spine, 4);
        int N = sp.length;
        double[] hw = new double[N];
        float[] aa = new float[N];
        float[][] cc = new float[N][];
        for (int i = 0; i < N; i++) {
            double u = i / (N - 1.0);
            hw[i] = s * (0.30 + 0.28 * Math.sin(Math.PI * Math.min(1.0, u * 1.05)) - 0.12 * u);
            aa[i] = (float) (env * 0.9 * (0.5 + 0.5 * Math.sin(Math.PI * Math.min(1.0, u * 0.95 + 0.04))));
            cc[i] = mix(FLAME, HOT, u);
        }
        softStrip(sp, hw, cn, cc, aa);
        // หงอน 3 เส้น
        for (int k = 0; k < 3; k++) {
            Vec3d h0 = loc(C, R, UP, F, s, 0, 3.0, 0.62);
            int M = 8;
            Vec3d[] ps = new Vec3d[M];
            double[] ww = new double[M];
            float[] a2 = new float[M];
            for (int i = 0; i < M; i++) {
                double u = i / (M - 1.0);
                ps[i] = h0.add(UP.multiply(s * 0.9 * u)).add(F.multiply(-s * (0.3 + 0.2 * k) * u)).add(R.multiply(s * (k - 1) * 0.28 * u + Math.sin(life * 18 + k + u * 4) * 0.12 * s * u));
                ww[i] = s * 0.10 * (1 - 0.7 * u);
                a2[i] = (float) (env * 0.8 * (1 - u));
            }
            flameStrip(ps, ww, cn, a2, 0.4);
        }
        // ปีก 2 ข้าง ข้างละ 9 ขนไฟ
        for (int sd = -1; sd <= 1; sd += 2) {
            Vec3d sh = loc(C, R, UP, F, s, sd * 0.35, 1.85, 0.0);
            for (int i = 0; i < 9; i++) {
                double f = i / 8.0;
                double th = (0.95 - 1.75 * f) + (flap - 0.5) * 0.95;
                double len = s * (3.4 + 2.4 * Math.sin(Math.PI * (0.15 + 0.85 * (1 - Math.abs(f - 0.35)))));
                int K = 14;
                Vec3d[] ps = new Vec3d[K];
                double[] ww = new double[K];
                float[] a3 = new float[K];
                for (int k = 0; k < K; k++) {
                    double u = k / (K - 1.0);
                    double lx = Math.cos(th) * u * len, ly = Math.sin(th) * u * len - 0.22 * u * u * len;
                    ps[k] = sh.add(R.multiply(sd * lx)).add(UP.multiply(ly)).add(F.multiply(-0.35 * u * u * len + Math.sin(life * 14 + i + u * 3) * 0.1 * s));
                    ww[k] = s * 0.30 * Math.sin(Math.PI * Math.min(1.0, u * 0.9 + 0.1)) * (1 - 0.5 * u);
                    a3[k] = (float) (env * 0.82 * Math.pow(1.0 - u, 0.9));
                }
                flameStrip(ps, ww, cn, a3, 0.6);
            }
        }
        // หางไฟ 5 สาย
        Vec3d root = loc(C, R, UP, F, s, 0, 0.0, -0.45);
        for (int k = 0; k < 5; k++) {
            int K = 14;
            Vec3d[] ps = new Vec3d[K];
            double[] ww = new double[K];
            float[] a4 = new float[K];
            double len = s * (4.0 + 2.2 * hash(k + 3));
            for (int i = 0; i < K; i++) {
                double u = i / (K - 1.0);
                ps[i] = root.add(UP.multiply(-len * u)).add(R.multiply(((k - 2) * 0.5 * u + Math.sin(life * 12 + u * 5 + k * 1.7) * 0.3 * u) * s)).add(F.multiply(-0.6 * s * u * u));
                ww[i] = s * 0.22 * Math.sin(Math.PI * Math.min(1.0, u * 0.85 + 0.1)) * (1 - 0.3 * u);
                a4[i] = (float) (env * 0.78 * Math.pow(1.0 - u, 1.1));
            }
            flameStrip(ps, ww, cn, a4, 0.5);
        }
        spr(C.add(0, s * 1.2, 0), s * 5.5, (float) (0.28 * env), WARM);
    }

    private static Vec3d loc(Vec3d c, Vec3d R, Vec3d U, Vec3d F, double s, double x, double y, double z) {
        return c.add(R.multiply(x * s)).add(U.multiply((y - 1.5) * s)).add(F.multiply(z * s));
    }
}
