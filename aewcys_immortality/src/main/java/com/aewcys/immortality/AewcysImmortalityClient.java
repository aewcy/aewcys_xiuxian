package com.aewcys.immortality;

import com.aewcys.immortality.client.ClientCultivationCache;
import com.aewcys.immortality.client.ClientHooks;
import com.aewcys.immortality.client.CultivationHudOverlay;
import com.aewcys.immortality.client.FlightVisualRenderer;
import com.aewcys.immortality.network.CultivationActionPayload;
import com.aewcys.immortality.network.UpdateTuningPayload;
import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Client-only entry point for HUD overlays, keybindings (K = panel, F = escape light), entity renderers, and config screen.
 */
@Mod(value = AewcysImmortalityMod.MODID, dist = Dist.CLIENT)
public class AewcysImmortalityClient {
    public static final KeyMapping OPEN_PANEL_KEY = new KeyMapping(
            "key.aewcys_immortality.open_panel",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_K,
            "key.categories.aewcys_immortality"
    );

    public static final KeyMapping FLIGHT_BOOST_KEY = new KeyMapping(
            "key.aewcys_immortality.flight_boost",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_F,
            "key.categories.aewcys_immortality"
    );

    public AewcysImmortalityClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }

    @EventBusSubscriber(modid = AewcysImmortalityMod.MODID, value = Dist.CLIENT)
    public static final class ModClientEvents {
        private ModClientEvents() {
        }

        @SubscribeEvent
        static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
            event.registerBelow(
                    VanillaGuiLayers.CAMERA_OVERLAYS,
                    ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "flight_speed_rain"),
                    FlightVisualRenderer::renderScreenSpeedRain
            );
            event.registerAbove(
                    VanillaGuiLayers.HOTBAR,
                    ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "cultivation_hud"),
                    CultivationHudOverlay::renderTopLeftCard
            );
            event.registerBelow(
                    VanillaGuiLayers.PLAYER_HEALTH,
                    ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "cultivation_xp_bar"),
                    CultivationHudOverlay::renderCultivationXpBar
            );
            event.registerAbove(
                    VanillaGuiLayers.FOOD_LEVEL,
                    ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "spirit_orb"),
                    CultivationHudOverlay::renderCenterSpiritOrb
            );
            event.registerAbove(
                    VanillaGuiLayers.CROSSHAIR,
                    ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "flight_side_hud"),
                    FlightVisualRenderer::renderFlightSideHud
            );
        }

        @SubscribeEvent
        static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
            event.register(OPEN_PANEL_KEY);
            event.register(FLIGHT_BOOST_KEY);
        }

        @SubscribeEvent
        static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(AewcysImmortalityRegistries.PUTUAN_SEAT.get(), NoopRenderer::new);
        }
    }

    @EventBusSubscriber(modid = AewcysImmortalityMod.MODID, value = Dist.CLIENT)
    public static final class GameClientEvents {
        private static boolean shiftedXpLevel = false;
        private static double escapeScrollAccumulator = 0.0;

        private GameClientEvents() {
        }

        @SubscribeEvent
        static void onMouseScrolling(InputEvent.MouseScrollingEvent event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.screen != null || !mc.player.getAbilities().flying) {
                escapeScrollAccumulator = 0.0;
                return;
            }
            var cultData = ClientCultivationCache.get();
            if (cultData.realm().level() < 3
                    || (!FlightVisualRenderer.isEscapeLightClient(mc.player)
                    && !FlightVisualRenderer.isEscapeChargingClient(mc.player))) {
                escapeScrollAccumulator = 0.0;
                return;
            }
            // Intercept scroll ONLY during Golden Core+ Escape-Light so hotbar stays still while adjusting speed
            event.setCanceled(true);
            escapeScrollAccumulator += event.getScrollDeltaY();
            if (Math.abs(escapeScrollAccumulator) < 0.75) {
                return;
            }
            int dir = escapeScrollAccumulator > 0.0 ? 1 : -1;
            escapeScrollAccumulator = 0.0;
            float cur = cultData.tuning().escapeFlightScale();
            float next = com.aewcys.immortality.api.PlayerCultivationData.TuningState.stepScale10Pct(cur, dir);
            if (Math.abs(next - cur) > 0.005f) {
                ClientCultivationCache.updateLocalTuning(UpdateTuningPayload.StatKey.ESCAPE_FLIGHT_SCALE, next);
                PacketDistributor.sendToServer(new UpdateTuningPayload(
                        UpdateTuningPayload.StatKey.ESCAPE_FLIGHT_SCALE, next, true));
                mc.getSoundManager().play(SimpleSoundInstance.forUI(
                        SoundEvents.UI_BUTTON_CLICK.value(), 0.78f + next * 0.52f, 0.16f));
            }
        }

        @SubscribeEvent
        static void onClientTickPre(ClientTickEvent.Pre event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.screen == null
                    && mc.player.getAbilities().flying
                    && ClientCultivationCache.get().realm().level() >= 2
                    && FLIGHT_BOOST_KEY.getKey().equals(mc.options.keySwapOffhand.getKey())) {
                while (FLIGHT_BOOST_KEY.consumeClick()) {
                    sendEscapeLightKeyAction(mc);
                }
                while (mc.options.keySwapOffhand.consumeClick()) {
                    // Suppress offhand item swap only while airborne so [F] cleanly toggles 遁光
                }
            }
        }

        @SubscribeEvent
        static void onClientTick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            while (OPEN_PANEL_KEY.consumeClick()) {
                ClientHooks.openCultivationOrStartScreen();
            }
            while (FLIGHT_BOOST_KEY.consumeClick()) {
                sendEscapeLightKeyAction(mc);
            }
            FlightVisualRenderer.tickClient(mc);
        }

        private static void sendEscapeLightKeyAction(Minecraft mc) {
            if (mc.player != null
                    && (FlightVisualRenderer.isEscapeLightClient(mc.player)
                    || FlightVisualRenderer.isEscapeChargingClient(mc.player))) {
                // Immediate optimistic local abort + explicit idempotent server OFF (never re-toggles on lag mash)
                FlightVisualRenderer.abortEscapeClient();
                PacketDistributor.sendToServer(new CultivationActionPayload(CultivationActionPayload.Action.FORCE_EXIT_ESCAPE_LIGHT));
            } else {
                FlightVisualRenderer.clearAbortLock();
                if (mc.player != null && FlightVisualRenderer.canLocalStartEscape(mc.player)) {
                    FlightVisualRenderer.beginOptimisticChargeClient();
                }
                PacketDistributor.sendToServer(new CultivationActionPayload(CultivationActionPayload.Action.START_ESCAPE_LIGHT));
            }
        }

        @SubscribeEvent
        static void onClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            ClientCultivationCache.clearFlightStates();
            com.aewcys.immortality.client.EscapeLightWorldRenderer.clearAll();
        }

        @SubscribeEvent
        static void onRenderGuiLayerPre(RenderGuiLayerEvent.Pre event) {
            if (!AewcysImmortalityConfig.isHudEnabled()) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui || mc.gameMode == null || !mc.gameMode.canHurtPlayer()) {
                return;
            }
            if (event.getName().equals(VanillaGuiLayers.PLAYER_HEALTH)) {
                event.setCanceled(true);
                CultivationHudOverlay.renderStackedHealthBar(event.getGuiGraphics());
            } else if (event.getName().equals(VanillaGuiLayers.EXPERIENCE_LEVEL)
                    && ClientCultivationCache.get().canCultivate()) {
                // Shift vanilla XP level number down over the hotbar top so it clears the Cultivation XP bar & Spirit Orb
                shiftedXpLevel = true;
                event.getGuiGraphics().pose().pushPose();
                event.getGuiGraphics().pose().translate(0.0f, 8.0f, 0.0f);
            }
        }

        @SubscribeEvent
        static void onRenderGuiLayerPost(RenderGuiLayerEvent.Post event) {
            if (shiftedXpLevel && event.getName().equals(VanillaGuiLayers.EXPERIENCE_LEVEL)) {
                shiftedXpLevel = false;
                event.getGuiGraphics().pose().popPose();
            }
        }
    }
}
