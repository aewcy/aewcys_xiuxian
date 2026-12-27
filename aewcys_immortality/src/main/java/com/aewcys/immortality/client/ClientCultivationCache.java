package com.aewcys.immortality.client;

import com.aewcys.immortality.api.CultivationLoadoutData;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.api.StartMode;
import com.aewcys.immortality.network.SyncFlightStatePayload;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side cache holding the latest synced PlayerCultivationData, loadout, and active flight states.
 */
public final class ClientCultivationCache {
    private static PlayerCultivationData data = PlayerCultivationData.DEFAULT;
    private static CultivationLoadoutData loadout = CultivationLoadoutData.EMPTY;
    private static com.aewcys.immortality.api.WorldCultivationRules worldRules =
            com.aewcys.immortality.api.WorldCultivationRules.DEFAULT;
    private static boolean pendingStartPrompt = false;
    private static final Map<Integer, SyncFlightStatePayload> FLIGHT_STATES = new ConcurrentHashMap<>();

    private ClientCultivationCache() {
    }

    public static com.aewcys.immortality.api.WorldCultivationRules getWorldRules() {
        return worldRules;
    }

    public static void setWorldRules(com.aewcys.immortality.api.WorldCultivationRules next) {
        worldRules = next != null ? next : com.aewcys.immortality.api.WorldCultivationRules.DEFAULT;
    }

    public static PlayerCultivationData get() {
        return data;
    }

    public static CultivationLoadoutData getLoadout() {
        return loadout;
    }

    public static void setLoadout(CultivationLoadoutData next) {
        loadout = next != null ? next : CultivationLoadoutData.EMPTY;
    }

    public static void set(PlayerCultivationData next) {
        StartMode prevMode = data.startMode();
        data = next != null ? next : PlayerCultivationData.DEFAULT;
        if (data.startMode() == StartMode.UNDECIDED && (pendingStartPrompt || prevMode != StartMode.UNDECIDED)) {
            pendingStartPrompt = false;
            ClientHooks.openStartModeIfNoScreen();
        }
    }

    public static void markPendingStartPrompt() {
        if (data.startMode() == StartMode.UNDECIDED) {
            ClientHooks.openStartModeIfNoScreen();
        } else {
            pendingStartPrompt = true;
        }
    }

    public static void setFlightState(SyncFlightStatePayload payload) {
        if (payload == null) {
            return;
        }
        FLIGHT_STATES.put(payload.entityId(), payload);
        FlightVisualRenderer.onServerFlightSynced(payload);
    }

    public static SyncFlightStatePayload getFlightState(int entityId) {
        return FLIGHT_STATES.get(entityId);
    }

    public static void clearFlightStates() {
        FLIGHT_STATES.clear();
    }

    public static void updateLocalTuning(com.aewcys.immortality.network.UpdateTuningPayload.StatKey key, float scale) {
        PlayerCultivationData.TuningState cur = data.tuning();
        PlayerCultivationData.TuningState next = switch (key) {
            case CRUISE_FLIGHT_SCALE -> cur.withCruiseFlightScale(scale);
            case ESCAPE_FLIGHT_SCALE -> cur.withEscapeFlightScale(scale);
            case ATTACK_POWER_SCALE -> cur.withAttackPowerScale(scale);
            case MINING_SPEED_SCALE -> cur.withMiningSpeedScale(scale);
        };
        data = data.withTuning(next);
    }
}
