package dev.ascension.rings.client.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.ascension.rings.WuyouTimeline;
import dev.ascension.rings.client.AscensionClient;
import dev.ascension.rings.client.wuyou.WuyouState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/** HUD วิชาคุมกระบี่: แถบสกิล (R เปลี่ยน / คลิกซ้ายใช้) (พร้อมคูลดาวน์) + ชื่อสกิลกลางจอ + คำใบ้ + แฟลชตอนกระบี่ยักษ์ฟันลงพื้น */
public final class WuyouHud {
    private WuyouHud() {}

    private static int argb(float a, int rgb) {
        int al = Math.max(0, Math.min(255, (int) (a * 255f)));
        return (al << 24) | (rgb & 0xFFFFFF);
    }

    public static void render(DrawContext ctx, float td) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden || !WuyouState.localMode()) return;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        WuyouState.Run run = WuyouState.local();
        boolean active = run != null && run.endAt < 0;

        // ---- แถบสกิล (ขวากลางจอ)
        final int rowW = 112, rowH = 20, gap = 3;
        int x0 = w - rowW - 6;
        int y0 = h / 2 - (WuyouTimeline.SKILLS * (rowH + gap)) / 2;
        ctx.drawTextWithShadow(mc.textRenderer, Text.translatable("hud.ascension_rings.sw_header"), x0, y0 - 12, 0xFFE9A8);
        for (int i = 0; i < WuyouTimeline.SKILLS; i++) {
            int y = y0 + i * (rowH + gap);
            boolean on = active && run.kind == i;
            boolean sel = i == WuyouState.selected;
            float cd = WuyouState.cooldownFrac(i, td);
            ctx.fill(x0, y, x0 + rowW, y + rowH, argb(0.62f, 0x14110A));
            if (cd > 0.001f) {
                int ch = (int) (rowH * cd);
                ctx.fill(x0, y + rowH - ch, x0 + rowW, y + rowH, argb(0.55f, 0x000000));
            }
            int border = on || sel ? 0xFFFFE7A0 : (cd > 0.001f ? 0x88705A30 : 0xCCC9A24A);
            ctx.fill(x0, y, x0 + rowW, y + 1, border);
            ctx.fill(x0, y + rowH - 1, x0 + rowW, y + rowH, border);
            ctx.fill(x0, y, x0 + 1, y + rowH, border);
            ctx.fill(x0 + rowW - 1, y, x0 + rowW, y + rowH, border);
            if (on) ctx.fill(x0 + 1, y + 1, x0 + rowW - 1, y + rowH - 1, argb(0.18f, 0xFFE9A8));
            if (sel) {
                // แถวที่เลือกอยู่ (คลิกซ้ายเพื่อใช้): แถบทองซ้าย + พื้นสว่าง + กะพริบตอนเพิ่งเลือก
                float flash = Math.max(0f, 1f - (WuyouState.clientTick + td - WuyouState.selAt) / 8f);
                ctx.fill(x0 + 1, y + 1, x0 + rowW - 1, y + rowH - 1, argb(0.16f + 0.30f * flash, 0xFFE9A8));
                ctx.fill(x0 - 5, y, x0 - 2, y + rowH, 0xFFFFE7A0);
                ctx.fill(x0 - 8, y + rowH / 2 - 1, x0 - 5, y + rowH / 2 + 1, 0xFFFFE7A0);
            }

            String key = AscensionClient.SW_KEYS[i] == null ? "?" : AscensionClient.SW_KEYS[i].getBoundKeyLocalizedText().getString();
            ctx.fill(x0 + 2, y + 2, x0 + 18, y + rowH - 2, argb(0.85f, on ? 0xFFE9A8 : 0x3A2F14));
            ctx.drawCenteredTextWithShadow(mc.textRenderer, Text.literal(key), x0 + 10, y + 6, on ? 0x2A1E00 : 0xFFE9A8);
            ctx.drawTextWithShadow(mc.textRenderer, Text.translatable("hud.ascension_rings.sw_skill_" + i), x0 + 22, y + 6,
                    cd > 0.001f ? 0xFF9A9A9A : (on ? 0xFFFFF4C8 : 0xFFFFFFFF));
            if (cd > 0.001f) {
                int secs = (int) Math.ceil(cd * WuyouState.CD_TOTAL[i] / 20.0);
                ctx.drawTextWithShadow(mc.textRenderer, Text.literal(secs + "s"), x0 + rowW - 18, y + 6, 0xFFFFD27A);
            }
        }

        ctx.drawCenteredTextWithShadow(mc.textRenderer, Text.translatable("hud.ascension_rings.sw_controls"),
                x0 + rowW / 2, y0 + WuyouTimeline.SKILLS * (rowH + gap) + 1, 0xFFCDB98A);

        // ---- โดเมนกระบี่ไร้ขอบเขต: ฟ้ามืด/ขอบจอดำ (อยู่ในเขตโดเมนของใครก็ตาม)
        float dark = WuyouState.domainDark(td);
        if (dark > 0.01f) {
            ctx.fill(0, 0, w, h, argb(0.22f * dark, 0x0A0704));
            int e = Math.max(24, h / 4);
            ctx.fillGradient(0, 0, w, e, argb(0.55f * dark, 0x000000), 0x00000000);
            ctx.fillGradient(0, h - e, w, h, 0x00000000, argb(0.55f * dark, 0x000000));
        }

        // ---- ทะเลโลหิต: ขอบจอแดงเลือด (ตามความแดงของฟ้า)
        float red = WuyouState.bloodSky(td);
        if (red > 0.01f) {
            ctx.fill(0, 0, w, h, argb(0.12f * red, 0x3A0004));
            int e = Math.max(28, h / 3);
            ctx.fillGradient(0, 0, w, e, argb(0.55f * red, 0x4A0006), 0x00000000);
            ctx.fillGradient(0, h - e, w, h, 0x00000000, argb(0.60f * red, 0x4A0006));
        }

        // ---- ท่ากระบี่ปัจจุบัน (กดปุ่มสลับท่า)
        WuyouState.Stance stance = WuyouState.stanceOf(mc.player.getUuid());
        String stKey = AscensionClient.SW_STANCE_KEY == null ? "H" : AscensionClient.SW_STANCE_KEY.getBoundKeyLocalizedText().getString();
        ctx.drawCenteredTextWithShadow(mc.textRenderer,
                Text.translatable("hud.ascension_rings.sw_stance_" + stance.cur).append(Text.literal("  [" + stKey + "]")),
                x0 + rowW / 2, y0 + WuyouTimeline.SKILLS * (rowH + gap) + 12, 0xFFFFE7A0);

        // ---- คำใบ้ของสกิลที่กำลังใช้
        if (active) {
            String hint = null;
            if (run.kind == WuyouTimeline.RIDE) hint = "hud.ascension_rings.sw_hint_0";
            else if (run.kind == WuyouTimeline.ARRAY && run.launchAt < 0) hint = "hud.ascension_rings.sw_hint_1";
            else if (run.kind == WuyouTimeline.RAIN && run.releasedAt < 0) hint = "hud.ascension_rings.sw_hint_2";
            else if (run.kind == WuyouTimeline.BAGUA && run.stormAt < 0 && run.ticks >= WuyouTimeline.BAGUA_READY) hint = "hud.ascension_rings.sw_hint_4";
            else if (run.kind == WuyouTimeline.DOMAIN && run.ticks > WuyouTimeline.DOMAIN_CHARGE && run.ticks < WuyouTimeline.domainWaveEnd()) hint = "hud.ascension_rings.sw_hint_6";
            else if (run.kind == WuyouTimeline.BLOOD && run.ticks > WuyouTimeline.BLOOD_OPEN && run.ticks < WuyouTimeline.bloodFloodEnd()) hint = "hud.ascension_rings.sw_hint_7";
            if (hint != null) {
                ctx.drawCenteredTextWithShadow(mc.textRenderer, Text.translatable(hint), w / 2, h - 72, 0xFFFFE7A0);
            }
        }

        // ---- ชื่อสกิล: ตัวเล็ก จางเร็ว อยู่เหนือแถบสกิลด้านขวา ไม่บังจอ
        float since = WuyouState.clientTick + td - WuyouState.titleAt;
        if (WuyouState.titleKind >= 0 && since >= 0 && since < 30) {
            float a = (float) (WuyouTimeline.smoother(since / 4f) * (1.0 - WuyouTimeline.smoother((since - 14f) / 16f)));
            if (a > 0.04f) {
                ctx.drawTextWithShadow(mc.textRenderer, Text.translatable(WuyouState.titleKey(WuyouState.titleKind)),
                        x0, y0 - 24, argb(a, 0xFFE9A8));
            }
        }

        // ---- แฟลชตอนกระบี่ยักษ์ฟันลงพื้น / ปากั้วระเบิด
        if (run != null) {
            float fl = 0f;
            if (run.kind == WuyouTimeline.GIANT) {
                float k = run.ticks + td - WuyouTimeline.giantImpact();
                if (k >= 0 && k < 10) fl = 0.55f * (1f - k / 10f);
            } else if (run.kind == WuyouTimeline.BLOOD) {
                float k = run.ticks + td - WuyouTimeline.BLOOD_OPEN;
                if (k >= 0 && k < 14) fl = 0.60f * (1f - k / 14f);
            } else if (run.kind == WuyouTimeline.DOMAIN) {
                float k = run.ticks + td - WuyouTimeline.DOMAIN_CHARGE;
                if (k >= 0 && k < 12) fl = 0.65f * (1f - k / 12f);
            } else if (run.kind == WuyouTimeline.BAGUA && run.stormAt >= 0) {
                float k = run.ticks + td - run.stormAt - WuyouTimeline.BAGUA_BLAST;
                if (k >= 0 && k < 8) fl = 0.30f * (1f - k / 8f);
            }
            if (fl > 0.01f) ctx.fill(0, 0, w, h, argb(fl, run.kind == WuyouTimeline.BLOOD ? 0xFF2A2A : 0xFFF6DC));
        }
    }
}
