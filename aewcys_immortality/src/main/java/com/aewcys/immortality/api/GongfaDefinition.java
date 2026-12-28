package com.aewcys.immortality.api;

import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Catalog of concrete cultivation techniques (功法).
 * Currently defines the starter manual 《引气诀》 (Low-Grade, universal Five-Element),
 * with clean fields ready for future Mid/High/Heaven tiers and realm-fit curves.
 */
public record GongfaDefinition(
        String id,
        GongfaBookGrade grade,
        double cultivationMultiplier,
        int element, // -1 = 五行通用, 0..4 = 金/木/水/火/土
        String nameKey,
        String descKey,
        String recommendedRealmKey
) {
    private static final Map<String, GongfaDefinition> REGISTRY = new LinkedHashMap<>();

    public static final String YINQI_JUE_ID = "aewcys_immortality:yinqi_jue";
    public static final GongfaDefinition YINQI_JUE = register(new GongfaDefinition(
            YINQI_JUE_ID,
            GongfaBookGrade.LOW,
            1.0,
            -1,
            "gongfa.aewcys_immortality.yinqi_jue.name",
            "gongfa.aewcys_immortality.yinqi_jue.desc",
            "gongfa.aewcys_immortality.yinqi_jue.stage"
    ));

    private static GongfaDefinition register(GongfaDefinition def) {
        REGISTRY.put(def.id(), def);
        return def;
    }

    public static GongfaDefinition get(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        return REGISTRY.get(id);
    }

    public static Collection<GongfaDefinition> all() {
        return Collections.unmodifiableCollection(REGISTRY.values());
    }

    /**
     * Effective cultivation multiplier at the given realm.
     * Per current design, realm decay above Qi Refining is deferred until Mid/High/Heaven manuals are added.
     */
    public double effectiveMultiplierForRealm(CultivationRealm realm) {
        return Math.max(0.1, cultivationMultiplier);
    }

    public Component displayName() {
        return Component.translatable(nameKey).withStyle(grade.chatColor());
    }

    public String plainName() {
        return Component.translatable(nameKey).getString();
    }

    public Component elementLabel() {
        if (element < 0 || element >= 5) {
            return Component.translatable("gongfa.aewcys_immortality.element.universal")
                    .withStyle(ChatFormatting.AQUA);
        }
        return BodyElement.fromIndex(element).displayName();
    }

    public Item bookCarrierItem() {
        return switch (grade) {
            case LOW -> AewcysImmortalityRegistries.LOW_GRADE_GONGFA_BOOK.get();
            case MID -> AewcysImmortalityRegistries.MID_GRADE_GONGFA_BOOK.get();
            case HIGH -> AewcysImmortalityRegistries.HIGH_GRADE_GONGFA_BOOK.get();
            case HEAVEN -> AewcysImmortalityRegistries.HEAVEN_GRADE_GONGFA_BOOK.get();
        };
    }

    public static ItemStack createBookStack(GongfaDefinition def) {
        return createBookStack(def, 1);
    }

    public static ItemStack createBookStack(GongfaDefinition def, int count) {
        ItemStack stack = new ItemStack(def.bookCarrierItem(), Math.max(1, count));
        stack.set(AewcysImmortalityRegistries.GONGFA_DATA.get(), new GongfaData(def.id()));
        return stack;
    }

    public static GongfaDefinition fromStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        GongfaData data = stack.get(AewcysImmortalityRegistries.GONGFA_DATA.get());
        if (data == null || data.isEmpty()) {
            return null;
        }
        return get(data.gongfaId());
    }
}
