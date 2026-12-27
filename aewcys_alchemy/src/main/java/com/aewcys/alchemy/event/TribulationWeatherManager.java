package com.aewcys.alchemy.event;

import com.aewcys.alchemy.AewcysAlchemyMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Coordinates real world weather transitions across one or more Tribulation-active cauldrons
 * per dimension, holding a ~10-second (200-tick) fade buffer before restoring pre-brew weather.
 * Persists active pre-storm snapshots in {@link SavedData} so forced storm weather recovers
 * cleanly if a server restarts mid-tribulation.
 */
@EventBusSubscriber(modid = AewcysAlchemyMod.MODID)
public final class TribulationWeatherManager {
    public static final int LEASE_TIMEOUT_TICKS = 10;
    public static final int RESTORE_GRACE_TICKS = 200;
    private static final int RECOVERY_GRACE_TICKS = 40;
    private static final String SAVED_DATA_NAME = AewcysAlchemyMod.MODID + "_tribulation_weather";

    public enum StormDemand {
        NONE,
        RAIN,
        THUNDER
    }

    private record WeatherSnapshot(boolean wasRaining, boolean wasThundering,
                                   int clearTime, int rainTime, int thunderTime) {
        static WeatherSnapshot capture(ServerLevel level) {
            if (level.getLevelData() instanceof ServerLevelData sld) {
                return new WeatherSnapshot(
                        sld.isRaining(), sld.isThundering(),
                        sld.getClearWeatherTime(), sld.getRainTime(), sld.getThunderTime()
                );
            }
            return new WeatherSnapshot(level.isRaining(), level.isThundering(), 12000, 0, 0);
        }
    }

    private record Lease(StormDemand demand, long expireGameTime) {
    }

    private static final class DimensionStormState {
        final Map<BlockPos, Lease> leases = new HashMap<>();
        WeatherSnapshot snapshot;
        boolean active = false;
        int graceRemainingTicks = 0;
    }

    private static final class StormSavedData extends SavedData {
        static final SavedData.Factory<StormSavedData> FACTORY = new SavedData.Factory<>(
                StormSavedData::new,
                StormSavedData::load
        );

        boolean activeOverride = false;
        boolean wasRaining = false;
        boolean wasThundering = false;
        int clearTime = 12000;
        int rainTime = 0;
        int thunderTime = 0;

        static StormSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
            StormSavedData data = new StormSavedData();
            data.activeOverride = tag.getBoolean("ActiveOverride");
            data.wasRaining = tag.getBoolean("WasRaining");
            data.wasThundering = tag.getBoolean("WasThundering");
            data.clearTime = tag.contains("ClearTime") ? tag.getInt("ClearTime") : 12000;
            data.rainTime = tag.getInt("RainTime");
            data.thunderTime = tag.getInt("ThunderTime");
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putBoolean("ActiveOverride", activeOverride);
            if (activeOverride) {
                tag.putBoolean("WasRaining", wasRaining);
                tag.putBoolean("WasThundering", wasThundering);
                tag.putInt("ClearTime", clearTime);
                tag.putInt("RainTime", rainTime);
                tag.putInt("ThunderTime", thunderTime);
            }
            return tag;
        }

        void setActiveSnapshot(WeatherSnapshot snap) {
            this.activeOverride = true;
            this.wasRaining = snap.wasRaining();
            this.wasThundering = snap.wasThundering();
            this.clearTime = snap.clearTime();
            this.rainTime = snap.rainTime();
            this.thunderTime = snap.thunderTime();
            setDirty();
        }

        void clearOverride() {
            if (!activeOverride) {
                return;
            }
            this.activeOverride = false;
            this.wasRaining = false;
            this.wasThundering = false;
            this.clearTime = 12000;
            this.rainTime = 0;
            this.thunderTime = 0;
            setDirty();
        }

        WeatherSnapshot toSnapshot() {
            return new WeatherSnapshot(wasRaining, wasThundering, clearTime, rainTime, thunderTime);
        }
    }

    private static final Map<ResourceKey<Level>, DimensionStormState> STATES = new HashMap<>();
    private static final Map<ResourceKey<Level>, Integer> PENDING_RESTORE = new HashMap<>();

    private TribulationWeatherManager() {
    }

    public static void reportStormDemand(ServerLevel level, BlockPos pos, StormDemand demand) {
        if (demand == StormDemand.NONE) {
            releaseStormDemand(level, pos);
            return;
        }
        PENDING_RESTORE.remove(level.dimension());
        DimensionStormState state = STATES.computeIfAbsent(level.dimension(), k -> new DimensionStormState());
        if (!state.active && state.graceRemainingTicks <= 0) {
            StormSavedData saved = level.getDataStorage().computeIfAbsent(StormSavedData.FACTORY, SAVED_DATA_NAME);
            if (saved.activeOverride) {
                state.snapshot = saved.toSnapshot();
            } else {
                state.snapshot = WeatherSnapshot.capture(level);
                saved.setActiveSnapshot(state.snapshot);
            }
        }
        state.leases.put(pos.immutable(), new Lease(demand, level.getGameTime() + LEASE_TIMEOUT_TICKS));
        state.active = true;
        state.graceRemainingTicks = 0;

        applyDemand(level, highestDemand(state));
    }

    public static void releaseStormDemand(ServerLevel level, BlockPos pos) {
        DimensionStormState state = STATES.get(level.dimension());
        if (state == null) {
            return;
        }
        state.leases.remove(pos);
        if (state.leases.isEmpty() && state.active) {
            beginGraceBuffer(level, state);
        }
    }

    public static int getGraceTicksRemaining(ServerLevel level) {
        DimensionStormState state = STATES.get(level.dimension());
        return state != null ? state.graceRemainingTicks : 0;
    }

    public static boolean hasActiveStorm(ServerLevel level) {
        DimensionStormState state = STATES.get(level.dimension());
        return state != null && state.active;
    }

    public static void clearForBatchSetup(ServerLevel level) {
        STATES.remove(level.dimension());
        PENDING_RESTORE.remove(level.dimension());
        StormSavedData saved = level.getDataStorage().get(StormSavedData.FACTORY, SAVED_DATA_NAME);
        if (saved != null) {
            saved.clearOverride();
        }
        level.setWeatherParameters(12000, 0, false, false);
        level.setRainLevel(0.0f);
        level.setThunderLevel(0.0f);
    }

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        StormSavedData saved = sl.getDataStorage().get(StormSavedData.FACTORY, SAVED_DATA_NAME);
        if (saved != null && saved.activeOverride) {
            PENDING_RESTORE.put(sl.dimension(), RECOVERY_GRACE_TICKS);
        }
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        DimensionStormState state = STATES.get(level.dimension());
        if (state == null) {
            Integer wait = PENDING_RESTORE.get(level.dimension());
            if (wait != null) {
                if (wait > 1) {
                    PENDING_RESTORE.put(level.dimension(), wait - 1);
                } else {
                    PENDING_RESTORE.remove(level.dimension());
                    StormSavedData saved = level.getDataStorage().get(StormSavedData.FACTORY, SAVED_DATA_NAME);
                    if (saved != null && saved.activeOverride) {
                        restorePreStormWeather(level, saved.toSnapshot());
                        saved.clearOverride();
                    }
                }
            }
            return;
        }
        PENDING_RESTORE.remove(level.dimension());

        long now = level.getGameTime();
        Iterator<Map.Entry<BlockPos, Lease>> it = state.leases.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().expireGameTime() < now) {
                it.remove();
            }
        }

        if (state.active) {
            if (state.leases.isEmpty()) {
                beginGraceBuffer(level, state);
            } else {
                StormDemand highest = highestDemand(state);
                boolean wantThunder = highest == StormDemand.THUNDER;
                if (!level.getLevelData().isRaining()
                        || level.getLevelData().isThundering() != wantThunder
                        || now % 20 == 0) {
                    applyDemand(level, highest);
                }
            }
            return;
        }

        if (state.graceRemainingTicks > 0) {
            state.graceRemainingTicks--;
            if (state.graceRemainingTicks > 0) {
                boolean keepThunder = state.snapshot != null && state.snapshot.wasThundering();
                if (!level.getLevelData().isRaining()
                        || level.getLevelData().isThundering() != keepThunder
                        || now % 20 == 0) {
                    level.setWeatherParameters(0, 600, true, keepThunder);
                }
            } else {
                restorePreStormWeather(level, state.snapshot);
                StormSavedData saved = level.getDataStorage().get(StormSavedData.FACTORY, SAVED_DATA_NAME);
                if (saved != null) {
                    saved.clearOverride();
                }
                STATES.remove(level.dimension());
            }
        } else if (state.leases.isEmpty()) {
            StormSavedData saved = level.getDataStorage().get(StormSavedData.FACTORY, SAVED_DATA_NAME);
            if (saved != null) {
                saved.clearOverride();
            }
            STATES.remove(level.dimension());
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel sl) {
            STATES.remove(sl.dimension());
            PENDING_RESTORE.remove(sl.dimension());
        }
    }

    private static StormDemand highestDemand(DimensionStormState state) {
        StormDemand max = StormDemand.NONE;
        for (Lease lease : state.leases.values()) {
            if (lease.demand() == StormDemand.THUNDER) {
                return StormDemand.THUNDER;
            }
            if (lease.demand() == StormDemand.RAIN) {
                max = StormDemand.RAIN;
            }
        }
        return max;
    }

    private static void applyDemand(ServerLevel level, StormDemand demand) {
        if (demand == StormDemand.THUNDER) {
            level.setWeatherParameters(0, 600, true, true);
        } else if (demand == StormDemand.RAIN) {
            level.setWeatherParameters(0, 600, true, false);
        }
    }

    private static void beginGraceBuffer(ServerLevel level, DimensionStormState state) {
        state.active = false;
        state.graceRemainingTicks = RESTORE_GRACE_TICKS;
        boolean keepThunder = state.snapshot != null && state.snapshot.wasThundering();
        level.setWeatherParameters(0, 600, true, keepThunder);
    }

    private static void restorePreStormWeather(ServerLevel level, WeatherSnapshot snap) {
        if (snap == null || (!snap.wasRaining() && !snap.wasThundering())) {
            int clearTicks = snap != null ? Math.max(12000, snap.clearTime()) : 12000;
            level.setWeatherParameters(clearTicks, 0, false, false);
            return;
        }
        int rainTicks = Math.max(600, snap.rainTime());
        level.setWeatherParameters(0, rainTicks, snap.wasRaining(), snap.wasThundering());
        if (level.getLevelData() instanceof ServerLevelData sld) {
            sld.setThunderTime(Math.max(600, snap.thunderTime()));
        }
    }
}
