package com.aewcys.alchemy.api;

import com.aewcys.alchemy.block.entity.AlchemyFurnaceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/**
 * Public NeoForge bus events emitted by the aewcys_alchemy alchemy loop for future modular integration.
 */
public final class AlchemyEvents {
    private AlchemyEvents() {
    }

    /**
     * Fired on the server when a pill finishes condensing inside a 3x3x3 alchemy cauldron.
     */
    public static class PillCondensedEvent extends Event {
        private final Level level;
        private final BlockPos pos;
        private final AlchemyFurnaceBlockEntity furnace;
        private ItemStack result;
        private final PillQualityData quality;

        public PillCondensedEvent(Level level, BlockPos pos, AlchemyFurnaceBlockEntity furnace,
                                  ItemStack result, PillQualityData quality) {
            this.level = level;
            this.pos = pos;
            this.furnace = furnace;
            this.result = result;
            this.quality = quality;
        }

        public Level getLevel() {
            return level;
        }

        public BlockPos getPos() {
            return pos;
        }

        public AlchemyFurnaceBlockEntity getFurnace() {
            return furnace;
        }

        public ItemStack getResult() {
            return result;
        }

        public void setResult(ItemStack result) {
            this.result = result;
        }

        public PillQualityData getQuality() {
            return quality;
        }
    }

    /**
     * Fired on the server after a player consumes a pill and its medicinal effects are applied.
     */
    public static class PillConsumedEvent extends Event {
        private final ServerPlayer player;
        private final ItemStack stack;
        private final PillQualityData quality;
        private final float scale;

        public PillConsumedEvent(ServerPlayer player, ItemStack stack, PillQualityData quality, float scale) {
            this.player = player;
            this.stack = stack;
            this.quality = quality;
            this.scale = scale;
        }

        public ServerPlayer getPlayer() {
            return player;
        }

        public ItemStack getStack() {
            return stack;
        }

        public PillQualityData getQuality() {
            return quality;
        }

        public float getScale() {
            return scale;
        }
    }

    /**
     * Fired right before a Tribulation lightning strike hits a cauldron.
     * Downstream formation / lightning-ward / cultivation mods can reduce or cancel structural wear and AoE damage.
     */
    public static class CauldronTribulationStrikeEvent extends Event implements ICancellableEvent {
        private final ServerLevel level;
        private final BlockPos pos;
        private final AlchemyFurnaceBlockEntity furnace;
        private final int tribulationLevel; // 1 = Minor (91-94), 2 = Medium (95-97), 3 = Grand (98-120)
        private final int strikeNumber;
        private final int totalStrikes;
        private float entityDamage;
        private int structuralWear;

        public CauldronTribulationStrikeEvent(ServerLevel level, BlockPos pos, AlchemyFurnaceBlockEntity furnace,
                                              int tribulationLevel, int strikeNumber, int totalStrikes,
                                              float entityDamage, int structuralWear) {
            this.level = level;
            this.pos = pos;
            this.furnace = furnace;
            this.tribulationLevel = tribulationLevel;
            this.strikeNumber = strikeNumber;
            this.totalStrikes = totalStrikes;
            this.entityDamage = entityDamage;
            this.structuralWear = structuralWear;
        }

        public ServerLevel getLevel() {
            return level;
        }

        public BlockPos getPos() {
            return pos;
        }

        public AlchemyFurnaceBlockEntity getFurnace() {
            return furnace;
        }

        public int getTribulationLevel() {
            return tribulationLevel;
        }

        public int getStrikeNumber() {
            return strikeNumber;
        }

        public int getTotalStrikes() {
            return totalStrikes;
        }

        public float getEntityDamage() {
            return entityDamage;
        }

        public void setEntityDamage(float entityDamage) {
            this.entityDamage = Math.max(0.0f, entityDamage);
        }

        public int getStructuralWear() {
            return structuralWear;
        }

        public void setStructuralWear(int structuralWear) {
            this.structuralWear = Math.max(0, structuralWear);
        }
    }
}
