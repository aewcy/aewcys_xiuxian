package com.aewcys.alchemy;

import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.slf4j.Logger;

/**
 * Entry point for the aewcys_alchemy modular Xianxia alchemy mod.
 */
@Mod(AewcysAlchemyMod.MODID)
public class AewcysAlchemyMod {
    public static final String MODID = "aewcys_alchemy";
    public static final Logger LOGGER = LogUtils.getLogger();

    public AewcysAlchemyMod(IEventBus modEventBus, ModContainer modContainer) {
        AewcysAlchemyRegistries.registerAll(modEventBus);
        modEventBus.addListener(this::commonSetup);
        modContainer.registerConfig(ModConfig.Type.COMMON, AewcysAlchemyConfig.SPEC);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("aewcys_alchemy 3x3x3 Alchemy Cauldron initialized (single flame purity: {}%, dual flame purity: {}%).",
                AewcysAlchemyConfig.SINGLE_FLAME_PURITY.getAsInt(),
                AewcysAlchemyConfig.DUAL_FLAME_PURITY.getAsInt());
    }
}
