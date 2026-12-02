package dev.ascension.rings.client.vfx;

import dev.ascension.rings.WuyouTimeline;
import net.minecraft.util.math.Vec3d;

/**
 * ตัวช่วยเรขาคณิตของวิชาคุมกระบี่ (ไม่พึ่งคลาส Minecraft นอกจาก Vec3d จึงเทสต์เรนเดอร์นอกเกมได้):
 * ท่า (Pose) ของกระบี่แต่ละเล่มในรัศมีหลังไหล่ / วงโคจร / ค่ายปากั้ว / กระบี่ยักษ์ + ก้อนเมฆทอง + เสาแสง
 */
public final class WuyouFx {
    static final Vec3d UP = new Vec3d(0, 1, 0);
    static final float[] GOLD = {1.00f, 0.82f, 0.38f};
    static final float[] GOLD_L = {1.00f, 0.93f, 0.66f};
    static final float[] WHITE = {1.00f, 0.99f, 0.94f};
    static final float[] PALE = {1.00f, 0.95f, 0.78f};

    private WuyouFx() {}

    /** ท่าของกระบี่: o = จุดการ์ด, a = ทิศปลาย, w = ทิศความกว้าง, s = สเกล */
    public static final class Pose {
        public Vec3d o, a, w;
        public double s;
        /** ขยายความกว้างใบ (กระบี่ยักษ์ให้ใบกว้างกว่าสัดส่วนปกติ) */
        public double wmul = 1.0;

        public Pose(Vec3d o, Vec3d a, Vec3d w, double s) {
            this.o = o;
            this.a = a;
            this.w = w;
            this.s = s;
        }

        /** ปลายกระบี่ */
        public Vec3d tip() {
            return o.add(a.multiply(WuyouSwordModel.LEN * s));
        }

        /** กึ่งกลางใบ */
        public Vec3d mid() {
            return o.add(a.multiply(WuyouSwordModel.LEN * s * 0.5));
        }

        /** ท้ายด้าม */
        public Vec3d pommel() {
            return o.subtract(a.multiply((WuyouSwordModel.GRIP + 0.07) * s));
        }
    }

    /** เวกเตอร์หน่วยตั้งฉากกับ a โดยเอนไปทาง hint */
    public static Vec3d perp(Vec3d a, Vec3d hint) {
        Vec3d[] tries = {hint, new Vec3d(1, 0, 0), new Vec3d(0, 0, 1), UP};
        for (Vec3d h : tries) {
            Vec3d p = h.subtract(a.multiply(h.dotProduct(a)));
            if (p.lengthSquared() > 1.0e-6) return p.normalize();
        }
        return new Vec3d(1, 0, 0);
    }

    public static Vec3d norm(Vec3d v) {
        return v.lengthSquared() < 1.0e-9 ? UP : v.normalize();
    }

    public static Pose lerp(Pose p, Pose q, double k) {
        Vec3d o = Mesh.lerp(p.o, q.o, k);
        Vec3d a = norm(Mesh.lerp(p.a, q.a, k));
        Vec3d w = perp(a, Mesh.lerp(p.w, q.w, k));
        return new Pose(o, a, w, p.s + (q.s - p.s) * k);
    }

    /** ท่าที่ปลายกระบี่ชี้ตามทิศเคลื่อนที่ dir (ใช้ตอนบิน) โดยกลิ้ง roll รอบแกนกระบี่ */
    public static Pose flying(Vec3d guard, Vec3d dir, double s, double roll) {
        Vec3d a = norm(dir);
        Vec3d w0 = perp(a, UP.crossProduct(a).lengthSquared() > 1.0e-6 ? UP.crossProduct(a) : new Vec3d(1, 0, 0));
        Vec3d w1 = a.crossProduct(w0).normalize();
        return new Pose(guard, a, w0.multiply(Math.cos(roll)).add(w1.multiply(Math.sin(roll))), s);
    }

    /** วาดกระบี่ 1 เล่ม: ชั้นทึบ + (ถ้ามี) ชั้นเรืองแสง; lod: 0 เบาสุด, 1 กลาง, 2 เต็ม */
    static void draw(Mesh solid, Mesh glow, Pose p, double time, int lod, float alpha) {
        float oa = solid.alpha;
        solid.alpha = alpha;
        if (lod >= 2) {
            Vec3d ww = p.w.multiply(p.wmul);
            WuyouSwordModel.build(solid, p.o, p.a, ww, p.s, time, 1f);
            if (glow != null) WuyouSwordModel.aura(glow, p.o, p.a, ww, p.s, time, alpha * 0.8f);
        } else {
            WuyouSwordModel.lite(solid, p.o, p.a, p.w, p.s, lod);
        }
        solid.alpha = oa;
    }

    // ------------------------------------------------------------------ รัศมีกระบี่ 72 เล่มหลังไหล่ (สภาพพร้อมรบ)

    private static final double[] HALO_S = {0.20, 0.27, 0.34};
    private static final double[] HALO_G = {0.42, 0.56, 0.72};

    /** i = 0..71 ; feet = ตำแหน่งเท้า ; yawDeg = ทิศที่ตัวละครหันหน้า (องศาแบบ Minecraft) */
    public static Pose haloPose(int i, Vec3d feet, double yawDeg, double time) {
        int j = i / 24, n = i % 24;
        double yaw = Math.toRadians(yawDeg);
        Vec3d f = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3d back = f.multiply(-1);
        Vec3d right = f.crossProduct(UP).normalize();
        Vec3d c = feet.add(0, 1.45 + 0.04 * Math.sin(time * 0.05 + j), 0).add(back.multiply(0.95 + 0.08 * j));
        double ang = n * Math.PI * 2 / 24 + j * Math.PI / 24 + time * 0.010 * (j % 2 == 0 ? 1 : -1);
        Vec3d radial = right.multiply(Math.cos(ang)).add(UP.multiply(Math.sin(ang)));
        Vec3d tangent = right.multiply(-Math.sin(ang)).add(UP.multiply(Math.cos(ang)));
        Vec3d a = radial.add(back.multiply(0.28)).normalize();
        Vec3d w = perp(a, tangent);
        return new Pose(c.add(radial.multiply(HALO_G[j])), a, w, HALO_S[j]);
    }

    // ------------------------------------------------------------------ ค่ายกลโคจร 3 วง (เหมือนวงแหวนดาราศาสตร์)

    /** วงโคจร 6 วง (3 ระนาบ x ในวง/นอกวง) วงละ 12 เล่ม = 72 เล่ม */
    static final int RINGS = 6, PER_RING = 12;
    public static final double[] RING_R = {3.6, 3.6, 3.6, 4.9, 4.9, 4.9};
    static final double[] RING_SPIN = {0.12, -0.10, 0.08, -0.07, 0.09, -0.11};
    static final double[] RING_S = {0.50, 0.50, 0.50, 0.62, 0.62, 0.62};

    private static Vec3d[] ringBasis(int j) {
        return switch (j % 3) {
            case 0 -> new Vec3d[]{new Vec3d(1, 0, 0), new Vec3d(0, 0, 1)};
            case 1 -> {
                double t = Math.toRadians(60);
                yield new Vec3d[]{new Vec3d(1, 0, 0), new Vec3d(0, Math.sin(t), Math.cos(t))};
            }
            default -> {
                double t = Math.toRadians(60);
                yield new Vec3d[]{new Vec3d(0, 0, 1), new Vec3d(Math.cos(t), Math.sin(t), 0)};
            }
        };
    }

    /** ตำแหน่งบนวงโคจรของกระบี่ i ที่เวลา time; center = ศูนย์กลางตัวผู้ร่าย; radiusScale ใช้ตอนขยายวง/หุบวง */
    public static Pose ringPose(int i, Vec3d center, double time, double radiusScale) {
        int j = i / PER_RING, n = i % PER_RING;
        Vec3d[] b = ringBasis(j);
        Vec3d u = b[0], v = b[1];
        Vec3d nrm = u.crossProduct(v).normalize();
        double phi = n * Math.PI * 2 / PER_RING + j * 0.52 + RING_SPIN[j] * time;
        double R = RING_R[j] * radiusScale;
        Vec3d pos = center.add(u.multiply(Math.cos(phi) * R)).add(v.multiply(Math.sin(phi) * R));
        double sg = Math.signum(RING_SPIN[j]);
        Vec3d tangent = u.multiply(-Math.sin(phi) * sg).add(v.multiply(Math.cos(phi) * sg));
        return new Pose(pos.subtract(tangent.multiply(WuyouSwordModel.LEN * RING_S[j] * 0.5)), tangent, nrm, RING_S[j]);
    }

    // ------------------------------------------------------------------ ค่ายปากั้ว: กระบี่ปักพื้น 8 ทิศ x 9 เล่ม

    static final double BAGUA_S = 0.85;

    /** ท่าของกระบี่ที่ปักแล้ว (k = ทิศ 0..7, j = 0..8) รอบจุดกลาง c (ระดับพื้น) */
    public static Pose baguaPose(int k, int j, Vec3d c) {
        double alpha = k * Math.PI / 4 + Math.PI / 8;
        double off = j - (WuyouTimeline.BAGUA_PER - 1) / 2.0;
        double ang = alpha + off * 0.066;
        double rad = WuyouTimeline.BAGUA_RING + 0.18 * Math.abs(off);
        Vec3d radial = new Vec3d(Math.cos(ang), 0, Math.sin(ang));
        Vec3d tangent = new Vec3d(-Math.sin(ang), 0, Math.cos(ang));
        // พัดกระบี่: เล่มกลางสูงสุดและตั้งตรง เล่มริมเอนออกด้านข้างและเตี้ยลง
        Vec3d a = radial.multiply(-0.20).add(tangent.multiply(off * 0.05)).add(0, -1, 0).normalize();
        double s = BAGUA_S * (1.0 - 0.055 * Math.abs(off));
        double sunk = 0.30 + 0.25 * WuyouTimeline.hash(k, j);
        Vec3d tip = c.add(radial.multiply(rad)).add(0, -sunk, 0);
        Vec3d o = tip.subtract(a.multiply(WuyouSwordModel.LEN * s));
        return new Pose(o, a, tangent, s);
    }

    // ------------------------------------------------------------------ กระบี่ยักษ์

    /**
     * ท่าของกระบี่ยักษ์ที่หมุนรอบท้ายด้าม pivot ในระนาบตั้ง (fwd, up): theta จากแนวตั้ง (0 = ชี้ฟ้า, 90° = แนวนอนชี้ไปหน้า)
     * twist = บิดใบกระบี่ให้เห็นด้านแบนจากด้านหลัง (เรเดียน)
     */
    public static Pose giantPose(Vec3d pivot, Vec3d fwd, double theta, double twist, double s) {
        Vec3d a = UP.multiply(Math.cos(theta)).add(fwd.multiply(Math.sin(theta)));
        Vec3d w0 = fwd.multiply(Math.cos(theta)).subtract(UP.multiply(Math.sin(theta)));
        Vec3d side = new Vec3d(-fwd.z, 0, fwd.x);
        Vec3d w = w0.multiply(Math.cos(twist)).add(side.multiply(Math.sin(twist)));
        Vec3d o = pivot.add(a.multiply((WuyouSwordModel.GRIP + 0.07) * s));
        Pose p = new Pose(o, a, w, s);
        p.wmul = 1.9;
        return p;
    }

    // ------------------------------------------------------------------ ก้อนเมฆสีทอง / เสาแสง

    /**
     * เมฆทอง: กลุ่มก้อนกลมซ้อนกันหลายชั้น วาดในชั้น additive (แสงทองฟุ้ง) ; radius = รัศมีทั้งก้อน, alpha 0..1
     */
    static void cloud(Mesh m, Vec3d c, double radius, double time, float alpha) {
        if (alpha <= 0.003f || radius <= 0.1) return;
        float old = m.alpha;
        boolean ts = m.twoSided;
        m.twoSided = true;
        int big = 46, small = 70;
        for (int i = 0; i < big; i++) {
            double h1 = WuyouTimeline.hash(i, 1), h2 = WuyouTimeline.hash(i, 2), h3 = WuyouTimeline.hash(i, 3);
            double r = radius * Math.sqrt(h1) * 0.92;
            double ang = h2 * Math.PI * 2 + time * 0.004 * (0.6 + h3);
            double thick = 3.2 * (1.0 - r / radius * 0.8);
            Vec3d p = c.add(Math.cos(ang) * r, (h3 - 0.5) * thick + 0.5 * Math.sin(time * 0.03 + i), Math.sin(ang) * r);
            double pr = (3.4 + 3.6 * h3) * (0.55 + 0.45 * Math.min(1.0, radius / 8.0)) * (1.0 - 0.35 * r / radius);
            m.alpha = alpha * 0.16f;
            m.sphere(p, pr, 5, i % 3 == 0 ? PALE : GOLD, 1f);
        }
        for (int i = 0; i < small; i++) {
            double h1 = WuyouTimeline.hash(i, 11), h2 = WuyouTimeline.hash(i, 12), h3 = WuyouTimeline.hash(i, 13);
            double r = radius * Math.sqrt(h1) * 0.85;
            double ang = h2 * Math.PI * 2 + time * 0.006 * (0.6 + h3);
            Vec3d p = c.add(Math.cos(ang) * r, (h3 - 0.5) * 2.2 + 0.4 * Math.sin(time * 0.05 + i * 1.7), Math.sin(ang) * r);
            m.alpha = alpha * 0.22f;
            m.sphere(p, 1.4 + 1.6 * h3, 3, i % 4 == 0 ? WHITE : GOLD_L, 1f);
        }
        m.twoSided = ts;
        m.alpha = old;
    }

    /** เสาแสงทรงกระบอกทอง-ขาว (additive) */
    static void beam(Mesh m, Vec3d base, double height, double r, double spin, float alpha) {
        float old = m.alpha;
        boolean ts = m.twoSided;
        m.alpha = alpha;
        m.twoSided = true;
        int as = 20, hs = 8;
        for (int i = 0; i < hs; i++) {
            double y0 = height * i / hs, y1 = height * (i + 1) / hs;
            double w0 = r * (1.0 + 0.2 * Math.sin(i * 0.9 + spin)), w1 = r * (1.0 + 0.2 * Math.sin((i + 1) * 0.9 + spin));
            for (int j = 0; j < as; j++) {
                double a0 = 2 * Math.PI * j / as + spin * 0.5, a1 = 2 * Math.PI * (j + 1) / as + spin * 0.5;
                float[] col = (j & 1) == 0 ? WHITE : GOLD;
                Vec3d n0 = new Vec3d(Math.cos(a0), 0, Math.sin(a0)), n1 = new Vec3d(Math.cos(a1), 0, Math.sin(a1));
                m.v(base.add(n0.multiply(w0)).add(0, y0, 0), n0, col, 1f);
                m.v(base.add(n1.multiply(w0)).add(0, y0, 0), n1, col, 1f);
                m.v(base.add(n1.multiply(w1)).add(0, y1, 0), n1, col, 1f);
                m.v(base.add(n0.multiply(w1)).add(0, y1, 0), n0, col, 1f);
            }
        }
        m.twoSided = ts;
        m.alpha = old;
    }

    /** วงแหวนแบนในระนาบที่กำหนด (additive) */
    static void flatRing(Mesh m, Vec3d c, Vec3d ex, Vec3d ey, double r0, double r1, float[] col, float alpha) {
        float old = m.alpha;
        m.alpha = alpha;
        SymbolModel.ring(m, c, ex, ey, r0, r1, col, 1f);
        m.alpha = old;
    }
}
