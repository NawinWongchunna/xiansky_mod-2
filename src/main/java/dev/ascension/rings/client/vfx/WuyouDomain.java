package dev.ascension.rings.client.vfx;

import dev.ascension.rings.AscensionConfig;
import dev.ascension.rings.WuyouTimeline;
import dev.ascension.rings.client.vfx.WuyouFx.Pose;
import dev.ascension.rings.client.wuyou.WuyouState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

/**
 * VFX สกิล M กระบี่ไร้ขอบเขต · ดินแดนศูนย์สิ้น
 * <ol>
 *   <li>ชาร์จ: กระบี่ 72 เล่มไหลจากรัศมีหลังไหล่ขึ้นไปวนเป็นพายุเหนือหัว กระบี่เล่มเอกชูขึ้นฟ้าเป็นกระบี่ยักษ์ปลายชี้ลง
 *       ฟ้าสลัวลงและเกิดสุริยุปราคาสีทอง (วงโคโรนา) เหนือฟ้า</li>
 *   <li>ปัก: กระบี่เอกพุ่งปักพื้น คลื่นแสงระเบิดนุ่ม ๆ ฝูงกระบี่กระจายออกไปปักตามหน้าคลื่น</li>
 *   <li>แผ่: คลื่นโดเมนแผ่ออกเป็นม่านฝุ่น/แสงที่ตามภูมิประเทศ รอยแยกเรืองแสงวิ่งออกจากจุดปัก ทะเลกระบี่ (400 เล่ม ขนาดต่างกัน
 *       เอียงต่างกัน) งอกขึ้นจากพื้นตามหน้าคลื่น</li>
 *   <li>คงอยู่/สลาย: ทะเลกระบี่ตั้งอยู่ แล้วจมดินและจางหาย</li>
 * </ol>
 * ทุกอย่างคำนวณจากเวลาของ run (WuyouTimeline) + เมล็ดสุ่มจากตำแหน่ง จึงเหมือนกันทุก client; แสงทั้งหมดเป็นภาพนุ่ม (ไม่มีแผ่นขอบแข็ง)
 */
final class WuyouDomain {
    private static final Vec3d UP = WuyouRenderer.UP, FX = WuyouRenderer.FX, FZ = WuyouRenderer.FZ;
    private static final Vec3d DOWN = new Vec3d(0, -1, 0);
    private static final int CH = WuyouTimeline.DOMAIN_CHARGE;
    private static final int FLYERS = WuyouTimeline.SWORDS;
    private static final int NS = 44;
    private static final int CRACKS = 18, CRACK_PTS = 16;

    private static final class Blade {
        double x, z, dist, s, tilt, lean, yaw, tLand;
        double gy, gyAt = -1000;
    }

    private static final class Crack {
        final double[] x = new double[CRACK_PTS], z = new double[CRACK_PTS], d = new double[CRACK_PTS], gy = new double[CRACK_PTS];
        double gyAt = -1000;
        Vec3d wide = FX;
    }

    private static final class Fx {
        final Blade[] blades = new Blade[WuyouTimeline.DOMAIN_BLADES];
        final Crack[] cracks = new Crack[CRACKS];
        double R;
        int seed;
    }

    private WuyouDomain() {}

    private static double sm(double x) {
        return WuyouTimeline.smoother(x);
    }

    private static double h(int i, int k, int seed) {
        return WuyouTimeline.hash(i * 31 + k, seed);
    }

    private static double ground(ClientWorld w, double x, double z, double fallback) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        if (!w.isChunkLoaded(bx >> 4, bz >> 4)) return fallback;
        return w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, bx, bz);
    }

    private static Fx build(WuyouState.Run r) {
        Fx fx = new Fx();
        double R = AscensionConfig.get().wuyouDomainRadius;
        fx.R = R;
        int seed = (int) Math.floor(r.start.x) * 31 + (int) Math.floor(r.start.z) * 17 + 7;
        fx.seed = seed;
        for (int i = 0; i < fx.blades.length; i++) {
            Blade b = new Blade();
            double ang = Math.PI * 2 * h(i, 1, seed);
            double d = Math.max(5.5, R * (0.05 + 0.95 * Math.sqrt(h(i, 2, seed))));
            b.dist = d;
            b.x = r.start.x + Math.cos(ang) * d;
            b.z = r.start.z + Math.sin(ang) * d;
            b.s = 1.1 + 3.4 * Math.pow(h(i, 3, seed), 2.2);
            b.tilt = (h(i, 4, seed) - 0.5) * 0.9;
            b.lean = Math.PI * 2 * h(i, 5, seed);
            b.yaw = Math.PI * 2 * h(i, 6, seed);
            double land = WuyouTimeline.domainWaveTime(d, R);
            b.tLand = i < FLYERS ? Math.max(land, CH + 14 + 6 * h(i, 7, seed)) : land;
            fx.blades[i] = b;
        }
        for (int c = 0; c < CRACKS; c++) {
            Crack k = new Crack();
            double th = Math.PI * 2 * (c + 0.5 * h(c, 11, seed)) / CRACKS;
            double th0 = th;
            double len = R * (0.55 + 0.45 * h(c, 12, seed));
            double step = (len - 2.5) / (CRACK_PTS - 1);
            double x = r.start.x + Math.cos(th) * 2.5, z = r.start.z + Math.sin(th) * 2.5;
            for (int j = 0; j < CRACK_PTS; j++) {
                if (j > 0) {
                    th += (h(c * 40 + j, 13, seed) - 0.5) * 0.7;
                    x += Math.cos(th) * step;
                    z += Math.sin(th) * step;
                }
                k.x[j] = x;
                k.z[j] = z;
                k.d[j] = Math.hypot(x - r.start.x, z - r.start.z);
            }
            k.wide = new Vec3d(-Math.sin(th0), 0, Math.cos(th0));
            fx.cracks[c] = k;
        }
        return fx;
    }

    // ------------------------------------------------------------------ ท่ากระบี่

    /** กระบี่ i ในพายุวนเหนือหัว ณ เวลา t (เล่มปลายนำไปตามการหมุน) */
    private static Pose vortex(int i, double t, Vec3d c) {
        double e = sm(Math.min(t, CH) / (CH - 6.0));
        double th = i * Math.PI * 2 / WuyouTimeline.SWORDS + t * 0.11 + (i % 3) * 0.5;
        double rho = WuyouTimeline.lerp(8.5, 3.4, e) + 0.9 * Math.sin(i * 1.3 + t * 0.07);
        double hgt = WuyouTimeline.lerp(1.4, 13.0, e) + 1.6 * Math.sin(i * 0.9 + t * 0.08) + (i % 3) * 1.2;
        Vec3d pos = c.add(Math.cos(th) * rho, hgt, Math.sin(th) * rho);
        Vec3d a = WuyouFx.norm(new Vec3d(-Math.sin(th), 0.35, Math.cos(th)));
        double s = 0.9;
        return WuyouFx.flying(pos.subtract(a.multiply(WuyouSwordModel.LEN * s * 0.5)), a, s, i * 0.5);
    }

    /** กระบี่ที่ปักพื้นแล้ว: ปลายจมดิน ~34% ของความยาว เอียงตามเมล็ดสุ่ม; emerge 0..1 = โผล่จากใต้ดิน, fadeSink = จมลงตอนสลาย */
    private static Pose planted(Blade b, double emerge, double fadeSink) {
        Vec3d a = WuyouFx.norm(new Vec3d(Math.sin(b.tilt) * Math.cos(b.lean), -Math.cos(b.tilt), Math.sin(b.tilt) * Math.sin(b.lean)));
        double L = WuyouSwordModel.LEN * b.s;
        double sink = (1.0 - emerge) * (L + 1.5) + fadeSink;
        Vec3d tip = new Vec3d(b.x, b.gy - 0.34 * L - sink, b.z);
        return WuyouFx.flying(tip.subtract(a.multiply(L)), a, b.s, b.yaw);
    }

    // ------------------------------------------------------------------ วาด

    static void draw(WuyouState.Run r, PlayerEntity p, ClientWorld world) {
        final Mesh SOLID = WuyouRenderer.SOLID, GLOW = WuyouRenderer.GLOW;
        final double T = WuyouRenderer.T;
        final float TD = WuyouRenderer.TD;
        final double t = r.ticks + TD;
        Fx fx = (Fx) r.fx;
        if (fx == null) {
            fx = build(r);
            r.fx = fx;
        }
        final double R = fx.R;
        final int seed = fx.seed;
        final int waveEnd = WuyouTimeline.domainWaveEnd(), holdEnd = WuyouTimeline.domainHoldEnd();
        final float fade = (float) (1.0 - sm((t - holdEnd) / WuyouTimeline.DOMAIN_FADE));
        if (fade <= 0.01f) return;
        final Vec3d c = r.start;
        final double rw = WuyouTimeline.domainWave(t, R);

        // ---- กระบี่เล่มเอก: ชูขึ้นฟ้า (ปลายชี้ลง ใหญ่ขึ้นเรื่อย ๆ) → พุ่งปักพื้นข้างหน้า → ตั้งเป็นหลักของโดเมน
        Vec3d plant = c.add(r.dir.multiply(3.0));
        double gyP = ground(world, plant.x, plant.z, c.y);
        {
            final double Sh = 3.2, Sf = 4.0;
            double Lf = WuyouSwordModel.LEN * Sf;
            Vec3d guardF = new Vec3d(plant.x, gyP - 0.34 * Lf + Lf, plant.z);
            Vec3d guardH = new Vec3d(c.x, c.y + 17.0, c.z);
            Vec3d hand = p != null ? WuyouState.hand(p, TD) : c.add(0, 1.4, 0);
            Vec3d a0 = WuyouFx.norm(r.dir.multiply(0.5).add(0, 0.6, 0));
            Pose pose;
            float al = (float) Math.min(1.0, fade * 1.6);
            if (t < CH - 8) {
                double e = sm(t / (CH - 8.0));
                Vec3d a = WuyouFx.norm(Mesh.lerp(a0, DOWN, sm(e * 1.4)));
                pose = WuyouFx.flying(Mesh.lerp(hand, guardH, e), a, WuyouTimeline.lerp(0.9, Sh, e), 0.4 * e + t * 0.02);
                WuyouRenderer.flare(pose.mid(), 2.0 + 5.0 * e, T * 0.05, 0.35f * (float) e);
            } else if (t < CH) {
                double u = (t - (CH - 8.0)) / 8.0;
                double e = Math.pow(u, 2.4);
                pose = WuyouFx.flying(Mesh.lerp(guardH, guardF, e), DOWN, WuyouTimeline.lerp(Sh, Sf, e), 0.4);
                // เส้นแสงตามหลังตอนพุ่งลง
                WuyouRenderer.softPillar(new Vec3d(pose.o.x, pose.tip().y, pose.o.z), Math.max(1.0, pose.o.y - pose.tip().y) + 12.0 * u, 1.6, 0.35f * (float) u);
            } else {
                double Lh = WuyouSwordModel.LEN * Sf;
                pose = WuyouFx.flying(guardF.subtract(0, (1.0 - fade) * (Lh + 2.0), 0), DOWN, Sf, 0.4);
                // หลักแสงของโดเมน: เสานุ่มบาง ๆ มองเห็นได้จากไกล
                WuyouRenderer.softPillar(new Vec3d(plant.x, gyP, plant.z), 70.0, 2.4, 0.22f * fade);
                WuyouRenderer.softGlow(new Vec3d(plant.x, gyP + 2.0, plant.z), 5.0, 0.30f * fade);
            }
            WuyouFx.draw(SOLID, GLOW, pose, T, 2, al);

            // ---- ระเบิดตอนปักพื้น: วงคลื่น + ฟุ้งแสง + แฉกแสง (ภาพนุ่ม ขอบจางหมด)
            double age = t - CH;
            if (age >= 0 && age < 18) {
                float a = (float) (1.0 - age / 18.0);
                Vec3d base = new Vec3d(plant.x, gyP + 0.3, plant.z);
                WuyouRenderer.softRing(base, FX, FZ, 2.0 + age * 2.6, a);
                WuyouRenderer.softRing(base.add(0, 0.2, 0), FX, FZ, (2.0 + age * 2.6) * 0.62, a * 0.7f);
                WuyouRenderer.softGlow(base.add(0, 2.0, 0), 10.0 + age, a * 0.6f);
                WuyouRenderer.rays(base.add(0, 3.0, 0), 16.0 + age * 1.4, 1.8, 18, age * 0.04, a * 0.7f);
                WuyouRenderer.flare(base.add(0, 3, 0), 24.0 * a + 4.0, age * 0.2, a);
            }
        }

        // ---- สุริยุปราคาทอง (วงโคโรนา) เหนือฟ้า
        float ea = (float) (sm((t - (CH - 18.0)) / 30.0) * fade);
        if (ea > 0.01f) {
            Vec3d sky = c.add(0, 80, 0);
            WuyouRenderer.softRing(sky, WuyouRenderer.F.camRight, WuyouRenderer.F.camUp, 30.0, 0.55f * ea);
            WuyouRenderer.softRing(sky, WuyouRenderer.F.camRight, WuyouRenderer.F.camUp, 25.0, 0.28f * ea);
            WuyouRenderer.softGlow(sky, 52.0, 0.22f * ea);
            WuyouRenderer.rays(sky, 62.0, 3.2, 26, T * 0.004, 0.30f * ea);
        }

        // ---- คลื่นโดเมน: วงคลื่นบนพื้น + ม่านฝุ่น/แสงที่ตามภูมิประเทศรอบหน้าคลื่น
        if (t > CH && rw > 0.8) {
            float wa = (float) (t <= waveEnd ? 1.0 : 1.0 - sm((t - waveEnd) / 16.0)) * fade;
            if (wa > 0.01f) {
                WuyouRenderer.softRing(c.add(0, 0.35, 0), FX, FZ, rw, 0.35f * wa);
                for (int k = 0; k < NS; k++) {
                    double ang = Math.PI * 2 * k / NS + h(k, 21, seed) * 0.3;
                    double d = rw + (h(k, 22, seed) - 0.5) * 2.4;
                    double x = c.x + Math.cos(ang) * d, z = c.z + Math.sin(ang) * d;
                    Vec3d base = new Vec3d(x, ground(world, x, z, c.y), z);
                    if (base.squaredDistanceTo(WuyouRenderer.F.cam) > 220.0 * 220.0) continue;
                    WuyouRenderer.softPillar(base, 5.0 + 6.0 * h(k, 23, seed), 2.6, 0.30f * wa);
                    WuyouRenderer.softGlow(base.add(0, 0.8, 0), 3.4, 0.28f * wa);
                }
            }
        }

        // ---- รอยแยกเรืองแสงวิ่งออกจากจุดปัก (ตามหน้าคลื่น)
        if (t > CH && rw > 3.0) {
            for (Crack k : fx.cracks) {
                if (t - k.gyAt > 8) {
                    for (int j = 0; j < CRACK_PTS; j++) k.gy[j] = ground(world, k.x[j], k.z[j], c.y);
                    k.gyAt = t;
                }
                int n = 0;
                while (n < CRACK_PTS && k.d[n] <= rw) n++;
                if (n < 2) continue;
                Vec3d[] pts = new Vec3d[n];
                for (int j = 0; j < n; j++) pts[j] = new Vec3d(k.x[j], k.gy[j] + 0.12, k.z[j]);
                float pulse = (float) (0.85 + 0.15 * Math.sin(T * 0.15 + k.x[0]));
                float a = fade * pulse;
                GLOW.alpha = 0.14f * a;
                GLOW.ribbonSmooth(pts, k.wide, 0.95, 0.5, WuyouFx.GOLD, 1f);
                GLOW.alpha = 0.34f * a;
                GLOW.ribbonSmooth(pts, k.wide, 0.38, 0.2, WuyouFx.GOLD_L, 1f);
                GLOW.alpha = 0.85f * a;
                GLOW.ribbonSmooth(pts, k.wide, 0.12, 0.06, WuyouFx.WHITE, 1f);
                GLOW.alpha = 1f;
            }
        }

        // ---- ทะเลกระบี่ (72 เล่มแรกบินมาจากพายุวน ที่เหลืองอกจากพื้นเมื่อคลื่นผ่าน)
        Vec3d feet = p != null ? p.getLerpedPos(TD) : c;
        double yawDeg = p != null ? MathHelper.lerpAngleDegrees(TD, p.prevBodyYaw, p.bodyYaw) : 0.0;
        Vec3d cam = WuyouRenderer.F.cam;
        for (int i = 0; i < fx.blades.length; i++) {
            Blade b = fx.blades[i];
            boolean flyer = i < FLYERS;
            if (!flyer && t < b.tLand) continue;
            if (t - b.gyAt > 10) {
                b.gy = ground(world, b.x, b.z, c.y);
                b.gyAt = t;
            }
            double L = WuyouSwordModel.LEN * b.s;
            double fadeSink = (1.0 - fade) * (L + 2.0);
            float al = (float) Math.min(1.0, fade * 1.6);
            Pose pose;
            if (flyer && t < CH) {
                // รวมเป็นพายุวนเหนือหัว
                Pose vo = vortex(i, t, c);
                double u = WuyouTimeline.clamp01((t - i * 0.2) / 18.0);
                pose = u >= 1.0 ? vo : WuyouFx.lerp(WuyouFx.haloPose(i, feet, yawDeg, T), vo, sm(u));
            } else if (flyer && t < b.tLand) {
                // บินออกจากพายุไปปักตามหน้าคลื่น
                double u = (t - CH) / (b.tLand - CH);
                Pose v0 = vortex(i, CH, c);
                Pose end = planted(b, 1.0, 0.0);
                Vec3d ctrl = Mesh.lerp(v0.o, end.o, 0.5).add(0, 9.0 + 0.3 * b.dist, 0);
                Vec3d[] path = new Vec3d[6];
                Vec3d aF = UP, g0 = v0.o;
                for (int k = 0; k < path.length; k++) {
                    double uu = Math.max(0.0, u - k * 0.03);
                    double e = 1.0 - Math.pow(1.0 - uu, 1.8);
                    path[k] = WuyouRenderer.bez(v0.o, ctrl, end.o, e);
                    if (k == 0) {
                        Vec3d tg = ctrl.subtract(v0.o).multiply(2 * (1 - e)).add(end.o.subtract(ctrl).multiply(2 * e));
                        aF = WuyouFx.norm(tg);
                        g0 = path[0];
                    }
                }
                Vec3d head = WuyouFx.norm(Mesh.lerp(v0.a, aF, sm(u / 0.2)));
                Vec3d a = WuyouFx.norm(Mesh.lerp(head, end.a, sm((u - 0.72) / 0.28)));
                double s = WuyouTimeline.lerp(v0.s, b.s, sm(u));
                pose = WuyouFx.flying(g0, a, s, b.yaw + 8.0 * (1.0 - u) * (1.0 - u));
                double dd = g0.distanceTo(cam);
                if (dd < 160.0) {
                    Vec3d wide = WuyouRenderer.wideToCam(a, g0);
                    GLOW.alpha = 0.30f * al;
                    GLOW.ribbonSmooth(path, wide, 0.30 * Math.sqrt(s), 0.0, WuyouFx.GOLD, 1f);
                    GLOW.alpha = 0.75f * al;
                    GLOW.ribbonSmooth(path, wide, 0.07 * Math.sqrt(s), 0.0, WuyouFx.WHITE, 1f);
                    GLOW.alpha = 1f;
                }
            } else {
                double age = t - b.tLand;
                double emerge = flyer ? 1.0 : sm(age / 8.0);
                pose = planted(b, emerge, fadeSink);
                if (age < 10 && fade > 0.99f) {
                    // เพิ่งปัก: ฟุ้งแสง + วงคลื่นเล็ก ที่โคนกระบี่
                    float af = (float) (1.0 - age / 10.0);
                    Vec3d foot = new Vec3d(b.x, b.gy + 0.3, b.z);
                    if (foot.squaredDistanceTo(cam) < 120.0 * 120.0) {
                        WuyouRenderer.softGlow(foot, 2.0 + b.s, 0.5f * af);
                        WuyouRenderer.softRing(foot, FX, FZ, 0.6 + age * 0.5 * b.s, 0.5f * af);
                    }
                }
            }
            double d = pose.o.distanceTo(cam);
            if (d > 150.0) continue;
            int lod = d < 22.0 ? 1 : (d < 55.0 ? 0 : -1);
            WuyouFx.draw(SOLID, null, pose, T, lod, al);
            if (d < 80.0 && al > 0.1f) WuyouRenderer.softGlow(pose.mid(), 0.9 * b.s + 0.8, 0.10f * al);
        }
    }
}
