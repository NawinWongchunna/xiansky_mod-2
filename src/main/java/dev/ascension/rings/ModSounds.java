package dev.ascension.rings;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/** เสียงต้นฉบับของมอด (สังเคราะห์เอง/ตัดจากคลิปที่ผู้ใช้ให้) — ไฟล์อยู่ใน assets/ascension_rings/sounds */
public final class ModSounds {

    // ---- คัทซีนบรรลุหยวนอิง (ปุ่ม O)
    public static final SoundEvent CU_GATHER = reg("cu_gather");
    public static final SoundEvent CU_AWAKEN = reg("cu_awaken");
    public static final SoundEvent CU_ASCEND = reg("cu_ascend");
    public static final SoundEvent CU_THUNDER = reg("cu_thunder");
    public static final SoundEvent CU_DONE = reg("cu_done");
    public static final SoundEvent CU_ORBS = reg("cu_orbs");
    public static final SoundEvent CU_DIVE = reg("cu_dive");
    public static final SoundEvent CU_GROWTH = reg("cu_growth");
    public static final SoundEvent CU_SLASH = reg("cu_slash");

    public static final SoundEvent NS_BELL = reg("ns_bell");
    public static final SoundEvent NS_RIFT = reg("ns_rift");
    public static final SoundEvent NS_CHOIR = reg("ns_choir");
    public static final SoundEvent NS_DASH = reg("ns_dash");
    public static final SoundEvent NS_BOOM = reg("ns_boom");

    public static final SoundEvent SW_SUMMON = reg("sw_summon");
    public static final SoundEvent SW_RIDE = reg("sw_ride");
    public static final SoundEvent SW_FORM = reg("sw_form");
    public static final SoundEvent SW_LAUNCH = reg("sw_launch");
    public static final SoundEvent SW_HIT = reg("sw_hit");
    public static final SoundEvent SW_CLOUD = reg("sw_cloud");
    public static final SoundEvent SW_PIERCE = reg("sw_pierce");
    public static final SoundEvent SW_PLANT = reg("sw_plant");
    public static final SoundEvent SW_STORM = reg("sw_storm");
    public static final SoundEvent SW_CHARGE = reg("sw_charge");
    public static final SoundEvent SW_SLAM = reg("sw_slam");
    public static final SoundEvent SW_RIFT = reg("sw_rift");
    public static final SoundEvent SW_STANCE = reg("sw_stance");

    private ModSounds() {}

    private static SoundEvent reg(String name) {
        Identifier id = new Identifier(AscensionMod.MOD_ID, name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    /** เรียกจาก onInitialize เพื่อบังคับให้ static field ด้านบนถูกลงทะเบียน */
    public static void init() {}
}
