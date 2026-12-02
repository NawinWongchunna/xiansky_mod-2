package dev.ascension.rings;

/**
 * ค่าคงที่/เวลาของ "วิชาคุมกระบี่" (กระบี่ไร้กังวล 72 เล่ม) ที่ server และ client ใช้ร่วมกัน
 * ปุ่ม: Z ขี่กระบี่ | X ค่ายกลกระบี่ | C ฝนกระบี่ (กดค้าง) | V กระบี่ล็อกเป้า | B ค่ายปากั้ว | N กระบี่ยักษ์ | M กระบี่ไร้ขอบเขต (ดินแดนศูนย์สิ้น) | K กระบี่เบิกจักรพรรดิไค (ทะเลโลหิต)
 */
public final class WuyouTimeline {
    public static final int SWORDS = 72;

    public static final int RIDE = 0, ARRAY = 1, RAIN = 2, HEART = 3, BAGUA = 4, GIANT = 5, DOMAIN = 6, BLOOD = 7;
    public static final int SKILLS = 8;

    // ---- เรียก/เก็บกระบี่ (ปุ่ม L หรือ /summonsword): รอยแหวกมิติสวรรค์ค่อย ๆ เปิดบนฟ้าไกล → กระบี่เล่มเดียวบินออกมาอยู่ในมือ
    /** รอยแหวกค่อย ๆ เปิด (รอยขีดบาง ๆ → รอยแยกเต็ม) */
    public static final int SUMMON_OPEN = 34;
    /** tick ที่ปลายกระบี่เริ่มโผล่ออกจากรอยแหวก */
    public static final int SUMMON_OUT = 26;
    /** เวลาบินจากรอยแหวกมาถึงมือ */
    public static final int SUMMON_FLY = 40;
    public static final int SUMMON_TOTAL = SUMMON_OUT + SUMMON_FLY + 20;
    /** รอยแหวกอยู่ไกลจากผู้เล่นตามทิศที่มองกี่บล็อก / สูงกว่าสายตากี่บล็อก (ไม่ใช่เหนือหัว) */
    public static final double SUMMON_DIST = 52.0;
    public static final double SUMMON_HEIGHT = 22.0;
    // เก็บกระบี่: กระบี่หลุดจากมือ บินกลับเข้ารอยแหวก แล้วรอยแหวกปิด
    public static final int DISMISS_OPEN = 22;
    public static final int DISMISS_OUT = 10;
    public static final int DISMISS_FLY = 34;
    public static final int DISMISS_TOTAL = DISMISS_OUT + DISMISS_FLY + 20;

    // ---- ท่ากระบี่: 0 ถือที่มือ (เล่มเดียว) / 1 รัศมีหลายเล่มอยู่หลังตัว / 2 อยู่หลังแล้วเล็งไปข้างหน้า
    public static final int ST_HAND = 0, ST_BACK = 1, ST_AIM = 2, STANCES = 3;
    /** เวลาเปลี่ยนท่า (tick) */
    public static final int STANCE_DUR = 24;

    // ---- X ค่ายกลกระบี่โคจร
    /** กระบี่ 72 เล่มบินจากรัศมีหลังไหล่เข้าวงโคจร */
    public static final int ARRAY_FORM = 24;
    /** โคจรได้นานสุด (tick) แล้วสลายเอง */
    public static final int ARRAY_MAX = 400;
    /** ช่วงเวลาที่กระบี่เล่มแรก-เล่มสุดท้ายออกตัวตอนยิงฝูง */
    public static final int ARRAY_SPREAD = 16;
    public static final int ARRAY_FLIGHT = 12;
    public static final int ARRAY_STICK = 10;
    /** สลายกลับเป็นรัศมีหลังไหล่ */
    public static final int ARRAY_RETURN = 16;
    /** ตีอัตโนมัติทุกกี่ tick */
    public static final int ARRAY_ATTACK_PERIOD = 10;

    public static int arrayVolleyEnd() {
        return ARRAY_SPREAD + ARRAY_FLIGHT + ARRAY_STICK;
    }

    // ---- C ฝนกระบี่
    /** กระบี่เล่มเดียวพุ่งขึ้นฟ้าถึงก้อนเมฆ */
    public static final int RAIN_THROW = 22;
    /** เริ่มโปรยฝน */
    public static final int RAIN_START = 30;
    public static final double RAIN_CLOUD_H = 46.0;
    public static final int RAIN_FADE = 26;
    /** ความเร็วที่ก้อนเมฆ/จุดเป้าหมายเลื่อนตามเมาส์ได้สูงสุด (บล็อก/tick) */
    public static final double RAIN_FOLLOW = 0.9;
    /** ถ้าไม่ได้รับสัญญาณกดค้างเกินนี้ถือว่าปล่อยแล้ว */
    public static final int RAIN_HOLD_TIMEOUT = 14;

    // ---- V กระบี่ล็อกเป้า (ฟันครั้งแรก + วนฟัน 3 รอบ + บินกลับ)
    public static final int HEART_OUT = 14;
    public static final int HEART_LOOP = 13;
    public static final int HEART_LOOPS = 3;
    public static final int HEART_RETURN = 16;

    /** tick ที่กระบี่ฟันโดนเป้า ครั้งที่ k = 0..HEART_LOOPS */
    public static int heartHit(int k) {
        return HEART_OUT + k * HEART_LOOP;
    }

    public static int heartTotal() {
        return HEART_OUT + HEART_LOOPS * HEART_LOOP + HEART_RETURN;
    }

    // ---- B ค่ายปากั้ว (72 = 8 ทิศ x 9 เล่ม)
    public static final int BAGUA_CLUSTERS = 8;
    public static final int BAGUA_PER = 9;
    public static final int BAGUA_FALL = 10;
    /** กระบี่ปักครบทั้ง 72 เล่ม */
    public static final int BAGUA_READY = 38;
    /** ค่ายทำงานนานสุดก่อนพายุกระบี่ (นับจากพร้อม) */
    public static final int BAGUA_ACTIVE = 100;
    /** กระบี่ดึงตัวขึ้นเป็นพายุ */
    public static final int BAGUA_STORM = 26;
    /** ระเบิดตอนพายุผ่านไปกี่ tick */
    public static final int BAGUA_BLAST = 14;
    public static final int BAGUA_FADE = 24;
    public static final double BAGUA_RADIUS = 11.5;
    public static final double BAGUA_RING = 9.5;

    /** tick ที่กระบี่เล่มที่ (cluster k, ลำดับ j) เริ่มตกลงมา */
    public static double baguaDropStart(int k, int j) {
        return 4 + k * 2.2 + j * 0.65;
    }

    // ---- N กระบี่ยักษ์
    public static final int GIANT_GATHER = 40;
    public static final int GIANT_HOLD = 14;
    public static final int GIANT_SWING = 12;
    public static final int GIANT_CARVE = 18;
    public static final int GIANT_FADE = 28;
    public static final double GIANT_SCALE = 12.0;
    /** ด้ามกระบี่ยักษ์ตอนตั้ง: จุดหมุน (ท้ายด้าม) อยู่ห่างผู้ร่ายกี่บล็อก */
    public static final double GIANT_PIVOT_AHEAD = 3.0;

    public static int giantSwingStart() {
        return GIANT_GATHER + GIANT_HOLD;
    }

    public static int giantImpact() {
        return giantSwingStart() + GIANT_SWING;
    }

    public static int giantEnd() {
        return giantImpact() + GIANT_CARVE + GIANT_FADE;
    }

    // ---- M กระบี่ไร้ขอบเขต · ดินแดนศูนย์สิ้น (โดเมน: ผืนแผ่นดินแห้งตาย ทะเลกระบี่ สิ่งมีชีวิตอดอยาก บ้านเมืองพังทลาย)
    /** กระบี่ 72 เล่มวนขึ้นฟ้า กระบี่เล่มเอกชูเหนือหัว (ฟ้าสลัวลง) */
    public static final int DOMAIN_CHARGE = 44;
    /** คลื่นโดเมนแผ่จากจุดที่กระบี่ปักออกไปถึงรัศมีสุด */
    public static final int DOMAIN_EXPAND = 56;
    /** โดเมนคงอยู่ (ทะเลกระบี่ตั้งเต็มพื้น อดอยาก บ้านเมืองทยอยพัง) */
    public static final int DOMAIN_HOLD = 200;
    /** สลายตัว (กระบี่จมดินและจางหาย) */
    public static final int DOMAIN_FADE = 50;
    /** จำนวนกระบี่ในทะเลกระบี่ (72 เล่มแรกคือฝูงที่บินออกจากวงวน) */
    public static final int DOMAIN_BLADES = 400;

    public static int domainWaveEnd() {
        return DOMAIN_CHARGE + DOMAIN_EXPAND;
    }

    public static int domainHoldEnd() {
        return domainWaveEnd() + DOMAIN_HOLD;
    }

    public static int domainEnd() {
        return domainHoldEnd() + DOMAIN_FADE;
    }

    /** รัศมีคลื่นโดเมน ณ เวลา t (tick) ให้ server กับ client ตรงกัน: 0 ก่อนกระบี่ปัก → R เมื่อแผ่สุด */
    public static double domainWave(double t, double R) {
        return R * smoother((t - DOMAIN_CHARGE) / DOMAIN_EXPAND);
    }

    /** เวลา (tick) ที่คลื่นแผ่ถึงระยะ d จากศูนย์กลาง (ค้นหาแบบแบ่งครึ่ง) */
    public static double domainWaveTime(double d, double R) {
        if (d <= 0) return DOMAIN_CHARGE;
        if (d >= R) return domainWaveEnd();
        double lo = DOMAIN_CHARGE, hi = domainWaveEnd();
        for (int i = 0; i < 24; i++) {
            double mid = (lo + hi) * 0.5;
            if (domainWave(mid, R) < d) lo = mid;
            else hi = mid;
        }
        return hi;
    }

    // ---- K กระบี่เบิกจักรพรรดิไค · ทะเลโลหิต (ฟ้าเลือด จันทร์โลหิต มงกุฎจักรพรรดิหลั่งน้ำตา ทะเลเลือดท่วม — ไม่ทำลายบล็อก)
    /** เบิกกระบี่: ฟันแหวกฟ้า ฟ้าเริ่มแดง จันทร์โลหิตกับมงกุฎลอยลงมา */
    public static final int BLOOD_OPEN = 50;
    /** ทะเลโลหิตไหลท่วมออกจากตัวผู้ร่ายไปถึงรัศมีสุด */
    public static final int BLOOD_FLOOD = 70;
    /** ทะเลคงอยู่ (น้ำตาเลือดโปรยปราย สิ่งมีชีวิตในทะเลถูกดูดเลือด) */
    public static final int BLOOD_HOLD = 220;
    /** ทะเลลดระดับ ฟ้าคืนสี */
    public static final int BLOOD_DRAIN = 60;

    public static int bloodFloodEnd() {
        return BLOOD_OPEN + BLOOD_FLOOD;
    }

    public static int bloodHoldEnd() {
        return bloodFloodEnd() + BLOOD_HOLD;
    }

    public static int bloodEnd() {
        return bloodHoldEnd() + BLOOD_DRAIN;
    }

    /** รัศมีทะเลโลหิต ณ เวลา t (server/client ตรงกัน) */
    public static double bloodSea(double t, double R) {
        return R * smoother((t - BLOOD_OPEN) / BLOOD_FLOOD);
    }

    // ---- event ids (SW_EVENT)
    public static final int EV_LAUNCH = 1;       // ARRAY: ยิงฝูงไปที่ vec
    public static final int EV_STRIKE = 2;       // ARRAY: ตีอัตโนมัติที่ vec
    public static final int EV_RAIN_AIM = 3;     // RAIN: เป้าหมายใหม่ vec
    public static final int EV_RELEASE = 4;      // RAIN: ปล่อยปุ่ม
    public static final int EV_STORM = 5;        // BAGUA: เริ่มพายุกระบี่
    public static final int EV_HIT = 6;          // HEART: โดนเป้า ครั้งที่ extra (vec = ตำแหน่งปัจจุบันของเป้า)

    private WuyouTimeline() {}

    public static double clamp01(double v) {
        return v < 0 ? 0 : Math.min(v, 1);
    }

    public static double smoother(double x) {
        x = clamp01(x);
        return x * x * x * (x * (x * 6 - 15) + 10);
    }

    public static double lerp(double a, double b, double k) {
        return a + (b - a) * k;
    }

    /** ค่าสุ่มคงที่ 0..1 จาก (a,b) — ใช้ให้ทุก client เห็นรูปแบบเดียวกัน */
    public static double hash(int a, int b) {
        long h = a * 0x9E3779B97F4A7C15L + b * 0xC2B2AE3D27D4EB4FL + 0x165667B19E3779F9L;
        h ^= (h >>> 29);
        h *= 0xBF58476D1CE4E5B9L;
        h ^= (h >>> 32);
        return (h & 0xFFFFFFL) / (double) 0x1000000L;
    }
}
