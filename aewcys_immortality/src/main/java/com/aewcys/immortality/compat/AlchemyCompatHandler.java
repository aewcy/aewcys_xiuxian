package com.aewcys.immortality.compat;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.CultivationAPI;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.lang.reflect.Method;
import java.util.List;

/**
 * Optional zero-compile-dependency integration with aewcys_alchemy:
 * - Grants insight-scaled alchemy comprehension XP to nearby cultivating players when pills condense
 * - Listens to PillConsumedEvent for subtle comprehension feedback
 * (Cauldron tribulation structural wear is intentionally left untouched for vanilla rods & future formation mods;
 * personal lightning damage mitigation runs per-player in CultivationEventHandler.)
 */
@EventBusSubscriber(modid = AewcysImmortalityMod.MODID)
public final class AlchemyCompatHandler {
    private AlchemyCompatHandler() {
    }

    @SuppressWarnings("unchecked")
    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        if (!ModList.get().isLoaded("aewcys_alchemy")) {
            return;
        }
        event.enqueueWork(() -> {
            try {
                Class<? extends Event> condensedCls = (Class<? extends Event>) Class.forName("com.aewcys.alchemy.api.AlchemyEvents$PillCondensedEvent");
                Method getLevel = condensedCls.getMethod("getLevel");
                Method getPos = condensedCls.getMethod("getPos");
                Method getQuality = condensedCls.getMethod("getQuality");
                Method purityMethod = getQuality.getReturnType().getMethod("purity");

                NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, condensedCls, ev -> {
                    try {
                        if (!(getLevel.invoke(ev) instanceof ServerLevel sl)) {
                            return;
                        }
                        BlockPos pos = (BlockPos) getPos.invoke(ev);
                        Object quality = getQuality.invoke(ev);
                        int purity = (int) purityMethod.invoke(quality);
                        double xp = 4.0 + Math.max(0, purity - 50) * 0.2;
                        List<ServerPlayer> nearby = sl.getEntitiesOfClass(ServerPlayer.class, new AABB(pos).inflate(8.0));
                        for (ServerPlayer sp : nearby) {
                            if (CultivationAPI.getData(sp).canCultivate()) {
                                double insightFactor = 0.8 + CultivationAPI.getInsight(sp) * 0.025;
                                CultivationAPI.addCultivationXp(sp, xp * insightFactor, false);
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                });

                // Optional PillConsumedEvent hook: grants subtle Dao comprehension XP on consumption
                try {
                    Class<? extends Event> consumedCls = (Class<? extends Event>) Class.forName(
                            "com.aewcys.alchemy.api.AlchemyEvents$PillConsumedEvent");
                    Method consGetPlayer = consumedCls.getMethod("getPlayer");
                    NeoForge.EVENT_BUS.addListener(EventPriority.LOW, false, consumedCls, ev -> {
                        try {
                            if (consGetPlayer.invoke(ev) instanceof ServerPlayer sp
                                    && CultivationAPI.getData(sp).canCultivate()) {
                                CultivationAPI.addCultivationXp(sp, 1.5, false);
                            }
                        } catch (Throwable ignored) {
                        }
                    });
                } catch (ClassNotFoundException ignored) {
                    // Supported cleanly once aewcys_alchemy emits PillConsumedEvent
                }
                AewcysImmortalityMod.LOGGER.info("aewcys_immortality linked optional alchemy event listeners.");
            } catch (Throwable t) {
                AewcysImmortalityMod.LOGGER.warn("Failed to bind optional aewcys_alchemy events", t);
            }
        });
    }
}
