package dev.ascension.rings.client;

import dev.ascension.rings.client.nine.NineStepState;
import dev.ascension.rings.client.sword.SwordState;
import dev.ascension.rings.client.vfx.NineStepHud;
import dev.ascension.rings.client.vfx.NineStepRenderer;
import dev.ascension.rings.client.vfx.AscensionHud;
import dev.ascension.rings.client.vfx.AscensionRenderer;
import dev.ascension.rings.client.vfx.SwordHud;
import dev.ascension.rings.client.vfx.SwordRenderer;
import dev.ascension.rings.client.vfx.YinYangHud;
import dev.ascension.rings.client.vfx.YinYangRenderer;
import dev.ascension.rings.client.vfx.WuyouHud;
import dev.ascension.rings.client.vfx.WuyouRenderer;
import dev.ascension.rings.client.wuyou.WuyouState;
import dev.ascension.rings.WuyouTimeline;
import dev.ascension.rings.client.yinyang.YinYangState;
import dev.ascension.rings.network.Net;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import dev.ascension.rings.AscensionMod;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.util.UUID;

public class AscensionClient implements ClientModInitializer {
    /** ปุ่มสกิล = P (เปลี่ยนได้ใน Options > Controls) */
    public static KeyBinding ACTIVATE_KEY;
    /** ปุ่มสกิล Void Blade = G */
    public static KeyBinding SWORD_KEY;
    /** ปุ่มสกิล Yin-Yang Scripture = J (กดครั้งแรกเรียกมังกร กดอีกครั้งสั่งโจมตีจุดที่เล็ง) */
    public static KeyBinding YINYANG_KEY;
    /** ปุ่มสกิล Nine-Step (เก้าก้าวย่างอากาศ) = V */
    public static KeyBinding NINESTEP_KEY;
    /**
     * วิชาคุมกระบี่ (กระบี่ไร้กังวล 72 เล่ม) เรียงตามลำดับ Z X C V B N = สกิล 1-6
     * ช่อง V (index 3) ใช้ปุ่มเดียวกับ Nine-Step: ถ้าอยู่ในโหมดถือกระบี่ (/summonsword) จะเป็นกระบี่ล็อกเป้าแทน
     */
    public static final KeyBinding[] SW_KEYS = new KeyBinding[WuyouTimeline.SKILLS];
    /** R = เปลี่ยนสกิลกระบี่ที่เลือก (Shift+R ย้อนกลับ) — ใช้สกิลด้วยคลิกซ้าย */
    public static KeyBinding SW_NEXT_KEY;
    /** L = เรียก/เก็บกระบี่ไร้กังวล 72 เล่ม (กระบี่พุ่งแหวกมิติสวรรค์จากฟ้า) */
    public static KeyBinding SW_SUMMON_KEY;
    public static KeyBinding SW_STANCE_KEY;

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
        ACTIVATE_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.ascension_rings.activate",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_P,
                "key.categories.ascension_rings"));

        SWORD_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.ascension_rings.sword",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_G,
                "key.categories.ascension_rings"));

        YINYANG_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.ascension_rings.yinyang",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_J,
                "key.categories.ascension_rings"));

        NINESTEP_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.ascension_rings.ninestep",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_V,
                "key.categories.ascension_rings"));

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

        ClientTickEvents.START_CLIENT_TICK.register(WuyouState::driveRide);
        // คลิกซ้าย = ใช้สกิลกระบี่ที่เลือก (ดักก่อน vanilla ใน START tick จึงไม่ตี/ขุดเด็ดขาด)
        ClientTickEvents.START_CLIENT_TICK.register(WuyouState::pollAttack);

        ClientPlayNetworking.registerGlobalReceiver(Net.NS_START, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            net.minecraft.util.Identifier src = buf.readIdentifier(), dest = buf.readIdentifier();
            Vec3d start = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            Vec3d dir = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            Vec3d end = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            Vec3d landing = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            int dashT = buf.readInt();
            boolean jump = buf.readBoolean();
            client.execute(() -> NineStepState.start(id, src, dest, start, dir, end, landing, dashT, jump));
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.NS_END, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            client.execute(() -> NineStepState.end(id));
        });

        ClientPlayNetworking.registerGlobalReceiver(Net.YY_START, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            Vec3d start = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            Vec3d book = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            client.execute(() -> YinYangState.start(id, start, book));
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.YY_STRIKE, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            Vec3d target = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            double radius = buf.readDouble();
            int fly = buf.readInt();
            client.execute(() -> YinYangState.strike(id, target, radius, fly));
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.YY_REALM, (client, handler, buf, sender) -> {
            int mode = buf.readInt();
            client.execute(() -> YinYangState.realmEvent(mode));
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.YY_END, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            client.execute(() -> YinYangState.end(id));
        });

        ClientPlayNetworking.registerGlobalReceiver(Net.SWORD_START, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            Vec3d impact = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            double radius = buf.readDouble();
            client.execute(() -> SwordState.start(id, impact, radius));
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.SWORD_END, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            client.execute(() -> SwordState.stop(id));
        });

        ClientPlayNetworking.registerGlobalReceiver(Net.START, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            Vec3d pos = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            client.execute(() -> ClientState.start(id, pos));
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.END, (client, handler, buf, sender) -> {
            UUID id = buf.readUuid();
            client.execute(() -> ClientState.stop(id));
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            freeDefaultKey(client);
            while (ACTIVATE_KEY.wasPressed()) {
                AscensionMod.LOGGER.info("Ascension key pressed (screen={}, active={})",
                        client.currentScreen, ClientState.isLocalActive());
                if (client.player != null && client.currentScreen == null && !ClientState.isLocalActive() && !SwordState.isLocalActive()) {
                    ClientPlayNetworking.send(Net.ACTIVATE, PacketByteBufs.create());
                }
            }
            while (SWORD_KEY.wasPressed()) {
                AscensionMod.LOGGER.info("Void Blade key pressed (screen={})", client.currentScreen);
                if (client.player != null && client.currentScreen == null && !ClientState.isLocalActive() && !SwordState.isLocalActive()) {
                    ClientPlayNetworking.send(Net.SWORD_ACTIVATE, PacketByteBufs.create());
                }
            }
            while (YINYANG_KEY.wasPressed()) {
                AscensionMod.LOGGER.info("Yin-Yang key pressed (screen={})", client.currentScreen);
                boolean realm = YinYangState.inRealm;
                if (client.player != null && client.currentScreen == null
                        && (realm || (!ClientState.isLocalActive() && !SwordState.isLocalActive()))) {
                    PacketByteBuf out = PacketByteBufs.create();
                    boolean dive = !realm && client.options.sneakKey.isPressed() && YinYangState.isLocalOrbiting();
                    // กดครั้งที่ 2 (มังกรโคจรอยู่) -> แนบจุดที่เล็งตามเมาส์ไปให้ server
                    Vec3d aim = (!dive && YinYangState.isLocalOrbiting()) ? YinYangState.computeAim(client, 1.0f) : null;
                    out.writeBoolean(aim != null);
                    if (aim != null) {
                        out.writeDouble(aim.x);
                        out.writeDouble(aim.y);
                        out.writeDouble(aim.z);
                    }
                    out.writeByte(dive ? 1 : 0);
                    ClientPlayNetworking.send(Net.YY_ACTIVATE, out);
                }
            }
            // L = เรียก/เก็บกระบี่ (server ส่งฉากกลับมาเล่นให้ทุกคน)
            while (SW_SUMMON_KEY.wasPressed()) {
                if (client.player != null && client.currentScreen == null) {
                    ClientPlayNetworking.send(Net.SW_TOGGLE, PacketByteBufs.create());
                }
            }
            // วิชาคุมกระบี่: R = สลับสกิล (Shift+R ย้อน), Z X C B N = เลือกสกิลตรง ๆ, คลิกซ้าย = ใช้สกิลที่เลือก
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
                while (SW_KEYS[i].wasPressed()) WuyouState.select(client, i);
            }
            while (NINESTEP_KEY.wasPressed()) {
                if (WuyouState.localMode()) {
                    // ถือกระบี่อยู่: V = เลือกกระบี่ล็อกเป้า (Nine-Step ใช้ไม่ได้)
                    WuyouState.select(client, WuyouTimeline.HEART);
                    continue;
                }
                AscensionMod.LOGGER.info("Nine-Step key pressed (screen={})", client.currentScreen);
                if (client.player != null && client.currentScreen == null && !YinYangState.inRealm
                        && !ClientState.isLocalActive() && !SwordState.isLocalActive() && !NineStepState.isLocalActive()) {
                    PacketByteBuf out = PacketByteBufs.create();
                    // เล็งตามจุดเมาส์ (ไกลสุด 320) — server จะบังคับพุ่งอย่างน้อยตามระยะต่ำสุดใน config
                    Vec3d aim = YinYangState.computeAim(client, 1.0f);
                    out.writeBoolean(aim != null);
                    if (aim != null) {
                        out.writeDouble(aim.x);
                        out.writeDouble(aim.y);
                        out.writeDouble(aim.z);
                    }
                    ClientPlayNetworking.send(Net.NS_ACTIVATE, out);
                }
            }
            ClientState.tick(client);
            NineStepState.tick(client);
            SwordState.tick(client);
            YinYangState.tick(client);
            WuyouState.tick(client);
        });

        WorldRenderEvents.AFTER_TRANSLUCENT.register(AscensionRenderer::render);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(SwordRenderer::render);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(YinYangRenderer::render);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(NineStepRenderer::render);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(WuyouRenderer::render);
        HudRenderCallback.EVENT.register(AscensionHud::render);
        HudRenderCallback.EVENT.register(SwordHud::render);
        HudRenderCallback.EVENT.register(YinYangHud::render);
        HudRenderCallback.EVENT.register(NineStepHud::render);
        HudRenderCallback.EVENT.register(WuyouHud::render);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientState.clear();
            SwordState.clear();
            YinYangState.clear();
            NineStepState.clear();
            WuyouState.clear();
        });
    }

    private static boolean keyFreed = false;

    /**
     * vanilla ผูก P ไว้กับ Social Interactions: ถ้าสองปุ่มชนกัน Minecraft ส่งการกดให้แค่ปุ่มเดียว
     * จึงย้าย Social Interactions ออก (ทำครั้งเดียว และเฉพาะตอนที่ยังเป็น P ค่าเริ่มต้น)
     */
    private static void freeDefaultKey(net.minecraft.client.MinecraftClient client) {
        if (keyFreed) return;
        keyFreed = true;
        boolean changed = false;
        KeyBinding social = client.options.socialInteractionsKey;
        if (social.getDefaultKey().getCode() == GLFW.GLFW_KEY_P
                && social.equals(ACTIVATE_KEY) == false
                && social.getBoundKeyTranslationKey().equals(ACTIVATE_KEY.getBoundKeyTranslationKey())) {
            social.setBoundKey(InputUtil.UNKNOWN_KEY);
            changed = true;
            AscensionMod.LOGGER.info("Unbound Social Interactions from P so the Ascension key works");
        }
        // วิชาคุมกระบี่: vanilla ผูก C / X / L ไว้กับ Save/Load Toolbar Activator และ Advancements -> ย้ายออกถ้ายังเป็นค่าเริ่มต้นอยู่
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
