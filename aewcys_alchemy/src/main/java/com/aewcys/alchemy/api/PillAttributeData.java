package com.aewcys.alchemy.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Persistent player attachment storing pill-granted permanent armor and timed attribute buffs
 * (combat attack + spell power burst and movement speed boost) without vanilla potion HUD clutter.
 */
public record PillAttributeData(
        double permanentArmor,
        double combatAttack,
        double combatSpellPower,
        long combatExpireTick,
        double speedBonus,
        long speedExpireTick
) {
    public static final PillAttributeData EMPTY = new PillAttributeData(0.0, 0.0, 0.0, 0L, 0.0, 0L);

    public static final Codec<PillAttributeData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("permanent_armor", 0.0).forGetter(PillAttributeData::permanentArmor),
            Codec.DOUBLE.optionalFieldOf("combat_attack", 0.0).forGetter(PillAttributeData::combatAttack),
            Codec.DOUBLE.optionalFieldOf("combat_spell_power", 0.0).forGetter(PillAttributeData::combatSpellPower),
            Codec.LONG.optionalFieldOf("combat_expire_tick", 0L).forGetter(PillAttributeData::combatExpireTick),
            Codec.DOUBLE.optionalFieldOf("speed_bonus", 0.0).forGetter(PillAttributeData::speedBonus),
            Codec.LONG.optionalFieldOf("speed_expire_tick", 0L).forGetter(PillAttributeData::speedExpireTick)
    ).apply(instance, PillAttributeData::new));

    public PillAttributeData {
        permanentArmor = Math.max(0.0, permanentArmor);
        combatAttack = Math.max(0.0, combatAttack);
        combatSpellPower = Math.max(0.0, combatSpellPower);
        combatExpireTick = Math.max(0L, combatExpireTick);
        speedBonus = Math.max(0.0, speedBonus);
        speedExpireTick = Math.max(0L, speedExpireTick);
    }

    public PillAttributeData addPermanentArmor(double delta) {
        if (delta <= 0.0) {
            return this;
        }
        return new PillAttributeData(
                permanentArmor + delta,
                combatAttack,
                combatSpellPower,
                combatExpireTick,
                speedBonus,
                speedExpireTick
        );
    }

    public PillAttributeData withCombatBuff(double atk, double spellPower, int durationTicks, long nowTick) {
        long targetExpire = nowTick + Math.max(1, durationTicks);
        if (combatExpireTick > nowTick) {
            return new PillAttributeData(
                    permanentArmor,
                    Math.max(combatAttack, atk),
                    Math.max(combatSpellPower, spellPower),
                    Math.max(combatExpireTick, targetExpire),
                    speedBonus,
                    speedExpireTick
            );
        }
        return new PillAttributeData(
                permanentArmor,
                atk,
                spellPower,
                targetExpire,
                speedBonus,
                speedExpireTick
        );
    }

    public PillAttributeData withSpeedBuff(double spd, int durationTicks, long nowTick) {
        long targetExpire = nowTick + Math.max(1, durationTicks);
        if (speedExpireTick > nowTick) {
            return new PillAttributeData(
                    permanentArmor,
                    combatAttack,
                    combatSpellPower,
                    combatExpireTick,
                    Math.max(speedBonus, spd),
                    Math.max(speedExpireTick, targetExpire)
            );
        }
        return new PillAttributeData(
                permanentArmor,
                combatAttack,
                combatSpellPower,
                combatExpireTick,
                spd,
                targetExpire
        );
    }

    public boolean hasExpiredTimedBuffs(long nowTick) {
        boolean combatExpired = combatExpireTick > 0L && nowTick >= combatExpireTick;
        boolean speedExpired = speedExpireTick > 0L && nowTick >= speedExpireTick;
        return combatExpired || speedExpired;
    }

    public PillAttributeData pruneExpired(long nowTick) {
        boolean combatExpired = combatExpireTick > 0L && nowTick >= combatExpireTick;
        boolean speedExpired = speedExpireTick > 0L && nowTick >= speedExpireTick;
        if (!combatExpired && !speedExpired) {
            return this;
        }
        return new PillAttributeData(
                permanentArmor,
                combatExpired ? 0.0 : combatAttack,
                combatExpired ? 0.0 : combatSpellPower,
                combatExpired ? 0L : combatExpireTick,
                speedExpired ? 0.0 : speedBonus,
                speedExpired ? 0L : speedExpireTick
        );
    }
}
