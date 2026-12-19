package com.aewcys.alchemy.registry;

import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.api.HerbProperties;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Registers NeoForge DataMapTypes for aewcys_alchemy (synced to clients for tooltips & cauldron rendering).
 */
@EventBusSubscriber(modid = AewcysAlchemyMod.MODID)
public final class AewcysAlchemyDataMaps {
    public static final DataMapType<Item, HerbProperties> HERB_PROPERTIES = DataMapType.builder(
            ResourceLocation.fromNamespaceAndPath(AewcysAlchemyMod.MODID, "herb_properties"),
            Registries.ITEM,
            HerbProperties.CODEC
    ).synced(HerbProperties.CODEC, false).build();

    private AewcysAlchemyDataMaps() {
    }

    @SubscribeEvent
    public static void registerDataMaps(RegisterDataMapTypesEvent event) {
        event.register(HERB_PROPERTIES);
    }

    @Nullable
    @SuppressWarnings("deprecation")
    public static HerbProperties getHerbProperties(@Nullable Item item) {
        if (item == null) {
            return null;
        }
        return item.builtInRegistryHolder().getData(HERB_PROPERTIES);
    }

    @Nullable
    public static HerbProperties getHerbProperties(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        return getHerbProperties(stack.getItem());
    }
}
