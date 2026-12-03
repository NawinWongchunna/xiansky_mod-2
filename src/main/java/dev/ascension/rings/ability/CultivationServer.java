package dev.ascension.rings.ability;

import dev.ascension.rings.AscensionConfig;
import dev.ascension.rings.Cultivation;
import dev.ascension.rings.CultTimeline;
import dev.ascension.rings.ModSounds;
import dev.ascension.rings.network.Net;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CropBlock;
import net.minecraft.block.PropaguleBlock;
import net.minecraft.block.SaplingBlock;
import net.minecraft.block.TallPlantBlock;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.s2c.play.StopSoundS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * ระบบบำเพ็ญเพียร ฝั่ง server: กด O นั่งสมาธิบรรลุขั้นหยวนอิง (ครั้งเดียวต่อผู้เล่น)
 * ผ่านแล้วถึงจะเรียกกระบี่/ใช้เก้าก้าวได้ — ขั้นเก็บเป็นแท็กของผู้เล่น (ดู {@link Cultivation})
 *
 * สองด่าน (ดูรายละเอียดเวลาใน {@link CultTimeline}):
 *   ด่าน 1: กด O → นั่งสมาธิรวบรวมพลังธรรมชาติ (ไม่จำกัดเวลา จนกด O ซ้ำ หรือครบ cultGatherMaxTicks)
 *   ด่าน 2: ลอยตัว → ลูกแก้วเขียว/แดงประสาน → ได้ขั้นหยวนอิง → ออร่าระเบิดผลักคนรอบตัว → ต้นไม้ใบหญ้าโตเต็มที่
 *           → คลื่นกระบี่แหวกเมฆ → จบ
 * Shift+O ระหว่างฉาก = ข้ามฉาก (ได้ขั้นทันที)
 */
public final class CultivationServer {
    private static final double RADIUS = 360.0; // ผู้เล่นในระยะนี้เห็นต้นไม้ออร่าบนฟ้า
    private static final Random RNG = new Random();

    private static final class Run {
        /** tick นับตั้งแต่เริ่ม (นับต่อเนื่องทั้งสองด่าน) */
        int ticks;
        /** tick นับตั้งแต่เข้าด่าน 2 (-1 = ยังอยู่ด่าน 1) */
        int u = -1;
        Vec3d pos;
        float yaw;
        RegistryKey<World> dim;
        boolean addedResistance;
        boolean granted;
        /** รัศมีคลื่นชีวิตที่ปลูกไปแล้ว (บล็อก) */
        double growDone;
        int newTrees;
    }

    private static final Map<UUID, Run> RUNS = new HashMap<>();

    private static final Block[] FLOWERS = {
            Blocks.DANDELION, Blocks.POPPY, Blocks.AZURE_BLUET, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.ALLIUM
    };

    private CultivationServer() {}

    public static boolean isActive(UUID id) {
        return RUNS.containsKey(id);
    }

    // ------------------------------------------------------------------ ปุ่ม O / คำสั่ง

    /** skip = กด Shift+O (ข้ามฉากแล้วได้ขั้นทันที) */
    public static void press(ServerPlayerEntity p, boolean skip) {
        UUID id = p.getUuid();
        Run r = RUNS.get(id);
        if (r != null) {
            if (skip) {
                finish(p, r, true, true);
                return;
            }
            // กด O ครั้งที่สอง (หลังรวบรวมพลังพอ) = ทะลวงขั้น เข้าด่าน 2
            if (r.u < 0 && r.ticks >= CultTimeline.GATHER_MIN) advance(p, r);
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
            r.addedResistance = true;
            refreshResistance(p);
        }
        p.setVelocity(Vec3d.ZERO);
        RUNS.put(p.getUuid(), r);
        broadcast(p, Net.CU_START, b -> writeStart(b, p.getUuid(), r));
        sound(p, r, ModSounds.CU_GATHER, 6.0f, 1.0f);
    }

    private static void writeStart(PacketByteBuf b, UUID id, Run r) {
        b.writeUuid(id);
        b.writeDouble(r.pos.x);
        b.writeDouble(r.pos.y);
        b.writeDouble(r.pos.z);
        b.writeFloat(r.yaw);
        b.writeInt(r.ticks);
        b.writeInt(r.u);
    }

    private static void writeAdvance(PacketByteBuf b, UUID id) {
        AscensionConfig c = AscensionConfig.get();
        b.writeUuid(id);
        b.writeFloat(c.cultGrowth ? (float) c.cultGrowthRadius : 0f);
        b.writeFloat(c.cultBlast ? (float) c.cultBlastRadius : 0f);
    }

    /** เข้าด่าน 2: ลอยตัว ลูกแก้วเขียว-แดงประสาน */
    private static void advance(ServerPlayerEntity p, Run r) {
        if (r.u >= 0) return;
        r.u = 0;
        broadcast(p, Net.CU_ADVANCE, b -> writeAdvance(b, p.getUuid()));
        stopSound(p, ModSounds.CU_GATHER);
        sound(p, r, ModSounds.CU_ORBS, 8.0f, 1.0f);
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
            stopSounds(p);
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
            // ล็อกตัวให้นิ่ง (กันถูกดัน/ตกจากแรงอื่น) — ตัวละครลอยขึ้นเฉพาะภาพฝั่ง client
            p.setVelocity(0, Math.min(0, p.getVelocity().y), 0);
            if (r.addedResistance && r.ticks % 40 == 0) refreshResistance(p);

            if (r.u < 0) {
                // ด่าน 1: เสียงรวมปราณวนต่อเนื่อง / ครบเวลาสูงสุดแล้วทะลวงเอง
                if (r.ticks % 120 == 0) sound(p, r, ModSounds.CU_GATHER, 6.0f, 1.0f);
                int maxTicks = Math.max(AscensionConfig.get().cultGatherMaxTicks, CultTimeline.GATHER_MIN + 20);
                if (r.ticks >= maxTicks) advance(p, r);
            } else {
                r.u++;
                events(p, r);
                if (r.u >= CultTimeline.TOTAL) {
                    it.remove();
                    finish(p, r, false, false);
                }
            }
        }
    }

    private static void refreshResistance(ServerPlayerEntity p) {
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 80, 4, false, false, false));
    }

    private static void events(ServerPlayerEntity p, Run r) {
        int u = r.u;
        if (u == CultTimeline.FUSE) sound(p, r, ModSounds.CU_AWAKEN, 8.0f, 1.0f);
        if (u == CultTimeline.GRANT_AT && !r.granted) {
            r.granted = true;
            Cultivation.set(p, Cultivation.YUAN_YING);
            syncTo(p);
        }
        if (u == CultTimeline.BURST) {
            sound(p, r, ModSounds.CU_ASCEND, 14.0f, 1.0f);
            blast(p, r);
        }
        if (u == CultTimeline.BURST + 12) sound(p, r, ModSounds.CU_THUNDER, 16.0f, 0.9f);
        if (u == CultTimeline.TREE_FULL) sound(p, r, ModSounds.CU_THUNDER, 16.0f, 0.75f);
        if (u == CultTimeline.DIVE - 6) sound(p, r, ModSounds.CU_DIVE, 6.0f, 1.0f);
        if (u == CultTimeline.GROW_START) sound(p, r, ModSounds.CU_GROWTH, 10.0f, 1.0f);
        if (u >= CultTimeline.GROW_START && u <= CultTimeline.GROW_START + CultTimeline.GROW_DUR + 2) grow(p, r);
        if (u == CultTimeline.SLASH) sound(p, r, ModSounds.CU_SLASH, 16.0f, 1.0f);
        if (u == CultTimeline.FADE - 20) sound(p, r, ModSounds.CU_DONE, 6.0f, 1.0f);
    }

    // ------------------------------------------------------------------ ออร่าระเบิด: คนรอบตัวปลิว (ไม่มีดาเมจ)

    private static void blast(ServerPlayerEntity p, Run r) {
        AscensionConfig cfg = AscensionConfig.get();
        if (!cfg.cultBlast) return;
        double R = Math.max(2.0, cfg.cultBlastRadius);
        ServerWorld w = p.getServerWorld();
        Box box = new Box(r.pos, r.pos).expand(R);
        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, box,
                x -> x != p && x.isAlive() && !x.isSpectator() && !RUNS.containsKey(x.getUuid()))) {
            Vec3d d = e.getPos().subtract(r.pos);
            double dist = d.length();
            if (dist > R) continue;
            double dh = Math.sqrt(d.x * d.x + d.z * d.z);
            double dx, dz;
            if (dh < 0.05) {
                double a = RNG.nextDouble() * Math.PI * 2.0;
                dx = Math.cos(a);
                dz = Math.sin(a);
            } else {
                dx = d.x / dh;
                dz = d.z / dh;
            }
            double k = 1.0 - dist / R;          // 1 = ชิดตัว, 0 = ขอบคลื่น
            double hor = 0.7 + 1.5 * k;
            double up = 0.5 + 0.55 * k;
            e.addVelocity(dx * hor, up, dz * hor);
            e.velocityModified = true;
            // ไม่มีดาเมจ: ชะลอการตกกันเจ็บจากแรงกระแทก
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 200, 0, false, false, true));
        }
    }

    // ------------------------------------------------------------------ คลื่นชีวิต: ต้นไม้ใบหญ้าโตเต็มที่

    private static void grow(ServerPlayerEntity p, Run r) {
        AscensionConfig cfg = AscensionConfig.get();
        if (!cfg.cultGrowth) return;
        double maxR = Math.max(4.0, cfg.cultGrowthRadius);
        double cur = CultTimeline.growRadius(r.u, maxR);
        double prev = r.growDone;
        if (cur <= prev + 0.01) return;
        r.growDone = cur;

        ServerWorld w = p.getServerWorld();
        int cx = (int) Math.floor(r.pos.x), cz = (int) Math.floor(r.pos.z);
        int R = (int) Math.ceil(cur);
        double p2 = prev * prev, c2 = cur * cur;
        int[] budget = {3, 26}; // [ต้นกล้าที่ให้โตต่อ tick, ละอองอนุภาคต่อ tick]
        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                double d2 = (double) dx * dx + (double) dz * dz;
                if (d2 < p2 || d2 >= c2) continue;
                growColumn(w, r, cx + dx, cz + dz, budget);
            }
        }
    }

    private static void growColumn(ServerWorld w, Run r, int x, int z, int[] budget) {
        if (!w.isChunkLoaded(x >> 4, z >> 4)) return;
        int top = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (top <= w.getBottomY() + 1) return;
        BlockPos pos = new BlockPos(x, top, z);
        BlockPos below = pos.down();
        BlockState bs = w.getBlockState(pos);
        BlockState ground = w.getBlockState(below);
        Block b = bs.getBlock();
        boolean changed = false;

        if (b instanceof CropBlock crop) {
            if (!crop.isMature(bs)) {
                w.setBlockState(pos, crop.withAge(crop.getMaxAge()), Block.NOTIFY_ALL);
                changed = true;
            }
        } else if (b instanceof SaplingBlock sap && !(b instanceof PropaguleBlock)) {
            if (budget[0] > 0) {
                budget[0]--;
                growTree(w, pos, sap);
                changed = true;
            }
        } else if (b == Blocks.GRASS || b == Blocks.FERN) {
            if (RNG.nextFloat() < 0.55f && w.getBlockState(pos.up()).isAir()) {
                Block tall = b == Blocks.GRASS ? Blocks.TALL_GRASS : Blocks.LARGE_FERN;
                TallPlantBlock.placeAt(w, tall.getDefaultState(), pos, Block.NOTIFY_ALL);
                changed = true;
            }
        } else if (bs.isAir()) {
            if (ground.isOf(Blocks.DIRT) && RNG.nextFloat() < 0.5f) {
                w.setBlockState(below, Blocks.GRASS_BLOCK.getDefaultState(), Block.NOTIFY_ALL);
                ground = w.getBlockState(below);
                changed = true;
            }
            if (ground.isOf(Blocks.GRASS_BLOCK)) {
                float roll = RNG.nextFloat();
                if (roll < 0.09f) {
                    w.setBlockState(pos, Blocks.GRASS.getDefaultState(), Block.NOTIFY_ALL);
                    changed = true;
                } else if (roll < 0.102f) {
                    w.setBlockState(pos, FLOWERS[RNG.nextInt(FLOWERS.length)].getDefaultState(), Block.NOTIFY_ALL);
                    changed = true;
                } else if (roll < 0.1026f && r.newTrees < 10 && budget[0] > 0) {
                    Block sb = RNG.nextBoolean() ? Blocks.OAK_SAPLING : Blocks.BIRCH_SAPLING;
                    w.setBlockState(pos, sb.getDefaultState(), Block.NOTIFY_ALL);
                    BlockState ns = w.getBlockState(pos);
                    if (ns.getBlock() instanceof SaplingBlock sap2) {
                        budget[0]--;
                        r.newTrees++;
                        growTree(w, pos, sap2);
                    }
                    changed = true;
                }
            }
        }

        if (changed && budget[1] > 0 && RNG.nextInt(3) == 0) {
            budget[1]--;
            w.spawnParticles(ParticleTypes.HAPPY_VILLAGER, x + 0.5, top + 0.4, z + 0.5, 1, 0.3, 0.2, 0.3, 0.0);
        }
    }

    /** ต้นกล้า → ต้นไม้เต็มต้น (เรียก grow สองครั้ง: ครั้งแรกเปลี่ยน STAGE ครั้งที่สองสร้างต้นไม้) */
    private static void growTree(ServerWorld w, BlockPos pos, SaplingBlock sap) {
        BlockState s = w.getBlockState(pos);
        if (!(s.getBlock() instanceof SaplingBlock)) return;
        sap.grow(w, w.random, pos, s);
        BlockState s2 = w.getBlockState(pos);
        if (s2.getBlock() instanceof SaplingBlock sap2) sap2.grow(w, w.random, pos, s2);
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
            writeStart(b, o.getUuid(), r);
            ServerPlayNetworking.send(p, Net.CU_START, b);
            if (r.u >= 0) {
                PacketByteBuf a = PacketByteBufs.create();
                writeAdvance(a, o.getUuid());
                ServerPlayNetworking.send(p, Net.CU_ADVANCE, a);
            }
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

    private static final SoundEvent[] ALL_SOUNDS = {
            ModSounds.CU_GATHER, ModSounds.CU_ORBS, ModSounds.CU_AWAKEN, ModSounds.CU_ASCEND, ModSounds.CU_THUNDER,
            ModSounds.CU_DIVE, ModSounds.CU_GROWTH, ModSounds.CU_SLASH, ModSounds.CU_DONE
    };

    private static void stopSound(ServerPlayerEntity p, SoundEvent s) {
        ServerWorld w = p.getServerWorld();
        for (ServerPlayerEntity o : w.getPlayers()) {
            if (o != p && o.squaredDistanceTo(p) > RADIUS * RADIUS) continue;
            o.networkHandler.sendPacket(new StopSoundS2CPacket(s.getId(), SoundCategory.PLAYERS));
        }
    }

    private static void stopSounds(ServerPlayerEntity p) {
        for (SoundEvent s : ALL_SOUNDS) stopSound(p, s);
    }
}
