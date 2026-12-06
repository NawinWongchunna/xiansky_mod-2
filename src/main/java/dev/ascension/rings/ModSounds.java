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

    // กระบี่เทพสงครามนรกเพลิงวิหค (สกิล K): พื้นแยก / ด้ามโผล่ / พุ่งฟ้า / ดิ่งลง / ปักพื้น / ไฟลุกค้าง (ลูป 8 วิ) / เก็บ
    public static final SoundEvent PHX_CRACK = reg("phx_crack");
    /** เสียงขุดดิน: พื้นสั่นกึกก้อง → ระเบิดดินแตก → ดินร่วงกรวดไหล (ยาว ~6 วินาที) */
    public static final SoundEvent PHX_DIG = reg("phx_dig");
    public static final SoundEvent PHX_RISE = reg("phx_rise");
    public static final SoundEvent PHX_LAUNCH = reg("phx_launch");
    public static final SoundEvent PHX_PLUNGE = reg("phx_plunge");
    public static final SoundEvent PHX_IMPACT = reg("phx_impact");
    public static final SoundEvent PHX_BURN = reg("phx_burn");
    public static final SoundEvent PHX_RETRIEVE = reg("phx_retrieve");
    public static final SoundEvent PHX_DRAW = reg("phx_draw");
    public static final SoundEvent PHX_CHARGE = reg("phx_charge");
    public static final SoundEvent PHX_STRIKE = reg("phx_strike");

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
