package com.aewcys.alchemy.api;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Persistent player attachment tracking per-pill dose history and quality multipliers,
 * supporting tiered consumption caps and high-quality pill top-up replacement (洗髓补差).
 */
public record PillUsageData(Map<String, List<Float>> consumedMultipliers) {
    public static final PillUsageData EMPTY = new PillUsageData(Map.of());

    public static final Codec<PillUsageData> CODEC = Codec.unboundedMap(Codec.STRING, Codec.FLOAT.listOf())
            .xmap(PillUsageData::new, PillUsageData::consumedMultipliers);

    public static final StreamCodec<ByteBuf, PillUsageData> STREAM_CODEC = ByteBufCodecs.<ByteBuf, String, List<Float>, Map<String, List<Float>>>map(
                    HashMap::new,
                    ByteBufCodecs.STRING_UTF8,
                    ByteBufCodecs.FLOAT.apply(ByteBufCodecs.list()))
            .map(PillUsageData::new, PillUsageData::consumedMultipliers);

    public PillUsageData {
        Map<String, List<Float>> copy = new LinkedHashMap<>();
        if (consumedMultipliers != null) {
            for (Map.Entry<String, List<Float>> e : consumedMultipliers.entrySet()) {
                if (e.getKey() != null && e.getValue() != null && !e.getValue().isEmpty()) {
                    List<Float> sorted = new ArrayList<>(e.getValue());
                    sorted.sort(Float::compare);
                    copy.put(e.getKey(), Collections.unmodifiableList(sorted));
                }
            }
        }
        consumedMultipliers = Collections.unmodifiableMap(copy);
    }

    public record ConsumeOutcome(
            PillUsageData updated,
            boolean allowed,
            boolean toppedUp,
            float previousMultiplier,
            float effectiveScaleRatio,
            int newCount
    ) {
    }

    public List<Float> slotsFor(ResourceLocation pillId) {
        if (pillId == null) {
            return List.of();
        }
        return consumedMultipliers.getOrDefault(pillId.toString(), List.of());
    }

    public int countFor(ResourceLocation pillId) {
        return slotsFor(pillId).size();
    }

    public float minMultiplierFor(ResourceLocation pillId) {
        List<Float> slots = slotsFor(pillId);
        if (slots.isEmpty()) {
            return 0.0f;
        }
        return slots.get(0);
    }

    public float maxMultiplierFor(ResourceLocation pillId) {
        List<Float> slots = slotsFor(pillId);
        if (slots.isEmpty()) {
            return 0.0f;
        }
        return slots.get(slots.size() - 1);
    }

    /**
     * Resolves the effective Tier 6/7 resonance trait multiplier using the highest consumed
     * multiplier recorded for this pill, so top-up replacement never weakens trait strength.
     */
    public float resolveTraitScale(ResourceLocation pillId, float currentMultiplier) {
        return Math.max(currentMultiplier, maxMultiplierFor(pillId));
    }

    public boolean canConsumeOrTopUp(ResourceLocation pillId, int maxDoses, float incomingMultiplier) {
        if (maxDoses <= 0 || pillId == null) {
            return true;
        }
        List<Float> slots = slotsFor(pillId);
        if (slots.size() < maxDoses) {
            return true;
        }
        float roundedIn = Math.round(incomingMultiplier * 100.0f) / 100.0f;
        return roundedIn > slots.get(0) + 0.005f;
    }

    public ConsumeOutcome recordConsumption(ResourceLocation pillId, int maxDoses, float incomingMultiplier) {
        if (maxDoses <= 0 || pillId == null) {
            return new ConsumeOutcome(this, true, false, 0.0f, 1.0f, 0);
        }
        float roundedIn = Math.round(Math.max(0.10f, incomingMultiplier) * 100.0f) / 100.0f;
        List<Float> nextSlots = new ArrayList<>(slotsFor(pillId));
        if (nextSlots.size() < maxDoses) {
            nextSlots.add(roundedIn);
            nextSlots.sort(Float::compare);
            return new ConsumeOutcome(withSlots(pillId.toString(), nextSlots), true, false, 0.0f, 1.0f, nextSlots.size());
        }
        nextSlots.sort(Float::compare);
        float minOld = nextSlots.get(0);
        if (roundedIn <= minOld + 0.005f) {
            return new ConsumeOutcome(this, false, false, minOld, 0.0f, nextSlots.size());
        }
        nextSlots.set(0, roundedIn);
        nextSlots.sort(Float::compare);
        float deltaRatio = Mth.clamp((roundedIn - minOld) / Math.max(0.01f, roundedIn), 0.10f, 1.0f);
        return new ConsumeOutcome(withSlots(pillId.toString(), nextSlots), true, true, minOld, deltaRatio, nextSlots.size());
    }

    private PillUsageData withSlots(String key, List<Float> slots) {
        Map<String, List<Float>> next = new LinkedHashMap<>(consumedMultipliers);
        next.put(key, slots);
        return new PillUsageData(next);
    }
}
