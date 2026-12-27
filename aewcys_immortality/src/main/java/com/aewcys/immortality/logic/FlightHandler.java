package com.aewcys.immortality.logic;

import com.aewcys.immortality.api.BodyElement;
import com.aewcys.immortality.api.CultivationLoadoutData;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.network.AewcysImmortalityNetwork;
import com.aewcys.immortality.network.SyncFlightStatePayload;
import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Multi-Tier Xianxia Flight & Escape-Light engine:
 * - Realm 2 (筑基): Sword Flight at vanilla creative speed (10.8 / 20 b/s Ctrl; Escape-Light locked until 元婴)
 * - Realm 3 (金丹): Free Air Flight (75 / 115 Ctrl; Escape-Light locked until 元婴)
 * - Realm 4..7 (元婴..渡劫真仙): Unlimited-tier Free Flight + Scaled Escape-Light (up to 1100 b/s at 真仙)
 */
public final class FlightHandler {
    public static final int GOLDEN_CORE_MAX_ENDURANCE = 400; // Kept for legacy payload compatibility; Golden Core now uses Spirit Energy directly
    public static final double RELAUNCH_SPIRIT_FRACTION = 0.10; // Must recover 10% max spirit (min 10) after exhaustion before re-launching
    public static final double RELAUNCH_SPIRIT_MIN = 10.0;
    public static final float SHOCKWAVE_THRESHOLD_BPS = 195.0f;
    public static final int ESCAPE_CHARGE_TICKS = 5; // 0.25s crisp inward charge before detonating forward
    public static final float CHUNK_SKIP_ENTER_BPS = 45.0f;
    public static final float CHUNK_SKIP_EXIT_BPS = 22.0f;
    public static final int MAX_LANDING_FOCUS_TICKS = 340; // 17s failsafe ceiling (< 20s target)
    public static final TicketType<ChunkPos> LANDING_PRIORITY_TICKET =
            TicketType.create("aewcys_landing", Comparator.comparingLong(ChunkPos::toLong), 400);

    public record FlightEligibility(
            boolean canFly,
            boolean swordFlight,
            boolean limitedDuration,
            float baseBps,
            float escapeBps,
            ItemStack swordStack
    ) {
        public static final FlightEligibility DISABLED =
                new FlightEligibility(false, false, false, 10.8f, 10.8f, ItemStack.EMPTY);
    }

    private static final class ServerFlightState {
        boolean escapeLightEnabled = false;
        boolean escapeLightActive = false;
        boolean highSpeedChunkSkip = false;
        int goldenCoreEndurance = GOLDEN_CORE_MAX_ENDURANCE;
        boolean spiritExhausted = false;
        int escapeChargeTicks = 0;
        int notFlyingTicks = 0;
        boolean lastSyncedSword = false;
        boolean lastSyncedEscape = false;
        boolean lastSyncedCharging = false;
        int lastSyncedRatioBucket = 10;
        int spiritDrainCounter = 0;
        double lastPosX = Double.NaN;
        double lastPosY = 0.0;
        double lastPosZ = 0.0;
        float actualBps = 0.0f;
        int slowSettleTicks = 0;
        boolean landing3x3Focus = false;
        ServerLevel landingAnchorLevel = null;
        ChunkPos landingAnchorCenter = null;
        int landingFocusTicks = 0;
        int postFlightGraceTicks = 0;
        ItemStack lastSyncedStack = ItemStack.EMPTY;
    }

    private static final Map<UUID, ServerFlightState> STATES = new ConcurrentHashMap<>();

    private FlightHandler() {
    }

    public static float getBaseBpsForRealm(int realm) {
        return switch (realm) {
            case 2 -> 10.8f; // Exact vanilla creative flying speed
            case 3 -> 75.0f;
            case 4 -> 120.0f;
            case 5 -> 150.0f;
            case 6 -> 190.0f;
            default -> realm >= 7 ? 240.0f : 10.8f;
        };
    }

    public static float getCtrlSprintBpsForRealm(int realm) {
        return switch (realm) {
            case 2 -> 20.0f; // Creative Ctrl sprint flying speed
            case 3 -> 115.0f;
            case 4 -> 180.0f;
            case 5 -> 230.0f;
            case 6 -> 290.0f;
            default -> realm >= 7 ? 360.0f : 10.8f;
        };
    }

    public static float getEscapeBpsForRealm(int realm) {
        return switch (realm) {
            case 4 -> 480.0f;
            case 5 -> 680.0f;
            case 6 -> 880.0f;
            default -> realm >= 7 ? 1100.0f : 0.0f; // Forbidden below 元婴 (realm 4)
        };
    }

    public static float getEffectiveBaseBps(PlayerCultivationData data) {
        int realm = data.realm().level();
        if (realm < 3) {
            return getBaseBpsForRealm(realm);
        }
        return getBaseBpsForRealm(realm) * data.tuning().cruiseFlightScale();
    }

    public static float getEffectiveCtrlSprintBps(PlayerCultivationData data) {
        int realm = data.realm().level();
        if (realm < 3) {
            return getCtrlSprintBpsForRealm(realm);
        }
        return getCtrlSprintBpsForRealm(realm) * data.tuning().cruiseFlightScale();
    }

    public static float getEffectiveEscapeBps(PlayerCultivationData data) {
        int realm = data.realm().level();
        if (realm < 4) {
            return 0.0f;
        }
        return getEscapeBpsForRealm(realm) * data.tuning().escapeFlightScale();
    }

    /**
     * Fixed realm-based spirit drain per second so Qi Sea investments and breakthrough quality
     * genuinely extend continuous flight duration.
     */
    public static double getFlightCruiseCostPerSec(int realm) {
        return switch (realm) {
            case 2 -> 15.0;  // Foundation (360 base, 2.5 regen -> ~29s)
            case 3 -> 30.0;  // Golden Core (900 base, 5.5 regen -> ~37s)
            case 4 -> 55.0;  // Nascent Soul (2400 base, 12 regen -> ~56s; ~81s at 3160 Qi)
            case 5 -> 95.0;  // Deity Transform (6000 base, 26 regen -> ~87s)
            case 6 -> 140.0; // Dao Harmony (14000 base, 55 regen -> ~165s)
            default -> realm >= 7 ? 200.0 : 0.0; // Immortal (32000 base, 120 regen -> ~400s)
        };
    }

    public static double getFlightCtrlCostPerSec(int realm) {
        return switch (realm) {
            case 2 -> 28.0;  // Foundation (~14s)
            case 3 -> 55.0;  // Golden Core (~18s)
            case 4 -> 105.0; // Nascent Soul (~26s)
            case 5 -> 180.0; // Deity Transform (~39s)
            case 6 -> 260.0; // Dao Harmony (~68s)
            default -> realm >= 7 ? 360.0 : 0.0; // Immortal (~133s)
        };
    }

    public static double getFlightEscapeFullCostPerSec(int realm) {
        return switch (realm) {
            case 4 -> 175.0; // Nascent Soul (~15s at 100%; ~20s at 3160 Qi)
            case 5 -> 300.0; // Deity Transform (~22s at 100%)
            case 6 -> 420.0; // Dao Harmony (~38s at 100%)
            default -> realm >= 7 ? 600.0 : 0.0; // Immortal (~67s at 100%)
        };
    }

    public static double getFlightSpiritCostPerSec(PlayerCultivationData data, boolean escapeActive, boolean ctrlBoost) {
        if (data == null) {
            return 0.0;
        }
        int realm = data.realm().level();
        if (realm < 2) {
            return 0.0;
        }
        double cruise = getFlightCruiseCostPerSec(realm);
        if (escapeActive && realm >= 4) {
            double full = getFlightEscapeFullCostPerSec(realm);
            double scale = Mth.clamp(data.tuning().escapeFlightScale(), 0.01f, 1.0f);
            return cruise + (full - cruise) * scale;
        }
        return ctrlBoost ? getFlightCtrlCostPerSec(realm) : cruise;
    }

    public static double getRelaunchSpiritThreshold(Player player) {
        return Math.max(RELAUNCH_SPIRIT_MIN, CultivationLogic.getMaxSpiritEnergy(player) * RELAUNCH_SPIRIT_FRACTION);
    }

    public static boolean isSpiritExhausted(Player player) {
        if (player == null) {
            return false;
        }
        ServerFlightState state = STATES.get(player.getUUID());
        return state != null && state.spiritExhausted;
    }

    public static ItemStack findFlightSword(Player player) {
        if (player == null) {
            return ItemStack.EMPTY;
        }
        ItemStack main = player.getMainHandItem();
        if (!main.isEmpty() && main.is(ItemTags.SWORDS)) {
            return main.copy();
        }
        ItemStack off = player.getOffhandItem();
        if (!off.isEmpty() && off.is(ItemTags.SWORDS)) {
            return off.copy();
        }
        CultivationLoadoutData loadout = player.getData(AewcysImmortalityRegistries.CULTIVATION_LOADOUT.get());
        ItemStack slotSword = loadout.getSwordSlot();
        if (!slotSword.isEmpty() && slotSword.is(ItemTags.SWORDS)) {
            return slotSword.copy();
        }
        return ItemStack.EMPTY;
    }

    public static FlightEligibility getFlightEligibility(Player player, PlayerCultivationData data) {
        if (player == null || data == null || player.isSpectator()) {
            return FlightEligibility.DISABLED;
        }
        int realm = data.realm().level();
        if (realm < 2) {
            return FlightEligibility.DISABLED;
        }

        float base = getEffectiveBaseBps(data);
        float escape = getEffectiveEscapeBps(data);

        if (realm == 2) {
            ItemStack sword = findFlightSword(player);
            if (sword.isEmpty() || (!player.isCreative() && data.spiritEnergy() < 1.0)) {
                return FlightEligibility.DISABLED;
            }
            return new FlightEligibility(true, true, false, 10.8f, 0.0f, sword);
        }

        if (realm == 3) {
            if (!player.isCreative() && data.spiritEnergy() < 1.0) {
                return FlightEligibility.DISABLED;
            }
            // Golden Core: free bare-handed aerial flight gated strictly by Spirit Energy (no separate endurance bar)
            return new FlightEligibility(true, false, false, base, escape, ItemStack.EMPTY);
        }

        if (!player.isCreative() && data.spiritEnergy() < 1.0) {
            return FlightEligibility.DISABLED;
        }
        // Nascent Soul+ (Realm >= 4): permanent void/wind flight — never forced to stand on a sword
        return new FlightEligibility(true, false, false, base, escape, ItemStack.EMPTY);
    }

    public static void toggleEscapeLight(ServerPlayer player) {
        ServerFlightState state = STATES.computeIfAbsent(player.getUUID(), id -> new ServerFlightState());
        if (state.escapeLightEnabled || state.escapeLightActive || state.escapeChargeTicks > 0) {
            forceExitEscapeLight(player);
            return;
        }
        startEscapeLight(player);
    }

    /**
     * Explicit idempotent start for [F] key press: enables Escape-Light charge/flight
     * without ever toggling back OFF if client optimistic state lags behind server ticks.
     */
    public static void startEscapeLight(ServerPlayer player) {
        ServerFlightState state = STATES.computeIfAbsent(player.getUUID(), id -> new ServerFlightState());
        if (player.isSpectator()) {
            clearSpectatorFlightState(player, state, CultivationLogic.getData(player));
            return;
        }
        if (!player.getAbilities().flying) {
            syncFlightStateNow(player, state, CultivationLogic.getData(player));
            return;
        }
        PlayerCultivationData data = CultivationLogic.getData(player);
        FlightEligibility elig = getFlightEligibility(player, data);
        if (!elig.canFly()) {
            player.displayClientMessage(Component.translatable("message.aewcys_immortality.flight_locked")
                    .withStyle(ChatFormatting.YELLOW), true);
            syncFlightStateNow(player, state, data);
            return;
        }
        if (data.realm().level() < 4 || elig.escapeBps() <= 0.0f) {
            state.escapeLightEnabled = false;
            state.escapeLightActive = false;
            state.escapeChargeTicks = 0;
            player.displayClientMessage(Component.translatable("message.aewcys_immortality.escape_requires_golden_core")
                    .withStyle(ChatFormatting.GOLD), true);
            syncFlightStateNow(player, state, data);
            return;
        }
        if (!player.isCreative() && state.spiritExhausted) {
            int missing = Math.max(1, (int) Math.ceil(getRelaunchSpiritThreshold(player) - data.spiritEnergy()));
            player.displayClientMessage(Component.translatable("message.aewcys_immortality.flight_locked_missing", missing)
                    .withStyle(ChatFormatting.GOLD), true);
            syncFlightStateNow(player, state, data);
            return;
        }
        if (!state.escapeLightEnabled) {
            state.escapeLightEnabled = true;
            state.escapeChargeTicks = ESCAPE_CHARGE_TICKS;
            state.notFlyingTicks = 0;
            player.displayClientMessage(Component.translatable("message.aewcys_immortality.escape_light_on")
                    .withStyle(ChatFormatting.AQUA), true);
        }
        syncFlightStateNow(player, state, data);
    }

    /**
     * Explicit idempotent exit for [F] key press during high-speed flight / lag:
     * never re-toggles back ON if pressed repeatedly while chunks are still generating.
     */
    public static void forceExitEscapeLight(ServerPlayer player) {
        ServerFlightState state = STATES.computeIfAbsent(player.getUUID(), id -> new ServerFlightState());
        boolean wasOn = state.escapeLightEnabled || state.escapeLightActive || state.escapeChargeTicks > 0;
        boolean wasDeferring = state.highSpeedChunkSkip || wasOn;
        state.escapeLightEnabled = false;
        state.escapeLightActive = false;
        state.escapeChargeTicks = 0;
        state.highSpeedChunkSkip = false;
        state.slowSettleTicks = 0;
        state.postFlightGraceTicks = Math.max(state.postFlightGraceTicks, 60);
        if (wasOn) {
            player.displayClientMessage(Component.translatable("message.aewcys_immortality.escape_light_off")
                    .withStyle(ChatFormatting.GRAY), true);
        }
        if (wasDeferring) {
            flushStoppedChunksWith3x3Priority(player, state);
        }
        syncFlightStateNow(player, state, CultivationLogic.getData(player));
    }

    private static void syncFlightStateNow(ServerPlayer player, ServerFlightState state, PlayerCultivationData data) {
        FlightEligibility elig = getFlightEligibility(player, data);
        boolean swordFlyingNow = elig.canFly() && player.getAbilities().flying && elig.swordFlight();
        boolean chargingNow = elig.canFly() && player.getAbilities().flying && state.escapeLightEnabled && state.escapeChargeTicks > 0;
        boolean escapeNow = elig.canFly() && player.getAbilities().flying && state.escapeLightEnabled && !chargingNow;
        float ratio = state.goldenCoreEndurance / (float) GOLDEN_CORE_MAX_ENDURANCE;
        int domElem = BodyElement.classify(data.spiritRoots()).dominant().index();
        state.lastSyncedSword = swordFlyingNow;
        state.lastSyncedEscape = escapeNow;
        state.lastSyncedCharging = chargingNow;
        state.lastSyncedRatioBucket = Math.round(ratio * 20.0f);
        state.lastSyncedStack = swordFlyingNow ? elig.swordStack().copy() : ItemStack.EMPTY;
        AewcysImmortalityNetwork.syncFlightState(player, new SyncFlightStatePayload(
                player.getId(), swordFlyingNow, escapeNow, chargingNow, ratio, domElem, state.lastSyncedStack
        ));
    }

    private static void clearSpectatorFlightState(ServerPlayer player, ServerFlightState state, PlayerCultivationData data) {
        boolean hadActive = state.escapeLightEnabled || state.escapeLightActive || state.escapeChargeTicks > 0
                || state.highSpeedChunkSkip || state.landing3x3Focus || state.lastSyncedSword
                || state.lastSyncedEscape || state.lastSyncedCharging;
        state.escapeLightEnabled = false;
        state.escapeLightActive = false;
        state.escapeChargeTicks = 0;
        state.notFlyingTicks = 0;
        state.spiritDrainCounter = 0;
        state.highSpeedChunkSkip = false;
        state.slowSettleTicks = 0;
        state.postFlightGraceTicks = 0;
        state.lastPosX = Double.NaN;
        state.actualBps = 0.0f;
        if (state.landing3x3Focus) {
            clearLandingFocus(state, true, player);
        } else {
            releaseLandingTicket(state);
        }
        if (hadActive) {
            syncFlightStateNow(player, state, data);
        }
    }

    public static void tickServer(ServerPlayer player) {
        PlayerCultivationData data = CultivationLogic.getData(player);
        ServerFlightState state = STATES.computeIfAbsent(player.getUUID(), id -> new ServerFlightState());
        if (player.isSpectator()) {
            clearSpectatorFlightState(player, state, data);
            return;
        }
        FlightEligibility elig = getFlightEligibility(player, data);
        Abilities abilities = player.getAbilities();
        boolean creativeLike = player.isCreative();

        boolean currentlyFlying = abilities.flying;
        if (!creativeLike && state.spiritExhausted && data.spiritEnergy() >= getRelaunchSpiritThreshold(player)) {
            state.spiritExhausted = false;
        }
        boolean allowed = creativeLike || (elig.canFly() && !state.spiritExhausted);

        float desiredSpeed = (elig.canFly() && !state.spiritExhausted && data.realm().level() >= 3)
                ? Mth.clamp(elig.baseBps() / 225.0f, 0.005f, 0.55f)
                : 0.05f;
        boolean dirtyAbilities = false;

        if (!creativeLike) {
            if (!allowed) {
                if (abilities.flying) {
                    abilities.flying = false;
                    dirtyAbilities = true;
                    player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0, true, false, true));
                    player.displayClientMessage(Component.translatable("message.aewcys_immortality.flight_exhausted")
                            .withStyle(ChatFormatting.GOLD), true);
                }
                if (abilities.mayfly) {
                    abilities.mayfly = false;
                    dirtyAbilities = true;
                }
            } else if (!abilities.mayfly) {
                abilities.mayfly = true;
                dirtyAbilities = true;
            }
        }

        if (!player.isSpectator() && (!player.isCreative() || data.realm().level() >= 3)
                && Math.abs(abilities.getFlyingSpeed() - desiredSpeed) > 0.004f) {
            abilities.setFlyingSpeed(desiredSpeed);
            dirtyAbilities = true;
        }
        if (dirtyAbilities) {
            player.onUpdateAbilities();
        }

        state.goldenCoreEndurance = GOLDEN_CORE_MAX_ENDURANCE;

        // Strictly [F] toggles Escape-Light (遁光化虹, Realm >= 4 元婴+ only) with brief charge-up -> explosive launch
        boolean canEngageEscape = elig.canFly() && data.realm().level() >= 4 && (creativeLike || !state.spiritExhausted)
                && currentlyFlying && state.escapeLightEnabled;
        if (data.realm().level() < 4) {
            state.escapeLightEnabled = false;
            state.escapeChargeTicks = 0;
        }
        boolean chargingNow = canEngageEscape && state.escapeChargeTicks > 0;
        if (chargingNow) {
            state.escapeChargeTicks--;
        }
        boolean escapeNow = canEngageEscape && !chargingNow;
        boolean swordFlyingNow = elig.canFly() && (creativeLike || !state.spiritExhausted) && currentlyFlying && elig.swordFlight();

        if (currentlyFlying && elig.canFly() && (creativeLike || !state.spiritExhausted)) {
            state.notFlyingTicks = 0;
            player.fallDistance = 0.0f;
            if (!creativeLike && (++state.spiritDrainCounter % 10 == 0)) {
                boolean ctrlBoost = !escapeNow && player.isSprinting();
                double cost = getFlightSpiritCostPerSec(data, escapeNow, ctrlBoost) * 0.5
                        * WorldRulesSavedData.getCurrent(player.serverLevel()).flightCostScale();
                if (data.spiritEnergy() > cost) {
                    consumeSpiritQuiet(player, data, cost);
                } else {
                    consumeSpiritQuiet(player, data, data.spiritEnergy());
                    state.spiritExhausted = true;
                    state.escapeLightEnabled = false;
                    state.escapeChargeTicks = 0;
                    escapeNow = false;
                    chargingNow = false;
                    swordFlyingNow = false;
                    abilities.flying = false;
                    abilities.mayfly = false;
                    player.onUpdateAbilities();
                    player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0, true, false, true));
                    player.displayClientMessage(Component.translatable("message.aewcys_immortality.flight_exhausted")
                            .withStyle(ChatFormatting.GOLD), true);
                }
            }
        } else {
            state.spiritDrainCounter = 0;
            if (state.escapeLightEnabled && (player.onGround() || ++state.notFlyingTicks >= 4)) {
                state.escapeLightEnabled = false;
                state.escapeChargeTicks = 0;
                state.notFlyingTicks = 0;
            }
        }

        boolean prevHighSpeed = state.highSpeedChunkSkip;
        if (state.postFlightGraceTicks > 0) {
            state.postFlightGraceTicks--;
        }
        double px = player.getX();
        double py = player.getY();
        double pz = player.getZ();
        if (!Double.isNaN(state.lastPosX)) {
            double dx = px - state.lastPosX;
            double dy = py - state.lastPosY;
            double dz = pz - state.lastPosZ;
            float instantBps = (float) (Math.sqrt(dx * dx + dy * dy + dz * dz) * 20.0);
            if (instantBps <= 900.0f) {
                state.actualBps = state.actualBps * 0.4f + instantBps * 0.6f;
            }
        }
        state.lastPosX = px;
        state.lastPosY = py;
        state.lastPosZ = pz;

        // Speed-driven chunk deferral: skip transient ChunkMap tracking when cruising fast, then isolate 3x3 first on stop.
        // Hold brief 0.4s deceleration hysteresis after entering 3x3 landing focus so trailing speed frames don't flap it.
        boolean allowSpeedReenterSkip = !state.landing3x3Focus || state.landingFocusTicks >= 8;
        boolean fastBySpeed = currentlyFlying && elig.canFly() && data.realm().level() >= 3 && (creativeLike || !state.spiritExhausted) && !player.onGround()
                && (escapeNow
                || (player.isSprinting() && getEffectiveCtrlSprintBps(data) >= CHUNK_SKIP_ENTER_BPS)
                || (allowSpeedReenterSkip && (!state.highSpeedChunkSkip
                    ? state.actualBps >= CHUNK_SKIP_ENTER_BPS
                    : state.actualBps >= CHUNK_SKIP_EXIT_BPS)));
        if (fastBySpeed) {
            state.highSpeedChunkSkip = true;
            state.slowSettleTicks = 0;
            state.postFlightGraceTicks = Math.max(state.postFlightGraceTicks, 45);
            if (state.landing3x3Focus) {
                clearLandingFocus(state, false, player);
            }
        } else if (!currentlyFlying || !elig.canFly() || player.onGround()) {
            state.highSpeedChunkSkip = false;
            state.slowSettleTicks = 0;
        } else if (state.highSpeedChunkSkip) {
            if (state.actualBps < CHUNK_SKIP_EXIT_BPS) {
                if (++state.slowSettleTicks >= 2) {
                    state.highSpeedChunkSkip = false;
                    state.slowSettleTicks = 0;
                }
            } else {
                state.slowSettleTicks = 0;
            }
        }
        if (prevHighSpeed && !state.highSpeedChunkSkip) {
            state.postFlightGraceTicks = Math.max(state.postFlightGraceTicks, 60);
            flushStoppedChunksWith3x3Priority(player, state);
        } else if (state.landing3x3Focus) {
            tickLanding3x3Focus(player, state);
        }
        state.escapeLightActive = escapeNow;

        // Protect airborne/landing cultivators from dropping into ungenerated void while 3x3 is finishing.
        var chunkSource = player.serverLevel().getChunkSource();
        ChunkPos curChunkPos = player.chunkPosition();
        boolean centerReadyNow = isChunkReadyToSend(chunkSource.chunkMap, curChunkPos.x, curChunkPos.z);
        if (elig.canFly() && (creativeLike || !state.spiritExhausted) && !player.onGround()) {
            if (!currentlyFlying && !centerReadyNow && player.getY() < 260.0) {
                player.fallDistance = 0.0f;
                Vec3 sv = player.getDeltaMovement();
                if (sv.y < -0.04) {
                    player.setDeltaMovement(sv.x * 0.6, 0.0, sv.z * 0.6);
                    player.hurtMarked = true;
                }
            } else if (currentlyFlying && player.getY() < 160.0
                    && chunkSource.getChunk(curChunkPos.x, curChunkPos.z, ChunkStatus.FULL, false) == null) {
                Vec3 sv = player.getDeltaMovement();
                if (sv.y < 0.0) {
                    player.setDeltaMovement(sv.x, 0.0, sv.z);
                    player.hurtMarked = true;
                }
            }
        }

        float ratio = state.goldenCoreEndurance / (float) GOLDEN_CORE_MAX_ENDURANCE;
        int ratioBucket = Math.round(ratio * 20.0f);
        boolean stackChanged = !ItemStack.matches(state.lastSyncedStack, swordFlyingNow ? elig.swordStack() : ItemStack.EMPTY);
        if (swordFlyingNow != state.lastSyncedSword
                || escapeNow != state.lastSyncedEscape
                || chargingNow != state.lastSyncedCharging
                || (elig.limitedDuration() && Math.abs(ratioBucket - state.lastSyncedRatioBucket) >= 1)
                || stackChanged) {
            state.lastSyncedSword = swordFlyingNow;
            state.lastSyncedEscape = escapeNow;
            state.lastSyncedCharging = chargingNow;
            state.lastSyncedRatioBucket = ratioBucket;
            state.lastSyncedStack = swordFlyingNow ? elig.swordStack().copy() : ItemStack.EMPTY;

            int domElem = BodyElement.classify(data.spiritRoots()).dominant().index();
            SyncFlightStatePayload payload = new SyncFlightStatePayload(
                    player.getId(), swordFlyingNow, escapeNow, chargingNow, ratio, domElem, state.lastSyncedStack
            );
            AewcysImmortalityNetwork.syncFlightState(player, payload);
        }
    }

    private static void consumeSpiritQuiet(ServerPlayer player, PlayerCultivationData data, double amount) {
        var p = data.progression();
        double next = Math.max(0.0, p.spiritEnergy() - amount);
        PlayerCultivationData updated = data.withProgression(new PlayerCultivationData.ProgressionState(
                p.realm(), p.subStage(), p.cultivationXp(), next,
                p.foundationStability(), p.foundationGrade(), p.goldenCoreGrade(),
                p.pillToxicity(), p.bodyTemper(), p.breakthroughPity(),
                p.meditating(), p.qiShieldEnabled(), p.lightBodyEnabled()
        ));
        player.setData(AewcysImmortalityRegistries.CULTIVATION_DATA.get(), updated);
        // Always sync on every 0.5s drain tick so client Spirit Orb & countdown never drift out of phase
        AewcysImmortalityNetwork.syncCultivationData(player);
    }

    private static void flushStoppedChunksWith3x3Priority(ServerPlayer player, ServerFlightState state) {
        ServerLevel level = player.serverLevel();
        ChunkPos center = player.chunkPosition();
        if (are3x3ChunksReadyToSend(level, center)) {
            clearLandingFocus(state, false, player);
            movePlayerChunksSafely(player);
            return;
        }
        releaseLandingTicket(state);
        state.landing3x3Focus = true;
        state.landingAnchorLevel = level;
        state.landingAnchorCenter = center;
        state.landingFocusTicks = 0;
        // Distance 2 gives center level 31, 3x3 ring level 32 (BLOCK_TICKING -> chunk sends), 5x5 edge level 33 (FULL)
        level.getChunkSource().addRegionTicket(LANDING_PRIORITY_TICKET, center, 2, center);
        movePlayerChunksSafely(player);
    }

    private static void tickLanding3x3Focus(ServerPlayer player, ServerFlightState state) {
        ServerLevel level = player.serverLevel();
        if (state.landingAnchorLevel != level || state.landingAnchorCenter == null) {
            clearLandingFocus(state, false, player);
            movePlayerChunksSafely(player);
            return;
        }
        state.landingFocusTicks++;
        state.postFlightGraceTicks = Math.max(state.postFlightGraceTicks, 15);
        ChunkPos cur = player.chunkPosition();
        if (Math.abs(cur.x - state.landingAnchorCenter.x) > 1 || Math.abs(cur.z - state.landingAnchorCenter.z) > 1) {
            releaseLandingTicket(state);
            state.landingAnchorLevel = level;
            state.landingAnchorCenter = cur;
            level.getChunkSource().addRegionTicket(LANDING_PRIORITY_TICKET, cur, 2, cur);
            movePlayerChunksSafely(player);
        }
        boolean readyAndSent = are3x3ChunksReadyToSend(level, state.landingAnchorCenter)
                && !isAny3x3PendingSend(player, state.landingAnchorCenter);
        if (readyAndSent || state.landingFocusTicks >= MAX_LANDING_FOCUS_TICKS) {
            clearLandingFocus(state, true, player);
        }
    }

    private static void clearLandingFocus(ServerFlightState state, boolean expandViewDistance, ServerPlayer player) {
        releaseLandingTicket(state);
        state.landing3x3Focus = false;
        state.landingFocusTicks = 0;
        if (expandViewDistance && player != null) {
            movePlayerChunksSafely(player);
        }
    }

    private static void releaseLandingTicket(ServerFlightState state) {
        if (state.landingAnchorLevel != null && state.landingAnchorCenter != null) {
            state.landingAnchorLevel.getChunkSource().removeRegionTicket(
                    LANDING_PRIORITY_TICKET, state.landingAnchorCenter, 2, state.landingAnchorCenter);
        }
        state.landingAnchorLevel = null;
        state.landingAnchorCenter = null;
    }

    private static void movePlayerChunksSafely(ServerPlayer player) {
        if (player != null && player.connection != null) {
            player.serverLevel().getChunkSource().chunkMap.move(player);
        }
    }

    private static boolean isChunkReadyToSend(ChunkMap chunkMap, int cx, int cz) {
        return chunkMap.getChunkToSend(ChunkPos.asLong(cx, cz)) != null;
    }

    public static boolean are3x3ChunksReadyToSend(ServerLevel level, ChunkPos center) {
        ChunkMap chunkMap = level.getChunkSource().chunkMap;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!isChunkReadyToSend(chunkMap, center.x + dx, center.z + dz)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isAny3x3PendingSend(ServerPlayer player, ChunkPos center) {
        if (player.connection == null) {
            return false;
        }
        PlayerChunkSender sender = player.connection.chunkSender;
        if (sender == null) {
            return false;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (sender.isPending(ChunkPos.asLong(center.x + dx, center.z + dz))) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean shouldSkipChunkMove(ServerPlayer player) {
        if (player == null || player.isSpectator() || !player.getAbilities().flying || player.onGround()) {
            return false;
        }
        ServerFlightState state = STATES.get(player.getUUID());
        return state != null && !state.landing3x3Focus
                && (state.highSpeedChunkSkip || state.escapeLightActive || state.escapeLightEnabled);
    }

    public static boolean isLanding3x3Focus(ServerPlayer player) {
        if (player == null || player.isSpectator()) {
            return false;
        }
        ServerFlightState state = STATES.get(player.getUUID());
        return state != null && state.landing3x3Focus;
    }

    /**
     * Prevents synchronous blocking Level#getChunk(cx, cz) inside Entity#setPosRaw / getInBlockState
     * while flying, landing on decelerating chunks, or awaiting 3x3 chunk generation on the Server thread.
     */
    public static boolean shouldNonBlockEntitySetPos(ServerPlayer player) {
        if (player == null || player.isSpectator()) {
            return false;
        }
        ServerFlightState state = STATES.get(player.getUUID());
        if (state != null && (state.landing3x3Focus || state.postFlightGraceTicks > 0
                || state.highSpeedChunkSkip || state.escapeLightActive || state.escapeLightEnabled)) {
            return true;
        }
        if (player.onGround()) {
            return false;
        }
        PlayerCultivationData data = CultivationLogic.getData(player);
        if (!getFlightEligibility(player, data).canFly()) {
            return false;
        }
        if (player.getAbilities().flying) {
            return true;
        }
        ChunkPos cp = player.chunkPosition();
        return player.serverLevel().getChunkSource().getChunkNow(cp.x, cp.z) == null;
    }

    public static boolean isFlightPhysicsGraceActive(ServerPlayer player) {
        if (player == null || player.isSpectator()) {
            return false;
        }
        ServerFlightState state = STATES.get(player.getUUID());
        if (state != null && (state.escapeLightActive || state.escapeChargeTicks > 0
                || state.highSpeedChunkSkip || state.landing3x3Focus || state.postFlightGraceTicks > 0)) {
            return true;
        }
        PlayerCultivationData data = CultivationLogic.getData(player);
        if (data.realm().level() >= 3 && player.getAbilities().flying) {
            return true;
        }
        if (!player.onGround() && getFlightEligibility(player, data).canFly()) {
            ChunkPos cp = player.chunkPosition();
            return player.serverLevel().getChunkSource().getChunkNow(cp.x, cp.z) == null;
        }
        return false;
    }

    public static boolean isEscapeLightActive(Player player) {
        if (player == null || player.isSpectator()) {
            return false;
        }
        ServerFlightState state = STATES.get(player.getUUID());
        return state != null && state.escapeLightActive;
    }

    public static boolean isHighSpeedAuthorized(ServerPlayer player) {
        if (player == null || player.isSpectator()) {
            return false;
        }
        ServerFlightState state = STATES.get(player.getUUID());
        if (state != null && (state.escapeLightActive || state.escapeChargeTicks > 0
                || state.highSpeedChunkSkip || state.postFlightGraceTicks > 0)) {
            return true;
        }
        PlayerCultivationData data = CultivationLogic.getData(player);
        return player.getAbilities().flying && data.realm().level() >= 3
                && getEffectiveCtrlSprintBps(data) >= 180.0f;
    }

    public static int getGoldenCoreEndurance(Player player) {
        ServerFlightState state = STATES.get(player.getUUID());
        return state != null ? state.goldenCoreEndurance : GOLDEN_CORE_MAX_ENDURANCE;
    }

    public static void onPlayerDimensionOrRespawn(ServerPlayer player) {
        if (player == null) {
            return;
        }
        ServerFlightState state = STATES.get(player.getUUID());
        if (state != null) {
            releaseLandingTicket(state);
            state.landing3x3Focus = false;
            state.landingFocusTicks = 0;
            state.highSpeedChunkSkip = false;
            state.escapeLightEnabled = false;
            state.escapeLightActive = false;
            state.escapeChargeTicks = 0;
            state.spiritExhausted = false;
            state.postFlightGraceTicks = 0;
            state.lastPosX = Double.NaN;
        }
    }

    public static void onPlayerLoggedOut(ServerPlayer player) {
        if (player == null) {
            return;
        }
        ServerFlightState state = STATES.remove(player.getUUID());
        if (state != null) {
            releaseLandingTicket(state);
        }
    }

    public static float clampMaxBptSpeed(float blocksPerSec) {
        return Mth.clamp(blocksPerSec / 20.0f, 0.02f, 64.0f);
    }
}
