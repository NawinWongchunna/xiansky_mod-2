package dev.ascension.rings;

/**
 * เวลาของคัทซีน "บรรลุขั้นหยวนอิง" (ปุ่ม O) — server/client ใช้ร่วมกัน (หน่วย tick, 20 tick = 1 วินาที)
 *
 * สองจังหวะ:
 *   ด่าน 1 GATHER (t = tick นับจากกด O ครั้งแรก): นั่งสมาธิ รวบรวมพลังธรรมชาติจากต้นไม้/หญ้ารอบตัวเข้าสู่ร่างเรื่อย ๆ
 *       ฟ้าค่อย ๆ มืดเป็นท้องฟ้าดาว ดาวโคจร — กด O อีกครั้ง (หลัง GATHER_MIN) หรือรอครบ cultGatherMaxTicks จึงเข้าด่าน 2
 *   ด่าน 2 (u = tick นับจากเริ่มด่าน 2):
 *       RISE    0-110   : ร่างลอยขึ้นทั้งที่นั่งขัดสมาธิ
 *       ORB     14-176  : ลูกแก้วสีเขียว(ไม้/ชีวิต) กับสีแดง(โลหิต/ไฟ) โคจรเข้าหากันเร็วขึ้นเรื่อย ๆ
 *       FUSE    176     : ลูกแก้วชนกันหลอมเป็นหยวนอิง (ผ่านจุดนี้ = บรรลุจริง)
 *       BURST   204     : ออร่าธรรมชาติระเบิด คนใกล้ ๆ ปลิว / ออร่าพุ่งทะลุฟ้าเป็นต้นไม้สายฟ้า
 *       DIVE    372-394 : กล้องพุ่งจากฟ้าลงมาหาใบหน้าอย่างรวดเร็ว แล้วจับหน้าตัวละคร
 *       GROW    396-506 : คลื่นชีวิตแผ่ออกจากตัว ต้นไม้/หญ้า/พืชผลโตเต็มที่
 *       STAND   440-480 : ร่างลงมายืนบนพื้น ต้นไม้สายฟ้าสลายกลับเข้าตัว
 *       SLASH   528     : ฟาดคลื่นกระบี่ขึ้นฟ้า ถึงชั้นเมฆที่ HIT (562) แหวกเมฆเป็นสองส่วน
 *       TOTAL   730     : จบ
 */
public final class CultTimeline {
    // ---- ด่าน 1
    /** ต้องรวมปราณอย่างน้อยเท่านี้ (6 วินาที) จึงกด O ซ้ำเพื่อทะลวงได้ */
    public static final int GATHER_MIN = 120;
    /** ท้องฟ้าค่อย ๆ กลายเป็นกลางคืนภายในเวลานี้ */
    public static final int NIGHT_RAMP = 260;

    // ---- ด่าน 2 (u)
    public static final int RISE = 110;
    public static final int ORB_IN = 14;
    public static final int FUSE = 176;
    /** ผ่านจุดนี้ = ได้ขั้นหยวนอิงจริง (ถูกยกเลิกก่อนหน้านี้ = ไม่ได้) */
    public static final int GRANT_AT = FUSE + 4;
    public static final int BURST = 204;
    public static final int TREE_FULL = 330;
    public static final int DIVE = 372;
    public static final int FACE = 394;
    public static final int GROW_START = 396;
    public static final int GROW_DUR = 110;
    public static final int STAND = 440;
    public static final int STAND_END = 480;
    public static final int TREE_DISSOLVE = 450;
    public static final int TREE_GONE = 525;
    public static final int SLASH_ARM = 500;
    public static final int SLASH = 528;
    public static final int HIT = 562;
    public static final int FADE = 690;
    public static final int TOTAL = 730;

    /** ชั้นเมฆอยู่สูงจากพื้นที่นั่งเท่านี้ (บล็อก) */
    public static final double DECK_H = 170.0;
    /** ร่างลอยสูงสุด (บล็อก) */
    public static final double RISE_H = 2.9;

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

    /** ความสูงลอยของร่าง (บล็อก) ที่เวลา u ของด่าน 2 (u < 0 = ยังนั่งติดพื้น) */
    public static double rise(double u) {
        if (u <= 0) return 0.0;
        double up = smoother(u / RISE);
        double down = smoother((u - STAND) / (double) (STAND_END - STAND));
        return RISE_H * up * (1.0 - down);
    }

    /** ท่านั่งขัดสมาธิ 1 = นั่ง, 0 = ยืน (ลุกขึ้นยืนตอนลงพื้น) */
    public static double seat(double u) {
        return 1.0 - smoother((u - (STAND + 14)) / (double) (STAND_END - STAND - 14));
    }

    /** รัศมีคลื่นชีวิต (บล็อก) ตามเวลา u */
    public static double growRadius(double u, double maxR) {
        return maxR * smoother((u - GROW_START) / (double) GROW_DUR);
    }
}
