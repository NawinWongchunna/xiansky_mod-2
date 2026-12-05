package dev.ascension.rings.client;

import dev.ascension.rings.AscensionMod;
import dev.ascension.rings.PhoenixTimeline;
import dev.ascension.rings.WuyouTimeline;
import dev.ascension.rings.client.cult.CultState;
import dev.ascension.rings.client.nine.NineStepState;
import dev.ascension.rings.client.phoenix.PhoenixState;
import dev.ascension.rings.client.vfx.CultHud;
import dev.ascension.rings.client.vfx.CultRenderer;
import dev.ascension.rings.client.vfx.NineStepHud;
import dev.ascension.rings.client.vfx.NineStepRenderer;
import dev.ascension.rings.client.vfx.PhoenixHud;
import dev.ascension.rings.client.vfx.PhoenixRenderer;
import dev.ascension.rings.client.vfx.WuyouHud;
import dev.ascension.rings.client.vfx.WuyouRenderer;
import dev.ascension.rings.client.wuyou.WuyouState;
import dev.ascension.rings.network.Net;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.util.UUID;

public class AscensionClient implements ClientModInitializer {
    /** O = นั่งสมาธิบรรลุขั้นหยวนอิง (ต้องผ่านก่อนใช้พลังอื่น); กดซ้ำระหว่างฉาก = ข้ามฉาก */
    public static KeyBinding CULT_KEY;
    /** ปุ่มสกิล Nine-Step (เก้าก้าวย่างอากาศ) = V */
    public static KeyBinding NINESTEP_KEY;
    /**
     * วิชาคุมกระบี่ (กระบี่ไร้กังวล 72 เล่ม) เรียงตามลำดับ Z X C V B N M K = สกิล 1-8
     * ช่อง V (index 3) ใช้ปุ่มเดียวกับ Nine-Step: ถ้าอยู่ในโหมดถือกระบี่ (/summonsword) จะเป็นกระบี่ล็อกเป้าแทน
     */
    public static final KeyBinding[] SW_KEYS = new KeyBinding[WuyouTimeline.SKILLS];
    /** R = เปลี่ยนสกิลกระบี่ที่เลือก (Shift+R ย้อนกลับ) — ใช้สกิลด้วยคลิกซ้าย */
    public static KeyBinding SW_NEXT_KEY;
    /** L = เรียก/เก็บกระบี่ไร้กังวล 72 เล่ม (กระบี่พุ่งแหวกมิติสวรรค์จากฟ้า) — ต้องบรรลุหยวนอิงก่อน */
    public static KeyBinding SW_SUMMON_KEY;
    public static KeyBinding SW_STANCE_KEY;
    /** G = ชักกระบี่เทพสงครามนรกเพลิงวิหคเข้ามือ / เก็บเข้าตัว (โหมดกระบี่ในมือ: เลือกสกิลด้วยปุ่มแถว Z X C … แล้วคลิกซ้ายร่าย) */
    public static KeyBinding SW_PHOENIX_KEY;

    /** กำลังกดปุ่มสกิลกระบี่ตัวที่ skill อยู่หรือไม่ (ใช้กับฝนกระบี่ที่กดค้าง) */
    public static boolean keyDown(int skill) {
        KeyBinding k = skill >= 0 && skill < SW_KEYS.length ? SW_KEYS[skill] : null;
        return k != null && k.isPressed();
    }

    private static KeyBinding swKey(String name, int code) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.ascension_rings." + name,
                InputUtil.Type.KEYSYM,
                code,
                "key.categories.ascension_rings"));
    }

    private static Vec3d readVec(PacketByteBuf buf) {
        return new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    @Override
    public void onInitializeClient() {
        CULT_KEY = swKey("cultivate", GLFW.GLFW_KEY_O);
        NINESTEP_KEY = swKey("ninestep", GLFW.GLFW_KEY_V);

        SW_KEYS[WuyouTimeline.RIDE] = swKey("sw_ride", GLFW.GLFW_KEY_Z);
        SW_KEYS[WuyouTimeline.ARRAY] = swKey("sw_array", GLFW.GLFW_KEY_X);
        SW_KEYS[WuyouTimeline.RAIN] = swKey("sw_rain", GLFW.GLFW_KEY_C);
        SW_KEYS[WuyouTimeline.HEART] = NINESTEP_KEY;
        SW_KEYS[WuyouTimeline.BAGUA] = swKey("sw_bagua", GLFW.GLFW_KEY_B);
        SW_KEYS[WuyouTimeline.GIANT] = swKey("sw_giant", GLFW.GLFW_KEY_N);
        SW_KEYS[WuyouTimeline.DOMAIN] = swKey("sw_domain", GLFW.GLFW_KEY_M);
        SW_KEYS[WuyouTimeline.BLOOD] = swKey("sw_blood", GLFW.GLFW_KEY_K);
        SW_NEXT_KEY = swKey("sw_next", GLFW.GLFW_KEY_R);
        SW_SUMMON_KEY = swKey("sw_summon", GLFW.GLFW_KEY_L);
        SW_STANCE_KEY = swKey("sw_stance", GLFW.GLFW_KEY_H);
        SW_PHOENIX_KEY = swKey("sw_phoenix", GLFW.GLFW_KEY_G);

        // ---- ระบบบำเพ็ญ: คัทซีนบรรลุหยวนอิง + ขั้นของตัวเอง
        ClientPlayNetworking.registerGlobalReceiver(Net.CU_START, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            Vec3d pos = readVec(buf);
            float yaw = buf.readFloat();
            int ticks = buf.readInt();
            int u = buf.readInt();
            client.execute(() -> CultState.start(id, pos, yaw, ticks, u));
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.CU_ADVANCE, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            float growR = buf.readFloat();
            float blastR = buf.readFloat();
            client.execute(() -> CultState.advance(id, growR, blastR));
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.CU_END, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            boolean ok = buf.readBoolean();
            client.execute(() -> CultState.end(id, ok));
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.CU_SYNC, (client, handler, buf, sender) -> {
            int realm = buf.readByte();
            client.execute(() -> CultState.setRealm(realm));
        });

        // ---- วิชาคุมกระบี่
        ClientPlayNetworking.registerGlobalReceiver(Net.SW_MODE, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            boolean on = buf.readBoolean();
            boolean fx = buf.readBoolean();
            client.execute(() -> WuyouState.onMode(id, on, fx));
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.SW_STANCE, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            int st = buf.readByte();
            // ท่าของผู้เล่นเองตัดสินฝั่ง client (กันกระตุกจากแพ็กเก็ตสะท้อนกลับ) รับเฉพาะของคนอื่น
            client.execute(() -> {
                if (client.player != null && id.equals(client.player.getUuid())) return;
                WuyouState.setStance(id, st, false);
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.SW_START, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            int kind = buf.readByte();
            Vec3d start = readVec(buf), dir = readVec(buf), aim = readVec(buf);
            int entityId = buf.readInt();
            client.execute(() -> WuyouState.onStart(id, kind, start, dir, aim, entityId));
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.SW_EVENT, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            int kind = buf.readByte(), ev = buf.readByte();
            Vec3d v = readVec(buf);
            int extra = buf.readInt();
            client.execute(() -> WuyouState.onEvent(id, kind, ev, v, extra));
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.SW_END, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            int kind = buf.readByte();
            client.execute(() -> WuyouState.onEnd(id, kind));
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.SW_CD, (client, handler, buf, sender) -> {
            int skill = buf.readByte();
            int ticks = buf.readInt();
            client.execute(() -> WuyouState.onCooldown(skill, ticks));
        });

        // ---- กระบี่เทพสงครามนรกเพลิงวิหค (K นอกโหมดกระบี่ L)
        ClientPlayNetworking.registerGlobalReceiver(Net.WS_STATE, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            int sword = buf.readByte();
            int phase = buf.readByte();
            int elapsed = buf.readInt();
            Vec3d site = readVec(buf), plant = readVec(buf);
            float cdx = buf.readFloat(), cdz = buf.readFloat();
            int param = buf.readInt();
            client.execute(() -> PhoenixState.onState(id, sword, phase, elapsed, site, plant, cdx, cdz, param));
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.WS_END, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            int sword = buf.readByte();
            client.execute(() -> PhoenixState.onEnd(id, sword));
        });

        ClientTickEvents.START_CLIENT_TICK.register(WuyouState::driveRide);
        // คลิกซ้าย = ใช้สกิลกระบี่ที่เลือก (ดักก่อน vanilla ใน START tick จึงไม่ตี/ขุดเด็ดขาด)
        ClientTickEvents.START_CLIENT_TICK.register(WuyouState::pollAttack);
        // กระบี่เทพสงครามในมือ: คลิกซ้ายร่ายสกิลที่เลือก
        ClientTickEvents.START_CLIENT_TICK.register(PhoenixState::pollAttack);

        // ---- เก้าก้าวย่างอากาศ
        ClientPlayNetworking.registerGlobalReceiver(Net.NS_START, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            net.minecraft.util.Identifier src = buf.readIdentifier(), dest = buf.readIdentifier();
            Vec3d start = readVec(buf);
            Vec3d dir = readVec(buf);
            Vec3d end = readVec(buf);
            Vec3d landing = readVec(buf);
            int dashT = buf.readInt();
            boolean jump = buf.readBoolean();
            client.execute(() -> NineStepState.start(id, src, dest, start, dir, end, landing, dashT, jump));
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.NS_END, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            client.execute(() -> NineStepState.end(id));
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            freeDefaultKeys(client);
            // O = นั่งสมาธิบรรลุหยวนอิง; กด O อีกครั้ง (หลังรวมปราณพอ) = ทะลวงขั้น; Shift+O ระหว่างฉาก = ข้ามฉาก
            while (CULT_KEY.wasPressed()) {
                AscensionMod.LOGGER.info("Cultivation key pressed (screen={}, active={})", client.currentScreen, CultState.isLocalActive());
                if (client.player != null && client.currentScreen == null) {
                    long win = client.getWindow().getHandle();
                    boolean skip = InputUtil.isKeyPressed(win, GLFW.GLFW_KEY_LEFT_SHIFT) || InputUtil.isKeyPressed(win, GLFW.GLFW_KEY_RIGHT_SHIFT);
                    PacketByteBuf out = PacketByteBufs.create();
                    out.writeBoolean(skip);
                    ClientPlayNetworking.send(Net.CU_ACTIVATE, out);
                }
            }
            // L = เรียก/เก็บกระบี่ (server ส่งฉากกลับมาเล่นให้ทุกคน)
            while (SW_SUMMON_KEY.wasPressed()) {
                if (client.player != null && client.currentScreen == null && !CultState.isLocalActive()) {
                    ClientPlayNetworking.send(Net.SW_TOGGLE, PacketByteBufs.create());
                }
            }
            // G = ชักกระบี่เทพสงคราม (นรกเพลิงวิหค) เข้ามือ / เก็บเข้าตัว
            while (SW_PHOENIX_KEY.wasPressed()) {
                if (!WuyouState.localMode()) PhoenixState.toggle(client);
            }
            // วิชาคุมกระบี่: R = สลับสกิล (Shift+R ย้อน), Z X C B N M K = เลือกสกิลตรง ๆ, คลิกซ้าย = ใช้สกิลที่เลือก
            while (SW_NEXT_KEY.wasPressed()) {
                long win = client.getWindow().getHandle();
                boolean back = InputUtil.isKeyPressed(win, GLFW.GLFW_KEY_LEFT_SHIFT) || InputUtil.isKeyPressed(win, GLFW.GLFW_KEY_RIGHT_SHIFT);
                WuyouState.cycle(client, back ? -1 : 1);
            }
            // H = สลับท่ากระบี่ (ถือมือ → หลังหลายเล่ม → หลังเล็งหน้า), Shift+H ย้อน
            while (SW_STANCE_KEY.wasPressed()) {
                long win = client.getWindow().getHandle();
                boolean back = InputUtil.isKeyPressed(win, GLFW.GLFW_KEY_LEFT_SHIFT) || InputUtil.isKeyPressed(win, GLFW.GLFW_KEY_RIGHT_SHIFT);
                if (client.currentScreen == null) WuyouState.cycleStance(client, back ? -1 : 1);
            }
            for (int i = 0; i < SW_KEYS.length; i++) {
                if (i == WuyouTimeline.HEART) continue;
                while (SW_KEYS[i].wasPressed()) {
                    // K นอกโหมดกระบี่ไร้กังวล (L) = กระบี่เทพสงครามนรกเพลิงวิหค (ทำงานแบบ V) — ในโหมด L ยังเป็นทะเลโลหิตเหมือนเดิม
                    if (i == WuyouTimeline.BLOOD && !WuyouState.localMode()) {
                        PhoenixState.press(client, PhoenixTimeline.SWORD_PHOENIX);
                        continue;
                    }
                    // ถือกระบี่เทพสงครามในมือ: ปุ่มแถวนี้เลือกสกิลของกระบี่เล่มนั้น (ไม่ใช่ของโหมด L)
                    if (!WuyouState.localMode() && PhoenixState.heldActive()) {
                        PhoenixState.select(client, i);
                        continue;
                    }
                    WuyouState.select(client, i);
                }
            }
            while (NINESTEP_KEY.wasPressed()) {
                if (WuyouState.localMode()) {
                    // ถือกระบี่อยู่: V = เลือกกระบี่ล็อกเป้า (Nine-Step ใช้ไม่ได้)
                    WuyouState.select(client, WuyouTimeline.HEART);
                    continue;
                }
                AscensionMod.LOGGER.info("Nine-Step key pressed (screen={})", client.currentScreen);
                if (client.player != null && client.currentScreen == null
                        && !CultState.isLocalActive() && !NineStepState.isLocalActive()) {
                    PacketByteBuf out = PacketByteBufs.create();
                    // เล็งตามจุดเมาส์ (ไกลสุด 320) — server จะบังคับพุ่งอย่างน้อยตามระยะต่ำสุดใน config
                    Vec3d aim = Aim.compute(client, 1.0f);
                    out.writeBoolean(aim != null);
                    if (aim != null) {
                        out.writeDouble(aim.x);
                        out.writeDouble(aim.y);
                        out.writeDouble(aim.z);
                    }
                    ClientPlayNetworking.send(Net.NS_ACTIVATE, out);
                }
            }
            CultState.tick(client);
            NineStepState.tick(client);
            WuyouState.tick(client);
            PhoenixState.tick(client);
        });

        WorldRenderEvents.AFTER_TRANSLUCENT.register(CultRenderer::render);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(NineStepRenderer::render);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(WuyouRenderer::render);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(PhoenixRenderer::render);
        HudRenderCallback.EVENT.register(CultHud::render);
        HudRenderCallback.EVENT.register(NineStepHud::render);
        HudRenderCallback.EVENT.register(WuyouHud::render);
        HudRenderCallback.EVENT.register(PhoenixHud::render);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            CultState.clear();
            NineStepState.clear();
            WuyouState.clear();
            PhoenixState.clear();
        });
    }

    private static boolean keyFreed = false;

    /**
     * วิชาคุมกระบี่: vanilla ผูก C / X / L ไว้กับ Save/Load Toolbar Activator และ Advancements
     * ถ้าสองปุ่มชนกัน Minecraft ส่งการกดให้แค่ปุ่มเดียว จึงย้ายปุ่ม vanilla ออก (ทำครั้งเดียว และเฉพาะตอนที่ยังเป็นค่าเริ่มต้น)
     */
    private static void freeDefaultKeys(net.minecraft.client.MinecraftClient client) {
        if (keyFreed) return;
        keyFreed = true;
        boolean changed = false;
        KeyBinding[] vanilla = {client.options.saveToolbarActivatorKey, client.options.loadToolbarActivatorKey, client.options.advancementsKey};
        KeyBinding[] ours = {SW_KEYS[WuyouTimeline.RAIN], SW_KEYS[WuyouTimeline.ARRAY], SW_SUMMON_KEY};
        for (KeyBinding v : vanilla) {
            for (KeyBinding o : ours) {
                if (v != o && v.getBoundKeyTranslationKey().equals(o.getBoundKeyTranslationKey())
                        && v.getBoundKeyTranslationKey().equals(v.getDefaultKey().getTranslationKey())) {
                    v.setBoundKey(InputUtil.UNKNOWN_KEY);
                    changed = true;
                    AscensionMod.LOGGER.info("Unbound {} so the sword skill key works", v.getTranslationKey());
                }
            }
        }
        if (changed) {
            KeyBinding.updateKeysByCode();
            client.options.write();
        }
    }
}
