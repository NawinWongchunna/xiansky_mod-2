package dev.ascension.rings.client.vfx;

import dev.ascension.rings.PhoenixTimeline;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * VFX "ขุดดินจริง" ของกระบี่เทพสงครามนรกเพลิงวิหค (ตอนเรียกกระบี่ขึ้นจากหลุม และตอนดิ่งปักพื้น)
 *
 * หลักคิด: server ลบบล็อกจริงตามตาราง {@link PhoenixTimeline#digTick} ที่นี่คำนวณตารางเดียวกัน แล้ว "จำลองฟิสิกส์ครั้งเดียว"
 * ของก้อนดิน/หินที่หลุดออกจากบล็อกที่หายไป (แรงโน้มถ่วง ชนผนังหลุม เด้ง ตกกลับลงหลุม ตกลาวาแล้วไหม้หาย กองอยู่รอบปากหลุม)
 * เก็บเป็นตารางตำแหน่งต่อ tick แล้วตอนวาดอ่านตามเวลา — เฟรมละไม่กี่ร้อยจุดยอด ไม่มีสถานะ ไม่ต้องซิงก์เครือข่าย
 * ก้อนดินเป็น "ก้อนขรุขระโค้งมน" (ไม่ใช่กล่อง) สีมาจากบล็อกจริงที่ตำแหน่งนั้น ฝุ่นเป็นกลุ่มควันนุ่มผสมสีดิน
 */
final class PhoenixEarth {
    /** แรงโน้มถ่วง (บล็อก/tick²) ใกล้เคียงบล็อกร่วงของเกม */
    static final double G = 0.045;
    static final int SIM_END_SUMMON = PhoenixTimeline.DIG_END + 30;
    static final int SIM_END_CRATER = 70;

    private static final float[] LAVA = {1.00f, 0.42f, 0.08f};
    private static final float[] HOT = PhoenixSwordModel.HOT;
    private static final float[] WARM = {1.00f, 0.58f, 0.20f};

    interface Ground {
        double at(double x, double z);
    }

    // ================================================================== หลุม (ตารางเวลาขุด)

    static final class Pit {
        final int R, layers;
        /** tick (นับจากเริ่มเฟส) ที่เซลล์ถูกขุด [layer][dx+R][dz+R] — -1 = ไม่ขุด */
        final int[][][] tick;
        final double cx, cz, y0;
        final Ground ground;
        /** ชั้นที่เป็นลาวา (-1 = ไม่มี) */
        final int lavaLayer;

        Pit(int R, int layers, Vec3d site, Ground g, int lavaLayer) {
            this.R = R;
            this.layers = layers;
            this.tick = new int[layers][2 * R + 1][2 * R + 1];
            for (int[][] a : tick) for (int[] b : a) java.util.Arrays.fill(b, -1);
            this.cx = site.x;
            this.cz = site.z;
            this.y0 = site.y;
            this.ground = g;
            this.lavaLayer = lavaLayer;
        }

        int tk(int layer, int dx, int dz) {
            if (layer < 0 || layer >= layers || dx < -R || dx > R || dz < -R || dz > R) return -1;
            return tick[layer][dx + R][dz + R];
        }

        double groundAt(double x, double z) {
            return ground == null ? y0 : ground.at(x, z);
        }

        /** จุด (x,y,z) ที่เวลา t อยู่ในดิน/หินที่ยังไม่ถูกขุดหรือไม่ */
        boolean solid(double x, double y, double z, double t) {
            int dx = (int) Math.round(x - cx), dz = (int) Math.round(z - cz);
            if (tk(0, dx, dz) >= 0) {
                if (y >= y0) return false;
                int layer = (int) Math.floor(y0 - y);
                if (layer >= layers) return true;
                int k = tk(layer, dx, dz);
                return k < 0 || k > t;
            }
            return y < groundAt(x, z);
        }

        /** จุดนี้จมลงในลาวาที่ก้นหลุมแล้วหรือไม่ */
        boolean lava(double x, double y, double z, double t) {
            if (lavaLayer < 0) return false;
            int dx = (int) Math.round(x - cx), dz = (int) Math.round(z - cz);
            int k = tk(lavaLayer, dx, dz);
            if (k < 0 || k > t) return false;
            return y < y0 - lavaLayer - 0.12;
        }
    }

    // ================================================================== ก้อนดินที่จำลองไว้

    static final class Clod {
        int birth, n;
        float[] x, y, z, a;
        double size;
        double ax, ay, az;
        long seed;
        /** ชั้นที่ก้อนนี้หลุดมา (กำหนดสี) / ร้อนแค่ไหน (0..1) */
        int layer;
        double heat;
        boolean persistent, absorbed, slump;
        /** tick สัมบูรณ์ที่นิ่งครั้งสุดท้าย / ที่จมลาวา */
        int restTick = -1, absTick = -1;
    }

    /** เหตุการณ์ที่ทำให้เกิดฝุ่น/ประกาย: ก้อนดินกระแทกพื้น (lava=false) หรือตกลงลาวา (lava=true) */
    static final class Burst {
        final int tick;
        final double x, y, z, s;
        final boolean lava;

        Burst(int tick, double x, double y, double z, double s, boolean lava) {
            this.tick = tick;
            this.x = x;
            this.y = y;
            this.z = z;
            this.s = s;
            this.lava = lava;
        }
    }

    static final class Data {
        Pit pit;
        final List<Clod> clods = new ArrayList<>();
        final List<Burst> bursts = new ArrayList<>();
        int end;
    }

    private static double hash(double x) {
        double s = Math.sin(x * 127.1 + 311.7) * 43758.5453;
        return s - Math.floor(s);
    }

    // ------------------------------------------------------------------ จำลองก้อนดินหนึ่งก้อน

    private static void simulate(Data d, Clod c, double x, double y, double z, double vx, double vy, double vz, double w) {
        Pit pit = d.pit;
        int n = Math.max(2, d.end - c.birth + 1);
        c.n = n;
        c.x = new float[n];
        c.y = new float[n];
        c.z = new float[n];
        c.a = new float[n];
        double r = c.size * 0.40;
        double ang = 0;
        boolean rest = false, gone = false, landed = false;
        for (int k = 0; k < n; k++) {
            double t = c.birth + k;
            c.x[k] = (float) x;
            c.y[k] = (float) y;
            c.z[k] = (float) z;
            c.a[k] = (float) ang;
            if (gone) continue;
            if (rest) {
                if (pit.solid(x, y - r - 0.08, z, t)) continue;
                rest = false;
            }
            for (int s = 0; s < 2 && !gone; s++) {
                vy -= G * 0.5;
                double ny = y + vy * 0.5;
                double probe = vy < 0 ? ny - r : ny + r * 0.5;
                if (pit.solid(x, probe, z, t)) {
                    if (vy < 0) {
                        double sp = -vy;
                        if (!landed && sp > 0.11) {
                            landed = true;
                            d.bursts.add(new Burst((int) t, x, y - r, z, Math.min(1.5, sp * (0.6 + c.size * 2.2)), false));
                        }
                        vy = sp * 0.30;
                        vx *= 0.60;
                        vz *= 0.60;
                        w *= 0.5;
                        if (vy < 0.05) {
                            vy = 0;
                            vx *= 0.4;
                            vz *= 0.4;
                            w = 0;
                            rest = true;
                            c.restTick = (int) t;
                            for (int q = 0; q < 8 && !pit.solid(x, y - r - 0.03, z, t); q++) y -= 0.03;
                        }
                    } else {
                        vy = 0;
                    }
                } else {
                    y = ny;
                }
                double nx = x + vx * 0.5;
                if (pit.solid(nx + Math.signum(vx) * r, y, z, t)) vx = -vx * 0.30;
                else x = nx;
                double nz = z + vz * 0.5;
                if (pit.solid(x, y, nz + Math.signum(vz) * r, t)) vz = -vz * 0.30;
                else z = nz;
                if (pit.lava(x, y - r, z, t)) {
                    gone = true;
                    c.absorbed = true;
                    c.absTick = (int) t;
                    d.bursts.add(new Burst((int) t, x, y, z, 0.8 + c.size * 1.5, true));
                }
            }
            ang += w;
        }
    }

    private static Clod newClod(Random rng, int birth, int layer, double size, boolean slump) {
        Clod c = new Clod();
        c.birth = birth;
        c.layer = layer;
        c.size = size;
        c.slump = slump;
        double th = rng.nextDouble() * 2 * Math.PI, ph = Math.acos(2 * rng.nextDouble() - 1);
        c.ax = Math.sin(ph) * Math.cos(th);
        c.ay = Math.cos(ph);
        c.az = Math.sin(ph) * Math.sin(th);
        c.seed = rng.nextLong();
        c.persistent = size >= 0.20 || rng.nextDouble() < 0.28;
        return c;
    }

    // ------------------------------------------------------------------ หลุมตอนเรียกกระบี่ (K ครั้งแรก)

    static Data summon(int seed, Vec3d site, Ground g) {
        final int R = (int) Math.ceil(PhoenixTimeline.PIT_R + 1.0);
        Data d = new Data();
        d.end = SIM_END_SUMMON;
        d.pit = new Pit(R, PhoenixTimeline.PIT_DEPTH, site, g, PhoenixTimeline.PIT_DEPTH - 1);
        for (int L = 0; L < PhoenixTimeline.PIT_DEPTH; L++)
            for (int dx = -R; dx <= R; dx++)
                for (int dz = -R; dz <= R; dz++) d.pit.tick[L][dx + R][dz + R] = PhoenixTimeline.digTick(L, dx, dz, seed);
        Random rng = new Random(seed * 2654435761L + 17L);
        for (int L = 0; L < PhoenixTimeline.PIT_DEPTH; L++) {
            for (int dx = -R; dx <= R; dx++) {
                for (int dz = -R; dz <= R; dz++) {
                    int tk = d.pit.tk(L, dx, dz);
                    if (tk < 0) continue;
                    double p = L == 0 ? 1.75 : (L == 1 ? 1.5 : (L == 2 ? 1.25 : 0.75));
                    int cnt = (int) p + (rng.nextDouble() < p - (int) p ? 1 : 0);
                    double dd = Math.sqrt((double) dx * dx + (double) dz * dz);
                    double boost = 1.0 + 0.45 * Math.exp(-(tk - PhoenixTimeline.DIG_START) / 7.0);
                    for (int j = 0; j < cnt; j++) {
                        boolean big = rng.nextDouble() < 0.09;
                        double size = big ? 0.36 + 0.22 * rng.nextDouble() : 0.13 + 0.20 * Math.pow(rng.nextDouble(), 1.6);
                        Clod c = newClod(rng, tk + rng.nextInt(3), L, size, false);
                        double ux, uz;
                        if (dd < 0.4) {
                            double a = rng.nextDouble() * 2 * Math.PI;
                            ux = Math.cos(a);
                            uz = Math.sin(a);
                        } else {
                            ux = dx / dd;
                            uz = dz / dd;
                        }
                        double vr = (0.04 + 0.20 * Math.pow(rng.nextDouble(), 1.2)) * (0.85 + 0.3 * boost);
                        double vt = (rng.nextDouble() - 0.35) * 0.06;
                        double vy = (0.30 + 0.08 * L + 0.32 * rng.nextDouble() + 0.10 * (1 - Math.min(1, dd / PhoenixTimeline.PIT_R))) * boost;
                        double px = site.x + dx + (rng.nextDouble() - 0.5) * 0.5;
                        double pz = site.z + dz + (rng.nextDouble() - 0.5) * 0.5;
                        double py = site.y - L - 0.5 + (rng.nextDouble() - 0.5) * 0.3;
                        c.heat = L >= 2 ? 0.45 + 0.55 * rng.nextDouble() : (L == 1 ? 0.12 * rng.nextDouble() : 0.0);
                        simulate(d, c, px, py, pz, ux * vr - uz * vt, vy, uz * vr + ux * vt, (0.12 + 0.35 * rng.nextDouble()) * (rng.nextBoolean() ? 1 : -1));
                        d.clods.add(c);
                    }
                }
            }
        }
        // ดินผนังหลุมไหลร่วงตามที่ขุดลึกลง
        List<int[]> wall = new ArrayList<>();
        for (int L = 0; L < PhoenixTimeline.PIT_DEPTH - 1; L++)
            for (int dx = -R; dx <= R; dx++)
                for (int dz = -R; dz <= R; dz++) {
                    int tk = d.pit.tk(L, dx, dz);
                    if (tk < 0) continue;
                    if (d.pit.tk(L, dx + 1, dz) < 0 || d.pit.tk(L, dx - 1, dz) < 0 || d.pit.tk(L, dx, dz + 1) < 0 || d.pit.tk(L, dx, dz - 1) < 0)
                        wall.add(new int[]{L, dx, dz, tk});
                }
        for (int i = 0; i < 30 && !wall.isEmpty(); i++) {
            int[] w = wall.get(rng.nextInt(wall.size()));
            int birth = Math.min(PhoenixTimeline.DIG_END + 24, w[3] + 6 + rng.nextInt(44));
            double size = 0.10 + 0.14 * rng.nextDouble();
            Clod c = newClod(rng, birth, w[0], size, true);
            c.persistent = false;
            double dd = Math.max(0.5, Math.sqrt((double) w[1] * w[1] + (double) w[2] * w[2]));
            double ix = -w[1] / dd, iz = -w[2] / dd;
            double px = site.x + w[1] + ix * 0.12, pz = site.z + w[2] + iz * 0.12, py = site.y - w[0] - 0.5;
            c.heat = w[0] >= 2 ? 0.4 : 0.0;
            simulate(d, c, px, py, pz, ix * (0.01 + 0.03 * rng.nextDouble()), 0.0, iz * (0.01 + 0.03 * rng.nextDouble()), 0.2 * (rng.nextDouble() - 0.5));
            d.clods.add(c);
        }
        return d;
    }

    // ------------------------------------------------------------------ หลุมกระแทกตอนกระบี่ดิ่งปักพื้น

    /** รูปหลุมกระแทกต้องตรงกับ PhoenixSwordServer.carveCrater (ชั้น 0 รัศมี 2.7, ชั้น 1 รัศมี 1.7, เว้นแกนกลาง 0.75) */
    static Data crater(int seed, Vec3d plant, Ground g) {
        final int R = 3;
        Data d = new Data();
        d.end = SIM_END_CRATER;
        d.pit = new Pit(R, 2, plant, g, -1);
        for (int L = 0; L < 2; L++) {
            double outer = L == 0 ? 2.7 : 1.7;
            for (int dx = -R; dx <= R; dx++)
                for (int dz = -R; dz <= R; dz++) {
                    double dd = Math.sqrt((double) dx * dx + (double) dz * dz);
                    if (dd >= 0.75 && dd <= outer) d.pit.tick[L][dx + R][dz + R] = 0;
                }
        }
        Random rng = new Random(seed * 40503L + 99L);
        for (int L = 0; L < 2; L++)
            for (int dx = -R; dx <= R; dx++)
                for (int dz = -R; dz <= R; dz++) {
                    if (d.pit.tk(L, dx, dz) < 0) continue;
                    double dd = Math.sqrt((double) dx * dx + (double) dz * dz);
                    int cnt = (L == 0 ? 2 : 1) + (rng.nextDouble() < 0.5 ? 1 : 0);
                    for (int j = 0; j < cnt; j++) {
                        boolean big = rng.nextDouble() < 0.10;
                        double size = big ? 0.38 + 0.25 * rng.nextDouble() : 0.14 + 0.22 * Math.pow(rng.nextDouble(), 1.5);
                        Clod c = newClod(rng, rng.nextInt(3), L, size, false);
                        double a = Math.atan2(dz, dx) + (rng.nextDouble() - 0.5) * 0.9;
                        double ux = Math.cos(a), uz = Math.sin(a);
                        double vr = 0.12 + 0.34 * Math.pow(rng.nextDouble(), 1.1);
                        double vy = 0.30 + 0.38 * rng.nextDouble();
                        double px = plant.x + dx + (rng.nextDouble() - 0.5) * 0.4;
                        double pz = plant.z + dz + (rng.nextDouble() - 0.5) * 0.4;
                        double py = plant.y - L - 0.45;
                        c.heat = rng.nextDouble() < 0.5 ? 0.5 * rng.nextDouble() : 0.0;
                        simulate(d, c, px, py, pz, ux * vr, vy, uz * vr, (0.15 + 0.4 * rng.nextDouble()) * (rng.nextBoolean() ? 1 : -1));
                        d.clods.add(c);
                    }
                }
        return d;
    }

    // ================================================================== ก้อนดินหนึ่งก้อน (ตาข่ายขรุขระโค้งมน)

    private static final double[][] ICO_V;
    private static final int[][] ICO_F = {
            {0, 11, 5}, {0, 5, 1}, {0, 1, 7}, {0, 7, 10}, {0, 10, 11}, {1, 5, 9}, {5, 11, 4}, {11, 10, 2}, {10, 7, 6}, {7, 1, 8},
            {3, 9, 4}, {3, 4, 2}, {3, 2, 6}, {3, 6, 8}, {3, 8, 9}, {4, 9, 5}, {2, 4, 11}, {6, 2, 10}, {8, 6, 7}, {9, 8, 1}};
    /** ก้อนใหญ่ใช้ตาข่ายละเอียดขึ้น (แบ่งสามเหลี่ยมละ 4) */
    private static final double[][] HI_V;
    private static final int[][] HI_F;

    static {
        double p = (1 + Math.sqrt(5)) / 2;
        double[][] v = {{-1, p, 0}, {1, p, 0}, {-1, -p, 0}, {1, -p, 0}, {0, -1, p}, {0, 1, p}, {0, -1, -p}, {0, 1, -p}, {p, 0, -1}, {p, 0, 1}, {-p, 0, -1}, {-p, 0, 1}};
        for (double[] a : v) {
            double l = Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
            a[0] /= l;
            a[1] /= l;
            a[2] /= l;
        }
        ICO_V = v;
        List<double[]> hv = new ArrayList<>();
        for (double[] a : v) hv.add(a);
        List<int[]> hf = new ArrayList<>();
        java.util.Map<Long, Integer> mid = new java.util.HashMap<>();
        for (int[] f : ICO_F) {
            int[] m = new int[3];
            for (int e = 0; e < 3; e++) {
                int a = f[e], b = f[(e + 1) % 3];
                long key = (long) Math.min(a, b) * 1000L + Math.max(a, b);
                Integer id = mid.get(key);
                if (id == null) {
                    double[] pa = hv.get(a), pb = hv.get(b);
                    double x = pa[0] + pb[0], y = pa[1] + pb[1], z = pa[2] + pb[2];
                    double l = Math.sqrt(x * x + y * y + z * z);
                    hv.add(new double[]{x / l, y / l, z / l});
                    id = hv.size() - 1;
                    mid.put(key, id);
                }
                m[e] = id;
            }
            hf.add(new int[]{f[0], m[0], m[2]});
            hf.add(new int[]{f[1], m[1], m[0]});
            hf.add(new int[]{f[2], m[2], m[1]});
            hf.add(new int[]{m[0], m[1], m[2]});
        }
        HI_V = hv.toArray(new double[0][]);
        HI_F = hf.toArray(new int[0][]);
    }

    /** เมทริกซ์หมุนรอบแกน (ax,ay,az) หน่วย มุม ang (Rodrigues) -> m[9] แถวต่อแถว */
    private static void rot(double ax, double ay, double az, double ang, double[] m) {
        double c = Math.cos(ang), s = Math.sin(ang), k = 1 - c;
        m[0] = c + ax * ax * k;
        m[1] = ax * ay * k - az * s;
        m[2] = ax * az * k + ay * s;
        m[3] = ay * ax * k + az * s;
        m[4] = c + ay * ay * k;
        m[5] = ay * az * k - ax * s;
        m[6] = az * ax * k - ay * s;
        m[7] = az * ay * k + ax * s;
        m[8] = c + az * az * k;
    }

    private static final double[] RM = new double[9];
    private static final double[] LX = new double[1200], LY = new double[1200], LZ = new double[1200];
    private static final double[] NX = new double[1200], NY = new double[1200], NZ = new double[1200];
    private static final float[][] LC = new float[1200][3];
    private static final float[] LE = new float[1200];

    /**
     * ก้อนดิน: รัศมีเฉลี่ย r ที่ c หมุนด้วย rm สีฐาน base (ยังไม่คูณแสงโลก) heat 0..1 = ร้อนจากลาวา (ด้านล่างแดงเรือง)
     * cover != null = ด้านบนบางจุดมีหญ้าติด
     */
    private static void lump(Mesh m, double cx, double cy, double cz, double r, long seed, float[] base, double heat, float[] cover, float light) {
        boolean hi = r > 0.17;
        double[][] uv = hi ? HI_V : ICO_V;
        int[][] fc = hi ? HI_F : ICO_F;
        double s0 = (seed & 1023) * 0.0097, s1 = ((seed >> 10) & 1023) * 0.0113, s2 = ((seed >> 20) & 1023) * 0.0089, s3 = ((seed >> 30) & 1023) * 0.0131;
        double sx = 0.86 + 0.34 * hash(seed * 0.00137 + 1), sy = 0.74 + 0.34 * hash(seed * 0.00173 + 2), sz = 0.86 + 0.34 * hash(seed * 0.00119 + 3);
        int nv = uv.length;
        for (int i = 0; i < nv; i++) {
            double ux = uv[i][0], uy = uv[i][1], uz = uv[i][2];
            double bump = 0.55 * Math.sin(2.9 * ux + s0) * Math.cos(2.4 * uy + s1) + 0.45 * Math.sin(3.3 * uz + s2) * Math.cos(2.2 * ux + s3);
            double k = 1.0 + 0.24 * bump + 0.04 * (hash(seed * 0.001 + i * 1.37) - 0.5);
            double lx = ux * k * sx * r, ly = uy * k * sy * r, lz = uz * k * sz * r;
            LX[i] = RM[0] * lx + RM[1] * ly + RM[2] * lz;
            LY[i] = RM[3] * lx + RM[4] * ly + RM[5] * lz;
            LZ[i] = RM[6] * lx + RM[7] * ly + RM[8] * lz;
            double nx = RM[0] * ux + RM[1] * uy + RM[2] * uz, ny = RM[3] * ux + RM[4] * uy + RM[5] * uz, nz = RM[6] * ux + RM[7] * uy + RM[8] * uz;
            NX[i] = nx;
            NY[i] = ny;
            NZ[i] = nz;
            double jit = 0.84 + 0.30 * hash(seed * 0.0021 + i * 2.17) + 0.06 * bump;
            double ao = 0.80 + 0.20 * (ny * 0.5 + 0.5);
            float[] col = base;
            double cr = col[0], cg = col[1], cb = col[2];
            if (cover != null && ny > 0.15 && hash(seed * 0.003 + i * 5.1) < 0.55) {
                double q = Math.min(1.0, (ny - 0.15) * 1.6);
                cr += (cover[0] - cr) * q;
                cg += (cover[1] - cg) * q;
                cb += (cover[2] - cb) * q;
            }
            double kk = jit * ao * light * 1.30;
            cr *= kk;
            cg *= kk;
            cb *= kk;
            float em = 0f;
            if (heat > 0.01) {
                double under = Math.max(0.0, 0.35 - ny * 0.8) * heat;
                cr += (LAVA[0] - cr) * under * 0.85;
                cg += (LAVA[1] - cg) * under * 0.85;
                cb += (LAVA[2] - cb) * under * 0.85;
                em = (float) Math.min(0.55, under * 0.7);
            }
            LC[i][0] = (float) cr;
            LC[i][1] = (float) cg;
            LC[i][2] = (float) cb;
            LE[i] = em;
        }
        for (int[] f : fc) {
            for (int q = 0; q < 4; q++) {
                int i = f[q == 3 ? 2 : q];
                m.v(new Vec3d(cx + LX[i], cy + LY[i], cz + LZ[i]), new Vec3d(NX[i], NY[i], NZ[i]), LC[i], LE[i]);
            }
        }
    }

    // ================================================================== วาดก้อนดิน

    static double sm(double x) {
        x = x < 0 ? 0 : Math.min(x, 1);
        return x * x * (3 - 2 * x);
    }

    /** ตำแหน่งก้อนดิน c ที่เวลา tk (ก่อนเกิด = null) */
    static double[] posAt(Clod c, double tk) {
        if (tk < c.birth) return null;
        double fi = Math.min(tk - c.birth, c.n - 1.0);
        int i0 = (int) Math.floor(fi), i1 = Math.min(c.n - 1, i0 + 1);
        double fr = fi - i0;
        return new double[]{c.x[i0] + (c.x[i1] - c.x[i0]) * fr, c.y[i0] + (c.y[i1] - c.y[i0]) * fr, c.z[i0] + (c.z[i1] - c.z[i0]) * fr};
    }

    /**
     * วาดก้อนดินทั้งหมดที่เวลา tk (tick สัมบูรณ์ของการจำลอง; ค่ามาก ๆ = นิ่งหมดแล้ว เหลือเฉพาะกองถาวร)
     * fadeT >= 0 = กำลังเก็บกระบี่: ก้อนที่กองอยู่ค่อย ๆ จมกลับเข้าดินทีละก้อน
     */
    static void drawClods(Data d, double tk, double fadeT, Mesh dirt, float[][] soil, float[] cover, float light, Vec3d cam) {
        double camX = cam.x, camY = cam.y, camZ = cam.z;
        for (Clod c : d.clods) {
            if (tk < c.birth) continue;
            double idx = tk - c.birth;
            double fi = Math.min(idx, c.n - 1.0);
            int i0 = (int) Math.floor(fi), i1 = Math.min(c.n - 1, i0 + 1);
            double fr = fi - i0;
            double x = c.x[i0] + (c.x[i1] - c.x[i0]) * fr, y = c.y[i0] + (c.y[i1] - c.y[i0]) * fr, z = c.z[i0] + (c.z[i1] - c.z[i0]) * fr;
            double ang = c.a[i0] + (c.a[i1] - c.a[i0]) * fr;
            double sc = sm(idx / 2.5);
            if (c.absorbed) {
                double ak = tk - c.absTick;
                if (ak > 0) sc *= 1.0 - sm(ak / 4.0);
                if (sc <= 0.01) continue;
            } else if (!c.persistent && c.restTick >= 0) {
                double ak = tk - c.restTick - 26;
                if (ak > 0) sc *= 1.0 - sm(ak / 18.0);
                if (sc <= 0.01) continue;
            }
            if (fadeT >= 0) {
                double ak = (fadeT - 22.0 - 30.0 * hash(c.seed * 0.0007)) / 16.0;
                if (ak > 0) sc *= 1.0 - sm(ak);
                if (sc <= 0.01) continue;
            }
            boolean rested = idx >= c.n - 1 || (c.restTick >= 0 && tk >= c.restTick);
            double r = c.size * 0.5 * sc;
            if (rested) y -= 0.16 * r;
            double dx = x - camX, dy = y - camY, dz = z - camZ;
            if (dx * dx + dy * dy + dz * dz > 120.0 * 120.0) continue;
            rot(c.ax, c.ay, c.az, ang, RM);
            float[] base = soil[Math.min(soil.length - 1, c.layer)];
            double heat = c.heat;
            if (rested && c.restTick >= 0) heat *= Math.exp(-(Math.max(0.0, tk - c.restTick)) / 60.0);
            lump(dirt, x, y, z, r, c.seed, base, heat, c.layer == 0 ? cover : null, light);
        }
    }

    private PhoenixEarth() {}
}
