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
        /** ไม่วาดรอยร้าวช่วงที่อยู่ใกล้กว่านี้ (ในปากหลุม — ไม่ให้ลอยเหนือหลุมที่ขุดแล้ว) */
        double rMin = 0.0;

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
        CrackNet pit, hit, strike;
        /** ก้อนดินที่จำลองฟิสิกส์ไว้แล้ว: หลุมตอนเรียกกระบี่ / หลุมกระแทกตอนปักพื้น */
        PhoenixEarth.Data earth, crater;
        /** สีดินที่ renderer สุ่มจากโลกแล้ว (ครั้งเดียวต่อรอบ) */
        float[][] soil;
        float[] cover;
        boolean soilDone;
    }

    static final class View {
        int phase, param;
        /** tick ในเฟสนี้ (รวมเศษเฟรม) / เวลาสัมบูรณ์ของ client */
        double t, clock;
        Vec3d site, plant, cam, hand, look;
        float cdx, cdz;
        long seed;
        Cache cache = new Cache();
        /** สีดินจริงของบล็อกที่ถูกขุด (ชั้น 0..3) และสีหญ้าผิวบน (null = ไม่มีหญ้า) — renderer สุ่มจากโลก, null = ใช้สีดินมาตรฐาน */
        float[][] soil;
        float[] cover;
        /** แสงโลกที่จุดนั้น 0..1 (กลางคืน/ในถ้ำ = มืด) */
        float light = 1f;
        /** ความสูงพื้นจริง (x,z) → y ผิวดิน; null = ถือว่าพื้นราบที่ระดับ site/plant */
        PhoenixEarth.Ground ground;
    }

    static final class Pose {
        Vec3d o, a, w;
        float heat = 1f, unfurl = 1f, glow = 1f, alpha = 1f, wingFire = 0f;
        double scale = 1.0;
    }

    // ------------------------------------------------------------------ ผลลัพธ์

    final Mesh solid = new Mesh();
    final Mesh glow = new Mesh();
    /** ก้อนดิน (ทึบ แสงกลางวัน) / รอยดำบนพื้น (โปร่งแสงปกติ) / ฝุ่น (สไปรต์โปร่งแสงปกติ ไม่ใช่แสงบวก) */
    final Mesh dirt = new Mesh();
    final Mesh decal = new Mesh();
    final List<Spr> dust = new ArrayList<>();
    final List<Spr> sprites = new ArrayList<>();
    private final PhoenixDig dig = new PhoenixDig(this);
    private PhoenixEarth.Ground gfn = null;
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

    void spr(Vec3d c, double size, float a, float[] col) {
        if (a <= 0.004f || size <= 0.001) return;
        sprites.add(new Spr(false, c, size, 0, Math.min(1f, a), col));
    }

    private void spr(Vec3d c, double size, double roll, float a, float[] col) {
        if (a <= 0.004f || size <= 0.001) return;
        sprites.add(new Spr(false, c, size, roll, Math.min(1f, a), col));
    }

    void flat(Vec3d c, double size, float a, float[] col) {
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

    /**
     * จุดของรอยร้าวเส้นที่ li ที่โผล่แล้วตามรัศมี lim (ตัดปลายที่ยังไม่ถึงให้พอดี) — rr รับรัศมีของแต่ละจุด
     * วางตามความสูงพื้นจริงถ้ามี (ผิวดินไม่ราบ รอยร้าวจะแนบพื้น) ลอยเหนือพื้น yOff
     */
    Vec3d[] crackPts(CrackNet net, int li, Vec3d c, double lim, List<Double> rr, double yOff) {
        double[][] p = net.pts.get(li);
        double[] r = net.rad.get(li);
        List<Vec3d> vis = new ArrayList<>();
        double gc = gfn == null ? c.y : gfn.at(c.x, c.z);
        for (int k = 0; k < p.length; k++) {
            if (r[k] < net.rMin) continue;
            if (r[k] <= lim) {
                vis.add(crackAt(c, p[k][0], p[k][1], gc, yOff));
                rr.add(r[k]);
            } else {
                if (k > 0 && r[k] > r[k - 1] && r[k - 1] <= lim) {
                    double f = (lim - r[k - 1]) / (r[k] - r[k - 1]);
                    vis.add(crackAt(c, p[k - 1][0] + (p[k][0] - p[k - 1][0]) * f, p[k - 1][1] + (p[k][1] - p[k - 1][1]) * f, gc, yOff));
                    rr.add(lim);
                }
                break;
            }
        }
        return vis.toArray(new Vec3d[0]);
    }

    private Vec3d crackAt(Vec3d c, double ox, double oz, double gc, double yOff) {
        double x = c.x + ox, z = c.z + oz;
        double dy = gfn == null ? 0.0 : Math.max(-1.5, Math.min(1.5, gfn.at(x, z) - gc));
        return new Vec3d(x, c.y + dy + yOff, z);
    }

    void drawCracks(CrackNet net, Vec3d c, double growth, double inten, double clock) {
        if (growth <= 0.001 || inten <= 0.01) return;
        double lim = growth * net.R;
        for (int li = 0; li < net.pts.size(); li++) {
            double ws = net.width.get(li);
            List<Double> rr = new ArrayList<>();
            Vec3d[] pts = crackPts(net, li, c, lim, rr, 0.07);
            int n = pts.length;
            if (n < 2) continue;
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

    void embers(Vec3d base, double radius, double height, int n, double clock, double a, double speed, double seed, double size) {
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
    private void wingFire(View v, Vec3d o, Vec3d a, Vec3d w, double clock, float inten, double sc) {
        if (inten <= 0.01f) return;
        for (int sd = -1; sd <= 1; sd += 2) {
            for (int i = 0; i < 7; i++) {
                double f = i / 6.0;
                double gam = Math.toRadians(-8 + 78 * f);
                Vec3d dir = unit(w.multiply(sd * Math.cos(gam)).subtract(a.multiply(Math.sin(gam))));
                double len = sc * (2.3 + 1.5 * Math.sin(Math.PI * (0.18 + 0.7 * (1 - Math.abs(f - 0.4))))) * (0.9 + 0.1 * Math.sin(clock * 0.2 + i));
                int N = 12;
                Vec3d[] ps = new Vec3d[N];
                double[] hw = new double[N];
                float[] aa = new float[N];
                Vec3d start = o.add(w.multiply(sd * 0.18 * sc)).subtract(a.multiply(0.05 * sc));
                for (int k = 0; k < N; k++) {
                    double u = k / (N - 1.0);
                    double bend = -0.5 * u * u;
                    double flick = Math.sin(clock * 0.19 + u * 5.0 + i * 1.3 + sd) * 0.12 * u;
                    ps[k] = start.add(dir.multiply(len * u)).add(a.multiply((-bend * 0.9 + flick) * sc)).add(unit(a.crossProduct(w)).multiply(Math.sin(clock * 0.13 + i + u * 3.0) * 0.12 * u * sc));
                    hw[k] = 0.27 * sc * Math.sin(Math.PI * Math.min(1.0, u * 0.9 + 0.1)) * (1.0 - 0.55 * u);
                    aa[k] = (float) (inten * 0.62 * Math.pow(1.0 - u, 1.0));
                }
                flameStrip(ps, hw, camNormal(v, ps[N / 2]), aa, 0.7);
            }
        }
    }

    private void emitSword(View v, Pose p) {
        PhoenixSwordModel.build(solid, p.o, p.a, p.w, p.scale, v.clock, p.heat, p.unfurl);
        if (p.glow > 0.01f) PhoenixSwordModel.glow(glow, p.o, p.a, p.w, p.scale, v.clock, p.glow);
        wingFire(v, p.o, p.a, p.w, v.clock, p.wingFire * p.alpha, p.scale);
        swordAlpha = p.alpha;
        swordCenter = p.o.add(p.a.multiply(1.3 * p.scale));
        if (p.glow > 0.05f) {
            spr(swordCenter, 4.2 * p.scale, (float) (0.20 * p.glow * p.alpha * (0.85 + 0.15 * Math.sin(v.clock * 0.2))), WARM);
        }
    }

    /** สภาพหลุมที่ขุดเสร็จแล้ว: ร้าวดำ+รอยร้าวเรืองจาง รอยไหม้ กองดินรอบปากหลุม ลาวา/ควัน/สะเก็ดไฟ (fadeT >= 0 = กำลังคืนพื้น) */
    private void pitFx(View v, double inten, double fade, double fadeT) {
        dig.pitState(v, fade, fadeT, inten);
    }

    /** รอยร้าวรอบจุดปัก (เว้นในหลุมกระแทก) */
    CrackNet hitNet(View v) {
        CrackNet n = new CrackNet(v.seed * 31 + 7, 12.0, 10);
        n.rMin = 3.0;
        return n;
    }

    /** กระบี่โผล่ขึ้นพร้อมก้อนไฟที่ด้ามรอบปาก */
    private void hitFx(View v, double t) {
        if (v.cache.hit == null) v.cache.hit = hitNet(v);
        double grow = sm(t / 14.0);
        double inten = lerp(1.0, 0.5, sm(t / 70.0)) * (0.88 + 0.12 * Math.sin(v.clock * 0.13));
        drawCracks(v.cache.hit, v.plant, grow, inten, v.clock);
    }

    // ------------------------------------------------------------------ แต่ละเฟส

    void build(View v) {
        solid.clear();
        glow.clear();
        dirt.clear();
        decal.clear();
        dust.clear();
        sprites.clear();
        gfn = v.ground;
        dirt.twoSided = false;
        decal.twoSided = false;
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
            case PhoenixTimeline.HELD -> buildHeld(v);
            case PhoenixTimeline.STRIKE -> buildStrike(v);
            case PhoenixTimeline.STOW -> buildStow(v);
            default -> { }
        }
        // ฝุ่นเป็นสไปรต์โปร่งแสงปกติ: วาดไกล→ใกล้ ให้ซ้อนกันถูกต้อง
        if (dust.size() > 1 && v.cam != null) {
            final Vec3d cam = v.cam;
            dust.sort((p, q) -> Double.compare(d2(q.c, cam), d2(p.c, cam)));
        }
    }

    private static double d2(Vec3d a, Vec3d b) {
        double x = a.x - b.x, y = a.y - b.y, z = a.z - b.z;
        return x * x + y * y + z * z;
    }

    private void buildRise(View v) {
        double t = v.t;
        // พื้นสั่น → ร้าวดำ → ขุดดินจริงทีละชั้น (ก้อนดิน ฝุ่น ลาวา) — ดู PhoenixDig / PhoenixEarth
        dig.rise(v, t);
        // ไฟพุ่งจากปากหลุมตอนด้ามเริ่มโผล่
        double sk = sm((t - PhoenixTimeline.EMERGE_START) / 20.0) * (1.0 - sm((t - PhoenixTimeline.UNFURL_END) / 14.0));
        spout(v, v.site.add(0, -2.5, 0), 6.0, 5, v.clock, 0.40 * sk, 1.4, 0.55);
        Pose p = risePose(v, t);
        if (p != null) emitSword(v, p);
        // ไอร้อนที่ปากหลุมเมื่อลาวาขึ้น
        spr(v.site.add(0, 0.6, 0), 5.0, (float) (0.16 * PhoenixDig.heat(t)), LAVA);
    }

    private void buildReady(View v) {
        pitFx(v, 0.82 + 0.12 * Math.sin(v.clock * 0.1), 1.0, -1.0);
        emitSword(v, readyPose(v));
        spout(v, v.site.add(0, -2.5, 0), 5.0, 4, v.clock, 0.35, 1.2, 0.5);
    }

    private void buildLaunch(View v) {
        double t = v.t;
        pitFx(v, 0.8, 1.0, -1.0);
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
        pitFx(v, 0.55, 1.0, -1.0);
        dig.impact(v, t, 1.0, -1.0);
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
        pitFx(v, 0.55, fade, v.t);
        if (v.param == 1) {
            dig.impact(v, 100.0, fade, v.t);
            if (v.cache.hit == null) v.cache.hit = hitNet(v);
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

    // ================================================================== โหมดกระบี่ในมือ + สกิลนกเพลิงพุ่งชน

    private static final double HS = PhoenixTimeline.HELD_SCALE;

    /** ทิศหน้าแนวนอนของผู้ถือ (จากทิศมอง) */
    private static Vec3d holderFwd(View v) {
        Vec3d l = v.look == null ? new Vec3d(0, 0, 1) : v.look;
        Vec3d f = new Vec3d(l.x, 0, l.z);
        return f.lengthSquared() < 1.0e-6 ? new Vec3d(0, 0, 1) : unit(f);
    }

    /** กล้องอยู่ใกล้กระบี่มาก (มุมมองบุคคลที่หนึ่ง) = ลดเปลวและแสงฟุ้งไม่ให้บังจอ */
    private static double nearFade(View v, Vec3d at) {
        if (v.cam == null) return 1.0;
        return 0.30 + 0.70 * clamp01((v.cam.distanceTo(at) - 0.8) / 1.6);
    }

    /**
     * ท่ากระบี่ในมือ: ปลายชี้หน้า-ขึ้น ใบขนานกับทิศหน้า (หัวนกหันไปข้างหน้า)
     * castT ≥ 0 และมี D = ท่าร่ายนกเพลิงพุ่งชน: ยกกระบี่ขึ้นรวมพลัง → แทงไปทิศ D ตอนปล่อยนก → ผ่อนกลับท่ารอ
     */
    private Pose heldPose(View v, double fade, double castT, Vec3d D) {
        if (v.hand == null) return null;
        Vec3d fwd = holderFwd(v);
        Vec3d right = new Vec3d(-fwd.z, 0, fwd.x);
        double bob = Math.sin(v.clock * 0.09);
        Vec3d idle = unit(fwd.multiply(0.78).add(0, 0.55 + 0.02 * bob, 0).add(right.multiply(-0.12)));
        Vec3d a = idle;
        Vec3d shift = new Vec3d(0, 0, 0);
        double psi = 0.0, bloom = 0.0;
        if (castT >= 0 && D != null) {
            int ch = PhoenixTimeline.STRIKE_CHARGE;
            Vec3d raise = unit(fwd.multiply(0.30).add(0, 0.92, 0));
            double k1 = sm(castT / 12.0), k2 = sm((castT - (ch - 7)) / 6.0), k3 = sm((castT - (ch + 10)) / 18.0);
            a = unit(lerp(idle, raise, k1));
            a = unit(lerp(a, D, k2));
            a = unit(lerp(a, idle, k3));
            psi = Math.PI * 0.5 * Math.max(0.0, k2 - k3);
            double thrust = sm((castT - (ch - 7)) / 4.0) * (1.0 - sm((castT - (ch + 2)) / 10.0));
            shift = D.multiply(0.42 * thrust);
            bloom = sm(castT / 18.0) * (1.0 - sm((castT - (ch + 14)) / 24.0));
        }
        Vec3d b = fwd.multiply(Math.cos(psi)).add(right.multiply(Math.sin(psi)));
        Pose p = new Pose();
        p.scale = HS;
        p.a = a;
        p.w = ortho(b, a);
        p.o = v.hand.add(shift).add(a.multiply(0.5 * PhoenixSwordModel.GRIP * HS));
        p.heat = (float) (0.80 + 0.14 * bloom + 0.04 * bob);
        p.unfurl = (float) (0.55 + 0.45 * Math.max(sm(fade * 1.2), bloom));
        p.wingFire = (float) (0.30 + 0.55 * bloom);
        p.glow = (float) (0.55 + 0.45 * bloom);
        p.alpha = (float) clamp01(fade);
        return p;
    }

    /** สะเก็ดไฟถูกดูดเข้าหาจุด c เป็นเกลียว (วนซ้ำ ไม่มีสถานะ) */
    private void gather(View v, Vec3d c, double R0, double strength, int n, double alpha, double size) {
        if (strength <= 0.01 || alpha <= 0.01) return;
        for (int i = 0; i < n; i++) {
            double h0 = hash(i * 1.37 + 0.5), h1 = hash(i * 2.11 + 3.3), h2 = hash(i * 0.73 + 8.1), h3 = hash(i * 3.9 + 1.9);
            double cyc = frac(v.clock * 0.05 * (0.7 + 0.6 * h1) + h2);
            double ang = h0 * 2 * Math.PI + cyc * Math.PI * 1.6;
            double el = (h3 - 0.5) * Math.PI * 0.9;
            double rr = R0 * Math.pow(1.0 - cyc, 1.25) * (0.55 + 0.45 * h1);
            Vec3d p = c.add(Math.cos(ang) * Math.cos(el) * rr, Math.sin(el) * rr, Math.sin(ang) * Math.cos(el) * rr);
            double al = alpha * strength * Math.sin(Math.PI * cyc) * (0.7 + 0.3 * Math.sin(v.clock * 0.5 + i));
            spr(p, size * (0.6 + 0.8 * h1), (float) al, cyc < 0.6 ? WARM : mix(WARM, HOT, (cyc - 0.6) / 0.4));
        }
    }

    /** สายสะเก็ดไฟไหลจาก a ไป b (ใช้เป็นสายพลังจากปลายกระบี่ไปยังนกที่กำลังก่อร่าง) */
    private void streamLine(View v, Vec3d a, Vec3d b, int n, double alpha, double size) {
        if (alpha <= 0.01) return;
        Vec3d d = b.subtract(a);
        Vec3d side = unit(d.crossProduct(UP));
        for (int i = 0; i < n; i++) {
            double h = hash(i * 1.9 + 2.2);
            double u = frac(v.clock * 0.07 * (0.8 + 0.4 * h) + i / (double) n);
            double wob = Math.sin(u * 9.0 + i + v.clock * 0.2) * 0.14 * Math.sin(Math.PI * u);
            Vec3d p = a.add(d.multiply(u)).add(side.multiply(wob)).add(0, Math.cos(u * 7.0 + i) * 0.10 * Math.sin(Math.PI * u), 0);
            spr(p, size * (0.7 + 0.6 * h), (float) (alpha * Math.sin(Math.PI * u)), u < 0.6 ? WARM : mix(WARM, HOT, (u - 0.6) / 0.4));
        }
    }

    /** วงแหวนในระนาบที่ตั้งฉากกับ D (คลื่นพลังข้างหลังนกตอนทะยาน) */
    private void ringPerp(Vec3d c, Vec3d D, double r, double hw, float[] col, float al) {
        if (al <= 0.01f) return;
        Vec3d ref = Math.abs(D.y) > 0.96 ? new Vec3d(1, 0, 0) : UP;
        Vec3d R = unit(D.crossProduct(ref));
        Vec3d U = unit(R.crossProduct(D));
        int seg = 40;
        Vec3d[] ps = new Vec3d[seg + 1];
        double[] ww = new double[seg + 1];
        float[][] cc = new float[seg + 1][];
        float[] aa = new float[seg + 1];
        for (int i = 0; i <= seg; i++) {
            double ang = 2 * Math.PI * (i % seg) / seg;
            ps[i] = c.add(R.multiply(Math.cos(ang) * r)).add(U.multiply(Math.sin(ang) * r));
            ww[i] = hw;
            cc[i] = col;
            aa[i] = al;
        }
        softStrip(ps, ww, D, cc, aa);
    }

    // ------------------------------------------------------------------ นกเพลิงบิน

    /**
     * นกเพลิงบินหัวไปทาง F: ตัวเรียวบาง คอยาว หงอนไฟลู่หลัง ปีกกางสองข้างข้างละ 9 ขนไฟ กระพือตาม flap หางไฟลากยาว
     * s = ขนาด, env = ความทึบรวม, form = กางปีก 0..1 (ตอนก่อร่าง), dive = 0..1 ตอนดิ่งเข้าเป้า (ปีกลู่หลัง)
     */
    private void flyPhoenix(View v, Vec3d C, Vec3d F, double s, double flap, double env, double form, double dive) {
        if (env <= 0.01 || s <= 0.01) return;
        Vec3d ref = Math.abs(F.y) > 0.96 ? new Vec3d(1, 0, 0) : UP;
        Vec3d R = unit(F.crossProduct(ref));
        Vec3d U = unit(R.crossProduct(F));
        Vec3d cn = camNormal(v, C);

        // ลำตัว คอ หัว
        Vec3d[] spine = {loc2(C, R, U, F, s, 0, -0.05, -1.2), loc2(C, R, U, F, s, 0, 0.0, -0.35), loc2(C, R, U, F, s, 0, 0.12, 0.5),
                loc2(C, R, U, F, s, 0, 0.30, 1.25), loc2(C, R, U, F, s, 0, 0.40, 1.85)};
        Vec3d[] sp = Mesh.smoothPath(spine, 4);
        int N = sp.length;
        double[] hw = new double[N];
        float[] aa = new float[N];
        float[][] cc = new float[N][];
        for (int i = 0; i < N; i++) {
            double u = i / (N - 1.0);
            hw[i] = s * (0.10 + 0.56 * Math.sin(Math.PI * Math.min(1.0, u * 0.95 + 0.05)) * (1.0 - 0.35 * u));
            aa[i] = (float) (env * 0.92 * (0.55 + 0.45 * Math.sin(Math.PI * Math.min(1.0, u * 0.9 + 0.08))));
            cc[i] = mix(FLAME, HOT, u);
        }
        softStrip(sp, hw, cn, cc, aa);
        // แกนลำตัวร้อนขาว (แถบแคบสว่าง) ให้เห็นเป็นตัวนกชัดกว่าขนไฟ
        double[] hw2 = new double[N];
        float[] ab = new float[N];
        float[][] cb = new float[N][];
        for (int i = 0; i < N; i++) {
            double u = i / (N - 1.0);
            hw2[i] = hw[i] * 0.42;
            ab[i] = (float) (aa[i] * 0.85);
            cb[i] = mix(HOT, FLAME, 0.15 * (1.0 - u));
        }
        softStrip(sp, hw2, cn, cb, ab);

        // หงอน 3 เส้นลู่ไปด้านหลังหัว
        Vec3d h0 = loc2(C, R, U, F, s, 0, 0.45, 1.9);
        for (int k = 0; k < 3; k++) {
            int M = 8;
            Vec3d[] ps = new Vec3d[M];
            double[] ww = new double[M];
            float[] a2 = new float[M];
            for (int i = 0; i < M; i++) {
                double u = i / (M - 1.0);
                ps[i] = h0.add(U.multiply(s * 0.45 * u)).add(F.multiply(-s * (0.8 + 0.3 * k) * u))
                        .add(R.multiply(s * (k - 1) * 0.18 * u + Math.sin(flap * 1.3 + k + u * 4) * 0.10 * s * u));
                ww[i] = s * 0.09 * (1 - 0.6 * u);
                a2[i] = (float) (env * 0.8 * (1 - u));
            }
            flameStrip(ps, ww, cn, a2, 0.4);
        }

        // ปีก: "แขนปีก" ด้านหน้ายื่นออกไปตามการกระพือ แล้วขนไฟ 9 เส้นงอกจากแขนปีกลู่ไปด้านหลัง (ยาวสุดกลางปีก)
        // ตอนดิ่งปีกลู่หลังและพับลง; เยื่อปีกเป็นแถบนุ่มกว้างตามแขนปีก
        double spread = 0.25 + 0.75 * form;
        double flapA = (0.18 + 0.62 * Math.sin(flap)) * (1.0 - dive) - 0.80 * dive;
        for (int sd = -1; sd <= 1; sd += 2) {
            Vec3d sh = loc2(C, R, U, F, s, sd * 0.28, 0.22, 0.55);
            double betaL = 0.10 + 0.45 * dive;
            double phiL = flapA * 1.25;
            Vec3d dL = unit(R.multiply(sd * Math.cos(betaL) * Math.cos(phiL)).add(U.multiply(Math.sin(phiL))).subtract(F.multiply(Math.sin(betaL))));
            double arm = s * spread * 3.2;
            for (int i = 0; i < 9; i++) {
                double f = i / 8.0;
                Vec3d root = sh.add(dL.multiply(arm * (1.0 - f))).add(U.multiply(-0.10 * arm * (1 - f) * (1 - f)));
                double kk = 0.20 + 0.76 * f;
                Vec3d d = unit(dL.multiply(1.0 - kk).subtract(F.multiply(kk * 1.1)).add(U.multiply(0.10 * Math.sin(flap + i * 0.5))));
                double len = s * spread * (1.9 + 2.6 * Math.sin(Math.PI * (0.15 + 0.85 * (1 - f)))) * (0.88 + 0.24 * hash(i * 3.1 + sd));
                int K = 14;
                Vec3d[] ps = new Vec3d[K];
                double[] ww = new double[K];
                float[] a3 = new float[K];
                for (int k = 0; k < K; k++) {
                    double u = k / (K - 1.0);
                    ps[k] = root.add(d.multiply(len * u)).add(U.multiply(-0.18 * len * u * u)).add(F.multiply(-0.30 * len * u * u))
                            .add(R.multiply(Math.sin(flap * 0.8 + i + u * 3.0) * 0.06 * len * u));
                    ww[k] = s * 0.26 * Math.sin(Math.PI * Math.min(1.0, u * 0.9 + 0.1)) * (1 - 0.5 * u);
                    a3[k] = (float) (env * 0.74 * Math.pow(1.0 - u, 0.9) * sm(u / 0.16));
                }
                flameStrip(ps, ww, cn, a3, 0.6);
            }
            // แขนปีก: เส้นสว่างแคบจากหัวไหล่ถึงปลายปีก + เยื่อปีกนุ่ม ๆ
            int K = 12;
            Vec3d[] pa = new Vec3d[K], pm = new Vec3d[K];
            double[] wa = new double[K], wm = new double[K];
            float[] aa2 = new float[K], am = new float[K];
            float[][] ca = new float[K][], cm = new float[K][];
            for (int k = 0; k < K; k++) {
                double u = k / (K - 1.0);
                pa[k] = sh.add(dL.multiply(arm * u)).add(U.multiply(-0.10 * arm * u * u));
                pm[k] = sh.add(dL.multiply(arm * 1.25 * u)).add(U.multiply(-0.12 * arm * u * u)).add(F.multiply(-0.35 * arm * u * u));
                wa[k] = s * 0.10 * (1 - 0.5 * u);
                wm[k] = s * 1.05 * spread * Math.sin(Math.PI * Math.min(1.0, u * 0.9 + 0.1)) * (1 - 0.3 * u);
                aa2[k] = (float) (env * 0.80 * (1 - 0.7 * u) * sm(u / 0.12));
                am[k] = (float) (env * 0.20 * (1 - 0.6 * u) * sm(u / 0.15));
                ca[k] = mix(HOT, FLAME, u);
                cm[k] = mix(FLAME, EMBER, u);
            }
            softStrip(pm, wm, cn, cm, am);
            softStrip(pa, wa, cn, ca, aa2);
        }

        // หางไฟลากยาว 6 สาย
        Vec3d root = loc2(C, R, U, F, s, 0, -0.05, -1.2);
        for (int k = 0; k < 6; k++) {
            int K = 16;
            Vec3d[] ps = new Vec3d[K];
            double[] ww = new double[K];
            float[] a4 = new float[K];
            double len = s * (4.0 + 2.2 * hash(k + 9));
            Vec3d dk = unit(F.multiply(-1).add(R.multiply((k - 2.5) * 0.12)).add(U.multiply(Math.sin(k * 1.3) * 0.08 - 0.05)));
            for (int i = 0; i < K; i++) {
                double u = i / (K - 1.0);
                ps[i] = root.add(dk.multiply(len * u)).add(R.multiply(Math.sin(flap * 0.6 + u * 5.0 + k * 1.7) * 0.35 * u * s))
                        .add(U.multiply(Math.cos(flap * 0.5 + u * 4.0 + k) * 0.25 * u * s));
                ww[i] = s * 0.20 * Math.sin(Math.PI * Math.min(1.0, u * 0.85 + 0.1)) * (1 - 0.3 * u);
                a4[i] = (float) (env * 0.8 * Math.pow(1.0 - u, 1.1));
            }
            flameStrip(ps, ww, cn, a4, 0.5);
        }
        spr(C, s * 6.0, (float) (0.30 * env), WARM);
        spr(h0, s * 2.2, (float) (0.70 * env), HOT);
    }

    private static Vec3d loc2(Vec3d c, Vec3d R, Vec3d U, Vec3d F, double s, double x, double y, double z) {
        return c.add(R.multiply(x * s)).add(U.multiply(y * s)).add(F.multiply(z * s));
    }

    /** ตำแหน่งนกที่ tick t ของสกิล (ก่อนปล่อย = จุดกำเนิด) */
    private static Vec3d strikePos(View v, double t) {
        double u = (t - PhoenixTimeline.STRIKE_CHARGE) / Math.max(1, v.param);
        return lerp(v.site, v.plant, PhoenixTimeline.flightFrac(u));
    }

    // ------------------------------------------------------------------ เฟสของโหมดกระบี่ในมือ

    private void buildHeld(View v) {
        double t = v.t;
        double fade = sm(t / PhoenixTimeline.DRAW_FADE);
        Pose p = heldPose(v, fade, -1.0, null);
        if (p == null) return;
        double nf = nearFade(v, p.o);
        p.wingFire *= (float) nf;
        p.glow *= (float) nf;
        emitSword(v, p);
        // ตอนกระบี่ปรากฏในมือ: สะเก็ดไฟรวมตัวเข้ามือ + แฟลชนุ่ม ๆ
        double dur = PhoenixTimeline.DRAW_FADE + 8.0;
        if (t < dur) {
            gather(v, v.hand, 1.5, 1.0 - t / dur, 28, 0.9 * nf, 0.20);
            double fk = sm((t - 6.0) / 6.0) * (1.0 - sm((t - 14.0) / 8.0));
            if (fk > 0.01) spr(v.hand, 1.3, (float) (0.7 * fk * nf), HOT);
        }
        // ไอไฟลอยขึ้นเบา ๆ จากหัวนกที่ด้าม
        embers(p.o.add(p.a.multiply(0.4 * HS)), 0.18, 1.1, 7, v.clock, 0.55 * fade * nf, 0.045, 5.0, 0.07);
    }

    private void buildStow(View v) {
        double t = v.t;
        Pose p = heldPose(v, 1.0, -1.0, null);
        if (p == null) return;
        double k = sm((t - 3.0) / 18.0);
        p.alpha = (float) (1.0 - k);
        p.unfurl = (float) (1.0 - 0.7 * k);
        double nf = nearFade(v, p.o);
        p.wingFire *= (float) (nf * (1.0 - k));
        p.glow *= (float) (nf * (1.0 - 0.5 * k));
        emitSword(v, p);
        // สะเก็ดไฟไหลจากใบกระบี่เข้าหาตัวผู้ถือ
        for (int i = 0; i < 28; i++) {
            double ts = 3.0 + 14.0 * hash(i * 1.3), dur = 9.0 + 5.0 * hash(i * 2.1 + 4);
            double tau = (t - ts) / dur;
            if (tau < 0 || tau > 1) continue;
            Vec3d start = p.o.add(p.a.multiply((-0.2 + 1.2 * hash(i * 3.7 + 1)) * HS * PhoenixSwordModel.LEN * 0.9));
            Vec3d ctrl = lerp(start, v.hand, 0.5).add((hash(i + 11) - 0.5) * 0.9, 0.4 + 0.5 * hash(i + 17), (hash(i + 23) - 0.5) * 0.9);
            double e = sm(tau);
            Vec3d pos = lerp(lerp(start, ctrl, e), lerp(ctrl, v.hand, e), e);
            spr(pos, 0.15 * (1 - 0.5 * tau), (float) (Math.pow(Math.sin(Math.PI * tau), 0.6) * 0.9 * nf), tau < 0.7 ? WARM : mix(WARM, HOT, (tau - 0.7) / 0.3));
        }
        double bk = sm((t - 14.0) / 6.0) * (1.0 - sm((t - 22.0) / 5.0));
        if (bk > 0.01) spr(v.hand, 0.9 * bk + 0.3, (float) (0.6 * bk * nf), HOT);
    }

    // ------------------------------------------------------------------ สกิล: นกเพลิงพุ่งชน

    private void buildStrike(View v) {
        double t = v.t;
        int ch = PhoenixTimeline.STRIKE_CHARGE;
        int fl = Math.max(1, v.param);
        int imp = ch + fl;
        Vec3d site = v.site, tgt = v.plant;
        Vec3d D = unit(tgt.subtract(site));
        double sc = PhoenixTimeline.STRIKE_SCALE;
        double flap = v.clock * 0.42;
        // ผิวดินใต้จุดระเบิด (v.cdx = y ของผิวดิน): ไกลเกิน 4.5 บล็อก = ระเบิดกลางอากาศ
        double gnd = v.cdx;
        boolean grounded = tgt.y - gnd < 4.5 && tgt.y - gnd > -2.0;
        Vec3d gp = new Vec3d(tgt.x, grounded ? gnd : tgt.y, tgt.z);

        // ---- กระบี่ในมือ
        Pose hp = heldPose(v, 1.0, t, D);
        Vec3d tip = null;
        double nf = 1.0;
        if (hp != null) {
            nf = nearFade(v, hp.o);
            hp.wingFire *= (float) nf;
            hp.glow *= (float) nf;
            emitSword(v, hp);
            tip = hp.o.add(hp.a.multiply(PhoenixSwordModel.LEN * HS));
        }

        if (t < ch) {
            // ---- รวมพลัง: สะเก็ดไฟถูกดูดเข้าจุดกำเนิด นกก่อร่างทีละน้อย สายพลังไหลจากปลายกระบี่
            double form = sm((t - 4.0) / (ch - 4.0));
            double sz = sc * (0.25 + 0.75 * form);
            gather(v, site, 3.9 * (0.55 + 0.45 * form), sm(t / 8.0), 72, 1.0, 0.30);
            spr(site, 3.0 + 4.0 * form, (float) (0.40 * sm(t / 10.0)), WARM);
            if (tip != null) streamLine(v, tip, site, 18, 0.85 * sm(t / 8.0) * nf, 0.17);
            flyPhoenix(v, site, D, sz, flap, sm((t - 3.0) / 9.0), form, 0.0);
            return;
        }

        if (t < imp) {
            // ---- ทะยาน: นกพุ่งตามแนวตรงไปยังเป้า ออกตัวช้าแล้วเร่ง
            double u = (t - ch) / fl;
            Vec3d pos = strikePos(v, t);
            double dive = sm((u - 0.80) / 0.20);
            // คลื่นวงแหวนตอนปล่อย
            double lk = t - ch;
            if (lk < 14) {
                double k = lk / 14.0;
                spr(site, 10.0 * (1 - k) + 2.0, (float) (0.85 * (1 - k)), HOT);
                for (int j = 0; j < 3; j++) {
                    double age = lk - j * 2.0;
                    if (age < 0 || age > 12) continue;
                    double kk = age / 12.0;
                    ringPerp(site.add(D.multiply(-0.4 * j)), D, 0.8 + age * 0.55, 0.12 + 0.02 * age, j == 0 ? HOT : FLAME, (float) (0.65 * (1 - kk) * (1 - kk)));
                }
            }
            // รอยไฟลากหลังนก
            int n = 26;
            Vec3d[] pts = new Vec3d[n], pts2 = new Vec3d[n];
            double[] hw = new double[n], hw2 = new double[n];
            float[] aa = new float[n], aa2 = new float[n];
            for (int k = 0; k < n; k++) {
                double tk = Math.max(ch, t - k * 0.8);
                Vec3d pk = strikePos(v, tk).subtract(D.multiply(3.2 + 0.05 * k));
                pts[k] = pk;
                pts2[k] = pk;
                double uu = k / (n - 1.0);
                hw[k] = sc * (0.55 - 0.42 * uu);
                hw2[k] = hw[k] * 2.4;
                aa[k] = (float) (0.55 * Math.pow(1.0 - uu, 1.3) * sm((t - ch + 1.0) / 3.0));
                aa2[k] = aa[k] * 0.16f;
            }
            Vec3d cn2 = camNormal(v, pts[n / 2]);
            flameStrip(pts, hw, cn2, aa, 0.5);
            flameStrip(pts2, hw2, cn2, aa2, 0.3);
            // ประกายไฟร่วงตามทาง
            for (int i = 0; i < 20; i++) {
                double back = 1.5 + 9.0 * hash(i * 1.7 + 3.0);
                double tk = Math.max(ch, t - back / Math.max(0.6, fl * 0.12));
                Vec3d pk = strikePos(v, tk);
                double al = (1.0 - Math.min(1.0, back / 10.5)) * 0.8;
                Vec3d off = new Vec3d((hash(i + 5.0) - 0.5) * 1.4, (hash(i + 9.0) - 0.5) * 1.4 - 0.25 * back * 0.1, (hash(i + 13.0) - 0.5) * 1.4);
                spr(pk.add(off), 0.20 * (0.6 + hash(i + 2.0)), (float) al, WARM);
            }
            flyPhoenix(v, pos, D, sc, flap, 1.0, 1.0, dive);
            spr(pos, sc * 7.0, (float) (0.22 + 0.10 * Math.sin(v.clock * 0.4)), WARM);
            // เงาเตือนบนพื้นปลายทาง
            if (grounded) {
                double wk = sm(u);
                flat(gp.add(0, 0.12, 0), 3.0 + 6.0 * wk, (float) (0.45 * wk), LAVA);
                ringStrip(gp.add(0, 0.14, 0), 4.5 - 2.5 * wk, 0.14 + 0.08 * wk, 48, false, FLAME, (float) (0.55 * wk), v.clock, 0.2);
            }
            return;
        }

        // ---- ชน: นกแตกเป็นระเบิดเพลิง คลื่นกระแทก รอยร้าวบนพื้น เสาไฟ และขนไฟกระจาย
        double tau = t - imp;
        double fade2 = 1.0 - sm((tau - 16.0) / (PhoenixTimeline.STRIKE_AFTER - 16.0));
        double dis = sm(tau / 7.0);
        flyPhoenix(v, tgt, D, sc * (1.0 + 0.35 * dis), flap, 1.0 - dis, 1.0, 1.0);
        // แฟลชแรก + ลูกไฟ
        if (tau < 14) {
            double k = tau / 14.0;
            spr(tgt, 26.0 * (1 - k) + 3.0, (float) ((1 - k) * (1 - k)), HOT);
        }
        double fb = sm(tau / 16.0), fo = 1.0 - sm((tau - 4.0) / 40.0);
        spr(tgt, 7.0 + 9.0 * fb, (float) (0.50 * fo), FLAME);
        spr(tgt.add(0, 1.2 * fb, 0), 10.0 + 10.0 * fb, (float) (0.30 * fo), LAVA);
        spr(tgt.add(0, 2.4 * fb, 0), 5.0 + 6.0 * fb, (float) (0.45 * fo), WARM);
        // คลื่นกระแทก 3 ชั้น (บนพื้น หรือวงนอนกลางอากาศ)
        for (int j = 0; j < 3; j++) {
            double age = tau - j * 3.0;
            if (age < 0 || age > 24) continue;
            double k = age / 24.0;
            double r = 1.2 + age * 0.30;
            ringStrip(gp.add(0, 0.16, 0), r, 0.55 + age * 0.08, 64, false, j == 0 ? HOT : (j == 1 ? FLAME : EMBER), (float) (0.95 * (1 - k) * (1 - k)), v.clock, 0.0);
        }
        if (grounded) {
            if (v.cache.strike == null) v.cache.strike = new CrackNet(v.seed * 31 + 7, 10.0, 10);
            drawCracks(v.cache.strike, gp, sm(tau / 10.0), 0.95 * fade2, v.clock);
            flat(gp.add(0, 0.1, 0), 10.0 * sm(tau / 8.0) + 3.0, (float) (0.46 * (1.0 - sm(tau / PhoenixTimeline.STRIKE_AFTER)) + 0.10 * fade2), LAVA);
        }
        spout(v, gp, 10.0 * (0.55 + 0.45 * (1 - sm(tau / 30.0))), 8, v.clock, 0.9 * (1.0 - sm(tau / 34.0)), 2.2, 0.8);
        embers(gp.add(0, 0.3, 0), 3.2, 8.0, 40, v.clock, 0.9 * fade2, 0.09, 12.0, 0.2);
        // ขนไฟกระจายออกจากจุดชน (ตกเป็นเส้นโค้ง)
        for (int i = 0; i < 34; i++) {
            double ang = hash(i * 1.7 + 0.4) * 2 * Math.PI;
            double sp = 0.7 + 1.0 * hash(i * 2.9 + 1.1);
            double up = 0.25 + 0.9 * hash(i * 4.3 + 2.7);
            double dist = sp * 5.5 * (1.0 - Math.exp(-tau / 7.0));
            Vec3d pk = tgt.add(Math.cos(ang) * dist, up * 4.5 * (1.0 - Math.exp(-tau / 6.0)) - 0.012 * tau * tau * (0.3 + up), Math.sin(ang) * dist);
            double al = Math.max(0.0, 1.0 - tau / 40.0) * 0.9;
            spr(pk, 0.55 * (1.0 - 0.5 * tau / 40.0), (float) al, tau < 14 ? HOT : mix(FLAME, CRIMSON, Math.min(1.0, (tau - 14) / 26.0)));
        }
    }

    private static Vec3d loc(Vec3d c, Vec3d R, Vec3d U, Vec3d F, double s, double x, double y, double z) {
        return c.add(R.multiply(x * s)).add(U.multiply((y - 1.5) * s)).add(F.multiply(z * s));
    }
}
