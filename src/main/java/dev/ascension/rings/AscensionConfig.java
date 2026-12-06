package dev.ascension.rings;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** config/ascension_rings.json */
public final class AscensionConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static AscensionConfig instance = new AscensionConfig();

    /** เปิดกล้อง cutscene ตอนบรรลุหยวนอิง (ปิด = กล้องปกติ แต่ท่านั่ง/เอฟเฟกต์ยังเล่น) */
    public boolean cinematic = true;
    /** ทำลายบล็อกจริงได้ไหม (สกิลกระบี่ที่ขุดร่อง/หลุม/พังสิ่งปลูกสร้าง) — ปิดถ้าไม่ต้องการ grief */
    public boolean destroyBlocks = true;

    // ---- ระบบเทพเซียน: ต้องบรรลุหยวนอิง (ปุ่ม O) ก่อนใช้พลังอื่น ----
    /** true = ผู้เล่นต้องนั่งสมาธิบรรลุหยวนอิงก่อน จึงจะเรียกกระบี่/ใช้เก้าก้าวได้ (false = ใช้ได้เลยทุกคน) */
    public boolean requireYuanYing = true;
    /** รอรวมพลังธรรมชาติได้นานสุดกี่ tick ก่อนทะลวงขั้นเองถ้าไม่กด O ซ้ำ (1200 = 60 วินาที) */
    public int cultGatherMaxTicks = 1200;
    /** ตอนออร่าระเบิด สิ่งมีชีวิตรอบตัวผู้บำเพ็ญจะถูกซัดปลิว (ไม่มีดาเมจ) */
    public boolean cultBlast = true;
    /** รัศมีคลื่นกระแทกออร่า (บล็อก) */
    public double cultBlastRadius = 18.0;
    /** หลังบรรลุ ต้นไม้/หญ้า/พืชผลรอบตัวโตเต็มที่ (มีวางหญ้า ดอกไม้ ต้นกล้าเพิ่มเล็กน้อย) */
    public boolean cultGrowth = true;
    /** รัศมีคลื่นชีวิต (บล็อก) */
    public double cultGrowthRadius = 40.0;

    // ---- สกิล V (Nine-Step / เก้าก้าวย่างอากาศ) ----
    public int nineStepCooldownTicks = 100;
    /** ดาเมจคลื่นกระแทกตอนลงจอด (0 = ปิด) */
    public float nineStepDamage = 10.0f;
    /** ระยะเล็งไกลสุดของปุ่ม V (บล็อก) */
    public double nineStepMaxRange = 400.0;
    /** ระยะพุ่งต่ำสุดของปุ่ม V (เล็งใกล้กว่านี้จะพุ่งไกลถึงระยะนี้) */
    public double nineStepMinDash = 64.0;
    /** /lift ที่ไกลกว่านี้ (หรือข้ามมิติ) จะเปลี่ยนเป็นพุ่งเข้ารอยแหวกแล้ววาร์ป */
    public double nineStepMaxFlight = 420.0;

    // ---- วิชาคุมกระบี่ (/summonsword แล้วกด Z X C V B N) ----
    /** คูลดาวน์ทุกสกิลกระบี่ (tick) 100 = 5 วินาที */
    public int wuyouCooldownTicks = 100;
    /** Z ขี่กระบี่: ความเร็วบินปกติ / ตอนกด Ctrl (บล็อกต่อ tick) */
    public double wuyouRideSpeed = 1.3;
    public double wuyouRideBoost = 3.2;
    /** X ค่ายกลโคจร: ดาเมจกระบี่ตีอัตโนมัติ / ดาเมจฝูงกระบี่ตอนยิง (ต่อระลอก) / ระยะตีอัตโนมัติ / ระยะเล็งไกลสุด */
    public float wuyouArrayAutoDamage = 8.0f;
    public float wuyouArrayVolleyDamage = 24.0f;
    public double wuyouArrayReach = 18.0;
    public double wuyouAimRange = 160.0;
    /** C ฝนกระบี่: ดาเมจต่อ 10 tick / รัศมีฝน / รอยหลุมบนพื้น (ต้องเปิด destroyBlocks ด้วย) */
    public float wuyouRainDamage = 8.0f;
    public double wuyouRainRadius = 16.0;
    public boolean wuyouRainCraters = true;
    /** V กระบี่ล็อกเป้า: ดาเมจต่อการฟัน (4 ครั้ง) */
    public float wuyouHeartDamage = 16.0f;
    /** B ค่ายปากั้ว: ดาเมจต่อ 10 tick ในวง / ดาเมจพายุกระบี่ตอนท้าย */
    public float wuyouBaguaDamage = 6.0f;
    public float wuyouBaguaBlast = 40.0f;
    /** N กระบี่ยักษ์: ดาเมจ / ความยาว / ครึ่งความกว้าง / ความลึกของร่อง (บล็อก) */
    public float wuyouGiantDamage = 120.0f;
    public double wuyouGiantLength = 62.0;
    public double wuyouGiantHalfWidth = 5.5;
    public double wuyouGiantDepth = 15.0;
    /** กระบี่ตีอัตโนมัติ/ฝน โดนผู้เล่นคนอื่นด้วยไหม */
    public boolean wuyouHitPlayers = false;
    /** M กระบี่ไร้ขอบเขต (ดินแดนศูนย์สิ้น): รัศมีโดเมน (บล็อก) / ดาเมจ "อดอยาก" ต่อวินาทีต่อสิ่งมีชีวิตในเขต / คูลดาวน์ (tick) */
    public double wuyouDomainRadius = 48.0;
    public float wuyouDomainDamage = 3.0f;
    public int wuyouDomainCooldownTicks = 600;
    /** โดเมนทำให้แผ่นดินแห้งตาย (หญ้า/ใบไม้/พืช) และสิ่งปลูกสร้างพังทลายจริง (ต้องเปิด destroyBlocks ด้วย) — ปิด = เป็นแค่เอฟเฟกต์+อดอยาก */
    public boolean wuyouDomainRuin = true;
    /** K กระบี่เบิกจักรพรรดิไค (ทะเลโลหิต): รัศมีทะเล (บล็อก) / ดาเมจ "ถูกดูดเลือด" ต่อวินาที / คูลดาวน์ (tick) — ไม่ทำลายบล็อก */
    public double wuyouBloodRadius = 64.0;
    public float wuyouBloodDamage = 5.0f;
    public int wuyouBloodCooldownTicks = 800;
    /** ผู้ร่ายฟื้นเลือดเท่าไรของดาเมจที่ทะเลโลหิตทำได้ (0 = ไม่ดูดเลือดกลับ) */
    public float wuyouBloodLifesteal = 0.6f;
    /** ชาวบ้านรอดจากความอดอยากของโดเมนไหม (false = โดนด้วยเหมือนสิ่งมีชีวิตอื่น) */
    public boolean wuyouDomainSpareVillagers = false;

    // ---- กระบี่เทพสงครามนรกเพลิงวิหค (กด K ตอนไม่ได้อยู่ในโหมดกระบี่ L) ----
    /** คูลดาวน์หลังเก็บกระบี่ (tick) 100 = 5 วินาที */
    public int phoenixCooldownTicks = 100;
    /** ระยะเล็งหลุมไกลสุด / ระยะปักจากหลุมไกลสุด (บล็อก) */
    public double phoenixRange = 48.0;
    public double phoenixPlungeRange = 48.0;
    /** ขุดหลุมจริง (ต้องเปิด destroyBlocks ด้วย) — ปิด = เป็นแค่ภาพ กระบี่โผล่ขึ้นจากพื้นเฉย ๆ */
    public boolean phoenixCarve = true;
    /** ก้นหลุมเป็นลาวาจริง (false = หินแมกมา) / ขอบหลุมมีหินแมกมากระจาย */
    public boolean phoenixPitLava = true;
    public boolean phoenixPitRim = true;
    /** เก็บกระบี่แล้วคืนพื้นเดิม (false = หลุมและหลุมจากการปักอยู่ถาวร) */
    public boolean phoenixRestoreGround = true;
    /** ดาเมจตอนพื้นแยก / ตอนดิ่งกระแทก (ไฟ + ติดไฟ + ซัดปลิว) / รัศมีกระแทก */
    public float phoenixSplitDamage = 8.0f;
    public float phoenixImpactDamage = 40.0f;
    public double phoenixImpactRadius = 10.0;
    /** กระบี่ที่ปักค้างเผาสิ่งมีชีวิตที่เข้าใกล้ (ไม่รวมเจ้าของ) */
    public boolean phoenixAura = true;
    /** รอ K ครั้งที่สองได้นานสุด / ปักค้างได้นานสุด (tick) ก่อนสลายเอง / ระยะคลิกขวาเก็บไกลสุด (บล็อก) */
    public int phoenixHoldTicks = 2400;
    public int phoenixPlantedTicks = 6000;
    public double phoenixRetrieveReach = 40.0;
    /** สกิลนกเพลิงพุ่งชน (กระบี่ในมือ): คูลดาวน์ (tick) / ระยะบินไกลสุด / ดาเมจตอนนกบินผ่าน / ดาเมจระเบิด / รัศมีระเบิด */
    public int phoenixStrikeCooldownTicks = 100;
    public double phoenixStrikeRange = 56.0;
    public float phoenixStrikePathDamage = 12.0f;
    public float phoenixStrikeDamage = 32.0f;
    public double phoenixStrikeRadius = 8.0;
    /** กล้องสั่นตามแรงสั่นของพื้นตอนขุดหลุม/ดิ่งปัก (0 = ปิด, 1 = ปกติ, 2 = แรงขึ้น) */
    public double phoenixCameraShake = 1.0;

    /** เวอร์ชันของ config (v3 = ถอดสกิล P/G/J ออก เหลือระบบหยวนอิง + วิชาคุมกระบี่) */
    public int configVersion = 0;

    public static AscensionConfig get() {
        return instance;
    }

    public static void load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("ascension_rings.json");
        try {
            if (Files.exists(path)) {
                AscensionConfig loaded = GSON.fromJson(Files.readString(path), AscensionConfig.class);
                if (loaded != null) instance = loaded;
            }
            instance.configVersion = 3;
            Files.writeString(path, GSON.toJson(instance));
        } catch (Exception e) {
            AscensionMod.LOGGER.warn("Could not read/write config, using defaults", e);
        }
    }
}
