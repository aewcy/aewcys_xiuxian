package com.aewcys.immortality;

import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.slf4j.Logger;

/**
 * Entry point for aewcys_immortality, the modular Xianxia cultivation core mod.
 */
@Mod(AewcysImmortalityMod.MODID)
public class AewcysImmortalityMod {
    public static final String MODID = "aewcys_immortality";
    public static final Logger LOGGER = LogUtils.getLogger();

    public AewcysImmortalityMod(IEventBus modEventBus, ModContainer modContainer) {
        AewcysImmortalityRegistries.registerAll(modEventBus);
        modEventBus.addListener(this::commonSetup);
        modContainer.registerConfig(ModConfig.Type.COMMON, AewcysImmortalityConfig.SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, AewcysImmortalityConfig.CLIENT_SPEC);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("aewcys_immortality cultivation core initialized (ticksPerYear={}, initialLifespan={}..{}).",
                AewcysImmortalityConfig.ticksPerYear(),
                AewcysImmortalityConfig.initialLifespanMin(),
                AewcysImmortalityConfig.initialLifespanMax());
    }
}
