package com.aewcys.alchemy.event;

import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.api.HerbMaturityData;
import com.aewcys.alchemy.api.HerbProperties;
import com.aewcys.alchemy.api.KnownHerbsData;
import com.aewcys.alchemy.network.AewcysAlchemyNetwork;
import com.aewcys.alchemy.registry.AewcysAlchemyDataMaps;
import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Three-channel anti-JEI herb identification:
 * 1) Obtain channel: inventory pickup unlocks base herb stats and Compendium pages 2-4 via advancement sync.
 * 2) Tasting channel: finishing any edible item configured in {@code herb_properties} unlocks base/Century
 *    properties with pure particle & audio sensory cues (zero vanilla potion HUD clutter).
 * 3) Cauldron practice channel: immediate player-driven unlock when inserting items into an ignited
 *    cauldron or when igniting a cauldron that already holds items.
 */
@EventBusSubscriber(modid = AewcysAlchemyMod.MODID)
public final class HerbIdentificationHandler {
    private HerbIdentificationHandler() {
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            syncKnownHerbsFromAdvancements(serverPlayer);
            AewcysAlchemyNetwork.syncKnownHerbs(serverPlayer);
            AewcysAlchemyNetwork.syncPillUsage(serverPlayer);
            syncHerbAdvancements(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            syncKnownHerbsFromAdvancements(serverPlayer);
            AewcysAlchemyNetwork.syncKnownHerbs(serverPlayer);
            AewcysAlchemyNetwork.syncPillUsage(serverPlayer);
            syncHerbAdvancements(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            syncKnownHerbsFromAdvancements(serverPlayer);
            AewcysAlchemyNetwork.syncKnownHerbs(serverPlayer);
            AewcysAlchemyNetwork.syncPillUsage(serverPlayer);
            syncHerbAdvancements(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onAdvancementProgressed(AdvancementEvent.AdvancementProgressEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (event.getProgressType() != AdvancementEvent.AdvancementProgressEvent.ProgressType.GRANT
                || !event.getAdvancementProgress().isDone()) {
            return;
        }
        ResourceLocation advId = event.getAdvancement().id();
        if (!AewcysAlchemyMod.MODID.equals(advId.getNamespace())) {
            return;
        }
        String path = advId.getPath();
        if (!path.startsWith("herbs/") || path.endsWith("_century")) {
            return;
        }
        ResourceLocation itemId = ResourceLocation.fromNamespaceAndPath(
                AewcysAlchemyMod.MODID, path.substring("herbs/".length()));
        var itemOpt = BuiltInRegistries.ITEM.getOptional(itemId);
        if (itemOpt.isEmpty()) {
            return;
        }
        ItemStack sample = new ItemStack(itemOpt.get());
        if (AewcysAlchemyDataMaps.getHerbProperties(sample) == null) {
            return;
        }
        KnownHerbsData current = serverPlayer.getData(AewcysAlchemyRegistries.KNOWN_HERBS.get());
        if (!current.contains(itemId)) {
            serverPlayer.setData(AewcysAlchemyRegistries.KNOWN_HERBS.get(), current.withAdded(itemId));
            AewcysAlchemyNetwork.syncKnownHerbs(serverPlayer);
            serverPlayer.displayClientMessage(
                    Component.translatable("message.aewcys_alchemy.herb_identified_obtained", sample.getHoverName()),
                    true);
            serverPlayer.level().playSound(null, serverPlayer.blockPosition(),
                    SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5f, 1.35f);
        }
    }

    @SubscribeEvent
    public static void onFinishUsingItem(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()) {
            return;
        }
        ItemStack stack = event.getItem();
        if (stack.isEmpty()) {
            return;
        }
        HerbProperties props = AewcysAlchemyDataMaps.getHerbProperties(stack);
        if (props == null) {
            return;
        }
        unlockSingle(player, stack, props, true);
    }

    /**
     * Immediately unlocks a single item for the acting player (Channel B: cauldron insert).
     */
    public static boolean unlockFromCauldron(Player player, ItemStack stack) {
        if (player == null || player.level().isClientSide() || stack == null || stack.isEmpty()) {
            return false;
        }
        HerbProperties props = AewcysAlchemyDataMaps.getHerbProperties(stack);
        if (props == null) {
            return false;
        }
        return unlockSingle(player, stack, props, false);
    }

    /**
     * Immediately unlocks all mapped items in a collection for the acting player (Channel B: ignite or plaque load).
     */
    public static int unlockAllFromCauldron(Player player, Iterable<ItemStack> stacks) {
        if (player == null || player.level().isClientSide() || stacks == null) {
            return 0;
        }
        KnownHerbsData current = player.getData(AewcysAlchemyRegistries.KNOWN_HERBS.get());
        List<ResourceLocation> newlyUnlocked = new ArrayList<>();
        ItemStack firstUnlockedStack = ItemStack.EMPTY;

        for (ItemStack stack : stacks) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            HerbProperties props = AewcysAlchemyDataMaps.getHerbProperties(stack);
            if (props == null) {
                continue;
            }
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (!current.contains(id) && !newlyUnlocked.contains(id)) {
                newlyUnlocked.add(id);
                if (firstUnlockedStack.isEmpty()) {
                    firstUnlockedStack = stack;
                }
            }
            if (HerbMaturityData.getTier(stack) == HerbMaturityData.Tier.CENTURY) {
                ResourceLocation centuryId = KnownHerbsData.centuryKey(id);
                if (!current.contains(centuryId) && !newlyUnlocked.contains(centuryId)) {
                    newlyUnlocked.add(centuryId);
                    if (firstUnlockedStack.isEmpty()) {
                        firstUnlockedStack = stack;
                    }
                }
            }
        }

        if (newlyUnlocked.isEmpty()) {
            return 0;
        }

        KnownHerbsData updated = current.withAllAdded(newlyUnlocked);
        player.setData(AewcysAlchemyRegistries.KNOWN_HERBS.get(), updated);
        boolean unlockedBookEntry = false;
        if (player instanceof ServerPlayer serverPlayer) {
            AewcysAlchemyNetwork.syncKnownHerbs(serverPlayer);
            for (ResourceLocation unlockedId : newlyUnlocked) {
                unlockedBookEntry |= grantHerbCompendiumAdvancement(serverPlayer, unlockedId);
            }
        }

        if (newlyUnlocked.size() == 1) {
            String msgKey = unlockedBookEntry
                    ? "message.aewcys_alchemy.herb_identified_and_recorded"
                    : "message.aewcys_alchemy.herb_identified_cauldron";
            player.displayClientMessage(Component.translatable(msgKey,
                    firstUnlockedStack.getHoverName()), true);
        } else {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.herbs_identified_batch",
                    newlyUnlocked.size()), true);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP,
                SoundSource.PLAYERS, 0.5f, 1.35f);
        return newlyUnlocked.size();
    }

    public static boolean isKnownBy(Player player, ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty()) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return player.getData(AewcysAlchemyRegistries.KNOWN_HERBS.get()).contains(id);
    }

    public static boolean isCenturyKnownBy(Player player, ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty()) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return player.getData(AewcysAlchemyRegistries.KNOWN_HERBS.get()).containsCentury(id);
    }

    private static boolean unlockSingle(Player player, ItemStack stack, HerbProperties props, boolean fromTaste) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        KnownHerbsData current = player.getData(AewcysAlchemyRegistries.KNOWN_HERBS.get());
        boolean isCentury = HerbMaturityData.getTier(stack) == HerbMaturityData.Tier.CENTURY;
        ResourceLocation centuryId = isCentury ? KnownHerbsData.centuryKey(id) : null;

        boolean needBase = !current.contains(id);
        boolean needCentury = isCentury && !current.contains(centuryId);
        if (!needBase && !needCentury) {
            return false;
        }

        List<ResourceLocation> toAdd = new ArrayList<>(2);
        if (needBase) {
            toAdd.add(id);
        }
        if (needCentury) {
            toAdd.add(centuryId);
        }
        KnownHerbsData updated = current.withAllAdded(toAdd);
        player.setData(AewcysAlchemyRegistries.KNOWN_HERBS.get(), updated);
        boolean unlockedBookEntry = false;
        boolean unlockedCenturyEntry = false;
        if (player instanceof ServerPlayer serverPlayer) {
            AewcysAlchemyNetwork.syncKnownHerbs(serverPlayer);
            if (needBase) {
                unlockedBookEntry = grantHerbCompendiumAdvancement(serverPlayer, id);
            }
            if (needCentury) {
                unlockedCenturyEntry = grantHerbCompendiumAdvancement(serverPlayer, centuryId);
            }
        }

        if (fromTaste) {
            applyTasteSensoryFeedback(player, props);
        }
        String key;
        if (needCentury) {
            key = unlockedCenturyEntry
                    ? "message.aewcys_alchemy.herb_century_identified_recorded"
                    : "message.aewcys_alchemy.herb_century_identified";
        } else if (fromTaste) {
            key = unlockedBookEntry
                    ? "message.aewcys_alchemy.herb_identified_taste_recorded"
                    : "message.aewcys_alchemy.herb_identified_taste";
        } else {
            key = unlockedBookEntry
                    ? "message.aewcys_alchemy.herb_identified_and_recorded"
                    : "message.aewcys_alchemy.herb_identified_cauldron";
        }
        player.displayClientMessage(Component.translatable(key, stack.getHoverName()), true);
        player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP,
                SoundSource.PLAYERS, 0.5f, needCentury ? 1.55f : 1.35f);
        return true;
    }

    /**
     * Resolves the hidden advancement ID that unlocks a spirit herb's base or century record in the Patchouli Compendium.
     */
    public static ResourceLocation herbAdvancementId(ResourceLocation id) {
        String path = id.getPath();
        if (path.startsWith("century/")) {
            return ResourceLocation.fromNamespaceAndPath(AewcysAlchemyMod.MODID,
                    "herbs/" + path.substring("century/".length()) + "_century");
        }
        return ResourceLocation.fromNamespaceAndPath(AewcysAlchemyMod.MODID, "herbs/" + path);
    }

    /**
     * Grants the corresponding hidden advancement when an {@code aewcys_alchemy} spirit herb is identified,
     * automatically unlocking its dedicated entry and stats in the Patchouli Compendium.
     */
    public static boolean grantHerbCompendiumAdvancement(ServerPlayer player, ResourceLocation itemId) {
        if (player == null || itemId == null || !AewcysAlchemyMod.MODID.equals(itemId.getNamespace())
                || player.server == null || player.getAdvancements() == null) {
            return false;
        }
        AdvancementHolder adv = player.server.getAdvancements().get(herbAdvancementId(itemId));
        if (adv == null) {
            return false;
        }
        AdvancementProgress progress = player.getAdvancements().getOrStartProgress(adv);
        if (progress.isDone()) {
            return false;
        }
        for (String criterion : progress.getRemainingCriteria()) {
            player.getAdvancements().award(adv, criterion);
        }
        return true;
    }

    /**
     * Reconciles previously earned herb obtain advancements back into {@link KnownHerbsData}
     * so inventory unlocks always keep item tooltips synchronized with the Compendium.
     */
    public static int syncKnownHerbsFromAdvancements(ServerPlayer player) {
        if (player == null || player.server == null || player.getAdvancements() == null) {
            return 0;
        }
        KnownHerbsData current = player.getData(AewcysAlchemyRegistries.KNOWN_HERBS.get());
        List<ResourceLocation> missing = new ArrayList<>();
        for (var holder : AewcysAlchemyRegistries.allSpiritHerbs()) {
            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(holder.get());
            if (!current.contains(itemId)) {
                AdvancementHolder adv = player.server.getAdvancements().get(herbAdvancementId(itemId));
                if (adv != null && player.getAdvancements().getOrStartProgress(adv).isDone()) {
                    missing.add(itemId);
                }
            }
        }
        if (missing.isEmpty()) {
            return 0;
        }
        player.setData(AewcysAlchemyRegistries.KNOWN_HERBS.get(), current.withAllAdded(missing));
        return missing.size();
    }

    /**
     * Reconciles all previously identified herbs in {@link KnownHerbsData} against hidden Compendium advancements.
     */
    public static int syncHerbAdvancements(ServerPlayer player) {
        if (player == null) {
            return 0;
        }
        KnownHerbsData known = player.getData(AewcysAlchemyRegistries.KNOWN_HERBS.get());
        int granted = 0;
        for (ResourceLocation id : known.knownIds()) {
            if (grantHerbCompendiumAdvancement(player, id)) {
                granted++;
            }
        }
        return granted;
    }

    private static void applyTasteSensoryFeedback(Player player, HerbProperties props) {
        if (!(player.level() instanceof ServerLevel sl)) {
            return;
        }
        double x = player.getX();
        double y = player.getY() + 1.1;
        double z = player.getZ();

        if (props.toxic()) {
            sl.sendParticles(ParticleTypes.SMOKE, x, y, z, 10, 0.25, 0.2, 0.25, 0.02);
            sl.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.35f, 1.35f);
            return;
        }
        if (props.thermal() <= -6) {
            sl.sendParticles(ParticleTypes.SNOWFLAKE, x, y, z, 12, 0.3, 0.25, 0.3, 0.02);
            sl.playSound(null, player.blockPosition(), SoundEvents.POWDER_SNOW_STEP, SoundSource.PLAYERS, 0.65f, 1.3f);
        } else if (props.thermal() >= 6) {
            sl.sendParticles(ParticleTypes.FLAME, x, y, z, 10, 0.25, 0.25, 0.25, 0.02);
            sl.playSound(null, player.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.28f, 1.45f);
        } else {
            sl.sendParticles(ParticleTypes.END_ROD, x, y, z, 8, 0.25, 0.25, 0.25, 0.02);
            sl.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.45f, 1.25f);
        }
    }
}
