package dev.ascension.rings.ability;

import dev.ascension.rings.AscensionConfig;
import dev.ascension.rings.Cultivation;
import dev.ascension.rings.CultTimeline;
import dev.ascension.rings.ModSounds;
import dev.ascension.rings.network.Net;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.s2c.play.StopSoundS2CPacket;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * ระบบบำเพ็ญเพียร ฝั่ง server: กด O นั่งสมาธิบรรลุขั้นหยวนอิง (ครั้งเดียวต่อผู้เล่น)
 * ผ่านแล้วถึงจะเรียกกระบี่/ใช้เก้าก้าวได้ — ขั้นเก็บเป็นแท็กของผู้เล่น (ดู {@link Cultivation})
 */
public final class CultivationServer {
    private static final double RADIUS = 360.0; // ผู้เล่นในระยะนี้เห็นต้นไม้ออร่าบนฟ้า

    private static final class Run {
        int ticks;
        Vec3d pos;
        float yaw;
        RegistryKey<World> dim;
        boolean addedResistance;
        boolean granted;
    }

    private static final Map<UUID, Run> RUNS = new HashMap<>();

    private CultivationServer() {}

    public static boolean isActive(UUID id) {
        return RUNS.containsKey(id);
    }

    // ------------------------------------------------------------------ ปุ่ม O / คำสั่ง

    public static void press(ServerPlayerEntity p) {
        UUID id = p.getUuid();
        Run r = RUNS.get(id);
        if (r != null) {
            // กดซ้ำระหว่างคัทซีน = ข้ามฉาก (หลังผ่านช่วงต้น)
            if (r.ticks >= CultTimeline.SKIP_AFTER) finish(p, r, true, true);
            return;
        }
        if (!p.isAlive() || p.isSpectator()) return;
        if (!AscensionConfig.get().requireYuanYing) {
            p.sendMessage(Text.translatable("message.ascension_rings.cu_not_required").formatted(Formatting.GRAY), true);
            return;
        }
        if (Cultivation.stored(p) >= Cultivation.YUAN_YING) {
            p.sendMessage(Text.translatable("message.ascension_rings.cu_already").formatted(Formatting.GOLD), true);
            return;
        }
        if (WuyouServer.isActive(id) || NineStepServer.isActive(id)) return;
        if (!p.isOnGround() || p.hasVehicle() || p.isTouchingWater() || p.isInLava() || p.isFallFlying() || p.isSleeping()) {
            p.sendMessage(Text.translatable("message.ascension_rings.cu_ground").formatted(Formatting.YELLOW), true);
            return;
        }
        begin(p);
    }

    /** /cultivation replay: เล่นคัทซีนซ้ำเพื่อดู/ทดสอบ (ไม่ต้องรีเซ็ตขั้นก่อน) */
    public static void replay(ServerPlayerEntity p) {
        if (RUNS.containsKey(p.getUuid()) || !p.isAlive() || p.isSpectator()) return;
        if (NineStepServer.isActive(p.getUuid()) || WuyouServer.isActive(p.getUuid())) return;
        if (!p.isOnGround() || p.hasVehicle() || p.isTouchingWater() || p.isInLava() || p.isFallFlying() || p.isSleeping()) {
            p.sendMessage(Text.translatable("message.ascension_rings.cu_ground").formatted(Formatting.YELLOW), true);
            return;
        }
        begin(p);
    }

    private static void begin(ServerPlayerEntity p) {
        if (WuyouServer.isMode(p.getUuid())) WuyouServer.setMode(p, false); // เก็บกระบี่ก่อนนั่งสมาธิ
        Run r = new Run();
        r.pos = p.getPos();
        r.yaw = p.getYaw();
        r.dim = p.getWorld().getRegistryKey();
        if (!p.hasStatusEffect(StatusEffects.RESISTANCE)) {
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, CultTimeline.TOTAL + 60, 4, false, false, false));
            r.addedResistance = true;
        }
        p.setVelocity(Vec3d.ZERO);
        RUNS.put(p.getUuid(), r);
        broadcast(p, Net.CU_START, b -> {
            b.writeUuid(p.getUuid());
            b.writeDouble(r.pos.x);
            b.writeDouble(r.pos.y);
            b.writeDouble(r.pos.z);
            b.writeFloat(r.yaw);
        });
        sound(p, r, ModSounds.CU_GATHER, 6.0f, 1.0f);
    }

    /** /cultivation grant: ได้ขั้นทันทีไม่มีฉาก (ไว้ทดสอบ/แอดมิน) */
    public static void grantInstant(ServerPlayerEntity p) {
        Run r = RUNS.remove(p.getUuid());
        if (r != null) {
            broadcast(p, Net.CU_END, b -> {
                b.writeUuid(p.getUuid());
                b.writeBoolean(false);
            });
            release(p, r);
        }
        Cultivation.set(p, Cultivation.YUAN_YING);
        syncTo(p);
        p.sendMessage(Text.translatable("message.ascension_rings.cu_done").formatted(Formatting.AQUA), true);
    }

    /** /cultivation reset: กลับเป็นปุถุชน เก็บกระบี่ทิ้ง */
    public static void reset(ServerPlayerEntity p) {
        abort(p);
        WuyouServer.setMode(p, false);
        Cultivation.set(p, Cultivation.NONE);
        syncTo(p);
        p.sendMessage(Text.translatable("message.ascension_rings.cu_reset").formatted(Formatting.GRAY), true);
    }

    // ------------------------------------------------------------------ tick

    public static void tick(MinecraftServer server) {
        if (RUNS.isEmpty()) return;
        Iterator<Map.Entry<UUID, Run>> it = RUNS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Run> e = it.next();
            Run r = e.getValue();
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(e.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            if (!p.isAlive() || p.isRemoved() || p.getWorld().getRegistryKey() != r.dim
                    || p.getPos().squaredDistanceTo(r.pos) > 9.0) {
                it.remove();
                cancelRun(p, r);
                continue;
            }
            r.ticks++;
            if (r.ticks < CultTimeline.AWAKEN) {
                // ล็อกตัวให้นิ่ง (กันถูกดัน/ตกจากแรงอื่น)
                p.setVelocity(0, Math.min(0, p.getVelocity().y), 0);
            }
            events(p, r);
            if (r.ticks >= CultTimeline.TOTAL) {
                it.remove();
                finish(p, r, false, false);
            }
        }
    }

    private static void events(ServerPlayerEntity p, Run r) {
        int t = r.ticks;
        if (t == CultTimeline.AWAKEN) sound(p, r, ModSounds.CU_AWAKEN, 8.0f, 1.0f);
        if (t == CultTimeline.GRANT_AT && !r.granted) {
            r.granted = true;
            Cultivation.set(p, Cultivation.YUAN_YING);
            syncTo(p);
        }
        if (t == CultTimeline.ASCEND) sound(p, r, ModSounds.CU_ASCEND, 14.0f, 1.0f);
        if (t == CultTimeline.ASCEND + 78) sound(p, r, ModSounds.CU_THUNDER, 16.0f, 0.9f);
        if (t == CultTimeline.TREE_FULL) sound(p, r, ModSounds.CU_THUNDER, 16.0f, 0.75f);
        if (t == CultTimeline.FADE - 20) sound(p, r, ModSounds.CU_DONE, 6.0f, 1.0f);
    }

    // ------------------------------------------------------------------ จบ/ยกเลิก

    /** early = ข้ามฉาก (ให้ client เฟดออกเร็ว ๆ และหยุดเสียงที่ค้างอยู่) */
    private static void finish(ServerPlayerEntity p, Run r, boolean early, boolean removeFromMap) {
        if (removeFromMap) RUNS.remove(p.getUuid());
        if (!r.granted) {
            r.granted = true;
            Cultivation.set(p, Cultivation.YUAN_YING);
            syncTo(p);
        }
        release(p, r);
        broadcast(p, Net.CU_END, b -> {
            b.writeUuid(p.getUuid());
            b.writeBoolean(true);
        });
        if (early) stopSounds(p);
        p.sendMessage(Text.translatable("message.ascension_rings.cu_done").formatted(Formatting.AQUA), true);
    }

    private static void cancelRun(ServerPlayerEntity p, Run r) {
        release(p, r);
        stopSounds(p);
        broadcast(p, Net.CU_END, b -> {
            b.writeUuid(p.getUuid());
            b.writeBoolean(r.granted);
        });
        if (!r.granted) p.sendMessage(Text.translatable("message.ascension_rings.cu_broken").formatted(Formatting.RED), true);
    }

    private static void release(ServerPlayerEntity p, Run r) {
        if (r.addedResistance) p.removeStatusEffect(StatusEffects.RESISTANCE);
        r.addedResistance = false;
    }

    /** ออกจากเกม/ตาย/สั่งรีเซ็ต */
    public static void abort(ServerPlayerEntity p) {
        Run r = RUNS.remove(p.getUuid());
        if (r != null) cancelRun(p, r);
    }

    // ------------------------------------------------------------------ sync

    /** บอก client ของผู้เล่นเองว่าตอนนี้ขั้นอะไร (ใช้ล็อก/ปลดล็อกปุ่มสกิลและ HUD) */
    public static void syncTo(ServerPlayerEntity p) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeByte(Cultivation.effective(p));
        ServerPlayNetworking.send(p, Net.CU_SYNC, b);
    }

    /** ผู้เล่นเพิ่งเข้าเกม: ส่งขั้นของตัวเอง + คัทซีนของคนอื่นที่กำลังเล่นอยู่ (ถ้ามี) */
    public static void onJoin(ServerPlayerEntity p, MinecraftServer server) {
        syncTo(p);
        for (Map.Entry<UUID, Run> e : RUNS.entrySet()) {
            ServerPlayerEntity o = server.getPlayerManager().getPlayer(e.getKey());
            if (o == null || o == p || o.getWorld().getRegistryKey() != p.getWorld().getRegistryKey()) continue;
            Run r = e.getValue();
            PacketByteBuf b = PacketByteBufs.create();
            b.writeUuid(o.getUuid());
            b.writeDouble(r.pos.x);
            b.writeDouble(r.pos.y);
            b.writeDouble(r.pos.z);
            b.writeFloat(r.yaw);
            ServerPlayNetworking.send(p, Net.CU_START, b);
        }
    }

    // ------------------------------------------------------------------ ตัวช่วย

    private static void broadcast(ServerPlayerEntity src, net.minecraft.util.Identifier id, Consumer<PacketByteBuf> writer) {
        ServerWorld w = src.getServerWorld();
        for (ServerPlayerEntity o : w.getPlayers()) {
            if (o != src && o.squaredDistanceTo(src) > RADIUS * RADIUS) continue;
            PacketByteBuf b = PacketByteBufs.create();
            writer.accept(b);
            ServerPlayNetworking.send(o, id, b);
        }
    }

    private static void sound(ServerPlayerEntity p, Run r, SoundEvent ev, float vol, float pitch) {
        p.getServerWorld().playSound(null, r.pos.x, r.pos.y + 1.0, r.pos.z, ev, SoundCategory.PLAYERS, vol, pitch);
    }

    private static void stopSounds(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        SoundEvent[] all = {ModSounds.CU_GATHER, ModSounds.CU_AWAKEN, ModSounds.CU_ASCEND, ModSounds.CU_THUNDER, ModSounds.CU_DONE};
        for (ServerPlayerEntity o : w.getPlayers()) {
            if (o != p && o.squaredDistanceTo(p) > RADIUS * RADIUS) continue;
            for (SoundEvent s : all) o.networkHandler.sendPacket(new StopSoundS2CPacket(s.getId(), SoundCategory.PLAYERS));
        }
    }
}
