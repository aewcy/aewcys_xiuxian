package com.aewcys.immortality.client;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.client.ui.MeridianDantianRenderer;
import com.aewcys.immortality.client.ui.XianxiaWidgets;
import com.aewcys.immortality.logic.FlightHandler;
import com.aewcys.immortality.network.SyncFlightStatePayload;
import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side 3-Tier Flight, Cinematic Camera & Speed-Rain Controller:
 * - Ctrl (Sprint): Normal physical speed boost + smooth aerodynamic horizontal flight pose.
 * - [F] Key: Exclusively toggles 身化遁光 (Escape-Light Comet + lens flare + Mach vapor cone).
 * - Screen-space Polar Speed-Rain streaks + dynamic FOV tunnel + turn banking roll for genuine extreme-velocity feel.
 */
@EventBusSubscriber(modid = AewcysImmortalityMod.MODID, value = Dist.CLIENT)
public final class FlightVisualRenderer {
    private static final DustParticleOptions[] ELEMENT_DUST = {
            new DustParticleOptions(new Vector3f(0.96f, 0.82f, 0.36f), 1.40f),
            new DustParticleOptions(new Vector3f(0.30f, 0.88f, 0.50f), 1.40f),
            new DustParticleOptions(new Vector3f(0.28f, 0.80f, 1.00f), 1.40f),
            new DustParticleOptions(new Vector3f(1.00f, 0.42f, 0.24f), 1.40f),
            new DustParticleOptions(new Vector3f(0.86f, 0.62f, 0.30f), 1.40f)
    };

    private static final int SPEED_RAIN_COUNT = 56;
    private static final Map<Integer, Float> FLAT_BLEND_MAP = new ConcurrentHashMap<>();
    private static final Map<Integer, Float> FLIGHT_YAW_MAP = new ConcurrentHashMap<>();
    private static final Map<Integer, Integer> PUSHED_FLAT_POSE_DEPTH = new ConcurrentHashMap<>();

    private static float smoothedFovBoost = 0.0f;
    private static float launchFovKick = 0.0f;
    private static float smoothedSpeedBps = 0.0f;
    private static float smoothedCamDist = 4.0f;
    private static float smoothedCamRoll = 0.0f;
    private static float prevPlayerYaw = 0.0f;
    private static boolean hasPrevYaw = false;
    private static float prevSpeedBps = 0.0f;
    private static boolean prevEscapeActive = false;
    private static boolean prevChargingActive = false;
    private static volatile boolean localForceAborted = false;
    private static boolean clientOptimisticEscapeDesired = false;
    private static boolean sawServerConfirmEscape = false;
    private static int clientOptimisticWaitTicks = 0;
    private static int clientOptimisticChargeTicks = 0;
    private static int launchBurstTicks = 0;
    private static int sonicBoomCooldown = 0;
    private static MachFlightSoundInstance activeWindSound = null;
    private static SupersonicFlightSoundInstance activeSupersonicSound = null;

    private FlightVisualRenderer() {
    }

    public static boolean isSwordFlying(Player player) {
        if (player == null || player.isSpectator() || !player.getAbilities().flying) {
            return false;
        }
        SyncFlightStatePayload fs = ClientCultivationCache.getFlightState(player.getId());
        if (fs != null && fs.swordFlying() && !fs.swordStack().isEmpty()) {
            return true;
        }
        if (player instanceof LocalPlayer local) {
            return ClientCultivationCache.get().realm().level() == 2 && !findLocalClientSword(local).isEmpty();
        }
        return false;
    }

    public static boolean isFreeAirFlying(Player player) {
        if (player == null || player.isSpectator() || !player.getAbilities().flying || isSwordFlying(player)) {
            return false;
        }
        if (player instanceof LocalPlayer) {
            return ClientCultivationCache.get().realm().level() >= 3;
        }
        SyncFlightStatePayload fs = ClientCultivationCache.getFlightState(player.getId());
        return fs != null && !fs.swordFlying();
    }

    public static boolean canLocalStartEscape(Player player) {
        if (player == null || player.isSpectator() || !player.getAbilities().flying) {
            return false;
        }
        PlayerCultivationData data = ClientCultivationCache.get();
        return data.realm().level() >= 4 && FlightHandler.getFlightEligibility(player, data).canFly();
    }

    public static void beginOptimisticChargeClient() {
        localForceAborted = false;
        clientOptimisticEscapeDesired = true;
        sawServerConfirmEscape = false;
        clientOptimisticWaitTicks = 12;
        clientOptimisticChargeTicks = FlightHandler.ESCAPE_CHARGE_TICKS;
    }

    public static void abortEscapeClient() {
        localForceAborted = true;
        clientOptimisticEscapeDesired = false;
        sawServerConfirmEscape = false;
        clientOptimisticWaitTicks = 0;
        clientOptimisticChargeTicks = 0;
        prevEscapeActive = false;
        prevChargingActive = false;
        launchBurstTicks = 0;
    }

    public static void clearAbortLock() {
        localForceAborted = false;
    }

    public static void onServerFlightSynced(SyncFlightStatePayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && payload.entityId() == mc.player.getId()) {
            if (payload.escapeLightActive() || payload.escapeCharging()) {
                if (!localForceAborted) {
                    clientOptimisticEscapeDesired = true;
                    sawServerConfirmEscape = true;
                    clientOptimisticWaitTicks = 0;
                    if (payload.escapeLightActive()) {
                        clientOptimisticChargeTicks = 0;
                    }
                }
            } else if (localForceAborted) {
                localForceAborted = false;
                clientOptimisticEscapeDesired = false;
                sawServerConfirmEscape = false;
                clientOptimisticWaitTicks = 0;
            } else if (sawServerConfirmEscape || clientOptimisticWaitTicks <= 0) {
                // Server terminated Escape-Light or refused start after RTT grace window
                clientOptimisticEscapeDesired = false;
                sawServerConfirmEscape = false;
                clientOptimisticWaitTicks = 0;
                clientOptimisticChargeTicks = 0;
            }
        }
    }

    public static boolean isEscapeLightClient(Player player) {
        if (player == null || player.isSpectator() || !player.getAbilities().flying) {
            return false;
        }
        if (player == Minecraft.getInstance().player) {
            if (localForceAborted) {
                return false;
            }
            if (clientOptimisticEscapeDesired) {
                return clientOptimisticChargeTicks == 0 && canLocalStartEscape(player);
            }
        }
        SyncFlightStatePayload fs = ClientCultivationCache.getFlightState(player.getId());
        return fs != null && fs.escapeLightActive();
    }

    public static boolean isEscapeChargingClient(Player player) {
        if (player == null || player.isSpectator() || !player.getAbilities().flying) {
            return false;
        }
        if (player == Minecraft.getInstance().player) {
            if (localForceAborted) {
                return false;
            }
            if (clientOptimisticEscapeDesired) {
                return clientOptimisticChargeTicks > 0;
            }
        }
        SyncFlightStatePayload fs = ClientCultivationCache.getFlightState(player.getId());
        return fs != null && fs.escapeCharging();
    }

    public static float getFlatBodyBlend(Player player) {
        if (player == null || isEscapeLightClient(player) || !isFreeAirFlying(player)) {
            return 0.0f;
        }
        return FLAT_BLEND_MAP.getOrDefault(player.getId(), 0.0f);
    }

    private static ItemStack findLocalClientSword(LocalPlayer player) {
        ItemStack main = player.getMainHandItem();
        if (!main.isEmpty() && main.is(net.minecraft.tags.ItemTags.SWORDS)) {
            return main;
        }
        ItemStack off = player.getOffhandItem();
        if (!off.isEmpty() && off.is(net.minecraft.tags.ItemTags.SWORDS)) {
            return off;
        }
        return ClientCultivationCache.getLoadout().getSwordSlot();
    }

    public static void tickClient(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            smoothedFovBoost = 0.0f;
            launchFovKick = 0.0f;
            smoothedSpeedBps = 0.0f;
            smoothedCamDist = 4.0f;
            smoothedCamRoll = 0.0f;
            hasPrevYaw = false;
            prevSpeedBps = 0.0f;
            prevEscapeActive = false;
            prevChargingActive = false;
            localForceAborted = false;
            clientOptimisticEscapeDesired = false;
            sawServerConfirmEscape = false;
            clientOptimisticChargeTicks = 0;
            activeWindSound = null;
            activeSupersonicSound = null;
            FLAT_BLEND_MAP.clear();
            FLIGHT_YAW_MAP.clear();
            EscapeLightWorldRenderer.clearAll();
            return;
        }

        for (Player p : mc.level.players()) {
            if (p.getAbilities().flying && isFreeAirFlying(p) && !isEscapeLightClient(p)) {
                double vx = p.getDeltaMovement().x;
                double vz = p.getDeltaMovement().z;
                double horizBps = Math.hypot(vx, vz) * 20.0;
                float targetFlat = Mth.clamp((float) ((horizBps - 6.0) / 16.0), 0.0f, 1.0f);
                float curFlat = FLAT_BLEND_MAP.getOrDefault(p.getId(), 0.0f);
                FLAT_BLEND_MAP.put(p.getId(), Mth.lerp(0.24f, curFlat, targetFlat));

                float baseYaw = p.yBodyRot;
                if (horizBps > 4.0) {
                    float targetMoveYaw = (float) (Mth.atan2(-vx, vz) * Mth.RAD_TO_DEG);
                    float prevMoveYaw = FLIGHT_YAW_MAP.getOrDefault(p.getId(), baseYaw);
                    FLIGHT_YAW_MAP.put(p.getId(), Mth.rotLerp(0.32f, prevMoveYaw, targetMoveYaw));
                } else {
                    FLIGHT_YAW_MAP.put(p.getId(), baseYaw);
                }
            } else {
                FLAT_BLEND_MAP.remove(p.getId());
                FLIGHT_YAW_MAP.remove(p.getId());
            }
        }

        if (sonicBoomCooldown > 0) {
            sonicBoomCooldown--;
        }

        PlayerCultivationData data = ClientCultivationCache.get();
        SyncFlightStatePayload selfState = ClientCultivationCache.getFlightState(player.getId());
        boolean flying = player.getAbilities().flying;
        int realm = data.realm().level();

        if (!flying || player.isSpectator() || realm < 2) {
            smoothedFovBoost = Mth.lerp(0.20f, smoothedFovBoost, 0.0f);
            launchFovKick = Mth.lerp(0.20f, launchFovKick, 0.0f);
            smoothedSpeedBps = Mth.lerp(0.25f, smoothedSpeedBps, 0.0f);
            smoothedCamDist = Mth.lerp(0.18f, smoothedCamDist, 4.0f);
            smoothedCamRoll = Mth.lerp(0.22f, smoothedCamRoll, 0.0f);
            hasPrevYaw = false;
            prevSpeedBps = 0.0f;
            prevEscapeActive = false;
            prevChargingActive = false;
            localForceAborted = false;
            clientOptimisticEscapeDesired = false;
            sawServerConfirmEscape = false;
            clientOptimisticChargeTicks = 0;
            activeWindSound = null;
            activeSupersonicSound = null;
            EscapeLightWorldRenderer.tickWindAndMotes(player, 0.0f, Vec3.ZERO, false, false);
            return;
        }

        FlightHandler.FlightEligibility elig = FlightHandler.getFlightEligibility(player, data);
        boolean localCanFly = elig.canFly() || (selfState != null && (selfState.swordFlying() || realm >= 3));
        if (!localCanFly) {
            smoothedFovBoost = Mth.lerp(0.20f, smoothedFovBoost, 0.0f);
            smoothedCamDist = Mth.lerp(0.18f, smoothedCamDist, 4.0f);
            smoothedCamRoll = Mth.lerp(0.22f, smoothedCamRoll, 0.0f);
            hasPrevYaw = false;
            prevEscapeActive = false;
            prevChargingActive = false;
            clientOptimisticEscapeDesired = false;
            sawServerConfirmEscape = false;
            clientOptimisticChargeTicks = 0;
            return;
        }

        if (activeWindSound == null || activeWindSound.isStopped()) {
            activeWindSound = new MachFlightSoundInstance(player);
            mc.getSoundManager().play(activeWindSound);
        }

        boolean forwardHeld = player.input != null && player.input.forwardImpulse > 0.05f;
        boolean chargingActive = isEscapeChargingClient(player);
        boolean escapeActive = isEscapeLightClient(player);
        boolean ctrlBoost = !escapeActive && !chargingActive && player.isSprinting() && forwardHeld;
        Vec3 look = player.getLookAngle().normalize();

        if (chargingActive && !prevChargingActive) {
            playEarAttachedSound(mc, AewcysImmortalityRegistries.FLIGHT_ESCAPE_CHARGE.get(), 0.95f, 1.0f);
        }
        prevChargingActive = chargingActive;

        if (escapeActive && (activeSupersonicSound == null || activeSupersonicSound.isStopped())) {
            activeSupersonicSound = new SupersonicFlightSoundInstance(player);
            mc.getSoundManager().play(activeSupersonicSound);
        }

        if (escapeActive && !prevEscapeActive) {
            playEarAttachedSound(mc, AewcysImmortalityRegistries.FLIGHT_ESCAPE_TRANSFORM.get(), 1.0f, 1.0f);
            EscapeLightWorldRenderer.spawnShockRing(player, look, 7.2f, 540L);
            launchBurstTicks = 12;
            launchFovKick = 0.24f;
        }
        boolean justDetonated = escapeActive && !prevEscapeActive;
        prevEscapeActive = escapeActive;
        if (launchBurstTicks > 0) {
            launchBurstTicks--;
        }
        launchFovKick = Mth.lerp(0.16f, launchFovKick, 0.0f);

        float baseBps = FlightHandler.getEffectiveBaseBps(data);
        float ctrlBps = FlightHandler.getEffectiveCtrlSprintBps(data);
        float escapeBps = FlightHandler.getEffectiveEscapeBps(data);

        // Foundation (Realm 2) uses pure native creative flying speed (zero custom look-vector boost);
        // Golden Core+ (Realm 3+) obeys panel tuning & Escape-Light scroll throttle with zero horizontal speed lock
        if (chargingActive) {
            player.setDeltaMovement(player.getDeltaMovement().scale(0.88));
        } else if (escapeActive && realm >= 4) {
            float targetBpt = FlightHandler.clampMaxBptSpeed(escapeBps);
            if (justDetonated) {
                player.setDeltaMovement(look.scale(targetBpt * 0.96));
            } else {
                Vec3 cur = player.getDeltaMovement();
                double accel = launchBurstTicks > 0 ? 0.74 : 0.44;
                player.setDeltaMovement(cur.lerp(look.scale(targetBpt), accel));
            }
        } else if (ctrlBoost && realm >= 3) {
            float targetBpt = FlightHandler.clampMaxBptSpeed(ctrlBps);
            Vec3 cur = player.getDeltaMovement();
            player.setDeltaMovement(cur.lerp(look.scale(targetBpt), 0.30));
        } else if (forwardHeld && realm >= 3) {
            float targetBpt = FlightHandler.clampMaxBptSpeed(baseBps);
            Vec3 cur = player.getDeltaMovement();
            if (cur.length() < targetBpt * 0.98 || data.tuning().cruiseFlightScale() < 0.99f) {
                player.setDeltaMovement(cur.lerp(look.scale(targetBpt), 0.25));
            }
        }

        if (player.getY() < 125.0) {
            int curCx = Mth.floor(player.getX()) >> 4;
            int curCz = Mth.floor(player.getZ()) >> 4;
            if (!mc.level.getChunkSource().hasChunk(curCx, curCz)) {
                Vec3 cur = player.getDeltaMovement();
                if (cur.y < 0.0) {
                    player.setDeltaMovement(cur.x, 0.0, cur.z);
                }
            }
        }

        if (clientOptimisticChargeTicks > 0) {
            clientOptimisticChargeTicks--;
        }
        if (clientOptimisticWaitTicks > 0) {
            clientOptimisticWaitTicks--;
            if (clientOptimisticWaitTicks == 0 && clientOptimisticEscapeDesired && !sawServerConfirmEscape) {
                clientOptimisticEscapeDesired = false;
                clientOptimisticChargeTicks = 0;
            }
        }

        float actualBps = (float) (player.getDeltaMovement().length() * 20.0);
        smoothedSpeedBps = Mth.lerp(0.32f, smoothedSpeedBps, actualBps);

        // Distinct camera dynamics: normal/Ctrl stays nimble & steady; [F] Escape-Light brings aggressive turn banking
        float yaw = player.getYRot();
        float targetRoll = 0.0f;
        if (hasPrevYaw && actualBps >= 36.0f) {
            float deltaYaw = Mth.wrapDegrees(yaw - prevPlayerYaw);
            float speedScale = Mth.clamp((actualBps - 36.0f) / 140.0f, 0.0f, 1.0f);
            float maxBank = escapeActive ? 4.8f : 2.1f;
            targetRoll = Mth.clamp(deltaYaw * (escapeActive ? 0.52f : 0.25f) * speedScale, -maxBank, maxBank);
        }
        prevPlayerYaw = yaw;
        hasPrevYaw = true;
        smoothedCamRoll = Mth.lerp(0.18f, smoothedCamRoll, targetRoll);

        EscapeLightWorldRenderer.tickWindAndMotes(player, actualBps, look, escapeActive, chargingActive);

        // Sonic barrier boom & Mach vapor dome exclusively belong to [F] Escape-Light supersonic break
        if (escapeActive && actualBps >= FlightHandler.SHOCKWAVE_THRESHOLD_BPS
                && prevSpeedBps < FlightHandler.SHOCKWAVE_THRESHOLD_BPS
                && sonicBoomCooldown <= 0) {
            playEarAttachedSound(mc, AewcysImmortalityRegistries.FLIGHT_SONIC_BOOM.get(), 1.0f, 1.0f);
            EscapeLightWorldRenderer.spawnShockRing(player, look, 7.6f, 560L);
            launchFovKick = Math.max(launchFovKick, 0.15f);
            sonicBoomCooldown = 36;
        }
        prevSpeedBps = actualBps;

        if (!escapeActive && isSwordFlying(player) && player.tickCount % 2 == 0) {
            int elemIdx = selfState != null ? Mth.clamp(selfState.dominantElementIndex(), 0, 4) : 2;
            mc.level.addParticle(ELEMENT_DUST[elemIdx],
                    player.getX() + (player.getRandom().nextDouble() - 0.5) * 0.22,
                    player.getY() + 0.04,
                    player.getZ() + (player.getRandom().nextDouble() - 0.5) * 0.22,
                    0.0, -0.02, 0.0);
        }

        float speedNorm = Mth.clamp((actualBps - 20.0f) / 860.0f, 0.0f, 1.0f);
        float targetFov = chargingActive
                ? -0.075f
                : (escapeActive
                    ? Mth.lerp(speedNorm, 0.19f, 0.38f) + launchFovKick
                    : (ctrlBoost ? Mth.lerp(speedNorm, 0.04f, 0.10f) : Mth.lerp(speedNorm, 0.01f, 0.05f)));
        smoothedFovBoost = Mth.lerp(chargingActive || justDetonated ? 0.36f : 0.22f, smoothedFovBoost, targetFov);

        float targetCamDist = chargingActive ? 3.15f : (escapeActive ? 7.9f : (ctrlBoost || actualBps > 48.0f ? 4.65f : 4.0f));
        smoothedCamDist = Mth.lerp(chargingActive || justDetonated ? 0.28f : 0.14f, smoothedCamDist, targetCamDist);
    }

    private static void playEarAttachedSound(Minecraft mc, SoundEvent sound, float volume, float pitch) {
        mc.getSoundManager().play(new SimpleSoundInstance(
                sound.getLocation(),
                SoundSource.PLAYERS,
                volume,
                pitch,
                SoundInstance.createUnseededRandom(),
                false,
                0,
                SoundInstance.Attenuation.NONE,
                0.0, 0.0, 0.0,
                true
        ));
    }

    /**
     * Peripheral Polar Speed-Rain Overlay:
     * Renders razor-tapered translucent rain-needles rushing radially outward around screen borders
     * (center r < 0.36 * halfDiag stays completely unobstructed). Registered below HUD overlays.
     */
    public static void renderScreenSpeedRain(GuiGraphics gg, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || player.isSpectator() || mc.options.hideGui || mc.screen != null || !player.getAbilities().flying) {
            return;
        }
        int realm = ClientCultivationCache.get().realm().level();
        boolean escape = isEscapeLightClient(player);
        if (realm < 2 || (!escape && smoothedSpeedBps < 95.0f) || smoothedSpeedBps < 45.0f) {
            return;
        }

        float speedNorm = escape
                ? Mth.clamp((smoothedSpeedBps - 60.0f) / 820.0f, 0.15f, 1.0f)
                : Mth.clamp((smoothedSpeedBps - 95.0f) / 220.0f, 0.0f, 0.38f);
        int sw = gg.guiWidth();
        int sh = gg.guiHeight();
        float cx = sw * 0.5f;
        float cy = sh * 0.5f;
        float halfDiag = (float) Math.hypot(cx, cy);
        float timeSec = (System.currentTimeMillis() & 0xFFFFFL) * 0.001f;
        float flowRate = Mth.lerp(speedNorm, 1.25f, 4.10f);

        gg.flush();
        Matrix4f mat = gg.pose().last().pose();

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int activeNeedles = escape
                ? Math.round(Mth.lerp(speedNorm, 24.0f, SPEED_RAIN_COUNT))
                : Math.round(Mth.lerp(speedNorm, 6.0f, 16.0f));
        int baseAlpha = escape
                ? Math.round(Mth.lerp(speedNorm, 68.0f, 148.0f))
                : Math.round(Mth.lerp(speedNorm, 16.0f, 38.0f));
        int[] tierRgb = escape
                ? EscapeLightWorldRenderer.resolveSpeedTierInfo(smoothedSpeedBps).primaryRgb()
                : null;
        int rCol = tierRgb != null ? Math.round(Mth.lerp(0.55f, 255, tierRgb[0])) : 205;
        int gCol = tierRgb != null ? Math.round(Mth.lerp(0.55f, 255, tierRgb[1])) : 238;
        int bCol = tierRgb != null ? Math.round(Mth.lerp(0.55f, 255, tierRgb[2])) : 255;

        for (int i = 0; i < activeNeedles; i++) {
            float hashA = frac(Math.sin(i * 127.1f + 31.7f) * 43758.5453f);
            float hashB = frac(Math.sin(i * 269.5f + 183.3f) * 24634.6345f);
            float phase = frac(hashB + timeSec * flowRate * (0.75f + 0.55f * hashA));

            // Inner annulus begins well outside center reticle & player silhouette
            float rStartFrac = Mth.lerp(phase, 0.36f, 0.96f);
            float needleLenFrac = Mth.lerp(speedNorm, 0.14f, 0.34f) * (0.65f + 0.65f * hashA);
            float rEndFrac = rStartFrac + needleLenFrac;
            if (rEndFrac > 1.24f) {
                rEndFrac = 1.24f;
            }
            if (rEndFrac - rStartFrac < 0.04f) {
                continue;
            }

            float angle = hashA * (Mth.TWO_PI) + (i * 0.11f);
            float cos = Mth.cos(angle);
            float sin = Mth.sin(angle);
            float px = -sin;
            float py = cos;

            float r0 = rStartFrac * halfDiag;
            float r1 = rEndFrac * halfDiag;
            float rm = (r0 + r1) * 0.5f;
            float halfThick = Mth.lerp(phase, 0.55f, 1.35f) * Mth.lerp(speedNorm, 0.75f, 1.30f);

            float lifeFade = (float) Math.sin(phase * Math.PI);
            int alpha = Math.round(baseAlpha * lifeFade);
            if (alpha <= 3) {
                continue;
            }

            // Razor-tapered diamond rain needle: tip(0) -> leftMid(alpha) -> tail(0) -> rightMid(alpha)
            bb.addVertex(mat, cx + cos * r0, cy + sin * r0, 0.0f).setColor(rCol, gCol, bCol, 0);
            bb.addVertex(mat, cx + cos * rm + px * halfThick, cy + sin * rm + py * halfThick, 0.0f).setColor(rCol, gCol, bCol, alpha);
            bb.addVertex(mat, cx + cos * r1, cy + sin * r1, 0.0f).setColor(rCol, gCol, bCol, 0);
            bb.addVertex(mat, cx + cos * rm - px * halfThick, cy + sin * rm - py * halfThick, 0.0f).setColor(rCol, gCol, bCol, alpha);
        }

        MeshData mesh = bb.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static float frac(double v) {
        return (float) (v - Math.floor(v));
    }

    public static void renderFlightSideHud(GuiGraphics gg, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || player.isSpectator() || mc.options.hideGui || !player.getAbilities().flying) {
            return;
        }
        PlayerCultivationData cultData = ClientCultivationCache.get();
        int realm = cultData.realm().level();
        if (realm < 2) {
            return;
        }

        int sw = gg.guiWidth();
        int sh = gg.guiHeight();
        int cx = sw / 2;

        int boxW = 164;
        int boxH = 38;
        int bx = Math.min(sw - boxW - 6, cx + 96);
        int by = sh - boxH - 4;
        if (bx < cx + 92) {
            bx = sw - boxW - 6;
            by = Math.max(8, sh - 86);
        }

        boolean charging = isEscapeChargingClient(player);
        boolean escape = isEscapeLightClient(player);
        boolean ctrlBoost = !escape && !charging && player.isSprinting();
        boolean chunkSkip = (escape && FlightHandler.getEffectiveEscapeBps(cultData) >= 105.0f)
                || (ctrlBoost && FlightHandler.getEffectiveCtrlSprintBps(cultData) >= 95.0f);
        SyncFlightStatePayload fs = ClientCultivationCache.getFlightState(player.getId());
        var tierInfo = EscapeLightWorldRenderer.resolveSpeedTierInfo(smoothedSpeedBps);

        int borderCol = charging ? 0xFFFFEB88 : (escape ? tierInfo.hudHex() : (ctrlBoost ? 0xFF54C8E8 : 0xFF3A8F70));
        // Near-opaque slate background prevents bright sky beams from bleeding awkwardly behind HUD text
        gg.fill(bx, by, bx + boxW, by + boxH, 0xEC0C1418);
        XianxiaWidgets.drawBorder(gg, bx, by, boxW, boxH, borderCol);
        gg.fill(bx + 1, by + 1, bx + boxW - 1, by + 2, 0x26FFFFFF);
        gg.fill(bx, by, bx + 3, by + 3, 0xFFD9A642);
        gg.fill(bx + boxW - 3, by, bx + boxW, by + 3, 0xFFD9A642);

        String modeLabel = charging
                ? "灵息聚敛 · 蓄势"
                : (escape
                    ? (realm >= 4 ? "身化剑虹 · 破空" : "身化遁光 · 破空")
                    : (ctrlBoost ? (realm == 2 ? "御剑疾飞" : "御风疾飞")
                        : (realm == 2 ? "御剑飞行" : (realm == 3 ? "金丹御空" : "凌虚御风"))));
        int modeCol = charging ? 0xFFFFEE96 : (escape ? tierInfo.hudHex() : (ctrlBoost ? 0xFF7BE8FF : 0xFF8BEAD2));
        gg.drawString(mc.font, modeLabel, bx + 6, by + 5, modeCol, true);

        // State tag / speed-light tier name on right of Row 1
        String stateTag = charging ? "蓄力中" : (escape ? tierInfo.name() : (ctrlBoost ? "平飞加速" : (realm == 2 ? "创造均速" : "常态")));
        int tagCol = charging ? 0xFFFFF0A0 : (escape ? tierInfo.hudHex() : (ctrlBoost ? 0xFF66E2FF : 0xFF8CA69E));
        gg.drawString(mc.font, stateTag, bx + boxW - mc.font.width(stateTag) - 6, by + 5, tagCol, true);

        int bpsInt = Math.round(smoothedSpeedBps);
        int alt = Mth.floor(player.getY());
        String metrics = String.format("遁速 %d 格/秒", bpsInt);
        gg.drawString(mc.font, metrics, bx + 6, by + 16, bpsInt >= 160 ? tierInfo.hudHex() : (bpsInt >= 65 ? 0xFF7BE8FF : 0xFFEAE2CE), true);
        String altStr = "高 " + alt;
        gg.drawString(mc.font, altStr, bx + boxW - mc.font.width(altStr) - 6, by + 16, 0xFF9EB5AE, true);

        // Row 3: Live remaining flight time countdown for current flight mode + [F]/[Ctrl] hint
        double drainPerSec = FlightHandler.getFlightSpiritCostPerSec(cultData, escape, ctrlBoost)
                * ClientCultivationCache.getWorldRules().flightCostScale();
        double regenPerSec = player.getAttributeValue(AewcysImmortalityRegistries.SPIRIT_REGEN);
        String remText = formatRemainingFlightTime(cultData.spiritEnergy(), drainPerSec, regenPerSec);
        int remCol = (drainPerSec > regenPerSec && (cultData.spiritEnergy() / Math.max(0.1, drainPerSec - regenPerSec)) <= 10.0)
                ? 0xFFFF9A66
                : (escape ? 0xFF7BE8FF : 0xFF9EE8CF);

        if (charging) {
            gg.drawString(mc.font, "蓄势破空...", bx + 6, by + 27, 0xFFFFDF7A, true);
            String closeHint = "[F] 取消";
            gg.drawString(mc.font, closeHint, bx + boxW - mc.font.width(closeHint) - 6, by + 27, 0xFFE5BA58, true);
        } else if (escape) {
            int pct = Math.round(cultData.tuning().escapeFlightScale() * 100.0f);
            String leftText = player.isCreative()
                    ? ("滚轮调速 " + pct + "%")
                    : (remText + " · " + pct + "%");
            gg.drawString(mc.font, leftText, bx + 6, by + 27, player.isCreative() ? 0xFF7BE8FF : remCol, true);
            String closeHint = "[F] 收光";
            gg.drawString(mc.font, closeHint, bx + boxW - mc.font.width(closeHint) - 6, by + 27, 0xFFE5BA58, true);
        } else if (realm == 2) {
            String leftText = player.isCreative() ? "踏剑凌风" : remText;
            gg.drawString(mc.font, leftText, bx + 6, by + 27, player.isCreative() ? 0xFF8CA69E : remCol, true);
            String swordHint = "[Ctrl] 疾飞";
            gg.drawString(mc.font, swordHint, bx + boxW - mc.font.width(swordHint) - 6, by + 27, 0xFFB8C4BC, true);
        } else if (realm == 3) {
            String leftText = player.isCreative()
                    ? ("限速 " + Math.round(cultData.tuning().cruiseFlightScale() * 100.0f) + "%")
                    : remText;
            gg.drawString(mc.font, leftText, bx + 6, by + 27, player.isCreative() ? 0xFF8C9B96 : remCol, true);
            String coreHint = "[Ctrl] 疾飞";
            gg.drawString(mc.font, coreHint, bx + boxW - mc.font.width(coreHint) - 6, by + 27, 0xFFB8C4BC, true);
        } else {
            int pct = Math.round(cultData.tuning().cruiseFlightScale() * 100.0f);
            String leftHint = player.isCreative()
                    ? (chunkSkip ? "预载加速" : ("限速 " + pct + "%"))
                    : remText;
            int leftCol = player.isCreative() ? (chunkSkip ? 0xFF66E8B8 : 0xFF8C9B96) : remCol;
            gg.drawString(mc.font, leftHint, bx + 6, by + 27, leftCol, true);
            String boostHint = "[F] 化虹";
            gg.drawString(mc.font, boostHint, bx + boxW - mc.font.width(boostHint) - 6, by + 27, 0xFFD9C28E, true);
        }
    }

    private static String formatRemainingFlightTime(double currentSpirit, double drainPerSec, double regenPerSec) {
        double net = drainPerSec - regenPerSec;
        if (net <= 0.1) {
            return "续航无忧";
        }
        int secs = Math.max(0, (int) Math.floor(Math.max(0.0, currentSpirit) / net));
        if (secs >= 60) {
            return String.format("余 %d分%02d秒", secs / 60, secs % 60);
        }
        return "余 " + secs + "秒";
    }

    @SubscribeEvent
    static void onComputeFov(ComputeFovModifierEvent event) {
        if (Math.abs(smoothedFovBoost) > 0.004f) {
            event.setNewFovModifier(Mth.clamp(event.getNewFovModifier() + smoothedFovBoost, 0.78f, 1.54f));
        }
    }

    @SubscribeEvent
    static void onCalculateCameraDistance(CalculateDetachedCameraDistanceEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && !mc.player.isSpectator() && mc.player.getAbilities().flying && ClientCultivationCache.get().realm().level() >= 2) {
            if (smoothedCamDist > 4.05f) {
                event.setDistance(Math.max(event.getDistance(), smoothedCamDist));
            } else if (smoothedCamDist < 3.92f) {
                event.setDistance(Math.min(event.getDistance(), smoothedCamDist));
            }
        }
    }

    @SubscribeEvent
    static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || player.isSpectator() || !player.getAbilities().flying || ClientCultivationCache.get().realm().level() < 2) {
            return;
        }
        if (Math.abs(smoothedCamRoll) > 0.02f) {
            event.setRoll(event.getRoll() + smoothedCamRoll);
        }
        boolean charging = isEscapeChargingClient(player);
        if (charging || (isEscapeLightClient(player) && (smoothedSpeedBps >= 145.0f || launchBurstTicks > 0))) {
            double t = (player.tickCount + event.getPartialTick());
            float tremorAmp = charging ? 0.065f : (launchBurstTicks > 0 ? 0.16f : Mth.clamp((smoothedSpeedBps - 145.0f) / 300.0f, 0.0f, 1.0f) * 0.09f);
            float microPitch = (float) (Math.sin(t * 1.95) * 0.6 + Math.sin(t * 3.4) * 0.4) * tremorAmp;
            float microYaw = (float) (Math.cos(t * 2.35) * 0.6) * tremorAmp;
            event.setPitch(event.getPitch() + microPitch);
            event.setYaw(event.getYaw() + microYaw);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        if (MeridianDantianRenderer.isRenderingPortrait()) {
            return;
        }
        Player player = event.getEntity();
        if (player.isSpectator() || !player.getAbilities().flying) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        // 身化遁光：遁光激活时仅在第三人称隐藏人物，第一人称保持可见；退出遁光瞬间恢复显示
        if (isEscapeLightClient(player) && (player != mc.player || !mc.options.getCameraType().isFirstPerson())) {
            event.setCanceled(true);
            return;
        }
        float flatBlend = getFlatBodyBlend(player);
        if (flatBlend > 0.02f) {
            PoseStack poseStack = event.getPoseStack();
            poseStack.pushPose();
            PUSHED_FLAT_POSE_DEPTH.merge(player.getId(), 1, Integer::sum);

            float bodyYaw = Mth.lerp(event.getPartialTick(), player.yBodyRotO, player.yBodyRot);
            float flightYaw = FLIGHT_YAW_MAP.getOrDefault(player.getId(), bodyYaw);
            float yawDelta = Mth.wrapDegrees(bodyYaw - flightYaw) * flatBlend;
            float effectiveYaw = bodyYaw - yawDelta;

            Vec3 vel = player.getDeltaMovement();
            double horiz = Math.hypot(vel.x, vel.z);
            float climbDeg = horiz > 0.05 ? Mth.clamp((float) (Math.atan2(vel.y, horiz) * Mth.RAD_TO_DEG), -40.0f, 40.0f) : 0.0f;
            float tiltDeg = flatBlend * Mth.clamp(86.0f - climbDeg, 42.0f, 132.0f);

            poseStack.translate(0.0, 0.9 * flatBlend, 0.0);
            poseStack.mulPose(Axis.YP.rotationDegrees(-effectiveYaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(tiltDeg));
            poseStack.mulPose(Axis.YP.rotationDegrees(bodyYaw));
            poseStack.translate(0.0, -0.9 * flatBlend, 0.0);
        }
    }

    @SubscribeEvent
    static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        if (MeridianDantianRenderer.isRenderingPortrait()) {
            return;
        }
        Player player = event.getEntity();
        PoseStack poseStack = event.getPoseStack();
        Integer depth = PUSHED_FLAT_POSE_DEPTH.get(player.getId());
        if (depth != null && depth > 0) {
            if (depth == 1) {
                PUSHED_FLAT_POSE_DEPTH.remove(player.getId());
            } else {
                PUSHED_FLAT_POSE_DEPTH.put(player.getId(), depth - 1);
            }
            poseStack.popPose();
        }

        if (!player.getAbilities().flying || isEscapeLightClient(player) || !isSwordFlying(player)) {
            return;
        }

        SyncFlightStatePayload fs = ClientCultivationCache.getFlightState(player.getId());
        ItemStack swordStack = (fs != null && !fs.swordStack().isEmpty())
                ? fs.swordStack()
                : (player instanceof LocalPlayer local ? findLocalClientSword(local) : ItemStack.EMPTY);
        if (swordStack.isEmpty()) {
            return;
        }

        Vec3 vel = player.getDeltaMovement();
        double horiz = Math.hypot(vel.x, vel.z);
        float pitchDeg = horiz > 0.05 ? Mth.clamp((float) (-Math.atan2(vel.y, horiz) * Mth.RAD_TO_DEG * 0.65), -35.0f, 35.0f) : 0.0f;
        float bob = Mth.sin((player.tickCount + event.getPartialTick()) * 0.14f) * 0.025f;
        float bodyYaw = Mth.lerp(event.getPartialTick(), player.yBodyRotO, player.yBodyRot);

        poseStack.pushPose();
        poseStack.translate(0.0, 0.02 + bob, 0.0);
        poseStack.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0f + pitchDeg));
        poseStack.mulPose(Axis.ZP.rotationDegrees(-45.0f));
        poseStack.scale(1.80f, 1.80f, 1.80f);

        Minecraft.getInstance().getItemRenderer().renderStatic(
                swordStack,
                ItemDisplayContext.FIXED,
                event.getPackedLight(),
                OverlayTexture.NO_OVERLAY,
                poseStack,
                event.getMultiBufferSource(),
                player.level(),
                player.getId()
        );
        poseStack.popPose();
    }
}
