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
 * สถานะฝั่ง client ของระบบบำเพ็ญเพียร: ขั้นของตัวเอง (ล็อก/ปลดล็อกพลังอื่น) + คัทซีนนั่งสมาธิบรรลุหยวนอิงของทุกคนที่อยู่ใกล้
 * ภาพทั้งหมดคำนวณจากเวลา (tick + partial tick) ของ run จึงตรงกับฝั่ง server และเลื่อนเฟรมได้เนียน
 */
public final class CultState {
    public static final class Run {
        public final UUID uuid;
        public final Vec3d pos;
        public final float yaw;
        public int ticks = 0;
        /** tick ที่ได้รับ CU_END / -1 = ยังไม่จบ */
        public int endAt = -1;
        public boolean success = false;
        /** ข้อมูลที่ renderer คำนวณครั้งเดียวต่อ run (ต้นไม้ออร่า/เสาแสง/เมฆ) */
        public Object fx;

        Run(UUID uuid, Vec3d pos, float yaw) {
            this.uuid = uuid;
            this.pos = pos;
            this.yaw = yaw;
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

    public static void start(UUID id, Vec3d pos, float yaw) {
        RUNS.put(id, new Run(id, pos, yaw));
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

    /** ความเข้มของฉากโดยรวมของ run นี้ (0..1) — จางตอนท้ายตามไทม์ไลน์ และจางเร็วถ้าถูกข้าม/ยกเลิก */
    public static float presence(Run r, float td) {
        float t = r.ticks + td;
        double p = CultTimeline.presence(t);
        if (r.endAt >= 0) p *= 1.0 - CultTimeline.smooth((t - r.endAt) / 24.0);
        return (float) p;
    }

    /** น้ำหนักกล้อง cutscene (0 = กล้องปกติ, 1 = กล้องสคริปต์เต็ม) ของผู้เล่นเอง */
    public static float cameraWeight(float td) {
        if (!AscensionConfig.get().cinematic) return 0f;
        Run r = local();
        if (r == null) return 0f;
        float t = r.ticks + td;
        double in = CultTimeline.smooth(t / 16.0);
        double out = 1.0 - CultTimeline.smooth((t - (CultTimeline.TOTAL - 30)) / 30.0);
        if (r.endAt >= 0) out = Math.min(out, 1.0 - CultTimeline.smooth((t - r.endAt) / 14.0));
        return (float) Math.max(0.0, in * out);
    }

    /** ท่านั่งขัดสมาธิ 0..1 ของผู้เล่นคนนี้ */
    public static float seated(UUID id, float td) {
        Run r = RUNS.get(id);
        if (r == null) return 0f;
        float t = r.ticks + td;
        double in = CultTimeline.smooth(t / 14.0);
        double out = 1.0 - CultTimeline.smooth((t - (CultTimeline.TOTAL - 14)) / 14.0);
        if (r.endAt >= 0) out = Math.min(out, 1.0 - CultTimeline.smooth((t - r.endAt) / 10.0));
        return (float) Math.max(0.0, in * out);
    }

    /** FOV ที่เพิ่ม (องศา): กระแทกตอนทารกวิญญาณลืมตา แล้วกว้างขึ้นตอนออร่าพุ่งฟ้า */
    public static float fovBoost(float td) {
        Run r = local();
        if (r == null) return 0f;
        float w = cameraWeight(td);
        if (w <= 0f) return 0f;
        float t = r.ticks + td;
        double punch = 0.0;
        if (t >= CultTimeline.AWAKEN && t < CultTimeline.AWAKEN + 22) {
            double k = (t - CultTimeline.AWAKEN) / 22.0;
            punch = 9.0 * (1.0 - k) * (1.0 - k);
        }
        double wide = 16.0 * CultTimeline.between(t, CultTimeline.ASCEND, CultTimeline.ASCEND + 60)
                * (1.0 - 0.45 * CultTimeline.between(t, CultTimeline.TREE_FULL, CultTimeline.FADE));
        return (float) ((punch + wide) * w);
    }

    /** ความมืด/สีฟ้าพายุ 0..1 ที่จุดกล้อง (ใช้กับสีท้องฟ้า/เมฆ) — ของ run ที่ใกล้ที่สุด จางตามระยะ */
    public static float skyIntensity(float td) {
        if (RUNS.isEmpty()) return 0f;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return 0f;
        Vec3d me = mc.player.getPos();
        double best = 0.0;
        for (Run r : RUNS.values()) {
            float t = r.ticks + td;
            double k = 0.50 * CultTimeline.between(t, 70, CultTimeline.AWAKEN)
                    + 0.50 * CultTimeline.between(t, CultTimeline.ASCEND, CultTimeline.ASCEND + 70);
            k *= presence(r, td);
            double d = me.distanceTo(r.pos);
            k *= 1.0 - CultTimeline.smooth((d - 140.0) / 220.0);
            best = Math.max(best, k);
        }
        return (float) best;
    }

    /** แฟลชขาว (0..1) ตอนลืมตาและตอนฟ้าคำราม — เฉพาะ run ใกล้ตัว */
    public static float flash(float td) {
        if (RUNS.isEmpty()) return 0f;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return 0f;
        Vec3d me = mc.player.getPos();
        double best = 0.0;
        for (Run r : RUNS.values()) {
            float t = r.ticks + td;
            double f = 0.0;
            f = Math.max(f, pulse(t, CultTimeline.AWAKEN, 0.90, 26));
            f = Math.max(f, pulse(t, CultTimeline.ASCEND, 0.55, 14));
            f = Math.max(f, pulse(t, CultTimeline.ASCEND + 78, 0.30, 10));
            f = Math.max(f, pulse(t, CultTimeline.TREE_FULL, 0.34, 12));
            double d = me.distanceTo(r.pos);
            f *= 1.0 - CultTimeline.smooth((d - 30.0) / 70.0);
            best = Math.max(best, f);
        }
        return (float) best;
    }

    private static double pulse(float t, double at, double peak, double len) {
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
            boolean gone = (r.endAt >= 0 && r.ticks - r.endAt > 26) || r.ticks > CultTimeline.TOTAL + 120;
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
