package com.aewcys.alchemy.event;

import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.api.HerbMaturityData;
import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.BasicItemListing;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;
import net.neoforged.neoforge.event.village.WandererTradesEvent;

import java.util.List;
import java.util.function.Supplier;

/**
 * Provides Wandering Trader and Master Cleric offers for blank Tier 4/5 recipe plaque carriers,
 * plus an 18% fallback offer on Wandering Trader spawns for 1 random Tier 1-3 spirit herb seedling.
 */
@EventBusSubscriber(modid = AewcysAlchemyMod.MODID)
public final class ExplorationAndTradeHandler {
    private static final String TAG_HERB_TRADE_ROLLED = "aewcys_alchemy:herb_trade_rolled";

    private static final List<Supplier<? extends Item>> TRADER_TIER1_HERBS = List.of(
            AewcysAlchemyRegistries.DEWDROP_HERB,
            AewcysAlchemyRegistries.CRIMSON_BEARD_HERB,
            AewcysAlchemyRegistries.QINGLING_SPROUT,
            AewcysAlchemyRegistries.IRONBONE_VINE,
            AewcysAlchemyRegistries.GALE_GRASS,
            AewcysAlchemyRegistries.NECTAR_MOSS
    );
    private static final List<Supplier<? extends Item>> TRADER_TIER2_HERBS = List.of(
            AewcysAlchemyRegistries.CLEARHEART_BAMBOO_SHOOT,
            AewcysAlchemyRegistries.TINDER_BLOSSOM,
            AewcysAlchemyRegistries.YELLOWBUD_GINSENG,
            AewcysAlchemyRegistries.FROSTJADE_ORCHID,
            AewcysAlchemyRegistries.STONEMARROW_MUSHROOM,
            AewcysAlchemyRegistries.SUNBURST_FLOWER
    );
    private static final List<Supplier<? extends Item>> TRADER_TIER3_HERBS = List.of(
            AewcysAlchemyRegistries.XUAN_TIDE_LOTUS,
            AewcysAlchemyRegistries.PURPLE_SUN_GINSENG,
            AewcysAlchemyRegistries.DARKSCALE_FERN,
            AewcysAlchemyRegistries.DRAGONBEARD_BLOODVINE,
            AewcysAlchemyRegistries.AZURE_PLUME_GRASS,
            AewcysAlchemyRegistries.ICEHEART_SNOW_LOTUS
    );

    private ExplorationAndTradeHandler() {
    }

    @SubscribeEvent
    public static void onWandererJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof WanderingTrader trader)) {
            return;
        }
        CompoundTag persistent = trader.getPersistentData();
        if (persistent.getBoolean(TAG_HERB_TRADE_ROLLED)) {
            return;
        }
        persistent.putBoolean(TAG_HERB_TRADE_ROLLED, true);
        MerchantOffer offer = rollBonusHerbOffer(trader.getRandom());
        if (offer != null) {
            trader.getOffers().add(offer);
        }
    }

    /**
     * Rolls the 18% (10% T1 / 6% T2 / 2% T3) fallback spirit herb offer (strictly 1 seedling, never T4-T7).
     */
    public static MerchantOffer rollBonusHerbOffer(RandomSource random) {
        float roll = random.nextFloat();
        List<Supplier<? extends Item>> pool;
        int emeraldCost;
        if (roll < 0.10f) {
            pool = TRADER_TIER1_HERBS;
            emeraldCost = 4;
        } else if (roll < 0.16f) {
            pool = TRADER_TIER2_HERBS;
            emeraldCost = 8;
        } else if (roll < 0.18f) {
            pool = TRADER_TIER3_HERBS;
            emeraldCost = 14;
        } else {
            return null;
        }
        Item chosen = pool.get(random.nextInt(pool.size())).get();
        ItemStack stack = HerbMaturityData.createStack(chosen, HerbMaturityData.Tier.MATURE, 1);
        return new MerchantOffer(new ItemCost(Items.EMERALD, emeraldCost), stack, 1, 8, 0.05f);
    }

    @SubscribeEvent
    public static void onWandererTrades(WandererTradesEvent event) {
        event.getRareTrades().add(new BasicItemListing(
                new ItemStack(Items.EMERALD, 20),
                new ItemStack(AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER4.get()),
                3, 15, 0.1f
        ));
        event.getRareTrades().add(new BasicItemListing(
                new ItemStack(Items.EMERALD, 38),
                new ItemStack(Items.AMETHYST_SHARD, 4),
                new ItemStack(AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER5.get()),
                2, 25, 0.15f
        ));
    }

    @SubscribeEvent
    public static void onVillagerTrades(VillagerTradesEvent event) {
        if (event.getType() == VillagerProfession.CLERIC) {
            event.getTrades().get(4).add(new BasicItemListing(
                    new ItemStack(Items.EMERALD, 22),
                    new ItemStack(Items.LAPIS_LAZULI, 4),
                    new ItemStack(AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER4.get()),
                    4, 20, 0.1f
            ));
            event.getTrades().get(5).add(new BasicItemListing(
                    new ItemStack(Items.EMERALD, 40),
                    new ItemStack(Items.GOLD_INGOT, 4),
                    new ItemStack(AewcysAlchemyRegistries.RECIPE_PLAQUE_TIER5.get()),
                    2, 30, 0.15f
            ));
        }
    }
}
