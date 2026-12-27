package com.aewcys.immortality.api;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

import java.util.List;

/**
 * Public NeoForge event bus hooks emitted by aewcys_immortality for cross-mod integration
 * (such as aewcys_alchemy clearing PillUsageData on reincarnation or reacting to breakthroughs).
 */
public final class CultivationEvents {
    private CultivationEvents() {
    }

    /**
     * Fired right before a major realm breakthrough is finalized.
     * Listeners can adjust successBonus or cancel the attempt.
     */
    public static class BreakthroughPreEvent extends Event implements ICancellableEvent {
        private final ServerPlayer player;
        private final CultivationRealm fromRealm;
        private final CultivationRealm toRealm;
        private float successChance;

        public BreakthroughPreEvent(ServerPlayer player, CultivationRealm fromRealm,
                                    CultivationRealm toRealm, float successChance) {
            this.player = player;
            this.fromRealm = fromRealm;
            this.toRealm = toRealm;
            this.successChance = successChance;
        }

        public ServerPlayer getPlayer() {
            return player;
        }

        public CultivationRealm getFromRealm() {
            return fromRealm;
        }

        public CultivationRealm getToRealm() {
            return toRealm;
        }

        public float getSuccessChance() {
            return successChance;
        }

        public void setSuccessChance(float successChance) {
            if (Float.isFinite(successChance)) {
                this.successChance = Math.max(0.0f, Math.min(1.0f, successChance));
            }
        }
    }

    /**
     * Fired after a successful major realm breakthrough.
     */
    public static class BreakthroughPostEvent extends Event {
        private final ServerPlayer player;
        private final CultivationRealm oldRealm;
        private final CultivationRealm newRealm;
        private final FoundationGrade foundationGrade;
        private final int goldenCoreGrade;

        public BreakthroughPostEvent(ServerPlayer player, CultivationRealm oldRealm, CultivationRealm newRealm,
                                     FoundationGrade foundationGrade, int goldenCoreGrade) {
            this.player = player;
            this.oldRealm = oldRealm;
            this.toNewRealmCheck(newRealm);
            this.newRealm = newRealm;
            this.foundationGrade = foundationGrade;
            this.goldenCoreGrade = goldenCoreGrade;
        }

        private void toNewRealmCheck(CultivationRealm newRealm) {
            if (newRealm == null) {
                throw new IllegalArgumentException("newRealm must not be null");
            }
        }

        public ServerPlayer getPlayer() {
            return player;
        }

        public CultivationRealm getOldRealm() {
            return oldRealm;
        }

        public CultivationRealm getNewRealm() {
            return newRealm;
        }

        public FoundationGrade getFoundationGrade() {
            return foundationGrade;
        }

        public int getGoldenCoreGrade() {
            return goldenCoreGrade;
        }
    }

    /**
     * Fired when a Spirit Testing Orb reveals a player's Spirit Roots.
     */
    public static class SpiritRootTestedEvent extends Event {
        private final ServerPlayer player;
        private final List<Integer> spiritRoots;
        private final int aptitude;

        public SpiritRootTestedEvent(ServerPlayer player, List<Integer> spiritRoots, int aptitude) {
            this.player = player;
            this.spiritRoots = spiritRoots;
            this.aptitude = aptitude;
        }

        public ServerPlayer getPlayer() {
            return player;
        }

        public List<Integer> getSpiritRoots() {
            return spiritRoots;
        }

        public int getAptitude() {
            return aptitude;
        }
    }

    /**
     * Fired when a player's lifespan expires (or debug reincarnation is triggered) and their body resets.
     * External mods such as aewcys_alchemy should listen to reset per-lifetime pill tolerance data.
     */
    public static class ReincarnationEvent extends Event {
        private final ServerPlayer player;
        private final int previousReincarnationCount;
        private final CultivationRealm previousRealm;
        private final int newMaxLifespanYears;

        public ReincarnationEvent(ServerPlayer player, int previousReincarnationCount,
                                  CultivationRealm previousRealm, int newMaxLifespanYears) {
            this.player = player;
            this.previousReincarnationCount = previousReincarnationCount;
            this.previousRealm = previousRealm;
            this.newMaxLifespanYears = newMaxLifespanYears;
        }

        public ServerPlayer getPlayer() {
            return player;
        }

        public int getPreviousReincarnationCount() {
            return previousReincarnationCount;
        }

        public CultivationRealm getPreviousRealm() {
            return previousRealm;
        }

        public int getNewMaxLifespanYears() {
            return newMaxLifespanYears;
        }
    }

    /**
     * Fired right before a spell/technique consumes spirit energy through CultivationAPI.tryCastSpell.
     * Technique, array, or artifact mods can adjust spiritCost / powerMultiplier or cancel casting.
     */
    public static class SpellCastPreEvent extends Event implements ICancellableEvent {
        private final ServerPlayer player;
        private final ResourceLocation spellId;
        private final int elementIndex;
        private double spiritCost;
        private float powerMultiplier;

        public SpellCastPreEvent(ServerPlayer player, ResourceLocation spellId, int elementIndex,
                                 double spiritCost, float powerMultiplier) {
            this.player = player;
            this.spellId = spellId;
            this.elementIndex = elementIndex;
            this.spiritCost = Math.max(0.0, spiritCost);
            this.powerMultiplier = Math.max(0.0f, powerMultiplier);
        }

        public ServerPlayer getPlayer() {
            return player;
        }

        public ResourceLocation getSpellId() {
            return spellId;
        }

        public int getElementIndex() {
            return elementIndex;
        }

        public double getSpiritCost() {
            return spiritCost;
        }

        public void setSpiritCost(double spiritCost) {
            this.spiritCost = Math.max(0.0, spiritCost);
        }

        public float getPowerMultiplier() {
            return powerMultiplier;
        }

        public void setPowerMultiplier(float powerMultiplier) {
            this.powerMultiplier = Math.max(0.0f, powerMultiplier);
        }
    }

    /**
     * Fired after a spell/technique successfully passes validation and consumes spirit energy.
     */
    public static class SpellCastPostEvent extends Event {
        private final ServerPlayer player;
        private final ResourceLocation spellId;
        private final int elementIndex;
        private final double spiritCostPaid;
        private final double effectivePower;

        public SpellCastPostEvent(ServerPlayer player, ResourceLocation spellId, int elementIndex,
                                  double spiritCostPaid, double effectivePower) {
            this.player = player;
            this.spellId = spellId;
            this.elementIndex = elementIndex;
            this.spiritCostPaid = spiritCostPaid;
            this.effectivePower = effectivePower;
        }

        public ServerPlayer getPlayer() {
            return player;
        }

        public ResourceLocation getSpellId() {
            return spellId;
        }

        public int getElementIndex() {
            return elementIndex;
        }

        public double getSpiritCostPaid() {
            return spiritCostPaid;
        }

        public double getEffectivePower() {
            return effectivePower;
        }
    }

    /**
     * Fired when an item in one of the 4 Cultivation Loadout slots changes (0=Sword, 1=Defense, 2=Auxiliary, 3=Technique).
     */
    public static class LoadoutChangedEvent extends Event {
        private final ServerPlayer player;
        private final int slotIndex;
        private final ItemStack oldStack;
        private final ItemStack newStack;

        public LoadoutChangedEvent(ServerPlayer player, int slotIndex, ItemStack oldStack, ItemStack newStack) {
            this.player = player;
            this.slotIndex = slotIndex;
            this.oldStack = oldStack;
            this.newStack = newStack;
        }

        public ServerPlayer getPlayer() {
            return player;
        }

        public int getSlotIndex() {
            return slotIndex;
        }

        public ItemStack getOldStack() {
            return oldStack;
        }

        public ItemStack getNewStack() {
            return newStack;
        }
    }

    /**
     * Fired when a cultivator's Mindset shifts significantly due to pills, techniques, or breakthroughs.
     */
    public static class MindsetChangedEvent extends Event {
        private final ServerPlayer player;
        private final float oldMindset;
        private final float newMindset;

        public MindsetChangedEvent(ServerPlayer player, float oldMindset, float newMindset) {
            this.player = player;
            this.oldMindset = oldMindset;
            this.newMindset = newMindset;
        }

        public ServerPlayer getPlayer() {
            return player;
        }

        public float getOldMindset() {
            return oldMindset;
        }

        public float getNewMindset() {
            return newMindset;
        }
    }

    /**
     * Fired when a Tier 6+ Heaven / Immortal Dao trait is awakened via CultivationAPI.grantHeavenImmortalTrait.
     */
    public static class PillTraitTriggeredEvent extends Event {
        private final ServerPlayer player;
        private final int pillTier;
        private final float efficacyScale;
        private final boolean nirvanaShieldGranted;

        public PillTraitTriggeredEvent(ServerPlayer player, int pillTier, float efficacyScale, boolean nirvanaShieldGranted) {
            this.player = player;
            this.pillTier = pillTier;
            this.efficacyScale = efficacyScale;
            this.nirvanaShieldGranted = nirvanaShieldGranted;
        }

        public ServerPlayer getPlayer() {
            return player;
        }

        public int getPillTier() {
            return pillTier;
        }

        public float getEfficacyScale() {
            return efficacyScale;
        }

        public boolean isNirvanaShieldGranted() {
            return nirvanaShieldGranted;
        }
    }
}
