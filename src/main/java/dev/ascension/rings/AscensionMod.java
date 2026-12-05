package dev.ascension.rings;

import dev.ascension.rings.ability.CultivationServer;
import dev.ascension.rings.ability.NineStepServer;
import dev.ascension.rings.ability.PhoenixSwordServer;
import dev.ascension.rings.ability.WuyouServer;
import dev.ascension.rings.network.Net;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.command.CommandManager;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AscensionMod implements ModInitializer {
    public static final String MOD_ID = "ascension_rings";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        AscensionConfig.load();
        ModSounds.init();

        // ปุ่ม O = นั่งสมาธิบรรลุขั้นหยวนอิง (ต้องผ่านก่อนใช้กระบี่/เก้าก้าว)
        ServerPlayNetworking.registerGlobalReceiver(Net.CU_ACTIVATE,
                (server, player, handler, buf, responseSender) -> {
                    // boolean skip (Shift+O) — แพ็กเก็ตเปล่าจากเวอร์ชันเก่านับเป็น false
                    boolean skip = buf.readableBytes() > 0 && buf.readBoolean();
                    server.execute(() -> CultivationServer.press(player, skip));
                });

        ServerPlayNetworking.registerGlobalReceiver(Net.NS_ACTIVATE,
                (server, player, handler, buf, responseSender) -> {
                    Vec3d aim = buf.readBoolean() ? new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble()) : null;
                    server.execute(() -> NineStepServer.press(player, aim));
                });

        ServerPlayNetworking.registerGlobalReceiver(Net.SW_CAST,
                (server, player, handler, buf, responseSender) -> {
                    int skill = buf.readByte();
                    int action = buf.readByte();
                    Vec3d aim = buf.readBoolean() ? new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble()) : null;
                    int entityId = buf.readInt();
                    server.execute(() -> WuyouServer.cast(player, skill, action, aim, entityId));
                });

        ServerPlayNetworking.registerGlobalReceiver(Net.SW_TOGGLE,
                (server, player, handler, buf, responseSender) -> server.execute(() -> WuyouServer.toggleFromKey(player)));

        ServerPlayNetworking.registerGlobalReceiver(Net.SW_STANCE,
                (server, player, handler, buf, responseSender) -> {
                    int st = buf.readByte();
                    server.execute(() -> WuyouServer.setStance(player, st));
                });

        // กระบี่เทพสงครามนรกเพลิงวิหค (K นอกโหมดกระบี่ L): K = เรียก/พุ่งปัก, คลิกขวาที่กระบี่ = เก็บ
        ServerPlayNetworking.registerGlobalReceiver(Net.WS_PRESS,
                (server, player, handler, buf, responseSender) -> {
                    int sword = buf.readByte();
                    Vec3d aim = buf.readBoolean() ? new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble()) : null;
                    server.execute(() -> PhoenixSwordServer.press(player, sword, aim));
                });
        ServerPlayNetworking.registerGlobalReceiver(Net.WS_RETRIEVE,
                (server, player, handler, buf, responseSender) -> {
                    int sword = buf.readByte();
                    server.execute(() -> PhoenixSwordServer.retrieve(player, sword));
                });
        // โหมดกระบี่ในมือ: G = ชัก/เก็บกระบี่เข้าตัว, คลิกซ้าย = ร่ายสกิลที่เลือก
        ServerPlayNetworking.registerGlobalReceiver(Net.WS_TOGGLE,
                (server, player, handler, buf, responseSender) -> {
                    int sword = buf.readByte();
                    server.execute(() -> PhoenixSwordServer.toggle(player, sword));
                });
        ServerPlayNetworking.registerGlobalReceiver(Net.WS_CAST,
                (server, player, handler, buf, responseSender) -> {
                    int sword = buf.readByte();
                    int skill = buf.readByte();
                    Vec3d aim = buf.readBoolean() ? new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble()) : null;
                    server.execute(() -> PhoenixSwordServer.cast(player, sword, skill, aim));
                });

        ServerTickEvents.END_SERVER_TICK.register(CultivationServer::tick);
        ServerTickEvents.END_SERVER_TICK.register(WuyouServer::tick);
        ServerTickEvents.END_SERVER_TICK.register(NineStepServer::tick);
        ServerTickEvents.END_SERVER_TICK.register(PhoenixSwordServer::tick);
        // ปิดเซิร์ฟเวอร์ตอนกระบี่ยังปักอยู่: คืนพื้นที่ขุดไว้ก่อน
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> PhoenixSwordServer.shutdown());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            CultivationServer.abort(handler.player);
            NineStepServer.abort(handler.player);
            WuyouServer.abort(handler.player);
            PhoenixSwordServer.abort(handler.player);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            CultivationServer.onJoin(handler.player, server);
            WuyouServer.syncTo(handler.player);
            PhoenixSwordServer.syncTo(handler.player);
        });
        // ตายแล้วเกิดใหม่: ขั้นการบำเพ็ญต้องติดตัวไปด้วย (แท็กอาจไม่ถูกคัดลอกในบางสภาพแวดล้อม) แล้วบอก client ใหม่
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (Cultivation.stored(oldPlayer) >= Cultivation.YUAN_YING) Cultivation.set(newPlayer, Cultivation.YUAN_YING);
            CultivationServer.syncTo(newPlayer);
        });

        // /summonsword = เรียกกระบี่ไร้กังวล 72 เล่มออกมา (ต้องบรรลุหยวนอิงก่อน) แล้วใช้ Z X C V B N M K ; พิมพ์ซ้ำเพื่อเก็บกระบี่
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(CommandManager.literal("summonsword").executes(ctx -> {
                WuyouServer.toggleMode(ctx.getSource().getPlayerOrThrow());
                return 1;
            }));
            dispatcher.register(CommandManager.literal("sword")
                    .then(CommandManager.literal("summon").executes(ctx -> {
                        WuyouServer.setMode(ctx.getSource().getPlayerOrThrow(), true);
                        return 1;
                    }))
                    .then(CommandManager.literal("dismiss").executes(ctx -> {
                        WuyouServer.setMode(ctx.getSource().getPlayerOrThrow(), false);
                        return 1;
                    })));
        });

        // /cultivation status | replay | reset | grant  (grant ต้องเป็น OP; ที่เหลือทุกคนใช้ได้)
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(CommandManager.literal("cultivation")
                        .executes(ctx -> {
                            var p = ctx.getSource().getPlayerOrThrow();
                            ctx.getSource().sendFeedback(() -> Text.translatable(
                                    Cultivation.stored(p) >= Cultivation.YUAN_YING
                                            ? "message.ascension_rings.cu_status_yuanying"
                                            : "message.ascension_rings.cu_status_none"), false);
                            return 1;
                        })
                        .then(CommandManager.literal("status").executes(ctx -> {
                            var p = ctx.getSource().getPlayerOrThrow();
                            ctx.getSource().sendFeedback(() -> Text.translatable(
                                    Cultivation.stored(p) >= Cultivation.YUAN_YING
                                            ? "message.ascension_rings.cu_status_yuanying"
                                            : "message.ascension_rings.cu_status_none"), false);
                            return 1;
                        }))
                        .then(CommandManager.literal("replay").executes(ctx -> {
                            CultivationServer.replay(ctx.getSource().getPlayerOrThrow());
                            return 1;
                        }))
                        .then(CommandManager.literal("reset").executes(ctx -> {
                            CultivationServer.reset(ctx.getSource().getPlayerOrThrow());
                            return 1;
                        }))
                        .then(CommandManager.literal("grant").requires(src -> src.hasPermissionLevel(2)).executes(ctx -> {
                            CultivationServer.grantInstant(ctx.getSource().getPlayerOrThrow());
                            return 1;
                        }))));

        // /lift <x y z> [dimension] = สกิล V: แหวกมิติ -> เก้าก้าวย่างอากาศ -> พุ่งไปโผล่ที่พิกัด (รองรับ ~ และข้ามมิติ) — คำสั่งแอดมิน
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(CommandManager.literal("lift").requires(src -> src.hasPermissionLevel(2))
                        .then(CommandManager.argument("pos", net.minecraft.command.argument.Vec3ArgumentType.vec3())
                                .executes(ctx -> {
                                    var src = ctx.getSource();
                                    Vec3d pos = net.minecraft.command.argument.Vec3ArgumentType.getVec3(ctx, "pos");
                                    return NineStepServer.begin(src.getPlayerOrThrow(), pos, src.getWorld()) ? 1 : 0;
                                })
                                .then(CommandManager.argument("dimension", net.minecraft.command.argument.DimensionArgumentType.dimension())
                                        .executes(ctx -> {
                                            var src = ctx.getSource();
                                            Vec3d pos = net.minecraft.command.argument.Vec3ArgumentType.getVec3(ctx, "pos");
                                            var dim = net.minecraft.command.argument.DimensionArgumentType.getDimensionArgument(ctx, "dimension");
                                            return NineStepServer.begin(src.getPlayerOrThrow(), pos, dim) ? 1 : 0;
                                        })))));

        LOGGER.info("Ascension Rings loaded");
    }
}
