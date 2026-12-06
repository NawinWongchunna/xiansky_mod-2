package dev.ascension.rings;

/**
 * ค่าคงที่/เวลาของ "กระบี่เทพสงครามนรกเพลิงวิหค" (กด K ตอนไม่ได้อยู่ในโหมดกระบี่ L) ที่ server และ client ใช้ร่วมกัน
 *
 * ลำดับสกิล:
 *  K ครั้งที่ 1  RISE    พื้นสั่น+ร้าวมืด → "ขุดดินจริง" ทีละชั้นจากกลางออกขอบ (server ลบบล็อกตาม {@link #digTick},
 *                        client เห็นก้อนดินกระเด็นด้วยฟิสิกส์ + ฝุ่นพุ่ง จากตารางเดียวกัน) → ลาวาซึมที่ก้นหลุม
 *                        → ด้ามกระบี่ค่อย ๆ โผล่ ปีกกาง หางไฟลุก
 *                READY   กระบี่ลอยค้างในหลุม รอ K ครั้งที่ 2
 *  K ครั้งที่ 2  LAUNCH  ชักกระบี่ออกจากหลุม พุ่งขึ้นฟ้า กลับหัวที่จุดสูงสุด ดิ่งลงปักจุดที่เล็ง
 *                PLANTED ปักค้างเผาไหม้
 *  คลิกขวาที่กระบี่  RETRIEVE  กระบี่ลอยขึ้น เกลียวไฟพันตัว สลายเป็นสะเก็ดไฟไหลเข้ามือ (พื้นที่ขุดถูกคืนสภาพ)
 *                HELD      กระบี่อยู่ในมือ (โหมดกระบี่ในมือ): ปุ่มแถว Z X C … เลือกสกิล คลิกซ้ายร่าย G ชัก/เก็บ K เรียกลงหลุมอีกครั้ง
 *  คลิกซ้าย (HELD)   STRIKE    นกเพลิงพุ่งชน: รวมพลังเป็นนก → พุ่งตามแนวเล็ง → ชนระเบิด (WS_STATE: site = จุดกำเนิดนก, plant = จุดระเบิด,
 *                              cdx = y ผิวดินใต้จุดระเบิด, param = tick ที่บิน) แล้วกลับ HELD
 *                STOW      เก็บกระบี่เข้าตัว (กด G / เข้าโหมด L)
 *
 * กระบี่แต่ละเล่มของมอดนี้เป็น "เล่มใครเล่มมัน" — เล่มถัดไปเพิ่ม id ใหม่ต่อจาก {@link #SWORD_PHOENIX}
 */
public final class PhoenixTimeline {
    private PhoenixTimeline() {}

    /** id กระบี่ (ใช้ในแพ็กเก็ต) */
    public static final int SWORD_PHOENIX = 0;
    public static final int SWORDS = 1;

    // ---- เฟส
    public static final int NONE = 0, RISE = 1, READY = 2, LAUNCH = 3, PLANTED = 4, RETRIEVE = 5;
    /** โหมดกระบี่ในมือ: HELD ถือกระบี่ (รอใช้สกิล), STRIKE กำลังร่ายสกิลนกเพลิงพุ่งชน, STOW เก็บกระบี่เข้าตัว */
    public static final int HELD = 6, STRIKE = 7, STOW = 8;

    // ---- หลุม (ขุดจริง)
    /** รัศมีปากหลุม / จำนวนชั้นที่ขุดลงไป (ชั้นล่างสุดเป็นลาวา) */
    public static final double PIT_R = 3.4;
    public static final int PIT_DEPTH = 4;
    /** ความสูงของ "การ์ด" กระบี่เหนือผิวดิน: ซ่อนในหลุม / ลอยค้างตอนพร้อม */
    public static final double HIDDEN_H = -2.3;
    public static final double READY_H = 0.9;
    /** ความยาวใบ (ตรงกับ PhoenixSwordModel.LEN) และความลึกที่ปลายใบจมดินตอนปัก */
    public static final double BLADE_LEN = 3.7;
    public static final double SINK = 1.5;

    /** รัศมีของหลุมที่ชั้น layer (0 = บนสุด) ที่มุม ang: เรียวลงทีละชั้น ขอบไม่กลม — server ขุดตามนี้ client วาดขอบตามนี้ */
    public static double pitRadius(int layer, double ang) {
        double base = PIT_R - 0.38 * layer;
        double n = 0.30 * Math.sin(ang * 3 + 1.3) + 0.18 * Math.sin(ang * 5 + 0.4) + 0.10 * Math.sin(ang * 9 + 2.2);
        return Math.max(1.2, base + n * (1.0 - 0.15 * layer));
    }

    // ---- K ครั้งที่ 1 (tick นับจากกด): พื้นสั่น → ขุดดินจริงทีละชั้น → ลาวาซึม → ด้ามโผล่
    /** รอยร้าวแผ่ (ร้าวมืดก่อน แล้วค่อยเรืองเมื่อความร้อนดันขึ้นมา) */
    public static final int CRACK_END = 44;
    /** ขุดบล็อกจริง: เซลล์แรกถูกขุดที่ DIG_START เซลล์สุดท้าย (ชั้นลาวา) ที่ DIG_END — ลำดับตาม {@link #digTick} */
    public static final int DIG_START = 30, DIG_END = 100;
    /** ชั้นถัดลงไปเริ่มขุดห่างกันกี่ tick / ในชั้นเดียวกันขุดจากกลางออกขอบใช้เวลากี่ tick / ความเอียงเกลียวสว่านเป็น tick */
    public static final int LAYER_GAP = 14, RING_SPAN = 20, SWIRL = 6;
    /** ด้ามค่อย ๆ โผล่ (เริ่มเมื่อชั้นลาวาเกือบเสร็จ) */
    public static final int EMERGE_START = 94, EMERGE_END = 154;
    /** ปีกการ์ดกาง */
    public static final int UNFURL_START = 132, UNFURL_END = 172;
    /** หางไฟจากหงอนลุก / เข้าสู่ READY */
    public static final int IGNITE_START = 146, RISE_TOTAL = 182;
    /** เสียงขุดดิน (ดังกึกก้อง/ดินแตก/เศษกรวด ยาว ~5.5 วินาที) เริ่มก่อนขุด / เสียงด้ามโผล่เริ่มที่ tick นี้ */
    public static final int DIG_SOUND_AT = 12, RISE_SOUND_AT = 82;
    /** หินแมกมาที่ขอบหลุม (ดินถูกความร้อนเผา) ไล่เกิดหลังขุดเริ่มกี่ tick */
    public static final int RIM_DELAY = 26;

    private static int cellHash(int a, int b, int c, int seed) {
        int h = a * 73856093 ^ b * 19349663 ^ c * 83492791 ^ seed * 668265263;
        h ^= h >>> 13;
        h *= 1274126177;
        h ^= h >>> 16;
        return h;
    }

    /**
     * tick (นับจากกด K) ที่เซลล์บล็อก (dx,dz) ของชั้น layer (0 = ผิวดิน) ถูกขุด — -1 = ไม่อยู่ในหลุม
     * เหมือนสว่านเกลียวไฟ: ชั้นบนก่อน ในชั้นเดียวกันขุดจากแกนกลางออกไปผนัง (ขุดวนเป็นเกลียวเล็กน้อย) ชั้นล่างเริ่มตามมาห่างกัน LAYER_GAP
     * server ขุดบล็อกตามนี้ และ client คำนวณซ้ำเพื่อให้เศษดิน/ฝุ่นออกจากบล็อกที่หายไปจริง
     */
    public static int digTick(int layer, int dx, int dz, int seed) {
        if (layer < 0 || layer >= PIT_DEPTH) return -1;
        double rr = pitRadius(layer, Math.atan2(dz, dx));
        double d2 = (double) dx * dx + (double) dz * dz;
        if (d2 > rr * rr) return -1;
        double rn = Math.sqrt(d2) / rr;
        double swirl = (Math.atan2(dz, dx) / (2 * Math.PI) + 0.5) * SWIRL * (0.35 + 0.65 * rn);
        int jit = cellHash(dx, dz, layer, seed) & 3;
        int t = DIG_START + layer * LAYER_GAP + (int) Math.round(rn * RING_SPAN + swirl) + jit - 1;
        return Math.max(DIG_START + layer * LAYER_GAP, Math.min(DIG_END, t));
    }

    /** tick ที่หินแมกมาขอบหลุมของเซลล์ (dx,dz) เกิด — -1 = ไม่เกิด (สุ่มหนาแน่น ~18% ของวงแหวนรอบปากหลุม) */
    public static int rimTick(int dx, int dz, int seed) {
        double d = Math.sqrt((double) dx * dx + (double) dz * dz);
        if (d < PIT_R + 0.7 || d > PIT_R + 2.6) return -1;
        int h = cellHash(dx, dz, 91, seed);
        if (((h >>> 8) & 0xFF) >= 46) return -1;
        return DIG_START + RIM_DELAY + (int) Math.round((d - PIT_R - 0.7) * 7.0) + ((h >>> 20) & 7);
    }

    /** แรงสั่นของพื้น 0..1 ตามเฟสและเวลา (ใช้ทำกล้องสั่น) — ค่อยสั่นขึ้นก่อนขุด ระเบิดตอนเริ่มขุด สั่นต่ำ ๆ ตลอดการขุด */
    public static double shake(int phase, double t) {
        double s = 0.0;
        if (phase == RISE) {
            double a = t < 2 ? 0 : Math.min(1.0, (t - 2) / 26.0);
            s += 0.20 * a * a * (3 - 2 * a);
            double b = t - DIG_START;
            if (b > -3) s += (b < 0 ? (b + 3) / 3.0 : Math.exp(-b / 14.0));
            double w = t < DIG_START ? 0 : (t > DIG_END + 14 ? 0 : (t > DIG_END ? 1 - (t - DIG_END) / 14.0 : 1.0));
            s += 0.28 * w;
        } else if (phase == LAUNCH) {
            double b = t - (WRENCH - 1);
            if (b > 0) s += 0.55 * Math.exp(-b / 8.0);
            double c = t - IMPACT;
            if (c > -2 && c < 0) s += 0.1;
        } else if (phase == PLANTED) {
            s += Math.exp(-t / 16.0);
        }
        return Math.min(1.0, s);
    }

    // ---- K ครั้งที่ 2
    /** ชักออกจากหลุม / พุ่งถึงจุดสูงสุด / พลิกหัวกลับ / ดิ่งถึงพื้น (tick นับจากกด) */
    public static final int WRENCH = 10, UP_END = 36, FLIP_END = 60, IMPACT = 90;
    /** ความสูงจุดสูงสุดเหนือพื้นที่สูงกว่า (บล็อก) */
    public static final double APEX_H = 48.0;
    /** เสียงดิ่งเป็น crescendo ยาว 2.6 วินาที จบพอดีตอนกระแทก */
    public static final int PLUNGE_SOUND_AT = IMPACT - 52;
    /** ระยะต่ำสุดจากหลุมถึงจุดปัก (กันปักทับหลุม) */
    public static final double MIN_PLUNGE = 6.5;

    // ---- ปักค้าง
    /** tick (นับจากกระแทก) ที่ไฟลุกค้างเริ่มดัง และคาบลูปเสียง (8 วินาที) */
    public static final int BURN_FIRST = 40, BURN_PERIOD = 160;
    /** ความยาวภาพแรงกระแทก/นกเพลิงลอยขึ้น */
    public static final int IMPACT_FX = 64;

    // ---- เก็บ (คลิกขวา)
    /** เริ่มคืนพื้น / จบทั้งหมด */
    public static final int RETRIEVE_RESTORE_START = 22, RETRIEVE_TOTAL = 76;

    // ---- โหมดกระบี่ในมือ (เก็บกระบี่ด้วยคลิกขวา หรือกด G) — เลือกสกิลด้วยปุ่มแถว Z X C … แล้วคลิกซ้ายร่าย
    /** จำนวนสกิลในมือ (ตอนนี้มี 1: นกเพลิงพุ่งชน) และ id ของสกิล */
    public static final int SKILLS = 1;
    public static final int SKILL_STRIKE = 0;
    /** ขนาดกระบี่ตอนถือ (1.0 = ขนาดเต็มตอนปักพื้น) / tick ที่กระบี่ค่อย ๆ ปรากฏในมือ / tick ที่เก็บเข้าตัว */
    public static final double HELD_SCALE = 0.34;
    public static final int DRAW_FADE = 18, STOW_TOTAL = 26;
    /** server ส่งสถานะ HELD ซ้ำทุกกี่ tick (ให้คนที่เดินเข้ามาทีหลังเห็นกระบี่) */
    public static final int HELD_BEAT = 40;

    // ---- สกิล: นกเพลิงพุ่งชน (tick นับจากคลิก)
    /** รวมพลังเป็นนกเพลิงตรงหน้า (นกถูกปักไว้ในโลก ณ จุดกำเนิด ไม่ตามผู้ร่ายที่เดิน) */
    public static final int STRIKE_CHARGE = 24;
    /** ความยาวภาพแรงระเบิด/นกสลาย หลังชน */
    public static final int STRIKE_AFTER = 54;
    /** จุดกำเนิดนก = ตัวผู้ร่าย + สูง ORIGIN_UP + ไปข้างหน้าตามแนวเล็ง ORIGIN_FWD */
    public static final double ORIGIN_UP = 1.45, ORIGIN_FWD = 2.3;
    /** ขนาดนกเพลิง (ครึ่งช่วงปีก ≈ 3.6 × ขนาด) */
    public static final double STRIKE_SCALE = 1.15;
    public static final int FLIGHT_MIN = 8, FLIGHT_MAX = 26;
    public static final double FLIGHT_SPEED = 1.9;

    /** tick ที่นกบินจากจุดกำเนิดถึงเป้า (ใช้ทั้ง server และ client) */
    public static int flightTicks(double dist) {
        return Math.max(FLIGHT_MIN, Math.min(FLIGHT_MAX, (int) Math.round(dist / FLIGHT_SPEED)));
    }

    /** สัดส่วนระยะทางที่บินได้ตามเวลา u (0..1): ออกตัวช้าแล้วเร่งขึ้นเรื่อย ๆ เหมือนนกดิ่งโฉบ */
    public static double flightFrac(double u) {
        double x = u < 0 ? 0 : Math.min(u, 1);
        return Math.pow(x, 1.7);
    }
}
