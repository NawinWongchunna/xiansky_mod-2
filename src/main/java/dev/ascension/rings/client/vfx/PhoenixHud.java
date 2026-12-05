package dev.ascension.rings.client.vfx;

import dev.ascension.rings.PhoenixTimeline;
import dev.ascension.rings.client.AscensionClient;
import dev.ascension.rings.client.phoenix.PhoenixState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

/** HUD กระบี่เทพสงคราม: ชื่อสกิลตัวเล็กจางเร็ว + คำใบ้ปุ่มตอนรอ/ตอนปัก/ตอนถือในมือ + แถบคูลดาวน์เล็ก ๆ + แฟลชจาง ๆ ตอนกระแทกพื้น (ไม่บังจอ) */
public final class PhoenixHud {
    private PhoenixHud() {}

    private static int argb(float a, int rgb) {
        int al = Math.max(0, Math.min(255, (int) (a * 255f)));
        return (al << 24) | (rgb & 0xFFFFFF);
    }

    public static void render(DrawContext ctx, float td) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden || PhoenixState.RUNS.isEmpty()) return;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        PhoenixState.Run mine = PhoenixState.local();

        if (mine != null) {
            double t = mine.t(td);
            // ชื่อสกิล: ตัวเล็ก ๆ ขึ้นตอนเริ่มเรียก แล้วจาง
            if (mine.phase == PhoenixTimeline.RISE && t < 80) {
                float a = (float) (smooth(t / 8.0) * (1.0 - smooth((t - 52.0) / 28.0)));
                if (a > 0.04f) {
                    ctx.drawCenteredTextWithShadow(mc.textRenderer, Text.translatable("message.ascension_rings.phx_title"), w / 2, h - 96, argb(a, 0xFFE0A0));
                }
            }
            // โหมดกระบี่ในมือ: บรรทัดเล็ก ๆ เหนือแถบไอเท็ม (ปุ่ม + ชื่อสกิล) + แถบคูลดาวน์บาง ๆ
            if (mine.phase == PhoenixTimeline.HELD || mine.phase == PhoenixTimeline.STRIKE) {
                float fa = mine.phase == PhoenixTimeline.STRIKE ? 1f : (float) smooth(t / 14.0);
                String slotKey = keyName(AscensionClient.SW_KEYS[0], "Z");
                String gKey = keyName(AscensionClient.SW_PHOENIX_KEY, "G");
                String kKey = keyName(AscensionClient.SW_KEYS[dev.ascension.rings.WuyouTimeline.BLOOD], "K");
                boolean longHint = mine.phase == PhoenixTimeline.HELD && mine.t(td) < 240.0;
                Text skill = Text.translatable("skill.ascension_rings.phx_strike");
                Text line = longHint
                        ? Text.translatable("hud.ascension_rings.phx_held", slotKey, skill, gKey, kKey)
                        : Text.translatable("hud.ascension_rings.phx_held_short", slotKey, skill);
                int y = h - 62;
                ctx.drawCenteredTextWithShadow(mc.textRenderer, line, w / 2, y, argb(0.92f * fa, 0xFFD9A0));
                float cd = PhoenixState.cooldownFrac(td);
                int bw = 64, bx = w / 2 - bw / 2, by = y + 11;
                ctx.fill(bx, by, bx + bw, by + 2, argb(0.30f * fa, 0x000000));
                ctx.fill(bx, by, bx + Math.round(bw * (1f - cd)), by + 2, argb((cd > 0f ? 0.55f : 0.9f) * fa, cd > 0f ? 0xB86A2A : 0xFFB45A));
            }
            String hint = null;
            if (mine.phase == PhoenixTimeline.READY && t > 8) hint = "hud.ascension_rings.phx_hint_ready";
            else if (mine.phase == PhoenixTimeline.PLANTED && t > 40) hint = "hud.ascension_rings.phx_hint_planted";
            if (hint != null) {
                String key = AscensionClient.SW_KEYS[dev.ascension.rings.WuyouTimeline.BLOOD] == null ? "K"
                        : AscensionClient.SW_KEYS[dev.ascension.rings.WuyouTimeline.BLOOD].getBoundKeyLocalizedText().getString();
                float a = (float) smooth((t - (mine.phase == PhoenixTimeline.READY ? 8.0 : 40.0)) / 10.0);
                ctx.drawCenteredTextWithShadow(mc.textRenderer, Text.translatable(hint, key), w / 2, h - 72, argb(a, 0xFFE9A8));
            }
        }

        // แฟลชจาง ๆ ตอนกระบี่ดิ่งกระแทก (ของใครก็ได้ในระยะ 60 บล็อก)
        Vec3d me = mc.player.getPos();
        float flash = 0f;
        for (PhoenixState.Run r : PhoenixState.RUNS.values()) {
            if (r.phase != PhoenixTimeline.PLANTED) continue;
            double k = r.t(td);
            if (k >= 12 || me.distanceTo(r.plant) > 60.0) continue;
            flash = Math.max(flash, (float) (0.34 * (1.0 - k / 12.0)));
        }
        if (flash > 0.01f) ctx.fill(0, 0, w, h, argb(flash, 0xFFE2B0));
    }

    private static String keyName(net.minecraft.client.option.KeyBinding k, String fallback) {
        return k == null ? fallback : k.getBoundKeyLocalizedText().getString();
    }

    private static double smooth(double x) {
        double t = x < 0 ? 0 : Math.min(x, 1);
        return t * t * (3 - 2 * t);
    }
}
