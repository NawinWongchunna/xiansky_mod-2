package dev.ascension.rings;

/**
 * เวลาของคัทซีน "บรรลุขั้นหยวนอิง" (ปุ่ม O) — server/client ใช้ร่วมกัน (หน่วย tick, 20 tick = 1 วินาที)
 *
 *   SETTLE  0-50    : นั่งขัดสมาธิ ค่ายกลลายยันต์เรืองขึ้นใต้เท้า กล้องเริ่มถอย
 *   GATHER  30-170  : พลังวิญญาณฟ้าดินไหลวนเข้าตันเถียน ทารกวิญญาณค่อย ๆ ก่อตัวเหนือศีรษะ
 *   AWAKEN  170-200 : ทารกวิญญาณลืมตา คลื่นกระแทก + ระฆัง (ผ่านตรงนี้ = บรรลุจริง)
 *   ASCEND  190-330 : ออร่าพุ่งทะลุฟ้า แตกเป็น "ต้นไม้สายฟ้า" ปกคลุมท้องฟ้า (ตามภาพอ้างอิง)
 *   HOLD    330-430 : ต้นไม้ออร่าเต็มที่ เสาแสงรอบทิศ ฟ้าคำราม
 *   FADE    430-500 : ต้นไม้สลายเป็นละอองแสง ทารกวิญญาณหลอมกลับเข้าตัว
 */
public final class CultTimeline {
    public static final int SETTLE = 50;
    public static final int GATHER_START = 30;
    public static final int SOUL_BORN = 60;
    public static final int AWAKEN = 170;
    public static final int AWAKEN_END = 200;
    public static final int ASCEND = 190;
    public static final int TREE_FULL = 330;
    public static final int FADE = 430;
    public static final int TOTAL = 500;
    /** ผ่านจุดนี้ = ได้ขั้นหยวนอิงจริง (ถูกยกเลิกก่อนหน้านี้ = ไม่ได้) */
    public static final int GRANT_AT = AWAKEN + 6;
    /** กดข้ามฉากได้หลังจากนี้ (กดซ้ำปุ่ม O) */
    public static final int SKIP_AFTER = 90;

    private CultTimeline() {}

    public static float clamp01(double x) {
        return (float) Math.max(0.0, Math.min(1.0, x));
    }

    public static double smooth(double x) {
        double t = Math.max(0.0, Math.min(1.0, x));
        return t * t * (3.0 - 2.0 * t);
    }

    public static double smoother(double x) {
        double t = Math.max(0.0, Math.min(1.0, x));
        return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
    }

    /** ค่า 0..1 ระหว่าง a..b (เรียบ) */
    public static double between(double t, double a, double b) {
        return smooth((t - a) / (b - a));
    }

    /** ความเข้มของฉากโดยรวม: 0 = ไม่มี/จบแล้ว 1 = เต็ม (ค่อย ๆ จางตอนท้าย) */
    public static double presence(double t) {
        return 1.0 - smooth((t - FADE) / (TOTAL - FADE));
    }
}
