package dev.ascension.rings.client.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.ascension.rings.CultTimeline;
import dev.ascension.rings.client.AscensionClient;
import dev.ascension.rings.client.cult.CultState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/**
 * HUD ของคัทซีนบรรลุหยวนอิง: แถบดำซีนีมา (บน/ล่าง), คำบรรยายเล็ก ๆ ตามช่วงของฉาก, แฟลชขาวตอนลืมตา/ฟ้าคำราม,
 * ชื่อขั้น "บรรลุขั้นหยวนอิง" ตัวเล็กท้ายฉาก และคำใบ้ปุ่ม O ตอนเพิ่งเข้าโลก (เฉพาะคนที่ยังไม่บรรลุ)
 */
public final class CultHud {
    private CultHud() {}

    private static int argb(float a, int rgb) {
        int al = Math.max(0, Math.min(255, (int) (a * 255f)));
        return (al << 24) | (rgb & 0xFFFFFF);
    }

    private static float win(double t, double a, double b, double c, double d) {
        // 0 ก่อน a, ขึ้นถึง 1 ที่ b, คงที่ถึง c, จางหมดที่ d
        return (float) (CultTimeline.smooth((t - a) / Math.max(1e-3, b - a)) * (1.0 - CultTimeline.smooth((t - c) / Math.max(1e-3, d - c))));
    }

    public static void render(DrawContext ctx, float td) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden) return;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // ---- แฟลช (ทุก run ใกล้ตัว)
        float fl = CultState.flash(td);
        if (fl > 0.01f) ctx.fill(0, 0, w, h, argb(fl, 0xEFFFF6));

        CultState.Run run = CultState.local();
        if (run != null) {
            float cw = CultState.cameraWeight(td);
            double t = run.ticks + td;
            // ---- แถบดำซีนีมา
            if (cw > 0.01f) {
                int bar = (int) (h * 0.105f * cw);
                if (bar > 0) {
                    ctx.fill(0, 0, w, bar, argb(0.96f, 0x000000));
                    ctx.fill(0, h - bar, w, h, argb(0.96f, 0x000000));
                }
            }
            // ---- คำบรรยายเล็ก ๆ (ใต้แถบดำล่าง)
            int ty = h - (int) (h * 0.105f * Math.max(cw, 0f)) - 18;
            String key = null;
            float a = 0f;
            if (t < CultTimeline.SOUL_BORN + 4) {
                key = "hud.ascension_rings.cu_sub_0";
                a = win(t, 8, 22, 40, 56);
            } else if (t < CultTimeline.AWAKEN - 6) {
                key = "hud.ascension_rings.cu_sub_1";
                a = win(t, 66, 82, 136, 160);
            } else if (t < CultTimeline.ASCEND + 40) {
                key = "hud.ascension_rings.cu_sub_2";
                a = win(t, CultTimeline.AWAKEN - 4, CultTimeline.AWAKEN + 6, CultTimeline.AWAKEN + 28, CultTimeline.AWAKEN + 46);
            } else if (t < CultTimeline.FADE + 30) {
                key = "hud.ascension_rings.cu_sub_3";
                a = win(t, CultTimeline.TREE_FULL - 10, CultTimeline.TREE_FULL + 6, CultTimeline.TREE_FULL + 70, CultTimeline.FADE);
            }
            if (key != null && a > 0.03f && run.endAt < 0) {
                ctx.drawCenteredTextWithShadow(mc.textRenderer, Text.translatable(key), w / 2, ty, argb(a, 0xCDEFE6));
            }
            // ---- ชื่อขั้น (เล็ก ไม่บังฉาก)
            float ta = win(t, CultTimeline.FADE - 6, CultTimeline.FADE + 10, CultTimeline.TOTAL - 40, CultTimeline.TOTAL - 6);
            if (ta > 0.03f && run.endAt < 0) {
                ctx.drawCenteredTextWithShadow(mc.textRenderer, Text.translatable("hud.ascension_rings.cu_title"), w / 2, h / 2 + 34, argb(ta, 0xFFE7A0));
                ctx.drawCenteredTextWithShadow(mc.textRenderer, Text.literal("元婴"), w / 2, h / 2 + 46, argb(ta * 0.8f, 0xBFEFE0));
            }
            // ---- คำใบ้กดซ้ำเพื่อข้ามฉาก
            if (run.endAt < 0 && t > CultTimeline.SKIP_AFTER && t < CultTimeline.TOTAL - 40 && cw > 0.5f) {
                String k = AscensionClient.CULT_KEY == null ? "O" : AscensionClient.CULT_KEY.getBoundKeyLocalizedText().getString();
                ctx.drawTextWithShadow(mc.textRenderer, Text.translatable("hud.ascension_rings.cu_skip", k), 8, h - 14,
                        argb(0.55f, 0xCDEFE6));
            }
            return;
        }

        // ---- คำใบ้ปุ่ม O (เฉพาะคนที่ยังไม่บรรลุ ช่วงเพิ่งเข้าโลก)
        float ha = CultState.hintAlpha(td);
        if (ha > 0.03f) {
            String k = AscensionClient.CULT_KEY == null ? "O" : AscensionClient.CULT_KEY.getBoundKeyLocalizedText().getString();
            ctx.drawCenteredTextWithShadow(mc.textRenderer, Text.translatable("hud.ascension_rings.cu_hint", k), w / 2, h - 66, argb(ha, 0xCDEFE6));
        }
    }
}
