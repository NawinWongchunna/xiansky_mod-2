package dev.ascension.rings.client.vfx;

import dev.ascension.rings.WuyouTimeline;
import dev.ascension.rings.client.vfx.WuyouFx.Pose;
import dev.ascension.rings.client.wuyou.WuyouState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.UUID;

/**
 * ท่ากระบี่ 3 แบบ (ปุ่ม H):
 * 0 ถือที่มือ (เล่มเดียว) · 1 หลายเล่มเป็นรัศมีหลังตัว · 2 หลายเล่มอยู่หลังตัวแล้วชี้ไปข้างหน้า (เล็ง)
 * เปลี่ยนท่าแล้วกระบี่แต่ละเล่มบินเป็นเส้นโค้งไปตำแหน่งใหม่ ทยอยกันเป็นระลอก
 * ท่าถือมือ: กระบี่ 71 เล่มที่เหลือ "รวมอยู่ในเล่มเดียว" — แยกออกเป็นฝูงตอนเปลี่ยนไปท่าหลัง และรวมกลับตอนกลับมาถือมือ
 */
final class WuyouStance {
    private static final int N = WuyouTimeline.SWORDS;
    private static final double[] AIM_R = {0.85, 1.45, 2.05};
    private static final double[] AIM_S = {0.50, 0.58, 0.66};
    private static final double HAND_S = 0.62;

    private WuyouStance() {}

    private static double sm(double x) {
        return WuyouTimeline.smoother(x);
    }

    /** กระบี่เล่มเดียวที่ถืออยู่ในมือขวา: ปลายชี้ไปข้างหน้าเฉียงขึ้น */
    static Pose handPose(PlayerEntity p, float td, double T) {
        Vec3d hand = WuyouState.hand(p, td);
        double yaw = Math.toRadians(MathHelper.lerpAngleDegrees(td, p.prevYaw, p.getYaw()));
        Vec3d fwd = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3d right = new Vec3d(-fwd.z, 0, fwd.x);
        double sway = Math.sin(T * 0.09) * 0.04;
        Vec3d a = WuyouFx.norm(fwd.multiply(0.80).add(right.multiply(0.16 + sway)).add(0, 0.40 + 0.03 * Math.sin(T * 0.07), 0));
        Vec3d guard = hand.add(a.multiply(WuyouSwordModel.GRIP * HAND_S * 0.45)).add(0, 0.02 * Math.sin(T * 0.08), 0);
        return WuyouFx.flying(guard, a, HAND_S, Math.PI * 0.5);
    }

    /** อยู่หลังตัวแล้วชี้ไปข้างหน้าตามทิศที่มอง (3 วง วงละ 24 เล่ม กางออกเล็กน้อยเหมือนปีก) */
    static Pose aimPose(int i, PlayerEntity p, float td, double T) {
        Vec3d eye = p.getLerpedPos(td).add(0, 1.45, 0);
        Vec3d look = WuyouFx.norm(p.getRotationVec(td));
        Vec3d cr = look.crossProduct(WuyouFx.UP);
        Vec3d right = cr.lengthSquared() > 1.0e-6 ? cr.normalize() : new Vec3d(-1, 0, 0);
        Vec3d up = WuyouFx.norm(right.crossProduct(look));
        int ring = i / 24, n = i % 24;
        double ang = n * Math.PI * 2 / 24 + ring * Math.PI / 24 + T * 0.006 * (ring % 2 == 0 ? 1 : -1);
        Vec3d radial = right.multiply(Math.cos(ang)).add(up.multiply(Math.sin(ang)));
        Vec3d tangent = right.multiply(-Math.sin(ang)).add(up.multiply(Math.cos(ang)));
        double bob = 0.05 * Math.sin(T * 0.07 + i * 0.6);
        Vec3d o = eye.subtract(look.multiply(0.55 + 0.12 * ring + bob)).add(radial.multiply(AIM_R[ring]));
        Vec3d a = WuyouFx.norm(look.add(radial.multiply(0.10 + 0.03 * ring)));
        return new Pose(o, a, WuyouFx.perp(a, tangent), AIM_S[ring]);
    }

    static Pose basePose(int stance, int i, PlayerEntity p, float td, double T) {
        return switch (stance) {
            case WuyouTimeline.ST_BACK -> {
                Vec3d feet = p.getLerpedPos(td);
                double yaw = MathHelper.lerpAngleDegrees(td, p.prevBodyYaw, p.bodyYaw);
                yield WuyouFx.haloPose(i, feet, yaw, T);
            }
            case WuyouTimeline.ST_AIM -> aimPose(i, p, td, T);
            default -> handPose(p, td, T);
        };
    }

    /**
     * วาดกระบี่ทั้งหมดของผู้เล่นตามท่าปัจจุบัน (รวมอนิเมชันเปลี่ยนท่า)
     * skip0 = 1 เมื่อกระบี่เล่มแรกกำลังบินไปทำสกิลอยู่ (ไม่วาดซ้ำ)
     */
    static void draw(UUID id, PlayerEntity p, int skip0, float alpha, float td, double T) {
        WuyouState.Stance st = WuyouState.stanceOf(id);
        double since = T - st.at;
        boolean moving = since < WuyouTimeline.STANCE_DUR + 2;
        Vec3d feet = p.getLerpedPos(td);
        final Mesh SOLID = WuyouRenderer.SOLID, GLOW = WuyouRenderer.GLOW;

        double yaw = Math.toRadians(MathHelper.lerpAngleDegrees(td, p.prevBodyYaw, p.bodyYaw));
        Vec3d fwd = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3d side = new Vec3d(-fwd.z, 0, fwd.x);

        boolean handHero = st.cur == WuyouTimeline.ST_HAND || (moving && st.prev == WuyouTimeline.ST_HAND);
        for (int i = skip0; i < N; i++) {
            float al = alpha;
            Pose q;
            if (!moving) {
                if (st.cur == WuyouTimeline.ST_HAND && i > 0) continue;
                q = basePose(st.cur, i, p, td, T);
            } else {
                // ทยอยเป็นระลอก: ไปท่าถือมือ = เล่มท้ายไปก่อน, ออกจากท่าถือมือ = เล่มแรกออกก่อน
                double order = st.cur == WuyouTimeline.ST_HAND ? (N - 1 - i) : i;
                double delay = order * (10.0 / N);
                double u = WuyouTimeline.clamp01((since - delay) / (WuyouTimeline.STANCE_DUR - 10.0));
                double e = sm(u);
                Pose a = basePose(st.prev, i, p, td, T), b = basePose(st.cur, i, p, td, T);
                q = WuyouFx.lerp(a, b, e);
                // บินเป็นเส้นโค้งเหวี่ยงออกด้านข้างระหว่างทาง
                double amp = (0.5 + 1.6 * WuyouTimeline.hash(i, 9)) * Math.sin(Math.PI * e);
                Vec3d off = side.multiply((WuyouTimeline.hash(i, 3) - 0.5) * 2.0).add(0, (WuyouTimeline.hash(i, 4) - 0.2) * 1.4, 0);
                q.o = q.o.add(off.multiply(amp));
                if (i > 0) {
                    if (st.prev == WuyouTimeline.ST_HAND) al *= (float) WuyouTimeline.clamp01(e * 6.0);
                    else if (st.cur == WuyouTimeline.ST_HAND) al *= (float) WuyouTimeline.clamp01((1.0 - e) * 6.0);
                }
                // รอยแสงสั้น ๆ ตามกระบี่ที่กำลังบินเปลี่ยนท่า
                if (u > 0.02 && u < 0.97 && i % 3 == 0) {
                    Pose a2 = basePose(st.prev, i, p, td, T), b2 = basePose(st.cur, i, p, td, T);
                    Vec3d[] tr = new Vec3d[5];
                    for (int k = 0; k < 5; k++) {
                        double uk = WuyouTimeline.clamp01((since - delay - k * 0.9) / (WuyouTimeline.STANCE_DUR - 10.0));
                        double ek = sm(uk);
                        double ampk = (0.5 + 1.6 * WuyouTimeline.hash(i, 9)) * Math.sin(Math.PI * ek);
                        tr[k] = WuyouFx.lerp(a2, b2, ek).mid().add(off.multiply(ampk));
                    }
                    Vec3d wide = WuyouRenderer.wideToCam(WuyouFx.norm(tr[0].subtract(tr[4])), tr[0]);
                    GLOW.alpha = 0.30f * al;
                    GLOW.ribbonSmooth(tr, wide, 0.09 + 0.1 * q.s, 0.0, WuyouFx.GOLD, 1f);
                    GLOW.alpha = 1f;
                }
            }
            if (al < 0.02f) continue;
            if (i == 0 && handHero) {
                WuyouFx.draw(SOLID, GLOW, q, T, 2, al);
            } else {
                WuyouFx.draw(SOLID, null, q, T, 1, al);
            }
        }

        // แสงนุ่ม ๆ: ที่มือ (ท่าถือมือ) หรือหลังไหล่ (ท่าอื่น)
        if (st.cur == WuyouTimeline.ST_HAND && !moving) {
            Pose h = handPose(p, td, T);
            WuyouRenderer.flare(h.mid(), 1.3, T * 0.01, 0.10f * alpha);
            WuyouRenderer.spriteBB(WuyouRenderer.TEX_GLOW, h.o, 0.55, 0, 0.35f * alpha);
        } else {
            Vec3d back = feet.add(0, 1.45, 0).subtract(fwd.multiply(0.9));
            WuyouRenderer.flare(back, 1.6, T * 0.01, 0.16f * alpha);
        }

        // วงคลื่นแสงนุ่มตอนเปลี่ยนท่า
        if (moving && since >= 0 && since < 14) {
            double k = since / 14.0;
            Vec3d c = feet.add(0, 1.3, 0);
            WuyouRenderer.spriteBB(WuyouRenderer.TEX_RING, c, 0.8 + 2.8 * sm(k), 0, (float) (0.8 * (1.0 - k)) * alpha);
            WuyouRenderer.spriteBB(WuyouRenderer.TEX_GLOW, c, 1.6 * (1.0 - 0.4 * k), 0, (float) (0.45 * (1.0 - k)) * alpha);
        }
    }
}
