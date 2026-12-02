package dev.ascension.rings.client.vfx;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * "ต้นไม้สายฟ้า" ของคัทซีนบรรลุหยวนอิง: โครงกิ่งแตกแขนงแบบเศษส่วนสร้างครั้งเดียวต่อ run (ไม่พึ่ง Minecraft เลย — ทดสอบแยกได้)
 * ลำต้นพุ่งขึ้นจากยอดทารกวิญญาณ -> กิ่งใหญ่กางเป็นทรงพุ่มบนฟ้า -> กิ่งรอง/กิ่งย่อย/ปลายกิ่งบางละเอียด
 * บางกิ่งห้อยลงเป็นม่านสายฟ้า และบางกิ่งเป็นสีทอง แต่ละเส้นมีเวลาเริ่มโตของตัวเอง (โตจากโคนไปปลายตามแม่)
 * หน่วยเป็นบล็อก, ศูนย์กลาง = จุดนั่ง (x,z) และ y = ความสูงเหนือพื้นที่นั่ง
 */
final class CultTree {
    /** เส้นหนึ่งเส้น (polyline) */
    static final class Line {
        double[] x, y, z;
        int n;
        int level;           // 0 = ลำต้น, 1 = กิ่งใหญ่, 2 = กิ่งรอง, 3 = กิ่งย่อย, 4 = ปลายกิ่ง
        double width;        // ความกว้างแกนสว่าง (บล็อก)
        double t0, dur;      // tick ที่เริ่มโต / ใช้เวลาโตเท่าไร
        int hue;             // 0 = ฟ้าขาว, 1 = เขียวหยก, 2 = ทอง
        double phase;        // เฟสกะพริบ
        double dissolve;     // 0..1 ตัวกำหนดลำดับสลายตอนจบ (ค่ามาก = สลายก่อน)
        double depth;        // 0 = ใกล้โคน, 1 = ปลายสุดของทรงพุ่ม
    }

    /** ลูกไฟทองรูปเสี้ยว (ประกายทองลอยในทรงพุ่ม) */
    static final class Arc {
        double x, y, z, size, spin, drift, phase;
    }

    final List<Line> lines = new ArrayList<>();
    final List<Arc> arcs = new ArrayList<>();
    /** ปลายยอดลำต้น (ศูนย์กลางทรงพุ่ม) */
    double crownY;

    static final double BASE_Y = 3.5;
    static final double TRUNK_TOP = 128.0;

    private final Random rnd;

    CultTree(long seed) {
        rnd = new Random(seed);
        build();
    }

    private double rr(double a, double b) {
        return a + rnd.nextDouble() * (b - a);
    }

    private void build() {
        crownY = TRUNK_TOP;
        // ---------- ลำต้น: เส้นหลักหนึ่งเส้น + เส้นเล็กพันกันเป็นเกลียว
        Line trunk = path(0, BASE_Y, 0, 0, 1, 0, TRUNK_TOP - BASE_Y, 0, 1.15, 206, 46, 0.0, 0.5, 7);
        trunk.hue = 0;
        trunk.depth = 0;
        for (int s = 0; s < 9; s++) {
            double ph = s * (Math.PI * 2 / 9) + rnd.nextDouble() * 0.5;
            Line st = new Line();
            int n = 26;
            st.n = n;
            st.x = new double[n];
            st.y = new double[n];
            st.z = new double[n];
            for (int k = 0; k < n; k++) {
                double u = k / (double) (n - 1);
                double rad = 0.6 + 0.8 * Math.sin(u * Math.PI * 3.0 + s) * 0.5 + 4.6 * u * u;
                double ang = ph + u * 15.0;
                st.x[k] = trunk.x[Math.min(trunk.n - 1, (int) Math.round(u * (trunk.n - 1)))] + Math.cos(ang) * rad;
                st.z[k] = trunk.z[Math.min(trunk.n - 1, (int) Math.round(u * (trunk.n - 1)))] + Math.sin(ang) * rad;
                st.y[k] = BASE_Y + (TRUNK_TOP - BASE_Y) * u;
            }
            st.level = 0;
            st.width = 0.32;
            st.t0 = 208 + s * 1.5;
            st.dur = 44;
            st.hue = s % 3 == 0 ? 1 : 0;
            st.phase = rnd.nextDouble() * 6.28;
            st.dissolve = 0.15 + rnd.nextDouble() * 0.2;
            st.depth = 0.05;
            lines.add(st);
        }

        // ---------- กิ่งใหญ่ (กางเป็นทรงพุ่ม) เกิดจากลำต้นช่วงสูง
        int primaries = 18;
        for (int i = 0; i < primaries; i++) {
            double az = i * 2.399963 + rr(-0.3, 0.3);                 // มุมทองคำ กระจายรอบต้น
            double elev = Math.toRadians(rr(30, 74));                  // เงยจากแนวนอน
            double at = rr(0.42, 1.0);                                 // เกิดที่ความสูงไหนของลำต้น
            int k = Math.min(trunk.n - 1, (int) Math.round(at * (trunk.n - 1)));
            double dx = Math.cos(az) * Math.cos(elev), dy = Math.sin(elev), dz = Math.sin(az) * Math.cos(elev);
            double len = rr(88, 142) * (0.70 + 0.30 * at);
            double t0 = trunk.t0 + trunk.dur * k / (double) (trunk.n - 1);
            Line p = path(trunk.x[k], trunk.y[k], trunk.z[k], dx, dy, dz, len, 1, 0.78, t0, rr(34, 46), 0.10, 0.8, 11);
            p.hue = i % 3 == 2 ? 1 : 0;
            p.depth = 0.35;
            spawn(p, 2, 7);
        }
        // ยอดตรงกลาง: พุ่งขึ้นต่ออีกช่วงแล้วแตกเป็นฝอย
        Line top = path(trunk.x[trunk.n - 1], trunk.y[trunk.n - 1], trunk.z[trunk.n - 1], 0, 1, 0, 70, 1, 0.7,
                trunk.t0 + trunk.dur - 4, 40, 0.1, 0.6, 9);
        top.depth = 0.4;
        spawn(top, 2, 7);

        // ---------- ม่านสายฟ้าห้อยลง (เหมือนสายเขียวที่ห้อยจากทรงพุ่มในภาพ)
        int curtains = 14;
        for (int i = 0; i < curtains; i++) {
            Line host = pickLevel(2);
            if (host == null) break;
            int k = host.n / 2 + rnd.nextInt(Math.max(1, host.n / 2));
            k = Math.min(k, host.n - 1);
            double t0 = host.t0 + host.dur * k / (double) Math.max(1, host.n - 1);
            double az = rnd.nextDouble() * 6.28;
            Line c = path(host.x[k], host.y[k], host.z[k], Math.cos(az) * 0.35, -1.0, Math.sin(az) * 0.35,
                    rr(30, 62), 3, 0.30, t0, rr(30, 44), 0.0, 0.0, 7);
            c.hue = rnd.nextInt(3) == 0 ? 0 : 1;
            c.depth = 0.85;
            c.dissolve = 0.5 + rnd.nextDouble() * 0.4;
            // เส้นละเอียดแตกออกจากม่าน
            spawn(c, 4, 2);
        }

        // ---------- สายธารยาวโค้งวนรอบทรงพุ่ม (เหมือนเส้นเขียว/ฟ้าที่ม้วนในภาพ)
        for (int i = 0; i < 30; i++) {
            Line host = pickLevel(2);
            if (host == null) break;
            int k = host.n / 3 + rnd.nextInt(Math.max(1, host.n - host.n / 3));
            k = Math.min(k, host.n - 1);
            double t0 = host.t0 + host.dur * k / (double) Math.max(1, host.n - 1);
            double az = rnd.nextDouble() * 6.28, el = rr(-0.2, 0.7);
            Line sl = path(host.x[k], host.y[k], host.z[k], Math.cos(az), el, Math.sin(az),
                    rr(40, 90), 3, 0.22, t0, rr(30, 42), 0.02, 1.8, 14);
            sl.hue = rnd.nextInt(5) == 0 ? 2 : (rnd.nextBoolean() ? 0 : 1);
            sl.depth = 0.9;
            sl.dissolve = 0.4 + rnd.nextDouble() * 0.5;
        }

        // ---------- ประกายทองรูปเสี้ยว
        for (int i = 0; i < 46; i++) {
            Arc a = new Arc();
            double az = rnd.nextDouble() * 6.283, rad = Math.sqrt(rnd.nextDouble()) * 125;
            a.x = Math.cos(az) * rad;
            a.z = Math.sin(az) * rad;
            a.y = rr(60, 215) + 0.2 * rad;
            a.size = rr(2.0, 6.5);
            a.spin = rr(-1.2, 1.2);
            a.drift = rr(0.02, 0.08);
            a.phase = rnd.nextDouble() * 6.283;
            arcs.add(a);
        }
    }

    private Line pickLevel(int level) {
        List<Line> pool = new ArrayList<>();
        for (Line l : lines) if (l.level == level) pool.add(l);
        return pool.isEmpty() ? null : pool.get(rnd.nextInt(pool.size()));
    }

    /** แตกกิ่งลูกจากแม่ level -> level+1 ตามจำนวนที่กำหนด แล้วเรียกซ้ำจนถึงปลายกิ่ง */
    private void spawn(Line parent, int maxLevel, int count) {
        // ขอบเขตรวม: ลึกสุด level 4 และจำนวนลดลงตามระดับ
        int lv = parent.level + 1;
        if (lv > 4 || (parent.level >= maxLevel + 2)) return;
        int c = lv == 2 ? count : lv == 3 ? Math.max(2, count - 2) : 2;
        if (parent.level == 3 && parent.depth > 0.8) return;
        for (int i = 0; i < c; i++) {
            if (parent.n < 3) return;
            int k = (int) (parent.n * rr(0.25, 0.95));
            k = Math.max(1, Math.min(parent.n - 1, k));
            // ทิศแม่ ณ จุดนั้น
            int k0 = Math.max(0, k - 1), k1 = Math.min(parent.n - 1, k + 1);
            double tx = parent.x[k1] - parent.x[k0], ty = parent.y[k1] - parent.y[k0], tz = parent.z[k1] - parent.z[k0];
            double tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (tl < 1e-6) continue;
            tx /= tl;
            ty /= tl;
            tz /= tl;
            // เลี้ยวออกจากทิศแม่ 24-58 องศา รอบแกนสุ่ม
            double ang = Math.toRadians(rr(14, 44));
            double[] ax = perp(tx, ty, tz, rnd.nextDouble() * 6.283);
            double ca = Math.cos(ang), sa = Math.sin(ang);
            double dx = tx * ca + ax[0] * sa, dy = ty * ca + ax[1] * sa, dz = tz * ca + ax[2] * sa;
            double plen = lineLength(parent);
            double len = plen * rr(0.36, 0.62);
            double w = parent.width * rr(0.55, 0.7);
            double t0 = parent.t0 + parent.dur * k / (double) (parent.n - 1);
            double dur = Math.max(10, Math.min(44, 12 + len * 0.42));
            Line ch = path(parent.x[k], parent.y[k], parent.z[k], dx, dy, dz, len, lv, Math.max(0.1, w), t0, dur,
                    0.04, 0.9, Math.max(5, (int) (len / 5.5)));
            ch.hue = rnd.nextInt(7) == 0 ? 2 : (rnd.nextInt(3) == 0 ? 0 : 1);
            ch.depth = Math.min(1.0, parent.depth + 0.15);
            spawn(ch, maxLevel, count);
        }
    }

    private double lineLength(Line l) {
        double s = 0;
        for (int i = 1; i < l.n; i++) {
            double dx = l.x[i] - l.x[i - 1], dy = l.y[i] - l.y[i - 1], dz = l.z[i] - l.z[i - 1];
            s += Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        return s;
    }

    private static double[] perp(double tx, double ty, double tz, double roll) {
        double ux = 0, uy = 1, uz = 0;
        if (Math.abs(ty) > 0.9) {
            ux = 1;
            uy = 0;
        }
        double ax = ty * uz - tz * uy, ay = tz * ux - tx * uz, az = tx * uy - ty * ux;
        double l = Math.sqrt(ax * ax + ay * ay + az * az);
        ax /= l;
        ay /= l;
        az /= l;
        double bx = ty * az - tz * ay, by = tz * ax - tx * az, bz = tx * ay - ty * ax;
        double c = Math.cos(roll), s = Math.sin(roll);
        return new double[]{ax * c + bx * s, ay * c + by * s, az * c + bz * s};
    }

    /**
     * เดินเส้นหนึ่งเส้นจากจุดเริ่ม: ทิศโค้งช้า ๆ + สั่นแบบสายฟ้า + เอนขึ้นเล็กน้อย (ยกเว้นม่านห้อย)
     * jitter = ความขรุขระต่อก้าว, bend = ความโค้งสะสม
     */
    private Line path(double x0, double y0, double z0, double dx, double dy, double dz, double length, int level,
                      double width, double t0, double dur, double jitter, double bend, int n) {
        double dl = Math.sqrt(dx * dx + dy * dy + dz * dz);
        dx /= dl;
        dy /= dl;
        dz /= dl;
        Line l = new Line();
        l.n = n;
        l.x = new double[n];
        l.y = new double[n];
        l.z = new double[n];
        l.level = level;
        l.width = width;
        l.t0 = t0;
        l.dur = dur;
        l.phase = rnd.nextDouble() * 6.283;
        l.dissolve = rnd.nextDouble();
        double step = length / (n - 1);
        double x = x0, y = y0, z = z0;
        // แกนโค้งสุ่มของเส้นนี้ (ให้โค้งเป็นส่วนโค้งนุ่ม ไม่ซิกแซกล้วน)
        double[] bendAxis = perp(dx, dy, dz, rnd.nextDouble() * 6.283);
        double bendAmt = rr(-bend, bend) * 0.16 * (1.0 + 0.5 * level);
        boolean droop = level == 3 && dy < -0.5 || (level == 3 && width < 0.31);
        for (int k = 0; k < n; k++) {
            l.x[k] = x;
            l.y[k] = y;
            l.z[k] = z;
            double[] j = perp(dx, dy, dz, rnd.nextDouble() * 6.283);
            double jj = jitter * step * (k == 0 ? 0 : 1) * rr(0.2, 1.0);
            // จุดถัดไป
            x += dx * step + j[0] * jj;
            y += dy * step + j[1] * jj;
            z += dz * step + j[2] * jj;
            // เอียงทิศไปตามแกนโค้ง + เอนขึ้นฟ้า (ทรงพุ่ม) / ห้อยลง (ม่าน)
            dx += bendAxis[0] * bendAmt;
            dy += bendAxis[1] * bendAmt + (droop ? -0.02 : (level >= 1 ? 0.03 : 0.0));
            dz += bendAxis[2] * bendAmt;
            double nl = Math.sqrt(dx * dx + dy * dy + dz * dz);
            dx /= nl;
            dy /= nl;
            dz /= nl;
        }
        lines.add(l);
        return l;
    }
}
