package com.aewcys.immortality.event;

import com.aewcys.immortality.api.BodyElement;
import com.aewcys.immortality.api.CultivationAPI;
import com.aewcys.immortality.api.CultivationRealm;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.logic.CultivationLogic;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Debug & admin commands (/immortality) for fast testing of realms, Spirit Roots, age/lifespan, toxicity, and reincarnation.
 */
public final class ImmortalityCommands {
    private ImmortalityCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("immortality")
                .then(Commands.literal("info").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    PlayerCultivationData d = CultivationLogic.getData(player);
                    ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                            "Mode=%s Tested=%s Realm=%s(%d) Sub=%d XP=%.1f/%.1f Qi=%.1f/%.1f Age=%d/%d Tox=%.1f Roots=%s Reinc=%d",
                            d.startMode(), d.rootTested(), d.realm().getSerializedName(), d.realm().level(),
                            d.subStage(), d.cultivationXp(), d.requiredXpForCurrentStage(),
                            d.spiritEnergy(), CultivationLogic.getMaxSpiritEnergy(player),
                            d.ageYears(), d.maxLifespanYears(), d.pillToxicity(),
                            d.spiritRoots(), d.reincarnationCount()
                    )).withStyle(ChatFormatting.AQUA), false);
                    return 1;
                }))
                .then(Commands.literal("breakthrough").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    CultivationLogic.BreakthroughOutcome out = CultivationAPI.attemptBreakthrough(player);
                    return out.succeeded() ? 1 : 0;
                }))
                .then(Commands.literal("realm")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("set")
                                .then(Commands.argument("realmLevel", IntegerArgumentType.integer(0, 7))
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            int lvl = IntegerArgumentType.getInteger(ctx, "realmLevel");
                                            CultivationAPI.debugSetRealm(player, CultivationRealm.fromLevel(lvl), 0);
                                            return 1;
                                        })
                                        .then(Commands.argument("subStage", IntegerArgumentType.integer(0, 3))
                                                .executes(ctx -> {
                                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                                    int lvl = IntegerArgumentType.getInteger(ctx, "realmLevel");
                                                    int sub = IntegerArgumentType.getInteger(ctx, "subStage");
                                                    CultivationAPI.debugSetRealm(player, CultivationRealm.fromLevel(lvl), sub);
                                                    return 1;
                                                })))))
                .then(Commands.literal("age")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("set")
                                .then(Commands.argument("years", IntegerArgumentType.integer(0, 100000))
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            CultivationAPI.debugSetAgeYears(player, IntegerArgumentType.getInteger(ctx, "years"));
                                            return 1;
                                        }))))
                .then(Commands.literal("lifespan")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("add")
                                .then(Commands.argument("years", IntegerArgumentType.integer(1, 50000))
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            CultivationAPI.addLifespanYears(player, IntegerArgumentType.getInteger(ctx, "years"));
                                            return 1;
                                        }))))
                .then(Commands.literal("xp")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("add")
                                .then(Commands.argument("amount", FloatArgumentType.floatArg(1.0f, 1000000.0f))
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            CultivationAPI.addCultivationXp(player, FloatArgumentType.getFloat(ctx, "amount"), false);
                                            return 1;
                                        }))))
                .then(Commands.literal("toxicity")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("clear").executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            CultivationAPI.cleanseToxicity(player, 200.0f);
                            return 1;
                        }))
                        .then(Commands.literal("add")
                                .then(Commands.argument("amount", FloatArgumentType.floatArg(1.0f, 150.0f))
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            CultivationAPI.addToxicity(player, FloatArgumentType.getFloat(ctx, "amount"));
                                            return 1;
                                        }))))
                .then(Commands.literal("root")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("boost")
                                .then(Commands.argument("element", StringArgumentType.word())
                                        .then(Commands.argument("delta", IntegerArgumentType.integer(1, 2000))
                                                .executes(ctx -> {
                                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                                    BodyElement el = BodyElement.byName(StringArgumentType.getString(ctx, "element"));
                                                    if (el == null) {
                                                        return 0;
                                                    }
                                                    CultivationAPI.boostSpiritRoot(player, el.index(), IntegerArgumentType.getInteger(ctx, "delta"));
                                                    return 1;
                                                })))))
                .then(Commands.literal("reincarnate")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            CultivationAPI.triggerReincarnation(player);
                            return 1;
                        }))
        );
    }
}
