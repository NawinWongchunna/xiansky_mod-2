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

/** VFX วิชาคุมกระบี่ ภาค 2: C ฝนกระบี่ | B ค่ายปากั้ว | N กระบี่ยักษ์ */
final class WuyouRenderB {
    private static final Vec3d UP = WuyouRenderer.UP, FX = WuyouRenderer.FX, FZ = WuyouRenderer.FZ;

    private WuyouRenderB() {}

    private static double sm(double x) {
        return WuyouTimeline.smoother(x);
    }

    // ================================================================== C ฝนกระบี่

    static void drawRain(WuyouState.Run r, PlayerEntity p, ClientWorld world) {
        final Mesh SOLID = WuyouRenderer.SOLID, GLOW = WuyouRenderer.GLOW;
        final double T = WuyouRenderer.T;
        AscensionConfig cfg = AscensionConfig.get();
        double t = r.ticks + WuyouRenderer.TD;
        final int TH = WuyouTimeline.RAIN_THROW;
        boolean rel = r.releasedAt >= 0;
        double relAge = rel ? (r.ticks - r.releasedAt + WuyouRenderer.TD) : 0.0;
        float live = (float) (rel ? 1.0 - sm(relAge / WuyouTimeline.RAIN_FADE) : 1.0);
        Vec3d tgt = r.tgt;
        Vec3d cloudC = tgt.add(0, WuyouTimeline.RAIN_CLOUD_H, 0);
        double R = cfg.wuyouRainRadius;
        double grow = sm((t - (TH - 10)) / 18.0);

        // ---- กระบี่เล่มเดียวพุ่งขึ้นฟ้าทะลุเมฆ
        Vec3d hand0 = r.start.add(0, 1.4, 0);
        if (t < TH + 12) {
            Vec3d pos = WuyouState.rainHeroPath(t, hand0, cloudC);
            Vec3d prev = WuyouState.rainHeroPath(Math.max(0.0, t - 0.8), hand0, cloudC);
            Vec3d a = pos.subtract(prev);
            a = a.lengthSquared() < 1.0e-6 ? UP : a.normalize();
            float al = (float) (1.0 - sm((t - (TH + 2)) / 10.0));
            if (al > 0.01f) {
                double s = 1.0;
                Pose sp = WuyouFx.flying(pos.subtract(a.multiply(WuyouSwordModel.LEN * s * 0.5)), a, s, t * 0.15);
                WuyouFx.draw(SOLID, GLOW, sp, T, 2, al);
                final int n = 26;
                Vec3d[] pts = new Vec3d[n];
                for (int k = 0; k < n; k++) pts[k] = WuyouState.rainHeroPath(Math.max(0.0, t - k * 0.7), hand0, cloudC);
                Vec3d wide = WuyouRenderer.wideToCam(a, pos);
                WuyouSwordModel.trail(GLOW, pts, wide, 0.34, al);
                GLOW.alpha = 0.55f * al;
                GLOW.ribbonSmooth(pts, wide, 0.55, 0.0, WuyouFx.GOLD, 1f);
                GLOW.alpha = 1f;
                WuyouRenderer.flare(pos, 1.8, T * 0.06, 0.8f * al);
            }
        }

        // ---- ก้อนเมฆทอง + แสงทะลุเมฆ
        if (grow > 0.01 && live > 0.01f) {
            double cr = R * 1.7 * grow;
            WuyouFx.cloud(GLOW, cloudC, cr, T, (float) (grow * live * 0.95));
            WuyouRenderer.flare(cloudC, cr * 0.9, T * 0.002, 0.26f * (float) grow * live);
            WuyouRenderer.flare(cloudC.add(0, -2, 0), cr * 0.45, T * 0.004, 0.30f * (float) grow * live);
        }
        double pierce = t - TH;
        if (pierce >= 0 && pierce < 14) {
            double rr = 2.0 + pierce * 3.0;
            float al = (float) (1.0 - pierce / 14.0);
            WuyouRenderer.softRing(cloudC, FX, FZ, rr, al);
            WuyouRenderer.softRing(cloudC.add(0, 0.5, 0), FX, FZ, rr * 0.74, al * 0.7f);
            WuyouRenderer.softGlow(cloudC, 9.0 * al + 2.0, al * 0.5f);
            WuyouRenderer.flare(cloudC, 16.0 * al + 3.0, pierce * 0.3, al);
        }

        // ---- ม่านฝน (เสาแสงจาง ๆ) + วงเวทบนพื้น
        float colA = (float) (sm((t - TH) / 8.0)) * live;
        if (colA > 0.01f) {
            WuyouRenderer.softPillar(tgt, WuyouTimeline.RAIN_CLOUD_H - 2.0, R * 0.9, 0.12f * colA);
            Vec3d g = tgt.add(0, 0.15, 0);
            WuyouRenderer.softRing(g, FX, FZ, R, 0.55f * colA);
            WuyouRenderer.softRing(g, FX, FZ, R * 0.66, 0.30f * colA);
            WuyouRenderer.softRing(g, FX, FZ, R * (0.78 + 0.05 * Math.sin(T * 0.12)), 0.18f * colA);
        }

        // ---- กระบี่ที่ร่วงลงมาเป็นสาย
        for (WuyouState.Drop d : r.drops) {
            double age = r.ticks - d.t0 + WuyouRenderer.TD;
            if (age < 0) continue;
            Vec3d a = WuyouFx.norm(new Vec3d(d.tx, -1.0, d.tz));
            double s = 0.8;
            if (age < d.fall) {
                double u = age / d.fall;
                double y = d.y0 + (d.y1 - d.y0) * Math.pow(u, 1.6);
                Vec3d tip = new Vec3d(d.x, y, d.z);
                float al = (float) Math.min(1.0, age / 1.5) * live;
                Pose sp = new Pose(tip.subtract(a.multiply(WuyouSwordModel.LEN * s)), a, new Vec3d(Math.cos(d.yaw), 0, Math.sin(d.yaw)), s);
                sp.w = WuyouFx.perp(a, sp.w);
                WuyouFx.draw(SOLID, null, sp, T, 0, al);
                Vec3d pommel = sp.pommel();
                Vec3d[] pts = {pommel, pommel.subtract(a.multiply(1.5)), pommel.subtract(a.multiply(3.0)), pommel.subtract(a.multiply(4.8))};
                GLOW.alpha = 0.38f * al;
                GLOW.ribbon(pts, WuyouRenderer.wideToCam(a, tip), 0.14, 0.0, WuyouFx.GOLD, 1f);
                GLOW.alpha = 1f;
            } else {
                double a2 = age - d.fall;
                float al = (float) (1.0 - sm((a2 - 6.0) / 6.0)) * live;
                if (al < 0.02f) continue;
                Vec3d tip = new Vec3d(d.x, d.y1 - 0.45, d.z);
                Pose sp = new Pose(tip.subtract(a.multiply(WuyouSwordModel.LEN * s)), a, new Vec3d(Math.cos(d.yaw), 0, Math.sin(d.yaw)), s);
                sp.w = WuyouFx.perp(a, sp.w);
                WuyouFx.draw(SOLID, null, sp, T, -1, al);
                if (a2 < 3.0 && Math.floorMod((int) (d.x * 13 + d.z * 7), 3) == 0) {
                    WuyouRenderer.flare(new Vec3d(d.x, d.y1 + 0.3, d.z), 1.1 * (1.0 - a2 / 3.0) + 0.2, 0, (float) (1.0 - a2 / 3.0) * live);
                }
            }
        }
    }

    // ================================================================== B ค่ายปากั้ว

    private static Vec3d spiralTip(Vec3d c, Vec3d tip0, int k, int j, double e) {
        Vec3d rel = tip0.subtract(c);
        double rad0 = Math.hypot(rel.x, rel.z), phi0 = Math.atan2(rel.z, rel.x);
        double h1 = WuyouTimeline.hash(k, j), h2 = WuyouTimeline.hash(k, j + 9);
        double ee = WuyouTimeline.clamp01(e);
        double phi = phi0 + 4.0 * Math.PI * Math.pow(ee, 1.2) + h1 * 0.6;
        double rr = WuyouTimeline.lerp(rad0, 3.0 + 3.0 * h1, ee);
        double h = 62.0 * (0.45 + 0.55 * h2) * Math.pow(ee, 1.3);
        return new Vec3d(c.x + Math.cos(phi) * rr, c.y + rel.y * (1.0 - ee) + h, c.z + Math.sin(phi) * rr);
    }

    static void drawBagua(WuyouState.Run r) {
        final Mesh SOLID = WuyouRenderer.SOLID, GLOW = WuyouRenderer.GLOW;
        final double T = WuyouRenderer.T;
        double t = r.ticks + WuyouRenderer.TD;
        Vec3d c = r.aim;
        final double RAD = WuyouTimeline.BAGUA_RADIUS;
        boolean storm = r.stormAt >= 0;
        double st = storm ? (r.ticks - r.stormAt + WuyouRenderer.TD) : -1.0;
        float live = 1f;
        if (storm) live = (float) (1.0 - sm((st - WuyouTimeline.BAGUA_STORM) / WuyouTimeline.BAGUA_FADE));
        else if (r.endAt >= 0) live = (float) (1.0 - sm((r.ticks + WuyouRenderer.TD - r.endAt) / 10.0));
        if (live <= 0.01f) return;

        // ---- ปากั้วบนพื้น + เขตค่าย
        double open = sm((t - 2.0) / 16.0);
        GLOW.alpha = (float) (0.9 * open) * live;
        SymbolModel.bagua(GLOW, c.add(0, 0.1, 0), FX, FZ, RAD * open + 0.5, t * 0.01, 0.9, true);
        GLOW.alpha = 1f;
        double act = sm((t - WuyouTimeline.BAGUA_READY) / 10.0);
        if (act > 0.01 && !storm) {
            WuyouRenderer.softRing(c.add(0, 0.2, 0), FX, FZ, RAD, (float) (0.55 * act) * live);
            double pa = (t - WuyouTimeline.BAGUA_READY) % 10.0;
            WuyouRenderer.softRing(c.add(0, 0.25, 0), FX, FZ, RAD * pa / 10.0, (float) (0.4 * (1.0 - pa / 10.0) * act) * live);
        }

        // ---- กระบี่ 72 เล่มตกลงมาปักเป็น 8 ทิศ
        for (int k = 0; k < WuyouTimeline.BAGUA_CLUSTERS; k++) {
            for (int j = 0; j < WuyouTimeline.BAGUA_PER; j++) {
                Pose planted = WuyouFx.baguaPose(k, j, c);
                double u = (t - WuyouTimeline.baguaDropStart(k, j)) / WuyouTimeline.BAGUA_FALL;
                if (u < 0) continue;
                Pose q = planted;
                float al = live;
                Vec3d[] trail = null;
                if (storm && st >= 0) {
                    double e = st / WuyouTimeline.BAGUA_STORM;
                    Vec3d tip0 = planted.tip();
                    Vec3d tipS = spiralTip(c, tip0, k, j, e);
                    Vec3d tipS2 = spiralTip(c, tip0, k, j, e + 0.03);
                    Vec3d aS = WuyouFx.norm(tipS2.subtract(tipS).multiply(0.75).add(0, 0.5, 0));
                    double e1 = sm(st / 5.0);
                    Vec3d a = WuyouFx.norm(Mesh.lerp(planted.a, aS, e1));
                    double s = planted.s * (1.0 + 0.4 * WuyouTimeline.clamp01(e));
                    q = WuyouFx.flying(tipS.subtract(a.multiply(WuyouSwordModel.LEN * s)), a, s, 0.0);
                    if (e > 0.05) {
                        trail = new Vec3d[8];
                        for (int m = 0; m < 8; m++) trail[m] = spiralTip(c, tip0, k, j, Math.max(0.0, e - m * 0.03));
                    }
                } else if (u < 1.0) {
                    double e = u * u;
                    q = new Pose(planted.o.add(0, 44.0 * (1.0 - e), 0), planted.a, planted.w, planted.s);
                    al *= (float) Math.min(1.0, u / 0.15);
                    Vec3d pom = q.pommel();
                    Vec3d[] pts = {pom, pom.add(0, 3.0, 0), pom.add(0, 6.5, 0), pom.add(0, 10.0, 0)};
                    GLOW.alpha = 0.35f * al;
                    GLOW.ribbon(pts, WuyouRenderer.wideToCam(UP, pom), 0.15, 0.0, WuyouFx.GOLD, 1f);
                    GLOW.alpha = 1f;
                } else if (u < 1.3) {
                    double a2 = (u - 1.0) / 0.3;
                    WuyouRenderer.flare(planted.tip().add(0, 0.4, 0), 1.6 * (1.0 - a2) + 0.3, 0, (float) (1.0 - a2) * live);
                }
                if (al < 0.01f) continue;
                WuyouFx.draw(SOLID, null, q, T, 1, al);
                if (trail != null) {
                    Vec3d wide = WuyouRenderer.wideToCam(WuyouFx.norm(trail[0].subtract(trail[trail.length - 1])), trail[0]);
                    GLOW.alpha = 0.3f * live;
                    GLOW.ribbonSmooth(trail, wide, 0.30, 0.0, WuyouFx.GOLD, 1f);
                    GLOW.alpha = 0.8f * live;
                    GLOW.ribbonSmooth(trail, wide, 0.08, 0.0, WuyouFx.WHITE, 1f);
                    GLOW.alpha = 1f;
                }
            }
            // เสาแสงของแต่ละทิศ
            double dropEnd = WuyouTimeline.baguaDropStart(k, WuyouTimeline.BAGUA_PER - 1) + WuyouTimeline.BAGUA_FALL;
            float ba = (float) (sm((t - dropEnd) / 6.0) * (storm ? 1.0 - sm(st / 6.0) : 1.0)) * live;
            if (ba > 0.02f) {
                Vec3d base = WuyouFx.baguaPose(k, WuyouTimeline.BAGUA_PER / 2, c).tip();
                WuyouRenderer.softPillar(base, 34.0, 0.9, 0.55f * ba);
                WuyouRenderer.flare(base.add(0, 1.0, 0), 2.6, T * 0.03, 0.45f * ba);
            }
        }

        // ---- พายุกระบี่ + ระเบิด
        if (storm && st >= 0) {
            float sa = (float) (sm(st / 8.0)) * live;
            if (sa > 0.01f) {
                WuyouRenderer.softPillar(c, 66.0, 4.6 + 1.4 * Math.sin(T * 0.3), 0.40f * sa);
                WuyouRenderer.softPillar(c, 66.0, 1.7, 0.50f * sa);
                WuyouRenderer.flare(c.add(0, 3, 0), 12.0, T * 0.05, 0.35f * sa);
            }
            double age = st - WuyouTimeline.BAGUA_BLAST;
            if (age >= 0 && age < 16) {
                float al = (float) (1.0 - age / 16.0);
                double rr = (RAD + 2.0) * sm(age / 9.0) + 0.5;
                WuyouRenderer.softRing(c.add(0, 0.3, 0), FX, FZ, rr, al);
                WuyouRenderer.softRing(c.add(0, 1.2, 0), FX, FZ, rr * 0.74, al * 0.7f);
                WuyouRenderer.softGlow(c.add(0, 2.5, 0), rr * 0.7 + 3.0, al * 0.45f);
                WuyouRenderer.rays(c.add(0, 3.0, 0), 10.0 + rr * 1.1, 1.6, 14, age * 0.05, al * 0.6f);
                WuyouRenderer.flare(c.add(0, 2.5, 0), 26.0 * al + 4.0, age * 0.2, al);
            }
        }
    }

    // ================================================================== N กระบี่ยักษ์

    /** quad ที่กำหนดความโปร่งรายจุดยอด (ใช้ทำแถบแสงไล่ขอบนุ่ม) */
    private static void gradQuad(Mesh g, Vec3d a, Vec3d b, Vec3d c, Vec3d d, float aa, float ab, float ac, float ad, Vec3d nrm, float[] col) {
        float old = g.alpha;
        g.alpha = aa;
        g.v(a, nrm, col, 1f);
        g.alpha = ab;
        g.v(b, nrm, col, 1f);
        g.alpha = ac;
        g.v(c, nrm, col, 1f);
        g.alpha = ad;
        g.v(d, nrm, col, 1f);
        g.alpha = old;
    }

    static void drawGiant(WuyouState.Run r, PlayerEntity p, ClientWorld world) {
        final Mesh SOLID = WuyouRenderer.SOLID, GLOW = WuyouRenderer.GLOW;
        final double T = WuyouRenderer.T;
        AscensionConfig cfg = AscensionConfig.get();
        double t = r.ticks + WuyouRenderer.TD;
        Vec3d fwd = r.dir;
        Vec3d side = new Vec3d(-fwd.z, 0, fwd.x);
        Vec3d pivot = WuyouState.giantPivot(r);
        final double S = WuyouTimeline.GIANT_SCALE;
        final int GATHER = WuyouTimeline.GIANT_GATHER, SW0 = WuyouTimeline.giantSwingStart(), IMP = WuyouTimeline.giantImpact();
        double carveEnd = IMP + WuyouTimeline.GIANT_CARVE;
        float fadeOut = (float) (1.0 - sm((t - carveEnd) / (WuyouTimeline.GIANT_FADE * 0.8)));
        if (fadeOut <= 0.01f) return;
        double swingU = WuyouTimeline.clamp01((t - SW0) / WuyouTimeline.GIANT_SWING);

        double th = WuyouState.giantTheta(t);
        if (t >= GATHER && t < SW0 - 6) th += 0.012 * Math.sin(t * 2.3);
        double twist = 0.9 * (1.0 - sm((t - (SW0 - 6)) / (WuyouTimeline.GIANT_SWING * 0.9)));

        // ---- วงเวทบนพื้นตอนรวมร่าง
        double groundY = r.start.y + 0.1;
        float gcA = (float) (sm((t - 2.0) / 12.0) * (1.0 - sm((t - SW0) / 10.0)));
        if (gcA > 0.01f) {
            GLOW.alpha = 0.9f * gcA;
            SymbolModel.bagua(GLOW, new Vec3d(pivot.x, groundY, pivot.z), FX, FZ, 13.0 * sm(t / 18.0) + 0.5, t * 0.03, 0.95, true);
            GLOW.alpha = 1f;
            WuyouRenderer.flare(pivot.add(0, 1.5, 0), 6.0 + 4.0 * sm(t / 30.0), T * 0.02, 0.4f * gcA);
        }

        // ---- กระบี่ 72 เล่มบินเป็นเกลียวจากรัศมีหลังไหล่เข้าไปรวมเป็นกระบี่ยักษ์
        if (t < GATHER + 8 && p != null) {
            Pose g0 = WuyouFx.giantPose(pivot, fwd, 0.0, 0.9, S);
            Vec3d feet = p.getLerpedPos(WuyouRenderer.TD);
            double yaw = MathHelper.lerpAngleDegrees(WuyouRenderer.TD, p.prevBodyYaw, p.bodyYaw);
            for (int i = 0; i < WuyouTimeline.SWORDS; i++) {
                double depart = i * 0.22, arrive = 14.0 + i * 0.34;
                Pose halo = WuyouFx.haloPose(i, feet, yaw, T);
                Vec3d slot = g0.o.add(g0.a.multiply(WuyouSwordModel.LEN * S * (0.04 + 0.92 * (i + 0.5) / WuyouTimeline.SWORDS)));
                float al = t > arrive ? (float) (1.0 - sm((t - arrive) / 6.0)) : 1f;
                if (al < 0.02f) continue;
                if (t <= depart) {
                    WuyouFx.draw(SOLID, null, halo, T, 1, al);
                    continue;
                }
                double u = WuyouTimeline.clamp01((t - depart) / (arrive - depart));
                Vec3d from = halo.mid();
                Vec3d line = slot.subtract(from);
                Vec3d e1 = WuyouFx.norm(UP.crossProduct(line));
                Vec3d e2 = WuyouFx.norm(line.crossProduct(e1));
                double amp = 7.0 * (0.6 + 0.4 * WuyouTimeline.hash(i, 31));
                Vec3d[] path = new Vec3d[7];
                for (int k = 0; k < 7; k++) {
                    double uu = Math.max(0.0, u - k * 0.04);
                    double e = sm(uu);
                    double phi = i * 0.87 + e * 5.5 * Math.PI;
                    path[k] = Mesh.lerp(from, slot, e).add(e1.multiply(Math.cos(phi) * amp * Math.sin(Math.PI * e)))
                            .add(e2.multiply(Math.sin(phi) * amp * Math.sin(Math.PI * e)));
                }
                Vec3d dir = path[0].subtract(path[1]);
                Vec3d a = dir.lengthSquared() < 1.0e-8 ? halo.a : dir.normalize();
                double blend = Math.pow(sm(u), 4.0);
                a = WuyouFx.norm(Mesh.lerp(a, g0.a, blend));
                double s = WuyouTimeline.lerp(halo.s, 0.45, sm(u));
                Pose q = WuyouFx.flying(path[0].subtract(a.multiply(WuyouSwordModel.LEN * s * 0.5)), a, s, i * 0.5);
                WuyouFx.draw(SOLID, null, q, T, 1, al);
                if (u < 1.0) {
                    Vec3d wide = WuyouRenderer.wideToCam(a, path[0]);
                    GLOW.alpha = 0.32f * al;
                    GLOW.ribbonSmooth(path, wide, 0.22, 0.0, WuyouFx.GOLD, 1f);
                    GLOW.alpha = 0.8f * al;
                    GLOW.ribbonSmooth(path, wide, 0.05, 0.0, WuyouFx.WHITE, 1f);
                    GLOW.alpha = 1f;
                }
            }
        }

        // ---- ตัวกระบี่ยักษ์
        float bladeA = (float) sm((t - 12.0) / 26.0) * fadeOut;
        Pose giant = WuyouFx.giantPose(pivot, fwd, th, twist, S);
        if (bladeA > 0.01f) {
            WuyouFx.draw(SOLID, GLOW, giant, T, 2, bladeA);
            WuyouRenderer.flare(giant.mid(), 9.0, T * 0.01, 0.20f * bladeA);
            WuyouRenderer.flare(giant.tip(), 8.0, T * 0.03, 0.45f * bladeA);
        }

        // ---- วงแหวนทองหมุนรอบใบกระบี่ (หดเข้าเมื่อเริ่มฟัน)
        float rA = (float) (sm((t - 26.0) / 10.0) * (1.0 - sm((t - SW0 - 4.0) / 6.0))) * fadeOut;
        if (rA > 0.02f) {
            Vec3d ax = giant.a;
            Vec3d ex0 = WuyouFx.perp(ax, side);
            for (int j = 0; j < 3; j++) {
                double uj = 0.30 + 0.22 * j;
                Vec3d cen = giant.o.add(ax.multiply(WuyouSwordModel.LEN * S * uj));
                double rr = (4.2 + 1.3 * j) * (1.0 - 0.35 * sm((t - GATHER) / 14.0));
                Vec3d ex = SymbolModel.rot(ex0, ax, T * 0.05 * (j % 2 == 0 ? 1 : -1) + j);
                Vec3d ey = WuyouFx.norm(ax.crossProduct(ex));
                WuyouRenderer.softRing(cen, ex, ey, rr, 0.55f * rA);
            }
        }

        // ---- เงาโค้งของการฟัน
        if (t > SW0 - 2 && t < IMP + 16) {
            float fa = (float) (1.0 - sm((t - IMP) / 14.0)) * fadeOut;
            final int n = 22;
            Vec3d[] tipPts = new Vec3d[n];
            Vec3d[] inner = new Vec3d[n];
            double[] ths = new double[n];
            for (int k = 0; k < n; k++) {
                ths[k] = WuyouState.giantTheta(t - k * 0.32);
                Vec3d ak = UP.multiply(Math.cos(ths[k])).add(fwd.multiply(Math.sin(ths[k])));
                tipPts[k] = pivot.add(ak.multiply(51.0));
                inner[k] = pivot.add(ak.multiply(24.0));
            }
            // แถบแสงของการฟัน: ไล่ความโปร่งทีละจุดยอด (โคน 0 → กลาง → ปลายสว่าง) และจางตามหางที่ผ่านไป — ไม่มีขอบแข็ง
            for (int k = 0; k < n - 1; k++) {
                if (ths[k] - ths[k + 1] < 1.0e-3) continue;
                float al = fa * (1f - k / (float) n), al2 = fa * (1f - (k + 1) / (float) n);
                Vec3d m0 = Mesh.lerp(inner[k], tipPts[k], 0.62), m1 = Mesh.lerp(inner[k + 1], tipPts[k + 1], 0.62);
                gradQuad(GLOW, inner[k], m0, m1, inner[k + 1], 0f, 0.30f * al, 0.30f * al2, 0f, side, WuyouFx.GOLD);
                gradQuad(GLOW, m0, tipPts[k], tipPts[k + 1], m1, 0.30f * al, 0.55f * al, 0.55f * al2, 0.30f * al2, side, WuyouFx.WHITE);
            }
            // ขอบนำของคมฟัน: ซ้อน 3 ชั้น กว้างจาง → แคบสว่าง
            GLOW.alpha = 0.14f * fa;
            GLOW.ribbonSmooth(tipPts, side, 3.0, 0.0, WuyouFx.GOLD, 1f);
            GLOW.alpha = 0.30f * fa;
            GLOW.ribbonSmooth(tipPts, side, 1.5, 0.0, WuyouFx.WHITE, 1f);
            GLOW.alpha = 0.65f * fa;
            GLOW.ribbonSmooth(tipPts, side, 0.55, 0.0, WuyouFx.WHITE, 1f);
            GLOW.alpha = 1f;
        }

        // ---- กระทบพื้น: ร่องลึกเรืองแสง คลื่นกระแทก กำแพงแสง
        double age = t - IMP;
        if (age >= 0) {
            double L = cfg.wuyouGiantLength;
            double hw = cfg.wuyouGiantHalfWidth;
            double reach = WuyouTimeline.GIANT_PIVOT_AHEAD + L * WuyouTimeline.clamp01(age / WuyouTimeline.GIANT_CARVE);
            float fa = (float) (1.0 - sm((t - carveEnd) / (WuyouTimeline.GIANT_FADE * 0.8)));
            final int n = 18;
            Vec3d[] line = new Vec3d[n];
            for (int i = 0; i < n; i++) {
                double d = WuyouTimeline.GIANT_PIVOT_AHEAD + (reach - WuyouTimeline.GIANT_PIVOT_AHEAD) * i / (n - 1.0);
                double x = r.start.x + fwd.x * d, z = r.start.z + fwd.z * d;
                int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
                double y = world.isChunkLoaded(bx >> 4, bz >> 4) ? world.getTopY(Heightmap.Type.WORLD_SURFACE, bx, bz) : r.start.y;
                line[i] = new Vec3d(x, y + 0.35, z);
            }
            if (reach > WuyouTimeline.GIANT_PIVOT_AHEAD + 0.5) {
                // ร่องเรืองแสงบนพื้น: ฟุ้งแสงรีหลายก้อนซ้อนต่อเนื่อง (แกนกลางสว่างคมไล่ขอบนุ่ม) แทนแถบแบนขอบแข็ง
                for (int i = 0; i < n - 1; i++) {
                    Vec3d along = line[i + 1].subtract(line[i]);
                    if (along.lengthSquared() < 1.0e-6) continue;
                    Vec3d mid = Mesh.lerp(line[i], line[i + 1], 0.5);
                    Vec3d half = along.multiply(0.85);
                    float edge = (float) (0.55 + 0.45 * i / (n - 1.0));
                    WuyouRenderer.sprite(WuyouRenderer.TEX_GLOW, mid.add(0, 0.15, 0), side.multiply(hw * 1.5), half, 0.30f * fa * edge);
                    WuyouRenderer.sprite(WuyouRenderer.TEX_GLOW, mid.add(0, 0.2, 0), side.multiply(hw * 0.55), half, 0.40f * fa * edge);
                    // ม่านแสงตั้งตามแนวฟัน: เสาแสงนุ่มเรียงถี่ ๆ ซ้อนกันเป็นผืนเดียว ล่างสว่างบนจาง
                    double h = 16.0 * (1.0 - 0.45 * i / (n - 1.0));
                    WuyouRenderer.softPillar(line[i], h, 2.6, 0.13f * fa);
                }
                Vec3d front = line[n - 1];
                if (age < WuyouTimeline.GIANT_CARVE + 8) {
                    WuyouRenderer.softPillar(front, 44.0, hw * 0.5 + 2.0, 0.50f * fa);
                    WuyouRenderer.softGlow(front.add(0, 1.2, 0), 7.0, 0.45f * fa);
                    WuyouRenderer.flare(front.add(0, 1.5, 0), 11.0, T * 0.05, 0.7f * fa);
                }
            }
            if (age < 18) {
                float al = (float) (1.0 - age / 18.0);
                double rr = 2.0 + age * 3.0;
                Vec3d base = new Vec3d(r.start.x + fwd.x * 12.0, r.start.y + 0.3, r.start.z + fwd.z * 12.0);
                WuyouRenderer.softRing(base, FX, FZ, rr, al);
                WuyouRenderer.softRing(base.add(0, 0.2, 0), FX, FZ, rr * 0.66, al * 0.7f);
                WuyouRenderer.softGlow(base.add(0, 1.5, 0), 8.0 + age * 1.1, al * 0.6f);
                WuyouRenderer.rays(base.add(0, 2.0, 0), 12.0 + age * 1.6, 1.5, 16, age * 0.03, al * 0.7f);
                WuyouRenderer.flare(base.add(0, 2, 0), 18.0 * al + 4.0, age * 0.2, al);
            }
        }
    }
}
