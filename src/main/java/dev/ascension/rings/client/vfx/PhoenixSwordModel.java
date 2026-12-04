package dev.ascension.rings.client.vfx;

import net.minecraft.util.math.Vec3d;

/**
 * "กระบี่เทพสงครามนรกเพลิงวิหค" (Hellfire Phoenix Divine War Sword)
 *
 * กระบี่ศึกใบกว้างเหล็กดำเผาไฟ: กลางใบเป็นร่องลาวาหลอมเหลวไหลจากหัวใจวิหคที่โคนใบไปถึงปลาย
 * สองข้างร่องสลักลาย "ซี่ขนนก" เรืองไฟวิ่งเป็นจังหวะ ขอบคมเรืองส้มไล่ขึ้นเป็นขาวร้อนที่ปลาย
 * การ์ดเป็นปีกวิหคสามชั้น (ขนปีกปลายเพลิง) กางโอบด้าม แผ่นขนหางทองกางเป็นพัดทาบโคนใบ
 * ด้ามหนังดำพันเชือกแดง ปลายด้ามเป็นหัวนกฟีนิกซ์ปากงุ้มทอง หงอนขนไฟ ตาเรืองเพลิง
 *
 * ทุกอย่างเป็นเมชโค้ง/ขนนกลู่ลม ไม่มีกล่องแข็ง (ใช้ {@link Mesh} ตัวเดียวกับกระบี่ไร้กังวล)
 *
 * ระบบแกนเดียวกับ {@link WuyouSwordModel}: a = ทิศปลายกระบี่, w = ทิศความกว้าง, n = a × w = ทิศตั้งฉากหน้าใบ
 * หัวนกหันหน้าไปทาง +w (มองด้านข้างเห็นโปรไฟล์) ท่าปักพื้น = a ชี้ลง
 */
final class PhoenixSwordModel {
    // ---- จานสี
    static final float[] IRON = {0.100f, 0.082f, 0.088f};   // เหล็กดำ
    static final float[] IRON_B = {0.165f, 0.135f, 0.135f}; // เหล็กขัดเงาไหล่ใบ
    static final float[] BLACK = {0.050f, 0.042f, 0.046f};  // หนังดำ
    static final float[] GOLD = {1.00f, 0.80f, 0.34f};
    static final float[] GOLD_D = {0.80f, 0.54f, 0.17f};
    static final float[] BRONZE = {0.50f, 0.28f, 0.09f};
    static final float[] CRIMSON = {0.80f, 0.09f, 0.05f};
    static final float[] RED_D = {0.36f, 0.03f, 0.03f};
    static final float[] EMBER = {1.00f, 0.42f, 0.07f};
    static final float[] FLAME = {1.00f, 0.70f, 0.20f};
    static final float[] HOT = {1.00f, 0.93f, 0.66f};

    static final double LEN = 3.7;       // ความยาวใบ (บล็อก ที่ s = 1)
    static final double GRIP = 1.15;     // ความยาวด้าม
    static final double BLADE_T = 0.050; // ครึ่งความหนาโคนใบ

    private final Mesh m;
    private final Vec3d o, a, w, n;
    private final double s, time;

    private PhoenixSwordModel(Mesh m, Vec3d o, Vec3d a, Vec3d w, double s, double time) {
        this.m = m;
        this.o = o;
        this.a = a;
        this.w = w;
        this.n = a.crossProduct(w).normalize();
        this.s = s;
        this.time = time;
    }

    // ------------------------------------------------------------------ ตัวช่วยพื้นฐาน

    static double ss(double a, double b, double x) {
        double t = Math.max(0.0, Math.min(1.0, (x - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

    private static float[] mix(float[] a, float[] b, double k) {
        return Mesh.mix(a, b, k);
    }

    private static float[] mul(float[] a, double k) {
        return new float[]{(float) Math.min(1.0, a[0] * k), (float) Math.min(1.0, a[1] * k), (float) Math.min(1.0, a[2] * k)};
    }

    /** จุดในพิกัดกระบี่ (ตามแกน a, w, n) คูณสเกล */
    private Vec3d pt(double ua, double xw, double zn) {
        return o.add(a.multiply(ua * s)).add(w.multiply(xw * s)).add(n.multiply(zn * s));
    }

    private static Vec3d unit(Vec3d v) {
        double l = v.length();
        return l < 1.0e-9 ? v : v.multiply(1.0 / l);
    }

    // ------------------------------------------------------------------ รูปทรงใบ

    /** ครึ่งความกว้างใบที่ u (0 = โคน, 1 = ปลาย) : ทรงใบขนนกยักษ์ กว้างสุดราวหนึ่งในสามจากโคน แล้วเรียวเป็นปลายแหลมโค้งยาว */
    static double hw(double u) {
        double body = 0.285 + 0.095 * ss(0.0, 0.38, u);
        double tp = 1.0;
        if (u > 0.46) {
            double x = (u - 0.46) / 0.54;
            tp = Math.pow(Math.max(0.0, Math.cos(Math.PI * 0.5 * Math.pow(x, 1.25))), 0.9);
        }
        return body * tp;
    }

    static double th(double u) {
        return BLADE_T * (1.0 - 0.55 * u);
    }

    /** หน้าตัดใบ: x (ส่วนของครึ่งกว้าง), z (ส่วนของครึ่งหนา) 11 จุดข้าม ซ้าย→ขวา (ขอบคม → ไหล่เฉียงรอง → ไหล่หลัก → แผ่นเรียบ → ผนังร่อง → ท้องร่อง) */
    private static double[][] profile(double u) {
        double g = ss(0.18, 0.24, u) * (1.0 - ss(0.80, 0.90, u));     // ร่องลาวาเริ่มพ้นแผ่นขนหาง จบก่อนปลาย
        double gw = 1.0 - 0.45 * ss(0.35, 0.85, u);                   // ร่องแคบลงทีละน้อย
        double xin = 0.13 * gw, xout = 0.22 * gw;
        double zf = 1.0 - 0.64 * g, zc = zf - 0.06 * g;
        return new double[][]{
                {-1.0, -0.84, -0.62, -xout, -xin, 0.0, xin, xout, 0.62, 0.84, 1.0},
                {0.0, 0.40, 0.92, 1.0, zf, zc, zf, 1.0, 0.92, 0.40, 0.0}
        };
    }

    private static final int NP = 11, NF = 10;

    /** ความสูงผิวหน้าใบที่ตำแหน่ง x (ส่วนของครึ่งกว้าง, >= 0) — ใช้วางลายบนผิว */
    private static double zTop(double u, double xf) {
        double[][] p = profile(u);
        for (int k = 5; k < NP - 1; k++) {
            if (xf <= p[0][k + 1]) {
                double t = (xf - p[0][k]) / Math.max(1e-9, p[0][k + 1] - p[0][k]);
                return p[1][k] + (p[1][k + 1] - p[1][k]) * Math.max(0, t);
            }
        }
        return 0.0;
    }

    /** ลาวาในร่อง: ขาวร้อนที่โคน → ส้มเพลิง → แดงเข้มที่ปลาย เต้นเป็นจังหวะวิ่งขึ้นปลาย */
    private float[] lava(double u, float heat) {
        float[] c;
        if (u < 0.14) c = mix(HOT, FLAME, u / 0.14);
        else if (u < 0.55) c = mix(FLAME, EMBER, (u - 0.14) / 0.41);
        else c = mix(EMBER, CRIMSON, (u - 0.55) / 0.45);
        double pulse = 0.5 + 0.5 * Math.sin(6.2832 * (u * 2.0 - time * 0.016));
        return mul(c, (0.80 + 0.20 * pulse) * (0.75 + 0.25 * heat));
    }

    /** ขอบคมเรืองส้ม ไล่เป็นขาวร้อนที่ปลาย */
    private float[] edgeCol(double u, float heat) {
        double fl = 0.9 + 0.1 * Math.sin(time * 0.31 + u * 23.0);
        return mul(mix(mix(RED_D, EMBER, 0.55 + 0.45 * ss(0.0, 0.5, u)), HOT, ss(0.80, 1.0, u)), fl * (0.7 + 0.3 * heat));
    }

    private float edgeEmis(double u, float heat) {
        return (float) Math.min(1.0, (0.52 + 0.40 * ss(0.5, 1.0, u)) * (0.7 + 0.3 * heat));
    }

    // ------------------------------------------------------------------ ใบกระบี่

    private void blade(float heat) {
        int seg = 46;
        float[][] cA = new float[NP][], cB = new float[NP][];
        float[] eA = new float[NP], eB = new float[NP];
        for (int i = 0; i < seg; i++) {
            double u0 = (double) i / seg, u1 = (double) (i + 1) / seg;
            double[][] p0 = profile(u0), p1 = profile(u1);
            double h0 = hw(u0), h1 = hw(u1), t0 = th(u0), t1 = th(u1);
            vertexAttrs(u0, heat, cA, eA);
            vertexAttrs(u1, heat, cB, eB);
            for (int side = -1; side <= 1; side += 2) {
                for (int k = 0; k < NF; k++) {
                    Vec3d A = pt(LEN * u0, p0[0][k] * h0, side * p0[1][k] * t0);
                    Vec3d B = pt(LEN * u0, p0[0][k + 1] * h0, side * p0[1][k + 1] * t0);
                    Vec3d C = pt(LEN * u1, p1[0][k + 1] * h1, side * p1[1][k + 1] * t1);
                    Vec3d D = pt(LEN * u1, p1[0][k] * h1, side * p1[1][k] * t1);
                    Vec3d nr = B.subtract(A).crossProduct(D.subtract(A));
                    if (nr.lengthSquared() < 1.0e-14) nr = C.subtract(A).crossProduct(D.subtract(B));
                    if (nr.lengthSquared() < 1.0e-14) continue;
                    nr = unit(nr);
                    if (nr.dotProduct(n.multiply(side)) < 0) nr = nr.multiply(-1);
                    // metallic เฉพาะแผ่นที่ไม่ใช่ลาวา
                    m.spec = (k == 4 || k == 5) ? 0f : ((k == 2 || k == 3 || k == 6 || k == 7) ? 0.30f : 0.60f);
                    m.v(A, nr, cA[k], eA[k]);
                    m.v(B, nr, cA[k + 1], eA[k + 1]);
                    m.v(C, nr, cB[k + 1], eB[k + 1]);
                    m.v(D, nr, cB[k], eB[k]);
                }
            }
        }
    }

    /** สี/ความเรืองของแต่ละจุดข้ามหน้าตัด ณ u (ดัชนี 0 และ 10 = ขอบคม, 5 = กลางท้องร่อง) */
    private void vertexAttrs(double u, float heat, float[][] c, float[] e) {
        float[] ed = edgeCol(u, heat), lv = lava(u, heat);
        float eg = edgeEmis(u, heat);
        float g = (float) (ss(0.18, 0.24, u) * (1.0 - ss(0.80, 0.90, u)));
        float[] sm = mix(IRON, RED_D, 0.10 + 0.22 * ss(0.3, 1.0, u));
        float[] sec = mix(mul(ed, 0.55), IRON_B, 0.45);
        c[0] = ed; e[0] = eg;
        c[10] = ed; e[10] = eg;
        c[1] = sec; e[1] = eg * 0.35f;
        c[9] = sec; e[9] = eg * 0.35f;
        c[2] = IRON_B; e[2] = 0.02f;
        c[8] = IRON_B; e[8] = 0.02f;
        c[3] = sm; e[3] = 0.05f;
        c[7] = sm; e[7] = 0.05f;
        if (g > 0.02f) {
            float[] edgeLava = mul(lv, 0.62);
            float[] mid = mix(lv, FLAME, 0.30 + 0.25 * Math.sin(time * 0.05 + u * 31.0));
            c[4] = mix(sm, edgeLava, g); e[4] = 0.80f * g;
            c[6] = c[4]; e[6] = e[4];
            c[5] = mix(sm, mid, g); e[5] = 1.0f * g;
        } else {
            c[4] = sm; e[4] = 0.05f;
            c[5] = sm; e[5] = 0.05f;
            c[6] = sm; e[6] = 0.05f;
        }
    }

    // ------------------------------------------------------------------ ลายซี่ขนนกบนใบ

    /** เส้นแถบบนพื้นผิว: แถบเรียบวางตามจุด pts กว้างครึ่ง hw[i] ตั้งฉากกับ nrm (ใช้ทั้งลายบนใบและหาง) */
    private void strip(Vec3d[] pts, double[] hwid, Vec3d nrm, float[][] cols, float[] emis, float[] alph) {
        int cnt = pts.length;
        Vec3d[] L = new Vec3d[cnt], R = new Vec3d[cnt];
        for (int i = 0; i < cnt; i++) {
            Vec3d d = pts[Math.min(cnt - 1, i + 1)].subtract(pts[Math.max(0, i - 1)]);
            Vec3d pp = nrm.crossProduct(d);
            pp = pp.lengthSquared() < 1.0e-14 ? w : unit(pp);
            L[i] = pts[i].add(pp.multiply(hwid[i]));
            R[i] = pts[i].subtract(pp.multiply(hwid[i]));
        }
        float old = m.alpha;
        for (int i = 0; i < cnt - 1; i++) {
            vA(L[i], nrm, cols[i], emis[i], alph == null ? 1f : alph[i]);
            vA(R[i], nrm, cols[i], emis[i], alph == null ? 1f : alph[i]);
            vA(R[i + 1], nrm, cols[i + 1], emis[i + 1], alph == null ? 1f : alph[i + 1]);
            vA(L[i + 1], nrm, cols[i + 1], emis[i + 1], alph == null ? 1f : alph[i + 1]);
        }
        m.alpha = old;
    }

    private void vA(Vec3d p, Vec3d nr, float[] c, float e, float al) {
        m.alpha = al;
        m.v(p, nr, c, e);
    }

    /** แถบนุ่ม: กลางแถบทึบตาม alph[i] ขอบทั้งสองข้างโปร่งใส 0 (ไม่มีขอบแข็ง) — ใช้กับเปลวไฟ/หางไฟ */
    private void softStrip(Vec3d[] pts, double[] hwid, Vec3d nrm, float[][] cols, float[] emis, float[] alph) {
        int cnt = pts.length;
        Vec3d[] L = new Vec3d[cnt], R = new Vec3d[cnt];
        for (int i = 0; i < cnt; i++) {
            Vec3d d = pts[Math.min(cnt - 1, i + 1)].subtract(pts[Math.max(0, i - 1)]);
            Vec3d pp = nrm.crossProduct(d);
            pp = pp.lengthSquared() < 1.0e-14 ? w : unit(pp);
            L[i] = pts[i].add(pp.multiply(hwid[i]));
            R[i] = pts[i].subtract(pp.multiply(hwid[i]));
        }
        float old = m.alpha;
        for (int i = 0; i < cnt - 1; i++) {
            vA(L[i], nrm, cols[i], emis[i], 0f);
            vA(pts[i], nrm, cols[i], emis[i], alph[i]);
            vA(pts[i + 1], nrm, cols[i + 1], emis[i + 1], alph[i + 1]);
            vA(L[i + 1], nrm, cols[i + 1], emis[i + 1], 0f);
            vA(pts[i], nrm, cols[i], emis[i], alph[i]);
            vA(R[i], nrm, cols[i], emis[i], 0f);
            vA(R[i + 1], nrm, cols[i + 1], emis[i + 1], 0f);
            vA(pts[i + 1], nrm, cols[i + 1], emis[i + 1], alph[i + 1]);
        }
        m.alpha = old;
    }

    private void barbs(float heat) {
        int nb = 9;
        m.spec = 0f;
        for (int k = 0; k < nb; k++) {
            double u = 0.265 + k * 0.078;
            double hwu = hw(u);
            double pulse = 0.5 + 0.5 * Math.sin(6.2832 * (u * 2.4 - time * 0.020));
            float em = (float) (0.60 + 0.40 * pulse) * (0.75f + 0.25f * heat);
            float[] col = mix(mix(FLAME, EMBER, ss(0.2, 0.7, u)), CRIMSON, ss(0.65, 1.0, u));
            for (int side = -1; side <= 1; side += 2) {      // ซ้าย/ขวา
                for (int fs = -1; fs <= 1; fs += 2) {        // หน้า/หลังใบ
                    for (int layer = 0; layer < 2; layer++) {
                        int np = 5;
                        Vec3d[] ps = new Vec3d[np];
                        double[] hwd = new double[np];
                        float[][] cc = new float[np][];
                        float[] ee = new float[np];
                        for (int j = 0; j < np; j++) {
                            double q = j / (double) (np - 1);
                            double uu = u + (0.062 * q + 0.014 * Math.sin(Math.PI * q));
                            double xf = 0.27 + 0.34 * q;
                            double hh = hw(Math.min(0.985, uu));
                            double x = side * xf * hh;
                            double z = (zTop(uu, xf) * th(uu) + (layer == 0 ? 0.0028 : 0.0048)) * fs;
                            ps[j] = pt(LEN * uu, x, z);
                            double base = 0.0165 * (1.0 - 0.72 * q) * (0.6 + 0.4 * hwu / 0.35);
                            hwd[j] = (layer == 0 ? base * 1.55 + 0.003 : base * 0.80) * s;
                            cc[j] = layer == 0 ? mix(RED_D, CRIMSON, 0.35 + 0.25 * (1 - q)) : mix(col, EMBER, q * 0.5);
                            ee[j] = (layer == 0 ? 0.45f : 0.88f) * em * (float) (1.0 - 0.40 * q);
                        }
                        strip(ps, hwd, n.multiply(fs), cc, ee, null);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ ขนนก (ใช้ทั้งปีกการ์ด หางทาบใบ และหงอน)

    /**
     * ขนนกแบนในระนาบ (e1, e2): ทิศหัวขนที่มุม psi(s) = psi0 + curl·s^1.3 วัดจาก e1 ไปทาง e2
     * ผิวมีสันกลางนูน 2 ฝั่งเอียงนอร์มัลให้เห็นเป็นขนนก สีไล่ root → mid → tip ปลายเรืองไฟ
     */
    private void feather(Vec3d root, Vec3d e1, Vec3d e2, double psi0, double curl, double len, double wid,
                         double zOff, double rib, float[] c0, float[] c1, float[] c2, float eTip, float metal) {
        int N = 14;
        Vec3d[] cp = new Vec3d[N + 1];
        double[] wd = new double[N + 1];
        double[] psi = new double[N + 1];
        Vec3d p = root.add(n.multiply(zOff * s));
        cp[0] = p;
        for (int i = 0; i < N; i++) {
            double sMid = (i + 0.5) / N;
            double ang = psi0 + curl * Math.pow(sMid, 1.3);
            Vec3d h = e1.multiply(Math.cos(ang)).add(e2.multiply(Math.sin(ang)));
            p = p.add(h.multiply(len * s / N));
            cp[i + 1] = p;
        }
        for (int i = 0; i <= N; i++) {
            double sv = i / (double) N;
            psi[i] = psi0 + curl * Math.pow(sv, 1.3);
            wd[i] = wid * s * Math.max(0.14 * (1.0 - sv), Math.pow(Math.sin(Math.PI * Math.pow(sv, 0.72)), 0.85));
        }
        Vec3d[] Lp = new Vec3d[N + 1], Rp = new Vec3d[N + 1], Cp = new Vec3d[N + 1], Ml = new Vec3d[N + 1], Mr = new Vec3d[N + 1];
        for (int i = 0; i <= N; i++) {
            Vec3d d = cp[Math.min(N, i + 1)].subtract(cp[Math.max(0, i - 1)]);
            Vec3d pp = n.crossProduct(d);
            pp = pp.lengthSquared() < 1.0e-14 ? e2 : unit(pp);
            Lp[i] = cp[i].add(pp.multiply(wd[i]));
            Rp[i] = cp[i].subtract(pp.multiply(wd[i]));
            Ml[i] = cp[i].add(pp.multiply(wd[i] * 0.60)).add(n.multiply(rib * s * 0.45 * (1.0 - 0.5 * i / N)));
            Mr[i] = cp[i].subtract(pp.multiply(wd[i] * 0.60)).add(n.multiply(rib * s * 0.45 * (1.0 - 0.5 * i / N)));
            Cp[i] = cp[i].add(n.multiply(rib * s * (1.0 - 0.5 * i / N)));
        }
        m.spec = metal;
        for (int i = 0; i < N; i++) {
            double s0 = i / (double) N, s1 = (i + 1) / (double) N;
            float[] v0 = featherCol(c0, c1, c2, s0), v1 = featherCol(c0, c1, c2, s1);
            // ขอบขนขัดทองเงา (ปลายขนเปลี่ยนเป็นเพลิง) / เนื้อขนไล่สี / สันกลางสว่างกว่าเล็กน้อย
            float[] g0 = mix(mix(GOLD, v0, 0.30), EMBER, ss(0.6, 1.0, s0)), g1 = mix(mix(GOLD, v1, 0.30), EMBER, ss(0.6, 1.0, s1));
            float[] r0 = mix(v0, FLAME, 0.18), r1 = mix(v1, FLAME, 0.18);
            float e0 = (float) (eTip * ss(0.55, 1.0, s0)), e1v = (float) (eTip * ss(0.55, 1.0, s1));
            float ge0 = Math.max(e0, 0.10f * (float) (1 - s0)), ge1 = Math.max(e1v, 0.10f * (float) (1 - s1));
            Vec3d side = unit(n.crossProduct(cp[i + 1].subtract(cp[i])));
            Vec3d nEdge = unit(n.add(side.multiply(0.85))), nEdgeR = unit(n.subtract(side.multiply(0.85)));
            Vec3d nL = unit(n.add(side.multiply(0.40))), nR = unit(n.subtract(side.multiply(0.40)));
            // ขอบซ้าย
            m.v(Lp[i], nEdge, g0, ge0); m.v(Ml[i], nL, v0, e0); m.v(Ml[i + 1], nL, v1, e1v); m.v(Lp[i + 1], nEdge, g1, ge1);
            // เนื้อซ้าย
            m.v(Ml[i], nL, v0, e0); m.v(Cp[i], n, r0, e0); m.v(Cp[i + 1], n, r1, e1v); m.v(Ml[i + 1], nL, v1, e1v);
            // เนื้อขวา
            m.v(Cp[i], n, r0, e0); m.v(Mr[i], nR, v0, e0); m.v(Mr[i + 1], nR, v1, e1v); m.v(Cp[i + 1], n, r1, e1v);
            // ขอบขวา
            m.v(Mr[i], nR, v0, e0); m.v(Rp[i], nEdgeR, g0, ge0); m.v(Rp[i + 1], nEdgeR, g1, ge1); m.v(Mr[i + 1], nR, v1, e1v);
        }
    }

    private static float[] featherCol(float[] c0, float[] c1, float[] c2, double t) {
        return t < 0.55 ? Mesh.mix(c0, c1, t / 0.55) : Mesh.mix(c1, c2, (t - 0.55) / 0.45);
    }

    // ------------------------------------------------------------------ การ์ดปีกวิหค

    private void wings(double unfurl) {
        double fold = Math.toRadians(88.0);
        // ชั้นหลัง (ขนปีกหลัก) / ชั้นกลาง / ชั้นหน้า (ขนคลุมทอง)
        double[][] A = {{-24, 34, 0.78}, {-4, 40, 0.96}, {16, 42, 1.08}, {36, 30, 1.02}, {56, 12, 0.86}};
        double[][] B = {{-8, 28, 0.58}, {14, 28, 0.70}, {36, 18, 0.68}, {58, 6, 0.55}};
        double[][] C = {{0, 20, 0.32}, {22, 16, 0.38}, {46, 10, 0.36}, {70, 0, 0.30}};
        for (int side = -1; side <= 1; side += 2) {
            Vec3d e1 = w.multiply(side), e2 = a.multiply(-1);
            double root = 0.050 + 0.040 * unfurl;
            for (int pass = 0; pass < 3; pass++) {
                double[][] set = pass == 0 ? A : (pass == 1 ? B : C);
                double zOff = pass == 0 ? -0.020 : (pass == 1 ? 0.004 : 0.030);
                for (int i = 0; i < set.length; i++) {
                    double psi0 = Math.toRadians(set[i][0]) * unfurl + fold * (1.0 - unfurl) + (1.0 - unfurl) * Math.toRadians(i * 1.5);
                    double curl = Math.toRadians(set[i][1]) * unfurl;
                    double len = set[i][2] * (0.80 + 0.20 * unfurl);
                    double wid = len * (pass == 2 ? 0.150 : 0.135);
                    Vec3d rt = o.add(e1.multiply(root * s)).add(e2.multiply((0.020 + 0.010 * i) * s));
                    float[] c0 = pass == 2 ? GOLD : (pass == 1 ? GOLD_D : BRONZE);
                    float[] c1 = pass == 2 ? mix(GOLD, BRONZE, 0.45) : mix(RED_D, CRIMSON, pass == 1 ? 0.85 : 0.55);
                    float[] c2 = pass == 2 ? mix(CRIMSON, EMBER, 0.5) : mix(EMBER, FLAME, pass == 1 ? 0.35 : 0.0);
                    feather(rt, e1, e2, psi0, curl, len, wid, zOff, 0.012, c0, c1, c2, pass == 2 ? 0.45f : 0.80f, pass == 2 ? 0.8f : 0.55f);
                }
            }
        }
    }

    /** แผ่นขนหางทองทาบโคนใบ (พัด 5 ขนชี้ปลายกระบี่) ทั้งสองหน้า */
    private void tailFan() {
        double[][] F = {{-34, 14, 0.50}, {-17, 8, 0.64}, {0, 0, 0.80}, {17, -8, 0.64}, {34, -14, 0.50}};
        for (int fs = -1; fs <= 1; fs += 2) {
            for (int i = 0; i < F.length; i++) {
                double psi0 = Math.toRadians(F[i][0]);
                double curl = Math.toRadians(F[i][1]);
                Vec3d rt = o.add(a.multiply(0.03 * s)).add(n.multiply(fs * (BLADE_T + 0.010) * s));
                Vec3d ee1 = a, ee2 = w;
                // ขนฝั่งหลังใบสะท้อนแกน n จึงใช้ n ติดลบ: สร้างด้วย feather ปกติแล้วพลิกด้วยการเลื่อน zOff ตามด้าน
                tailFeather(rt, ee1, ee2, psi0, curl, F[i][2], F[i][2] * 0.14, fs);
            }
        }
    }

    private void tailFeather(Vec3d root, Vec3d e1, Vec3d e2, double psi0, double curl, double len, double wid, int fs) {
        // เหมือน feather() แต่หน้าขนหันออกทางด้าน fs (n × fs)
        int N = 12;
        Vec3d nf = n.multiply(fs);
        Vec3d[] cp = new Vec3d[N + 1];
        Vec3d p = root;
        cp[0] = p;
        for (int i = 0; i < N; i++) {
            double ang = psi0 + curl * Math.pow((i + 0.5) / N, 1.3);
            p = p.add(e1.multiply(Math.cos(ang) * len * s / N)).add(e2.multiply(Math.sin(ang) * len * s / N));
            cp[i + 1] = p;
        }
        Vec3d[] Lp = new Vec3d[N + 1], Rp = new Vec3d[N + 1], Cp = new Vec3d[N + 1];
        double[] wd = new double[N + 1];
        for (int i = 0; i <= N; i++) {
            double sv = i / (double) N;
            wd[i] = wid * s * Math.max(0.16 * (1.0 - sv), Math.pow(Math.sin(Math.PI * Math.pow(sv, 0.70)), 0.85));
            Vec3d d = cp[Math.min(N, i + 1)].subtract(cp[Math.max(0, i - 1)]);
            Vec3d pp = nf.crossProduct(d);
            pp = pp.lengthSquared() < 1.0e-14 ? e2 : unit(pp);
            Lp[i] = cp[i].add(pp.multiply(wd[i]));
            Rp[i] = cp[i].subtract(pp.multiply(wd[i]));
            Cp[i] = cp[i].add(nf.multiply(0.010 * s));
        }
        m.spec = 0.8f;
        for (int i = 0; i < N; i++) {
            double s0 = i / (double) N, s1 = (i + 1) / (double) N;
            float[] k0 = featherCol(GOLD, GOLD_D, CRIMSON, s0), k1 = featherCol(GOLD, GOLD_D, CRIMSON, s1);
            float e0 = (float) (0.40 * ss(0.65, 1.0, s0)), e1v = (float) (0.40 * ss(0.65, 1.0, s1));
            Vec3d side = unit(nf.crossProduct(cp[i + 1].subtract(cp[i])));
            Vec3d nl = unit(nf.add(side.multiply(0.55))), nr = unit(nf.subtract(side.multiply(0.55)));
            m.v(Lp[i], nl, k0, e0);
            m.v(Cp[i], nl, k0, e0);
            m.v(Cp[i + 1], nl, k1, e1v);
            m.v(Lp[i + 1], nl, k1, e1v);
            m.v(Cp[i], nr, k0, e0);
            m.v(Rp[i], nr, k0, e0);
            m.v(Rp[i + 1], nr, k1, e1v);
            m.v(Cp[i + 1], nr, k1, e1v);
        }
    }

    /** หัวใจวิหค: อัญมณีเพลิงทรงหยดกลางการ์ด + ขอบทอง ทั้งสองหน้า + ปลอกทองโคนใบ */
    private void heart(float heat) {
        m.spec = 0.85f;
        // ปลอกทองโคนใบ (วงรี)
        Vec3d[] cs = new Vec3d[4];
        double[] rw = {0.340, 0.318, 0.300, 0.300}, rn = {0.078, 0.070, 0.066, 0.066};
        for (int i = 0; i < 4; i++) cs[i] = pt(-0.045 + 0.070 * i, 0, 0);
        loft(cs, rw, rn, n, 14, GOLD_D, 0.3f, true);
        for (int fs = -1; fs <= 1; fs += 2) {
            Vec3d c = pt(0.15, 0, fs * 0.100);
            m.spec = 0.85f;
            m.annulus(c, w, a, 0.082, 0.118, 0, Math.PI * 2, 20, GOLD, 0.35f);
            m.spec = 0.3f;
            float pul = (float) (0.88 + 0.12 * Math.sin(time * 0.14));
            m.gem(c.add(n.multiply(fs * 0.012 * s)), a.multiply(0.150 * s), w.multiply(0.078 * s), n.multiply(0.048 * s * fs), mul(EMBER, pul), 0.95f * (0.8f + 0.2f * heat));
            m.gem(c.add(n.multiply(fs * 0.030 * s)), a.multiply(0.075 * s), w.multiply(0.040 * s), n.multiply(0.026 * s * fs), HOT, 1f);
        }
    }

    // ------------------------------------------------------------------ ด้าม + หัวนกฟีนิกซ์

    /**
     * ผิวหมุนวงรีตามเส้นทาง: หน้าตัดรี r1 (ตามแกน n1) × r2 (ตามแกนที่ตั้งฉากทั้งเส้นทางและ n1)
     */
    private void loft(Vec3d[] c, double[] r1, double[] r2, Vec3d n1, int sides, float[] col, float emis, boolean metalSpecOn) {
        float[][] cc = new float[c.length][];
        for (int i = 0; i < c.length; i++) cc[i] = col;
        loft(c, r1, r2, n1, sides, cc, emis);
    }

    private void loft(Vec3d[] c, double[] r1, double[] r2, Vec3d n1, int sides, float[][] cols, float emis) {
        int N = c.length;
        Vec3d[][] ring = new Vec3d[N][sides];
        Vec3d[][] nrm = new Vec3d[N][sides];
        for (int i = 0; i < N; i++) {
            Vec3d d = c[Math.min(N - 1, i + 1)].subtract(c[Math.max(0, i - 1)]);
            Vec3d tdir = unit(d);
            Vec3d u1 = unit(n1.subtract(tdir.multiply(n1.dotProduct(tdir))));
            Vec3d u2 = unit(tdir.crossProduct(u1));
            for (int j = 0; j < sides; j++) {
                double th = 2 * Math.PI * j / sides;
                double cs = Math.cos(th), sn = Math.sin(th);
                ring[i][j] = c[i].add(u1.multiply(cs * r1[i] * s)).add(u2.multiply(sn * r2[i] * s));
                double e1 = r1[i] < 1e-6 ? 1e6 : 1.0 / r1[i], e2 = r2[i] < 1e-6 ? 1e6 : 1.0 / r2[i];
                nrm[i][j] = unit(u1.multiply(cs * e1).add(u2.multiply(sn * e2)));
            }
        }
        for (int i = 0; i < N - 1; i++) {
            for (int j = 0; j < sides; j++) {
                int j2 = (j + 1) % sides;
                m.v(ring[i][j], nrm[i][j], cols[i], emis);
                m.v(ring[i][j2], nrm[i][j2], cols[i], emis);
                m.v(ring[i + 1][j2], nrm[i + 1][j2], cols[i + 1], emis);
                m.v(ring[i + 1][j], nrm[i + 1][j], cols[i + 1], emis);
            }
        }
    }

    /** loft บนเส้นทางที่ลื่น (Catmull-Rom) — รัศมีสอดแทรกเชิงเส้นตามจุดควบคุม */
    private void loftSmooth(Vec3d[] ctrl, double[] r1c, double[] r2c, int sub, Vec3d n1, int sides, float[][] colsCtrl, float emis) {
        Vec3d[] path = Mesh.smoothPath(ctrl, sub);
        int N = path.length;
        double[] r1 = new double[N], r2 = new double[N];
        float[][] cols = new float[N][];
        for (int i = 0; i < N; i++) {
            double f = Math.min(ctrl.length - 1.0001, i / (double) sub);
            int k = (int) Math.floor(f);
            double t = f - k;
            r1[i] = r1c[k] + (r1c[k + 1] - r1c[k]) * t;
            r2[i] = r2c[k] + (r2c[k + 1] - r2c[k]) * t;
            cols[i] = mix(colsCtrl[k], colsCtrl[k + 1], t);
        }
        r1[N - 1] = r1c[ctrl.length - 1];
        r2[N - 1] = r2c[ctrl.length - 1];
        cols[N - 1] = colsCtrl[ctrl.length - 1];
        loft(path, r1, r2, n1, sides, cols, emis);
    }

    private void grip() {
        int N = 12;
        Vec3d[] c = new Vec3d[N + 1];
        double[] r1 = new double[N + 1], r2 = new double[N + 1];
        for (int i = 0; i <= N; i++) {
            double u = i / (double) N;
            c[i] = pt(-GRIP * u - 0.03, 0, 0);
            double r = 0.050 + 0.016 * Math.sin(Math.PI * u) + 0.006 * Math.sin(Math.PI * u * 3.0);
            r1[i] = r;
            r2[i] = r * 1.08;
        }
        m.spec = 0.10f;
        loft(c, r1, r2, n, 12, BLACK, 0.06f, false);
        // เชือกแดงพันเกลียว (ไต่ขึ้นรอบด้าม)
        m.spec = 0.05f;
        for (int strand = 0; strand < 2; strand++) {
            int steps = 60;
            Vec3d[] hp = new Vec3d[steps + 1];
            for (int i = 0; i <= steps; i++) {
                double u = i / (double) steps;
                double ang = u * Math.PI * 2 * 7.0 + strand * Math.PI;
                double r = 0.050 + 0.016 * Math.sin(Math.PI * u) + 0.006 * Math.sin(Math.PI * u * 3.0) + 0.004;
                hp[i] = pt(-GRIP * u - 0.03, Math.cos(ang) * r * 1.08, Math.sin(ang) * r);
            }
            for (int i = 0; i < steps; i++) {
                if (i % 2 == 0) m.limb(hp[i], hp[i + 1], 0.0085 * s, 0.0085 * s, CRIMSON, 0.30f);
            }
        }
        // แหวนทองคาดด้าม 3 วง
        m.spec = 0.85f;
        for (double u : new double[]{0.04, 0.50, 0.96}) {
            Vec3d[] rc = {pt(-GRIP * u - 0.03 + 0.018, 0, 0), pt(-GRIP * u - 0.03 - 0.018, 0, 0)};
            double rr = 0.050 + 0.016 * Math.sin(Math.PI * u) + 0.006 * Math.sin(Math.PI * u * 3.0) + 0.012;
            loft(rc, new double[]{rr, rr}, new double[]{rr * 1.08, rr * 1.08}, n, 14, GOLD, 0.35f, true);
        }
    }

    /** จุดในพิกัดหัวนก: f = ไปข้างหน้า (ทิศปาก), u = ขึ้น (ทิศปลายด้าม) หน่วยก่อนคูณขนาดหัว */
    private Vec3d hp(Vec3d hb, Vec3d F, Vec3d U, double k, double f, double u) {
        return hb.add(F.multiply(f * k)).add(U.multiply(u * k));
    }

    private void head(float heat) {
        final double HS = 1.25; // หัวนกใหญ่ขึ้นให้เห็นเป็นวิหคชัดจากไกล
        Vec3d U = a.multiply(-1), F = w;
        Vec3d hb = pt(-GRIP - 0.03, 0, 0);                  // ฐานหัวนก (ปลายด้าม)
        double k = s * HS;
        // ถ้วยทองรับคอ
        m.spec = 0.85f;
        Vec3d[] nc = new Vec3d[4];
        double[] cr1 = {0.060 * HS, 0.076 * HS, 0.062 * HS, 0.052 * HS}, cr2 = {0.064 * HS, 0.082 * HS, 0.066 * HS, 0.054 * HS};
        for (int i = 0; i < 4; i++) nc[i] = hb.add(U.multiply(0.032 * k * i));
        loft(nc, cr1, cr2, n, 14, GOLD, 0.35f, true);
        // คอเรียวโค้งไปด้านหลังเล็กน้อย (ท่าสง่า) สีทองเข้ม
        Vec3d[] neck = {hp(hb, F, U, k, 0.0, 0.09), hp(hb, F, U, k, -0.012, 0.15), hp(hb, F, U, k, -0.040, 0.21), hp(hb, F, U, k, -0.050, 0.26)};
        m.spec = 0.7f;
        loftSmooth(neck, new double[]{0.050 * HS, 0.046 * HS, 0.048 * HS, 0.056 * HS}, new double[]{0.054 * HS, 0.050 * HS, 0.050 * HS, 0.058 * HS}, 4, n, 12,
                new float[][]{GOLD_D, GOLD_D, GOLD, GOLD}, 0.3f);
        // กะโหลกเรียวลาดเป็นปากแบบเหยี่ยว
        Vec3d[] skull = {hp(hb, F, U, k, -0.105, 0.285), hp(hb, F, U, k, -0.085, 0.335), hp(hb, F, U, k, -0.030, 0.372), hp(hb, F, U, k, 0.050, 0.362), hp(hb, F, U, k, 0.120, 0.330), hp(hb, F, U, k, 0.175, 0.298)};
        loftSmooth(skull, new double[]{0.030 * HS, 0.062 * HS, 0.078 * HS, 0.076 * HS, 0.062 * HS, 0.046 * HS}, new double[]{0.040 * HS, 0.070 * HS, 0.078 * HS, 0.070 * HS, 0.056 * HS, 0.044 * HS}, 3, n, 14,
                new float[][]{GOLD_D, GOLD, GOLD, GOLD, GOLD, GOLD}, 0.32f);
        // ปากบนงุ้มลงแหลมคม (ปลายเรืองเพลิง) + ปากล่างสั้น
        Vec3d[] upper = {hp(hb, F, U, k, 0.170, 0.304), hp(hb, F, U, k, 0.250, 0.300), hp(hb, F, U, k, 0.325, 0.272), hp(hb, F, U, k, 0.372, 0.210), hp(hb, F, U, k, 0.380, 0.160)};
        loftSmooth(upper, new double[]{0.044 * HS, 0.036 * HS, 0.026 * HS, 0.012 * HS, 0.002}, new double[]{0.050 * HS, 0.042 * HS, 0.030 * HS, 0.014 * HS, 0.002}, 3, n, 10,
                new float[][]{GOLD, GOLD, mix(GOLD, EMBER, 0.35), EMBER, HOT}, 0.45f);
        Vec3d[] lower = {hp(hb, F, U, k, 0.160, 0.268), hp(hb, F, U, k, 0.230, 0.254), hp(hb, F, U, k, 0.292, 0.240)};
        loftSmooth(lower, new double[]{0.030 * HS, 0.022 * HS, 0.003}, new double[]{0.026 * HS, 0.018 * HS, 0.003}, 4, n, 8,
                new float[][]{GOLD_D, GOLD_D, EMBER}, 0.4f);
        // ตาเรืองเพลิง + สันคิ้วดุ
        m.spec = 0.8f;
        for (int sd = -1; sd <= 1; sd += 2) {
            Vec3d e = hp(hb, F, U, k, 0.108, 0.338).add(n.multiply(sd * 0.071 * k));
            m.spec = 0f;
            m.sphere(e, 0.019 * k, 6, HOT, 1f);
            m.sphere(e.add(n.multiply(sd * 0.010 * k)), 0.011 * k, 5, EMBER, 1f);
            m.spec = 0.8f;
            Vec3d b0 = hp(hb, F, U, k, 0.168, 0.342).add(n.multiply(sd * 0.050 * k));
            Vec3d[] br = {b0, hp(hb, F, U, k, 0.108, 0.372).add(n.multiply(sd * 0.078 * k)), hp(hb, F, U, k, 0.030, 0.378).add(n.multiply(sd * 0.074 * k))};
            loftSmooth(br, new double[]{0.005 * HS, 0.011 * HS, 0.004}, new double[]{0.005 * HS, 0.010 * HS, 0.004}, 4, n, 6,
                    new float[][]{BRONZE, GOLD_D, RED_D}, 0.2f);
        }
        // หงอนขนไฟ 5 ขนปัดไปด้านหลัง (-F) และขึ้น (+U)
        Vec3d rootC = hp(hb, F, U, k, -0.040, 0.370);
        double[][] Cr = {{20, 30, 0.42}, {44, 26, 0.58}, {66, 18, 0.64}, {90, 8, 0.52}, {114, -4, 0.38}};
        Vec3d e1 = F.multiply(-1), e2 = U;
        for (int i = 0; i < Cr.length; i++) {
            feather(rootC, e1, e2, Math.toRadians(Cr[i][0]), Math.toRadians(Cr[i][1]), Cr[i][2] * HS, Cr[i][2] * 0.12 * HS,
                    (i - 2) * 0.004, 0.010, GOLD_D, CRIMSON, EMBER, 0.95f, 0.6f);
        }
        // ขนปกคอ (hackle) 2 ชั้นรอบคอปัดลงด้านหลัง + ขนแก้ม
        Vec3d Dn = U.multiply(-1);
        for (int layer = 0; layer < 2; layer++) {
            for (int i = 0; i < 4; i++) {
                Vec3d rr = hp(hb, F, U, k, -0.020, 0.215 - 0.020 * layer);
                feather(rr, Dn, e1, Math.toRadians(-18 + i * 14), Math.toRadians(14), (0.26 - 0.03 * layer) * HS, 0.036 * HS,
                        (layer == 0 ? -0.045 : 0.045), 0.008, GOLD, BRONZE, CRIMSON, 0.5f, 0.8f);
            }
        }
        for (int sd = -1; sd <= 1; sd += 2) {
            Vec3d rc = hp(hb, F, U, k, 0.020, 0.325).add(n.multiply(sd * 0.075 * k));
            feather(rc, e1, Dn, Math.toRadians(8), Math.toRadians(30), 0.28 * HS, 0.030 * HS, 0.0, 0.007, GOLD, CRIMSON, EMBER, 0.6f, 0.8f);
        }
    }

    // ------------------------------------------------------------------ ประกอบทั้งหมด

    /**
     * @param m      เมชทึบ (ใช้กับ MeshRender ปกติ)
     * @param o      จุดการ์ด (รอยต่อด้าม-ใบ)
     * @param a      ทิศปลายกระบี่
     * @param w      ทิศความกว้าง (ตั้งฉาก a) — หัวนกหันไปทางนี้
     * @param s      สเกล
     * @param time   tick (ให้ลาย/แสงเต้นเป็นจังหวะ)
     * @param heat   0..1 ความร้อนของใบ (กระบี่ที่ถูกปลุกจะร้อนกว่า)
     * @param unfurl 0..1 ปีกการ์ดกาง (0 = พับแนบด้าม ตอนเพิ่งโผล่พื้น)
     */
    static void build(Mesh m, Vec3d o, Vec3d a, Vec3d w, double s, double time, float heat, float unfurl) {
        PhoenixSwordModel b = new PhoenixSwordModel(m, o, unit(a), unit(w), s, time);
        boolean ts = m.twoSided;
        float sp0 = m.spec;
        float al0 = m.alpha;
        m.twoSided = true;
        m.alpha = 1f;
        b.blade(heat);
        b.barbs(heat);
        b.tailFan();
        b.heart(heat);
        b.wings(Math.max(0.0, Math.min(1.0, unfurl)));
        b.grip();
        b.head(heat);
        m.twoSided = ts;
        m.spec = sp0;
        m.alpha = al0;
    }

    // ------------------------------------------------------------------ ชั้นแสง (additive)

    /** แผ่นเพลิงบางพลิ้วจากขอบใบ + หางขนไฟจากหงอน (วาดด้วยโหมด additive) */
    static void glow(Mesh g, Vec3d o, Vec3d a, Vec3d w, double s, double time, float alpha) {
        PhoenixSwordModel b = new PhoenixSwordModel(g, o, unit(a), unit(w), s, time);
        boolean ts = g.twoSided;
        float al0 = g.alpha;
        g.twoSided = true;
        b.bladeFlame(alpha);
        b.plumes(alpha);
        g.twoSided = ts;
        g.alpha = al0;
    }

    private void bladeFlame(float alpha) {
        for (int layer = 0; layer < 3; layer++) {
            double k = 0.55 + layer * 0.55;
            for (int sd = -1; sd <= 1; sd += 2) {
                int N = 16;
                Vec3d[] ps = new Vec3d[N];
                double[] wd = new double[N];
                float[][] cc = new float[N][];
                float[] ee = new float[N], aa = new float[N];
                for (int i = 0; i < N; i++) {
                    double u = 0.06 + 0.94 * i / (N - 1.0);
                    double wob = 1.0 + 0.20 * Math.sin(time * 0.21 + u * 9.0 + layer * 1.3);
                    ps[i] = pt(LEN * u, sd * hw(u) * (1.0 + 0.12 * k * wob), 0);
                    wd[i] = (0.014 + 0.030 * k) * s * (1.0 - 0.55 * ss(0.7, 1.0, u));
                    cc[i] = layer == 0 ? mix(HOT, FLAME, u) : (layer == 1 ? mix(FLAME, EMBER, u) : mix(EMBER, CRIMSON, u));
                    ee[i] = 1f;
                    aa[i] = (float) (alpha * (0.34 - 0.08 * layer) * Math.sin(Math.PI * Math.min(1.0, Math.max(0.0, (u - 0.06) / 0.94))));
                }
                softStrip(ps, wd, n, cc, ee, aa);
            }
        }
    }

    private void plumes(float alpha) {
        Vec3d U = a.multiply(-1), F = w;
        Vec3d c0 = pt(-GRIP - 0.03, 0, 0).add(U.multiply(0.46 * s)).add(F.multiply(-0.045 * s));
        for (int k = 0; k < 6; k++) {
            int N = 16;
            Vec3d[] ps = new Vec3d[N];
            double[] wd = new double[N];
            float[][] cc = new float[N][];
            float[] ee = new float[N], aa = new float[N];
            double ph = k * 1.27, len = (1.15 + 0.22 * (k % 3)) * s, sw = (k - 2.5) * 0.06;
            for (int i = 0; i < N; i++) {
                double u = i / (N - 1.0);
                double sway = Math.sin(time * 0.12 + u * 3.6 + ph) * 0.16 * u * u;
                double sway2 = Math.cos(time * 0.10 + u * 3.0 + ph * 1.7) * 0.12 * u * u;
                ps[i] = c0.add(U.multiply(len * u)).add(F.multiply((-0.35 * u * u + sway + sw * u) * s)).add(n.multiply(sway2 * s));
                wd[i] = 0.085 * s * Math.sin(Math.PI * Math.min(1.0, u * 0.9 + 0.08)) * (1.0 - 0.4 * u);
                cc[i] = mix(mix(HOT, FLAME, ss(0.0, 0.25, u)), mix(EMBER, CRIMSON, ss(0.45, 1.0, u)), ss(0.2, 0.6, u));
                ee[i] = 1f;
                aa[i] = (float) (alpha * 0.85 * Math.pow(1.0 - u, 1.15));
            }
            softStrip(ps, wd, k % 2 == 0 ? n : unit(n.add(w)), cc, ee, aa);
        }
    }
}
