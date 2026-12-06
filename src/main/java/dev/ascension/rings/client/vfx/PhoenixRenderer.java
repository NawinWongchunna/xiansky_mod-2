package dev.ascension.rings.client.vfx;

import dev.ascension.rings.AscensionMod;
import dev.ascension.rings.PhoenixTimeline;
import dev.ascension.rings.client.phoenix.PhoenixState;
import dev.ascension.rings.client.wuyou.WuyouState;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * วาดกระบี่เทพสงครามนรกเพลิงวิหค: PhoenixScene สร้างเมช/สไปรต์จากเฟส+เวลา แล้วที่นี่ส่งไปวาด
 *  ชั้นทึบ (ตัวกระบี่ แสงนรกเพลิง) → ชั้นเรืองแสง additive (เปลว รอยร้าว วงคลื่น นกเพลิง) → สไปรต์แสงนุ่ม
 */
public final class PhoenixRenderer {
    private static final Identifier GLOW_TEX = new Identifier(AscensionMod.MOD_ID, "textures/vfx/wuyou/glow.png");
    private static final Identifier DUST_TEX = new Identifier(AscensionMod.MOD_ID, "textures/vfx/phoenix/dust.png");
    /** ความสูงผิวดินที่เคยสุ่มแล้ว (x,z ระดับบล็อก) — เก็บไว้ไม่ให้เปลี่ยนไปเมื่อหลุมถูกขุดลึกลง */
    private static final Map<Long, Double> GROUND = new HashMap<>();
    private static final PhoenixScene SCENE = new PhoenixScene();
    private static final Map<UUID, PhoenixScene.Cache> CACHES = new HashMap<>();
    private static final Map<UUID, Long> CACHE_SEED = new HashMap<>();

    private PhoenixRenderer() {}

    public static void render(WorldRenderContext ctx) {
        if (PhoenixState.RUNS.isEmpty()) {
            if (!CACHES.isEmpty()) {
                CACHES.clear();
                CACHE_SEED.clear();
            }
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientWorld world = mc.world;
        if (world == null) return;
        AscensionRenderer.Frame f = AscensionRenderer.makeFrame(ctx);
        float td = ctx.tickDelta();
        boolean began = false;
        for (PhoenixState.Run r : PhoenixState.RUNS.values()) {
            if (f.cam.distanceTo(r.site) > 380.0 && f.cam.distanceTo(r.plant) > 380.0) continue;
            PhoenixScene.View v = new PhoenixScene.View();
            v.phase = r.phase;
            v.param = r.param;
            v.t = r.t(td);
            v.clock = PhoenixState.clientTick + td;
            v.site = r.site;
            v.plant = r.plant;
            v.cam = f.cam;
            v.cdx = r.cdx;
            v.cdz = r.cdz;
            v.seed = r.seed;
            // รอยร้าวสร้างครั้งเดียวต่อกระบี่ (seed เปลี่ยน = เรียกใหม่ → สร้างใหม่)
            Long cs = CACHE_SEED.get(r.owner);
            if (cs == null || cs != r.seed) {
                GROUND.clear();
                CACHES.put(r.owner, new PhoenixScene.Cache());
                CACHE_SEED.put(r.owner, r.seed);
            }
            v.cache = CACHES.get(r.owner);
            PlayerEntity owner = world.getPlayerByUuid(r.owner);
            v.hand = owner == null ? null : WuyouState.hand(owner, td);
            v.look = owner == null ? null : owner.getRotationVec(td);
            if (usesGround(r.phase)) setupGround(v, world, r);

            SCENE.build(v);
            if (!began) {
                AscensionRenderer.beginWorldState();
                began = true;
            }
            MeshRender.draw(f, SCENE.solid, MeshRender.EMBER, SCENE.swordAlpha, false);
            MeshRender.draw(f, SCENE.dirt, MeshRender.DIRT, 1f, false);
            if (SCENE.decal.count > 0) {
                RenderSystem.enablePolygonOffset();
                RenderSystem.polygonOffset(-1.0f, -2.0f);
                MeshRender.draw(f, SCENE.decal, MeshRender.DECAL, 1f, false);
                RenderSystem.polygonOffset(0.0f, 0.0f);
                RenderSystem.disablePolygonOffset();
            }
            drawDust(f, SCENE.dust);
            MeshRender.draw(f, SCENE.glow, MeshRender.NEUTRAL, 1f, true);
            drawSprites(f, SCENE.sprites);
        }
        if (began) AscensionRenderer.endWorldState();
        if (GROUND.size() > 6000) GROUND.clear();
        // กระบี่ที่หายไปแล้ว: ล้างแคช
        if (CACHES.size() > PhoenixState.RUNS.size()) {
            CACHES.keySet().retainAll(PhoenixState.RUNS.keySet());
            CACHE_SEED.keySet().retainAll(PhoenixState.RUNS.keySet());
        }
    }

    /** เฟสที่มีหลุม/ก้อนดิน (ต้องรู้สีดิน แสง และความสูงพื้น) */
    private static boolean usesGround(int phase) {
        return phase == PhoenixTimeline.RISE || phase == PhoenixTimeline.READY || phase == PhoenixTimeline.LAUNCH
                || phase == PhoenixTimeline.PLANTED || phase == PhoenixTimeline.RETRIEVE;
    }

    private static float[] rgb(int c, float k) {
        return new float[]{Math.min(1f, ((c >> 16) & 255) / 255f * k), Math.min(1f, ((c >> 8) & 255) / 255f * k), Math.min(1f, (c & 255) / 255f * k)};
    }

    /** สีดินจริงของบล็อกใต้หลุม (ชั้น 0..3) สุ่มครั้งเดียวต่อรอบ; บล็อกที่ขุดไปแล้ว/เป็นลาวา = ใช้สีมาตรฐาน */
    private static void sampleSoil(PhoenixScene.Cache cache, ClientWorld world, PhoenixState.Run r) {
        float[][] def = {{0.47f, 0.34f, 0.22f}, {0.42f, 0.31f, 0.21f}, {0.40f, 0.37f, 0.35f}, {0.33f, 0.31f, 0.31f}};
        float[] cover = null;
        try {
            int bx = (int) Math.floor(r.site.x), bz = (int) Math.floor(r.site.z), gy = (int) Math.floor(r.site.y);
            BlockPos.Mutable m = new BlockPos.Mutable();
            for (int L = 0; L < 4; L++) {
                m.set(bx, gy - 1 - L, bz);
                BlockState st = world.getBlockState(m);
                if (st.isAir() || !st.getFluidState().isEmpty() || st.isOf(Blocks.MAGMA_BLOCK)) continue;
                int mc = st.getMapColor(world, m).color;
                if (L == 0 && (st.isOf(Blocks.GRASS_BLOCK) || st.isOf(Blocks.MYCELIUM) || st.isOf(Blocks.PODZOL))) {
                    cover = rgb(mc, 0.72f);
                    continue; // ใต้หญ้าคือดิน: คงสีดินมาตรฐาน
                }
                def[L] = rgb(mc, 0.82f);
            }
        } catch (RuntimeException ignored) {
            // สีมาตรฐาน
        }
        cache.soil = def;
        cache.cover = cover;
        cache.soilDone = true;
    }

    /** ความสูงผิวดินจริงที่ (x,z): หาตำแหน่งที่ใต้เป็นของแข็ง (ไม่ใช่ใบไม้/ของเหลว) และบนเป็นช่องว่าง เริ่มหาใกล้ hint */
    private static double groundY(ClientWorld w, double x, double z, double hint) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        long key = ((long) ix << 32) ^ (iz & 0xFFFFFFFFL);
        Double c = GROUND.get(key);
        if (c != null) return c;
        double y = hint;
        try {
            int top = w.getTopY(Heightmap.Type.MOTION_BLOCKING, ix, iz);
            int start = (int) Math.min(top, Math.floor(hint) + 6);
            BlockPos.Mutable m = new BlockPos.Mutable();
            for (int yy = start; yy > start - 24; yy--) {
                if (isGround(w, m.set(ix, yy - 1, iz)) && !isGround(w, m.set(ix, yy, iz))) {
                    y = yy;
                    break;
                }
            }
        } catch (RuntimeException ignored) {
            // hint
        }
        GROUND.put(key, y);
        return y;
    }

    private static boolean isGround(ClientWorld w, BlockPos p) {
        BlockState s = w.getBlockState(p);
        return !s.getCollisionShape(w, p).isEmpty() && s.getFluidState().isEmpty() && !s.isIn(BlockTags.LEAVES);
    }

    private static void setupGround(PhoenixScene.View v, ClientWorld world, PhoenixState.Run r) {
        if (!v.cache.soilDone) sampleSoil(v.cache, world, r);
        v.soil = v.cache.soil;
        v.cover = v.cache.cover;
        BlockPos at = new BlockPos((int) Math.floor(r.site.x), (int) Math.floor(r.site.y) + 1, (int) Math.floor(r.site.z));
        v.light = Math.max(0.22f, Math.min(1f, world.getLightLevel(at) / 15f));
        final Vec3d site = r.site, plant = r.plant;
        v.ground = (x, z) -> {
            double d1 = (x - site.x) * (x - site.x) + (z - site.z) * (z - site.z), d2 = (x - plant.x) * (x - plant.x) + (z - plant.z) * (z - plant.z);
            return groundY(world, x, z, d1 <= d2 ? site.y : plant.y);
        };
    }

    /**
     * ฝุ่น: สไปรต์โปร่งแสงแบบปกติ (ไม่ใช่แสงบวก) วาดไกล→ใกล้ ทีละกลุ่ม
     * เชดเดอร์ตัด alpha < 0.1 ทิ้ง — ถ้าใส่ความโปร่งใสไว้ที่ alpha ของจุดยอด ขอบก้อนฝุ่นจางจะถูกตัดเป็นเส้นแข็ง
     * จึงให้จุดยอดทึบเต็มแล้วใส่ความโปร่งใสผ่าน ColorModulator ทีละก้อน (ขอบนุ่มของภาพยังอยู่ครบ)
     */
    private static void drawDust(AscensionRenderer.Frame f, List<PhoenixScene.Spr> list) {
        if (list.isEmpty()) return;
        for (PhoenixScene.Spr s : list) {
            RenderSystem.setShaderColor(1f, 1f, 1f, s.a);
            AscensionRenderer.Batch b = new AscensionRenderer.Batch(DUST_TEX, false, f);
            b.tint(s.r, s.g, s.b);
            b.billboard(s.c, s.size, s.roll, 1f);
            b.end();
        }
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    private static void drawSprites(AscensionRenderer.Frame f, List<PhoenixScene.Spr> list) {
        if (list.isEmpty()) return;
        // Batch เปิด buffer ทันทีที่สร้าง จึงสร้างเฉพาะเมื่อมีสไปรต์ให้วาดจริง
        AscensionRenderer.Batch b = new AscensionRenderer.Batch(GLOW_TEX, true, f);
        for (PhoenixScene.Spr s : list) {
            b.tint(s.r, s.g, s.b);
            if (s.flat) b.quad(s.c, new Vec3d(s.size, 0, 0), new Vec3d(0, 0, s.size), s.a);
            else b.billboard(s.c, s.size, s.roll, s.a);
        }
        b.end();
    }
}
