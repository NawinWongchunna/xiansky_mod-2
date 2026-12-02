package dev.ascension.rings.ability;

import dev.ascension.rings.AscensionConfig;
import dev.ascension.rings.AscensionMod;
import dev.ascension.rings.Cultivation;
import dev.ascension.rings.ModSounds;
import dev.ascension.rings.WuyouTimeline;
import dev.ascension.rings.network.Net;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerAbilities;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * วิชาคุมกระบี่ (กระบี่ไร้กังวล 72 เล่ม) — พิมพ์ /summonsword ก่อน แล้วใช้ Z X C V B N
 *  Z ขี่กระบี่ | X ค่ายกลกระบี่โคจร 72 เล่ม | C ฝนกระบี่ (กดค้าง) | V กระบี่ล็อกเป้า | B ค่ายปากั้ว | N กระบี่ยักษ์ | M กระบี่ไร้ขอบเขต (โดเมน) | K กระบี่เบิกจักรพรรดิไค (ทะเลโลหิต)
 * ตำแหน่ง/ท่าของกระบี่ทุกเล่มคำนวณฝั่ง client จากเวลา (WuyouTimeline) — server ดูแลแค่ดาเมจ ภูมิประเทศ เสียง และสถานะ
 */
public final class WuyouServer {
    private static final class Run {
        final int kind;
        int t = 0;
        Vec3d start = Vec3d.ZERO, dir = new Vec3d(0, 0, 1), aim = Vec3d.ZERO;
        int entityId = -1;
        // Z
        boolean wasAllow, wasFlying;
        // X
        boolean launched;
        int launchT;
        // C
        Vec3d tgt, tgtAim;
        int lastHold;
        int releasedAt = -1;
        // B
        int stormT = -1;
        boolean blasted;
        // N
        final Set<UUID> hit = new HashSet<>();

        Run(int kind) {
            this.kind = kind;
        }
    }

    private static final Map<UUID, Run> ACTIVE = new HashMap<>();
    private static final Set<UUID> MODE = new HashSet<>();
    private static final Map<UUID, long[]> CD = new HashMap<>();
    private static final Map<UUID, Integer> LAST_TOGGLE = new HashMap<>();
    /** ท่ากระบี่ของแต่ละคน (0 ถือมือ / 1 หลังหลายเล่ม / 2 หลังเล็งหน้า) — เก็บไว้ซิงก์ให้คนที่เพิ่งเข้าเกม */
    private static final Map<UUID, Integer> STANCE = new HashMap<>();
    private static final Random RNG = new Random();

    private WuyouServer() {}

    public static boolean isActive(UUID id) {
        return ACTIVE.containsKey(id);
    }

    public static boolean isMode(UUID id) {
        return MODE.contains(id);
    }

    // ------------------------------------------------------------------ โหมดถือกระบี่ (/summonsword)

    public static void toggleMode(ServerPlayerEntity p) {
        setMode(p, !MODE.contains(p.getUuid()));
    }

    /** ปุ่ม L: กันกดรัวจนฉากเรียกกระบี่ซ้อนกัน (ห่างกันอย่างน้อย 1.5 วินาที) */
    public static void toggleFromKey(ServerPlayerEntity p) {
        UUID id = p.getUuid();
        Integer last = LAST_TOGGLE.get(id);
        if (last != null && p.age - last < 30 && p.age >= last) return;
        LAST_TOGGLE.put(id, p.age);
        toggleMode(p);
    }

    public static void setMode(ServerPlayerEntity p, boolean on) {
        UUID id = p.getUuid();
        if (on == MODE.contains(id)) return;
        if (on) {
            if (!Cultivation.has(p)) {
                p.sendMessage(Text.translatable("message.ascension_rings.need_realm").formatted(Formatting.YELLOW), true);
                return;
            }
            if (CultivationServer.isActive(id)) return;
            MODE.add(id);
            STANCE.put(id, WuyouTimeline.ST_HAND);
            // เสียงตอนเรียกกระบี่ client เล่นเองตามฉากรอยแหวกบนฟ้า
            p.sendMessage(Text.translatable("message.ascension_rings.sw_on").formatted(Formatting.GOLD), true);
        } else {
            endRun(p, null, 0);
            MODE.remove(id);
            STANCE.remove(id);
            p.sendMessage(Text.translatable("message.ascension_rings.sw_off").formatted(Formatting.GRAY), true);
        }
        MinecraftServer server = p.getServer();
        if (server == null) return;
        for (ServerPlayerEntity t : server.getPlayerManager().getPlayerList()) {
            sendMode(t, id, on, true);
        }
    }

    private static void sendMode(ServerPlayerEntity to, UUID id, boolean on, boolean fx) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeUuid(id);
        b.writeBoolean(on);
        b.writeBoolean(fx);
        ServerPlayNetworking.send(to, Net.SW_MODE, b);
    }

    /** ผู้เล่นเพิ่งเข้าเกม: บอกว่าใครกำลังถือกระบี่อยู่บ้าง (และอยู่ท่าไหน) */
    public static void syncTo(ServerPlayerEntity joining) {
        for (UUID id : MODE) {
            sendMode(joining, id, true, false);
            sendStance(joining, id, STANCE.getOrDefault(id, WuyouTimeline.ST_HAND));
        }
    }

    /** เปลี่ยนท่ากระบี่ (ปุ่ม H) แล้วบอกทุกคน */
    public static void setStance(ServerPlayerEntity p, int st) {
        UUID id = p.getUuid();
        if (!MODE.contains(id) || st < 0 || st >= WuyouTimeline.STANCES) return;
        if (STANCE.getOrDefault(id, WuyouTimeline.ST_HAND) == st) return;
        STANCE.put(id, st);
        MinecraftServer server = p.getServer();
        if (server == null) return;
        for (ServerPlayerEntity t : server.getPlayerManager().getPlayerList()) sendStance(t, id, st);
    }

    private static void sendStance(ServerPlayerEntity to, UUID id, int st) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeUuid(id);
        b.writeByte(st);
        ServerPlayNetworking.send(to, Net.SW_STANCE, b);
    }

    // ------------------------------------------------------------------ รับคำสั่งจากปุ่ม

    /** action: 0 กด, 1 กดค้าง (RAIN), 2 ปล่อย (RAIN) */
    public static void cast(ServerPlayerEntity p, int skill, int action, Vec3d aim, int entityId) {
        UUID id = p.getUuid();
        if (skill < 0 || skill >= WuyouTimeline.SKILLS || !p.isAlive() || p.isSpectator()) return;
        if (!MODE.contains(id)) {
            p.sendMessage(Text.translatable("message.ascension_rings.sw_need").formatted(Formatting.YELLOW), true);
            return;
        }
        Run cur = ACTIVE.get(id);

        if (action == 1) {
            if (cur != null && cur.kind == WuyouTimeline.RAIN && skill == WuyouTimeline.RAIN && cur.releasedAt < 0) {
                cur.lastHold = cur.t;
                cur.tgtAim = sanitizeAim(p, aim, AscensionConfig.get().wuyouAimRange, true);
                sendEvent(p, WuyouTimeline.RAIN, WuyouTimeline.EV_RAIN_AIM, cur.tgtAim, 0);
            }
            return;
        }
        if (action == 2) {
            if (cur != null && cur.kind == WuyouTimeline.RAIN && skill == WuyouTimeline.RAIN) releaseRain(p, cur);
            return;
        }

        if (cur != null) {
            if (cur.kind == skill) {
                switch (skill) {
                    case WuyouTimeline.RIDE -> finish(p, cur, AscensionConfig.get().wuyouCooldownTicks);
                    case WuyouTimeline.ARRAY -> launchArray(p, cur, aim);
                    case WuyouTimeline.BAGUA -> {
                        if (cur.stormT < 0 && cur.t >= WuyouTimeline.BAGUA_READY) startStorm(p, cur);
                    }
                    default -> { }
                }
                return;
            }
            // กดสกิลอื่นระหว่างขี่/โคจรอยู่ = เลิกท่าเดิมแล้วเริ่มท่าใหม่
            if (cur.kind == WuyouTimeline.RIDE || (cur.kind == WuyouTimeline.ARRAY && !cur.launched)) {
                finish(p, cur, 0);
            } else {
                return;
            }
        }
        if (CultivationServer.isActive(id) || NineStepServer.isActive(id)) return;
        if (!ready(p, skill)) return;

        switch (skill) {
            case WuyouTimeline.RIDE -> beginRide(p);
            case WuyouTimeline.ARRAY -> beginArray(p);
            case WuyouTimeline.RAIN -> beginRain(p, aim);
            case WuyouTimeline.HEART -> beginHeart(p, aim, entityId);
            case WuyouTimeline.BAGUA -> beginBagua(p, aim);
            case WuyouTimeline.GIANT -> beginGiant(p, aim);
            case WuyouTimeline.DOMAIN -> beginDomain(p);
            case WuyouTimeline.BLOOD -> beginBlood(p);
            default -> { }
        }
    }

    private static boolean ready(ServerPlayerEntity p, int skill) {
        long[] cd = CD.get(p.getUuid());
        long now = p.getServerWorld().getTime();
        if (cd != null && now < cd[skill]) {
            p.sendMessage(Text.translatable("message.ascension_rings.cooldown", (cd[skill] - now) / 20 + 1).formatted(Formatting.RED), true);
            return false;
        }
        return true;
    }

    private static void setCooldown(ServerPlayerEntity p, int skill, int ticks) {
        if (ticks <= 0) return;
        CD.computeIfAbsent(p.getUuid(), k -> new long[WuyouTimeline.SKILLS])[skill] = p.getServerWorld().getTime() + ticks;
        PacketByteBuf b = PacketByteBufs.create();
        b.writeByte(skill);
        b.writeInt(ticks);
        ServerPlayNetworking.send(p, Net.SW_CD, b);
    }

    // ------------------------------------------------------------------ เริ่มสกิล

    private static Run newRun(ServerPlayerEntity p, int kind) {
        Run r = new Run(kind);
        r.start = p.getPos();
        Vec3d look = p.getRotationVec(1.0f);
        Vec3d flat = new Vec3d(look.x, 0, look.z);
        r.dir = flat.lengthSquared() < 1.0e-4 ? new Vec3d(0, 0, 1) : flat.normalize();
        r.aim = r.start.add(r.dir.multiply(30));
        return r;
    }

    private static void register(ServerPlayerEntity p, Run r) {
        ACTIVE.put(p.getUuid(), r);
        sendStart(p, r);
        AscensionMod.LOGGER.info("Wuyou skill {} by {}", r.kind, p.getName().getString());
    }

    private static void beginRide(ServerPlayerEntity p) {
        Run r = newRun(p, WuyouTimeline.RIDE);
        PlayerAbilities ab = p.getAbilities();
        r.wasAllow = ab.allowFlying;
        r.wasFlying = ab.flying;
        ab.allowFlying = true;
        ab.flying = true;
        p.sendAbilitiesUpdate();
        p.fallDistance = 0;
        register(p, r);
        sound(p.getServerWorld(), p.getPos().add(0, 1, 0), ModSounds.SW_RIDE, 4f, 1f);
    }

    private static void beginArray(ServerPlayerEntity p) {
        Run r = newRun(p, WuyouTimeline.ARRAY);
        register(p, r);
        sound(p.getServerWorld(), p.getPos().add(0, 1.2, 0), ModSounds.SW_FORM, 6f, 1f);
    }

    private static void beginRain(ServerPlayerEntity p, Vec3d aim) {
        Run r = newRun(p, WuyouTimeline.RAIN);
        r.tgt = sanitizeAim(p, aim, AscensionConfig.get().wuyouAimRange, true);
        r.tgtAim = r.tgt;
        r.aim = r.tgt;
        r.lastHold = 0;
        register(p, r);
        sound(p.getServerWorld(), p.getPos().add(0, 1.2, 0), ModSounds.SW_PIERCE, 5f, 0.9f);
    }

    private static void beginHeart(ServerPlayerEntity p, Vec3d aim, int entityId) {
        Run r = newRun(p, WuyouTimeline.HEART);
        Vec3d a = sanitizeAim(p, aim, AscensionConfig.get().wuyouAimRange, false);
        r.aim = a.add(0, 0.6, 0);
        r.entityId = -1;
        if (entityId >= 0) {
            Entity e = p.getServerWorld().getEntityById(entityId);
            if (e instanceof LivingEntity le && valid(p, le) && le.squaredDistanceTo(p) < 120.0 * 120.0) {
                r.entityId = entityId;
                r.aim = le.getPos().add(0, le.getHeight() * 0.5, 0);
            }
        }
        register(p, r);
        sound(p.getServerWorld(), p.getPos().add(0, 1.2, 0), ModSounds.SW_PIERCE, 4f, 1.25f);
    }

    private static void beginBagua(ServerPlayerEntity p, Vec3d aim) {
        Run r = newRun(p, WuyouTimeline.BAGUA);
        r.aim = sanitizeAim(p, aim, AscensionConfig.get().wuyouAimRange, true);
        r.start = p.getPos();
        register(p, r);
        sound(p.getServerWorld(), r.aim.add(0, 1, 0), ModSounds.SW_FORM, 6f, 0.8f);
    }

    private static void beginGiant(ServerPlayerEntity p, Vec3d aim) {
        Run r = newRun(p, WuyouTimeline.GIANT);
        if (aim != null && Double.isFinite(aim.x) && Double.isFinite(aim.z)) {
            Vec3d d = new Vec3d(aim.x - r.start.x, 0, aim.z - r.start.z);
            if (d.lengthSquared() > 1.0) r.dir = d.normalize();
        }
        r.aim = r.start.add(r.dir.multiply(40));
        register(p, r);
        sound(p.getServerWorld(), p.getPos().add(0, 1.2, 0), ModSounds.SW_CHARGE, 12f, 1f);
    }

    // ------------------------------------------------------------------ tick

    public static void tick(MinecraftServer server) {
        if (!ACTIVE.isEmpty()) {
            for (Run r : new ArrayList<>(ACTIVE.values())) {
                UUID id = null;
                for (Map.Entry<UUID, Run> e : ACTIVE.entrySet()) {
                    if (e.getValue() == r) {
                        id = e.getKey();
                        break;
                    }
                }
                if (id == null) continue;
                ServerPlayerEntity p = server.getPlayerManager().getPlayer(id);
                if (p == null) {
                    ACTIVE.remove(id);
                    continue;
                }
                if (!p.isAlive() || p.isRemoved() || p.isSpectator()) {
                    finish(p, r, 0);
                    continue;
                }
                r.t++;
                ServerWorld w = p.getServerWorld();
                switch (r.kind) {
                    case WuyouTimeline.RIDE -> tickRide(p, r);
                    case WuyouTimeline.ARRAY -> tickArray(w, p, r);
                    case WuyouTimeline.RAIN -> tickRain(w, p, r);
                    case WuyouTimeline.HEART -> tickHeart(w, p, r);
                    case WuyouTimeline.BAGUA -> tickBagua(w, p, r);
                    case WuyouTimeline.GIANT -> tickGiant(w, p, r);
                    case WuyouTimeline.DOMAIN -> tickDomain(w, p, r);
                    case WuyouTimeline.BLOOD -> tickBlood(w, p, r);
                    default -> { }
                }
            }
        }
        // โหมดถือกระบี่หลุดเมื่อออกเกม/ตาย
        if (!MODE.isEmpty() && server.getTicks() % 20 == 0) {
            for (UUID id : new ArrayList<>(MODE)) {
                ServerPlayerEntity p = server.getPlayerManager().getPlayer(id);
                if (p == null) {
                    MODE.remove(id);
                    STANCE.remove(id);
                } else if (!p.isAlive()) {
                    setMode(p, false);
                }
            }
        }
    }

    // ---- Z ขี่กระบี่

    private static void tickRide(ServerPlayerEntity p, Run r) {
        PlayerAbilities ab = p.getAbilities();
        p.fallDistance = 0;
        if (!ab.allowFlying || (!ab.flying && r.t % 5 == 0)) {
            ab.allowFlying = true;
            ab.flying = true;
            p.sendAbilitiesUpdate();
        }
    }

    // ---- X ค่ายกลกระบี่โคจร

    private static void tickArray(ServerWorld w, ServerPlayerEntity p, Run r) {
        AscensionConfig cfg = AscensionConfig.get();
        int t = r.t;
        if (t % 10 == 0) p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 26, 1, false, false, false));
        if (!r.launched) {
            if (t > WuyouTimeline.ARRAY_FORM && t % WuyouTimeline.ARRAY_ATTACK_PERIOD == 0) {
                LivingEntity best = null;
                double bd = cfg.wuyouArrayReach * cfg.wuyouArrayReach;
                Box box = p.getBoundingBox().expand(cfg.wuyouArrayReach);
                for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, box, x -> valid(p, x))) {
                    double d = e.squaredDistanceTo(p);
                    if (d < bd) {
                        bd = d;
                        best = e;
                    }
                }
                if (best != null) {
                    Vec3d at = best.getPos().add(0, best.getHeight() * 0.5, 0);
                    best.damage(w.getDamageSources().indirectMagic(p, p), cfg.wuyouArrayAutoDamage);
                    best.takeKnockback(0.35, p.getX() - best.getX(), p.getZ() - best.getZ());
                    sendEvent(p, WuyouTimeline.ARRAY, WuyouTimeline.EV_STRIKE, at, t);
                    sound(w, at, ModSounds.SW_HIT, 2.5f, 1.0f + RNG.nextFloat() * 0.5f);
                }
            }
            if (t >= WuyouTimeline.ARRAY_MAX) finish(p, r, cfg.wuyouCooldownTicks);
        } else {
            int lt = t - r.launchT;
            int base = WuyouTimeline.ARRAY_FLIGHT;
            for (int k = 0; k < 5; k++) {
                if (lt == base + k * 4) {
                    aoe(w, p, r.aim, 7.5, 4, 8, cfg.wuyouArrayVolleyDamage, 1.0, 0.25);
                    if (cfg.destroyBlocks) crater(w, r.aim.x + (RNG.nextDouble() - 0.5) * 5, r.aim.y - 0.5, r.aim.z + (RNG.nextDouble() - 0.5) * 5, 2.6);
                    sound(w, r.aim, ModSounds.SW_HIT, 6f, 0.7f + 0.12f * k);
                }
            }
            if (lt >= WuyouTimeline.arrayVolleyEnd()) finish(p, r, cfg.wuyouCooldownTicks);
        }
    }

    private static void launchArray(ServerPlayerEntity p, Run r, Vec3d aim) {
        if (r.launched || r.t < WuyouTimeline.ARRAY_FORM) return;
        r.launched = true;
        r.launchT = r.t;
        r.aim = sanitizeAim(p, aim, AscensionConfig.get().wuyouAimRange, true);
        sendEvent(p, WuyouTimeline.ARRAY, WuyouTimeline.EV_LAUNCH, r.aim, 0);
        sound(p.getServerWorld(), p.getPos().add(0, 1.2, 0), ModSounds.SW_LAUNCH, 7f, 1f);
    }

    // ---- C ฝนกระบี่

    private static void tickRain(ServerWorld w, ServerPlayerEntity p, Run r) {
        AscensionConfig cfg = AscensionConfig.get();
        int t = r.t;
        if (r.releasedAt < 0) {
            if (t - r.lastHold > WuyouTimeline.RAIN_HOLD_TIMEOUT) {
                releaseRain(p, r);
            } else {
                // เป้าหมายเลื่อนตามเมาส์ด้วยกฎเดียวกับ client
                Vec3d d = r.tgtAim.subtract(r.tgt);
                double len = d.length();
                if (len > 1.0e-4) {
                    double step = Math.min(len, WuyouTimeline.RAIN_FOLLOW);
                    r.tgt = r.tgt.add(d.multiply(step / len));
                }
            }
        }
        Vec3d cloud = r.tgt.add(0, WuyouTimeline.RAIN_CLOUD_H, 0);
        if (t == WuyouTimeline.RAIN_THROW) {
            sound(w, cloud, ModSounds.SW_CLOUD, 16f, 1f);
        }
        boolean raining = t >= WuyouTimeline.RAIN_START && (r.releasedAt < 0 || t - r.releasedAt < 6);
        if (raining) {
            if (t % 10 == 0) {
                aoe(w, p, r.tgt, cfg.wuyouRainRadius, 12, 60, cfg.wuyouRainDamage, 0.25, 0);
            }
            if (cfg.destroyBlocks && cfg.wuyouRainCraters) {
                for (int i = 0; i < 3; i++) {
                    double a = RNG.nextDouble() * Math.PI * 2, rr = cfg.wuyouRainRadius * Math.sqrt(RNG.nextDouble());
                    int x = (int) Math.floor(r.tgt.x + Math.cos(a) * rr), z = (int) Math.floor(r.tgt.z + Math.sin(a) * rr);
                    if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                    int top = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
                    crater(w, x + 0.5, top - 0.6, z + 0.5, 1.7);
                }
            }
            if (t % 3 == 0) {
                double a = RNG.nextDouble() * Math.PI * 2, rr = cfg.wuyouRainRadius * Math.sqrt(RNG.nextDouble());
                sound(w, r.tgt.add(Math.cos(a) * rr, 0, Math.sin(a) * rr), ModSounds.SW_HIT, 1.6f, 0.8f + RNG.nextFloat() * 0.8f);
            }
        }
        if (r.releasedAt >= 0 && t - r.releasedAt >= WuyouTimeline.RAIN_FADE) finish(p, r, cfg.wuyouCooldownTicks);
    }

    private static void releaseRain(ServerPlayerEntity p, Run r) {
        if (r.releasedAt >= 0) return;
        r.releasedAt = Math.max(r.t, 1);
        sendEvent(p, WuyouTimeline.RAIN, WuyouTimeline.EV_RELEASE, r.tgt, 0);
    }

    // ---- V กระบี่ล็อกเป้า

    private static void tickHeart(ServerWorld w, ServerPlayerEntity p, Run r) {
        AscensionConfig cfg = AscensionConfig.get();
        int t = r.t;
        if (r.entityId >= 0) {
            Entity e = w.getEntityById(r.entityId);
            if (e instanceof LivingEntity le && le.isAlive()) r.aim = le.getPos().add(0, le.getHeight() * 0.5, 0);
        }
        for (int k = 0; k <= WuyouTimeline.HEART_LOOPS; k++) {
            if (t != WuyouTimeline.heartHit(k)) continue;
            boolean last = k == WuyouTimeline.HEART_LOOPS;
            aoe(w, p, r.aim, 3.4, 4, 4, cfg.wuyouHeartDamage * (last ? 1.6f : 1f), last ? 1.1 : 0.4, last ? 0.5 : 0.1);
            sound(w, r.aim, ModSounds.SW_HIT, 4f, 0.8f + 0.15f * k);
            sendEvent(p, WuyouTimeline.HEART, WuyouTimeline.EV_HIT, r.aim, k);
        }
        if (t >= WuyouTimeline.heartTotal()) finish(p, r, cfg.wuyouCooldownTicks);
    }

    // ---- B ค่ายปากั้ว

    private static Vec3d baguaCluster(Run r, int k) {
        double a = k * Math.PI / 4 + Math.PI / 8;
        return new Vec3d(r.aim.x + Math.cos(a) * WuyouTimeline.BAGUA_RING, r.aim.y, r.aim.z + Math.sin(a) * WuyouTimeline.BAGUA_RING);
    }

    private static void tickBagua(ServerWorld w, ServerPlayerEntity p, Run r) {
        AscensionConfig cfg = AscensionConfig.get();
        int t = r.t;
        for (int k = 0; k < WuyouTimeline.BAGUA_CLUSTERS; k++) {
            int tk = (int) Math.round(WuyouTimeline.baguaDropStart(k, WuyouTimeline.BAGUA_PER / 2) + WuyouTimeline.BAGUA_FALL);
            if (t == tk) sound(w, baguaCluster(r, k), ModSounds.SW_PLANT, 3f, 0.75f + 0.09f * k);
        }
        if (r.stormT < 0) {
            if (t >= WuyouTimeline.BAGUA_READY && t % 10 == 0) {
                Box box = new Box(r.aim.x - WuyouTimeline.BAGUA_RADIUS, r.aim.y - 6, r.aim.z - WuyouTimeline.BAGUA_RADIUS,
                        r.aim.x + WuyouTimeline.BAGUA_RADIUS, r.aim.y + 30, r.aim.z + WuyouTimeline.BAGUA_RADIUS);
                for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, box, x -> valid(p, x))) {
                    double dx = e.getX() - r.aim.x, dz = e.getZ() - r.aim.z;
                    if (dx * dx + dz * dz > WuyouTimeline.BAGUA_RADIUS * WuyouTimeline.BAGUA_RADIUS) continue;
                    e.damage(w.getDamageSources().indirectMagic(p, p), cfg.wuyouBaguaDamage);
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 2, false, false, true));
                }
                sound(w, r.aim, ModSounds.SW_HIT, 2f, 0.6f);
            }
            if (t >= WuyouTimeline.BAGUA_READY + WuyouTimeline.BAGUA_ACTIVE) startStorm(p, r);
        } else {
            int st = t - r.stormT;
            if (st == WuyouTimeline.BAGUA_BLAST && !r.blasted) {
                r.blasted = true;
                double R = WuyouTimeline.BAGUA_RADIUS + 2.0;
                aoe(w, p, r.aim, R, 8, 40, cfg.wuyouBaguaBlast, 1.4, 1.0);
                if (cfg.destroyBlocks) {
                    for (int k = 0; k < WuyouTimeline.BAGUA_CLUSTERS; k++) {
                        Vec3d c = baguaCluster(r, k);
                        crater(w, c.x, c.y - 0.5, c.z, 2.4);
                    }
                }
                sound(w, r.aim.add(0, 2, 0), ModSounds.SW_SLAM, 8f, 1.2f);
            }
            if (st >= WuyouTimeline.BAGUA_STORM + WuyouTimeline.BAGUA_FADE) finish(p, r, cfg.wuyouCooldownTicks);
        }
    }

    private static void startStorm(ServerPlayerEntity p, Run r) {
        if (r.stormT >= 0) return;
        r.stormT = r.t;
        sendEvent(p, WuyouTimeline.BAGUA, WuyouTimeline.EV_STORM, r.aim, 0);
        sound(p.getServerWorld(), r.aim.add(0, 2, 0), ModSounds.SW_STORM, 10f, 1f);
    }

    // ---- N กระบี่ยักษ์ (รวม 72 เล่ม -> เหวี่ยงลงเป็นแนวตั้งไปข้างหน้า -> ร่องขนาดใหญ่)

    private static void tickGiant(ServerWorld w, ServerPlayerEntity p, Run r) {
        AscensionConfig cfg = AscensionConfig.get();
        int t = r.t;
        if (t % 5 == 1) p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 12, 4, false, false, false));
        int impact = WuyouTimeline.giantImpact();
        if (t == impact) {
            sound(w, r.start.add(r.dir.multiply(30)), ModSounds.SW_SLAM, 24f, 0.9f);
            sound(w, r.start.add(r.dir.multiply(6)), ModSounds.SW_SLAM, 16f, 1.1f);
        }
        if (t >= impact && t < impact + WuyouTimeline.GIANT_CARVE) {
            int k = t - impact;
            double L = cfg.wuyouGiantLength, step = L / WuyouTimeline.GIANT_CARVE;
            double d0 = WuyouTimeline.GIANT_PIVOT_AHEAD + k * step, d1 = d0 + step;
            if (cfg.destroyBlocks) carve(w, r, d0, d1);
            giantDamage(w, p, r, d0, d1);
            if (k % 3 == 0) sound(w, r.start.add(r.dir.multiply((d0 + d1) / 2)), ModSounds.SW_HIT, 6f, 0.5f);
        }
        if (t >= WuyouTimeline.giantEnd()) finish(p, r, cfg.wuyouCooldownTicks);
    }

    private static double taper(double d, double L) {
        double fromEnd = WuyouTimeline.GIANT_PIVOT_AHEAD + L - d;
        return 0.35 + 0.65 * WuyouTimeline.smoother(fromEnd / 14.0);
    }

    private static void carve(ServerWorld w, Run r, double d0, double d1) {
        AscensionConfig cfg = AscensionConfig.get();
        double W = cfg.wuyouGiantHalfWidth, D = cfg.wuyouGiantDepth, L = cfg.wuyouGiantLength;
        Vec3d s = r.start, dir = r.dir;
        Vec3d side = new Vec3d(-dir.z, 0, dir.x);
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (double d : new double[]{d0, d1}) {
            for (double l : new double[]{-W - 1, W + 1}) {
                double x = s.x + dir.x * d + side.x * l, z = s.z + dir.z * d + side.z * l;
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minZ = Math.min(minZ, z);
                maxZ = Math.max(maxZ, z);
            }
        }
        BlockPos.Mutable m = new BlockPos.Mutable();
        BlockState air = Blocks.AIR.getDefaultState();
        int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
        int minY = w.getBottomY() + 1;
        for (int x = (int) Math.floor(minX); x <= (int) Math.floor(maxX); x++) {
            for (int z = (int) Math.floor(minZ); z <= (int) Math.floor(maxZ); z++) {
                double px = x + 0.5 - s.x, pz = z + 0.5 - s.z;
                double d = px * dir.x + pz * dir.z, l = px * side.x + pz * side.z;
                if (d < d0 || d >= d1) continue;
                double tp = taper(d, L);
                double wd = W * tp;
                if (Math.abs(l) > wd) continue;
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                double depth = D * tp * Math.sqrt(Math.max(0.0, 1.0 - (l / wd) * (l / wd)));
                int floorY = Math.max(minY, (int) Math.floor(s.y - depth));
                int top = w.getTopY(Heightmap.Type.WORLD_SURFACE, x, z) - 1;
                for (int y = top; y >= floorY; y--) {
                    m.set(x, y, z);
                    BlockState st = w.getBlockState(m);
                    if (st.isAir()) continue;
                    if (st.getHardness(w, m) < 0) break; // bedrock ฯลฯ
                    w.setBlockState(m, air, flags);
                }
            }
        }
    }

    private static void giantDamage(ServerWorld w, ServerPlayerEntity p, Run r, double d0, double d1) {
        AscensionConfig cfg = AscensionConfig.get();
        double W = cfg.wuyouGiantHalfWidth + 2.5;
        Vec3d s = r.start, dir = r.dir;
        Vec3d side = new Vec3d(-dir.z, 0, dir.x);
        double mx = s.x + dir.x * (d0 + d1) / 2, mz = s.z + dir.z * (d0 + d1) / 2;
        double rad = (d1 - d0) / 2 + W + 2;
        Box box = new Box(mx - rad, s.y - 30, mz - rad, mx + rad, s.y + 30, mz + rad);
        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, box, x -> valid(p, x))) {
            double px = e.getX() - s.x, pz = e.getZ() - s.z;
            double d = px * dir.x + pz * dir.z, l = px * side.x + pz * side.z;
            if (d < d0 - 2 || d > d1 + 2 || Math.abs(l) > W) continue;
            if (!r.hit.add(e.getUuid())) continue;
            e.damage(w.getDamageSources().indirectMagic(p, p), cfg.wuyouGiantDamage);
            e.takeKnockback(1.8, -dir.x, -dir.z);
            e.addVelocity(side.x * Math.signum(l) * 0.6, 1.3, side.z * Math.signum(l) * 0.6);
            e.velocityModified = true;
        }
    }

    // ---- M กระบี่ไร้ขอบเขต · ดินแดนศูนย์สิ้น (โดเมน)
    //  ชูกระบี่ → ปักลงพื้น → คลื่นโดเมนแผ่ออก: หญ้า/ใบไม้/พืชแห้งตาย ต้นไม้หัก สิ่งปลูกสร้างทยอยพังทลาย
    //  สิ่งมีชีวิตในเขตอดอยาก (ดาเมจต่อเนื่อง + Weakness/Slowness/Hunger) ผู้ร่ายได้ Resistance
    //  (ตำแหน่งกระบี่/แสง/ทะเลกระบี่คำนวณฝั่ง client จากเวลาเดียวกัน — server ทำเฉพาะบล็อก ดาเมจ เสียง)

    private static final int K_NONE = 0, K_LEAF = 1, K_PLANT = 2, K_GROUND = 3, K_STRUCT = 4, K_LOG = 5;
    private static final Map<Block, Integer> RUIN_KIND = new HashMap<>();
    private static final Map<Block, Block> CRACKED = new HashMap<>();
    private static final Set<String> PLANT_NAMES = new HashSet<>(Arrays.asList(
            "grass", "tall_grass", "fern", "large_fern", "dandelion", "poppy", "blue_orchid", "allium", "azure_bluet",
            "oxeye_daisy", "cornflower", "lily_of_the_valley", "wither_rose", "sunflower", "lilac", "rose_bush", "peony",
            "torchflower", "pink_petals", "wheat", "carrots", "potatoes", "beetroots", "sweet_berry_bush", "sugar_cane",
            "bamboo", "bamboo_sapling", "cactus", "melon_stem", "pumpkin_stem", "attached_melon_stem", "attached_pumpkin_stem",
            "vine", "glow_lichen", "moss_carpet", "snow", "hanging_roots", "spore_blossom", "small_dripleaf", "azalea",
            "flowering_azalea", "cave_vines", "cave_vines_plant", "torchflower_crop", "red_mushroom", "brown_mushroom"));
    private static final String[] STRUCT_KEYS = {
            "planks", "stairs", "slab", "door", "fence", "wall", "brick", "glass", "wool", "carpet", "bed", "banner", "sign",
            "lantern", "torch", "ladder", "bookshelf", "scaffolding", "hay_block", "terracotta", "concrete", "smooth_",
            "polished_", "chiseled", "cut_", "cobblestone", "crafting_table", "composter", "cauldron", "anvil", "loom",
            "grindstone", "stonecutter", "smithing_table", "fletching_table", "cartography_table", "iron_bars", "chain",
            "rail", "bell", "flower_pot", "lectern", "lightning_rod", "candle", "sandstone"};

    static {
        CRACKED.put(Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS);
        CRACKED.put(Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS);
        CRACKED.put(Blocks.NETHER_BRICKS, Blocks.CRACKED_NETHER_BRICKS);
        CRACKED.put(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS);
    }

    private static int classify(String id) {
        if (id.contains("bedrock")) return K_NONE;
        if (id.equals("grass_block") || id.equals("mycelium") || id.equals("podzol") || id.equals("moss_block")
                || id.equals("dirt_path") || id.equals("farmland") || id.equals("rooted_dirt")) return K_GROUND;
        if (id.endsWith("_leaves")) return K_LEAF;
        if (PLANT_NAMES.contains(id) || id.endsWith("_sapling") || id.endsWith("_tulip")) return K_PLANT;
        if (id.endsWith("_log") || id.endsWith("_wood") || id.endsWith("_stem")) return K_LOG;
        for (String k : STRUCT_KEYS) if (id.contains(k)) return K_STRUCT;
        return K_NONE;
    }

    private static int ruinKind(BlockState st) {
        Block b = st.getBlock();
        Integer k = RUIN_KIND.get(b);
        if (k == null) {
            k = classify(Registries.BLOCK.getId(b).getPath());
            RUIN_KIND.put(b, k);
        }
        return k;
    }

    private static void beginDomain(ServerPlayerEntity p) {
        Run r = newRun(p, WuyouTimeline.DOMAIN);
        r.aim = r.start;
        register(p, r);
        sound(p.getServerWorld(), p.getPos().add(0, 1.2, 0), ModSounds.SW_CHARGE, 14f, 0.8f);
    }

    private static void tickDomain(ServerWorld w, ServerPlayerEntity p, Run r) {
        AscensionConfig cfg = AscensionConfig.get();
        int t = r.t;
        double R = cfg.wuyouDomainRadius;
        int impact = WuyouTimeline.DOMAIN_CHARGE, waveEnd = WuyouTimeline.domainWaveEnd(), holdEnd = WuyouTimeline.domainHoldEnd();
        if (t % 5 == 1) p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 12, 3, false, false, false));
        p.fallDistance = 0;
        if (t == impact) {
            sound(w, r.start, ModSounds.SW_SLAM, 30f, 0.7f);
            sound(w, r.start, ModSounds.SW_SLAM, 16f, 0.5f);
        }
        if (t == waveEnd) sound(w, r.start, ModSounds.SW_STORM, 20f, 0.6f);
        boolean ruin = cfg.destroyBlocks && cfg.wuyouDomainRuin;
        if (t > impact && t <= waveEnd) {
            double r0 = WuyouTimeline.domainWave(t - 1, R), r1 = WuyouTimeline.domainWave(t, R);
            if (ruin && r1 > r0) ruinRing(w, r.start, r0, r1);
            if (t % 3 == 0) {
                double a = RNG.nextDouble() * Math.PI * 2;
                sound(w, r.start.add(Math.cos(a) * r1, 0, Math.sin(a) * r1), ModSounds.SW_HIT, 10f, 0.4f + RNG.nextFloat() * 0.3f);
            }
        } else if (t > waveEnd && t < holdEnd) {
            if (ruin) {
                BlockPos.Mutable m = new BlockPos.Mutable();
                for (int i = 0; i < 70; i++) {
                    double a = RNG.nextDouble() * Math.PI * 2, rr = R * Math.sqrt(RNG.nextDouble());
                    ruinColumn(w, (int) Math.floor(r.start.x + Math.cos(a) * rr), (int) Math.floor(r.start.z + Math.sin(a) * rr), 0.7, m);
                }
            }
            if (t % 12 == 0) {
                double a = RNG.nextDouble() * Math.PI * 2, rr = R * Math.sqrt(RNG.nextDouble());
                sound(w, r.start.add(Math.cos(a) * rr, 0, Math.sin(a) * rr), ModSounds.SW_PLANT, 6f, 0.5f + RNG.nextFloat() * 0.3f);
            }
        }
        // ความอดอยาก: ทุก 1 วินาที สิ่งมีชีวิตในเขตที่คลื่นแผ่ไปถึงแล้วอ่อนแรงและเสียพลังชีวิต
        if (t > impact + 6 && t < holdEnd && t % 20 == 0) {
            double rad = Math.max(2.0, WuyouTimeline.domainWave(t, R));
            Box box = new Box(r.start.x - rad, r.start.y - 50, r.start.z - rad, r.start.x + rad, r.start.y + 80, r.start.z + rad);
            for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, box, x -> valid(p, x))) {
                double dx = e.getX() - r.start.x, dz = e.getZ() - r.start.z;
                if (dx * dx + dz * dz > rad * rad) continue;
                if (cfg.wuyouDomainSpareVillagers && e instanceof VillagerEntity) continue;
                e.damage(w.getDamageSources().indirectMagic(p, p), cfg.wuyouDomainDamage);
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 50, 1, false, true, true));
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 50, 1, false, false, true));
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.HUNGER, 50, 2, false, false, true));
            }
        }
        if (t >= WuyouTimeline.domainEnd()) finish(p, r, cfg.wuyouDomainCooldownTicks);
    }

    /** คลื่นโดเมนผ่านวงแหวนรัศมี r0..r1: ทุกคอลัมน์ในวงถูก "ทำให้พัง" หนึ่งครั้ง */
    private static void ruinRing(ServerWorld w, Vec3d c, double r0, double r1) {
        int cx = (int) Math.floor(c.x), cz = (int) Math.floor(c.z);
        int ir = (int) Math.ceil(r1) + 1;
        double a2 = r0 * r0, b2 = r1 * r1;
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int dx = -ir; dx <= ir; dx++) {
            for (int dz = -ir; dz <= ir; dz++) {
                double d2 = dx * dx + dz * dz;
                if (d2 < a2 || d2 >= b2) continue;
                ruinColumn(w, cx + dx, cz + dz, 1.0, m);
            }
        }
    }

    private static final int RUIN_FLAGS = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;

    private static void setAir(ServerWorld w, BlockPos pos) {
        w.setBlockState(pos, Blocks.AIR.getDefaultState(), RUIN_FLAGS);
    }

    /**
     * ทำลายหนึ่งคอลัมน์ตามความรุนแรง sev (0..1): ใบไม้หาย พืชเหี่ยว (บางส่วนเป็นพุ่มไม้แห้ง) หญ้า→ดินแห้ง
     * ลำต้นหักปลาย สิ่งปลูกสร้างพังจากยอดลงมาเป็นท่อน ๆ (เหลือเศษหิน/อิฐแตกร้าว) — ไม่แตะบล็อกที่มี BlockEntity
     * (หีบ เตา ป้าย ฯลฯ) ไม่แตะ bedrock และไม่ดรอปไอเท็ม
     */
    private static void ruinColumn(ServerWorld w, int x, int z, double sev, BlockPos.Mutable m) {
        if (!w.isChunkLoaded(x >> 4, z >> 4)) return;
        final int bottom = w.getBottomY();
        int y = w.getTopY(Heightmap.Type.WORLD_SURFACE, x, z) - 1;
        boolean bush = false;
        for (int guard = 0; guard < 48 && y > bottom + 1; guard++) {
            m.set(x, y, z);
            BlockState st = w.getBlockState(m);
            if (st.isAir()) {
                y--;
                continue;
            }
            int k = ruinKind(st);
            if (k == K_LEAF) {
                setAir(w, m);
                y--;
                continue;
            }
            if (k == K_PLANT) {
                if (RNG.nextInt(100) < 16) bush = true;
                setAir(w, m);
                y--;
                continue;
            }
            if (k == K_LOG) {
                // ลำต้นที่โผล่ขึ้นมา: ทยอยหักปลายทีละท่อน
                if (!st.hasBlockEntity() && st.getHardness(w, m) >= 0 && RNG.nextDouble() < 0.4 * sev) setAir(w, m);
                return;
            }
            if (k == K_GROUND) {
                BlockState dead = (RNG.nextInt(100) < 70 ? Blocks.COARSE_DIRT : Blocks.DIRT).getDefaultState();
                w.setBlockState(m, dead, RUIN_FLAGS);
                if (bush) {
                    m.set(x, y + 1, z);
                    if (w.getBlockState(m).isAir()) w.setBlockState(m, Blocks.DEAD_BUSH.getDefaultState(), RUIN_FLAGS);
                }
                return;
            }
            if (k == K_STRUCT) {
                collapseStack(w, x, z, y, sev, m);
                return;
            }
            // ธรรมชาติอื่น ๆ: ทราย/ดินที่ว่างอยู่ใต้พืชที่เหี่ยวได้พุ่มไม้แห้งบ้าง ที่เหลือคงเดิม
            if (bush && (st.isOf(Blocks.SAND) || st.isOf(Blocks.RED_SAND) || st.isOf(Blocks.DIRT) || st.isOf(Blocks.COARSE_DIRT))) {
                m.set(x, y + 1, z);
                if (w.getBlockState(m).isAir()) w.setBlockState(m, Blocks.DEAD_BUSH.getDefaultState(), RUIN_FLAGS);
            }
            return;
        }
    }

    /** สิ่งปลูกสร้างบนยอดคอลัมน์ y: รื้อท่อนบนสุดลงมา 1..(1+4*sev) บล็อก แล้วทิ้งเศษซาก/ทำให้อิฐแตกร้าว */
    private static void collapseStack(ServerWorld w, int x, int z, int y, double sev, BlockPos.Mutable m) {
        final int bottom = w.getBottomY();
        int maxRemove = 1 + RNG.nextInt(1 + (int) Math.round(sev * 4));
        int removed = 0, lowest = y;
        while (y > bottom + 1 && removed < maxRemove) {
            m.set(x, y, z);
            BlockState s2 = w.getBlockState(m);
            if (s2.isAir()) break;
            if (ruinKind(s2) != K_STRUCT || s2.hasBlockEntity() || s2.getHardness(w, m) < 0) break;
            setAir(w, m);
            lowest = y;
            removed++;
            y--;
        }
        if (removed > 0) {
            m.set(x, lowest - 1, z);
            boolean solidBelow = w.getBlockState(m).isSolidBlock(w, m);
            if (solidBelow && RNG.nextInt(5) == 0) {
                m.set(x, lowest, z);
                w.setBlockState(m, (RNG.nextBoolean() ? Blocks.COBBLESTONE : Blocks.GRAVEL).getDefaultState(), RUIN_FLAGS);
            }
        } else {
            m.set(x, y, z);
            BlockState s3 = w.getBlockState(m);
            Block cracked = CRACKED.get(s3.getBlock());
            if (cracked != null && RNG.nextInt(100) < 45) w.setBlockState(m, cracked.getDefaultState(), RUIN_FLAGS);
        }
    }

    // ------------------------------------------------------------------ K กระบี่เบิกจักรพรรดิไค · ทะเลโลหิต
    //  ไม่ทำลายบล็อก: ทะเลเลือดเป็นภาพฝั่ง client — ฝั่ง server คือสนามดูดเลือด (ดาเมจ + หน่วง + ผู้ร่ายฟื้นเลือดตามดาเมจ)

    private static void beginBlood(ServerPlayerEntity p) {
        Run r = newRun(p, WuyouTimeline.BLOOD);
        r.aim = r.start;
        register(p, r);
        sound(p.getServerWorld(), p.getPos().add(0, 1.2, 0), ModSounds.SW_CHARGE, 14f, 0.6f);
    }

    private static void tickBlood(ServerWorld w, ServerPlayerEntity p, Run r) {
        AscensionConfig cfg = AscensionConfig.get();
        int t = r.t;
        double R = cfg.wuyouBloodRadius;
        int open = WuyouTimeline.BLOOD_OPEN, floodEnd = WuyouTimeline.bloodFloodEnd(), holdEnd = WuyouTimeline.bloodHoldEnd();
        if (t % 5 == 1) p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 12, 3, false, false, false));
        p.fallDistance = 0;
        if (t == open) {
            sound(w, r.start, ModSounds.SW_SLAM, 28f, 0.55f);
            sound(w, r.start, ModSounds.SW_RIFT, 30f, 0.6f);
        }
        if (t == floodEnd) sound(w, r.start, ModSounds.SW_STORM, 22f, 0.5f);
        if (t > open && t <= floodEnd && t % 4 == 0) {
            double a = RNG.nextDouble() * Math.PI * 2, rr = WuyouTimeline.bloodSea(t, R);
            sound(w, r.start.add(Math.cos(a) * rr, 0, Math.sin(a) * rr), ModSounds.SW_HIT, 9f, 0.35f + RNG.nextFloat() * 0.25f);
        }
        // ถูกดูดเลือด: ทุก 1 วินาที สิ่งมีชีวิตที่อยู่ในทะเล (ใกล้ผิวน้ำหรือต่ำกว่า) เสียเลือด + เดินหนืด; ผู้ร่ายฟื้นเลือดตามดาเมจ
        if (t > open + 8 && t < holdEnd && t % 20 == 0) {
            double rad = Math.max(2.0, WuyouTimeline.bloodSea(t, R));
            Box box = new Box(r.start.x - rad, r.start.y - 64, r.start.z - rad, r.start.x + rad, r.start.y + 3.5, r.start.z + rad);
            float healed = 0f;
            for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, box, x -> valid(p, x))) {
                double dx = e.getX() - r.start.x, dz = e.getZ() - r.start.z;
                if (dx * dx + dz * dz > rad * rad) continue;
                float before = e.getHealth();
                e.damage(w.getDamageSources().indirectMagic(p, p), cfg.wuyouBloodDamage);
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 40, 2, false, false, true));
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 40, 0, false, false, true));
                healed += Math.max(0f, before - Math.max(0f, e.getHealth()));
            }
            if (healed > 0f && cfg.wuyouBloodLifesteal > 0f && p.isAlive()) p.heal(Math.min(8.0f, healed * cfg.wuyouBloodLifesteal));
        }
        if (t >= WuyouTimeline.bloodEnd()) finish(p, r, cfg.wuyouBloodCooldownTicks);
    }

    // ------------------------------------------------------------------ จบสกิล

    /** จบสกิล (cooldown = ticks ที่จะตั้ง ถ้า > 0) */
    private static void finish(ServerPlayerEntity p, Run r, int cooldown) {
        endRun(p, r, cooldown);
    }

    private static void endRun(ServerPlayerEntity p, Run known, int cooldown) {
        Run r = ACTIVE.remove(p.getUuid());
        if (r == null) return;
        if (r.kind == WuyouTimeline.RIDE) {
            PlayerAbilities ab = p.getAbilities();
            ab.allowFlying = r.wasAllow;
            ab.flying = r.wasAllow && r.wasFlying && !p.isOnGround();
            p.sendAbilitiesUpdate();
            p.fallDistance = 0;
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 160, 0, false, false, false));
        }
        PacketByteBuf b = PacketByteBufs.create();
        b.writeUuid(p.getUuid());
        b.writeByte(r.kind);
        for (ServerPlayerEntity t : audience(p)) ServerPlayNetworking.send(t, Net.SW_END, PacketByteBufs.copy(b));
        setCooldown(p, r.kind, cooldown);
    }

    /** ออกเกม: เก็บกวาด */
    public static void abort(ServerPlayerEntity p) {
        endRun(p, null, 0);
        MODE.remove(p.getUuid());
        STANCE.remove(p.getUuid());
        CD.remove(p.getUuid());
    }

    // ------------------------------------------------------------------ ตัวช่วย

    private static boolean finite(Vec3d v) {
        return Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z);
    }

    /** ตรวจจุดเล็งจาก client: ไม่ finite = เล็งไปข้างหน้า 30 บล็อก, ไกลเกินถูกตัด, ground=true ปรับความสูงเป็นผิวถ้าถูกตัด/ไม่มี */
    private static Vec3d sanitizeAim(ServerPlayerEntity p, Vec3d aim, double maxRange, boolean ground) {
        ServerWorld w = p.getServerWorld();
        Vec3d pos = p.getPos();
        boolean adjusted = false;
        if (aim == null || !finite(aim)) {
            Vec3d look = p.getRotationVec(1.0f);
            Vec3d flat = new Vec3d(look.x, 0, look.z);
            flat = flat.lengthSquared() < 1.0e-4 ? new Vec3d(0, 0, 1) : flat.normalize();
            aim = new Vec3d(pos.x + flat.x * 30, pos.y, pos.z + flat.z * 30);
            adjusted = true;
        }
        Vec3d d = aim.subtract(pos);
        double hd = Math.hypot(d.x, d.z);
        if (hd > maxRange) {
            aim = new Vec3d(pos.x + d.x * maxRange / hd, aim.y, pos.z + d.z * maxRange / hd);
            adjusted = true;
        }
        int bx = (int) Math.floor(aim.x), bz = (int) Math.floor(aim.z);
        if (ground && adjusted && w.isChunkLoaded(bx >> 4, bz >> 4)) {
            aim = new Vec3d(aim.x, w.getTopY(Heightmap.Type.MOTION_BLOCKING, bx, bz), aim.z);
        }
        return new Vec3d(aim.x, MathHelper.clamp(aim.y, w.getBottomY(), w.getTopY()), aim.z);
    }

    public static boolean valid(ServerPlayerEntity caster, LivingEntity e) {
        if (!e.isAlive() || e == caster || e instanceof ArmorStandEntity) return false;
        if (e instanceof PlayerEntity && !AscensionConfig.get().wuyouHitPlayers) return false;
        return !(e instanceof TameableEntity te && te.isOwner(caster));
    }

    private static void aoe(ServerWorld w, ServerPlayerEntity caster, Vec3d c, double r, double below, double above, float dmg, double kb, double up) {
        Box box = new Box(c.x - r, c.y - below, c.z - r, c.x + r, c.y + above, c.z + r);
        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, box, x -> valid(caster, x))) {
            double dx = e.getX() - c.x, dz = e.getZ() - c.z;
            if (dx * dx + dz * dz > r * r) continue;
            e.damage(w.getDamageSources().indirectMagic(caster, caster), dmg);
            if (kb > 0) e.takeKnockback(kb, -dx, -dz);
            if (up > 0) {
                e.addVelocity(0, up, 0);
                e.velocityModified = true;
            }
        }
    }

    /** หลุมกลมเล็กๆ บนพื้น (ไม่ทำลาย bedrock) */
    private static void crater(ServerWorld w, double cx, double cy, double cz, double r) {
        BlockPos.Mutable m = new BlockPos.Mutable();
        BlockState air = Blocks.AIR.getDefaultState();
        int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
        int ir = (int) Math.ceil(r);
        for (int dx = -ir; dx <= ir; dx++) {
            for (int dy = -ir; dy <= ir; dy++) {
                for (int dz = -ir; dz <= ir; dz++) {
                    if (dx * dx + dy * dy + dz * dz > r * r) continue;
                    int x = (int) Math.floor(cx) + dx, y = (int) Math.floor(cy) + dy, z = (int) Math.floor(cz) + dz;
                    if (y <= w.getBottomY() || !w.isChunkLoaded(x >> 4, z >> 4)) continue;
                    m.set(x, y, z);
                    BlockState s = w.getBlockState(m);
                    if (s.isAir() || s.getHardness(w, m) < 0) continue;
                    w.setBlockState(m, air, flags);
                }
            }
        }
    }

    private static void sound(ServerWorld w, Vec3d at, SoundEvent s, float vol, float pitch) {
        w.playSound(null, at.x, at.y, at.z, s, SoundCategory.MASTER, vol, pitch);
    }

    private static void writeVec(PacketByteBuf buf, Vec3d v) {
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }

    private static List<ServerPlayerEntity> audience(ServerPlayerEntity p) {
        Set<ServerPlayerEntity> s = new HashSet<>(PlayerLookup.around(p.getServerWorld(), p.getPos(), 400.0));
        s.add(p);
        return new ArrayList<>(s);
    }

    private static void sendStart(ServerPlayerEntity p, Run r) {
        for (ServerPlayerEntity t : audience(p)) {
            PacketByteBuf b = PacketByteBufs.create();
            b.writeUuid(p.getUuid());
            b.writeByte(r.kind);
            writeVec(b, r.start);
            writeVec(b, r.dir);
            writeVec(b, r.aim);
            b.writeInt(r.entityId);
            ServerPlayNetworking.send(t, Net.SW_START, b);
        }
    }

    private static void sendEvent(ServerPlayerEntity p, int kind, int ev, Vec3d v, int extra) {
        for (ServerPlayerEntity t : audience(p)) {
            PacketByteBuf b = PacketByteBufs.create();
            b.writeUuid(p.getUuid());
            b.writeByte(kind);
            b.writeByte(ev);
            writeVec(b, v == null ? Vec3d.ZERO : v);
            b.writeInt(extra);
            ServerPlayNetworking.send(t, Net.SW_EVENT, b);
        }
    }
}
