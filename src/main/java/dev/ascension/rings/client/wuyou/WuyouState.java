package dev.ascension.rings.client.wuyou;

import dev.ascension.rings.AscensionConfig;
import dev.ascension.rings.ModSounds;
import dev.ascension.rings.WuyouTimeline;
import dev.ascension.rings.client.vfx.WuyouFx;
import dev.ascension.rings.client.yinyang.YinYangState;
import dev.ascension.rings.network.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * สถานะฝั่ง client ของวิชาคุมกระบี่ (Z X C V B N) — เก็บสถานะ/เวลา/อนุภาค/การบังคับบินของ Z
 * ตำแหน่งกระบี่ทุกเล่มคำนวณจากเวลาของ run + WuyouFx (เหมือนกันทุก client)
 */
public final class WuyouState {
    public static final Vec3d UP = new Vec3d(0, 1, 0);

    public static final class Strike {
        public int at;
        public Vec3d pos;
        public int base;
    }

    public static final class Drop {
        public double x, z, y0, y1, yaw, tx, tz;
        /** เวลาเริ่มตก (tick แบบมีเศษ: ทยอยปล่อยต่อเนื่องภายใน tick เดียว) และเวลาที่ใช้ตก */
        public double t0, fall;
    }

    public static final class Run {
        public UUID uuid;
        public int kind;
        public int ticks = 0;
        public int endAt = -1;
        public Vec3d start = Vec3d.ZERO, dir = new Vec3d(0, 0, 1), aim = Vec3d.ZERO;
        public int entityId = -1;
        // Z
        public final Vec3d[] hist = new Vec3d[32];
        public Vec3d lastPos, vel = Vec3d.ZERO;
        /** ทิศหน้ากระบี่ (แนวราบ) + มุมเงย แบบเนียน ใช้วาดกระบี่ใต้เท้า */
        public Vec3d face = new Vec3d(0, 0, 1), prevFace = new Vec3d(0, 0, 1);
        public double pitch, prevPitch;
        public boolean boosting;
        public float fovS;
        // X
        public int launchAt = -1;
        public Vec3d launchAim;
        public final List<Strike> strikes = new ArrayList<>();
        // C
        public Vec3d tgt, tgtAim;
        public final Vec3d[] tgtHist = new Vec3d[64];
        public final List<Drop> drops = new ArrayList<>();
        public int releasedAt = -1;
        // V
        public Vec3d hitPos;
        public final int[] hitAt = {-100, -100, -100, -100};
        // B
        public int stormAt = -1;
        // M: ข้อมูลเลย์เอาต์ทะเลกระบี่ที่ renderer คำนวณครั้งเดียวต่อ run
        public Object fx;
    }

    public static final Map<UUID, Run> RUNS = new LinkedHashMap<>();
    public static final Set<UUID> MODE = new HashSet<>();
    private static final Random RNG = new Random();

    /** นับ tick ฝั่ง client (ไว้คำนวณคูลดาวน์บน HUD) */
    public static int clientTick = 0;
    public static final int[] CD_END = new int[WuyouTimeline.SKILLS];
    public static final int[] CD_TOTAL = new int[WuyouTimeline.SKILLS];
    /** ชื่อสกิลที่เพิ่งเริ่ม (โชว์กลางจอ) */
    public static int titleKind = -1, titleAt = -100;

    private WuyouState() {}

    // ------------------------------------------------------------------ รับแพ็กเก็ต

    /** ฉากเรียก/เก็บกระบี่ผ่านรอยแหวกมิติบนฟ้า (เฉพาะฝั่ง client) */
    public static final class Summon {
        public UUID id;
        public boolean on;
        public int ticks = 0;
        /** ศูนย์กลางรอยแหวกบนฟ้า (ไกลจากตัว ตามทิศที่มอง) + แกนความกว้างแนวนอน */
        public Vec3d rift = Vec3d.ZERO, right = new Vec3d(1, 0, 0);
    }

    public static final Map<UUID, Summon> SUMMONS = new LinkedHashMap<>();

    /** ท่ากระบี่ของแต่ละคน: cur = ท่าปัจจุบัน, prev = ท่าก่อนหน้า (ไว้ทำอนิเมชันเปลี่ยนท่า), at = clientTick ตอนเปลี่ยน */
    public static final class Stance {
        public int cur = WuyouTimeline.ST_HAND, prev = WuyouTimeline.ST_HAND;
        public double at = -1000;
    }

    public static final Map<UUID, Stance> STANCES = new LinkedHashMap<>();

    public static Stance stanceOf(UUID id) {
        return STANCES.computeIfAbsent(id, k -> new Stance());
    }

    /** เปลี่ยนท่าฝั่ง client + เสียง; send = ส่งให้ server (เมื่อเป็นการกดของผู้เล่นเอง) */
    public static void setStance(UUID id, int st, boolean send) {
        if (st < 0 || st >= WuyouTimeline.STANCES) return;
        Stance s = stanceOf(id);
        if (s.cur == st) return;
        s.prev = s.cur;
        s.cur = st;
        s.at = clientTick;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world != null) {
            PlayerEntity p = mc.world.getPlayerByUuid(id);
            if (p != null) {
                float pitch = st == WuyouTimeline.ST_HAND ? 0.9f : (st == WuyouTimeline.ST_AIM ? 1.15f : 1.0f);
                mc.world.playSound(p.getX(), p.getY() + 1.2, p.getZ(), ModSounds.SW_STANCE, SoundCategory.PLAYERS, 1.4f, pitch, false);
            }
        }
        if (send && mc.player != null && mc.player.getUuid().equals(id)) {
            PacketByteBuf b = PacketByteBufs.create();
            b.writeByte(st);
            ClientPlayNetworking.send(Net.SW_STANCE, b);
        }
    }

    /** ปุ่ม H: สลับท่า ถือมือ → หลังหลายเล่ม → หลังเล็งหน้า (dir = -1 ย้อนกลับ) */
    public static void cycleStance(MinecraftClient mc, int dir) {
        if (mc.player == null || !localMode()) return;
        UUID id = mc.player.getUuid();
        if (SUMMONS.containsKey(id)) return;
        Run r = RUNS.get(id);
        if (r != null && r.endAt < 0) return;
        Stance s = stanceOf(id);
        if (clientTick - s.at < 8) return;
        setStance(id, (s.cur + dir + WuyouTimeline.STANCES) % WuyouTimeline.STANCES, true);
    }

    public static void onMode(UUID id, boolean on, boolean fx) {
        if (on) {
            MODE.add(id);
            STANCES.put(id, new Stance());
        } else {
            MODE.remove(id);
            RUNS.remove(id);
            STANCES.remove(id);
        }
        SUMMONS.remove(id);
        if (!fx) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return;
        PlayerEntity p = mc.world.getPlayerByUuid(id);
        if (p == null) return;
        Summon s = new Summon();
        s.id = id;
        s.on = on;
        // รอยแหวกอยู่ไกลข้างหน้าตามทิศที่ผู้เล่นมอง และสูงขึ้นไป เพื่อให้เห็นว่ากระบี่มาจากไหน (ไม่ใช่เหนือหัว)
        double yaw = Math.toRadians(p.getYaw());
        Vec3d fwd = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3d side = new Vec3d(-fwd.z, 0, fwd.x);
        s.right = side;
        s.rift = p.getPos().add(0, 1.6, 0).add(fwd.multiply(WuyouTimeline.SUMMON_DIST))
                .add(0, WuyouTimeline.SUMMON_HEIGHT, 0).add(side.multiply(9.0));
        SUMMONS.put(id, s);
        mc.world.playSound(s.rift.x, s.rift.y, s.rift.z, ModSounds.SW_RIFT, SoundCategory.PLAYERS, on ? 14f : 10f, on ? 1f : 1.12f, false);
    }

    public static void onStart(UUID id, int kind, Vec3d start, Vec3d dir, Vec3d aim, int entityId) {
        Run r = new Run();
        r.uuid = id;
        r.kind = kind;
        r.start = start;
        r.dir = dir;
        r.aim = aim;
        r.entityId = entityId;
        r.tgt = aim;
        r.tgtAim = aim;
        r.hitPos = aim;
        RUNS.put(id, r);
        SUMMONS.remove(id);
        MODE.add(id);
        if (stanceOf(id).cur == WuyouTimeline.ST_HAND) setStance(id, WuyouTimeline.ST_BACK, false);
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null && mc.player.getUuid().equals(id)) {
            titleKind = kind;
            titleAt = clientTick;
        }
    }

    public static void onEvent(UUID id, int kind, int ev, Vec3d v, int extra) {
        Run r = RUNS.get(id);
        if (r == null || r.kind != kind) return;
        switch (ev) {
            case WuyouTimeline.EV_LAUNCH -> {
                r.launchAt = r.ticks;
                r.launchAim = v;
            }
            case WuyouTimeline.EV_STRIKE -> {
                Strike s = new Strike();
                s.at = r.ticks;
                s.pos = v;
                s.base = extra;
                r.strikes.add(s);
            }
            case WuyouTimeline.EV_RAIN_AIM -> r.tgtAim = v;
            case WuyouTimeline.EV_RELEASE -> {
                if (r.releasedAt < 0) r.releasedAt = r.ticks;
            }
            case WuyouTimeline.EV_STORM -> {
                if (r.stormAt < 0) r.stormAt = r.ticks;
            }
            case WuyouTimeline.EV_HIT -> {
                r.hitPos = v;
                if (extra >= 0 && extra < r.hitAt.length) r.hitAt[extra] = r.ticks;
            }
            default -> { }
        }
    }

    public static void onEnd(UUID id, int kind) {
        Run r = RUNS.get(id);
        if (r != null && r.kind == kind && r.endAt < 0) r.endAt = r.ticks;
    }

    public static void onCooldown(int skill, int ticks) {
        if (skill < 0 || skill >= WuyouTimeline.SKILLS) return;
        CD_END[skill] = clientTick + ticks;
        CD_TOTAL[skill] = ticks;
    }

    public static void clear() {
        RUNS.clear();
        MODE.clear();
        SUMMONS.clear();
        STANCES.clear();
        java.util.Arrays.fill(CD_END, 0);
    }

    // ------------------------------------------------------------------ ตัวช่วย

    public static Run local() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player == null ? null : RUNS.get(mc.player.getUuid());
    }

    public static boolean localMode() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player != null && MODE.contains(mc.player.getUuid());
    }

    /** 0..1 คูลดาวน์ที่เหลือ */
    public static float cooldownFrac(int skill, float td) {
        int total = CD_TOTAL[skill];
        if (total <= 0) return 0f;
        float left = CD_END[skill] - (clientTick + td);
        return MathHelper.clamp(left / total, 0f, 1f);
    }

    public static boolean isActiveKind(int kind) {
        Run r = local();
        return r != null && r.kind == kind && r.endAt < 0;
    }

    private static void spark(ClientWorld w, ParticleEffect type, Vec3d p, double vx, double vy, double vz) {
        w.addParticle(type, p.x, p.y, p.z, vx, vy, vz);
    }

    private static double rnd() {
        return RNG.nextDouble() - 0.5;
    }

    private static Vec3d bez(Vec3d a, Vec3d c, Vec3d b, double e) {
        double u = 1 - e;
        return a.multiply(u * u).add(c.multiply(2 * u * e)).add(b.multiply(e * e));
    }

    // ------------------------------------------------------------------ เส้นทางกระบี่ล็อกเป้า (V) — ใช้ร่วมกับ renderer

    /**
     * ตำแหน่งกระบี่ ณ เวลา t : ฟันเข้าเป้าด้วยเส้นโค้ง -> วนฟัน 3 รอบ (กลีบกุหลาบผ่านเป้าทุกรอบ) -> บินกลับมือผู้ร่าย
     */
    public static Vec3d heartPath(double t, Vec3d hand0, Vec3d tgt, Vec3d handNow) {
        final int OUT = WuyouTimeline.HEART_OUT, LOOP = WuyouTimeline.HEART_LOOP, LOOPS = WuyouTimeline.HEART_LOOPS, RET = WuyouTimeline.HEART_RETURN;
        Vec3d d0 = tgt.subtract(hand0);
        double dist = d0.length();
        Vec3d side = UP.crossProduct(d0);
        side = side.lengthSquared() < 1.0e-6 ? new Vec3d(1, 0, 0) : side.normalize();
        if (t <= 0) return hand0;
        if (t < OUT) {
            double u = t / OUT;
            double e = 1.0 - Math.pow(1.0 - u, 2.2);
            Vec3d ctrl = hand0.add(d0.multiply(0.5)).add(side.multiply(dist * 0.28)).add(0, dist * 0.18 + 2.0, 0);
            return bez(hand0, ctrl, tgt, e);
        }
        double tt = t - OUT;
        if (tt < LOOPS * LOOP) {
            int k = (int) (tt / LOOP);
            double u = tt / LOOP - k;
            double R = MathHelper.clamp(6.0 + dist * 0.04, 6.0, 11.0);
            double th = k * 2.2 + 0.7;
            double el = k == 0 ? 0.55 : (k == 1 ? -0.15 : 0.9);
            Vec3d D = new Vec3d(Math.cos(th) * Math.cos(el), Math.sin(el), Math.sin(th) * Math.cos(el));
            Vec3d T = new Vec3d(-Math.sin(th), 0, Math.cos(th));
            return tgt.add(D.multiply(R * Math.sin(Math.PI * u))).add(T.multiply(R * 0.45 * Math.sin(2 * Math.PI * u)));
        }
        double u = (tt - LOOPS * LOOP) / RET;
        if (u >= 1) return handNow;
        double e = WuyouTimeline.smoother(u);
        Vec3d ctrl = tgt.add(handNow.subtract(tgt).multiply(0.5)).add(0, dist * 0.15 + 3.0, 0).add(side.multiply(dist * 0.2));
        return bez(tgt, ctrl, handNow, e);
    }

    /** กระบี่ฝน C: ตำแหน่งกระบี่เล่มเดียวที่พุ่งขึ้นฟ้า (hand0 -> เหนือเมฆ) */
    public static Vec3d rainHeroPath(double t, Vec3d hand0, Vec3d cloud) {
        final int T = WuyouTimeline.RAIN_THROW;
        Vec3d top = cloud.add(0, 3.0, 0);
        if (t <= 0) return hand0;
        if (t <= T) {
            double e = Math.pow(t / T, 1.5);
            Vec3d ctrl = hand0.add(0, 34.0, 0).add(top.subtract(hand0).multiply(0.15));
            return bez(hand0, ctrl, top, e);
        }
        return top.add(0, (t - T) * 1.6, 0);
    }

    /** ตัวเอง (ผู้ร่าย) มือขวา/ตำแหน่งปล่อยกระบี่ */
    public static Vec3d hand(PlayerEntity p, float td) {
        Vec3d f = p.getLerpedPos(td);
        double yaw = Math.toRadians(MathHelper.lerpAngleDegrees(td, p.prevYaw, p.getYaw()));
        Vec3d fwd = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3d right = new Vec3d(-fwd.z, 0, fwd.x);
        return f.add(0, 1.35, 0).add(right.multiply(0.55)).add(fwd.multiply(0.3));
    }

    // ------------------------------------------------------------------ เลือกเป้าหมาย (V)

    /** เลือกสิ่งมีชีวิตที่อยู่ใกล้แนวเล็กที่สุด (id หรือ -1) */
    public static int pickTarget(MinecraftClient mc, Vec3d aim, float td) {
        if (mc.player == null || mc.world == null) return -1;
        boolean hitPlayers = AscensionConfig.get().wuyouHitPlayers;
        Vec3d eye = mc.player.getCameraPosVec(td);
        Vec3d look = mc.player.getRotationVec(td);
        int best = -1;
        double bestScore = 1.0e9;
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof LivingEntity le) || e == mc.player || !le.isAlive() || e instanceof ArmorStandEntity) continue;
            if (e instanceof PlayerEntity && !hitPlayers) continue;
            Vec3d c = le.getPos().add(0, le.getHeight() * 0.5, 0);
            Vec3d d = c.subtract(eye);
            double along = d.dotProduct(look);
            if (along < 1.0 || along > 130.0) continue;
            double lateral = d.subtract(look.multiply(along)).length();
            double near = aim == null ? 1.0e9 : c.distanceTo(aim);
            double tol = 1.2 + le.getWidth();
            double score = Math.min(lateral / tol, 1.0e9);
            if (lateral <= tol * 2.5 + along * 0.03) {
                score += along * 0.002;
            } else if (near <= 6.0) {
                score = 5.0 + near;
            } else {
                continue;
            }
            if (score < bestScore) {
                bestScore = score;
                best = e.getId();
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ ส่งคำสั่งไป server

    public static void sendCast(int skill, int action, Vec3d aim, int entityId) {
        PacketByteBuf out = PacketByteBufs.create();
        out.writeByte(skill);
        out.writeByte(action);
        out.writeBoolean(aim != null);
        if (aim != null) {
            out.writeDouble(aim.x);
            out.writeDouble(aim.y);
            out.writeDouble(aim.z);
        }
        out.writeInt(entityId);
        ClientPlayNetworking.send(Net.SW_CAST, out);
    }

    // ------------------------------------------------------------------ เลือกสกิล (R / Z X C V B N) + ใช้สกิลด้วยคลิกซ้าย

    /** สกิลที่เลือกอยู่ (0..5) — คลิกซ้ายเพื่อใช้ */
    public static int selected = 0;
    public static int selAt = -100;

    /** ตอนอยู่ในโหมดกระบี่ คลิกซ้ายเป็นของสกิลเท่านั้น: vanilla ห้ามตี/ขุด/แกว่งมือ (ใช้ใน MinecraftClientMixin) */
    public static boolean blocksAttack() {
        return localMode() && !YinYangState.inRealm;
    }

    public static void select(MinecraftClient mc, int skill) {
        if (mc.player == null || mc.currentScreen != null) return;
        if (!localMode()) {
            mc.player.sendMessage(Text.translatable("message.ascension_rings.sw_need"), true);
            return;
        }
        selected = Math.floorMod(skill, WuyouTimeline.SKILLS);
        selAt = clientTick;
    }

    public static void cycle(MinecraftClient mc, int dir) {
        select(mc, selected + dir);
    }

    /**
     * ดักคลิกซ้ายก่อนที่ vanilla จะเห็น (START tick): ทุกการคลิก = ใช้สกิลที่เลือก 1 ครั้ง
     * (สกิลที่ต้องกดค้างอย่างฝนกระบี่ จะอ่านสถานะการกดค้างเองใน {@link #handleRainHold})
     */
    public static void pollAttack(MinecraftClient mc) {
        if (mc.player == null || !blocksAttack()) return;
        KeyBinding atk = mc.options.attackKey;
        int n = 0;
        while (atk.wasPressed()) n++;
        if (n > 0 && mc.currentScreen == null && mc.mouse.isCursorLocked()) press(mc, selected);
    }

    /** ใช้สกิลกระบี่ skill (0..5) */
    public static void press(MinecraftClient mc, int skill) {
        if (mc.player == null || mc.currentScreen != null) return;
        if (!localMode()) {
            mc.player.sendMessage(Text.translatable("message.ascension_rings.sw_need"), true);
            return;
        }
        if (YinYangState.inRealm) return;
        selected = skill;
        float td = 1.0f;
        Vec3d aim = YinYangState.computeAim(mc, td);
        int ent = skill == WuyouTimeline.HEART ? pickTarget(mc, aim, td) : -1;
        sendCast(skill, 0, aim, ent);
    }

    // ------------------------------------------------------------------ tick

    private static boolean rainSent = false;

    /** บิน Z: ควบคุมความเร็วฝั่ง client (เรียกที่ START_CLIENT_TICK ก่อนฟิสิกส์ของผู้เล่น) */
    public static void driveRide(MinecraftClient mc) {
        Run r = local();
        if (r == null || r.kind != WuyouTimeline.RIDE || r.endAt >= 0 || mc.player == null || mc.world == null) return;
        ClientPlayerEntity p = mc.player;
        AscensionConfig cfg = AscensionConfig.get();
        GameOptions o = mc.options;
        boolean ui = mc.currentScreen != null;
        if (p.getAbilities().allowFlying) p.getAbilities().flying = true;
        p.fallDistance = 0f;

        Vec3d look = p.getRotationVec(1.0f);
        Vec3d right = new Vec3d(-look.z, 0, look.x);
        right = right.lengthSquared() < 1.0e-6 ? new Vec3d(1, 0, 0) : right.normalize();
        boolean boost = !ui && o.sprintKey.isPressed();
        double speed = cfg.wuyouRideSpeed;
        double sp = boost ? cfg.wuyouRideBoost : speed;
        double f = (!ui && o.forwardKey.isPressed() ? 1 : 0) - (!ui && o.backKey.isPressed() ? 1 : 0);
        double s = (!ui && o.rightKey.isPressed() ? 1 : 0) - (!ui && o.leftKey.isPressed() ? 1 : 0);
        double v = (!ui && o.jumpKey.isPressed() ? 1 : 0) - (!ui && o.sneakKey.isPressed() ? 1 : 0);
        Vec3d target = look.multiply(f * sp).add(right.multiply(s * sp * 0.8)).add(0, v * speed * 0.7, 0);
        if (r.ticks < 10) target = target.add(0, 0.30, 0);
        Vec3d cur = p.getVelocity();
        double k = target.lengthSquared() < 1.0e-6 ? 0.10 : 0.20;
        p.setVelocity(cur.add(target.subtract(cur).multiply(k)));
        r.boosting = boost && f > 0;
    }

    /** FOV ที่เพิ่มตอนบินเร็ว (องศา) */
    public static float fovBoost(float td) {
        Run r = local();
        if (r == null || r.kind != WuyouTimeline.RIDE) return 0f;
        return r.fovS;
    }

    /** ท่าขี่กระบี่ 0..1 (ใช้กับท่าตัวละคร) */
    public static float ridePose(UUID id, float td) {
        Run r = RUNS.get(id);
        if (r == null || r.kind != WuyouTimeline.RIDE) return 0f;
        float in = (float) WuyouTimeline.smoother((r.ticks + td) / 8.0);
        float out = r.endAt < 0 ? 1f : 1f - (float) WuyouTimeline.clamp01((r.ticks + td - r.endAt) / 6.0);
        return in * out;
    }

    /** ยกแขนขวา 0..1 (ท่าซัดกระบี่ขึ้นฟ้า / ร่ายค่ายปากั้ว / ชูกระบี่ยักษ์) */
    public static float armRaise(UUID id, float td) {
        Run r = RUNS.get(id);
        if (r == null) return 0f;
        double t = r.ticks + td;
        double v = switch (r.kind) {
            case WuyouTimeline.RAIN -> WuyouTimeline.smoother(t / 6.0) * (1.0 - WuyouTimeline.smoother((t - WuyouTimeline.RAIN_THROW - 2) / 8.0));
            case WuyouTimeline.GIANT -> WuyouTimeline.smoother(t / 10.0) * (1.0 - WuyouTimeline.smoother((t - WuyouTimeline.giantSwingStart()) / WuyouTimeline.GIANT_SWING));
            case WuyouTimeline.BAGUA -> 0.9 * WuyouTimeline.smoother(t / 6.0) * (1.0 - WuyouTimeline.smoother((t - 26) / 8.0));
            case WuyouTimeline.DOMAIN -> WuyouTimeline.smoother(t / 12.0) * (1.0 - WuyouTimeline.smoother((t - WuyouTimeline.DOMAIN_CHARGE + 6) / 8.0));
            case WuyouTimeline.BLOOD -> WuyouTimeline.smoother(t / 12.0) * (1.0 - WuyouTimeline.smoother((t - WuyouTimeline.BLOOD_OPEN + 8) / 8.0));
            default -> 0.0;
        };
        return (float) v;
    }

    /** องศาเอนตัวไปข้างหน้า ตามความเร็วตอนขี่ */
    public static float rideLean(UUID id, float td) {
        Run r = RUNS.get(id);
        if (r == null || r.kind != WuyouTimeline.RIDE) return 0f;
        double sp = r.vel.horizontalLength();
        return (float) (MathHelper.clamp(sp * 6.0, 0.0, 22.0) * ridePose(id, td));
    }

    public static void tick(MinecraftClient mc) {
        ClientWorld w = mc.world;
        if (w == null || mc.player == null) {
            if (!RUNS.isEmpty() || !MODE.isEmpty() || !SUMMONS.isEmpty()) clear();
            return;
        }
        clientTick++;
        tickSummons(mc);
        handleRainHold(mc);
        if (RUNS.isEmpty()) return;
        AscensionConfig cfg = AscensionConfig.get();
        Iterator<Run> it = RUNS.values().iterator();
        while (it.hasNext()) {
            Run r = it.next();
            r.ticks++;
            PlayerEntity pl = w.getPlayerByUuid(r.uuid);
            boolean done = switch (r.kind) {
                case WuyouTimeline.RIDE -> {
                    tickRide(w, r, pl);
                    yield r.endAt >= 0 && r.ticks > r.endAt + 12;
                }
                case WuyouTimeline.ARRAY -> {
                    tickArray(w, r, pl);
                    yield r.endAt >= 0 && r.ticks > r.endAt + 24;
                }
                case WuyouTimeline.RAIN -> {
                    tickRain(w, r, pl, cfg);
                    yield r.endAt >= 0 && r.ticks > r.endAt + 44 && r.drops.isEmpty();
                }
                case WuyouTimeline.HEART -> {
                    tickHeart(w, r, pl);
                    yield r.ticks > WuyouTimeline.heartTotal() + 6 || (r.endAt >= 0 && r.ticks > r.endAt + 8);
                }
                case WuyouTimeline.BAGUA -> {
                    tickBagua(w, r);
                    yield r.endAt >= 0 && r.ticks > r.endAt + 4;
                }
                case WuyouTimeline.GIANT -> {
                    tickGiant(w, r);
                    yield r.endAt >= 0 || r.ticks > WuyouTimeline.giantEnd() + 4;
                }
                case WuyouTimeline.DOMAIN -> {
                    tickDomain(w, r, mc.player);
                    yield r.endAt >= 0 || r.ticks > WuyouTimeline.domainEnd() + 4;
                }
                case WuyouTimeline.BLOOD -> {
                    tickBlood(w, r, mc.player);
                    yield r.endAt >= 0 || r.ticks > WuyouTimeline.bloodEnd() + 4;
                }
                default -> true;
            };
            if (done) it.remove();
        }
    }

    private static void tickSummons(MinecraftClient mc) {
        if (SUMMONS.isEmpty()) return;
        Iterator<Summon> it = SUMMONS.values().iterator();
        while (it.hasNext()) {
            Summon s = it.next();
            s.ticks++;
            PlayerEntity p = mc.world == null ? null : mc.world.getPlayerByUuid(s.id);
            if (p != null) {
                if (s.on && s.ticks == WuyouTimeline.SUMMON_OUT + WuyouTimeline.SUMMON_FLY) {
                    // กระบี่ลงถึงมือ: เสียงกระบี่เข้ามือ + ประกายแตก
                    Vec3d h = hand(p, 1.0f);
                    mc.world.playSound(h.x, h.y, h.z, ModSounds.SW_SUMMON, SoundCategory.PLAYERS, 4f, 1f, false);
                    for (int k = 0; k < 26; k++) {
                        spark(mc.world, ParticleTypes.END_ROD, h.add(rnd() * 0.3, rnd() * 0.3, rnd() * 0.3),
                                rnd() * 0.25, 0.04 + RNG.nextDouble() * 0.2, rnd() * 0.25);
                    }
                } else if (!s.on && s.ticks == WuyouTimeline.DISMISS_OUT) {
                    Vec3d h = hand(p, 1.0f);
                    mc.world.playSound(h.x, h.y, h.z, ModSounds.SW_SUMMON, SoundCategory.PLAYERS, 3f, 0.75f, false);
                }
            }
            int total = s.on ? WuyouTimeline.SUMMON_TOTAL : WuyouTimeline.DISMISS_TOTAL;
            if (s.ticks > total) it.remove();
        }
    }

    /** กดคลิกซ้ายค้าง = ฝนกระบี่ต่อเนื่อง: ส่งจุดเล็งใหม่ทุก 4 tick, ปล่อยปุ่ม = หยุด */
    private static void handleRainHold(MinecraftClient mc) {
        Run r = local();
        boolean active = r != null && r.kind == WuyouTimeline.RAIN && r.endAt < 0 && r.releasedAt < 0;
        if (!active) {
            rainSent = false;
            return;
        }
        boolean down = mc.currentScreen == null && mc.options.attackKey.isPressed();
        if (down) {
            if (r.ticks % 4 == 0) {
                Vec3d aim = YinYangState.computeAim(mc, 1.0f);
                sendCast(WuyouTimeline.RAIN, 1, aim, -1);
            }
            rainSent = true;
        } else if (r.ticks > 1) {
            sendCast(WuyouTimeline.RAIN, 2, null, -1);
            r.releasedAt = r.ticks; // ตอบสนองทันที ไม่ต้องรอ server
            rainSent = false;
        }
    }

    // ---- Z

    private static void tickRide(ClientWorld w, Run r, PlayerEntity pl) {
        AscensionConfig cfg = AscensionConfig.get();
        if (pl != null) {
            Vec3d pos = pl.getPos();
            if (r.lastPos != null) r.vel = pos.subtract(r.lastPos);
            r.lastPos = pos;
            r.hist[r.ticks & 31] = pos;
            double sp = r.vel.length();
            // ทิศหัวกระบี่: ตามความเร็วแนวราบเมื่อเคลื่อนที่ ไม่งั้นตามทิศตัวละคร
            r.prevFace = r.face;
            r.prevPitch = r.pitch;
            double hs = r.vel.horizontalLength();
            Vec3d wantFace;
            double fk;
            if (hs > 0.08) {
                wantFace = new Vec3d(r.vel.x / hs, 0, r.vel.z / hs);
                fk = 0.25;
            } else {
                double yaw = Math.toRadians(pl.bodyYaw);
                wantFace = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
                fk = 0.10;
            }
            Vec3d nf = r.face.add(wantFace.subtract(r.face).multiply(fk));
            r.face = nf.lengthSquared() < 1.0e-6 ? wantFace : nf.normalize();
            double wantPitch = MathHelper.clamp(Math.atan2(r.vel.y, Math.max(hs, 0.15)), -0.6, 0.6);
            r.pitch += (wantPitch - r.pitch) * 0.2;
            float target = (float) MathHelper.clamp((sp - cfg.wuyouRideSpeed * 0.8) * 7.0, 0.0, 18.0);
            r.fovS += (target - r.fovS) * 0.15f;
            if (r.endAt >= 0) r.fovS *= 0.8f;
            if (r.endAt < 0) {
                int n = sp > cfg.wuyouRideSpeed * 1.6 ? 6 : 3;
                Vec3d back = r.vel.lengthSquared() > 1.0e-4 ? r.vel.normalize().multiply(-1) : UP;
                for (int k = 0; k < n; k++) {
                    // กระจายตามระยะที่เพิ่งบินผ่านใน tick นี้ (ไม่กองเป็นก้อนที่ปลาย tick)
                    Vec3d lag = r.vel.multiply(-RNG.nextDouble());
                    spark(w, k % 3 == 0 ? ParticleTypes.FIREWORK : ParticleTypes.END_ROD,
                            pos.add(lag).add(rnd() * 0.8 + back.x * 1.5, 0.05 + rnd() * 0.15, rnd() * 0.8 + back.z * 1.5),
                            back.x * 0.05, 0.005, back.z * 0.05);
                }
                if (r.ticks % 3 == 0) spark(w, ParticleTypes.CLOUD, pos.add(back.multiply(1.2)), rnd() * 0.02, 0.0, rnd() * 0.02);
            }
        }
    }

    // ---- X

    private static void tickArray(ClientWorld w, Run r, PlayerEntity pl) {
        if (pl == null) return;
        Vec3d c = pl.getPos().add(0, 1.1, 0);
        double t = r.ticks;
        if (r.ticks == WuyouTimeline.ARRAY_FORM) {
            for (int k = 0; k < 40; k++) {
                int i = RNG.nextInt(WuyouTimeline.SWORDS);
                spark(w, ParticleTypes.END_ROD, WuyouFx.ringPose(i, c, t, 1.0).mid(), rnd() * 0.1, rnd() * 0.1, rnd() * 0.1);
            }
        } else if (r.ticks > WuyouTimeline.ARRAY_FORM && r.launchAt < 0 && r.endAt < 0 && r.ticks % 2 == 0) {
            for (int k = 0; k < 3; k++) {
                int i = RNG.nextInt(WuyouTimeline.SWORDS);
                spark(w, k == 0 ? ParticleTypes.FIREWORK : ParticleTypes.END_ROD, WuyouFx.ringPose(i, c, t, 1.0).tip(), 0, 0.01, 0);
            }
        }
        if (r.launchAt >= 0) {
            int lt = r.ticks - r.launchAt;
            Vec3d q = r.launchAim;
            for (int k = 0; k < 5; k++) {
                if (lt == WuyouTimeline.ARRAY_FLIGHT + k * 4 && q != null) {
                    for (int n = 0; n < 24; n++) {
                        double a = RNG.nextDouble() * Math.PI * 2, sp = 0.2 + RNG.nextDouble() * 0.6;
                        spark(w, n % 3 == 0 ? ParticleTypes.FIREWORK : ParticleTypes.END_ROD, q.add(rnd() * 3, 0.3, rnd() * 3), Math.cos(a) * sp, 0.15 + RNG.nextDouble() * 0.4, Math.sin(a) * sp);
                    }
                    for (int n = 0; n < 8; n++) {
                        double a = n * Math.PI / 4;
                        spark(w, ParticleTypes.CLOUD, q.add(0, 0.3, 0), Math.cos(a) * 0.35, 0.05, Math.sin(a) * 0.35);
                    }
                }
            }
        }
        for (Strike s : r.strikes) {
            if (r.ticks == s.at + 6) {
                for (int n = 0; n < 10; n++) {
                    spark(w, ParticleTypes.END_ROD, s.pos.add(rnd() * 0.6, rnd() * 0.6, rnd() * 0.6), rnd() * 0.3, rnd() * 0.3, rnd() * 0.3);
                }
            }
        }
        r.strikes.removeIf(s -> r.ticks - s.at > 16);
    }

    // ---- C

    private static void tickRain(ClientWorld w, Run r, PlayerEntity pl, AscensionConfig cfg) {
        // เป้าหมายเลื่อนตามเมาส์ด้วยกฎเดียวกับ server
        if (r.releasedAt < 0 || r.ticks - r.releasedAt < 6) {
            Vec3d d = r.tgtAim.subtract(r.tgt);
            double len = d.length();
            if (len > 1.0e-4 && r.releasedAt < 0) r.tgt = r.tgt.add(d.multiply(Math.min(len, WuyouTimeline.RAIN_FOLLOW) / len));
        }
        r.tgtHist[r.ticks & 63] = r.tgt;
        Vec3d cloud = r.tgt.add(0, WuyouTimeline.RAIN_CLOUD_H, 0);

        // กระบี่เล่มเดียวพุ่งขึ้นฟ้า: ประกายตามทาง + ระเบิดแสงตอนทะลุเมฆ
        if (r.ticks <= WuyouTimeline.RAIN_THROW + 10 && pl != null) {
            Vec3d h0 = r.start.add(0, 1.4, 0);
            for (int k = 0; k < 7; k++) {
                // เรียงประกายตามทางที่กระบี่เพิ่งบินผ่านใน tick นี้ → เป็นสายต่อเนื่อง
                Vec3d p = rainHeroPath(Math.max(0.0, r.ticks - RNG.nextDouble()), h0, cloud);
                spark(w, ParticleTypes.END_ROD, p.add(rnd() * 0.4, rnd() * 0.4, rnd() * 0.4), 0, -0.02, 0);
            }
        }
        if (r.ticks == WuyouTimeline.RAIN_THROW) {
            for (int k = 0; k < 60; k++) {
                double a = RNG.nextDouble() * Math.PI * 2, sp = 0.4 + RNG.nextDouble() * 1.4;
                spark(w, k % 2 == 0 ? ParticleTypes.FIREWORK : ParticleTypes.END_ROD, cloud, Math.cos(a) * sp, rnd() * 0.3, Math.sin(a) * sp);
            }
        }

        // ปล่อยกระบี่ลงมาเป็นสาย ~16 เล่มต่อ tick (ตลอดเวลาที่กดค้าง)
        if (r.ticks >= WuyouTimeline.RAIN_START && r.releasedAt < 0) {
            double R = cfg.wuyouRainRadius;
            for (int i = 0; i < 22; i++) {
                Drop d = new Drop();
                double a = RNG.nextDouble() * Math.PI * 2, rr = R * Math.sqrt(RNG.nextDouble());
                d.x = r.tgt.x + Math.cos(a) * rr;
                d.z = r.tgt.z + Math.sin(a) * rr;
                int bx = (int) Math.floor(d.x), bz = (int) Math.floor(d.z);
                d.y1 = w.isChunkLoaded(bx >> 4, bz >> 4) ? w.getTopY(Heightmap.Type.MOTION_BLOCKING, bx, bz) : r.tgt.y;
                d.y0 = cloud.y - 1.0 - RNG.nextDouble() * 2.0;
                // กระจายเวลาเกิดภายใน tick (ไม่ปล่อยพร้อมกันทีเดียว) → สายฝนไหลต่อเนื่อง ไม่เป็นชั้นๆ 20 ครั้ง/วินาที
                d.t0 = r.ticks + (i + RNG.nextDouble()) / 22.0;
                d.fall = 9.0 + RNG.nextDouble() * 6.0;
                d.yaw = RNG.nextDouble() * Math.PI * 2;
                d.tx = rnd() * 0.18;
                d.tz = rnd() * 0.18;
                r.drops.add(d);
            }
        }
        int sparks = 0;
        for (Drop d : r.drops) {
            double since = r.ticks - d.t0 - d.fall;
            if (since >= 0.0 && since < 1.0 && sparks < 7 && RNG.nextInt(3) == 0) {
                sparks++;
                spark(w, ParticleTypes.END_ROD, new Vec3d(d.x, d.y1 + 0.2, d.z), rnd() * 0.15, 0.1 + RNG.nextDouble() * 0.15, rnd() * 0.15);
            }
        }
        r.drops.removeIf(d -> r.ticks - d.t0 > d.fall + 12);
    }

    // ---- V

    private static void tickHeart(ClientWorld w, Run r, PlayerEntity pl) {
        Entity e = r.entityId >= 0 ? w.getEntityById(r.entityId) : null;
        if (e instanceof LivingEntity le && le.isAlive()) r.hitPos = le.getPos().add(0, le.getHeight() * 0.5, 0);
        if (pl == null) return;
        Vec3d hand0 = r.start.add(0, 1.4, 0);
        Vec3d hnd = hand(pl, 1.0f);
        for (int k = 0; k < 5; k++) {
            Vec3d p = heartPath(Math.max(0.0, r.ticks - RNG.nextDouble()), hand0, r.hitPos, hnd);
            spark(w, ParticleTypes.END_ROD, p.add(rnd() * 0.3, rnd() * 0.3, rnd() * 0.3), 0, 0, 0);
        }
        for (int k = 0; k <= WuyouTimeline.HEART_LOOPS; k++) {
            if (r.ticks == WuyouTimeline.heartHit(k)) {
                for (int n = 0; n < 26; n++) {
                    double a = RNG.nextDouble() * Math.PI * 2, el = rnd() * 2.2, sp = 0.25 + RNG.nextDouble() * 0.5;
                    spark(w, n % 3 == 0 ? ParticleTypes.FIREWORK : ParticleTypes.END_ROD, r.hitPos,
                            Math.cos(a) * Math.cos(el) * sp, Math.sin(el) * sp, Math.sin(a) * Math.cos(el) * sp);
                }
            }
        }
    }

    // ---- B

    private static void tickBagua(ClientWorld w, Run r) {
        Vec3d c = r.aim;
        for (int k = 0; k < WuyouTimeline.BAGUA_CLUSTERS; k++) {
            int tk = (int) Math.round(WuyouTimeline.baguaDropStart(k, WuyouTimeline.BAGUA_PER / 2) + WuyouTimeline.BAGUA_FALL);
            if (r.ticks == tk) {
                Vec3d p = WuyouFx.baguaPose(k, WuyouTimeline.BAGUA_PER / 2, c).tip().add(0, 0.5, 0);
                for (int n = 0; n < 12; n++) {
                    double a = n * Math.PI / 6;
                    spark(w, ParticleTypes.CLOUD, p, Math.cos(a) * 0.12, 0.03, Math.sin(a) * 0.12);
                }
                for (int n = 0; n < 8; n++) spark(w, ParticleTypes.END_ROD, p.add(rnd(), 0.2, rnd()), 0, 0.08 + RNG.nextDouble() * 0.1, 0);
            }
        }
        if (r.stormAt >= 0) {
            int st = r.ticks - r.stormAt;
            if (st >= 0 && st < WuyouTimeline.BAGUA_STORM) {
                for (int n = 0; n < 8; n++) {
                    double a = RNG.nextDouble() * Math.PI * 2, rr = RNG.nextDouble() * WuyouTimeline.BAGUA_RING;
                    spark(w, ParticleTypes.END_ROD, c.add(Math.cos(a) * rr, 0.3, Math.sin(a) * rr), 0, 0.5 + RNG.nextDouble() * 0.6, 0);
                }
            }
            if (st == WuyouTimeline.BAGUA_BLAST) {
                for (int n = 0; n < 80; n++) {
                    double a = RNG.nextDouble() * Math.PI * 2, sp = 0.3 + RNG.nextDouble() * 1.2;
                    spark(w, n % 2 == 0 ? ParticleTypes.FIREWORK : ParticleTypes.END_ROD, c.add(0, 0.5, 0), Math.cos(a) * sp, RNG.nextDouble() * 0.6, Math.sin(a) * sp);
                }
            }
        } else if (r.ticks > WuyouTimeline.BAGUA_READY && r.ticks % 3 == 0) {
            double a = RNG.nextDouble() * Math.PI * 2, rr = RNG.nextDouble() * WuyouTimeline.BAGUA_RADIUS;
            spark(w, ParticleTypes.END_ROD, c.add(Math.cos(a) * rr, 0.2, Math.sin(a) * rr), 0, 0.06, 0);
        }
    }

    // ---- N

    /** จุดท้ายด้ามกระบี่ยักษ์ (จุดหมุน) */
    public static Vec3d giantPivot(Run r) {
        return r.start.add(r.dir.multiply(WuyouTimeline.GIANT_PIVOT_AHEAD)).add(0, 0.6, 0);
    }

    /** มุมกระบี่ยักษ์จากแนวตั้ง (เรเดียน) ณ เวลา t */
    public static double giantTheta(double t) {
        final double THETA_END = 1.62;
        double hold0 = WuyouTimeline.GIANT_GATHER, sw0 = WuyouTimeline.giantSwingStart();
        if (t < sw0 - 6) return 0.0;
        if (t < sw0) return -0.16 * WuyouTimeline.smoother((t - (sw0 - 6)) / 6.0);
        double u = WuyouTimeline.clamp01((t - sw0) / WuyouTimeline.GIANT_SWING);
        return -0.16 + (THETA_END + 0.16) * Math.pow(u, 2.2);
    }

    private static void tickGiant(ClientWorld w, Run r) {
        Vec3d fwd = r.dir;
        Vec3d pivot = giantPivot(r);
        int t = r.ticks;
        int impact = WuyouTimeline.giantImpact();
        WuyouFx.Pose p = WuyouFx.giantPose(pivot, fwd, giantTheta(t), 0.0, WuyouTimeline.GIANT_SCALE);
        if (t > 14 && t < impact) {
            for (int k = 0; k < 4; k++) {
                double u = RNG.nextDouble();
                spark(w, ParticleTypes.END_ROD, p.o.add(p.a.multiply(WuyouSwordModelLen() * u)).add(rnd() * 2, rnd() * 2, rnd() * 2), 0, 0.02, 0);
            }
        }
        if (t >= impact && t < impact + WuyouTimeline.GIANT_CARVE) {
            double L = AscensionConfig.get().wuyouGiantLength;
            double d = WuyouTimeline.GIANT_PIVOT_AHEAD + L * (t - impact + 1.0) / WuyouTimeline.GIANT_CARVE;
            double step = L / WuyouTimeline.GIANT_CARVE;       // ระยะที่ร่องเดินหน้าต่อ tick
            Vec3d side = new Vec3d(-fwd.z, 0, fwd.x);
            double hw = AscensionConfig.get().wuyouGiantHalfWidth;
            for (int k = 0; k < 3; k++) {
                Vec3d fr = r.start.add(fwd.multiply(d - step * RNG.nextDouble()));
                spark(w, ParticleTypes.EXPLOSION, fr.add(side.multiply(rnd() * hw)), 0, 0, 0);
            }
            for (int k = 0; k < 16; k++) {
                // กระจายตลอดช่วงที่ร่องเพิ่งขยายใน tick นี้ ไม่กองที่ปลายร่องอย่างเดียว
                Vec3d fr = r.start.add(fwd.multiply(d - step * RNG.nextDouble()));
                Vec3d q = fr.add(side.multiply(rnd() * hw * 2)).add(0, rnd() * 1.5, 0);
                spark(w, k % 2 == 0 ? ParticleTypes.CLOUD : ParticleTypes.LARGE_SMOKE, q, rnd() * 0.3, 0.2 + RNG.nextDouble() * 0.5, rnd() * 0.3);
            }
            for (int k = 0; k < 12; k++) {
                Vec3d fr = r.start.add(fwd.multiply(d - step * RNG.nextDouble()));
                spark(w, ParticleTypes.END_ROD, fr.add(side.multiply(rnd() * hw * 2)), rnd() * 0.4, 0.4 + RNG.nextDouble() * 0.9, rnd() * 0.4);
            }
        }
    }

    // ------------------------------------------------------------------ K ทะเลโลหิต

    /** ความแดงของฟ้า/จอ 0..1 สำหรับผู้เล่นฝั่งนี้ (ตามเวลาของโดเมนทะเลโลหิตที่กำลังเปิด; ไกลจากศูนย์กลางมากจะจางลง) */
    public static float bloodSky(float td) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || RUNS.isEmpty()) return 0f;
        double R = AscensionConfig.get().wuyouBloodRadius;
        Vec3d me = mc.player.getLerpedPos(td);
        float best = 0f;
        for (Run r : RUNS.values()) {
            if (r.kind != WuyouTimeline.BLOOD) continue;
            double t = r.ticks + td;
            double rise = WuyouTimeline.smoother((t - 6.0) / (WuyouTimeline.BLOOD_OPEN + 24.0));
            double fall = 1.0 - WuyouTimeline.smoother((t - WuyouTimeline.bloodHoldEnd()) / WuyouTimeline.BLOOD_DRAIN);
            double d = Math.hypot(me.x - r.start.x, me.z - r.start.z);
            double near = WuyouTimeline.clamp01(1.0 - (d - (R + 40.0)) / 160.0);
            best = Math.max(best, (float) (rise * fall * near));
        }
        return best;
    }

    /** ฝนเลือด/ละอองแดงรอบผู้เล่นที่อยู่ในเขตทะเล + ฟองแดงที่ขอบคลื่น (เบามือ — ภาพหลักเป็น renderer) */
    private static void tickBlood(ClientWorld w, Run r, PlayerEntity me) {
        double R = AscensionConfig.get().wuyouBloodRadius;
        int t = r.ticks, open = WuyouTimeline.BLOOD_OPEN;
        DustParticleEffect red = new DustParticleEffect(new Vector3f(0.62f, 0.0f, 0.03f), 1.5f);
        if (t == open) {
            for (int k = 0; k < 50; k++) {
                spark(w, k % 2 == 0 ? red : ParticleTypes.CRIMSON_SPORE, r.start.add(rnd() * 3.0, 1.0 + RNG.nextDouble() * 2.5, rnd() * 3.0),
                        rnd() * 1.1, 0.1 + RNG.nextDouble() * 0.6, rnd() * 1.1);
            }
        }
        if (t <= open || t > WuyouTimeline.bloodHoldEnd() + 30 || me == null) return;
        double d = Math.hypot(me.getX() - r.start.x, me.getZ() - r.start.z);
        if (d <= R + 6.0) {
            for (int k = 0; k < 7; k++) {
                spark(w, k % 3 == 0 ? ParticleTypes.CRIMSON_SPORE : red,
                        me.getPos().add(rnd() * 22.0, 3.0 + RNG.nextDouble() * 9.0, rnd() * 22.0), rnd() * 0.02, -0.28, rnd() * 0.02);
            }
        }
        double rw = WuyouTimeline.bloodSea(t + 1.0, R);
        if (t <= WuyouTimeline.bloodFloodEnd() && rw > 1.0) {
            for (int k = 0; k < 10; k++) {
                double a = RNG.nextDouble() * Math.PI * 2, dd = rw + (RNG.nextDouble() - 0.5) * 2.0;
                double x = r.start.x + Math.cos(a) * dd, z = r.start.z + Math.sin(a) * dd;
                if (me.squaredDistanceTo(x, me.getY(), z) > 80.0 * 80.0) continue;
                spark(w, red, new Vec3d(x, r.start.y + 1.0, z), rnd() * 0.25, 0.1 + RNG.nextDouble() * 0.3, rnd() * 0.25);
            }
        }
    }

    // ------------------------------------------------------------------ M กระบี่ไร้ขอบเขต

    /** ความมืดของโดเมน 0..1 สำหรับผู้เล่นฝั่งนี้ (อยู่ในรัศมีของโดเมนใด ๆ ที่กำลังเปิด) — ใช้ทำ HUD มืด/ขอบจอ */
    public static float domainDark(float td) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || RUNS.isEmpty()) return 0f;
        double R = AscensionConfig.get().wuyouDomainRadius;
        Vec3d me = mc.player.getLerpedPos(td);
        float best = 0f;
        for (Run r : RUNS.values()) {
            if (r.kind != WuyouTimeline.DOMAIN) continue;
            double t = r.ticks + td;
            double fall = 1.0 - WuyouTimeline.smoother((t - WuyouTimeline.domainHoldEnd()) / WuyouTimeline.DOMAIN_FADE);
            double rise = WuyouTimeline.smoother((t - WuyouTimeline.DOMAIN_CHARGE * 0.6) / 30.0);
            double d = Math.hypot(me.x - r.start.x, me.z - r.start.z);
            double inside = d <= R ? 1.0 : WuyouTimeline.clamp01(1.0 - (d - R) / 12.0);
            // ในเขตที่คลื่นยังไม่ถึง: มืดแค่ตามเวลา; เขตที่คลื่นผ่านแล้ว: มืดเต็ม
            double wave = WuyouTimeline.domainWave(t, R);
            double reached = d <= wave ? 1.0 : 0.55;
            best = Math.max(best, (float) (rise * fall * inside * reached));
        }
        return best;
    }

    /** ฝุ่นเถ้า/ควันบางตามคลื่นโดเมน และรอบตัวผู้เล่นที่อยู่ในเขต (เบามือ — ภาพหลักเป็น renderer) */
    private static void tickDomain(ClientWorld w, Run r, PlayerEntity me) {
        double R = AscensionConfig.get().wuyouDomainRadius;
        int t = r.ticks;
        int ch = WuyouTimeline.DOMAIN_CHARGE;
        if (t == ch) {
            for (int k = 0; k < 40; k++) {
                spark(w, k % 2 == 0 ? ParticleTypes.END_ROD : ParticleTypes.CLOUD,
                        r.start.add(r.dir.multiply(3.0)).add(rnd() * 1.5, 0.3 + RNG.nextDouble() * 1.2, rnd() * 1.5),
                        rnd() * 0.9, 0.2 + RNG.nextDouble() * 0.7, rnd() * 0.9);
            }
        }
        if (t <= ch || t > WuyouTimeline.domainHoldEnd() + 20) return;
        // ฝุ่นที่หน้าคลื่น
        double rw = WuyouTimeline.domainWave(t + 1.0, R);
        if (t <= WuyouTimeline.domainWaveEnd() && rw > 1.0) {
            for (int k = 0; k < 14; k++) {
                double a = RNG.nextDouble() * Math.PI * 2;
                double d = rw + (RNG.nextDouble() - 0.5) * 3.0;
                double x = r.start.x + Math.cos(a) * d, z = r.start.z + Math.sin(a) * d;
                if (me != null && me.squaredDistanceTo(x, me.getY(), z) > 90.0 * 90.0) continue;
                double y = w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
                spark(w, k % 3 == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.ASH, new Vec3d(x, y + 0.3, z), rnd() * 0.15, 0.05 + RNG.nextDouble() * 0.2, rnd() * 0.15);
            }
        }
        // เถ้าลอยรอบผู้เล่นที่อยู่ในเขต (ตกลงมาเหมือนหิมะดำ)
        if (me != null && t % 2 == 0) {
            double d = Math.hypot(me.getX() - r.start.x, me.getZ() - r.start.z);
            if (d <= R && d <= WuyouTimeline.domainWave(t, R) + 1.0) {
                for (int k = 0; k < 6; k++) {
                    spark(w, k % 2 == 0 ? ParticleTypes.ASH : ParticleTypes.WHITE_ASH,
                            me.getPos().add(rnd() * 14.0, 2.0 + RNG.nextDouble() * 9.0, rnd() * 14.0), rnd() * 0.02, -0.05, rnd() * 0.02);
                }
            }
        }
    }

    private static double WuyouSwordModelLen() {
        return 3.4 * WuyouTimeline.GIANT_SCALE;
    }

    // ------------------------------------------------------------------ ชื่อสกิลกลางจอ

    public static String titleKey(int kind) {
        return "message.ascension_rings.sw_title_" + kind;
    }
}
