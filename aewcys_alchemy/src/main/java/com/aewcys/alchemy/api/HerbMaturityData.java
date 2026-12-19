package com.aewcys.alchemy.api;

import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/**
 * Three-tier discrete herb maturity stored as a NeoForge DataComponent.
 * Mature (1.0x) is the default state (no component required so plain ItemStacks stack cleanly).
 */
public record HerbMaturityData(Tier tier) {
    public enum Tier implements StringRepresentable {
        DAMAGED("damaged", 0.6f, 0.0f, "tooltip.aewcys_alchemy.maturity.damaged"),
        MATURE("mature", 1.0f, 0.5f, "tooltip.aewcys_alchemy.maturity.mature"),
        CENTURY("century", 1.5f, 1.0f, "tooltip.aewcys_alchemy.maturity.century");

        private final String serializedName;
        private final float multiplier;
        private final float modelPredicate;
        private final String translationKey;

        Tier(String serializedName, float multiplier, float modelPredicate, String translationKey) {
            this.serializedName = serializedName;
            this.multiplier = multiplier;
            this.modelPredicate = modelPredicate;
            this.translationKey = translationKey;
        }

        @Override
        public String getSerializedName() {
            return serializedName;
        }

        public float multiplier() {
            return multiplier;
        }

        public float modelPredicate() {
            return modelPredicate;
        }

        public String translationKey() {
            return translationKey;
        }

        public static Tier byOrdinal(int idx) {
            Tier[] vals = values();
            if (idx < 0 || idx >= vals.length) {
                return MATURE;
            }
            return vals[idx];
        }
    }

    public static final HerbMaturityData DAMAGED_DATA = new HerbMaturityData(Tier.DAMAGED);
    public static final HerbMaturityData MATURE_DATA = new HerbMaturityData(Tier.MATURE);
    public static final HerbMaturityData CENTURY_DATA = new HerbMaturityData(Tier.CENTURY);

    public static final Codec<HerbMaturityData> CODEC = StringRepresentable.fromEnum(Tier::values)
            .xmap(HerbMaturityData::new, HerbMaturityData::tier);

    public static final StreamCodec<ByteBuf, HerbMaturityData> STREAM_CODEC = ByteBufCodecs.VAR_INT
            .map(i -> new HerbMaturityData(Tier.byOrdinal(i)), d -> d.tier().ordinal());

    public static Tier getTier(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return Tier.MATURE;
        }
        HerbMaturityData data = stack.get(AewcysAlchemyRegistries.HERB_MATURITY.get());
        return data != null ? data.tier() : Tier.MATURE;
    }

    public static float getMultiplier(ItemStack stack) {
        return getTier(stack).multiplier();
    }

    public static ItemStack apply(ItemStack stack, Tier tier) {
        if (tier == null || tier == Tier.MATURE) {
            stack.remove(AewcysAlchemyRegistries.HERB_MATURITY.get());
        } else if (tier == Tier.DAMAGED) {
            stack.set(AewcysAlchemyRegistries.HERB_MATURITY.get(), DAMAGED_DATA);
        } else {
            stack.set(AewcysAlchemyRegistries.HERB_MATURITY.get(), CENTURY_DATA);
        }
        return stack;
    }

    public static ItemStack createStack(ItemLike item, Tier tier, int count) {
        return apply(new ItemStack(item, count), tier);
    }
}
