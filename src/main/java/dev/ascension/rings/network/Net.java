package dev.ascension.rings.network;

import dev.ascension.rings.AscensionMod;
import net.minecraft.util.Identifier;

public final class Net {
    // ---- ระบบบำเพ็ญเพียร: ปุ่ม O บรรลุขั้นหยวนอิง (ต้องผ่านก่อนใช้พลังอื่น) ----
    /** C2S: boolean skip (กด Shift+O = ข้ามฉากแล้วได้ขั้นทันที) — กด O ครั้งแรก = นั่งสมาธิ, ครั้งที่สอง = ทะลวงขั้น */
    public static final Identifier CU_ACTIVATE = new Identifier(AscensionMod.MOD_ID, "cu_activate");
    /** S2C: uuid, float growRadius (0 = ปิด), float blastRadius (0 = ปิด) — เข้าด่าน 2 (ลอยตัว/ลูกแก้วประสาน) */
    public static final Identifier CU_ADVANCE = new Identifier(AscensionMod.MOD_ID, "cu_advance");
    /** S2C: uuid, double x,y,z (จุดนั่ง), float yaw (ทิศที่หัน), int ticks (นับจากเริ่ม), int u (นับจากเข้าด่าน 2, -1 = ยังอยู่ด่าน 1) */
    public static final Identifier CU_START = new Identifier(AscensionMod.MOD_ID, "cu_start");
    /** S2C: uuid, boolean success (false = สมาธิแตก/ถูกยกเลิก) */
    public static final Identifier CU_END = new Identifier(AscensionMod.MOD_ID, "cu_end");
    /** S2C: byte realm (0 = ยังไม่บรรลุ, 1 = หยวนอิง) ของผู้เล่นเอง */
    public static final Identifier CU_SYNC = new Identifier(AscensionMod.MOD_ID, "cu_sync");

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

    // ---- กระบี่เทพสงคราม (กระบี่ต่อเล่ม: เล่มแรก = นรกเพลิงวิหค ปุ่ม K นอกโหมดกระบี่ L) ----
    /** C2S: byte sword, boolean hasAim (+3 double) — กดปุ่มสกิลของกระบี่ (ครั้งแรก = เรียก, ครั้งที่สอง = พุ่ง/ปัก) */
    public static final Identifier WS_PRESS = new Identifier(AscensionMod.MOD_ID, "ws_press");
    /** C2S: byte sword — คลิกขวาที่กระบี่เพื่อเก็บ */
    public static final Identifier WS_RETRIEVE = new Identifier(AscensionMod.MOD_ID, "ws_retrieve");
    /** C2S: byte sword, byte skill, boolean hasAim (+3 double) — คลิกซ้ายตอนถือกระบี่ในมือ = ร่ายสกิลที่เลือก */
    public static final Identifier WS_CAST = new Identifier(AscensionMod.MOD_ID, "ws_cast");
    /** C2S: byte sword — ปุ่มชัก/เก็บกระบี่ในมือ (G) */
    public static final Identifier WS_TOGGLE = new Identifier(AscensionMod.MOD_ID, "ws_toggle");
    /** S2C: uuid, byte sword, byte phase, int t (tick ที่ผ่านไปในเฟสนี้), site xyz, plant xyz, float cdx, float cdz, int param */
    public static final Identifier WS_STATE = new Identifier(AscensionMod.MOD_ID, "ws_state");
    /** S2C: uuid, byte sword */
    public static final Identifier WS_END = new Identifier(AscensionMod.MOD_ID, "ws_end");

    private Net() {}
}
