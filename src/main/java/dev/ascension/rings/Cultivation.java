package dev.ascension.rings;

import net.minecraft.entity.Entity;

/**
 * ขั้นการบำเพ็ญเพียรของผู้เล่น — เริ่มต้นทุกคน "ไม่มีอะไรเลย" ต้องกด O บรรลุหยวนอิงก่อนจึงใช้กระบี่/เก้าก้าวได้
 * เก็บเป็นแท็กคำสั่งของ entity (บันทึกลงไฟล์ผู้เล่นอัตโนมัติ ติดตัวข้ามการตาย/ข้ามมิติ/รีสตาร์ทเซิร์ฟเวอร์)
 * แอดมินรีเซ็ตได้ด้วย /cultivation reset หรือ /tag &lt;ชื่อ&gt; remove ascension_realm_yuanying
 */
public final class Cultivation {
    public static final int NONE = 0;
    public static final int YUAN_YING = 1;
    public static final String TAG_YUAN_YING = "ascension_realm_yuanying";

    private Cultivation() {}

    /** ขั้นที่บันทึกไว้จริงของผู้เล่น (ไม่สนว่าเซิร์ฟเวอร์บังคับขั้นหรือไม่) */
    public static int stored(Entity e) {
        return e.getCommandTags().contains(TAG_YUAN_YING) ? YUAN_YING : NONE;
    }

    /** ขั้นที่ใช้งานได้จริง: ถ้าเซิร์ฟเวอร์ปิด requireYuanYing ทุกคนนับเป็นหยวนอิงเลย */
    public static int effective(Entity e) {
        return AscensionConfig.get().requireYuanYing ? stored(e) : YUAN_YING;
    }

    public static boolean has(Entity e) {
        return effective(e) >= YUAN_YING;
    }

    public static void set(Entity e, int realm) {
        if (realm >= YUAN_YING) e.addCommandTag(TAG_YUAN_YING);
        else e.removeScoreboardTag(TAG_YUAN_YING);
    }
}
