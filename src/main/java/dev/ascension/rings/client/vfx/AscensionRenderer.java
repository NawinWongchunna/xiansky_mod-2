package dev.ascension.rings.client.vfx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.ascension.rings.AscensionMod;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * ตัวช่วยวาด VFX ในโลกที่ทุกสกิลใช้ร่วมกัน: ข้อมูลเฟรม (กล้อง/เมทริกซ์), สถานะ GL สำหรับแสงบวก, และ {@link Batch} สำหรับ quad มี texture
 */
public final class AscensionRenderer {
    private AscensionRenderer() {}

    static Identifier tex(String name) {
        return new Identifier(AscensionMod.MOD_ID, "textures/vfx/" + name + ".png");
    }

    /** ข้อมูลต่อเฟรมของผู้เล่นหนึ่งคน */
    static final class Frame {
        Matrix4f m;
        Vec3d cam, camRight, camUp;
        float t;
        Vec3d pos, start;
        float out;
    }

    /** เตรียมข้อมูลกล้อง/เมทริกซ์ของเฟรมนี้ (ใช้ร่วมกับ SwordRenderer) */
    static Frame makeFrame(WorldRenderContext ctx) {
        Camera camera = ctx.camera();
        Quaternionf rot = camera.getRotation();
        Vector3f r = new Vector3f(-1, 0, 0).rotate(rot);
        Vector3f u = new Vector3f(0, 1, 0).rotate(rot);
        Frame f = new Frame();
        f.m = ctx.matrixStack().peek().getPositionMatrix();
        f.cam = camera.getPos();
        f.camRight = new Vec3d(r.x, r.y, r.z);
        f.camUp = new Vec3d(u.x, u.y, u.z);
        return f;
    }

    static void beginWorldState() {
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    static void endWorldState() {
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    // ------------------------------------------------------------------
    // ตัวช่วยวาด quad (Tessellator + POSITION_TEXTURE_COLOR, ไม่โดน lighting = เรืองแสง)
    // ------------------------------------------------------------------

    static final class Batch {
        private final BufferBuilder buf;
        private final Frame f;
        private float tr = 1f, tg = 1f, tb = 1f;

        /** ย้อมสีให้ quad ถัดไป (ภาพนุ่มเป็นสีขาว/ทองอยู่แล้ว ย้อมเป็นแดงได้) */
        void tint(float r, float g, float b) {
            tr = r;
            tg = g;
            tb = b;
        }

        Batch(Identifier texture, boolean additive, Frame f) {
            this.f = f;
            RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.enableBlend();
            if (additive) {
                RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
            } else {
                RenderSystem.defaultBlendFunc();
            }
            buf = Tessellator.getInstance().getBuffer();
            buf.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        }

        /** center เป็นพิกัดโลก, right/up คือเวกเตอร์ครึ่งขนาด */
        void quad(Vec3d center, Vec3d right, Vec3d up, float alpha) {
            if (alpha <= 0f) return;
            Vec3d c = center.subtract(f.cam);
            vert(c.subtract(right).subtract(up), 0f, 1f, alpha);
            vert(c.add(right).subtract(up), 1f, 1f, alpha);
            vert(c.add(right).add(up), 1f, 0f, alpha);
            vert(c.subtract(right).add(up), 0f, 0f, alpha);
        }

        /** หันเข้าหากล้อง พร้อมหมุน roll */
        void billboard(Vec3d center, double halfSize, double roll, float alpha) {
            double cs = Math.cos(roll), sn = Math.sin(roll);
            Vec3d right = f.camRight.multiply(cs).add(f.camUp.multiply(sn)).multiply(halfSize);
            Vec3d up = f.camUp.multiply(cs).subtract(f.camRight.multiply(sn)).multiply(halfSize);
            quad(center, right, up, alpha);
        }

        /** แถบยาวตามทิศ dir (หัว comet ชี้ไปทาง dir) หันหน้าเข้ากล้อง */
        void streak(Vec3d center, Vec3d dir, double length, double width, float alpha) {
            Vec3d rel = center.subtract(f.cam);
            Vec3d side = dir.crossProduct(rel);
            if (side.lengthSquared() < 1e-6) return;
            side = side.normalize().multiply(width / 2.0);
            quad(center, dir.multiply(length / 2.0), side, alpha);
        }

        /** quad ที่ตัดภาพด้านบนออก: texture v ไล่จาก v0 (ขอบบน) ถึง 1 (ขอบล่าง) */
        void quadV(Vec3d center, Vec3d right, Vec3d up, float alpha, float v0) {
            if (alpha <= 0f) return;
            Vec3d c = center.subtract(f.cam);
            vert(c.subtract(right).subtract(up), 0f, 1f, alpha);
            vert(c.add(right).subtract(up), 1f, 1f, alpha);
            vert(c.add(right).add(up), 1f, v0, alpha);
            vert(c.subtract(right).add(up), 0f, v0, alpha);
        }

        /** billboard สี่เหลี่ยมผืนผ้า (กว้าง halfW, สูง halfH) พร้อมหมุน roll */
        void billboardRect(Vec3d center, double halfW, double halfH, double roll, float alpha) {
            double cs = Math.cos(roll), sn = Math.sin(roll);
            Vec3d right = f.camRight.multiply(cs).add(f.camUp.multiply(sn)).multiply(halfW);
            Vec3d up = f.camUp.multiply(cs).subtract(f.camRight.multiply(sn)).multiply(halfH);
            quad(center, right, up, alpha);
        }

        /**
         * ตัดเป็นพัด (sector) ของ sprite วงกลมรอบกึ่งกลางภาพ ตั้งแต่มุม a0 ถึง a1 (เรเดียน, วัดในพิกัด texture ที่แกน y ชี้ลง)
         * alpha ไล่จาก 0 ที่ขอบ a0 ขึ้นไปเต็มที่ภายใน fadeWidth (ใช้ทำเอฟเฟกต์ "โผล่ออกมาจากผิวน้ำ")
         * right/up คือเวกเตอร์ครึ่งขนาดของ sprite ทั้งภาพ
         */
        void sector(Vec3d center, Vec3d right, Vec3d up, double a0, double a1, double fadeWidth, float alpha) {
            if (alpha <= 0f || a1 <= a0) return;
            Vec3d c = center.subtract(f.cam);
            int n = Math.max(1, (int) Math.ceil((a1 - a0) / 0.04));
            double step = (a1 - a0) / n;
            for (int i = 0; i < n; i++) {
                double s0 = a0 + i * step, s1 = s0 + step;
                double mid = (s0 + s1) * 0.5;
                float a = alpha * (float) smoothStep((mid - a0) / fadeWidth);
                if (a <= 0f) continue;
                float u0 = (float) (0.5 + 0.5 * Math.cos(s0)), v0 = (float) (0.5 + 0.5 * Math.sin(s0));
                float u1 = (float) (0.5 + 0.5 * Math.cos(s1)), v1 = (float) (0.5 + 0.5 * Math.sin(s1));
                vert(c, 0.5f, 0.5f, a);
                vert(c.add(right.multiply(2 * u0 - 1)).add(up.multiply(1 - 2 * v0)), u0, v0, a);
                vert(c.add(right.multiply(2 * u1 - 1)).add(up.multiply(1 - 2 * v1)), u1, v1, a);
                vert(c.add(right.multiply(2 * u1 - 1)).add(up.multiply(1 - 2 * v1)), u1, v1, a);
            }
        }

        private static double smoothStep(double x) {
            double t = Math.max(0.0, Math.min(1.0, x));
            return t * t * (3.0 - 2.0 * t);
        }

        /**
         * แถบริบบิ้นตรงต่อกันได้: (l0,r0) = ขอบซ้าย/ขวาที่จุดแรก (พิกัดโลก), (l1,r1) = ที่จุดถัดไป — alpha แยกต่อจุด
         * texture ต้องเป็นแบบ "เส้นนุ่ม" (u = ข้ามความกว้าง, v = ตามความยาว)
         */
        void strip(Vec3d l0, Vec3d r0, float a0, Vec3d l1, Vec3d r1, float a1) {
            if (a0 <= 0f && a1 <= 0f) return;
            vert(l0.subtract(f.cam), 0f, 0f, a0);
            vert(r0.subtract(f.cam), 1f, 0f, a0);
            vert(r1.subtract(f.cam), 1f, 1f, a1);
            vert(l1.subtract(f.cam), 0f, 1f, a1);
        }

        private void vert(Vec3d p, float u, float v, float a) {
            buf.vertex(f.m, (float) p.x, (float) p.y, (float) p.z).texture(u, v).color(tr, tg, tb, a).next();
        }

        void end() {
            Tessellator.getInstance().draw();
        }
    }
}
