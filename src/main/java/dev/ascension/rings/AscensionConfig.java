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

    /** เปิด cutscene (กล้อง/ฟ้าเปลี่ยนสี/แถบดำ/overlay) ฝั่ง client */
    public boolean cinematic = true;
    /** ดาเมจตอนปล่อยพลัง (ฝั่ง server) */
    public float damage = 14.0f;
    /** รัศมีดาเมจ (บล็อก) */
    public double radius = 14.0;
    /** คูลดาวน์ (tick) 400 = 20 วินาที */
    public int cooldownTicks = 100;

    // ---- สกิล G (Void Blade) ----
    /** รัศมีคลื่นทำลายล้าง (บล็อก) */
    public double swordRadius = 100.0;
    /** ดาเมจต่อสิ่งมีชีวิตที่คลื่นผ่าน */
    public float swordDamage = 80.0f;
    /** คูลดาวน์ (tick) 2400 = 2 นาที */
    public int swordCooldownTicks = 100;
    /** ทำลายบล็อก (ปิดได้ถ้าไม่ต้องการ grief) */
    public boolean destroyBlocks = true;
    /** เปลี่ยนสภาพอากาศเป็นพายุฝนฟ้าคะนอง */
    public boolean changeWeather = true;
    /** คืนสภาพอากาศเดิมหลังจบสกิล */
    public boolean restoreWeather = true;
    /** ฟ้าผ่าประกอบฉาก */
    public boolean swordLightning = true;

    // ---- สกิล J (Yin-Yang Scripture) ----
    /** รัศมีระเบิดหยินหยาง (บล็อก) */
    public double yinYangRadius = 100.0;
    /** ดาเมจต่อสิ่งมีชีวิตที่คลื่นผ่าน */
    public float yinYangDamage = 200.0f;
    /** คูลดาวน์ (tick) 100 = 5 วินาที */
    public int yinYangCooldownTicks = 100;
    /** แปลงพื้นผิวเป็นลายหยินหยางขาว-ดำ (concrete) หลังทำลาย */
    public boolean yinYangPaintGround = true;
    /** ระยะเล็งไกลสุดที่ server ยอมรับ (บล็อก) */
    public double yinYangMaxRange = 320.0;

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

    /** เวอร์ชันของ config (v2 = คูลดาวน์ทุกสกิล 5 วินาที) */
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
            if (instance.configVersion < 2) { // config เก่า (ไม่มีฟิลด์นี้): บังคับคูลดาวน์ 5 วินาทีหนึ่งครั้ง
                instance.cooldownTicks = 100;
                instance.swordCooldownTicks = 100;
                instance.yinYangCooldownTicks = 100;
                instance.configVersion = 2;
            }
            Files.writeString(path, GSON.toJson(instance));
        } catch (Exception e) {
            AscensionMod.LOGGER.warn("Could not read/write config, using defaults", e);
        }
    }
}
