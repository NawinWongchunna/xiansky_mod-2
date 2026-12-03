package dev.ascension.rings.client.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.ascension.rings.CultTimeline;
import dev.ascension.rings.client.AscensionClient;
import dev.ascension.rings.client.cult.CultState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.math.RotationAxis;

/**
 * HUD ของคัทซีนบรรลุหยวนอิง: แถบดำซีนีมา (บน/ล่าง), คำบรรยายเล็ก ๆ ตามช่วงของฉาก, แฟลชขาว (ลูกแก้วชน/ออร่าระเบิด/กล้องถึงหน้า),
 * เส้นความเร็วตอนกล้องดิ่งจากฟ้า, คำใบ้ "กด O อีกครั้งเพื่อทะลวงขั้น", ชื่อขั้น "บรรลุขั้นหยวนอิง" ตัวเล็กท้ายฉาก
 * และคำใบ้ปุ่ม O ตอนเพิ่งเข้าโลก (เฉพาะคนที่ยังไม่บรรลุ)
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

    private static double hash(int a) {
        long h = a * 374761393L + 0x9E3779B97F4A7C15L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        h ^= h >>> 16;
        return (h & 0xFFFFFFL) / (double) 0x1000000L;
    }

    private static String keyName() {
        return AscensionClient.CULT_KEY == null ? "O" : AscensionClient.CULT_KEY.getBoundKeyLocalizedText().getString();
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
            double t = run.t(td);
            double u = run.u(td);
            boolean live = run.endAt < 0;

            // ---- เส้นความเร็วตอนกล้องดิ่งจากฟ้าลงหน้า
            if (u >= 0 && cw > 0.01f) {
                double sk = CultTimeline.smooth((u - (CultTimeline.DIVE - 2)) / 8.0) * (1.0 - CultTimeline.smooth((u - CultTimeline.FACE) / 8.0));
                if (sk > 0.02) drawSpeedLines(ctx, w, h, (float) sk * cw, u);
            }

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
            if (u < 0) {
                key = "hud.ascension_rings.cu_sub_0";
                a = win(t, 10, 28, 96, 128);
            } else {
                float a1 = win(u, 16, 32, 150, 172);
                float a2 = win(u, CultTimeline.BURST + 4, CultTimeline.BURST + 18, CultTimeline.BURST + 70, CultTimeline.BURST + 96);
                float a3 = win(u, CultTimeline.GROW_START + 4, CultTimeline.GROW_START + 18, CultTimeline.GROW_START + 80, CultTimeline.GROW_START + 104);
                float a4 = win(u, CultTimeline.SLASH - 4, CultTimeline.SLASH + 6, CultTimeline.HIT + 30, CultTimeline.HIT + 56);
                float best = Math.max(Math.max(a1, a2), Math.max(a3, a4));
                a = best;
                key = best == a1 ? "hud.ascension_rings.cu_sub_1" : best == a2 ? "hud.ascension_rings.cu_sub_2"
                        : best == a3 ? "hud.ascension_rings.cu_sub_3" : "hud.ascension_rings.cu_sub_4";
            }
            if (key != null && a > 0.03f && live) {
                ctx.drawCenteredTextWithShadow(mc.textRenderer, Text.translatable(key), w / 2, ty, argb(a, 0xCDEFE6));
            }
            // ---- คำใบ้กด O อีกครั้งเพื่อทะลวงขั้น (ด่าน 1 หลังรวมปราณพอ)
            float ha = CultState.advanceHintAlpha(td);
            if (ha > 0.03f && live) {
                ctx.drawCenteredTextWithShadow(mc.textRenderer, Text.translatable("hud.ascension_rings.cu_advance", keyName()), w / 2, ty - 14,
                        argb(ha, 0xFFE7A0));
            }
            // ---- ชื่อขั้น (เล็ก ไม่บังฉาก)
            if (u >= 0) {
                float ta = win(u, CultTimeline.FADE - 6, CultTimeline.FADE + 10, CultTimeline.TOTAL - 40, CultTimeline.TOTAL - 6);
                if (ta > 0.03f && live) {
                    ctx.drawCenteredTextWithShadow(mc.textRenderer, Text.translatable("hud.ascension_rings.cu_title"), w / 2, h / 2 + 34, argb(ta, 0xFFE7A0));
                    ctx.drawCenteredTextWithShadow(mc.textRenderer, Text.literal("元婴"), w / 2, h / 2 + 46, argb(ta * 0.8f, 0xBFEFE0));
                }
            }
            // ---- คำใบ้ข้ามฉาก (เล็ก มุมซ้ายล่าง)
            if (live && cw > 0.5f && t > 40 && (u < 0 || u < CultTimeline.TOTAL - 40)) {
                ctx.drawTextWithShadow(mc.textRenderer, Text.translatable("hud.ascension_rings.cu_skip", keyName()), 8, h - 14,
                        argb(0.45f, 0xCDEFE6));
            }
            return;
        }

        // ---- คำใบ้ปุ่ม O (เฉพาะคนที่ยังไม่บรรลุ ช่วงเพิ่งเข้าโลก)
        float ha = CultState.hintAlpha(td);
        if (ha > 0.03f) {
            ctx.drawCenteredTextWithShadow(mc.textRenderer, Text.translatable("hud.ascension_rings.cu_hint", keyName()), w / 2, h - 66, argb(ha, 0xCDEFE6));
        }
    }

    /** เส้นพุ่งออกจากกลางจอ (ตอนกล้องดิ่งเร็วมาก) — เส้นบางโปร่ง ๆ หมุนรอบศูนย์กลางจอ */
    private static void drawSpeedLines(DrawContext ctx, int w, int h, float k, double u) {
        double diag = Math.hypot(w, h) * 0.5;
        var m = ctx.getMatrices();
        for (int i = 0; i < 40; i++) {
            double ang = i * (360.0 / 40) + (hash(i) - 0.5) * 6.0;
            double lenK = 0.10 + 0.22 * hash(i + 100);
            double r0 = (0.16 + ((u * 0.11 + hash(i + 200)) % 1.0) * 0.45) * diag;
            double r1 = r0 + lenK * diag;
            float al = k * (0.18f + 0.32f * (float) hash(i + 300));
            m.push();
            m.translate(w / 2.0f, h / 2.0f, 0.0f);
            m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) ang));
            ctx.fill((int) r0, -1, (int) r1, 1, argb(al, 0xE8FFF4));
            m.pop();
        }
    }
}
