package dev.ascension.rings.client.cult;

import dev.ascension.rings.AscensionConfig;
import dev.ascension.rings.CultTimeline;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * สถานะฝั่ง client ของระบบบำเพ็ญเพียร: ขั้นของตัวเอง (ล็อก/ปลดล็อกพลังอื่น) + คัทซีนบรรลุหยวนอิงของทุกคนที่อยู่ใกล้
 * ภาพทั้งหมดคำนวณจากเวลา (tick + partial tick) ของ run จึงตรงกับฝั่ง server และเลื่อนเฟรมได้เนียน
 *
 * สองด่าน: ด่าน 1 (adv = -1) รวบรวมพลังธรรมชาติ นับ ticks / ด่าน 2 (adv >= 0) นับ u = adv + partial ตามไทม์ไลน์ใน {@link CultTimeline}
 */
public final class CultState {
    public static final class Run {
        public final UUID uuid;
        public final Vec3d pos;
        public final float yaw;
        /** tick นับจากเริ่มนั่ง (ต่อเนื่องทั้งสองด่าน) */
        public int ticks = 0;
        /** tick นับจากเข้าด่าน 2 / -1 = ยังอยู่ด่าน 1 */
        public int adv = -1;
        /** ticks ตอนเข้าด่าน 2 (ใช้ต่อกล้อง/ท้องฟ้าให้เนียน) */
        public int advAt = -1;
        /** รัศมีคลื่นชีวิต/คลื่นระเบิดจาก server (0 = ปิด) */
        public float growR = 0f, blastR = 0f;
        /** tick ที่ได้รับ CU_END / -1 = ยังไม่จบ */
        public int endAt = -1;
        public boolean success = false;
        /** ข้อมูลที่ renderer คำนวณครั้งเดียวต่อ run (ต้นไม้ออร่า/แหล่งพลังพืช) */
        public Object fx;

        Run(UUID uuid, Vec3d pos, float yaw) {
            this.uuid = uuid;
            this.pos = pos;
            this.yaw = yaw;
        }

        /** เวลาด่าน 2 (tick + partial) หรือ -1 ถ้ายังไม่เข้าด่าน 2 */
        public double u(float td) {
            return adv < 0 ? -1.0 : adv + td;
        }

        /** เวลารวมนับจากเริ่ม */
        public double t(float td) {
            return ticks + td;
        }
    }

    public static final Map<UUID, Run> RUNS = new LinkedHashMap<>();
    /** 0 = ยังไม่บรรลุ (ใช้พลังอื่นไม่ได้), 1 = หยวนอิง */
    public static volatile int realm = 0;
    /** นับ tick ฝั่ง client */
    public static int clientTick = 0;
    /** tick ที่เข้าโลก (ไว้โชว์คำใบ้ปุ่ม O ช่วงแรก) */
    public static int joinTick = -1;

    private static Perspective savedPerspective = null;

    private CultState() {}

    // ------------------------------------------------------------------ แพ็กเก็ต

    public static void start(UUID id, Vec3d pos, float yaw, int ticks, int u) {
        Run r = new Run(id, pos, yaw);
        r.ticks = Math.max(0, ticks);
        if (u >= 0) {
            r.adv = u;
            r.advAt = Math.max(0, r.ticks - u);
        }
        RUNS.put(id, r);
    }

    public static void advance(UUID id, float growR, float blastR) {
        Run r = RUNS.get(id);
        if (r == null || r.adv >= 0) return;
        r.adv = 0;
        r.advAt = r.ticks;
        r.growR = growR;
        r.blastR = blastR;
    }

    public static void end(UUID id, boolean success) {
        Run r = RUNS.get(id);
        if (r == null) return;
        r.success = success;
        if (r.endAt < 0) r.endAt = r.ticks;
    }

    public static void setRealm(int v) {
        realm = v;
    }

    public static void clear() {
        restorePerspective();
        RUNS.clear();
        realm = 0;
        joinTick = -1;
    }

    // ------------------------------------------------------------------ ค้นหา

    public static Run local() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player == null ? null : RUNS.get(mc.player.getUuid());
    }

    /** กำลังนั่งสมาธิอยู่ (ผู้เล่นเอง): ล็อกการเดิน/โจมตี/ใช้ของ */
    public static boolean isLocalActive() {
        Run r = local();
        return r != null && r.endAt < 0;
    }

    /** run ที่เป็นจุดอ้างอิงของท้องฟ้า/เมฆ: ของตัวเองถ้ามี ไม่งั้นอันที่ใกล้ที่สุดที่ยังมืดอยู่ */
    public static Run primary(float td) {
        Run l = local();
        if (l != null) return l;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return null;
        Vec3d me = mc.player.getPos();
        Run best = null;
        double bd = Double.MAX_VALUE;
        for (Run r : RUNS.values()) {
            if (night(r, td) < 0.02f) continue;
            double d = me.squaredDistanceTo(r.pos);
            if (d < bd) {
                bd = d;
                best = r;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ ปริมาณต่าง ๆ ตามเวลา

    /** ความเข้มของฉากโดยรวมของ run นี้ (0..1) — จางตอนท้ายตามไทม์ไลน์ และจางเร็วถ้าถูกข้าม/ยกเลิก */
    public static float presence(Run r, float td) {
        double t = r.t(td);
        double p = CultTimeline.smooth(t / 20.0);
        if (r.adv >= 0) {
            double u = r.u(td);
            p *= 1.0 - CultTimeline.smooth((u - CultTimeline.FADE) / (double) (CultTimeline.TOTAL - CultTimeline.FADE));
        }
        if (r.endAt >= 0) p *= 1.0 - CultTimeline.smooth((t - r.endAt) / 24.0);
        return (float) p;
    }

    /** ความมืดของท้องฟ้า (0 = ปกติ, 1 = เที่ยงคืนเต็ม) ของ run นี้ — ฟ้าค่อย ๆ เข้าสู่กลางคืน แล้วคืนสู่ปกติท้ายฉาก */
    public static float night(Run r, float td) {
        double t = r.t(td);
        double n;
        if (r.adv < 0) {
            n = CultTimeline.smoother(t / CultTimeline.NIGHT_RAMP);
        } else {
            double u = r.u(td);
            n = CultTimeline.smoother((r.advAt + u) / CultTimeline.NIGHT_RAMP);
            n *= 1.0 - CultTimeline.smooth((u - 640.0) / 90.0);
        }
        if (r.endAt >= 0) n *= 1.0 - CultTimeline.smooth((t - r.endAt) / 40.0);
        return (float) n;
    }

    /** ความมืดของท้องฟ้าที่ผู้เล่นเห็น: run ที่ใกล้ที่สุด/มืดที่สุด จางตามระยะ */
    public static float nightAmount(float td) {
        if (RUNS.isEmpty()) return 0f;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return 0f;
        Vec3d me = mc.player.getPos();
        double best = 0.0;
        for (Run r : RUNS.values()) {
            double k = night(r, td);
            double d = me.distanceTo(r.pos);
            k *= 1.0 - CultTimeline.smooth((d - 140.0) / 220.0);
            best = Math.max(best, k);
        }
        return (float) best;
    }

    /** ใช้ปิดเมฆของ vanilla (เราวาดชั้นเมฆเองที่แหวกได้) */
    public static boolean hideClouds() {
        if (RUNS.isEmpty()) return false;
        return nightAmount(MinecraftClient.getInstance().getTickDelta()) > 0.12f;
    }

    /** ความมืด/สีฟ้ากลางคืน 0..1 ที่จุดกล้อง (ใช้กับสีท้องฟ้า) */
    public static float skyIntensity(float td) {
        return nightAmount(td);
    }

    /** น้ำหนักกล้อง cutscene (0 = กล้องปกติ, 1 = กล้องสคริปต์เต็ม) ของผู้เล่นเอง */
    public static float cameraWeight(float td) {
        if (!AscensionConfig.get().cinematic) return 0f;
        Run r = local();
        if (r == null) return 0f;
        double t = r.t(td);
        double in = CultTimeline.smooth(t / 16.0);
        double out = 1.0;
        if (r.adv >= 0) out = 1.0 - CultTimeline.smooth((r.u(td) - (CultTimeline.TOTAL - 30)) / 30.0);
        if (r.endAt >= 0) out = Math.min(out, 1.0 - CultTimeline.smooth((t - r.endAt) / 14.0));
        return (float) Math.max(0.0, in * out);
    }

    /** ท่านั่งขัดสมาธิ 0..1 ของผู้เล่นคนนี้ (ลุกขึ้นยืนตอนลงพื้นในด่าน 2) */
    public static float seated(UUID id, float td) {
        Run r = RUNS.get(id);
        if (r == null) return 0f;
        double t = r.t(td);
        double s = CultTimeline.smooth(t / 14.0);
        if (r.adv >= 0) s *= CultTimeline.seat(r.u(td));
        if (r.endAt >= 0) s *= 1.0 - CultTimeline.smooth((t - r.endAt) / 10.0);
        return (float) s;
    }

    /** ความสูงที่ร่างลอยเหนือพื้น (บล็อก) */
    public static float rise(UUID id, float td) {
        Run r = RUNS.get(id);
        if (r == null || r.adv < 0) return 0f;
        double h = CultTimeline.rise(r.u(td));
        if (r.endAt >= 0) h *= 1.0 - CultTimeline.smooth((r.t(td) - r.endAt) / 10.0);
        return (float) h;
    }

    /** ท่าฟาดกระบี่: {น้ำหนัก, มุมแขนขวา (rad), เอนหลัง 0..1} หรือ null ถ้าไม่ได้อยู่ในท่า */
    public static float[] slashArm(UUID id, float td) {
        Run r = RUNS.get(id);
        if (r == null || r.adv < 0) return null;
        double u = r.u(td);
        int a = CultTimeline.SLASH_ARM, s = CultTimeline.SLASH;
        if (u < a || u > s + 52) return null;
        double w = CultTimeline.smooth((u - a) / 14.0) * (1.0 - CultTimeline.smooth((u - (s + 30)) / 22.0));
        if (w <= 0.001) return null;
        double pitch;
        if (u < s - 6) {
            pitch = 0.95 * CultTimeline.smoother((u - a) / (double) (s - 6 - a));       // ง้างแขนไปหลัง
        } else {
            pitch = 0.95 + (-2.85 - 0.95) * CultTimeline.smoother((u - (s - 6)) / 12.0); // ฟันขึ้นฟ้าเหนือศีรษะ
        }
        double lean = CultTimeline.smooth((u - (s - 10)) / 10.0) * (1.0 - CultTimeline.smooth((u - (s + 28)) / 20.0));
        return new float[]{(float) w, (float) pitch, (float) lean};
    }

    /** FOV ที่เพิ่ม (องศา): กระแทกตอนออร่าระเบิด กว้างตอนต้นไม้ฟ้า พุ่งแรงตอนกล้องดิ่งลงหน้า */
    public static float fovBoost(float td) {
        Run r = local();
        if (r == null || r.adv < 0) return 0f;
        float w = cameraWeight(td);
        if (w <= 0f) return 0f;
        double u = r.u(td);
        double punch = 0.0;
        if (u >= CultTimeline.BURST && u < CultTimeline.BURST + 24) {
            double k = (u - CultTimeline.BURST) / 24.0;
            punch = 10.0 * (1.0 - k) * (1.0 - k);
        }
        double wide = 12.0 * CultTimeline.between(u, CultTimeline.BURST + 10, CultTimeline.BURST + 60)
                * (1.0 - CultTimeline.between(u, CultTimeline.TREE_FULL, CultTimeline.DIVE - 10));
        double dive = 32.0 * CultTimeline.smooth((u - (CultTimeline.DIVE - 2)) / 14.0)
                * (1.0 - CultTimeline.smooth((u - CultTimeline.FACE) / 22.0));
        double slash = 7.0 * CultTimeline.between(u, CultTimeline.HIT - 6, CultTimeline.HIT + 10)
                * (1.0 - CultTimeline.between(u, CultTimeline.HIT + 20, CultTimeline.HIT + 70));
        return (float) ((punch + wide + dive + slash) * w);
    }

    /** แฟลชขาว (0..1) ตอนลูกแก้วชนกัน ออร่าระเบิด กล้องถึงหน้า และคลื่นกระบี่ถึงเมฆ — เฉพาะ run ใกล้ตัว */
    public static float flash(float td) {
        if (RUNS.isEmpty()) return 0f;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return 0f;
        Vec3d me = mc.player.getPos();
        double best = 0.0;
        for (Run r : RUNS.values()) {
            if (r.adv < 0) continue;
            double u = r.u(td);
            double f = 0.0;
            f = Math.max(f, pulse(u, CultTimeline.FUSE, 0.95, 24));
            f = Math.max(f, pulse(u, CultTimeline.BURST, 0.80, 22));
            f = Math.max(f, pulse(u, CultTimeline.FACE - 2, 0.55, 14));
            f = Math.max(f, pulse(u, CultTimeline.HIT, 0.38, 18));
            double d = me.distanceTo(r.pos);
            f *= 1.0 - CultTimeline.smooth((d - 30.0) / 70.0);
            best = Math.max(best, f);
        }
        return (float) best;
    }

    private static double pulse(double t, double at, double peak, double len) {
        if (t < at || t > at + len) return 0.0;
        double k = (t - at) / len;
        return peak * (1.0 - k) * (1.0 - k);
    }

    /** ผู้เล่นเองขั้นแรกยังไม่บรรลุและเพิ่งเข้าโลก: โชว์คำใบ้ปุ่ม O (0..1) */
    public static float hintAlpha(float td) {
        if (realm >= 1 || joinTick < 0 || isLocalActive()) return 0f;
        float since = clientTick + td - joinTick;
        if (since < 20f || since > 900f) return 0f;
        float in = (float) CultTimeline.smooth((since - 20f) / 20f);
        float out = 1f - (float) CultTimeline.smooth((since - 860f) / 40f);
        return in * out;
    }

    /** คำใบ้ "กด O อีกครั้งเพื่อทะลวงขั้น" (0..1) — โผล่หลังรวบรวมพลังพอ กะพริบเบา ๆ */
    public static float advanceHintAlpha(float td) {
        Run r = local();
        if (r == null || r.adv >= 0 || r.endAt >= 0) return 0f;
        double t = r.t(td);
        double in = CultTimeline.smooth((t - CultTimeline.GATHER_MIN) / 24.0);
        double pulse = 0.72 + 0.28 * Math.sin(t * 0.13);
        return (float) (in * pulse);
    }

    // ------------------------------------------------------------------ tick

    public static void tick(MinecraftClient mc) {
        ClientWorld w = mc.world;
        if (w == null || mc.player == null) {
            if (!RUNS.isEmpty() || joinTick >= 0) clear();
            return;
        }
        clientTick++;
        if (joinTick < 0) joinTick = clientTick;

        Iterator<Run> it = RUNS.values().iterator();
        while (it.hasNext()) {
            Run r = it.next();
            r.ticks++;
            if (r.adv >= 0) r.adv++;
            boolean gone = (r.endAt >= 0 && r.ticks - r.endAt > 26)
                    || (r.adv > CultTimeline.TOTAL + 120)
                    || r.ticks > 20 * 60 * 40;
            if (gone) it.remove();
        }

        // กล้อง cutscene: บังคับมุมมองบุคคลที่สาม (ให้เห็นตัวละครนั่งอยู่) แล้วคืนค่าเดิมตอนจบ
        Run me = local();
        boolean wantThird = me != null && AscensionConfig.get().cinematic && cameraWeight(1.0f) > 0.01f;
        if (wantThird) {
            if (savedPerspective == null) savedPerspective = mc.options.getPerspective();
            if (mc.options.getPerspective() != Perspective.THIRD_PERSON_BACK) mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
        } else {
            restorePerspective();
        }
    }

    private static void restorePerspective() {
        if (savedPerspective == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.options != null) mc.options.setPerspective(savedPerspective);
        savedPerspective = null;
    }

    /** ล็อกการหมุนมุมมองด้วยเมาส์ระหว่างนั่งสมาธิ (กล้องสคริปต์ดูตัวละครด้านหน้าเสมอ) */
    public static boolean lookLocked() {
        return isLocalActive() && AscensionConfig.get().cinematic;
    }
}
