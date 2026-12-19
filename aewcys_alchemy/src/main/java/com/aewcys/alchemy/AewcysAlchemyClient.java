package com.aewcys.alchemy;

import com.aewcys.alchemy.api.HerbMaturityData;
import com.aewcys.alchemy.client.AlchemyFurnaceRenderer;
import com.aewcys.alchemy.client.BillboardFlowerRenderer;
import com.aewcys.alchemy.item.MedicinalLiquidBottleItem;
import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/**
 * Client-only entry point for BlockEntity renderers, keybinds, and client config hooks.
 */
@Mod(value = AewcysAlchemyMod.MODID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = AewcysAlchemyMod.MODID, value = Dist.CLIENT)
public class AewcysAlchemyClient {
    public static final KeyMapping TOGGLE_HUD_KEY = new KeyMapping(
            "key.aewcys_alchemy.toggle_hud",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_H,
            "key.categories.aewcys_alchemy"
    );

    public AewcysAlchemyClient(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, AewcysAlchemyConfig.CLIENT_SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }

    @SubscribeEvent
    static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(AewcysAlchemyRegistries.ALCHEMY_FURNACE_BE.get(), AlchemyFurnaceRenderer::new);
        event.registerBlockEntityRenderer(AewcysAlchemyRegistries.BILLBOARD_FLOWER_BE.get(), BillboardFlowerRenderer::new);
    }

    @SubscribeEvent
    static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE_HUD_KEY);
    }

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ResourceLocation propId = ResourceLocation.fromNamespaceAndPath(AewcysAlchemyMod.MODID, "maturity");
            for (var herb : AewcysAlchemyRegistries.allSpiritHerbs()) {
                ItemProperties.register(herb.get(), propId, (stack, level, entity, seed) ->
                        HerbMaturityData.getTier(stack).modelPredicate());
            }
        });
    }

    @SubscribeEvent
    static void onRegisterItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tintIndex) -> {
            if (tintIndex != 0) {
                return 0xFFFFFFFF;
            }
            int rgb = MedicinalLiquidBottleItem.getLiquidData(stack).auraColor();
            return 0xFF000000 | (rgb & 0x00FFFFFF);
        }, AewcysAlchemyRegistries.MEDICINAL_LIQUID_BOTTLE.get());
    }
}
