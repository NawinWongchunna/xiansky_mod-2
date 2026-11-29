package dev.ascension.rings.network;

import dev.ascension.rings.AscensionMod;
import net.minecraft.util.Identifier;

public final class Net {
    /** client -> server : ผู้เล่นกดปุ่มสกิล */
    public static final Identifier ACTIVATE = new Identifier(AscensionMod.MOD_ID, "activate");
    /** server -> client : เริ่มสกิล (uuid, x, y, z) */
    public static final Identifier START = new Identifier(AscensionMod.MOD_ID, "start");
    /** server -> client : จบสกิล (uuid) */
    public static final Identifier END = new Identifier(AscensionMod.MOD_ID, "end");

    /** สกิล G (Void Blade): client -> server */
    public static final Identifier SWORD_ACTIVATE = new Identifier(AscensionMod.MOD_ID, "sword_activate");
    /** server -> client : uuid, impact x,y,z, radius */
    public static final Identifier SWORD_START = new Identifier(AscensionMod.MOD_ID, "sword_start");
    /** server -> client : uuid */
    public static final Identifier SWORD_END = new Identifier(AscensionMod.MOD_ID, "sword_end");

    /** สกิล J (Yin-Yang Scripture): client -> server (กดครั้งแรก = เริ่ม, กดอีกครั้ง = สั่งมังกรโจมตีจุดที่เล็ง) */
    public static final Identifier YY_ACTIVATE = new Identifier(AscensionMod.MOD_ID, "yy_activate");
    /** server -> client : uuid, caster xyz, book xyz */
    public static final Identifier YY_START = new Identifier(AscensionMod.MOD_ID, "yy_start");
    /** server -> client : uuid, target xyz, radius */
    public static final Identifier YY_STRIKE = new Identifier(AscensionMod.MOD_ID, "yy_strike");
    /** server -> client : uuid */
    public static final Identifier YY_END = new Identifier(AscensionMod.MOD_ID, "yy_end");
    /** S2C: int mode (0 = เริ่มพุ่งเข้าคัมภีร์, 1 = เข้าโลกหยินหยางแล้ว, 2 = ออกจากโลก) */
    public static final Identifier YY_REALM = new Identifier(AscensionMod.MOD_ID, "yy_realm");

    /** C2S: boolean hasAim (+ 3 double) */
    public static final Identifier NS_ACTIVATE = new Identifier(AscensionMod.MOD_ID, "ns_activate");
    /** S2C: uuid, srcDim, destDim, start, dir, end(landing หรือ ปลายบันได), dashTicks, jump, landing */
    public static final Identifier NS_START = new Identifier(AscensionMod.MOD_ID, "ns_start");
    /** S2C: uuid (ยกเลิกกลางคัน) */
    public static final Identifier NS_END = new Identifier(AscensionMod.MOD_ID, "ns_end");

    // ---- วิชาคุมกระบี่ (Wuyou) ----
    /** C2S: (ว่าง) กดปุ่ม L = เรียก/เก็บกระบี่ */
    public static final Identifier SW_TOGGLE = new Identifier(AscensionMod.MOD_ID, "sw_toggle");
    /** C2S: byte ท่ากระบี่ที่ต้องการ (0 ถือมือ / 1 หลังหลายเล่ม / 2 หลังเล็งหน้า); S2C: uuid, byte ท่าของผู้เล่นคนนั้น */
    public static final Identifier SW_STANCE = new Identifier(AscensionMod.MOD_ID, "sw_stance");
    /** S2C: uuid, boolean เปิด/ปิดโหมดถือกระบี่ (/summonsword), boolean fx (true = เล่นฉากเรียก/เก็บกระบี่) */
    public static final Identifier SW_MODE = new Identifier(AscensionMod.MOD_ID, "sw_mode");
    /** C2S: byte skill, byte action (0 กด / 1 กดค้าง / 2 ปล่อย), boolean hasAim (+3 double), int entityId */
    public static final Identifier SW_CAST = new Identifier(AscensionMod.MOD_ID, "sw_cast");
    /** S2C: uuid, byte kind, start xyz, dir xyz, aim xyz, int entityId */
    public static final Identifier SW_START = new Identifier(AscensionMod.MOD_ID, "sw_start");
    /** S2C: uuid, byte kind, byte event, vec xyz, int extra */
    public static final Identifier SW_EVENT = new Identifier(AscensionMod.MOD_ID, "sw_event");
    /** S2C: uuid, byte kind */
    public static final Identifier SW_END = new Identifier(AscensionMod.MOD_ID, "sw_end");
    /** S2C (ผู้ร่ายเท่านั้น): byte skill, int ticks คูลดาวน์ */
    public static final Identifier SW_CD = new Identifier(AscensionMod.MOD_ID, "sw_cd");

    private Net() {}
}
