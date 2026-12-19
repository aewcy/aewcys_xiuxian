package com.aewcys.alchemy.compat;

import com.aewcys.alchemy.AewcysAlchemyMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import vazkii.patchouli.api.PatchouliAPI;

/**
 * Soft-dependency bridge for Patchouli.
 * Never loads Patchouli API classes unless the {@code patchouli} mod is actually present.
 */
public final class PatchouliCompat {
    public static final String PATCHOULI_MODID = "patchouli";
    public static final ResourceLocation COMPENDIUM_BOOK_ID =
            ResourceLocation.fromNamespaceAndPath(AewcysAlchemyMod.MODID, "alchemy_compendium");

    private PatchouliCompat() {
    }

    public static boolean isLoaded() {
        return ModList.get().isLoaded(PATCHOULI_MODID);
    }

    public static ItemStack createCompendiumStack() {
        if (!isLoaded()) {
            return ItemStack.EMPTY;
        }
        return LoadedBridge.createBookStack(COMPENDIUM_BOOK_ID);
    }

    /**
     * Separate nested class so JVM only resolves {@link PatchouliAPI} when {@link #isLoaded()} is true.
     */
    private static final class LoadedBridge {
        private static ItemStack createBookStack(ResourceLocation bookId) {
            return PatchouliAPI.get().getBookStack(bookId);
        }
    }
}
