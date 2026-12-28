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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Set;

/**
 * Registers player attributes, world-time aging ticks, realm perks, combat XP, and commands.
 */
public final class CultivationEventHandler {
    private static final Set<ResourceLocation> CULTIVATION_XP_PILLS = Set.of(
            ResourceLocation.fromNamespaceAndPath("aewcys_alchemy", "qi_gathering_pill"),
            ResourceLocation.fromNamespaceAndPath("aewcys_alchemy", "yellowbud_pill"),
            ResourceLocation.fromNamespaceAndPath("aewcys_alchemy", "purple_sun_condense_pill"),
            ResourceLocation.fromNamespaceAndPath("aewcys_alchemy", "azure_lotus_nascent_pill"),
            ResourceLocation.fromNamespaceAndPath("aewcys_alchemy", "tianyuan_harmony_qi_pill"),
            ResourceLocation.fromNamespaceAndPath("aewcys_alchemy", "ziwei_creation_pill")
    );

    public static boolean isCultivationXpPillBlocked(Player player, ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty()) {
            return false;
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!CULTIVATION_XP_PILLS.contains(itemId)) {
            return false;
        }
        PlayerCultivationData data = player.level().isClientSide()
                ? com.aewcys.immortality.client.ClientCultivationCache.get()
                : CultivationLogic.getData(player);
        return !data.canGainCultivationXp();
    }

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
                com.aewcys.immortality.network.AewcysImmortalityNetwork.syncWorldRules(
                        player, com.aewcys.immortality.logic.WorldRulesSavedData.getCurrent(player.serverLevel()));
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
                com.aewcys.immortality.item.SpiritStoneItem.abortOrFinalizeSession(player);
                FlightHandler.onPlayerDimensionOrRespawn(player);
                if (!event.isEndConquered()) {
                    CultivationLogic.applyDeathPenalty(player);
                } else {
                    CultivationLogic.recalculateAttributes(player, CultivationLogic.getData(player));
                    com.aewcys.immortality.network.AewcysImmortalityNetwork.syncCultivationData(player);
                    com.aewcys.immortality.network.AewcysImmortalityNetwork.syncLoadout(player);
                }
            }
        }

        @SubscribeEvent
        public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) {
                com.aewcys.immortality.item.SpiritStoneItem.abortOrFinalizeSession(player);
                FlightHandler.onPlayerDimensionOrRespawn(player);
                com.aewcys.immortality.network.AewcysImmortalityNetwork.syncCultivationData(player);
                com.aewcys.immortality.network.AewcysImmortalityNetwork.syncLoadout(player);
            }
        }

        @SubscribeEvent
        public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) {
                CultivationLogic.flushPendingOrbAnnouncement(player);
                com.aewcys.immortality.item.SpiritStoneItem.abortOrFinalizeOnLogout(player);
                FlightHandler.onPlayerLoggedOut(player);
            }
        }

        @SubscribeEvent
        public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
            if (isCultivationXpPillBlocked(event.getEntity(), event.getItemStack())) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.FAIL);
                if (!event.getLevel().isClientSide()) {
                    event.getEntity().displayClientMessage(
                            Component.translatable("message.aewcys_immortality.gongfa_required_for_pill")
                                    .withStyle(ChatFormatting.YELLOW), true);
                    event.getLevel().playSound(null, event.getEntity().blockPosition(),
                            SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.7f, 0.7f);
                }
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

        public static int resolveAttackerRealm(net.minecraft.world.entity.Entity attacker,
                                               com.aewcys.immortality.api.WorldCultivationRules rules) {
            if (attacker instanceof ServerPlayer sp) {
                return CultivationLogic.getData(sp).realm().level();
            }
            if (attacker != null && rules.vanillaBossAsQiRefining()) {
                if (attacker instanceof net.minecraft.world.entity.monster.warden.Warden
                        || attacker instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon
                        || attacker instanceof net.minecraft.world.entity.boss.wither.WitherBoss
                        || attacker instanceof net.minecraft.world.entity.monster.ElderGuardian
                        || attacker instanceof net.minecraft.world.entity.monster.Ravager
                        || attacker instanceof net.minecraft.world.entity.monster.piglin.PiglinBrute
                        || attacker instanceof net.minecraft.world.entity.monster.EnderMan) {
                    return 1; // Qi Refining
                }
            }
            return 0; // Mortal
        }

        @SubscribeEvent
        public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
            // Void / /kill never mitigated
            if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                return;
            }
            // Apply cultivator offensive combat scaling (120x realm curve + Sharpness + Attack Power Tuning 1%-100%)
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
            int realm = data.realm().level();
            var rules = com.aewcys.immortality.logic.WorldRulesSavedData.getCurrent(player.serverLevel());

            // 1) Lightning: strictly NO realm/suppression/physique mitigation — ONLY personal TRIBULATION_MITIGATION
            if (event.getSource().is(DamageTypeTags.IS_LIGHTNING)) {
                if (event.getAmount() > 0.0f) {
                    double tribMit = Mth.clamp(
                            player.getAttributeValue(AewcysImmortalityRegistries.TRIBULATION_MITIGATION), 0.0, 0.85);
                    if (tribMit > 0.005) {
                        event.setAmount((float) (event.getAmount() * (1.0 - tribMit)));
                    }
                }
                return;
            }

            // 2) Fall damage: Qi Refining 50%, Foundation 25%, Golden Core+ 0% (immune when rule enabled)
            if (event.getSource().is(DamageTypeTags.IS_FALL) && realm >= 1) {
                if (realm >= 3 && rules.fallImmuneAtGoldenCore()) {
                    event.setAmount(0.0f);
                    event.setCanceled(true);
                    return;
                }
                float fallMult = realm == 1 ? 0.50f : 0.25f;
                event.setAmount(event.getAmount() * fallMult);
                return;
            }

            // 3) Lava & Explosion: Qi Refining 65%, Foundation 35%, Golden Core+ 10%
            boolean isLavaOrExplosion = event.getSource().is(net.minecraft.world.damagesource.DamageTypes.LAVA)
                    || event.getSource().is(DamageTypeTags.IS_EXPLOSION);
            if (isLavaOrExplosion && realm >= 1) {
                float envMult = realm == 1 ? 0.65f : (realm == 2 ? 0.35f : (rules.envResistAtGoldenCore() ? 0.10f : 1.0f));
                event.setAmount(event.getAmount() * envMult);
            } else if (event.getSource().getEntity() != null && realm >= 1) {
                // 4) Cross-realm suppression: each major realm higher halves incoming damage again (0.5^gap by default)
                int attackerRealm = resolveAttackerRealm(event.getSource().getEntity(), rules);
                if (realm > attackerRealm && rules.realmSuppressionRatio() > 0.0f) {
                    double mult = Math.pow(1.0 - rules.realmSuppressionRatio(), realm - attackerRealm);
                    event.setAmount((float) (event.getAmount() * mult));
                }
            }

            // 5) Physique (体魄) percentage physical mitigation (capped at 60%, non-lightning/non-fall/non-void)
            if (realm >= 1 && event.getAmount() > 0.0f) {
                double physMit = CultivationLogic.getPhysicalMitigation(data, rules);
                if (physMit > 0.005) {
                    event.setAmount((float) (event.getAmount() * (1.0 - physMit)));
                }
            }

            // 6) Active Tier 6/7 Heaven-Immortal Dao Resonance reduces incoming damage gently (12%)
            if (data.lifecycle().immortalTraitExpireTick() > player.level().getGameTime() && event.getAmount() > 1.0f) {
                event.setAmount(Math.max(0.5f, event.getAmount() * 0.88f));
            }
            // 7) Golden Core+ automatic Qi Shield absorbs up to 35% of incoming damage using spirit energy
            if (realm >= 3 && data.qiShieldEnabled() && data.spiritEnergy() >= 10.0 && event.getAmount() > 1.0f) {
                float absorb = Math.min(event.getAmount() * 0.35f, (float) (data.spiritEnergy() * 0.1));
                if (absorb >= 0.5f && CultivationAPI.consumeSpiritEnergy(player, absorb * 6.0)) {
                    event.setAmount(Math.max(0.5f, event.getAmount() - absorb));
                }
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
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
                // Commit active Spirit Stone session before LivingEntity#die drops un-updated loot
                com.aewcys.immortality.item.SpiritStoneItem.abortOrFinalizeSession(victim);
                FlightHandler.onPlayerDimensionOrRespawn(victim);
            }

            // 2) Subtle combat cultivation XP from slaying hostile mobs (kept modest so combat doesn't bypass Putuan/pills)
            if (event.getEntity() instanceof Enemy && event.getSource().getEntity() instanceof ServerPlayer killer) {
                PlayerCultivationData kData = CultivationLogic.getData(killer);
                if (kData.canGainCultivationXp()) {
                    double gain = Math.min(4.0, Math.max(0.5, event.getEntity().getMaxHealth() * 0.06));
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
