package com.aewcys.immortality.logic;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.WorldCultivationRules;
import com.aewcys.immortality.network.AewcysImmortalityNetwork;
import com.mojang.serialization.Dynamic;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Persists per-world {@link WorldCultivationRules} in Overworld SavedData and broadcasts updates live.
 */
public class WorldRulesSavedData extends SavedData {
    private static final String DATA_NAME = AewcysImmortalityMod.MODID + "_world_rules";
    private WorldCultivationRules rules;

    public WorldRulesSavedData() {
        this(WorldCultivationRules.DEFAULT);
    }

    public WorldRulesSavedData(WorldCultivationRules rules) {
        this.rules = rules != null ? rules : WorldCultivationRules.DEFAULT;
    }

    public WorldCultivationRules rules() {
        return rules;
    }

    public void setRules(WorldCultivationRules next) {
        this.rules = next != null ? next : WorldCultivationRules.DEFAULT;
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        WorldCultivationRules.CODEC.encodeStart(NbtOps.INSTANCE, this.rules)
                .result()
                .ifPresent(encoded -> tag.put("rules", encoded));
        return tag;
    }

    public static WorldRulesSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.contains("rules")) {
            return WorldCultivationRules.CODEC.parse(new Dynamic<>(NbtOps.INSTANCE, tag.get("rules")))
                    .result()
                    .map(WorldRulesSavedData::new)
                    .orElseGet(WorldRulesSavedData::new);
        }
        return new WorldRulesSavedData();
    }

    public static WorldRulesSavedData getData(ServerLevel level) {
        ServerLevel overworld = level.getServer().getLevel(Level.OVERWORLD);
        ServerLevel target = overworld != null ? overworld : level;
        return target.getDataStorage().computeIfAbsent(
                new Factory<>(WorldRulesSavedData::new, WorldRulesSavedData::load, null),
                DATA_NAME
        );
    }

    public static WorldCultivationRules getCurrent(MinecraftServer server) {
        if (server == null) {
            return WorldCultivationRules.DEFAULT;
        }
        ServerLevel overworld = server.getLevel(Level.OVERWORLD);
        if (overworld == null) {
            return WorldCultivationRules.DEFAULT;
        }
        return getData(overworld).rules();
    }

    public static WorldCultivationRules getCurrent(ServerLevel level) {
        if (level == null) {
            return WorldCultivationRules.DEFAULT;
        }
        return getData(level).rules();
    }

    public static void updateAndBroadcast(ServerLevel level, WorldCultivationRules nextRules) {
        WorldRulesSavedData stored = getData(level);
        stored.setRules(nextRules);
        MinecraftServer server = level.getServer();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            CultivationLogic.recalculateAttributes(player, CultivationLogic.getData(player));
            CultivationLogic.saveAndSync(player, CultivationLogic.getData(player));
            AewcysImmortalityNetwork.syncWorldRules(player, stored.rules());
        }
    }
}
