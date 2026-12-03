package dev.ascension.rings.client.vfx;

import net.minecraft.util.math.Vec3d;

/**
 * "กระบี่ไร้กังวล" (Wuyou / Carefree Sword) — กระบี่ทรงเรียวสีหยกขาวโปร่ง ลายเมฆทอง ด้ามพันไหม พู่ไหมพลิ้ว
 * โมเดล 3 มิติจากโค้ด (Mesh) ใช้ได้ทั้งตัวเดียวและเป็นแถวค่ายกล
 *
 * ระบบแกนของกระบี่: a = ทิศปลายกระบี่, w = ทิศความกว้าง, n = a × w = ทิศตั้งฉากหน้าใบ
 */
final class WuyouSwordModel {
    static final float[] JADE = {0.74f, 0.95f, 0.88f};   // ขอบใบ: หยกเขียวมิ้นต์
    static final float[] JADE_D = {0.52f, 0.86f, 0.76f}; // โคนใบ: หยกเข้มขึ้น
    static final float[] RIDGE = {0.97f, 1.00f, 0.98f};  // สันกลาง: ขาวหยก
    static final float[] EDGE = {1.00f, 1.00f, 1.00f};   // คมกระบี่
    static final float[] GOLD = {1.00f, 0.82f, 0.38f};
    static final float[] GOLD_D = {0.86f, 0.62f, 0.22f};
    static final float[] SILK = {0.62f, 0.90f, 1.00f};
    static final float[] SILK2 = {1.00f, 0.97f, 0.88f};
    static final float[] WRAP = {0.97f, 0.95f, 0.88f};
    static final float[] GEM = {0.45f, 1.00f, 0.85f};
    // ใบกระบี่โลหะ (เหล็กขัดเงาอมหยกจาง ๆ): สีเนื้อใกล้ขาว ปล่อยให้การสะท้อนฉากเป็นตัวสร้างเงา/แสงวิ่ง
    static final float[] BL_E = {0.66f, 0.84f, 0.82f};
    static final float[] BL_R = {0.93f, 0.98f, 0.97f};
    /** ความเอียงของนอร์มัลเหลี่ยมข้างสัน (ยิ่งมากสองเหลี่ยมยิ่งต่างความสว่าง = ดูคมเป็นสัน) */
    static final double FACET = 0.95;
    /** ดัดนอร์มัลตามความยาวใบเล็กน้อย → แสงสะท้อนไล่วิ่งตลอดใบเวลากระบี่หมุน */
    static final double BOW = 0.90;

    static final double LEN = 3.4;       // ความยาวใบกระบี่ (หน่วยบล็อก ที่ s = 1)
    static final double HALF_W = 0.105;  // ครึ่งความกว้างโคนใบ
    static final double GRIP = 0.80;     // ความยาวด้าม

    private WuyouSwordModel() {}

    /** ครึ่งความกว้างที่ตำแหน่ง u (0 = โคน, 1 = ปลาย) — เรียวลงทีละน้อยแล้วเรียวแหลมที่ปลาย */
    private static double hw(double u) {
        double body = HALF_W * (1.0 - 0.22 * u);
        double tip = u > 0.86 ? 1.0 - Math.pow((u - 0.86) / 0.14, 1.35) : 1.0;
        return body * tip;
    }

    /**
     * @param o    จุดการ์ด (รอยต่อระหว่างด้ามกับใบ)
     * @param a    ทิศปลายกระบี่ (เวกเตอร์หน่วย)
     * @param w    ทิศความกว้าง (หน่วย ตั้งฉาก a)
     * @param s    สเกล
     * @param time tick (ให้พู่ขยับ)
     * @param glow 0..1 ความเรืองของใบ
     */
    static void build(Mesh m, Vec3d o, Vec3d a, Vec3d w, double s, double time, float glow) {
        Vec3d n = a.crossProduct(w).normalize();
        boolean ts = m.twoSided;
        float sp0 = m.spec;
        m.twoSided = true;

        // ---- ใบกระบี่โลหะ: หน้าตัดสันกลาง 2 ด้าน แต่ละด้านแบ่ง 2 เหลี่ยม (ซ้าย-ขวา) นอร์มัลเอียงชัด + ดัดตามความยาว
        int seg = 26;
        float em = 0.06f + 0.10f * glow;
        for (int i = 0; i < seg; i++) {
            double u0 = (double) i / seg, u1 = (double) (i + 1) / seg;
            Vec3d c0 = o.add(a.multiply(LEN * s * u0)), c1 = o.add(a.multiply(LEN * s * u1));
            double w0 = hw(u0) * s, w1 = hw(u1) * s;
            double t0 = 0.030 * s * (1 - 0.55 * u0), t1 = 0.030 * s * (1 - 0.55 * u1);
            float[] eC0 = Mesh.mix(BL_E, BL_R, u0 * 0.5), eC1 = Mesh.mix(BL_E, BL_R, u1 * 0.5);
            Vec3d L0 = c0.subtract(w.multiply(w0)), R0 = c0.add(w.multiply(w0));
            Vec3d L1 = c1.subtract(w.multiply(w1)), R1 = c1.add(w.multiply(w1));
            Vec3d bow0 = a.multiply(BOW * (u0 - 0.5)), bow1 = a.multiply(BOW * (u1 - 0.5));
            m.spec = 0.88f;
            for (int side = -1; side <= 1; side += 2) {
                Vec3d r0 = c0.add(n.multiply(t0 * side)), r1 = c1.add(n.multiply(t1 * side));
                Vec3d nl0 = n.multiply(side).subtract(w.multiply(FACET)).add(bow0).normalize();
                Vec3d nl1 = n.multiply(side).subtract(w.multiply(FACET)).add(bow1).normalize();
                Vec3d nr0 = n.multiply(side).add(w.multiply(FACET)).add(bow0).normalize();
                Vec3d nr1 = n.multiply(side).add(w.multiply(FACET)).add(bow1).normalize();
                m.smoothQuad(new Vec3d[]{L0, r0, r1, L1}, new Vec3d[]{nl0, nl0, nl1, nl1}, new float[][]{eC0, BL_R, BL_R, eC1}, em);
                m.smoothQuad(new Vec3d[]{r0, R0, R1, r1}, new Vec3d[]{nr0, nr0, nr1, nr1}, new float[][]{BL_R, eC0, eC1, BL_R}, em);
            }
            // เส้นคมสว่างริมใบ (บางมาก ขาวสว่างไม่สะท้อน)
            m.spec = 0f;
            double ew = Math.max(0.006, w0 * 0.14);
            for (int sd = -1; sd <= 1; sd += 2) {
                Vec3d e0 = sd < 0 ? L0 : R0, e1 = sd < 0 ? L1 : R1;
                Vec3d in0 = e0.subtract(w.multiply(sd * ew)), in1 = e1.subtract(w.multiply(sd * (ew * w1 / Math.max(w0, 1e-6))));
                m.tri(e0, e1, in1, c0, EDGE, 1f);
                m.tri(e0, in1, in0, c0, EDGE, 1f);
            }
        }
        // ---- ลายทอง: เส้นร่องกลางใบ + ลายเมฆม้วนเรียงตามความยาว (ทั้งสองด้าน)
        m.spec = 0.45f;
        for (int side = -1; side <= 1; side += 2) {
            Vec3d[] fu = new Vec3d[12];
            for (int i = 0; i < fu.length; i++) {
                double u = 0.05 + 0.62 * i / (fu.length - 1.0);
                fu[i] = o.add(a.multiply(LEN * s * u)).add(n.multiply((0.030 * s * (1 - 0.55 * u) + 0.0025 * s) * side));
            }
            m.ribbon(fu, w, 0.010 * s, 0.006 * s, GOLD, 1f);
            for (int i = 0; i < 4; i++) {
                double u = 0.17 + i * 0.15;
                Vec3d c = o.add(a.multiply(LEN * s * u)).add(n.multiply((0.030 * s * (1 - 0.55 * u) + 0.003 * s) * side));
                double hwu = hw(u) * s;
                double r = hwu * 0.36;
                for (int sd = -1; sd <= 1; sd += 2) {
                    // ลายเมฆม้วนสมมาตรซ้าย-ขวาของร่องกลาง
                    Vec3d cc = c.add(w.multiply(sd * hwu * 0.52));
                    m.annulus(cc, w.multiply(-sd), a, r * 0.55, r, 0.35, Math.PI * 1.9, 12, GOLD, 1f);
                }
            }
        }

        // ---- ปลอกทองโคนใบ + การ์ดปีกเมฆ (แบนอยู่ในระนาบใบ มองเห็นเต็มจากหน้าใบ) — ทองขัดเงา
        m.spec = 0.8f;
        m.limb(o.add(a.multiply(0.03 * s)), o.add(a.multiply(0.20 * s)), 0.060 * s, 0.050 * s, GOLD, 0.8f);
        for (int side = -1; side <= 1; side += 2) {
            // เส้นกลางของปีก: ออกด้านข้างแล้วโค้งขึ้นไปทางปลายกระบี่ ปลายม้วนเป็นเมฆ
            Vec3d[] pts = new Vec3d[10];
            for (int i = 0; i < pts.length; i++) {
                double u = i / 9.0;
                double lateral = 0.50 * s * Math.sin(u * Math.PI * 0.5);
                double lift = (0.015 + 0.26 * u * u) * s;
                pts[i] = o.add(w.multiply(side * lateral)).add(a.multiply(lift));
            }
            m.ribbon(pts, a, 0.052 * s, 0.014 * s, GOLD, 0.85f);
            // เส้นขอบล่างสีทองเข้ม
            Vec3d[] low = new Vec3d[pts.length];
            for (int i = 0; i < low.length; i++) low[i] = pts[i].subtract(a.multiply(0.052 * s * (1 - i / 9.0 * 0.73))).subtract(n.multiply(0.004 * s));
            m.ribbon(low, a, 0.010 * s, 0.006 * s, GOLD_D, 0.7f);
            // ลายเมฆม้วนปลายปีก
            Vec3d tip = pts[9];
            m.annulus(tip.add(a.multiply(0.035 * s)).add(n.multiply(0.002 * s)), w.multiply(side), a, 0.020 * s, 0.050 * s, 0.0, Math.PI * 1.6, 12, GOLD, 0.95f);
        }
        // แก้วหยกกลางการ์ด
        m.spec = 0.5f;
        m.gem(o.add(a.multiply(0.05 * s)), a.multiply(0.095 * s), w.multiply(0.060 * s), n.multiply(0.060 * s), GEM, 1f);

        // ---- ด้าม: พันไหมสลับแหวนทอง
        double gl = GRIP * s;
        int gs = 10;
        for (int i = 0; i < gs; i++) {
            Vec3d p0 = o.subtract(a.multiply(gl * i / gs)), p1 = o.subtract(a.multiply(gl * (i + 1) / gs));
            boolean ring = i % 4 == 3;
            m.spec = ring ? 0.8f : 0.08f;
            m.limb(p0, p1, (ring ? 0.058 : 0.046) * s, (ring ? 0.058 : 0.046) * s, ring ? GOLD : WRAP, ring ? 0.7f : 0.55f);
        }
        Vec3d pom = o.subtract(a.multiply(gl + 0.07 * s));
        m.spec = 0.85f;
        m.sphere(pom, 0.078 * s, 8, GOLD, 0.8f);
        m.spec = 0.5f;
        m.gem(pom.subtract(a.multiply(0.09 * s)), a.multiply(0.06 * s), w.multiply(0.040 * s), n.multiply(0.040 * s), GEM, 1f);

        // ---- พู่ไหม: ปมจีน + เส้นไหม 5 สาย พลิ้วเป็นรูปตัว S (กระบี่ยักษ์ไม่มีพู่)
        if (s < 4.0) {
            Vec3d knot = pom.subtract(a.multiply(0.22 * s));
            m.spec = 0.6f;
            m.gem(knot, a.multiply(0.11 * s), w.multiply(0.075 * s), n.multiply(0.075 * s), GOLD, 0.8f);
            m.spec = 0f;
            for (int k = 0; k < 5; k++) {
                int np = 12;
                Vec3d[] pts = new Vec3d[np];
                double ph = k * 1.3;
                double len = (0.85 + 0.12 * (k % 3)) * s;
                for (int i = 0; i < np; i++) {
                    double u = i / (np - 1.0);
                    double sway = Math.sin(time * 0.11 + u * 3.6 + ph) * 0.15 * u * u;
                    double sway2 = Math.cos(time * 0.09 + u * 3.0 + ph * 1.7) * 0.10 * u * u;
                    double spread = (k - 2) * 0.045 * u;
                    pts[i] = knot.subtract(a.multiply(0.06 * s + len * u)).add(w.multiply((sway + spread) * s)).add(n.multiply(sway2 * s));
                }
                Vec3d wide = (k % 2 == 0 ? w : n.add(w).normalize());
                m.ribbon(pts, wide, 0.034 * s, 0.008 * s, k % 2 == 0 ? SILK : SILK2, 0.65f);
            }
        }
        m.twoSided = ts;
        m.spec = sp0;
    }

    /**
     * กระบี่แบบเบา (LOD) สำหรับฝูง 72 เล่ม / ฝนกระบี่นับพัน: ใบ 2-4 ท่อน (โลหะ) + เส้นคม + การ์ดทอง + ด้าม
     * lod -1 = เบาจิ๋ว (กระบี่ที่ปักพื้นแล้ว), 0 = เบา (ฝน), 1 = กลาง (ฝูง)
     */
    static void lite(Mesh m, Vec3d o, Vec3d a, Vec3d w, double s, int lod) {
        Vec3d n = a.crossProduct(w).normalize();
        boolean ts = m.twoSided;
        float sp0 = m.spec;
        m.twoSided = true;
        int seg = lod >= 1 ? 4 : (lod < 0 ? 2 : 3);
        for (int i = 0; i < seg; i++) {
            double u0 = (double) i / seg, u1 = (double) (i + 1) / seg;
            Vec3d c0 = o.add(a.multiply(LEN * s * u0)), c1 = o.add(a.multiply(LEN * s * u1));
            double w0 = hw(u0) * s * 1.25, w1 = hw(u1) * s * 1.25; // ใบเบาขยายความกว้างเล็กน้อยให้เห็นชัดตอนอยู่ไกล
            double t0 = 0.030 * s * (1 - 0.55 * u0), t1 = 0.030 * s * (1 - 0.55 * u1);
            float[] eC0 = Mesh.mix(BL_E, BL_R, u0 * 0.5), eC1 = Mesh.mix(BL_E, BL_R, u1 * 0.5);
            Vec3d L0 = c0.subtract(w.multiply(w0)), R0 = c0.add(w.multiply(w0));
            Vec3d L1 = c1.subtract(w.multiply(w1)), R1 = c1.add(w.multiply(w1));
            Vec3d r0 = c0.add(n.multiply(t0 * 2.0)), r1 = c1.add(n.multiply(t1 * 2.0));
            Vec3d bow0 = a.multiply(BOW * (u0 - 0.5)), bow1 = a.multiply(BOW * (u1 - 0.5));
            Vec3d nl0 = n.subtract(w.multiply(FACET)).add(bow0).normalize(), nl1 = n.subtract(w.multiply(FACET)).add(bow1).normalize();
            Vec3d nr0 = n.add(w.multiply(FACET)).add(bow0).normalize(), nr1 = n.add(w.multiply(FACET)).add(bow1).normalize();
            m.spec = 0.88f;
            m.smoothQuad(new Vec3d[]{L0, r0, r1, L1}, new Vec3d[]{nl0, nl0, nl1, nl1}, new float[][]{eC0, BL_R, BL_R, eC1}, 0.06f);
            m.smoothQuad(new Vec3d[]{r0, R0, R1, r1}, new Vec3d[]{nr0, nr0, nr1, nr1}, new float[][]{BL_R, eC0, eC1, BL_R}, 0.06f);
            if (lod >= 0) {
                // เส้นคมขาวสว่างริมใบ
                m.spec = 0f;
                double ew0 = Math.max(0.01 * s, w0 * 0.16), ew1 = Math.max(0.01 * s, w1 * 0.16);
                for (int sd = -1; sd <= 1; sd += 2) {
                    Vec3d e0 = sd < 0 ? L0 : R0, e1 = sd < 0 ? L1 : R1;
                    m.smoothQuad(new Vec3d[]{e0, e1, e1.subtract(w.multiply(sd * ew1)), e0.subtract(w.multiply(sd * ew0))},
                            new Vec3d[]{n, n, n, n}, new float[][]{EDGE, EDGE, EDGE, EDGE}, 1f);
                }
            }
        }
        double gw = 0.38 * s;
        m.spec = 0.75f;
        m.quad(o.subtract(w.multiply(gw)).subtract(a.multiply(0.035 * s)), o.add(w.multiply(gw)).subtract(a.multiply(0.035 * s)),
                o.add(w.multiply(gw * 0.8)).add(a.multiply(0.10 * s)), o.subtract(w.multiply(gw * 0.8)).add(a.multiply(0.10 * s)), o, GOLD, 0.25f);
        if (lod >= 0) {
            m.spec = lod >= 1 ? 0.12f : 0.7f;
            m.limb(o, o.subtract(a.multiply(GRIP * s)), 0.05 * s, 0.045 * s, lod >= 1 ? WRAP : GOLD_D, 0.2f);
        }
        m.twoSided = ts;
        m.spec = sp0;
    }

    /** รัศมีเรืองรอบใบ (ชั้น additive) — แผ่นแสงบางแผ่ออกจากขอบทั้งสองข้างในระนาบใบ */
    static void aura(Mesh m, Vec3d o, Vec3d a, Vec3d w, double s, double time, float alpha) {
        Vec3d n = a.crossProduct(w).normalize();
        float old = m.alpha;
        boolean ts = m.twoSided;
        m.twoSided = true;
        for (int layer = 0; layer < 3; layer++) {
            double k = 0.8 + layer * 0.8;
            for (int sd = -1; sd <= 1; sd += 2) {
                Vec3d[] E = new Vec3d[12];
                for (int i = 0; i < E.length; i++) {
                    double u = 0.02 + 0.98 * i / (E.length - 1.0);
                    double wob = 1.0 + 0.12 * Math.sin(time * 0.2 + u * 7 + layer * 1.3);
                    E[i] = o.add(a.multiply(LEN * s * u)).add(w.multiply(sd * hw(u) * s * (1.0 + 0.35 * k * wob)));
                }
                m.alpha = alpha * (0.42f - 0.11f * layer);
                m.ribbon(E, w, (0.020 + 0.034 * k) * s, 0.0, layer == 0 ? EDGE : JADE, 1f);
            }
        }
        m.twoSided = ts;
        m.alpha = old;
    }

    /**
     * รอยแสงตามหลัง: ribbon 3 ชั้นตามเส้นทางที่ส่งมา
     * @param pts   จุดแรก = หัวรอย (ใหม่สุด) → ท้ายสุด = จางสุด
     * @param wide  ทิศความกว้างของริบบิ้น (หน่วย)
     */
    static void trail(Mesh m, Vec3d[] pts, Vec3d wide, double width, float alpha) {
        float old = m.alpha;
        boolean ts = m.twoSided;
        m.twoSided = true;
        m.alpha = alpha * 0.26f;
        m.ribbonSmooth(pts, wide, width * 2.6, 0.0, SILK, 1f);
        m.alpha = alpha * 0.55f;
        m.ribbonSmooth(pts, wide, width * 1.2, 0.0, JADE, 1f);
        m.alpha = alpha * 0.95f;
        m.ribbonSmooth(pts, wide, width * 0.40, 0.0, EDGE, 1f);
        m.twoSided = ts;
        m.alpha = old;
    }
}
