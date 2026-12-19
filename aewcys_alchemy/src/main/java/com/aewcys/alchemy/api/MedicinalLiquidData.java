package com.aewcys.alchemy.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;

/**
 * Immutable Data Component storing scooped molten main-ingredient liquid inside a Medicinal Liquid Bottle.
 */
public record MedicinalLiquidData(
        boolean turbid,
        List<String> mainIngredientIds,
        int batchCount,
        int auraColor,
        int recipeTier
) {
    public static final int TURBID_COLOR = 0x6B6F73;
    public static final MedicinalLiquidData EMPTY = new MedicinalLiquidData(true, List.of(), 0, TURBID_COLOR, 0);

    public static final Codec<MedicinalLiquidData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("turbid", true).forGetter(MedicinalLiquidData::turbid),
            Codec.STRING.listOf().optionalFieldOf("main_ingredients", List.of()).forGetter(MedicinalLiquidData::mainIngredientIds),
            Codec.INT.optionalFieldOf("batch_count", 1).forGetter(MedicinalLiquidData::batchCount),
            Codec.INT.optionalFieldOf("aura_color", TURBID_COLOR).forGetter(MedicinalLiquidData::auraColor),
            Codec.INT.optionalFieldOf("recipe_tier", 0).forGetter(MedicinalLiquidData::recipeTier)
    ).apply(instance, MedicinalLiquidData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, MedicinalLiquidData> STREAM_CODEC = StreamCodec.of(
            MedicinalLiquidData::toNetwork,
            MedicinalLiquidData::fromNetwork
    );

    public MedicinalLiquidData {
        mainIngredientIds = List.copyOf(mainIngredientIds);
        batchCount = Math.max(0, batchCount);
        recipeTier = Math.max(0, recipeTier);
    }

    public boolean isValid() {
        return !mainIngredientIds.isEmpty() && batchCount > 0;
    }

    private static void toNetwork(RegistryFriendlyByteBuf buf, MedicinalLiquidData data) {
        ByteBufCodecs.BOOL.encode(buf, data.turbid);
        ByteBufCodecs.VAR_INT.encode(buf, data.mainIngredientIds.size());
        for (String id : data.mainIngredientIds) {
            ByteBufCodecs.STRING_UTF8.encode(buf, id);
        }
        ByteBufCodecs.VAR_INT.encode(buf, data.batchCount);
        ByteBufCodecs.VAR_INT.encode(buf, data.auraColor);
        ByteBufCodecs.VAR_INT.encode(buf, data.recipeTier);
    }

    private static MedicinalLiquidData fromNetwork(RegistryFriendlyByteBuf buf) {
        boolean turbid = ByteBufCodecs.BOOL.decode(buf);
        int count = ByteBufCodecs.VAR_INT.decode(buf);
        List<String> ids = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ids.add(ByteBufCodecs.STRING_UTF8.decode(buf));
        }
        int batch = ByteBufCodecs.VAR_INT.decode(buf);
        int color = ByteBufCodecs.VAR_INT.decode(buf);
        int tier = ByteBufCodecs.VAR_INT.decode(buf);
        return new MedicinalLiquidData(turbid, ids, batch, color, tier);
    }
}
