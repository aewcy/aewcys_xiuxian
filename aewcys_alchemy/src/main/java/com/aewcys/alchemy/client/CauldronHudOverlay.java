package com.aewcys.alchemy.client;

import com.aewcys.alchemy.AewcysAlchemyClient;
import com.aewcys.alchemy.AewcysAlchemyConfig;
import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.api.PillQualityData;
import com.aewcys.alchemy.block.AlchemyFurnaceBlock;
import com.aewcys.alchemy.block.entity.AlchemyFurnaceBlockEntity;
import com.aewcys.alchemy.block.entity.behavior.JiuxiaoCauldronBehavior;
import com.aewcys.alchemy.block.entity.behavior.XuanbingCauldronBehavior;
import com.aewcys.alchemy.item.MedicinalLiquidBottleItem;
import com.aewcys.alchemy.item.PalmFanItem;
import com.aewcys.alchemy.item.PillItem;
import com.aewcys.alchemy.recipe.AlchemyThermalEvaluator;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/**
 * Compact top-center HUD for the Zero-GUI 3x3x3 Alchemy Cauldron (toggleable via hotkey).
 * Keeps center cauldron view unobstructed while showing telemetry and non-spoiling brew previews.
 */
@EventBusSubscriber(modid = AewcysAlchemyMod.MODID, value = Dist.CLIENT)
public final class CauldronHudOverlay {
    private static final float HUD_SCALE = 0.85f;
    private static final float HUD_TOP_Y = 8.0f;

    private CauldronHudOverlay() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        while (AewcysAlchemyClient.TOGGLE_HUD_KEY.consumeClick()) {
            boolean enabled = AewcysAlchemyConfig.toggleHudEnabled();
            String msgKey = enabled ? "message.aewcys_alchemy.hud_shown" : "message.aewcys_alchemy.hud_hidden";
            mc.player.displayClientMessage(Component.translatable(msgKey), true);
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        if (!AewcysAlchemyConfig.isHudEnabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null || mc.options.hideGui) {
            return;
        }
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }

        BlockState clickedState = mc.level.getBlockState(hit.getBlockPos());
        if (!(clickedState.getBlock() instanceof AlchemyFurnaceBlock furnaceBlock)) {
            return;
        }

        BlockPos masterPos = furnaceBlock.getMasterPos(clickedState, hit.getBlockPos());
        BlockState masterState = mc.level.getBlockState(masterPos);
        if (!(mc.level.getBlockEntity(masterPos) instanceof AlchemyFurnaceBlockEntity furnace) || !masterState.is(furnaceBlock)) {
            return;
        }

        Component line1 = buildTelemetryLine(mc, furnace);
        Component line2 = buildZoneActionLine(mc, furnace, masterState, masterPos, hit);

        GuiGraphics gui = event.getGuiGraphics();
        Font font = mc.font;
        int width = Math.max(font.width(line1), font.width(line2)) + 12;
        int height = 24;
        int left = -width / 2;
        int right = left + width;

        int borderColor = furnace.isDisabled()
                ? 0xBBFF3322
                : furnace.isOverheatAlarmActive()
                ? 0xCCFF4511
                : furnace.getCloudIntensity() > 0.01f
                ? 0xBBAA44FF
                : furnace.getCauldronType().isJiuxiao()
                ? 0xAA8F3FFF
                : furnace.getCauldronType().isXuanbing()
                ? 0x9952C8FF
                : (furnace.getIntegrity() <= 40 ? 0x99FF5533 : 0x77357A72);

        var pose = gui.pose();
        pose.pushPose();
        pose.translate(gui.guiWidth() * 0.5f, HUD_TOP_Y, 0.0f);
        pose.scale(HUD_SCALE, HUD_SCALE, 1.0f);

        gui.fill(left - 1, -1, right + 1, height + 1, borderColor);
        gui.fill(left, 0, right, height, 0x78101319);
        gui.drawCenteredString(font, line1, 0, 3, 0xEAEAEA);
        gui.drawCenteredString(font, line2, 0, 14, 0xD0E8E2);

        pose.popPose();
    }

    private static Component buildTelemetryLine(Minecraft mc, AlchemyFurnaceBlockEntity furnace) {
        MutableComponent leadBadge = furnace.isDisabled()
                ? Component.translatable("hud.aewcys_alchemy.disabled_badge").withStyle(ChatFormatting.RED)
                : flameBadge(furnace);
        int integrity = furnace.getIntegrity();
        int maxIntegrity = furnace.getMaxIntegrity();
        ChatFormatting integrityColor = integrity >= maxIntegrity
                ? ChatFormatting.GREEN
                : integrity > 40 ? ChatFormatting.YELLOW : ChatFormatting.RED;

        MutableComponent line = Component.empty()
                .append(leadBadge)
                .append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.translatable("hud.aewcys_alchemy.integrity", integrity, maxIntegrity)
                        .withStyle(integrityColor));

        if (!furnace.isDisabled() && furnace.isAnyFlameLit()
                && furnace.getOccupiedSlotCount() > 0 && furnace.isThermalEvaluationActive()) {
            line.append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(thermalBadge(furnace));
        }

        if (!furnace.isDisabled() && furnace.getBehavior() instanceof XuanbingCauldronBehavior xb) {
            line.append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY));
            if (xb.getColdTier() >= 2) {
                line.append(Component.translatable("hud.aewcys_alchemy.xuanbing_cold_extreme").withStyle(ChatFormatting.AQUA));
            } else if (xb.getColdTier() == 1) {
                line.append(Component.translatable("hud.aewcys_alchemy.xuanbing_cold_ready").withStyle(ChatFormatting.DARK_AQUA));
            } else {
                line.append(Component.translatable("hud.aewcys_alchemy.xuanbing_cold_missing").withStyle(ChatFormatting.RED));
            }
        }

        if (!furnace.isDisabled() && furnace.getBehavior() instanceof JiuxiaoCauldronBehavior jb) {
            line.append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY));
            int eff = jb.getEffectiveSpires();
            if (eff > 0) {
                line.append(Component.translatable("hud.aewcys_alchemy.jiuxiao_spires_active",
                        eff, jb.getProjectedThunderBonus()).withStyle(ChatFormatting.LIGHT_PURPLE));
            } else if (jb.getSpireCount() > 0 && jb.getNormalRodCount() > 0) {
                line.append(Component.translatable("hud.aewcys_alchemy.jiuxiao_spires_cancelled")
                        .withStyle(ChatFormatting.YELLOW));
            } else {
                line.append(Component.translatable("hud.aewcys_alchemy.jiuxiao_spires_none")
                        .withStyle(ChatFormatting.GRAY));
            }
        }

        if (!furnace.isDisabled() && furnace.getCauldronType().supportsPressureAndFan()) {
            int pressure = furnace.getFurnacePressure();
            if (furnace.isOverheatAlarmActive()) {
                line.append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY))
                        .append(Component.translatable("hud.aewcys_alchemy.heatwave_alarm", pressure).withStyle(ChatFormatting.RED));
            } else if (pressure > 0) {
                ChatFormatting pColor = pressure >= 55 ? ChatFormatting.GOLD : ChatFormatting.YELLOW;
                line.append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY))
                        .append(Component.translatable("hud.aewcys_alchemy.pressure", pressure).withStyle(pColor));
            }
            if (furnace.getFanComboStage() > 0) {
                line.append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY))
                        .append(Component.translatable("hud.aewcys_alchemy.fan_stage", furnace.getFanComboStage() * 2)
                                .withStyle(ChatFormatting.GOLD));
            }
            if (furnace.getQuenchCoolTicks() > 0) {
                int coolSecs = Math.max(1, (furnace.getQuenchCoolTicks() + 19) / 20);
                line.append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY))
                        .append(Component.translatable("hud.aewcys_alchemy.quench_active", coolSecs)
                                .withStyle(ChatFormatting.AQUA));
            }
        }

        long cooldownTicks = furnace.getNextMutationReadyTick() - mc.level.getGameTime();
        if (cooldownTicks > 0L) {
            long secs = Math.max(1L, cooldownTicks / 20L);
            line.append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable("hud.aewcys_alchemy.mutation_cd", secs)
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        return line;
    }

    private static Component buildZoneActionLine(Minecraft mc, AlchemyFurnaceBlockEntity furnace, BlockState masterState,
                                                 BlockPos masterPos, BlockHitResult hit) {
        if (!furnace.getMountedPlaque().isEmpty() && AlchemyFurnaceBlock.isPlaqueHit(masterState, masterPos, hit)) {
            Component plaqueName = furnace.getMountedPlaque().getHoverName().copy().withStyle(ChatFormatting.GOLD);
            if (furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.AUX_TUNING) {
                return Component.translatable("hud.aewcys_alchemy.zone_plaque_aux", plaqueName);
            }
            return Component.translatable("hud.aewcys_alchemy.zone_plaque", plaqueName);
        }

        if (furnace.isDisabled()) {
            return Component.translatable("hud.aewcys_alchemy.disabled_repair").withStyle(ChatFormatting.RED);
        }

        boolean sealed = masterState.getValue(AlchemyFurnaceBlock.SEALED);
        boolean cavityHit = AlchemyFurnaceBlock.isCavityHit(masterState, masterPos, hit);
        boolean liquidHit = !sealed && AlchemyFurnaceBlock.isLiquidHit(masterState, masterPos, hit);
        ItemStack held = mc.player != null ? mc.player.getMainHandItem() : ItemStack.EMPTY;

        // Context-aware Palm Fan rhythm cue on Lihuo Crimson-Gold Cauldron
        if (held.getItem() instanceof PalmFanItem && furnace.getCauldronType().supportsPressureAndFan() && furnace.isAnyFlameLit()) {
            boolean activeStage = furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.MELTING_MAIN
                    || (sealed && furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.CONDENSING);
            if (activeStage && mc.level != null) {
                long delta = mc.level.getGameTime() - furnace.getLastFanGameTime();
                if (furnace.getLastFanGameTime() < 0 || delta > AlchemyFurnaceBlockEntity.FAN_OPTIMAL_MAX_TICKS) {
                    return Component.translatable("hud.aewcys_alchemy.fan_cue_start").withStyle(ChatFormatting.YELLOW);
                } else if (delta > AlchemyFurnaceBlockEntity.FAN_OPTIMAL_MIN_TICKS) {
                    int nextPct = Math.min(8, Math.max(1, furnace.getFanComboStage()) * 2 + 2);
                    return Component.translatable("hud.aewcys_alchemy.fan_cue_optimal", nextPct).withStyle(ChatFormatting.GREEN);
                } else {
                    return Component.translatable("hud.aewcys_alchemy.fan_cue_wait").withStyle(ChatFormatting.RED);
                }
            }
        }

        // Context-aware water bottle / glass bottle / liquid bottle hints (prevent accidental wash vs extinguish)
        if (isWaterBottle(held)) {
            if (liquidHit && furnace.canWashLiquid()) {
                return Component.translatable("hud.aewcys_alchemy.water_wash_liquid").withStyle(ChatFormatting.AQUA);
            }
            if (furnace.isAnyFlameLit()) {
                return Component.translatable("hud.aewcys_alchemy.water_extinguish_hearth").withStyle(ChatFormatting.GOLD);
            }
        }
        if (held.is(Items.GLASS_BOTTLE) && liquidHit && furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.AUX_TUNING) {
            return Component.translatable("hud.aewcys_alchemy.bottle_scoop_liquid").withStyle(ChatFormatting.AQUA);
        }
        if (held.getItem() instanceof MedicinalLiquidBottleItem && !sealed && cavityHit
                && furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.MAIN_LOADING && furnace.hasNoIngredients()) {
            return Component.translatable("hud.aewcys_alchemy.bottle_pour_liquid").withStyle(ChatFormatting.AQUA);
        }

        if (cavityHit) {
            AlchemyFurnaceBlockEntity.AlchemyStage stage = furnace.getStage();

            if (stage == AlchemyFurnaceBlockEntity.AlchemyStage.MELTING_MAIN) {
                int meltDur = Math.max(1, furnace.getMeltDurationTicks());
                int pct = Math.min(100, Math.round(furnace.getMeltTicks() * 100.0f / meltDur));
                if (!furnace.isAnyFlameLit()) {
                    return Component.translatable("hud.aewcys_alchemy.stage_melting_paused", pct).withStyle(ChatFormatting.GOLD);
                }
                return Component.translatable("hud.aewcys_alchemy.stage_melting", pct, furnace.getTargetBatch())
                        .withStyle(ChatFormatting.YELLOW);
            }

            if (sealed && furnace.getStage() == AlchemyFurnaceBlockEntity.AlchemyStage.CONDENSING
                    && furnace.getBehavior() instanceof XuanbingCauldronBehavior xb
                    && (!furnace.isSoulLit() || !xb.isColdAuraReady())) {
                return Component.translatable("hud.aewcys_alchemy.xuanbing_paused_cold").withStyle(ChatFormatting.RED);
            }

            if (sealed && furnace.getActiveBatchCount() > 0 && furnace.getBrewTargetTicks() > 0) {
                int pct = Math.min(100, Math.round(furnace.getBrewProgress() * 100.0f / furnace.getBrewTargetTicks()));
                if (furnace.isTurbidLiquid()) {
                    return Component.translatable("hud.aewcys_alchemy.cavity_brewing_turbid", pct)
                            .withStyle(ChatFormatting.GRAY);
                }
                Component qualityBadge = qualityProgressComponent(furnace, false);
                MutableComponent brewing = Component.translatable("hud.aewcys_alchemy.cavity_brewing",
                        pct, furnace.getActiveBatchCount(), qualityBadge);
                if (furnace.getProjectedColdBoost() > 1.005f) {
                    brewing.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                            .append(Component.translatable("hud.aewcys_alchemy.cold_boost_tag",
                                    String.format(java.util.Locale.ROOT, "%.2f", furnace.getProjectedColdBoost()))
                                    .withStyle(ChatFormatting.AQUA));
                } else if (furnace.getProjectedColdBoost() < 0.995f) {
                    brewing.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                            .append(Component.translatable("hud.aewcys_alchemy.cold_discount_tag",
                                    String.format(java.util.Locale.ROOT, "%.2f", furnace.getProjectedColdBoost()))
                                    .withStyle(ChatFormatting.BLUE));
                }
                if (furnace.isProjectedTribulation() && furnace.getActiveTribulationLevel() > 0) {
                    brewing.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY));
                    if (furnace.isTribulationEpilogue()) {
                        brewing.append(Component.translatable("hud.aewcys_alchemy.tribulation_epilogue")
                                .withStyle(ChatFormatting.GOLD));
                    } else {
                        String lvlKey = switch (furnace.getActiveTribulationLevel()) {
                            case 3 -> "hud.aewcys_alchemy.tribulation_counter_grand";
                            case 2 -> "hud.aewcys_alchemy.tribulation_counter_medium";
                            default -> "hud.aewcys_alchemy.tribulation_counter_minor";
                        };
                        brewing.append(Component.translatable(lvlKey,
                                furnace.getTribulationStrikesTriggered(),
                                furnace.getTribulationTotalStrikes())
                                .withStyle(furnace.getActiveTribulationLevel() >= 3 ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GOLD));
                    }
                }
                return brewing;
            }

            if (!furnace.getOutputs().isEmpty()) {
                String key = sealed ? "hud.aewcys_alchemy.cavity_ready_sealed" : "hud.aewcys_alchemy.cavity_ready_open";
                return Component.translatable(key, furnace.getTotalOutputCount()).withStyle(ChatFormatting.AQUA);
            }

            if (stage == AlchemyFurnaceBlockEntity.AlchemyStage.AUX_TUNING) {
                int targetB = furnace.getTargetBatch();
                int actualB = furnace.getProjectedActualBatch();
                if (furnace.isTurbidLiquid()) {
                    return Component.translatable("hud.aewcys_alchemy.stage_aux_turbid", targetB)
                            .withStyle(ChatFormatting.GRAY);
                }
                if (furnace.getProjectedMatchState() == 1) {
                    Component reqFlame = flameRequirementComponent(furnace.getProjectedRequiredFlame());
                    return Component.translatable("hud.aewcys_alchemy.stage_aux_need_flame", targetB, reqFlame)
                            .withStyle(ChatFormatting.GOLD);
                }
                if (!furnace.hasValidAuxCatalyst()) {
                    return Component.translatable("hud.aewcys_alchemy.stage_aux_need_catalyst", targetB)
                            .withStyle(ChatFormatting.GOLD);
                }
                MutableComponent line = (actualB > 0 && actualB < targetB)
                        ? Component.translatable("hud.aewcys_alchemy.stage_aux_reduced",
                                actualB, targetB, qualityProgressComponent(furnace, true)).withStyle(ChatFormatting.YELLOW)
                        : Component.translatable("hud.aewcys_alchemy.stage_aux_ready",
                                targetB, qualityProgressComponent(furnace, true));
                if (furnace.getProjectedColdBoost() > 1.005f) {
                    line.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                            .append(Component.translatable("hud.aewcys_alchemy.cold_boost_tag",
                                    String.format(java.util.Locale.ROOT, "%.2f", furnace.getProjectedColdBoost()))
                                    .withStyle(ChatFormatting.AQUA));
                } else if (furnace.getProjectedColdBoost() < 0.995f) {
                    line.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                            .append(Component.translatable("hud.aewcys_alchemy.cold_discount_tag",
                                    String.format(java.util.Locale.ROOT, "%.2f", furnace.getProjectedColdBoost()))
                                    .withStyle(ChatFormatting.BLUE));
                }
                if (furnace.isProjectedTribulation()) {
                    int p = furnace.getExpectedPurity();
                    boolean grand = !furnace.isExpectedFlawed() && furnace.getCauldronType().canTriggerGrandTribulation()
                            && p >= PillQualityData.GRAND_TRIBULATION_PURITY;
                    boolean medium = !grand && !furnace.isExpectedFlawed() && p >= PillQualityData.MEDIUM_TRIBULATION_PURITY;
                    String tagKey = grand ? "hud.aewcys_alchemy.grand_tribulation_tag"
                            : (medium ? "hud.aewcys_alchemy.medium_tribulation_tag" : "hud.aewcys_alchemy.tribulation_tag");
                    ChatFormatting tagColor = grand ? ChatFormatting.LIGHT_PURPLE : (medium ? ChatFormatting.GOLD : ChatFormatting.AQUA);
                    line.append(Component.translatable(tagKey).withStyle(tagColor));
                }
                return line;
            }

            // MAIN_LOADING
            int slots = furnace.getOccupiedSlotCount();
            if (slots > 0) {
                int mainDisplaySlots = furnace.getPlaqueMainCount() > 0
                        ? Math.min(furnace.getPlaqueMainCount(), AlchemyFurnaceBlockEntity.MAX_MAIN_SLOTS)
                        : Math.min(slots, AlchemyFurnaceBlockEntity.MAX_MAIN_SLOTS);
                if (!furnace.isAnyFlameLit()) {
                    return Component.translatable("hud.aewcys_alchemy.stage_main_unlit", mainDisplaySlots, AlchemyFurnaceBlockEntity.MAX_MAIN_SLOTS)
                            .withStyle(ChatFormatting.GOLD);
                }
                return Component.translatable("hud.aewcys_alchemy.stage_main_loading", mainDisplaySlots, AlchemyFurnaceBlockEntity.MAX_MAIN_SLOTS)
                        .withStyle(ChatFormatting.AQUA);
            }

            if (sealed) {
                return Component.translatable("hud.aewcys_alchemy.cavity_empty_sealed").withStyle(ChatFormatting.GRAY);
            }
            if (!furnace.isAnyFlameLit()) {
                return Component.translatable("hud.aewcys_alchemy.cavity_empty_unlit").withStyle(ChatFormatting.GOLD);
            }
            return Component.translatable("hud.aewcys_alchemy.cavity_empty_lit").withStyle(ChatFormatting.GRAY);
        }

        if (furnace.getIntegrity() < furnace.getMaxIntegrity()) {
            return Component.translatable("hud.aewcys_alchemy.side_repair").withStyle(ChatFormatting.YELLOW);
        }
        if (!furnace.getMountedPlaque().isEmpty()) {
            return Component.translatable("hud.aewcys_alchemy.side_has_plaque").withStyle(ChatFormatting.GRAY);
        }
        return Component.translatable("hud.aewcys_alchemy.side_default").withStyle(ChatFormatting.GRAY);
    }

    private static boolean isWaterBottle(ItemStack stack) {
        if (!stack.is(Items.POTION)) {
            return false;
        }
        PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        return contents.is(Potions.WATER);
    }

    private static MutableComponent flameBadge(AlchemyFurnaceBlockEntity furnace) {
        if (furnace.isOrdinaryLit() && furnace.isSoulLit()) {
            return Component.translatable("hud.aewcys_alchemy.flame_dual").withStyle(ChatFormatting.LIGHT_PURPLE);
        }
        if (furnace.isSoulLit()) {
            return Component.translatable("hud.aewcys_alchemy.flame_soul").withStyle(ChatFormatting.AQUA);
        }
        if (furnace.isOrdinaryLit()) {
            String key = furnace.getCauldronType().isLihuo()
                    ? "hud.aewcys_alchemy.flame_lihuo"
                    : "hud.aewcys_alchemy.flame_ordinary";
            return Component.translatable(key).withStyle(ChatFormatting.GOLD);
        }
        return Component.translatable("hud.aewcys_alchemy.flame_none").withStyle(ChatFormatting.GRAY);
    }

    private static MutableComponent thermalBadge(AlchemyFurnaceBlockEntity furnace) {
        AlchemyThermalEvaluator.ThermalState state = furnace.getThermalState();
        AlchemyThermalEvaluator.ThermalState preferred = furnace.getProjectedPreferredThermal();
        MutableComponent base;
        if (furnace.getCauldronType().isXuanbing() && state == AlchemyThermalEvaluator.ThermalState.OVERCOOLED) {
            base = Component.translatable("hud.aewcys_alchemy.thermal.frost_steady").withStyle(ChatFormatting.AQUA);
        } else {
            ChatFormatting color = switch (state) {
                case OVERCOOLED -> ChatFormatting.BLUE;
                case COOL -> ChatFormatting.AQUA;
                case BALANCED -> ChatFormatting.GREEN;
                case WARM -> ChatFormatting.GOLD;
                case OVERHEATED -> ChatFormatting.RED;
            };
            base = Component.translatable(state.translationKey()).withStyle(color);
        }
        if (furnace.getProjectedMatchState() > 0 && furnace.isThermalEvaluationActive()) {
            if (state == preferred) {
                base = base.append(Component.literal("★").withStyle(ChatFormatting.GREEN));
            } else {
                base = base.append(Component.translatable("hud.aewcys_alchemy.thermal_prefer_hint",
                        Component.translatable(preferred.translationKey())).withStyle(ChatFormatting.GRAY));
            }
        }
        return base;
    }

    private static Component qualityProgressComponent(AlchemyFurnaceBlockEntity furnace, boolean showBar) {
        int rawPurity = furnace.getExpectedPurity();
        boolean grand = !furnace.isExpectedFlawed()
                && furnace.getCauldronType().canTriggerGrandTribulation()
                && rawPurity >= PillQualityData.GRAND_TRIBULATION_PURITY;
        PillQualityData quality = new PillQualityData(rawPurity, furnace.isExpectedFlawed(), grand, furnace.getProjectedColdBoost());
        PillQualityData.QualityTier qt = quality.qualityTier();
        return Component.translatable(qt.translationKey()).withStyle(PillItem.qualityColor(qt));
    }

    private static Component flameRequirementComponent(int ordinal) {
        String key = switch (ordinal) {
            case 1 -> "message.aewcys_alchemy.flame.ordinary";
            case 2 -> "message.aewcys_alchemy.flame.soul";
            case 3 -> "message.aewcys_alchemy.flame.dual";
            default -> "message.aewcys_alchemy.flame.any";
        };
        return Component.translatable(key).withStyle(ChatFormatting.AQUA);
    }
}
