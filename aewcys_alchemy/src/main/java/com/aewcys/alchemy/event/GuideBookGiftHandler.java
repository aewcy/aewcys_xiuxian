package com.aewcys.alchemy.event;

import com.aewcys.alchemy.AewcysAlchemyConfig;
import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.compat.PatchouliCompat;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Grants the Patchouli guidebook ("Compendium of Immortal Alchemy") once on a player's first join
 * when Patchouli is installed and the config option is enabled.
 */
@EventBusSubscriber(modid = AewcysAlchemyMod.MODID)
public final class GuideBookGiftHandler {
    public static final String GIFT_FLAG_KEY = "aewcys_alchemy_received_compendium";

    private GuideBookGiftHandler() {
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        tryGrantGuideBookOnce(event.getEntity());
    }

    public static boolean tryGrantGuideBookOnce(Player player) {
        if (player == null || player.level().isClientSide()) {
            return false;
        }
        if (!AewcysAlchemyConfig.GIVE_GUIDE_BOOK_ON_FIRST_JOIN.get() || !PatchouliCompat.isLoaded()) {
            return false;
        }

        CompoundTag root = player.getPersistentData();
        CompoundTag persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        if (persisted.getBoolean(GIFT_FLAG_KEY)) {
            return false;
        }

        ItemStack book = PatchouliCompat.createCompendiumStack();
        if (book.isEmpty()) {
            return false;
        }

        persisted.putBoolean(GIFT_FLAG_KEY, true);
        root.put(Player.PERSISTED_NBT_TAG, persisted);
        if (!player.addItem(book)) {
            player.drop(book, false);
        }
        return true;
    }
}
