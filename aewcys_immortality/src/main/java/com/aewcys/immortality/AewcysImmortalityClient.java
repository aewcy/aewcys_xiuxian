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

    public static final KeyMapping WORLD_RULES_KEY = new KeyMapping(
            "key.aewcys_immortality.world_rules",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_BACKSLASH,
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
            event.register(WORLD_RULES_KEY);
        }

        @SubscribeEvent
        static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(AewcysImmortalityRegistries.PUTUAN_SEAT.get(), NoopRenderer::new);
        }

        @SubscribeEvent
        static void onRegisterClientExtensions(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
            event.registerItem(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
                @Override
                public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                    return com.aewcys.immortality.client.render.SpiritTestingOrbRenderer.getInstance();
                }
            }, AewcysImmortalityRegistries.SPIRIT_TESTING_ORB.get());
        }

        @SubscribeEvent
        static void onAddEntityLayers(EntityRenderersEvent.AddLayers event) {
            for (var skin : event.getSkins()) {
                net.minecraft.client.renderer.entity.EntityRenderer<?> renderer = event.getSkin(skin);
                if (renderer instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer playerRenderer) {
                    playerRenderer.addLayer(new com.aewcys.immortality.client.ui.SeatedLotusRenderLayer(playerRenderer));
                }
            }
        }
    }

    @EventBusSubscriber(modid = AewcysImmortalityMod.MODID, value = Dist.CLIENT)
    public static final class GameClientEvents {
        private static boolean shiftedXpLevel = false;
        private static double escapeScrollAccumulator = 0.0;
        private static boolean wasJumpPressed = false;
        private static long lastJumpTapMs = 0L;
        private static long lastLockedHintMs = 0L;

        private GameClientEvents() {
        }

        @SubscribeEvent
        static void onMouseScrolling(InputEvent.MouseScrollingEvent event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.player.isSpectator() || mc.screen != null || !mc.player.getAbilities().flying) {
                escapeScrollAccumulator = 0.0;
                return;
            }
            var cultData = ClientCultivationCache.get();
            if (cultData.realm().level() < 4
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
            if (mc.player != null && !mc.player.isSpectator() && mc.screen == null
                    && mc.player.getAbilities().flying
                    && ClientCultivationCache.get().realm().level() >= 4
                    && FLIGHT_BOOST_KEY.getKey().equals(mc.options.keySwapOffhand.getKey())) {
                while (FLIGHT_BOOST_KEY.consumeClick()) {
                    sendEscapeLightKeyAction(mc);
                }
                while (mc.options.keySwapOffhand.consumeClick()) {
                    // Suppress offhand item swap only while flying at Nascent Soul+ so [F] cleanly toggles 化虹
                }
            }
        }

        @SubscribeEvent
        static void onClientTick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            while (OPEN_PANEL_KEY.consumeClick()) {
                ClientHooks.openCultivationOrStartScreen();
            }
            while (WORLD_RULES_KEY.consumeClick()) {
                if (mc.player != null && mc.screen == null) {
                    if (mc.player.isCreative() || mc.player.hasPermissions(2) || mc.hasSingleplayerServer()) {
                        mc.setScreen(new com.aewcys.immortality.client.WorldRulesScreen());
                    } else {
                        mc.player.displayClientMessage(
                                net.minecraft.network.chat.Component.translatable(
                                        "message.aewcys_immortality.world_rules_no_permission")
                                        .withStyle(net.minecraft.ChatFormatting.YELLOW),
                                true
                        );
                    }
                }
            }
            while (FLIGHT_BOOST_KEY.consumeClick()) {
                if (mc.player != null && !mc.player.isSpectator() && mc.screen == null && mc.player.getAbilities().flying
                        && ClientCultivationCache.get().realm().level() >= 4) {
                    sendEscapeLightKeyAction(mc);
                }
            }
            // Show a gentle cooldown-gated hint when attempting double-jump flight while below 10% relaunch threshold
            if (mc.player != null && mc.screen == null && !mc.player.isCreative() && !mc.player.isSpectator()) {
                boolean jumpNow = mc.options.keyJump.isDown();
                if (jumpNow && !wasJumpPressed) {
                    long nowMs = System.currentTimeMillis();
                    if (nowMs - lastJumpTapMs <= 340L
                            && CultivationHudOverlay.isClientFlightLocked(mc.player)
                            && nowMs - lastLockedHintMs >= 2500L) {
                        var data = ClientCultivationCache.get();
                        double maxQi = com.aewcys.immortality.logic.CultivationLogic.getMaxSpiritEnergy(mc.player);
                        double need = Math.max(com.aewcys.immortality.logic.FlightHandler.RELAUNCH_SPIRIT_MIN,
                                maxQi * com.aewcys.immortality.logic.FlightHandler.RELAUNCH_SPIRIT_FRACTION);
                        int missing = Math.max(1, (int) Math.ceil(need - data.spiritEnergy()));
                        mc.player.displayClientMessage(
                                net.minecraft.network.chat.Component.translatable(
                                        "message.aewcys_immortality.flight_locked_missing", missing)
                                        .withStyle(net.minecraft.ChatFormatting.GOLD),
                                true
                        );
                        lastLockedHintMs = nowMs;
                    }
                    lastJumpTapMs = nowMs;
                }
                wasJumpPressed = jumpNow;
            } else {
                wasJumpPressed = false;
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
            ClientCultivationCache.setWorldRules(com.aewcys.immortality.api.WorldCultivationRules.DEFAULT);
            CultivationHudOverlay.resetOrbSmoothing();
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
            } else if (event.getName().equals(VanillaGuiLayers.FOOD_LEVEL)) {
                event.setCanceled(true);
                CultivationHudOverlay.renderFoodBar(event.getGuiGraphics());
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
