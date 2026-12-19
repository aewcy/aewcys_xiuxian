package com.aewcys.immortality.event;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.CultivationAPI;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.api.StartMode;
import com.aewcys.immortality.client.ClientHooks;
import com.aewcys.immortality.entity.PutuanSeatEntity;
import com.aewcys.immortality.logic.CultivationLogic;
import com.aewcys.immortality.logic.FlightHandler;
import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Registers player attributes, world-time aging ticks, realm perks, combat XP, and commands.
 */
public final class CultivationEventHandler {
    private CultivationEventHandler() {
    }

    @EventBusSubscriber(modid = AewcysImmortalityMod.MODID)
    public static final class ModBusEvents {
        private ModBusEvents() {
        }

        @SubscribeEvent
        public static void onEntityAttributeModification(EntityAttributeModificationEvent event) {
            event.add(EntityType.PLAYER, AewcysImmortalityRegistries.MAX_SPIRIT_ENERGY);
            event.add(EntityType.PLAYER, AewcysImmortalityRegistries.SPIRIT_REGEN);
            event.add(EntityType.PLAYER, AewcysImmortalityRegistries.CULTIVATION_SPEED);
            event.add(EntityType.PLAYER, AewcysImmortalityRegistries.SPIRITUAL_SENSE_RANGE);
            event.add(EntityType.PLAYER, AewcysImmortalityRegistries.TOXICITY_RESISTANCE);
            event.add(EntityType.PLAYER, AewcysImmortalityRegistries.TRIBULATION_MITIGATION);
            event.add(EntityType.PLAYER, AewcysImmortalityRegistries.SPELL_POWER);
            event.add(EntityType.PLAYER, AewcysImmortalityRegistries.INSIGHT);
        }
    }

    @EventBusSubscriber(modid = AewcysImmortalityMod.MODID)
    public static final class GameBusEvents {
        private GameBusEvents() {
        }

        @SubscribeEvent
        public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) {
                CultivationLogic.ensureInitializedOnJoin(player);
                com.aewcys.immortality.network.AewcysImmortalityNetwork.syncLoadout(player);
                PlayerCultivationData data = CultivationLogic.getData(player);
                if (data.startMode() == StartMode.UNDECIDED) {
                    player.sendSystemMessage(Component.translatable("message.aewcys_immortality.prompt_select_start")
                            .withStyle(ChatFormatting.GOLD));
                }
            } else if (event.getEntity().level().isClientSide()) {
                // Client opens start-mode selector automatically once synced if still UNDECIDED
                ClientHooks.scheduleStartPromptCheck();
            }
        }

        @SubscribeEvent
        public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) {
                FlightHandler.onPlayerDimensionOrRespawn(player);
                CultivationLogic.recalculateAttributes(player, CultivationLogic.getData(player));
                com.aewcys.immortality.network.AewcysImmortalityNetwork.syncCultivationData(player);
                com.aewcys.immortality.network.AewcysImmortalityNetwork.syncLoadout(player);
            }
        }

        @SubscribeEvent
        public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) {
                FlightHandler.onPlayerDimensionOrRespawn(player);
                com.aewcys.immortality.network.AewcysImmortalityNetwork.syncCultivationData(player);
                com.aewcys.immortality.network.AewcysImmortalityNetwork.syncLoadout(player);
            }
        }

        @SubscribeEvent
        public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) {
                FlightHandler.onPlayerLoggedOut(player);
            }
        }

        @SubscribeEvent
        public static void onEntityMount(EntityMountEvent event) {
            if (event.isDismounting()
                    && event.getEntityBeingMounted() instanceof PutuanSeatEntity
                    && event.getEntityMounting() instanceof ServerPlayer player) {
                CultivationLogic.stopMeditating(player, true);
            }
        }

        @SubscribeEvent
        public static void onPlayerTick(PlayerTickEvent.Post event) {
            if (event.getEntity() instanceof ServerPlayer player) {
                CultivationLogic.tickPlayer(player);
                FlightHandler.tickServer(player);
                // Foundation+ light-body fall damage cushion
                PlayerCultivationData data = CultivationLogic.getData(player);
                if (data.realm().level() >= 2 && data.lightBodyEnabled() && player.fallDistance > 3.0f && data.spiritEnergy() >= 2.0) {
                    player.fallDistance *= 0.85f;
                }
            }
        }

        @SubscribeEvent
        public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
            float mult = CultivationAPI.getEffectiveMiningSpeedMultiplier(event.getEntity());
            if (Math.abs(mult - 1.0f) > 0.001f) {
                event.setNewSpeed(event.getNewSpeed() * mult);
            }
        }

        @SubscribeEvent
        public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
            // Apply cultivator offensive combat scaling (Attack Power Tuning 1%-100%)
            if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
                double atkMult = CultivationAPI.getEffectiveAttackMultiplier(attacker);
                if (atkMult > 1.001) {
                    event.setAmount((float) (event.getAmount() * atkMult));
                }
            }
            if (!(event.getEntity() instanceof ServerPlayer player)) {
                return;
            }
            PlayerCultivationData data = CultivationLogic.getData(player);
            // Personal Tribulation Mitigation (realm/physique/pills) protects ONLY this cultivator against lightning strikes
            if (event.getSource().is(DamageTypeTags.IS_LIGHTNING) && event.getAmount() > 0.0f) {
                double tribMit = Mth.clamp(
                        player.getAttributeValue(AewcysImmortalityRegistries.TRIBULATION_MITIGATION), 0.0, 0.85);
                if (tribMit > 0.005) {
                    event.setAmount((float) (event.getAmount() * (1.0 - tribMit)));
                }
            }
            // Active Tier 6/7 Heaven-Immortal Dao Resonance reduces incoming damage gently (12%)
            if (data.lifecycle().immortalTraitExpireTick() > player.level().getGameTime() && event.getAmount() > 1.0f) {
                event.setAmount(Math.max(0.5f, event.getAmount() * 0.88f));
            }
            // Golden Core+ automatic Qi Shield absorbs up to 35% of incoming damage using spirit energy
            if (data.realm().level() >= 3 && data.qiShieldEnabled() && data.spiritEnergy() >= 10.0 && event.getAmount() > 1.0f) {
                float absorb = Math.min(event.getAmount() * 0.35f, (float) (data.spiritEnergy() * 0.1));
                if (absorb >= 0.5f && CultivationAPI.consumeSpiritEnergy(player, absorb * 6.0)) {
                    event.setAmount(Math.max(0.5f, event.getAmount() - absorb));
                }
            }
        }

        @SubscribeEvent
        public static void onLivingDeath(LivingDeathEvent event) {
            // 1) Immortal-tier Nirvana Shield prevents death once
            if (event.getEntity() instanceof ServerPlayer victim) {
                PlayerCultivationData data = CultivationLogic.getData(victim);
                long now = victim.level().getGameTime();
                var lc = data.lifecycle();
                if (lc.hasNirvanaShield() && (lc.lastNirvanaTriggerTick() < 0 || now - lc.lastNirvanaTriggerTick() > 2400L)) {
                    event.setCanceled(true);
                    victim.setHealth(Math.max(6.0f, victim.getMaxHealth() * 0.5f));
                    CultivationLogic.saveAndSync(victim, data.withLifecycle(new PlayerCultivationData.LifecycleState(
                            lc.ageTicks(), lc.lastWorldTime(), lc.maxLifespanYears(),
                            lc.breakthroughBoostTier(), lc.breakthroughBoostStrength(),
                            false, lc.immortalTraitExpireTick(), now
                    )));
                    if (victim.level() instanceof ServerLevel sl) {
                        sl.sendParticles(ParticleTypes.FLAME, victim.getX(), victim.getY() + 1.0, victim.getZ(), 40, 0.6, 0.8, 0.6, 0.08);
                    }
                    victim.level().playSound(null, victim.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.8f, 1.0f);
                    victim.sendSystemMessage(Component.translatable("message.aewcys_immortality.nirvana_triggered")
                            .withStyle(ChatFormatting.GOLD));
                    return;
                }
            }

            // 2) Combat cultivation XP from slaying hostile mobs
            if (event.getEntity() instanceof Enemy && event.getSource().getEntity() instanceof ServerPlayer killer) {
                PlayerCultivationData kData = CultivationLogic.getData(killer);
                if (kData.canCultivate()) {
                    double gain = Math.min(25.0, Math.max(2.0, event.getEntity().getMaxHealth() * 0.25));
                    CultivationAPI.addCultivationXp(killer, gain, false);
                }
            }
        }

        @SubscribeEvent
        public static void onRegisterCommands(RegisterCommandsEvent event) {
            ImmortalityCommands.register(event.getDispatcher());
        }
    }
}
