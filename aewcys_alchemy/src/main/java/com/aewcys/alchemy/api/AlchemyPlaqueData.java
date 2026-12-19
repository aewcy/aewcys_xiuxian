package com.aewcys.alchemy.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.List;

/**
 * Immutable Data Component storing blank vs inscribed recipe details on the 5-tier recipe plaques.
 * Includes optional {@code mainCount} so plaques explicitly separate main vs balancing aux slots.
 */
public record AlchemyPlaqueData(
        boolean recorded,
        int tier,
        String recipeId,
        String resultItemId,
        List<String> ingredientIds,
        boolean ordinaryFlame,
        boolean soulFlame,
        int recordedPurity,
        boolean triggersTribulation,
        int mainCount
) {
    public AlchemyPlaqueData(
            boolean recorded,
            int tier,
            String recipeId,
            String resultItemId,
            List<String> ingredientIds,
            boolean ordinaryFlame,
            boolean soulFlame,
            int recordedPurity,
            boolean triggersTribulation
    ) {
        this(recorded, tier, recipeId, resultItemId, ingredientIds, ordinaryFlame, soulFlame, recordedPurity, triggersTribulation, 0);
    }

    public static final Codec<AlchemyPlaqueData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.fieldOf("recorded").forGetter(AlchemyPlaqueData::recorded),
            Codec.INT.fieldOf("tier").forGetter(AlchemyPlaqueData::tier),
            Codec.STRING.optionalFieldOf("recipe_id", "").forGetter(AlchemyPlaqueData::recipeId),
            Codec.STRING.optionalFieldOf("result_item_id", "").forGetter(AlchemyPlaqueData::resultItemId),
            Codec.STRING.listOf().optionalFieldOf("ingredients", List.of()).forGetter(AlchemyPlaqueData::ingredientIds),
            Codec.BOOL.optionalFieldOf("ordinary_flame", false).forGetter(AlchemyPlaqueData::ordinaryFlame),
            Codec.BOOL.optionalFieldOf("soul_flame", false).forGetter(AlchemyPlaqueData::soulFlame),
            Codec.INT.optionalFieldOf("recorded_purity", 75).forGetter(AlchemyPlaqueData::recordedPurity),
            Codec.BOOL.optionalFieldOf("triggers_tribulation", false).forGetter(AlchemyPlaqueData::triggersTribulation),
            Codec.INT.optionalFieldOf("main_count", 0).forGetter(AlchemyPlaqueData::mainCount)
    ).apply(instance, AlchemyPlaqueData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, AlchemyPlaqueData> STREAM_CODEC = StreamCodec.of(
            AlchemyPlaqueData::toNetwork,
            AlchemyPlaqueData::fromNetwork
    );

    public static AlchemyPlaqueData blank(int tier) {
        return new AlchemyPlaqueData(false, tier, "", "", List.of(), false, false, 0, false, 0);
    }

    private static void toNetwork(RegistryFriendlyByteBuf buf, AlchemyPlaqueData data) {
        ByteBufCodecs.BOOL.encode(buf, data.recorded);
        ByteBufCodecs.VAR_INT.encode(buf, data.tier);
        ByteBufCodecs.STRING_UTF8.encode(buf, data.recipeId);
        ByteBufCodecs.STRING_UTF8.encode(buf, data.resultItemId);
        ByteBufCodecs.VAR_INT.encode(buf, data.ingredientIds.size());
        for (String id : data.ingredientIds) {
            ByteBufCodecs.STRING_UTF8.encode(buf, id);
        }
        ByteBufCodecs.BOOL.encode(buf, data.ordinaryFlame);
        ByteBufCodecs.BOOL.encode(buf, data.soulFlame);
        ByteBufCodecs.VAR_INT.encode(buf, data.recordedPurity);
        ByteBufCodecs.BOOL.encode(buf, data.triggersTribulation);
        ByteBufCodecs.VAR_INT.encode(buf, data.mainCount);
    }

    private static AlchemyPlaqueData fromNetwork(RegistryFriendlyByteBuf buf) {
        boolean recorded = ByteBufCodecs.BOOL.decode(buf);
        int tier = ByteBufCodecs.VAR_INT.decode(buf);
        String recipeId = ByteBufCodecs.STRING_UTF8.decode(buf);
        String resultId = ByteBufCodecs.STRING_UTF8.decode(buf);
        int count = ByteBufCodecs.VAR_INT.decode(buf);
        List<String> ingredients = new java.util.ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ingredients.add(ByteBufCodecs.STRING_UTF8.decode(buf));
        }
        boolean ord = ByteBufCodecs.BOOL.decode(buf);
        boolean soul = ByteBufCodecs.BOOL.decode(buf);
        int purity = ByteBufCodecs.VAR_INT.decode(buf);
        boolean trib = ByteBufCodecs.BOOL.decode(buf);
        int mainCount = ByteBufCodecs.VAR_INT.decode(buf);
        return new AlchemyPlaqueData(recorded, tier, recipeId, resultId, List.copyOf(ingredients), ord, soul, purity, trib, mainCount);
    }
}
