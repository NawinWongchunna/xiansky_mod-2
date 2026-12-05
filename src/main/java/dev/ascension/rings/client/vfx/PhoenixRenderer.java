package dev.ascension.rings.client.vfx;

import dev.ascension.rings.AscensionMod;
import dev.ascension.rings.client.phoenix.PhoenixState;
import dev.ascension.rings.client.wuyou.WuyouState;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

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
                CACHES.put(r.owner, new PhoenixScene.Cache());
                CACHE_SEED.put(r.owner, r.seed);
            }
            v.cache = CACHES.get(r.owner);
            PlayerEntity owner = world.getPlayerByUuid(r.owner);
            v.hand = owner == null ? null : WuyouState.hand(owner, td);
            v.look = owner == null ? null : owner.getRotationVec(td);

            SCENE.build(v);
            if (!began) {
                AscensionRenderer.beginWorldState();
                began = true;
            }
            MeshRender.draw(f, SCENE.solid, MeshRender.EMBER, SCENE.swordAlpha, false);
            MeshRender.draw(f, SCENE.glow, MeshRender.NEUTRAL, 1f, true);
            drawSprites(f, SCENE.sprites);
        }
        if (began) AscensionRenderer.endWorldState();
        // กระบี่ที่หายไปแล้ว: ล้างแคช
        if (CACHES.size() > PhoenixState.RUNS.size()) {
            CACHES.keySet().retainAll(PhoenixState.RUNS.keySet());
            CACHE_SEED.keySet().retainAll(PhoenixState.RUNS.keySet());
        }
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
