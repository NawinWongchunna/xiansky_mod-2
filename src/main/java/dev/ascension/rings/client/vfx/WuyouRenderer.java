package dev.ascension.rings.client.vfx;

import dev.ascension.rings.AscensionMod;
import dev.ascension.rings.WuyouTimeline;
import dev.ascension.rings.client.vfx.WuyouFx.Pose;
import dev.ascension.rings.client.wuyou.WuyouState;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * VFX วิชาคุมกระบี่ — กระบี่ไร้กังวล 72 เล่ม (โมเดล 3 มิติทั้งหมด วาด 2 ชั้น: ชั้นทึบ + ชั้นเรืองแสง additive)
 * ไฟล์นี้: ตัวควบคุมการวาด + รัศมีกระบี่หลังไหล่ + Z ขี่กระบี่ + X ค่ายกลโคจร + V กระบี่ล็อกเป้า
 * (C ฝนกระบี่ / B ค่ายปากั้ว / N กระบี่ยักษ์ อยู่ใน {@link WuyouRenderB})
 */
public final class WuyouRenderer {
    private static final Identifier FLARE = new Identifier(AscensionMod.MOD_ID, "textures/vfx/yy/flare_white.png");
    /** ภาพแสงนุ่ม ๆ (สร้างเอง ทอง-ขาว): ฟุ้ง / วงคลื่น / เสาแสง / ลำแสงบาง / รอยแหวกมิติ 12 เฟรม (ปิด → เปิดเต็ม) */
    static final Identifier TEX_GLOW = wuyouTex("glow");
    static final Identifier TEX_RING = wuyouTex("shock_ring");
    static final Identifier TEX_BEAM = wuyouTex("beam");
    static final Identifier TEX_RAY = wuyouTex("ray");
    static final int RIFT_FRAMES = 12;
    static final Identifier[] TEX_RIFT = new Identifier[RIFT_FRAMES];

    static {
        for (int i = 0; i < RIFT_FRAMES; i++) TEX_RIFT[i] = wuyouTex(String.format("rift_%02d", i));
    }

    private static Identifier wuyouTex(String name) {
        return new Identifier(AscensionMod.MOD_ID, "textures/vfx/wuyou/" + name + ".png");
    }
    static final Mesh SOLID = new Mesh();
    static final Mesh GLOW = new Mesh();
    static final Vec3d UP = new Vec3d(0, 1, 0);
    static final Vec3d FX = new Vec3d(1, 0, 0), FZ = new Vec3d(0, 0, 1);

    /** ข้อมูลเฟรมปัจจุบัน (ตั้งค่าใน render) */
    static AscensionRenderer.Frame F;
    static float TD;
    static double T;

    private static final class Flare {
        Vec3d p;
        double size, roll;
        float a;
        float tr = 1f, tg = 1f, tb = 1f;
    }

    /** สีย้อมปัจจุบันของภาพแสง (sprite/flare ที่สร้างหลังจากเรียก tint จะถูกย้อมสีนี้) */
    private static float tR = 1f, tG = 1f, tB = 1f;

    static void tint(float r, float g, float b) {
        tR = r;
        tG = g;
        tB = b;
    }

    static void untint() {
        tR = 1f;
        tG = 1f;
        tB = 1f;
    }

    private static final List<Flare> FLARES = new ArrayList<>();

    /** ภาพแสงแบบแผ่น (วางตามแกน right/up) หรือหันเข้ากล้อง — วาดทีหลังโมเดลทึบ แบบบวกแสง */
    private static final class Sprite {
        Identifier tex;
        Vec3d c, r, u;
        float a;
        float tr = 1f, tg = 1f, tb = 1f;
    }

    private static final List<Sprite> SPRITES = new ArrayList<>();
    private static final Map<UUID, Float> HALO = new HashMap<>();
    private static long lastNs = 0;

    private WuyouRenderer() {}

    static double sm(double x) {
        return WuyouTimeline.smoother(x);
    }

    static Vec3d bez(Vec3d a, Vec3d c, Vec3d b, double e) {
        double u = 1 - e;
        return a.multiply(u * u).add(c.multiply(2 * u * e)).add(b.multiply(e * e));
    }

    /** ทิศความกว้างของริบบิ้นที่หันเข้าหากล้อง */
    static Vec3d wideToCam(Vec3d dir, Vec3d at) {
        Vec3d w = dir.crossProduct(F.cam.subtract(at));
        return w.lengthSquared() < 1.0e-8 ? UP : w.normalize();
    }

    static void flare(Vec3d p, double size, double roll, float a) {
        if (a <= 0.01f || size <= 0.01) return;
        Flare f = new Flare();
        f.p = p;
        f.size = size;
        f.roll = roll;
        f.a = Math.min(1f, a);
        f.tr = tR;
        f.tg = tG;
        f.tb = tB;
        FLARES.add(f);
    }

    /** แผ่นภาพนุ่ม ๆ: right/up = เวกเตอร์ครึ่งความกว้าง/ครึ่งความสูง */
    static void sprite(Identifier tex, Vec3d c, Vec3d right, Vec3d up, float a) {
        if (a <= 0.01f) return;
        Sprite s = new Sprite();
        s.tex = tex;
        s.c = c;
        s.r = right;
        s.u = up;
        s.a = Math.min(1f, a);
        s.tr = tR;
        s.tg = tG;
        s.tb = tB;
        SPRITES.add(s);
    }

    /** แผ่นภาพนุ่ม ๆ หันเข้ากล้อง (half = ครึ่งขนาด) */
    static void spriteBB(Identifier tex, Vec3d c, double half, double roll, float a) {
        if (a <= 0.01f || half <= 0.01) return;
        double cs = Math.cos(roll), sn = Math.sin(roll);
        Vec3d right = F.camRight.multiply(cs).add(F.camUp.multiply(sn)).multiply(half);
        Vec3d up = F.camUp.multiply(cs).subtract(F.camRight.multiply(sn)).multiply(half);
        sprite(tex, c, right, up, a);
    }

    // ------------------------------------------------------------------ แสงนุ่ม (แทนแผ่น/วงแหวน/ทรงกระบอกที่ขอบแข็ง)

    /** วงคลื่นแสงนุ่มบนระนาบ ex/ey — r = รัศมีเส้นสว่างของวง (ภาพวงสว่างสุดที่ 80% ของขอบแผ่น) */
    static void softRing(Vec3d c, Vec3d ex, Vec3d ey, double r, float a) {
        if (r <= 0.05 || a <= 0.01f) return;
        double h = r / 0.80;
        sprite(TEX_RING, c, ex.multiply(h), ey.multiply(h), a);
    }

    /** เสาแสงนุ่มตั้งตรง — แผ่นภาพหมุนรอบแกนตั้งให้หันเข้ากล้องเสมอ (ไม่เห็นเป็นเหลี่ยม/ลายทาง) */
    static void softPillar(Vec3d base, double height, double halfW, float a) {
        if (height <= 0.1 || halfW <= 0.01 || a <= 0.01f) return;
        Vec3d toCam = F.cam.subtract(base);
        Vec3d hor = new Vec3d(toCam.x, 0, toCam.z);
        Vec3d right = hor.lengthSquared() < 1.0e-8 ? F.camRight : UP.crossProduct(hor).normalize();
        sprite(TEX_BEAM, base.add(0, height * 0.5, 0), right.multiply(halfW), UP.multiply(height * 0.5), a);
    }

    /** ฟุ้งแสงกลมนุ่ม หันเข้ากล้อง */
    static void softGlow(Vec3d c, double half, float a) {
        spriteBB(TEX_GLOW, c, half, 0, a);
    }

    /** ลำแสงบางแฉกออกจากจุด c (หันเข้ากล้อง) n เส้น ยาว len กว้าง w */
    static void rays(Vec3d c, double len, double w, int n, double rot, float a) {
        if (len <= 0.05 || a <= 0.01f) return;
        for (int k = 0; k < n; k++) {
            double phi = rot + k * (2.0 * Math.PI / n) + (WuyouTimeline.hash(k, 77) - 0.5) * 0.5;
            double ln = len * (0.55 + 0.45 * WuyouTimeline.hash(k, 78));
            double cs = Math.cos(phi), sn = Math.sin(phi);
            Vec3d dir = F.camRight.multiply(cs).add(F.camUp.multiply(sn));
            Vec3d perp = F.camRight.multiply(-sn).add(F.camUp.multiply(cs));
            sprite(TEX_RAY, c.add(dir.multiply(ln * 0.5)), perp.multiply(w * 0.5), dir.multiply(-ln * 0.5), a);
        }
    }

    public static void render(WorldRenderContext ctx) {
        if (WuyouState.MODE.isEmpty() && WuyouState.RUNS.isEmpty() && WuyouState.SUMMONS.isEmpty()) {
            if (!HALO.isEmpty()) HALO.clear();
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientWorld world = mc.world;
        if (world == null) return;
        TD = ctx.tickDelta();
        T = WuyouState.clientTick + TD;
        F = AscensionRenderer.makeFrame(ctx);
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0.016f : Math.min(0.1f, (now - lastNs) / 1.0e9f);
        lastNs = now;

        SOLID.clear();
        GLOW.clear();
        SOLID.twoSided = false;
        GLOW.twoSided = true;
        SOLID.alpha = 1f;
        GLOW.alpha = 1f;
        FLARES.clear();
        SPRITES.clear();
        untint();

        for (UUID id : WuyouState.MODE) {
            PlayerEntity p = world.getPlayerByUuid(id);
            if (p == null || p.isSpectator() || p.isInvisible()) continue;
            if (WuyouState.SUMMONS.containsKey(id)) {
                // กำลังเล่นฉากเรียกกระบี่: กระบี่ถูกวาดโดย WuyouSummon (กันวาดซ้อน)
                HALO.put(id, 1f);
                continue;
            }
            drawHalo(id, p, WuyouState.RUNS.get(id), dt);
        }
        for (WuyouState.Summon sum : WuyouState.SUMMONS.values()) {
            PlayerEntity p = world.getPlayerByUuid(sum.id);
            if (p != null && !p.isSpectator() && !p.isInvisible()) WuyouSummon.draw(sum, p);
        }
        for (WuyouState.Run r : WuyouState.RUNS.values()) {
            PlayerEntity p = world.getPlayerByUuid(r.uuid);
            switch (r.kind) {
                case WuyouTimeline.RIDE -> drawRide(r, p);
                case WuyouTimeline.ARRAY -> drawArray(r, p);
                case WuyouTimeline.HEART -> drawHeart(r, p);
                case WuyouTimeline.RAIN -> WuyouRenderB.drawRain(r, p, world);
                case WuyouTimeline.BAGUA -> WuyouRenderB.drawBagua(r);
                case WuyouTimeline.GIANT -> WuyouRenderB.drawGiant(r, p, world);
                case WuyouTimeline.DOMAIN -> WuyouDomain.draw(r, p, world);
                case WuyouTimeline.BLOOD -> WuyouBlood.draw(r, p, world);
                default -> { }
            }
        }

        AscensionRenderer.beginWorldState();
        MeshRender.draw(F, SOLID, MeshRender.NEUTRAL, 1f, false);
        MeshRender.draw(F, GLOW, MeshRender.NEUTRAL, 1f, true);
        if (!FLARES.isEmpty()) {
            AscensionRenderer.Batch g = new AscensionRenderer.Batch(FLARE, true, F);
            for (Flare fl : FLARES) {
                g.tint(fl.tr, fl.tg, fl.tb);
                g.billboard(fl.p, fl.size, fl.roll, fl.a);
            }
            g.end();
        }
        if (!SPRITES.isEmpty()) {
            // รวมตามภาพ (บวกแสง ลำดับไม่มีผล) แล้ววาดทีละภาพ
            Map<Identifier, List<Sprite>> by = new LinkedHashMap<>();
            for (Sprite sp : SPRITES) by.computeIfAbsent(sp.tex, k -> new ArrayList<>()).add(sp);
            for (Map.Entry<Identifier, List<Sprite>> en : by.entrySet()) {
                AscensionRenderer.Batch g = new AscensionRenderer.Batch(en.getKey(), true, F);
                for (Sprite sp : en.getValue()) {
                    g.tint(sp.tr, sp.tg, sp.tb);
                    g.quad(sp.c, sp.r, sp.u, sp.a);
                }
                g.end();
            }
        }
        AscensionRenderer.endWorldState();
    }

    // ------------------------------------------------------------------ รัศมีกระบี่หลังไหล่ (โหมดถือกระบี่)

    private static void drawHalo(UUID id, PlayerEntity p, WuyouState.Run run, float dt) {
        int kind = run == null ? -1 : run.kind;
        boolean hidden = kind == WuyouTimeline.ARRAY || kind == WuyouTimeline.BAGUA || kind == WuyouTimeline.GIANT || kind == WuyouTimeline.DOMAIN || kind == WuyouTimeline.BLOOD;
        float a = HALO.getOrDefault(id, 0f);
        a = hidden ? 0f : Math.min(1f, a + dt * 3.0f);
        HALO.put(id, a);
        if (a < 0.02f) return;
        int skip0 = (kind == WuyouTimeline.RAIN || kind == WuyouTimeline.HEART || kind == WuyouTimeline.RIDE) ? 1 : 0;
        // วาดตามท่า (ถือมือ / หลังหลายเล่ม / หลังเล็งหน้า) รวมอนิเมชันเปลี่ยนท่า
        WuyouStance.draw(id, p, skip0, a, TD, T);
    }

    // ------------------------------------------------------------------ Z ขี่กระบี่

    private static void drawRide(WuyouState.Run r, PlayerEntity p) {
        if (p == null) return;
        float pose = WuyouState.ridePose(r.uuid, TD);
        if (pose <= 0.01f) return;
        double age = r.ticks + TD;
        Vec3d feet = p.getLerpedPos(TD);
        Vec3d face = WuyouFx.norm(Mesh.lerp(r.prevFace, r.face, TD));
        double pit = r.prevPitch + (r.pitch - r.prevPitch) * TD;
        Vec3d a = WuyouFx.norm(face.multiply(Math.cos(pit)).add(0, Math.sin(pit), 0));
        double s = 1.15 * (0.25 + 0.75 * pose);

        Vec3d guard = feet.add(0, -0.05, 0).subtract(a.multiply(1.05 * s));
        Pose sp = WuyouFx.flying(guard, a, s, 0.0);
        sp.wmul = 2.3;
        WuyouFx.draw(SOLID, GLOW, sp, T, 2, pose);

        // วงแสงตอนกระบี่ปรากฏ
        if (age < 16) {
            double rr = 0.8 + age * 0.55;
            softRing(feet.add(0, 0.06, 0), FX, FZ, rr, (float) (1.0 - age / 16.0));
        }

        // รอยแสงตามหลัง (ยิ่งเร็วยิ่งชัด)
        double speed = r.vel.length();
        float ramp = (float) WuyouTimeline.clamp01((speed - 0.12) / 0.5) * pose;
        if (ramp > 0.02f) {
            final int n = 20;
            Vec3d[] pts = new Vec3d[n];
            pts[0] = feet.add(0, 0.05, 0).subtract(a.multiply(1.2 * s));
            for (int k = 1; k < n; k++) {
                Vec3d h = r.ticks - k >= 1 ? r.hist[(r.ticks - k) & 31] : null;
                pts[k] = h == null ? pts[k - 1] : h.add(0, 0.05, 0).subtract(a.multiply(1.2 * s));
            }
            Vec3d wide = wideToCam(a, pts[n / 2]);
            GLOW.alpha = 0.30f * ramp;
            GLOW.ribbonSmooth(pts, wide, 0.75, 0.0, WuyouFx.GOLD, 1f);
            GLOW.alpha = 0.60f * ramp;
            GLOW.ribbonSmooth(pts, wide, 0.30, 0.0, WuyouFx.PALE, 1f);
            GLOW.alpha = 1.0f * ramp;
            GLOW.ribbonSmooth(pts, wide, 0.10, 0.0, WuyouFx.WHITE, 1f);
            GLOW.alpha = 1f;
        }
        flare(sp.tip(), 1.1, T * 0.05, 0.55f * pose);
        flare(feet.add(0, 0.15, 0), 2.4, 0, 0.30f * pose);
    }

    // ------------------------------------------------------------------ X ค่ายกลกระบี่โคจร

    private static Vec3d volleyTip(Vec3d p0, Vec3d p1, int i, double e) {
        Vec3d d = p1.subtract(p0);
        Vec3d side = WuyouFx.norm(UP.crossProduct(d));
        Vec3d ctrl = p0.add(d.multiply(0.5)).add(0, 7.0 + 9.0 * WuyouTimeline.hash(i, 10), 0)
                .add(side.multiply((WuyouTimeline.hash(i, 11) - 0.5) * 10.0));
        return bez(p0, ctrl, p1, Math.pow(WuyouTimeline.clamp01(e), 1.7));
    }

    private static Pose bulge(Pose q, Vec3d center, double amt) {
        if (amt > 0.001) q.o = q.o.add(WuyouFx.norm(q.o.subtract(center)).multiply(amt));
        return q;
    }

    private static void drawArray(WuyouState.Run r, PlayerEntity p) {
        if (p == null) return;
        final int N = WuyouTimeline.SWORDS;
        final int FORM = WuyouTimeline.ARRAY_FORM, RET = WuyouTimeline.ARRAY_RETURN;
        double t = r.ticks + TD;
        Vec3d feet = p.getLerpedPos(TD);
        double yaw = MathHelper.lerpAngleDegrees(TD, p.prevBodyYaw, p.bodyYaw);
        Vec3d center = feet.add(0, 1.1, 0);
        boolean launched = r.launchAt >= 0 && r.launchAim != null;
        boolean ending = r.endAt >= 0;
        boolean orbit = !launched && !ending && t >= FORM;
        float ringA = (float) (sm((t - FORM * 0.6) / 10.0) * (ending ? 1.0 - sm((t - r.endAt) / 8.0) : 1.0));

        for (int i = 0; i < N; i++) {
            Pose halo = WuyouFx.haloPose(i, feet, yaw, T);
            Pose ring = WuyouFx.ringPose(i, center, t, 1.0 + 0.02 * Math.sin(t * 0.1 + i));
            Pose q;
            if (t < FORM) {
                double u = sm((t - i / 72.0 * 10.0) / (FORM - 10.0));
                q = bulge(WuyouFx.lerp(halo, ring, u), center, Math.sin(Math.PI * u) * 1.6);
            } else {
                q = ring;
            }
            Vec3d trailFrom = null;
            Vec3d[] flightTrail = null;

            if (launched) {
                double lt = t - r.launchAt;
                double dep = WuyouTimeline.hash(i, 7) * WuyouTimeline.ARRAY_SPREAD;
                double ti = lt - dep;
                if (ti >= 0) {
                    Vec3d p0 = WuyouFx.ringPose(i, center, r.launchAt + dep, 1.0).tip();
                    Vec3d p1 = r.launchAim.add((WuyouTimeline.hash(i, 8) - 0.5) * 7.0, -0.25 - 0.3 * WuyouTimeline.hash(i, 12),
                            (WuyouTimeline.hash(i, 9) - 0.5) * 7.0);
                    double e = ti / WuyouTimeline.ARRAY_FLIGHT;
                    double roll = WuyouTimeline.hash(i, 13) * Math.PI;
                    double sBase = WuyouFx.ringPose(i, center, t, 1.0).s;
                    if (e < 1.0) {
                        Vec3d tip = volleyTip(p0, p1, i, e);
                        Vec3d tip2 = e < 0.94 ? volleyTip(p0, p1, i, e + 0.05) : tip;
                        Vec3d dir = e < 0.94 ? tip2.subtract(tip) : tip.subtract(volleyTip(p0, p1, i, e - 0.05));
                        Vec3d a = WuyouFx.norm(dir);
                        double s = WuyouTimeline.lerp(sBase, 0.8, e);
                        q = WuyouFx.flying(tip.subtract(a.multiply(WuyouSwordModel.LEN * s)), a, s, roll);
                        flightTrail = new Vec3d[7];
                        for (int k = 0; k < 7; k++) flightTrail[k] = volleyTip(p0, p1, i, Math.max(0.0, e - k * 0.055));
                    } else {
                        Vec3d a = WuyouFx.norm(p1.subtract(volleyTip(p0, p1, i, 0.95)));
                        q = WuyouFx.flying(p1.subtract(a.multiply(WuyouSwordModel.LEN * 0.8)), a, 0.8, roll);
                        if (ending) {
                            double u = sm((t - r.endAt - i / 72.0 * 6.0) / (RET - 6.0));
                            q = bulge(WuyouFx.lerp(q, halo, u), p1, Math.sin(Math.PI * u) * 2.0);
                            trailFrom = u > 0.02 && u < 0.98 ? q.tip() : null;
                        }
                    }
                }
            } else if (ending) {
                double u = sm((t - r.endAt - i / 72.0 * 6.0) / (RET - 6.0));
                q = bulge(WuyouFx.lerp(ring, halo, u), center, Math.sin(Math.PI * u) * 1.2);
            }

            // ตีอัตโนมัติ: กระบี่ 3 เล่มพุ่งไปโดนเป้าแล้วกลับเข้าวง
            if (orbit) {
                for (WuyouState.Strike st : r.strikes) {
                    double age = t - st.at;
                    if (age < 0 || age >= 12) continue;
                    int b = Math.floorMod(st.base * 5, N);
                    boolean mine = false;
                    for (int n = 0; n < 3; n++) if ((b + n * 24) % N == i) mine = true;
                    if (!mine) continue;
                    Vec3d tgt = st.pos.add((WuyouTimeline.hash(i, 21) - 0.5) * 0.8, (WuyouTimeline.hash(i, 22) - 0.5) * 0.8, (WuyouTimeline.hash(i, 23) - 0.5) * 0.8);
                    Vec3d from = q.tip();
                    Vec3d a = WuyouFx.norm(tgt.subtract(from));
                    double s = q.s * 1.15;
                    Pose hit = WuyouFx.flying(tgt.subtract(a.multiply(WuyouSwordModel.LEN * s)), a, s, 0.0);
                    double e = Math.sin(Math.PI * age / 12.0);
                    e = e * e * (3 - 2 * e);
                    q = WuyouFx.lerp(q, hit, e);
                    flightTrail = new Vec3d[]{q.tip(), Mesh.lerp(q.tip(), from, 0.3), Mesh.lerp(q.tip(), from, 0.6), from};
                }
            }

            WuyouFx.draw(SOLID, null, q, T, 1, 1f);

            if (flightTrail != null) {
                Vec3d wide = wideToCam(WuyouFx.norm(flightTrail[0].subtract(flightTrail[flightTrail.length - 1])), flightTrail[0]);
                GLOW.alpha = 0.28f;
                GLOW.ribbonSmooth(flightTrail, wide, 0.28, 0.0, WuyouFx.GOLD, 1f);
                GLOW.alpha = 0.85f;
                GLOW.ribbonSmooth(flightTrail, wide, 0.07, 0.0, WuyouFx.WHITE, 1f);
                GLOW.alpha = 1f;
            } else if (orbit && ringA > 0.05f) {
                Vec3d[] pts = new Vec3d[6];
                for (int k = 0; k < 6; k++) pts[k] = WuyouFx.ringPose(i, center, t - k * 0.9, 1.0).tip();
                Vec3d wide = wideToCam(q.a, pts[0]);
                GLOW.alpha = 0.26f * ringA;
                GLOW.ribbonSmooth(pts, wide, 0.12, 0.0, WuyouFx.GOLD, 1f);
                GLOW.alpha = 0.7f * ringA;
                GLOW.ribbonSmooth(pts, wide, 0.035, 0.0, WuyouFx.WHITE, 1f);
                GLOW.alpha = 1f;
            } else if (trailFrom != null) {
                flare(trailFrom, 0.6, 0, 0.4f);
            }
        }

        // วงโคจรจาง ๆ 6 วง (เหมือนวงแหวนดาราศาสตร์)
        if (ringA > 0.03f) {
            for (int j = 0; j < WuyouFx.RINGS; j++) {
                Pose q0 = WuyouFx.ringPose(j * WuyouFx.PER_RING, center, t, 1.0);
                Vec3d ex = WuyouFx.norm(q0.mid().subtract(center));
                Vec3d ey = WuyouFx.norm(q0.w.crossProduct(ex));
                double R = WuyouFx.RING_R[j];
                softRing(center, ex, ey, R, 0.30f * ringA);
            }
            flare(center, 4.0 + 0.4 * Math.sin(t * 0.2), t * 0.02, 0.22f * ringA);
        }
        if (t < FORM + 6) flare(center, 2.0 + (t / FORM) * 5.0, 0, (float) (0.5 * (1.0 - t / (FORM + 6.0))));

        // ยิงฝูง: คลื่นกระแทกที่จุดเป้า 5 จังหวะ
        if (launched) {
            double lt = t - r.launchAt;
            Vec3d q = r.launchAim;
            for (int k = 0; k < 5; k++) {
                double age = lt - (WuyouTimeline.ARRAY_FLIGHT + 4 * k);
                if (age < 0 || age > 10) continue;
                double rr = 1.5 + age * 1.5;
                float al = (float) (1.0 - age / 10.0);
                softRing(q.add(0, 0.2, 0), FX, FZ, rr, al);
                softGlow(q.add(0, 0.6, 0), 3.0 * al + 0.6, al * 0.5f);
                flare(q.add(0, 0.8, 0), 6.0 * al + 1.0, age * 0.1, al * 0.8f);
            }
        }
        for (WuyouState.Strike st : r.strikes) {
            double age = t - st.at - 5;
            if (age >= 0 && age < 6) flare(st.pos, 2.4 * (1.0 - age / 6.0) + 0.4, 0, (float) (1.0 - age / 6.0));
        }
    }

    // ------------------------------------------------------------------ V กระบี่ล็อกเป้า

    private static void drawHeart(WuyouState.Run r, PlayerEntity p) {
        double t = r.ticks + TD;
        double total = WuyouTimeline.heartTotal();
        if (t > total + 4) return;
        Vec3d hand0 = r.start.add(0, 1.4, 0);
        Vec3d handNow = p == null ? hand0 : WuyouState.hand(p, TD);
        Vec3d tgt = r.hitPos;
        Vec3d pos = WuyouState.heartPath(t, hand0, tgt, handNow);
        Vec3d prev = WuyouState.heartPath(Math.max(0.0, t - 0.8), hand0, tgt, handNow);
        Vec3d a = pos.subtract(prev);
        a = a.lengthSquared() < 1.0e-6 ? WuyouFx.norm(tgt.subtract(hand0)) : a.normalize();
        float fade = (float) (1.0 - sm((t - (total - 3.0)) / 6.0));
        double s = 0.95;

        Pose sp = WuyouFx.flying(pos.subtract(a.multiply(WuyouSwordModel.LEN * s * 0.5)), a, s, t * 0.1);
        WuyouFx.draw(SOLID, GLOW, sp, T, 2, fade);

        // รอยแสงโค้งตามหลัง (ย้อนเวลา)
        final int n = 26;
        Vec3d[] pts = new Vec3d[n];
        for (int k = 0; k < n; k++) pts[k] = WuyouState.heartPath(Math.max(0.0, t - k * 0.55), hand0, tgt, handNow);
        Vec3d wide = wideToCam(a, pos);
        WuyouSwordModel.trail(GLOW, pts, wide, 0.34, fade);
        GLOW.alpha = 0.6f * fade;
        GLOW.ribbonSmooth(pts, wide, 0.5, 0.0, WuyouFx.GOLD, 1f);
        GLOW.alpha = 1f;
        flare(pos, 1.6, T * 0.06, 0.7f * fade);

        // วงล็อกเป้า (หันเข้าหากล้อง)
        double lastHit = WuyouTimeline.heartHit(WuyouTimeline.HEART_LOOPS);
        float la = (float) (sm(t / 6.0) * (1.0 - sm((t - lastHit - 2.0) / 6.0)));
        if (la > 0.02f) {
            double rr = 1.1 + 1.8 * (1.0 - sm(t / 9.0));
            double rot = t * 0.12;
            softRing(tgt, F.camRight, F.camUp, rr, la);
            softRing(tgt, F.camRight, F.camUp, rr * 0.55, la * 0.8f);
            GLOW.alpha = la;
            for (int k = 0; k < 4; k++) {
                double a0 = rot + k * Math.PI / 2;
                GLOW.annulus(tgt, F.camRight, F.camUp, rr + 0.18, rr + 0.34, a0, a0 + 0.55, 6, WuyouFx.WHITE, 1f);
            }
            GLOW.alpha = 1f;
            flare(tgt, 1.2 + 0.2 * Math.sin(t * 0.4), 0, 0.5f * la);
        }
        // วงกระแทกตอนฟันโดน
        for (int k = 0; k < r.hitAt.length; k++) {
            if (r.hitAt[k] < 0) continue;
            double age = r.ticks - r.hitAt[k] + TD;
            if (age < 0 || age > 10) continue;
            float al = (float) (1.0 - age / 10.0);
            softRing(tgt, F.camRight, F.camUp, 0.4 + age * 0.5, al);
            softRing(tgt, FX, FZ, 0.6 + age * 0.7, al);
            rays(tgt, 2.4 + age * 0.35, 0.5, 8, r.hitAt[k] * 1.7, al * 0.8f);
            flare(tgt, 2.6 * al + 0.5, age * 0.2, al);
        }
    }
}
