package com.aewcys.alchemy.event;

import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.api.PillAttributeData;
import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Applies, refreshes, and expires pill-driven permanent armor and timed attribute modifiers
 * (physical attack, optional aewcys_immortality:spell_power, and movement speed).
 */
@EventBusSubscriber(modid = AewcysAlchemyMod.MODID)
public final class PillAttributeHandler {
    public static final ResourceLocation MOD_PERMANENT_ARMOR =
            ResourceLocation.fromNamespaceAndPath(AewcysAlchemyMod.MODID, "pill_permanent_armor");
    public static final ResourceLocation MOD_COMBAT_ATTACK =
            ResourceLocation.fromNamespaceAndPath(AewcysAlchemyMod.MODID, "pill_combat_attack");
    public static final ResourceLocation MOD_COMBAT_SPELL_POWER =
            ResourceLocation.fromNamespaceAndPath(AewcysAlchemyMod.MODID, "pill_combat_spell_power");
    public static final ResourceLocation MOD_SPEED_BOOST =
            ResourceLocation.fromNamespaceAndPath(AewcysAlchemyMod.MODID, "pill_speed_boost");

    private static final ResourceLocation IMMORTALITY_SPELL_POWER_ID =
            ResourceLocation.fromNamespaceAndPath("aewcys_immortality", "spell_power");

    private PillAttributeHandler() {
    }

    public static void addPermanentArmor(LivingEntity entity, double delta) {
        if (entity == null || entity.level().isClientSide() || delta <= 0.0) {
            return;
        }
        PillAttributeData current = entity.getData(AewcysAlchemyRegistries.PILL_ATTRIBUTES.get());
        PillAttributeData updated = current.addPermanentArmor(delta);
        entity.setData(AewcysAlchemyRegistries.PILL_ATTRIBUTES.get(), updated);
        syncModifiers(entity, entity.level().getGameTime());
    }

    public static void applyCombatBuff(LivingEntity entity, double attack, double spellPower, int durationTicks) {
        if (entity == null || entity.level().isClientSide() || (attack <= 0.0 && spellPower <= 0.0)) {
            return;
        }
        long now = entity.level().getGameTime();
        PillAttributeData current = entity.getData(AewcysAlchemyRegistries.PILL_ATTRIBUTES.get()).pruneExpired(now);
        PillAttributeData updated = current.withCombatBuff(attack, spellPower, durationTicks, now);
        entity.setData(AewcysAlchemyRegistries.PILL_ATTRIBUTES.get(), updated);
        syncModifiers(entity, now);
    }

    public static void applySpeedBuff(LivingEntity entity, double speedBonus, int durationTicks) {
        if (entity == null || entity.level().isClientSide() || speedBonus <= 0.0) {
            return;
        }
        long now = entity.level().getGameTime();
        PillAttributeData current = entity.getData(AewcysAlchemyRegistries.PILL_ATTRIBUTES.get()).pruneExpired(now);
        PillAttributeData updated = current.withSpeedBuff(speedBonus, durationTicks, now);
        entity.setData(AewcysAlchemyRegistries.PILL_ATTRIBUTES.get(), updated);
        syncModifiers(entity, now);
    }

    public static void resetAll(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) {
            return;
        }
        entity.setData(AewcysAlchemyRegistries.PILL_ATTRIBUTES.get(), PillAttributeData.EMPTY);
        syncModifiers(entity, entity.level().getGameTime());
    }

    public static void syncModifiers(LivingEntity entity, long nowTick) {
        if (entity == null || entity.level().isClientSide()) {
            return;
        }
        PillAttributeData raw = entity.getData(AewcysAlchemyRegistries.PILL_ATTRIBUTES.get());
        PillAttributeData data = raw.pruneExpired(nowTick);
        if (!data.equals(raw)) {
            entity.setData(AewcysAlchemyRegistries.PILL_ATTRIBUTES.get(), data);
        }

        double combatAtk = data.combatExpireTick() > nowTick ? data.combatAttack() : 0.0;
        double combatSpell = data.combatExpireTick() > nowTick ? data.combatSpellPower() : 0.0;
        double speedVal = data.speedExpireTick() > nowTick ? data.speedBonus() : 0.0;

        setModifier(entity, Attributes.ARMOR, MOD_PERMANENT_ARMOR, data.permanentArmor());
        setModifier(entity, Attributes.ATTACK_DAMAGE, MOD_COMBAT_ATTACK, combatAtk);
        setModifier(entity, Attributes.MOVEMENT_SPEED, MOD_SPEED_BOOST, speedVal);

        BuiltInRegistries.ATTRIBUTE.getHolder(IMMORTALITY_SPELL_POWER_ID)
                .ifPresent(holder -> setModifier(entity, holder, MOD_COMBAT_SPELL_POWER, combatSpell));
    }

    private static void setModifier(LivingEntity entity, Holder<Attribute> attribute, ResourceLocation id, double value) {
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        instance.removeModifier(id);
        if (value > 1.0e-5) {
            instance.addPermanentModifier(new AttributeModifier(id, value, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) {
            return;
        }
        PillAttributeData data = player.getData(AewcysAlchemyRegistries.PILL_ATTRIBUTES.get());
        long now = player.level().getGameTime();
        if (data.hasExpiredTimedBuffs(now)) {
            syncModifiers(player, now);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide()) {
            syncModifiers(player, player.level().getGameTime());
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide()) {
            syncModifiers(player, player.level().getGameTime());
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide()) {
            syncModifiers(player, player.level().getGameTime());
        }
    }
}
