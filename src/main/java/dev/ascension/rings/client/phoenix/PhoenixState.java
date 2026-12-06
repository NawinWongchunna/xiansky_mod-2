package dev.ascension.rings.client.phoenix;

import dev.ascension.rings.AscensionConfig;
import dev.ascension.rings.PhoenixTimeline;
import dev.ascension.rings.client.Aim;
import dev.ascension.rings.client.cult.CultState;
import dev.ascension.rings.client.nine.NineStepState;
import dev.ascension.rings.network.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * สถานะฝั่ง client ของกระบี่เทพสงคราม (เล่มแรก = นรกเพลิงวิหค) — server ส่ง "เฟส + tick ที่ผ่านไป" มา
 * ท่า/ภาพทั้งหมดคำนวณจากเวลาของเฟส (ดู PhoenixScene) ที่นี่เก็บแค่เฟส เวลาเริ่ม และตัวช่วยปุ่ม K / คลิกขวา
 * โหมดกระบี่ในมือ (HELD): เก็บกระบี่แล้วกระบี่ยังอยู่กับตัว — ปุ่มแถว Z X C … เลือกสกิล, คลิกซ้ายร่าย, G ชัก/เก็บ, K เรียกลงหลุม
 * กระบี่เล่มอื่นในอนาคต: ทำ State ของตัวเองแบบนี้ แล้วเลือกตาม sword id ใน {@link #onState}
 */
public final class PhoenixState {
    public static final class Run {
        public final UUID owner;
        public final int sword;
        public int phase, param;
        public Vec3d site = Vec3d.ZERO, plant = Vec3d.ZERO;
        public float cdx, cdz;
        public long seed;
        /** tick ของ client ที่เฟสนี้เริ่ม (t = 0) */
        public int phaseStart;

        Run(UUID owner, int sword) {
            this.owner = owner;
            this.sword = sword;
        }

        /** tick (รวมเศษเฟรม) ที่ผ่านไปในเฟสปัจจุบัน */
        public double t(float td) {
            return Math.max(0.0, clientTick - phaseStart + td);
        }
    }

    public static final Map<UUID, Run> RUNS = new LinkedHashMap<>();
    public static int clientTick = 0;
    private static ClientWorld lastWorld = null;
    private static int lastRetrieveSend = -100;
    /** สกิลในมือที่เลือกอยู่ (0..SKILLS-1) และ tick ที่เลือกล่าสุด (ให้ HUD ไฮไลต์) */
    public static int selected = 0;
    public static int selAt = -100;
    /** tick ของ client ที่คูลดาวน์สกิลในมือจะหมด (ประมาณจาก config — ใช้โชว์แถบเท่านั้น server เป็นตัวตัดสิน) */
    public static int skillCdEnd = -1;
    public static int skillCdLen = 100;
    private static int lastCastSend = -100;

    private PhoenixState() {}

    public static void clear() {
        RUNS.clear();
        lastWorld = null;
        selected = 0;
        skillCdEnd = -1;
    }

    /** ผู้เล่นเองกำลังถือกระบี่ในมือ (รอใช้สกิล หรือกำลังร่าย) — ตอนนี้คลิกซ้ายเป็นของสกิล ห้าม vanilla ตี/ขุด */
    public static boolean heldActive() {
        Run r = local();
        return r != null && (r.phase == PhoenixTimeline.HELD || r.phase == PhoenixTimeline.STRIKE);
    }

    /** คลิกซ้ายใช้สกิลได้ตอนนี้ไหม (ถืออยู่ ไม่ได้ร่ายค้าง) */
    public static boolean canCast() {
        Run r = local();
        return r != null && r.phase == PhoenixTimeline.HELD;
    }

    public static boolean blocksAttack() {
        return heldActive();
    }

    public static Run local() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player == null ? null : RUNS.get(mc.player.getUuid());
    }

    /**
     * แรงกล้องสั่น (หน่วย: ตัวคูณ ~0..1.5) ณ ตำแหน่งกล้อง cam — มาจากพื้นสั่นตอนขุดหลุม/ชักกระบี่/ดิ่งปัก ลดตามระยะ (ไกลเกิน 40 บล็อกไม่สั่น)
     * ปรับด้วย config phoenixCameraShake
     */
    public static double shake(Vec3d cam, float td) {
        if (RUNS.isEmpty()) return 0.0;
        double k = AscensionConfig.get().phoenixCameraShake;
        if (k <= 0.0) return 0.0;
        double best = 0.0;
        for (Run r : RUNS.values()) {
            if (r.phase != PhoenixTimeline.RISE && r.phase != PhoenixTimeline.LAUNCH && r.phase != PhoenixTimeline.PLANTED) continue;
            double s = PhoenixTimeline.shake(r.phase, r.t(td));
            if (s <= 0.002) continue;
            Vec3d at = r.phase == PhoenixTimeline.PLANTED ? r.plant : r.site;
            double d = cam.distanceTo(at);
            double fall = Math.max(0.0, 1.0 - d / 40.0);
            best = Math.max(best, s * fall * fall);
        }
        return best * k;
    }

    // ------------------------------------------------------------------ รับจาก server

    public static void onState(UUID id, int sword, int phase, int elapsed, Vec3d site, Vec3d plant, float cdx, float cdz, int param) {
        if (sword != PhoenixTimeline.SWORD_PHOENIX) return;
        Run r = RUNS.get(id);
        if (r == null || r.sword != sword) {
            r = new Run(id, sword);
            RUNS.put(id, r);
        }
        r.phase = phase;
        r.param = param;
        r.site = site;
        r.plant = plant;
        r.cdx = cdx;
        r.cdz = cdz;
        r.seed = ((long) Math.floor(site.x) * 73856093L) ^ ((long) Math.floor(site.z) * 19349663L) ^ ((long) Math.floor(site.y) * 83492791L);
        r.phaseStart = clientTick - Math.max(0, elapsed);
        MinecraftClient mc = MinecraftClient.getInstance();
        if (phase == PhoenixTimeline.STRIKE && mc.player != null && id.equals(mc.player.getUuid())) {
            skillCdLen = Math.max(1, AscensionConfig.get().phoenixStrikeCooldownTicks);
            skillCdEnd = r.phaseStart + skillCdLen;
        }
    }

    /** คูลดาวน์สกิลในมือที่เหลือ 0..1 (1 = เพิ่งร่าย) */
    public static float cooldownFrac(float td) {
        if (skillCdEnd < 0) return 0f;
        float left = skillCdEnd - (clientTick + td);
        return left <= 0f ? 0f : Math.min(1f, left / skillCdLen);
    }

    public static void onEnd(UUID id, int sword) {
        Run r = RUNS.get(id);
        if (r != null && r.sword == sword) RUNS.remove(id);
    }

    // ------------------------------------------------------------------ tick

    public static void tick(MinecraftClient mc) {
        clientTick++;
        if (mc.world != lastWorld) {
            // เปลี่ยนโลก/มิติ: กระบี่ของโลกเก่าไม่ต้องวาด
            if (lastWorld != null) RUNS.clear();
            lastWorld = mc.world;
        }
    }

    // ------------------------------------------------------------------ ส่งไป server

    /** ปุ่ม K ตอนไม่ได้อยู่ในโหมดกระบี่ไร้กังวล (L): ครั้งแรก = เรียกกระบี่ ครั้งที่สองตอนกระบี่รออยู่ = พุ่งฟ้าไปปักตรงจุดเล็ง */
    public static void press(MinecraftClient mc, int sword) {
        if (mc.player == null || mc.currentScreen != null) return;
        if (CultState.isLocalActive() || NineStepState.isLocalActive()) return;
        Run r = local();
        // กระบี่กำลังแสดงท่า (ไม่ใช่ช่วงรอในหลุม / ถืออยู่ในมือ) = ไม่ต้องส่ง
        if (r != null && r.phase != PhoenixTimeline.READY && r.phase != PhoenixTimeline.HELD) return;
        Vec3d aim = Aim.compute(mc, 1.0f);
        PacketByteBuf out = PacketByteBufs.create();
        out.writeByte(sword);
        out.writeBoolean(aim != null);
        if (aim != null) {
            out.writeDouble(aim.x);
            out.writeDouble(aim.y);
            out.writeDouble(aim.z);
        }
        ClientPlayNetworking.send(Net.WS_PRESS, out);
    }

    /** ปุ่ม G: ชักกระบี่เข้ามือ / เก็บเข้าตัว */
    public static void toggle(MinecraftClient mc) {
        if (mc.player == null || mc.currentScreen != null) return;
        if (CultState.isLocalActive()) return;
        Run r = local();
        // กระบี่อยู่ในหลุม/กำลังพุ่ง/ปักพื้น = ยังไม่ใช่โหมดในมือ ให้เก็บด้วยคลิกขวาก่อน
        if (r != null && r.phase != PhoenixTimeline.HELD) return;
        PacketByteBuf out = PacketByteBufs.create();
        out.writeByte(PhoenixTimeline.SWORD_PHOENIX);
        ClientPlayNetworking.send(Net.WS_TOGGLE, out);
    }

    /** ปุ่มแถว Z X C … ตอนถือกระบี่ในมือ = เลือกสกิลช่องนั้น (ช่องที่ยังไม่มีสกิลไม่ทำอะไร) */
    public static void select(MinecraftClient mc, int slot) {
        if (mc.player == null || mc.currentScreen != null || !heldActive()) return;
        if (slot < 0 || slot >= PhoenixTimeline.SKILLS) return;
        selected = slot;
        selAt = clientTick;
    }

    /** ดักคลิกซ้ายก่อน vanilla (START tick): ตอนถือกระบี่ในมือ ทุกคลิก = ร่ายสกิลที่เลือก */
    public static void pollAttack(MinecraftClient mc) {
        if (mc.player == null || !blocksAttack()) return;
        net.minecraft.client.option.KeyBinding atk = mc.options.attackKey;
        int n = 0;
        while (atk.wasPressed()) n++;
        if (n > 0 && mc.currentScreen == null && mc.mouse.isCursorLocked()) cast(mc, selected);
    }

    private static void cast(MinecraftClient mc, int skill) {
        if (!canCast() || CultState.isLocalActive()) return;
        if (clientTick - lastCastSend < 4) return;
        lastCastSend = clientTick;
        Vec3d aim = Aim.compute(mc, 1.0f);
        PacketByteBuf out = PacketByteBufs.create();
        out.writeByte(PhoenixTimeline.SWORD_PHOENIX);
        out.writeByte(skill);
        out.writeBoolean(aim != null);
        if (aim != null) {
            out.writeDouble(aim.x);
            out.writeDouble(aim.y);
            out.writeDouble(aim.z);
        }
        ClientPlayNetworking.send(Net.WS_CAST, out);
    }

    /**
     * คลิกขวา (ใช้ใน MinecraftClientMixin#doItemUse): ถ้ากระบี่ของเราลอยค้างในหลุม/ปักอยู่ และกำลังเล็งไปที่ตัวกระบี่ = เก็บกระบี่
     * คืน true = กลืนการคลิก (ไม่ให้ vanilla วางบล็อก/ใช้ของ)
     */
    public static boolean tryRetrieve(MinecraftClient mc) {
        if (mc.player == null || mc.world == null || mc.currentScreen != null) return false;
        Run r = local();
        if (r == null || (r.phase != PhoenixTimeline.READY && r.phase != PhoenixTimeline.PLANTED)) return false;
        Vec3d base = r.phase == PhoenixTimeline.PLANTED ? r.plant : r.site;
        // แกนตัวกระบี่ (ตั้งตรง) จากปลายใบถึงปลายหัวนก
        Vec3d lo, hi;
        if (r.phase == PhoenixTimeline.PLANTED) {
            lo = new Vec3d(r.plant.x, r.plant.y - PhoenixTimeline.SINK, r.plant.z);
            hi = new Vec3d(r.plant.x, r.plant.y + PhoenixTimeline.BLADE_LEN - PhoenixTimeline.SINK + 1.9, r.plant.z);
        } else {
            lo = new Vec3d(r.site.x, r.site.y + PhoenixTimeline.READY_H - PhoenixTimeline.BLADE_LEN, r.site.z);
            hi = new Vec3d(r.site.x, r.site.y + PhoenixTimeline.READY_H + 1.9, r.site.z);
        }
        Vec3d eye = mc.player.getCameraPosVec(1.0f);
        Vec3d dir = mc.player.getRotationVec(1.0f);
        if (eye.distanceTo(base) > 48.0) return false;
        // ต้องเล็งใกล้ตัวกระบี่ (ปีกกางกว้างราว 2.5 บล็อก) ไม่งั้นคลิกขวาปกติของผู้เล่นรอบกระบี่จะโดนกลืน
        if (rayToSegment(eye, dir, lo, hi, 80.0) > 2.7) return false;
        if (clientTick - lastRetrieveSend >= 8) {
            lastRetrieveSend = clientTick;
            PacketByteBuf out = PacketByteBufs.create();
            out.writeByte(r.sword);
            ClientPlayNetworking.send(Net.WS_RETRIEVE, out);
        }
        return true;
    }

    /** ระยะใกล้สุดระหว่างรังสี (o + d·s, 0 ≤ s ≤ maxS, d หน่วย) กับเส้นตรง a-b */
    static double rayToSegment(Vec3d o, Vec3d d, Vec3d a, Vec3d b, double maxS) {
        Vec3d v = b.subtract(a), w0 = o.subtract(a);
        double B = d.dotProduct(v), C = v.dotProduct(v), D = d.dotProduct(w0), E = v.dotProduct(w0);
        double den = C - B * B;
        double t = den < 1.0e-9 ? 0.0 : (E - B * D) / den;
        t = MathHelper.clamp(t, 0.0, 1.0);
        double s = B * t - D;
        if (s < 0.0 || s > maxS) {
            s = MathHelper.clamp(s, 0.0, maxS);
            t = MathHelper.clamp((E + B * s) / C, 0.0, 1.0);
        }
        Vec3d p = o.add(d.multiply(s)), q = a.add(v.multiply(t));
        return p.distanceTo(q);
    }
}
