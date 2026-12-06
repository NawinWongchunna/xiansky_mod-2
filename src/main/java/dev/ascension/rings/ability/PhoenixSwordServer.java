package dev.ascension.rings.ability;

import dev.ascension.rings.AscensionConfig;
import dev.ascension.rings.Cultivation;
import dev.ascension.rings.ModSounds;
import dev.ascension.rings.PhoenixTimeline;
import dev.ascension.rings.network.Net;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * กระบี่เทพสงครามนรกเพลิงวิหค — กด K (ตอนไม่ได้อยู่ในโหมดกระบี่ L) เหมือนปุ่ม V ที่ใช้ได้เมื่อไม่ได้ถือกระบี่
 *  K ครั้งที่ 1: พื้นร้าว แยกเป็นหลุมลาวา (ขุดบล็อกจริง) ด้ามกระบี่โผล่ ปีกกาง — แล้วรอ
 *  K ครั้งที่ 2: ชักกระบี่พุ่งขึ้นฟ้า กลับหัว ดิ่งปักจุดที่เล็ง (ซัดปลิว/เผา)
 *  คลิกขวาที่กระบี่: เก็บกลับมือ (พื้นคืนสภาพ) แล้วคูลดาวน์ — กระบี่ยังอยู่ในมือ (โหมดกระบี่ในมือ HELD)
 *  โหมดกระบี่ในมือ: เลือกสกิลด้วยปุ่มแถว Z X C … แล้วคลิกซ้ายร่าย (ตอนนี้มี 1 สกิล = นกเพลิงพุ่งชน) กด G = ชัก/เก็บกระบี่เข้าตัว
 * ภาพ/ท่าของกระบี่คำนวณฝั่ง client จากเวลาของเฟส (PhoenixTimeline) — server ดูแลภูมิประเทศ ดาเมจ เสียง และสถานะ
 * โครงสร้างเป็น "ต่อเล่ม" (id ใน PhoenixTimeline) ไว้ให้เพิ่มกระบี่เล่มอื่นโดยไม่แตะระบบเดิม
 */
public final class PhoenixSwordServer {
    private static final class Run {
        final UUID owner;
        final int sword;
        final ServerWorld w;
        int phase = PhoenixTimeline.RISE;
        int t = 0;
        /** RETRIEVE: 0 = เก็บจากหลุม, 1 = เก็บจากจุดปัก */
        int param = 0;
        /** กึ่งกลางหลุม (y = ผิวดิน) และจุดปัก (y = ผิวดิน) */
        Vec3d site, plant;
        int gy, pgy;
        /** ทิศแนวนอนจากหลุมไปหาผู้ร่าย (ให้ใบกระบี่หันหน้าเข้าหาผู้ร่าย) */
        float cdx, cdz;
        int hold = 0;
        int seed;
        /** STRIKE: id ของสิ่งมีชีวิตที่นกบินผ่านชนไปแล้ว (โดนครั้งเดียวต่อรอบ) */
        final Set<Integer> hit = new HashSet<>();
        boolean carve;
        int restoreTotal = 0;
        final GroundEdit edit = new GroundEdit();

        Run(UUID owner, int sword, ServerWorld w) {
            this.owner = owner;
            this.sword = sword;
            this.w = w;
        }
    }

    private static final Map<UUID, Run> RUNS = new HashMap<>();
    /** เวลาโลก (tick) ที่คูลดาวน์ของผู้เล่นหมด */
    private static final Map<UUID, Long> CD = new HashMap<>();
    /** คูลดาวน์สกิลในมือ (นกเพลิงพุ่งชน) */
    private static final Map<UUID, Long> CD_SKILL = new HashMap<>();

    private PhoenixSwordServer() {}

    public static boolean isActive(UUID id) {
        return RUNS.containsKey(id);
    }

    // ------------------------------------------------------------------ รับคำสั่งจากปุ่ม

    /** กดปุ่มสกิลกระบี่ (K): ยังไม่มีกระบี่ = เรียก, กระบี่ลอยค้างในหลุม = พุ่ง/ปัก (aim = จุดที่เล็งตามเมาส์ หรือ null) */
    public static void press(ServerPlayerEntity p, int sword, Vec3d aim) {
        if (sword != PhoenixTimeline.SWORD_PHOENIX || !p.isAlive() || p.isSpectator()) return;
        UUID id = p.getUuid();
        Run cur = RUNS.get(id);
        // กำลังถือกระบี่ในมือ (HELD) = K เรียกกระบี่ลงหลุมได้เลย ส่วนเฟสอื่นของ K = ครั้งที่ 2 (พุ่ง/ปัก) หรือไม่ทำอะไร
        if (cur != null && cur.phase != PhoenixTimeline.HELD) {
            if (cur.phase == PhoenixTimeline.READY) launch(p, cur, aim);
            return;
        }
        // ในโหมดกระบี่ L ปุ่ม K เป็นของทะเลโลหิต
        if (WuyouServer.isMode(id)) return;
        if (!Cultivation.has(p)) {
            p.sendMessage(Text.translatable("message.ascension_rings.need_realm").formatted(Formatting.YELLOW), true);
            return;
        }
        if (CultivationServer.isActive(id) || NineStepServer.isActive(id)) return;
        ServerWorld w = p.getServerWorld();
        Long until = CD.get(id);
        if (until != null && w.getTime() < until) {
            p.sendMessage(Text.translatable("message.ascension_rings.cooldown", (until - w.getTime()) / 20 + 1).formatted(Formatting.RED), true);
            return;
        }
        begin(p, w, aim);
    }

    /** คลิกขวาที่กระบี่: เก็บ (ได้เมื่อกระบี่ลอยค้างในหลุมหรือปักอยู่ และผู้เล่นอยู่ใกล้พอ) */
    public static void retrieve(ServerPlayerEntity p, int sword) {
        if (sword != PhoenixTimeline.SWORD_PHOENIX) return;
        Run r = RUNS.get(p.getUuid());
        if (r == null || (r.phase != PhoenixTimeline.READY && r.phase != PhoenixTimeline.PLANTED)) return;
        if (p.getServerWorld() != r.w) return;
        Vec3d at = r.phase == PhoenixTimeline.PLANTED ? r.plant : r.site;
        if (p.getPos().distanceTo(at) > AscensionConfig.get().phoenixRetrieveReach) return;
        beginRetrieve(r, r.phase == PhoenixTimeline.PLANTED ? 1 : 0);
    }

    // ------------------------------------------------------------------ เริ่ม (K ครั้งที่ 1)

    private static boolean finite(Vec3d v) {
        return Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z);
    }

    private static Vec3d flatLook(ServerPlayerEntity p) {
        Vec3d look = p.getRotationVec(1.0f);
        Vec3d flat = new Vec3d(look.x, 0, look.z);
        return flat.lengthSquared() < 1.0e-4 ? new Vec3d(0, 0, 1) : flat.normalize();
    }

    /** ผิวดิน (y ของหน้าบนบล็อกแข็ง) ที่คอลัมน์ x,z โดยไล่ลงจากใกล้ hint */
    private static int groundY(ServerWorld w, int x, int z, double hint) {
        int top = w.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z);
        int start = (int) Math.min(top, Math.floor(hint) + 3);
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int y = start; y > w.getBottomY() + 8 && y > start - 16; y--) {
            m.set(x, y - 1, z);
            BlockState s = w.getBlockState(m);
            if (!s.getCollisionShape(w, m).isEmpty() && s.getFluidState().isEmpty()) return y;
        }
        return top;
    }

    private static void begin(ServerPlayerEntity p, ServerWorld w, Vec3d aim) {
        AscensionConfig cfg = AscensionConfig.get();
        Vec3d pos = p.getPos();
        Vec3d look = flatLook(p);
        Vec3d tgt = (aim == null || !finite(aim)) ? pos.add(look.multiply(14)) : aim;
        double dx = tgt.x - pos.x, dz = tgt.z - pos.z, hd = Math.hypot(dx, dz);
        if (hd > cfg.phoenixRange) {
            dx *= cfg.phoenixRange / hd;
            dz *= cfg.phoenixRange / hd;
            hd = cfg.phoenixRange;
        }
        // ไกลจากตัวพอ ไม่ให้ผู้ร่ายตกลงหลุมตัวเอง
        double minD = PhoenixTimeline.PIT_R + 3.2;
        if (hd < minD) {
            Vec3d dir = hd < 0.5 ? look : new Vec3d(dx / hd, 0, dz / hd);
            dx = dir.x * minD;
            dz = dir.z * minD;
        }
        int bx = (int) Math.floor(pos.x + dx), bz = (int) Math.floor(pos.z + dz);
        if (!w.isChunkLoaded(bx >> 4, bz >> 4)) return;

        Run r = new Run(p.getUuid(), PhoenixTimeline.SWORD_PHOENIX, w);
        r.gy = groundY(w, bx, bz, tgt.y);
        r.site = new Vec3d(bx + 0.5, r.gy, bz + 0.5);
        r.plant = r.site;
        r.pgy = r.gy;
        Vec3d toCaster = new Vec3d(pos.x - r.site.x, 0, pos.z - r.site.z);
        toCaster = toCaster.lengthSquared() < 1.0e-4 ? look.multiply(-1) : toCaster.normalize();
        r.cdx = (float) toCaster.x;
        r.cdz = (float) toCaster.z;
        r.seed = bx * 73856093 ^ bz * 19349663 ^ r.gy * 83492791;
        r.carve = cfg.destroyBlocks && cfg.phoenixCarve;
        RUNS.put(p.getUuid(), r);
        sendState(r);
    }

    // ------------------------------------------------------------------ tick

    public static void tick(MinecraftServer server) {
        if (RUNS.isEmpty()) return;
        for (Run r : new ArrayList<>(RUNS.values())) {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(r.owner);
            if (p == null) {
                finish(r, false);
                continue;
            }
            r.t++;
            switch (r.phase) {
                case PhoenixTimeline.RISE -> tickRise(r, p);
                case PhoenixTimeline.READY -> tickReady(r, p);
                case PhoenixTimeline.LAUNCH -> tickLaunch(r, p);
                case PhoenixTimeline.PLANTED -> tickPlanted(r, p);
                case PhoenixTimeline.RETRIEVE -> tickRetrieve(r, p);
                case PhoenixTimeline.HELD -> tickHeld(r, p);
                case PhoenixTimeline.STRIKE -> tickStrike(r, p);
                case PhoenixTimeline.STOW -> tickStow(r);
                default -> { }
            }
        }
    }

    private static void tickRise(Run r, ServerPlayerEntity p) {
        int t = r.t;
        if (t == 1) sound(r.w, r.site, ModSounds.PHX_CRACK, 4.0f, 1.0f);
        if (t == PhoenixTimeline.DIG_SOUND_AT) sound(r.w, r.site, ModSounds.PHX_DIG, 5.0f, 1.0f);
        if (t == PhoenixTimeline.RISE_SOUND_AT) sound(r.w, r.site, ModSounds.PHX_RISE, 4.0f, 1.0f);
        if (t == PhoenixTimeline.DIG_START) splitBlast(r, p);
        // ขุดบล็อกจริงทีละก้อนตามตารางเวลา (client คำนวณตารางเดียวกันเพื่อให้เศษดิน/ฝุ่นออกจากบล็อกที่หายไปจริง)
        if (r.carve && t >= PhoenixTimeline.DIG_START && t <= PhoenixTimeline.DIG_END) digStep(r, t);
        if (r.carve && AscensionConfig.get().phoenixPitRim && t >= PhoenixTimeline.DIG_START && t <= PhoenixTimeline.DIG_END + 12) rimStep(r, t);
        if (t >= PhoenixTimeline.RISE_TOTAL) {
            r.phase = PhoenixTimeline.READY;
            r.t = 0;
            sendState(r);
        }
    }

    private static void tickReady(Run r, ServerPlayerEntity p) {
        r.hold++;
        if (r.t == 24 || (r.t > 24 && (r.t - 24) % PhoenixTimeline.BURN_PERIOD == 0)) {
            sound(r.w, r.site, ModSounds.PHX_BURN, 2.0f, 1.0f);
        }
        if (!p.isAlive() || r.hold > AscensionConfig.get().phoenixHoldTicks) beginRetrieve(r, 0);
    }

    private static void tickLaunch(Run r, ServerPlayerEntity p) {
        int t = r.t;
        if (t == 1) sound(r.w, r.site, ModSounds.PHX_LAUNCH, 4.0f, 1.0f);
        if (t == PhoenixTimeline.PLUNGE_SOUND_AT) sound(r.w, r.plant, ModSounds.PHX_PLUNGE, 5.0f, 1.0f);
        if (t >= PhoenixTimeline.IMPACT) impact(r, p);
    }

    private static void tickPlanted(Run r, ServerPlayerEntity p) {
        r.hold++;
        int t = r.t;
        if (t == PhoenixTimeline.BURN_FIRST || (t > PhoenixTimeline.BURN_FIRST && (t - PhoenixTimeline.BURN_FIRST) % PhoenixTimeline.BURN_PERIOD == 0)) {
            sound(r.w, r.plant, ModSounds.PHX_BURN, 2.5f, 1.0f);
        }
        if (AscensionConfig.get().phoenixAura && t % 10 == 0) aura(r, p);
        if (!p.isAlive() || t > AscensionConfig.get().phoenixPlantedTicks) beginRetrieve(r, 1);
    }

    private static void tickRetrieve(Run r, ServerPlayerEntity p) {
        int t = r.t;
        if (t == 1) sound(r.w, r.param == 1 ? r.plant : r.site, ModSounds.PHX_RETRIEVE, 3.0f, 1.0f);
        if (t >= PhoenixTimeline.RETRIEVE_RESTORE_START && r.restoreTotal > 0) {
            int span = Math.max(1, PhoenixTimeline.RETRIEVE_TOTAL - PhoenixTimeline.RETRIEVE_RESTORE_START - 4);
            r.edit.restore(r.w, Math.max(2, (int) Math.ceil(r.restoreTotal / (double) span)));
        }
        if (t >= PhoenixTimeline.RETRIEVE_TOTAL) {
            // เก็บเสร็จ: กระบี่อยู่ในมือ (โหมดกระบี่ในมือ) — ถ้าผู้เล่นตาย/ย้ายมิติ/อยู่ในโหมดอื่น ให้จบเลย
            if (!p.isAlive() || p.getServerWorld() != r.w || WuyouServer.isMode(r.owner) || CultivationServer.isActive(r.owner)) finish(r, true);
            else toHeld(r, p, true);
        }
    }

    // ------------------------------------------------------------------ โหมดกระบี่ในมือ

    private static void heldAnchor(Run r, ServerPlayerEntity p) {
        r.site = p.getPos();
        r.plant = r.site;
        Vec3d look = flatLook(p);
        r.cdx = (float) look.x;
        r.cdz = (float) look.z;
    }

    /** ปุ่ม G: ยังไม่มีกระบี่ = ชักกระบี่เข้ามือ, ถืออยู่ = เก็บเข้าตัว */
    public static void toggle(ServerPlayerEntity p, int sword) {
        if (sword != PhoenixTimeline.SWORD_PHOENIX || !p.isAlive() || p.isSpectator()) return;
        UUID id = p.getUuid();
        Run cur = RUNS.get(id);
        if (cur == null) {
            draw(p);
            return;
        }
        if (cur.phase == PhoenixTimeline.HELD && cur.t > 8) beginStow(cur);
    }

    private static void draw(ServerPlayerEntity p) {
        UUID id = p.getUuid();
        if (WuyouServer.isMode(id)) return;
        if (!Cultivation.has(p)) {
            p.sendMessage(Text.translatable("message.ascension_rings.need_realm").formatted(Formatting.YELLOW), true);
            return;
        }
        if (CultivationServer.isActive(id) || NineStepServer.isActive(id)) return;
        Run r = new Run(id, PhoenixTimeline.SWORD_PHOENIX, p.getServerWorld());
        r.phase = PhoenixTimeline.HELD;
        r.t = 0;
        r.seed = (int) (id.getLeastSignificantBits() ^ r.w.getTime());
        heldAnchor(r, p);
        RUNS.put(id, r);
        sound(r.w, r.site, ModSounds.PHX_DRAW, 2.0f, 1.0f);
        sendState(r);
    }

    private static void beginStow(Run r) {
        r.phase = PhoenixTimeline.STOW;
        r.t = 0;
        sound(r.w, r.site, ModSounds.PHX_DRAW, 1.6f, 0.75f);
        sendState(r);
    }

    private static void tickStow(Run r) {
        if (r.t >= PhoenixTimeline.STOW_TOTAL) finish(r, false);
    }

    /** กลับมาถือกระบี่ในมือ: หลังเก็บจากหลุม/จุดปัก (คืนพื้น + เริ่มคูลดาวน์ K) หรือหลังร่ายสกิลเสร็จ */
    private static void toHeld(Run r, ServerPlayerEntity p, boolean fromRetrieve) {
        if (fromRetrieve) {
            if (AscensionConfig.get().phoenixRestoreGround) r.edit.restoreAll(r.w);
            else r.edit.forget();
            if (AscensionConfig.get().phoenixCooldownTicks > 0) {
                CD.put(r.owner, r.w.getTime() + AscensionConfig.get().phoenixCooldownTicks);
            }
        }
        r.phase = PhoenixTimeline.HELD;
        r.t = fromRetrieve ? 0 : PhoenixTimeline.DRAW_FADE + 10;
        r.param = 0;
        r.restoreTotal = 0;
        r.hit.clear();
        heldAnchor(r, p);
        sendState(r);
    }

    private static void tickHeld(Run r, ServerPlayerEntity p) {
        UUID id = r.owner;
        if (!p.isAlive() || p.getServerWorld() != r.w || CultivationServer.isActive(id)) {
            finish(r, false);
            return;
        }
        // เข้าโหมดกระบี่ไร้กังวล (L) = เก็บกระบี่เล่มนี้เข้าตัว (สองโหมดแยกกัน)
        if (WuyouServer.isMode(id)) {
            beginStow(r);
            return;
        }
        if (r.t % PhoenixTimeline.HELD_BEAT == 0) {
            heldAnchor(r, p);
            sendState(r);
        }
    }

    // ------------------------------------------------------------------ สกิล: นกเพลิงพุ่งชน

    /** คลิกซ้ายตอนถือกระบี่ในมือ = ร่ายสกิล skill (aim = จุดที่เล็งตามเมาส์ หรือ null) */
    public static void cast(ServerPlayerEntity p, int sword, int skill, Vec3d aim) {
        if (sword != PhoenixTimeline.SWORD_PHOENIX || !p.isAlive() || p.isSpectator()) return;
        UUID id = p.getUuid();
        Run r = RUNS.get(id);
        if (r == null || r.phase != PhoenixTimeline.HELD || r.t < PhoenixTimeline.DRAW_FADE - 6) return;
        if (skill != PhoenixTimeline.SKILL_STRIKE) return;
        if (p.getServerWorld() != r.w || WuyouServer.isMode(id) || CultivationServer.isActive(id) || NineStepServer.isActive(id)) return;
        Long until = CD_SKILL.get(id);
        if (until != null && r.w.getTime() < until) {
            p.sendMessage(Text.translatable("message.ascension_rings.cooldown", (until - r.w.getTime()) / 20 + 1).formatted(Formatting.RED), true);
            return;
        }
        strike(p, r, aim);
    }

    private static void strike(ServerPlayerEntity p, Run r, Vec3d aim) {
        AscensionConfig cfg = AscensionConfig.get();
        ServerWorld w = r.w;
        boolean hasAim = aim != null && finite(aim);
        Vec3d body = p.getPos().add(0, PhoenixTimeline.ORIGIN_UP, 0);
        Vec3d look = p.getRotationVec(1.0f);
        Vec3d d0 = hasAim ? aim.subtract(body) : look;
        if (d0.lengthSquared() < 0.25) d0 = look;
        d0 = d0.normalize();
        Vec3d origin = body.add(d0.multiply(PhoenixTimeline.ORIGIN_FWD));
        Vec3d want = hasAim ? aim : origin.add(look.multiply(cfg.phoenixStrikeRange * 0.6));
        Vec3d dv = want.subtract(origin);
        double dist = dv.length();
        if (dist < 4.0) {
            dv = d0.multiply(4.0);
            dist = 4.0;
        }
        if (dist > cfg.phoenixStrikeRange) {
            dv = dv.multiply(cfg.phoenixStrikeRange / dist);
            dist = cfg.phoenixStrikeRange;
        }
        Vec3d dir = dv.multiply(1.0 / dist);
        Vec3d end = origin.add(dv);
        // ชนบล็อกก่อนถึงเป้า = ระเบิดตรงจุดที่ชน (นกไม่ทะลุกำแพง)
        BlockHitResult hit = w.raycast(new RaycastContext(origin, end, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
        if (hit.getType() == HitResult.Type.BLOCK) {
            end = hit.getPos().subtract(dir.multiply(0.35));
            dist = end.subtract(origin).length();
            if (dist < 1.5) {
                end = origin.add(dir.multiply(1.5));
                dist = 1.5;
            }
        }
        int ex = (int) Math.floor(end.x), ez = (int) Math.floor(end.z);
        int gy = w.isChunkLoaded(ex >> 4, ez >> 4) ? groundY(w, ex, ez, end.y) : (int) Math.floor(end.y) - 1;
        r.site = origin;
        r.plant = end;
        // STRIKE: cdx = ระดับผิวดินใต้จุดระเบิด (ให้ client วาดวงคลื่น/รอยร้าวบนพื้น), param = tick ที่นกบิน
        r.cdx = gy;
        r.cdz = 0f;
        r.param = PhoenixTimeline.flightTicks(dist);
        r.phase = PhoenixTimeline.STRIKE;
        r.t = 0;
        r.hit.clear();
        CD_SKILL.put(r.owner, w.getTime() + Math.max(1, cfg.phoenixStrikeCooldownTicks));
        sendState(r);
    }

    private static void tickStrike(Run r, ServerPlayerEntity p) {
        int t = r.t;
        int imp = PhoenixTimeline.STRIKE_CHARGE + r.param;
        if (!p.isAlive() || p.getServerWorld() != r.w) {
            finish(r, false);
            return;
        }
        if (t == 1) sound(r.w, r.site, ModSounds.PHX_CHARGE, 3.0f, 1.0f);
        if (t == PhoenixTimeline.STRIKE_CHARGE) sound(r.w, r.site, ModSounds.PHX_STRIKE, 5.0f, 1.0f);
        if (t > PhoenixTimeline.STRIKE_CHARGE && t <= imp) strikePath(r, p, t);
        if (t == imp) strikeImpact(r, p);
        if (t >= imp + PhoenixTimeline.STRIKE_AFTER) toHeld(r, p, false);
    }

    /** นกบินผ่าน: สิ่งมีชีวิตที่อยู่บนเส้นทางโดนไฟลวก (ครั้งเดียวต่อรอบ) */
    private static void strikePath(Run r, ServerPlayerEntity p, int t) {
        AscensionConfig cfg = AscensionConfig.get();
        double u = (t - PhoenixTimeline.STRIKE_CHARGE) / (double) Math.max(1, r.param);
        Vec3d pos = r.site.add(r.plant.subtract(r.site).multiply(PhoenixTimeline.flightFrac(u)));
        double rad = 2.6;
        Box box = new Box(pos.x - rad - 1, pos.y - rad - 1, pos.z - rad - 1, pos.x + rad + 1, pos.y + rad + 1, pos.z + rad + 1);
        for (LivingEntity e : r.w.getEntitiesByClass(LivingEntity.class, box, x -> WuyouServer.valid(p, x))) {
            Vec3d c = e.getPos().add(0, e.getHeight() * 0.5, 0);
            if (c.distanceTo(pos) > rad + e.getWidth() * 0.5) continue;
            if (!r.hit.add(e.getId())) continue;
            if (cfg.phoenixStrikePathDamage > 0) e.damage(r.w.getDamageSources().indirectMagic(p, p), cfg.phoenixStrikePathDamage);
            e.setOnFireFor(4);
        }
    }

    private static void strikeImpact(Run r, ServerPlayerEntity p) {
        AscensionConfig cfg = AscensionConfig.get();
        Vec3d c0 = r.plant;
        sound(r.w, c0, ModSounds.PHX_IMPACT, 4.5f, 1.15f);
        double rad = cfg.phoenixStrikeRadius;
        Box box = new Box(c0.x - rad, c0.y - rad, c0.z - rad, c0.x + rad, c0.y + rad, c0.z + rad);
        for (LivingEntity e : r.w.getEntitiesByClass(LivingEntity.class, box, x -> WuyouServer.valid(p, x))) {
            Vec3d c = e.getPos().add(0, e.getHeight() * 0.5, 0);
            double d = c.distanceTo(c0);
            if (d > rad) continue;
            float k = (float) (1.0 - 0.55 * d / rad);
            if (cfg.phoenixStrikeDamage > 0) e.damage(r.w.getDamageSources().indirectMagic(p, p), cfg.phoenixStrikeDamage * k);
            e.setOnFireFor(6);
            double dx = e.getX() - c0.x, dz = e.getZ() - c0.z;
            if (dx * dx + dz * dz < 1.0e-4) {
                dx = r.plant.x - r.site.x;
                dz = r.plant.z - r.site.z;
            }
            e.takeKnockback(1.5 * k + 0.3, -dx, -dz);
            e.addVelocity(0, 0.5 * k, 0);
            e.velocityModified = true;
        }
    }

    // ------------------------------------------------------------------ K ครั้งที่ 2

    private static void launch(ServerPlayerEntity p, Run r, Vec3d aim) {
        AscensionConfig cfg = AscensionConfig.get();
        ServerWorld w = r.w;
        Vec3d pos = p.getPos();
        Vec3d away = new Vec3d(r.site.x - pos.x, 0, r.site.z - pos.z);
        away = away.lengthSquared() < 1.0e-4 ? flatLook(p) : away.normalize();
        // ไม่ได้เล็ง = ปักด้านหน้าหลุม (ห่างจากผู้ร่าย)
        Vec3d tgt = (aim == null || !finite(aim)) ? r.site.add(away.multiply(PhoenixTimeline.MIN_PLUNGE + 3.0)) : aim;
        double dx = tgt.x - r.site.x, dz = tgt.z - r.site.z, hd = Math.hypot(dx, dz);
        double max = cfg.phoenixPlungeRange;
        if (hd > max) {
            dx *= max / hd;
            dz *= max / hd;
            hd = max;
        }
        if (hd < PhoenixTimeline.MIN_PLUNGE) {
            Vec3d dir = hd < 0.5 ? away : new Vec3d(dx / hd, 0, dz / hd);
            dx = dir.x * PhoenixTimeline.MIN_PLUNGE;
            dz = dir.z * PhoenixTimeline.MIN_PLUNGE;
        }
        int bx = (int) Math.floor(r.site.x + dx), bz = (int) Math.floor(r.site.z + dz);
        if (!w.isChunkLoaded(bx >> 4, bz >> 4)) {
            bx = (int) Math.floor(r.site.x + away.x * PhoenixTimeline.MIN_PLUNGE);
            bz = (int) Math.floor(r.site.z + away.z * PhoenixTimeline.MIN_PLUNGE);
            if (!w.isChunkLoaded(bx >> 4, bz >> 4)) return;
        }
        r.pgy = groundY(w, bx, bz, tgt.y);
        r.plant = new Vec3d(bx + 0.5, r.pgy, bz + 0.5);
        r.phase = PhoenixTimeline.LAUNCH;
        r.t = 0;
        sendState(r);
    }

    private static void impact(Run r, ServerPlayerEntity p) {
        AscensionConfig cfg = AscensionConfig.get();
        if (r.carve) carveCrater(r);
        sound(r.w, r.plant, ModSounds.PHX_IMPACT, 6.0f, 1.0f);
        double rad = cfg.phoenixImpactRadius;
        Box box = new Box(r.plant.x - rad, r.plant.y - 4, r.plant.z - rad, r.plant.x + rad, r.plant.y + 8, r.plant.z + rad);
        for (LivingEntity e : r.w.getEntitiesByClass(LivingEntity.class, box, x -> WuyouServer.valid(p, x))) {
            double dx = e.getX() - r.plant.x, dz = e.getZ() - r.plant.z;
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d > rad) continue;
            float k = (float) (1.0 - 0.5 * d / rad);
            e.damage(r.w.getDamageSources().indirectMagic(p, p), cfg.phoenixImpactDamage * k);
            e.setOnFireFor(6);
            e.takeKnockback(1.9 * k + 0.3, -dx, -dz);
            e.addVelocity(0, 0.65 * k, 0);
            e.velocityModified = true;
        }
        r.phase = PhoenixTimeline.PLANTED;
        r.t = 0;
        sendState(r);
    }

    /** เตาไฟของกระบี่ที่ปักอยู่: สิ่งมีชีวิตที่เข้าใกล้ติดไฟ */
    private static void aura(Run r, ServerPlayerEntity p) {
        Box box = new Box(r.plant.x - 3.2, r.plant.y - 1.5, r.plant.z - 3.2, r.plant.x + 3.2, r.plant.y + 4.5, r.plant.z + 3.2);
        for (LivingEntity e : r.w.getEntitiesByClass(LivingEntity.class, box, x -> WuyouServer.valid(p, x))) {
            e.setOnFireFor(3);
        }
    }

    private static void splitBlast(Run r, ServerPlayerEntity p) {
        AscensionConfig cfg = AscensionConfig.get();
        double rad = PhoenixTimeline.PIT_R + 1.8;
        Box box = new Box(r.site.x - rad, r.site.y - 3, r.site.z - rad, r.site.x + rad, r.site.y + 4, r.site.z + rad);
        for (LivingEntity e : r.w.getEntitiesByClass(LivingEntity.class, box, x -> WuyouServer.valid(p, x))) {
            double dx = e.getX() - r.site.x, dz = e.getZ() - r.site.z;
            if (dx * dx + dz * dz > rad * rad) continue;
            if (cfg.phoenixSplitDamage > 0) e.damage(r.w.getDamageSources().indirectMagic(p, p), cfg.phoenixSplitDamage);
            e.setOnFireFor(3);
            e.takeKnockback(1.2, -dx, -dz);
            e.addVelocity(0, 0.45, 0);
            e.velocityModified = true;
        }
    }

    // ------------------------------------------------------------------ ภูมิประเทศ (ขุดจริง + คืนสภาพ)

    /**
     * ขุดเซลล์ที่ถึงเวลาใน tick นี้ (PhoenixTimeline.digTick): ชั้นบนก่อน จากแกนกลางออกผนัง ชั้นล่างสุดกลายเป็นลาวา
     * เซลล์ที่เป็นของแข็งจะส่งเหตุการณ์ "บล็อกแตก" ของเกม (อนุภาคเศษบล็อกจริง + เสียงดินแตก) บางส่วน — ไม่เกินจำนวนต่อ tick กันสแปม
     */
    private static void digStep(Run r, int t) {
        AscensionConfig cfg = AscensionConfig.get();
        BlockState air = Blocks.AIR.getDefaultState();
        BlockState lava = cfg.phoenixPitLava ? Blocks.LAVA.getDefaultState() : Blocks.MAGMA_BLOCK.getDefaultState();
        int cx = (int) Math.floor(r.site.x), cz = (int) Math.floor(r.site.z);
        int R = (int) Math.ceil(PhoenixTimeline.PIT_R + 1.0);
        BlockPos.Mutable m = new BlockPos.Mutable();
        int events = 0;
        for (int layer = 0; layer < PhoenixTimeline.PIT_DEPTH; layer++) {
            BlockState floor = layer == PhoenixTimeline.PIT_DEPTH - 1 ? lava : air;
            int y = r.gy - 1 - layer;
            for (int dx = -R; dx <= R; dx++) {
                for (int dz = -R; dz <= R; dz++) {
                    if (PhoenixTimeline.digTick(layer, dx, dz, r.seed) != t) continue;
                    m.set(cx + dx, y, cz + dz);
                    BlockState before = r.w.getBlockState(m);
                    if (!before.isAir() && events < 3 && layer < PhoenixTimeline.PIT_DEPTH - 1) {
                        r.w.syncWorldEvent(2001, m, Block.getRawIdFromState(before));
                        events++;
                    }
                    r.edit.set(r.w, m, floor);
                    if (layer == 0) {
                        // หญ้า ดอกไม้ หิมะบาง ๆ บนปากหลุมหายไปพร้อมกัน
                        m.set(cx + dx, r.gy, cz + dz);
                        BlockState above = r.w.getBlockState(m);
                        if (!above.isAir() && above.getHardness(r.w, m) == 0.0f) r.edit.set(r.w, m, air);
                    }
                }
            }
        }
    }

    /** หินแมกมากระจายรอบปากหลุม (ดินถูกความร้อนเผา) — ไล่เกิดจากขอบหลุมออกไปหลังเริ่มขุด */
    private static void rimStep(Run r, int t) {
        BlockState magma = Blocks.MAGMA_BLOCK.getDefaultState();
        int cx = (int) Math.floor(r.site.x), cz = (int) Math.floor(r.site.z);
        int R = (int) Math.ceil(PhoenixTimeline.PIT_R + 2.8);
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                if (PhoenixTimeline.rimTick(dx, dz, r.seed) != t) continue;
                m.set(cx + dx, r.gy - 1, cz + dz);
                BlockState s = r.w.getBlockState(m);
                if (s.isAir() || !s.isFullCube(r.w, m)) continue;
                BlockPos up = m.up();
                if (!r.w.getBlockState(up).isAir()) continue;
                r.edit.set(r.w, m, magma);
            }
        }
    }

    /** หลุมกระแทกตื้น ๆ รอบจุดปัก (เหลือแกนกลางไว้ให้ใบกระบี่ฝังอยู่ในดิน) */
    private static void carveCrater(Run r) {
        BlockState air = Blocks.AIR.getDefaultState();
        int cx = (int) Math.floor(r.plant.x), cz = (int) Math.floor(r.plant.z);
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int layer = 0; layer < 2; layer++) {
            double outer = layer == 0 ? 2.7 : 1.7;
            int R = (int) Math.ceil(outer);
            int y = r.pgy - 1 - layer;
            for (int dx = -R; dx <= R; dx++) {
                for (int dz = -R; dz <= R; dz++) {
                    double d = Math.sqrt(dx * dx + dz * dz);
                    if (d < 0.75 || d > outer) continue;
                    m.set(cx + dx, y, cz + dz);
                    r.edit.set(r.w, m, air);
                    if (layer == 0) {
                        m.set(cx + dx, r.pgy, cz + dz);
                        BlockState above = r.w.getBlockState(m);
                        if (!above.isAir() && above.getHardness(r.w, m) == 0.0f) r.edit.set(r.w, m, air);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ เก็บ / จบ

    private static void beginRetrieve(Run r, int fromPlanted) {
        r.phase = PhoenixTimeline.RETRIEVE;
        r.t = 0;
        r.param = fromPlanted;
        r.restoreTotal = AscensionConfig.get().phoenixRestoreGround ? r.edit.size() : 0;
        sendState(r);
    }

    private static void finish(Run r, boolean cooldown) {
        RUNS.remove(r.owner);
        if (AscensionConfig.get().phoenixRestoreGround) r.edit.restoreAll(r.w);
        else r.edit.forget();
        PacketByteBuf b = PacketByteBufs.create();
        b.writeUuid(r.owner);
        b.writeByte(r.sword);
        for (ServerPlayerEntity t : audience(r)) ServerPlayNetworking.send(t, Net.WS_END, PacketByteBufs.copy(b));
        if (cooldown && AscensionConfig.get().phoenixCooldownTicks > 0) {
            CD.put(r.owner, r.w.getTime() + AscensionConfig.get().phoenixCooldownTicks);
        }
    }

    /** ออกจากเกม: เก็บกวาด (คืนพื้น) */
    public static void abort(ServerPlayerEntity p) {
        Run r = RUNS.get(p.getUuid());
        if (r != null) finish(r, false);
        CD.remove(p.getUuid());
        CD_SKILL.remove(p.getUuid());
    }

    /** ปิดเซิร์ฟเวอร์: คืนพื้นทุกหลุมที่ยังค้างอยู่ */
    public static void shutdown() {
        for (Run r : new ArrayList<>(RUNS.values())) {
            RUNS.remove(r.owner);
            if (AscensionConfig.get().phoenixRestoreGround) r.edit.restoreAll(r.w);
        }
    }

    // ------------------------------------------------------------------ ส่งสถานะ

    /** ผู้เล่นเพิ่งเข้าเกม: ส่งกระบี่ที่ยังอยู่ในโลกให้ */
    public static void syncTo(ServerPlayerEntity joining) {
        for (Run r : RUNS.values()) ServerPlayNetworking.send(joining, Net.WS_STATE, stateBuf(r));
    }

    private static PacketByteBuf stateBuf(Run r) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeUuid(r.owner);
        b.writeByte(r.sword);
        b.writeByte(r.phase);
        b.writeInt(r.t);
        writeVec(b, r.site);
        writeVec(b, r.plant);
        b.writeFloat(r.cdx);
        b.writeFloat(r.cdz);
        b.writeInt(r.param);
        return b;
    }

    private static void sendState(Run r) {
        PacketByteBuf b = stateBuf(r);
        for (ServerPlayerEntity t : audience(r)) ServerPlayNetworking.send(t, Net.WS_STATE, PacketByteBufs.copy(b));
    }

    private static List<ServerPlayerEntity> audience(Run r) {
        Set<ServerPlayerEntity> s = new HashSet<>(PlayerLookup.around(r.w, r.site, 400.0));
        s.addAll(PlayerLookup.around(r.w, r.plant, 400.0));
        MinecraftServer server = r.w.getServer();
        if (server != null) {
            ServerPlayerEntity o = server.getPlayerManager().getPlayer(r.owner);
            if (o != null) {
                s.add(o);
                // กระบี่ในมือตามตัวผู้ร่าย: ผู้เล่นที่อยู่ใกล้ผู้ร่ายตอนนี้ต้องเห็นด้วย
                if (o.getServerWorld() == r.w) s.addAll(PlayerLookup.around(r.w, o.getPos(), 400.0));
            }
        }
        return new ArrayList<>(s);
    }

    private static void writeVec(PacketByteBuf buf, Vec3d v) {
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }

    private static void sound(ServerWorld w, Vec3d at, SoundEvent s, float vol, float pitch) {
        w.playSound(null, at.x, at.y, at.z, s, SoundCategory.MASTER, vol, pitch);
    }
}
