package dev.ascension.rings.client.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.math.Vec3d;

/**
 * วาด {@link Mesh} ด้วยแสงที่คำนวณเอง (Lambert + rim light) ลงบนบัฟเฟอร์ POSITION_COLOR
 * จุดยอดที่ spec > 0 จะได้ผิวโลหะ: สะท้อน "ฉากจำลอง" (พื้นมืด/ฟ้าสว่าง/แถบขอบฟ้า/ดวงอาทิตย์/ไฟแผ่น)
 * ตามทิศมองจริง — แผ่นเรียบหมุนแล้วแสงวิ่งไล่ตามใบกระบี่ ไม่เป็นสีเรียบแบบดินน้ำมัน
 */
final class MeshRender {
    private static final Vec3d LIGHT = new Vec3d(0.40, 0.80, 0.45).normalize();
    private static final Vec3d PANEL_A = new Vec3d(0.20, 0.95, 0.25).normalize();
    private static final Vec3d PANEL_B = new Vec3d(0.75, 0.25, -0.60).normalize();

    /** พารามิเตอร์แสง */
    static final class Lit {
        final float ambient, rimK;
        final float[] rim;

        Lit(float ambient, float rimK, float[] rim) {
            this.ambient = ambient;
            this.rimK = rimK;
            this.rim = rim;
        }
    }

    static final Lit NEUTRAL = new Lit(0.55f, 0.35f, new float[]{0.8f, 0.85f, 1.0f});

    private MeshRender() {}

    private static double sstep(double a, double b, double x) {
        double t = (x - a) / (b - a);
        t = t < 0 ? 0 : Math.min(t, 1);
        return t * t * (3 - 2 * t);
    }

    /** ฉากจำลองที่กระบี่โลหะสะท้อน (ทิศโลกจริง y = ขึ้น) — เรียบง่าย ไม่ใช้ pow/exp เพื่อให้ถูกเมื่อมีกระบี่เป็นพันเล่ม */
    private static float[] env(double rx, double ry, double rz) {
        double h = ry;
        double sk = sstep(-0.04, 0.05, h);
        double hh = h < 0 ? 0 : Math.min(h, 1);
        double sq = Math.sqrt(hh);
        double skyR = 1.0 + (0.60 - 1.0) * sq, skyG = 1.0 + (0.76 - 1.0) * sq, skyB = 1.0 + (0.98 - 1.0) * sq;
        double x = Math.max(0.0, 1.0 + h);
        double g = 0.30 + 0.32 * x * Math.sqrt(x);
        double gr = g * 1.05, gg = g, gb = g * 0.93;
        double r = gr + (skyR - gr) * sk, gc = gg + (skyG - gg) * sk, b = gb + (skyB - gb) * sk;
        r = r * 0.84 + 0.16;
        gc = gc * 0.84 + 0.16;
        b = b * 0.84 + 0.16;
        double q = h / 0.09;
        double band = 0.40 / (1.0 + q * q * q * q);
        r += band;
        gc += band;
        b += band;
        double s = Math.max(0.0, rx * LIGHT.x + ry * LIGHT.y + rz * LIGHT.z);
        double s2 = s * s, s4 = s2 * s2, s8 = s4 * s4, s16 = s8 * s8, s32 = s16 * s16;
        double sun = 2.4 * s32 * s16 + 0.30 * s8;
        r += sun;
        gc += sun * 0.98;
        b += sun * 0.92;
        double pa = sstep(0.88, 0.93, rx * PANEL_A.x + ry * PANEL_A.y + rz * PANEL_A.z) * 1.1;
        r += pa;
        gc += pa;
        b += pa;
        double pb = sstep(0.85, 0.92, rx * PANEL_B.x + ry * PANEL_B.y + rz * PANEL_B.z) * 0.9;
        r += pb * 0.80;
        gc += pb * 0.92;
        b += pb;
        return new float[]{(float) r, (float) gc, (float) b};
    }

    static void draw(AscensionRenderer.Frame f, Mesh m, Lit lit, float alphaMul, boolean additive) {
        draw(f, m, lit, alphaMul, additive, 0f);
    }

    /**
     * edgeBoost > 0 = ความโปร่งแบบเฟรสเนล (ผิวโปร่งแสงอย่างวิญญาณ/น้ำแข็ง): ตรงกลางที่หันเข้ากล้องจางลง (1 - edgeBoost)
     * ส่วนขอบที่เฉียงกับสายตาทึบขึ้นเต็มที่ — ใช้คู่กับการบวกแสง
     */
    static void draw(AscensionRenderer.Frame f, Mesh m, Lit lit, float alphaMul, boolean additive, float edgeBoost) {
        if (m.count == 0 || alphaMul <= 0.003f) return;
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        RenderSystem.enableBlend();
        if (additive) RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SrcFactor.SRC_ALPHA, com.mojang.blaze3d.platform.GlStateManager.DstFactor.ONE);
        else RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(!additive);

        BufferBuilder buf = Tessellator.getInstance().getBuffer();
        buf.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        double[] d = m.d;
        for (int i = 0; i < m.count; i++) {
            int o = i * Mesh.STRIDE;
            double cx = d[o] - f.cam.x, cy = d[o + 1] - f.cam.y, cz = d[o + 2] - f.cam.z;
            double nx = d[o + 3], ny = d[o + 4], nz = d[o + 5];
            double len = Math.sqrt(cx * cx + cy * cy + cz * cz);
            double tx = 0, ty = 1, tz = 0;
            if (len > 1.0e-6) {
                tx = -cx / len;
                ty = -cy / len;
                tz = -cz / len;
            }
            double facing = nx * tx + ny * ty + nz * tz;
            if (d[o + 11] > 0.5 && facing < 0) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
                facing = -facing;
            }
            double nl = Math.max(0.0, nx * LIGHT.x + ny * LIGHT.y + nz * LIGHT.z);
            double rq = 1.0 - Math.min(1.0, Math.abs(facing));
            double rim = rq * rq * Math.sqrt(rq);
            float emis = (float) d[o + 9];
            float sh = (float) (lit.ambient + 0.55 * nl);
            float k = sh * (1f - emis) + emis;
            float rk = (float) (rim * lit.rimK);
            float cr = (float) d[o + 6], cg = (float) d[o + 7], cb = (float) d[o + 8];
            float r = cr * k + rk * lit.rim[0];
            float g = cg * k + rk * lit.rim[1];
            float b = cb * k + rk * lit.rim[2];
            float spec = (float) d[o + 12];
            if (spec > 0.01f) {
                // ทิศสะท้อน R = 2(n·t)n − t  (t = ทิศจากจุดไปหากล้อง)
                double rx = 2 * facing * nx - tx, ry = 2 * facing * ny - ty, rz = 2 * facing * nz - tz;
                float[] e = env(rx, ry, rz);
                boolean gold = cb < 0.6f; // ส่วนสีทอง: สะท้อนแล้วย้อมสีทอง เก็บสีเนื้อไว้มากกว่าเหล็ก
                float tk = gold ? 1f : 0.28f;
                float tr = 1f + (cr * 1.12f - 1f) * tk, tg = 1f + (cg * 1.12f - 1f) * tk, tb = 1f + (cb * 1.12f - 1f) * tk;
                float dk = 1f - (gold ? 0.55f : 0.86f) * spec;
                double q = 1.0 - Math.min(1.0, Math.abs(facing));
                float fres = (float) (0.62 + 0.38 * q * q * q) * spec * (gold ? 1.18f : 1f);
                float rimK2 = rk * 0.5f * (1f - spec * 0.6f);
                r = cr * k * dk + e[0] * tr * fres + rimK2 * lit.rim[0];
                g = cg * k * dk + e[1] * tg * fres + rimK2 * lit.rim[1];
                b = cb * k * dk + e[2] * tb * fres + rimK2 * lit.rim[2];
            }
            float va = (float) d[o + 10] * alphaMul;
            if (edgeBoost > 0f) {
                double qq = 1.0 - Math.min(1.0, Math.abs(facing));
                va *= (1f - edgeBoost) + edgeBoost * (float) Math.min(1.0, Math.pow(qq, 0.7) * 1.25);
            }
            buf.vertex(f.m, (float) cx, (float) cy, (float) cz)
                    .color(Math.min(1f, r), Math.min(1f, g), Math.min(1f, b), va).next();
        }
        Tessellator.getInstance().draw();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
    }
}
