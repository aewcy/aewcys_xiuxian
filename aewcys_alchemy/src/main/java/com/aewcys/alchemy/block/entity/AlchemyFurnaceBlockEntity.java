package com.aewcys.alchemy.block.entity;

import com.aewcys.alchemy.AewcysAlchemyConfig;
import com.aewcys.alchemy.api.AlchemyEvents;
import com.aewcys.alchemy.api.AlchemyPlaqueData;
import com.aewcys.alchemy.api.HerbMaturityData;
import com.aewcys.alchemy.api.HerbProperties;
import com.aewcys.alchemy.api.MedicinalLiquidData;
import com.aewcys.alchemy.api.PillBottleContents;
import com.aewcys.alchemy.api.PillQualityData;
import com.aewcys.alchemy.block.AlchemyFurnaceBlock;
import com.aewcys.alchemy.block.CauldronType;
import com.aewcys.alchemy.block.entity.behavior.CauldronBehavior;
import com.aewcys.alchemy.block.entity.behavior.JiuxiaoCauldronBehavior;
import com.aewcys.alchemy.block.entity.behavior.XuanbingCauldronBehavior;
import com.aewcys.alchemy.event.HerbIdentificationHandler;
import com.aewcys.alchemy.event.SpiritHerbCatalysisHandler;
import com.aewcys.alchemy.event.TribulationWeatherManager;
import com.aewcys.alchemy.item.MedicinalLiquidBottleItem;
import com.aewcys.alchemy.item.RecipePlaqueItem;
import com.aewcys.alchemy.recipe.AlchemyRecipe;
import com.aewcys.alchemy.recipe.AlchemyRecipeInput;
import com.aewcys.alchemy.recipe.AlchemyThermalEvaluator;
import com.aewcys.alchemy.recipe.AuxiliaryEvaluator;
import com.aewcys.alchemy.registry.AewcysAlchemyDataMaps;
import com.aewcys.alchemy.registry.AewcysAlchemyRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * 7-slot Alchemy Cauldron entity supporting:
 * - up to 5 fixed main ingredients + >= 2 flexible auxiliary catalyst slots
 * - single-pot stacked batch brewing with up to 1/4 duration reduction
 * - blank plaque inscription from finished pills & mounted signboard 1-click loading
 * - cooldown-gated & batch-capped hidden mutations
 * - Tier 3-5 Tribulation lightning strikes (5-block decaying AoE) + integrity/protection/repair
 */
public class AlchemyFurnaceBlockEntity extends BlockEntity {
    public static final int INGREDIENT_SLOTS = AlchemyRecipe.CHAMBER_SLOTS;
    public static final int MAX_MAIN_SLOTS = AlchemyRecipe.MAX_MAIN_INGREDIENTS;
    public static final int MAX_OUTPUT_SLOTS = PillBottleContents.MAX_SLOTS;
    public static final int MAX_OUTPUT_PILLS = PillBottleContents.MAX_TOTAL_CAPACITY;
    public static final int MAX_INTEGRITY = 100;
    public static final double TRIBULATION_RADIUS = 5.0;
    public static final int CLOUD_FADE_TICKS = 40;
    public static final int TRIBULATION_WARNING_WINDOW = 60;
    public static final int MELT_DURATION_TICKS = 50;
    public static final int TURBID_CONDENSE_TICKS = 50;
    public static final int PRESSURE_DANGER_THRESHOLD = 70;
    public static final int FAN_OPTIMAL_MIN_TICKS = 40; // 2.0s (optimal: 2.0 < x < 4.0s)
    public static final int FAN_OPTIMAL_MAX_TICKS = 80; // 4.0s
    public static final int QUENCH_COOL_DURATION_TICKS = 240; // 12s cooling buffer

    public enum AlchemyStage {
        MAIN_LOADING,
        MELTING_MAIN,
        AUX_TUNING,
        CONDENSING,
        FINISHED;

        public static AlchemyStage byOrdinal(int ord) {
            AlchemyStage[] values = values();
            if (ord < 0 || ord >= values.length) {
                return MAIN_LOADING;
            }
            return values[ord];
        }
    }

    private final NonNullList<ItemStack> ingredients = NonNullList.withSize(INGREDIENT_SLOTS, ItemStack.EMPTY);
    private final List<ItemStack> outputs = new ArrayList<>();
    private ItemStack mountedPlaque = ItemStack.EMPTY;

    private AlchemyStage stage = AlchemyStage.MAIN_LOADING;
    private int meltTicks = 0;
    private int meltedMainCount = 0;
    private int targetBatch = 0;
    private int projectedActualBatch = 0;
    private boolean turbidLiquid = false;
    private boolean plaqueReady = false;
    private int plaqueMainCount = 0;

    private boolean ordinaryLit = false;
    private boolean soulLit = false;
    private int brewProgress = 0;
    private int brewTargetTicks = 140;
    private int activeBatchCount = 0;
    private int auraColor = 0xFFD966;

    private int integrity = MAX_INTEGRITY;
    private long nextMutationReadyTick = 0L;
    private int tribulationStrikesTriggered = 0;
    private int tribulationWarningTicks = 0;
    private int tribulationTier = 0;
    private int activeTribulationLevel = 0; // 0=NONE, 1=MINOR(15s), 2=MEDIUM(40s), 3=GRAND(70s)
    private boolean tribulationEpilogue = false;
    private float cloudIntensity = 0.0f;
    private int cloudFlashTicks = 0;
    private int cloudFadeTicks = 0;
    private int expectedPurity = 75;
    private boolean expectedFlawed = false;
    private float projectedColdBoost = 1.0f;
    private int projectedMatchState = 0;
    private int projectedRequiredFlame = 0;
    private int projectedTier = 0;
    private boolean projectedTribulation = false;
    private boolean gatheringWarnSent = false;
    private int netThermal = 0;
    private int thermalStateOrdinal = AlchemyThermalEvaluator.ThermalState.BALANCED.ordinal();
    private int projectedPreferredThermalOrdinal = AlchemyThermalEvaluator.ThermalState.BALANCED.ordinal();

    // Lihuo Crimson-Gold Cauldron pressure, rhythm palm-fan bellows, & cooling state
    private int furnacePressure = 0;
    private int fanComboStage = 0; // 0 = idle, 1 = 2%, 2 = 4%, 3 = 6%, 4 = 8%
    private long lastFanGameTime = -1000L;
    private int fanSurgeTicks = 0;
    private int quenchCoolTicks = 0;

    // Decoupled per-cauldron behavior strategy (e.g., Xuanbing Cold-Jade environment & stability rules)
    private final CauldronBehavior behavior;

    private record CachedCondenseEval(
            long signature,
            @Nullable MatchedRecipe matched,
            AuxiliaryEvaluator.AuxSummary aux,
            AlchemyThermalEvaluator.ThermalAssessment thermal,
            int batchCount,
            PillQualityData projected,
            TribulationSchedule.TribulationLevel tribLevel,
            int newTarget,
            int auraColor
    ) {
    }

    @Nullable
    private transient CachedCondenseEval cachedCondenseEval = null;
    private transient long cachedPreviewSignature = Long.MIN_VALUE;
    @Nullable
    private UUID lastOperatorUuid = null;

    // Snapshot of the most recent batch sitting in outputs (enables inscribing blank plaques)
    private String lastBrewRecipeId = "";
    private String lastBrewResultId = "";
    private int lastBrewTier = 1;
    private final List<String> lastBrewIngredientIds = new ArrayList<>();
    private int lastBrewMainCount = 0;
    private boolean lastBrewOrdFlame = false;
    private boolean lastBrewSoulFlame = false;
    private int lastBrewPurity = 75;
    private boolean lastBrewTribulation = false;

    public record BatchPreview(int batchCount, int outputPillCount, int totalTicks, int discountPercent, int tier, boolean hasTribulation) {
    }

    public record MatchedRecipe(
            RecipeHolder<AlchemyRecipe> holder,
            AlchemyRecipe.MatchPartition partition,
            AlchemyRecipe.MatchMode matchMode,
            int deductionImpurityPenalty
    ) {
        public MatchedRecipe(RecipeHolder<AlchemyRecipe> holder, AlchemyRecipe.MatchPartition partition) {
            this(holder, partition, AlchemyRecipe.MatchMode.EXACT, 0);
        }
    }

    public AlchemyFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(AewcysAlchemyRegistries.ALCHEMY_FURNACE_BE.get(), pos, state);
        CauldronType type = (state.getBlock() instanceof AlchemyFurnaceBlock fb)
                ? fb.getCauldronType()
                : CauldronType.BAGUA;
        this.integrity = type.maxIntegrity();
        this.behavior = type.createBehavior();
    }

    public CauldronBehavior getBehavior() {
        return behavior;
    }

    public CauldronType getCauldronType() {
        return getBlockState().getBlock() instanceof AlchemyFurnaceBlock fb
                ? fb.getCauldronType()
                : CauldronType.BAGUA;
    }

    public int getMaxIntegrity() {
        return getCauldronType().maxIntegrity();
    }

    public int getMeltDurationTicks() {
        return getCauldronType().meltDurationTicks();
    }

    public boolean hasUnderneathHeatSource(Level level, BlockPos masterPos) {
        BlockState below = level.getBlockState(masterPos.below(2));
        return below.is(Blocks.LAVA)
                || below.is(Blocks.MAGMA_BLOCK)
                || below.is(Blocks.FIRE)
                || below.is(Blocks.SOUL_FIRE)
                || below.is(Blocks.CAMPFIRE)
                || below.is(Blocks.SOUL_CAMPFIRE);
    }

    public int getExtraThermalOffset() {
        CauldronType type = getCauldronType();
        int offset = type.inherentThermalOffset();
        if (type.supportsPressureAndFan()) {
            if (furnacePressure >= 85) {
                offset += 12;
            } else if (furnacePressure >= 60) {
                offset += 6;
            }
            if (quenchCoolTicks > 0) {
                offset -= 6;
            }
        }
        return offset;
    }

    public AlchemyThermalEvaluator.ThermalAssessment evaluateCurrentThermal() {
        return evaluateCurrentThermal(getProjectedPreferredThermal());
    }

    public AlchemyThermalEvaluator.ThermalAssessment evaluateCurrentThermal(AlchemyThermalEvaluator.ThermalState preferred) {
        return AlchemyThermalEvaluator.evaluate(ingredients, ordinaryLit, soulLit, getExtraThermalOffset(), preferred);
    }

    public boolean isOverheatAlarmActive() {
        if (!getCauldronType().supportsPressureAndFan() || isDisabled() || !isAnyFlameLit()) {
            return false;
        }
        if (furnacePressure >= PRESSURE_DANGER_THRESHOLD) {
            return true;
        }
        return !hasNoIngredients()
                && isThermalEvaluationActive()
                && getThermalState() == AlchemyThermalEvaluator.ThermalState.OVERHEATED;
    }

    private int effectiveThermalWear(AlchemyThermalEvaluator.ThermalAssessment thermal) {
        return behavior.adjustThermalWear(thermal, getCauldronType());
    }

    private static int computeMainThermalSum(List<ItemStack> mainStacks) {
        int sum = 0;
        if (mainStacks != null) {
            for (ItemStack stack : mainStacks) {
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                HerbProperties props = AewcysAlchemyDataMaps.getHerbProperties(stack);
                if (props != null) {
                    sum += props.thermal();
                }
            }
        }
        return sum;
    }

    private static boolean isColdOrDelicateMain(List<ItemStack> mainStacks) {
        if (mainStacks == null || mainStacks.isEmpty()) {
            return false;
        }
        if (computeMainThermalSum(mainStacks) < 0) {
            return true;
        }
        for (ItemStack stack : mainStacks) {
            if (!stack.isEmpty() && HerbMaturityData.getTier(stack) == HerbMaturityData.Tier.DAMAGED) {
                return true;
            }
        }
        return false;
    }

    public static int computeBatchTargetTicks(int baseTicks, int batchCount) {
        return computeBatchTargetTicks(baseTicks, batchCount, 0.25f);
    }

    public static int computeBatchTargetTicks(int baseTicks, int batchCount, float maxDiscount) {
        int count = Math.max(1, batchCount);
        float stackRatio = Math.min(1.0f, Math.max(0.0f, (count - 1) / 63.0f));
        float discount = maxDiscount * stackRatio;
        double total = (double) Math.max(1, baseTicks) * count * (1.0 - discount);
        return Math.max(1, (int) Math.round(total));
    }

    public static int computeDiscountPercent(int batchCount) {
        return computeDiscountPercent(batchCount, 0.25f);
    }

    public static int computeDiscountPercent(int batchCount, float maxDiscount) {
        int count = Math.max(1, batchCount);
        float stackRatio = Math.min(1.0f, Math.max(0.0f, (count - 1) / 63.0f));
        return Math.round(maxDiscount * 100.0f * stackRatio);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, AlchemyFurnaceBlockEntity be) {
        if (!(state.getBlock() instanceof AlchemyFurnaceBlock)) {
            return;
        }
        boolean sealed = state.getValue(AlchemyFurnaceBlock.SEALED);
        boolean dirty = false;
        boolean activeTribulationBrew = false;

        if (be.cloudFlashTicks > 0) {
            be.cloudFlashTicks--;
            if (be.cloudFlashTicks == 0) {
                dirty = true;
            }
        }

        if (be.isDisabled()) {
            if (be.isAnyFlameLit() || be.brewProgress > 0 || be.activeBatchCount != 0 || be.tribulationWarningTicks > 0
                    || be.furnacePressure > 0 || be.fanComboStage > 0 || be.fanSurgeTicks > 0 || be.quenchCoolTicks > 0) {
                be.ordinaryLit = false;
                be.soulLit = false;
                be.furnacePressure = 0;
                be.fanComboStage = 0;
                be.fanSurgeTicks = 0;
                be.quenchCoolTicks = 0;
                be.resetBrewState();
                if (level instanceof ServerLevel sl && state.getBlock() instanceof AlchemyFurnaceBlock fb) {
                    fb.setStructureState(sl, pos, state, false, false);
                }
                dirty = true;
            }
            if (dirty) {
                be.syncToClient();
            }
            return;
        }

        // Decoupled strategy environment tick (e.g. Xuanbing 20-tick throttled cold-source scan)
        if (level instanceof ServerLevel sl) {
            dirty |= be.behavior.serverTick(sl, pos, be);
        }

        // Lihuo Crimson-Gold pressure decay, cadence reset, cooling timer & overheat-alarm scorching
        if (level instanceof ServerLevel sl && be.getCauldronType().supportsPressureAndFan()) {
            dirty |= be.tickLihuoPressureAndAlarm(sl, pos);
        }

        if (!sealed && be.isAnyFlameLit()
                && (be.stage == AlchemyStage.MAIN_LOADING || be.stage == AlchemyStage.AUX_TUNING)
                && ((level.getGameTime() + pos.asLong()) & 7L) == 0L) {
            dirty |= be.absorbNearbyItems(level, pos);
        }

        // Stage: MELTING_MAIN (open window, pauses if extinguished without losing mains)
        if (be.stage == AlchemyStage.MELTING_MAIN) {
            if (be.meltedMainCount <= 0 || be.hasNoIngredients()) {
                be.resetTwoStageState();
                dirty = true;
            } else if (be.isAnyFlameLit()) {
                be.meltTicks++;
                if (be.meltTicks >= be.getMeltDurationTicks()) {
                    be.completeMainMelt((ServerLevel) level, pos);
                    return;
                }
                if (be.meltTicks == 1 || be.meltTicks % 5 == 0) {
                    dirty = true;
                }
            }
            if (dirty) {
                be.syncToClient();
            }
            return;
        }

        if (sealed && be.stage == AlchemyStage.CONDENSING && be.isAnyFlameLit() && !be.hasNoIngredients()
                && (!(level instanceof ServerLevel sl) || be.behavior.canContinueCondensing(sl, pos, be))) {
            if (be.turbidLiquid) {
                AlchemyThermalEvaluator.ThermalAssessment thermal = be.evaluateCurrentThermal(AlchemyThermalEvaluator.ThermalState.BALANCED);
                int batchCount = be.getAvailableTurbidBatchCount();
                if (batchCount > 0) {
                    int prevBatch = be.activeBatchCount;
                    be.activeBatchCount = batchCount;
                    be.brewTargetTicks = TURBID_CONDENSE_TICKS;
                    be.auraColor = MedicinalLiquidData.TURBID_COLOR;
                    be.brewProgress++;
                    be.tribulationWarningTicks = 0;
                    TribulationWeatherManager.releaseStormDemand((ServerLevel) level, pos);
                    be.beginCloudFadeIfActive();
                    if (be.brewProgress >= be.brewTargetTicks) {
                        be.finishTurbidCondense((ServerLevel) level, pos, thermal, batchCount);
                        return;
                    }
                    if (be.brewProgress == 1 || prevBatch != batchCount || be.brewProgress % 10 == 0) {
                        dirty = true;
                    }
                } else if (be.brewProgress > 0 || be.activeBatchCount != 0) {
                    be.resetBrewState();
                    dirty = true;
                }
            } else {
                long evalSig = be.computeEvalSignature();
                CachedCondenseEval eval = be.cachedCondenseEval;
                if (eval == null || eval.signature() != evalSig) {
                    eval = be.evaluateCondenseState(level, evalSig);
                    be.cachedCondenseEval = eval;
                }
                if (eval.matched() != null && eval.batchCount() > 0) {
                    MatchedRecipe matched = eval.matched();
                    AlchemyRecipe recipe = matched.holder().value();
                    int prevBatch = be.activeBatchCount;
                    int prevTribLevel = be.activeTribulationLevel;
                    boolean prevEpilogue = be.tribulationEpilogue;
                    int prevWarn = be.tribulationWarningTicks;

                    if (be.activeBatchCount > 0 && eval.batchCount() < be.activeBatchCount && be.brewProgress > 0) {
                        be.brewProgress = (int) ((long) be.brewProgress * eval.batchCount() / be.activeBatchCount);
                    }
                    be.activeBatchCount = eval.batchCount();
                    be.brewTargetTicks = eval.newTarget();
                    be.auraColor = eval.auraColor();
                    be.brewProgress++;

                    TribulationSchedule.TribulationLevel tribLevel = eval.tribLevel();
                    if (tribLevel != TribulationSchedule.TribulationLevel.NONE) {
                        activeTribulationBrew = true;
                        be.activeTribulationLevel = tribLevel.code();
                        be.updateTribulationStormProgress((ServerLevel) level, pos, recipe, eval.projected(), tribLevel);
                        int strikeTick = TribulationSchedule.strikeTickFor(be.brewTargetTicks, tribLevel, be.tribulationStrikesTriggered);
                        if (strikeTick > 0 && be.brewProgress >= strikeTick) {
                            boolean validPlaqueMounted = be.hasValidMountedPlaqueFor(recipe.tier());
                            be.executeTribulationStrike((ServerLevel) level, pos, recipe, eval.aux(), validPlaqueMounted, tribLevel, eval.projected().purity());
                            if (be.integrity <= 0 || be.isRemoved()) {
                                return;
                            }
                        }
                    } else {
                        be.activeTribulationLevel = 0;
                        be.tribulationEpilogue = false;
                        if (be.tribulationWarningTicks > 0) {
                            be.tribulationWarningTicks = 0;
                        }
                        TribulationWeatherManager.releaseStormDemand((ServerLevel) level, pos);
                        be.beginCloudFadeIfActive();
                    }

                    if (be.brewProgress >= be.brewTargetTicks) {
                        boolean validPlaqueMounted = be.hasValidMountedPlaqueFor(recipe.tier());
                        be.finishBatchCondense((ServerLevel) level, pos, matched.holder(), matched.partition(), eval.aux(), eval.thermal(), eval.batchCount(), validPlaqueMounted, matched.deductionImpurityPenalty(), matched.matchMode());
                        return;
                    }
                    if (be.brewProgress == 1
                            || be.brewProgress % 10 == 0
                            || prevBatch != be.activeBatchCount
                            || prevTribLevel != be.activeTribulationLevel
                            || prevEpilogue != be.tribulationEpilogue
                            || (prevWarn == 0) != (be.tribulationWarningTicks == 0)
                            || (be.tribulationWarningTicks > 0 && be.brewProgress % 5 == 0)) {
                        dirty = true;
                    }
                } else if (be.brewProgress > 0 || be.activeBatchCount != 0 || be.tribulationWarningTicks > 0) {
                    be.resetBrewState();
                    dirty = true;
                }
            }
        } else if (be.brewProgress > 0 || be.tribulationWarningTicks > 0) {
            if (be.hasNoIngredients()) {
                be.resetBrewState();
                dirty = true;
            } else if (level.getGameTime() % 6 == 0) {
                be.brewProgress = Math.max(0, be.brewProgress - 1);
                be.tribulationWarningTicks = 0;
                be.gatheringWarnSent = false;
                TribulationWeatherManager.releaseStormDemand((ServerLevel) level, pos);
                if (be.cloudIntensity > 0.0f) {
                    be.cloudIntensity = Math.max(0.0f, be.cloudIntensity - 0.05f);
                    if (be.cloudIntensity <= 0.005f) {
                        be.clearCloudState();
                    }
                }
                dirty = true;
            }
        }

        if (!activeTribulationBrew && be.cloudFadeTicks > 0) {
            be.cloudFadeTicks--;
            be.cloudIntensity = Math.max(0.0f, be.cloudIntensity - (1.0f / CLOUD_FADE_TICKS));
            if (be.cloudFadeTicks <= 0 || be.cloudIntensity <= 0.005f) {
                be.clearCloudState();
                dirty = true;
            } else if (be.cloudFadeTicks % 5 == 0) {
                dirty = true;
            }
        }

        if (dirty) {
            be.syncToClient();
        }
    }

    public static int effectiveTribulationStrikes(AlchemyRecipe recipe, PillQualityData quality) {
        return effectiveTribulationStrikes(recipe, quality, CauldronType.JIUXIAO_THUNDER);
    }

    public static int effectiveTribulationStrikes(AlchemyRecipe recipe, PillQualityData quality, CauldronType cauldronType) {
        return TribulationSchedule.TribulationLevel.fromQuality(quality, cauldronType).totalStrikes();
    }

    /**
     * Fast-forwards active melting or condensing ticks for the creative Time Dial test item.
     */
    public int accelerateForTesting(ServerLevel level, BlockPos pos, int ticks) {
        if (isDisabled() || !isAnyFlameLit() || (stage != AlchemyStage.MELTING_MAIN && stage != AlchemyStage.CONDENSING)) {
            return 0;
        }
        int stepped = 0;
        for (int i = 0; i < ticks; i++) {
            if (isRemoved() || isDisabled() || (stage != AlchemyStage.MELTING_MAIN && stage != AlchemyStage.CONDENSING)) {
                break;
            }
            serverTick(level, pos, getBlockState(), this);
            stepped++;
        }
        return stepped;
    }

    private void updateTribulationStormProgress(ServerLevel level, BlockPos pos, AlchemyRecipe recipe,
                                                PillQualityData quality, TribulationSchedule.TribulationLevel tribLevel) {
        tribulationTier = tribLevel.code() == 3 ? 5 : (tribLevel.code() == 2 ? 4 : 3);
        expectedPurity = quality.purity();
        expectedFlawed = quality.flawed();
        cloudFadeTicks = 0;

        int winStart = TribulationSchedule.windowStartTick(brewTargetTicks, tribLevel);
        int localTick = brewProgress - winStart;
        if (localTick < 0) {
            // Still in pre-climax portion of a very large batch
            cloudIntensity = 0.0f;
            tribulationEpilogue = false;
            gatheringWarnSent = false;
            tribulationWarningTicks = 0;
            TribulationWeatherManager.releaseStormDemand(level, pos);
            return;
        }

        int strikeStart = tribLevel.strikeStartTick();
        int epilogueStart = tribLevel.epilogueStartTick();
        int totalDur = Math.max(1, tribLevel.durationTicks());

        if (localTick >= epilogueStart) {
            // Act 3: Epilogue (clouds part & golden energy pours into cauldron)
            tribulationEpilogue = true;
            tribulationWarningTicks = 0;
            float epiT = Mth.clamp((localTick - epilogueStart) / (float) Math.max(1, totalDur - epilogueStart), 0.0f, 1.0f);
            cloudIntensity = Math.max(0.08f, (1.0f - epiT * 0.85f) * (tribLevel == TribulationSchedule.TribulationLevel.MINOR ? 0.55f : 1.0f));
            TribulationWeatherManager.releaseStormDemand(level, pos);
            if (tribLevel == TribulationSchedule.TribulationLevel.GRAND && localTick == epilogueStart) {
                level.playSound(null, pos, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 1.0f, 1.15f);
            }
            return;
        }

        tribulationEpilogue = false;
        if (tribLevel == TribulationSchedule.TribulationLevel.MINOR) {
            // Act 1 (0..5s) + Act 2 (5..12s): Light rain + 5-block cloud ring
            float t = Mth.clamp(localTick / (float) Math.max(1, strikeStart), 0.0f, 1.0f);
            cloudIntensity = 0.55f * t;
            TribulationWeatherManager.reportStormDemand(level, pos, TribulationWeatherManager.StormDemand.RAIN);
            if (!gatheringWarnSent && localTick >= strikeStart - 40) {
                gatheringWarnSent = true;
                notifyNearbyTribulation(level, pos, "message.aewcys_alchemy.minor_tribulation_gathering");
            }
        } else if (tribLevel == TribulationSchedule.TribulationLevel.MEDIUM) {
            // Act 1 (0..12s): 0..5s rain -> 5..12s full thunderstorm + 10-block purple eye
            if (localTick < 100) {
                cloudIntensity = 0.50f * (localTick / 100.0f);
                TribulationWeatherManager.reportStormDemand(level, pos, TribulationWeatherManager.StormDemand.RAIN);
            } else {
                float t = Mth.clamp((localTick - 100) / (float) Math.max(1, strikeStart - 100), 0.0f, 1.0f);
                cloudIntensity = 0.50f + 0.40f * t;
                TribulationWeatherManager.reportStormDemand(level, pos, TribulationWeatherManager.StormDemand.THUNDER);
                if (!gatheringWarnSent) {
                    gatheringWarnSent = true;
                    notifyNearbyTribulation(level, pos, "message.aewcys_alchemy.medium_tribulation_gathering");
                }
            }
        } else {
            // GRAND (70s): 0..6s heavy rain -> 6..15s black-purple thunderstorm + 20-block grand vortex
            if (localTick < 120) {
                cloudIntensity = 0.60f * (localTick / 120.0f);
                TribulationWeatherManager.reportStormDemand(level, pos, TribulationWeatherManager.StormDemand.RAIN);
            } else {
                float t = Mth.clamp((localTick - 120) / (float) Math.max(1, strikeStart - 120), 0.0f, 1.0f);
                cloudIntensity = 0.60f + 0.40f * t;
                TribulationWeatherManager.reportStormDemand(level, pos, TribulationWeatherManager.StormDemand.THUNDER);
                if (!gatheringWarnSent) {
                    gatheringWarnSent = true;
                    notifyNearbyTribulation(level, pos, "message.aewcys_alchemy.grand_tribulation_gathering");
                }
            }
        }

        int nextStrikeTick = TribulationSchedule.strikeTickFor(brewTargetTicks, tribLevel, tribulationStrikesTriggered);
        if (nextStrikeTick > 0) {
            int ticksUntil = nextStrikeTick - brewProgress;
            int warnWindow = tribLevel == TribulationSchedule.TribulationLevel.GRAND ? 25 : 40;
            tribulationWarningTicks = (ticksUntil > 0 && ticksUntil <= warnWindow) ? (warnWindow - ticksUntil + 1) : 0;
        } else {
            tribulationWarningTicks = 0;
        }
    }

    private void notifyNearbyTribulation(ServerLevel level, BlockPos pos, String key) {
        Vec3 center = pos.getCenter();
        AABB warnBox = AABB.ofSize(center, TRIBULATION_RADIUS * 2.5, TRIBULATION_RADIUS * 2.0, TRIBULATION_RADIUS * 2.5);
        for (Player player : level.getEntitiesOfClass(Player.class, warnBox)) {
            player.displayClientMessage(Component.translatable(key), true);
        }
    }

    private void beginCloudFadeIfActive() {
        if (cloudIntensity > 0.01f && cloudFadeTicks <= 0) {
            cloudFadeTicks = CLOUD_FADE_TICKS;
        }
    }

    private void clearCloudState() {
        tribulationTier = 0;
        activeTribulationLevel = 0;
        tribulationEpilogue = false;
        cloudIntensity = 0.0f;
        cloudFlashTicks = 0;
        cloudFadeTicks = 0;
        expectedPurity = 75;
        expectedFlawed = false;
    }

    private void resetBrewState() {
        brewProgress = 0;
        activeBatchCount = 0;
        tribulationStrikesTriggered = 0;
        tribulationWarningTicks = 0;
        gatheringWarnSent = false;
        if (level instanceof ServerLevel sl) {
            TribulationWeatherManager.releaseStormDemand(sl, worldPosition);
        }
        beginCloudFadeIfActive();
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, AlchemyFurnaceBlockEntity be) {
        if (be.cloudFlashTicks > 0) {
            be.cloudFlashTicks--;
        }
        if (!be.isDisabled() && be.isAnyFlameLit()) {
            if (be.stage == AlchemyStage.MELTING_MAIN && be.meltTicks > 0 && be.meltTicks < be.getMeltDurationTicks() - 1) {
                be.meltTicks++;
            } else if (state.getValue(AlchemyFurnaceBlock.SEALED) && be.stage == AlchemyStage.CONDENSING
                    && be.brewProgress > 0 && be.brewProgress < be.brewTargetTicks - 1 && be.activeBatchCount > 0) {
                be.brewProgress++;
            }
            if (be.fanSurgeTicks > 0) {
                be.fanSurgeTicks--;
            }
            if (be.quenchCoolTicks > 0) {
                be.quenchCoolTicks--;
            }
        }
        if (be.cloudFadeTicks > 0 && be.activeTribulationLevel == 0) {
            be.cloudFadeTicks--;
            be.cloudIntensity = Math.max(0.0f, be.cloudIntensity - (1.0f / CLOUD_FADE_TICKS));
        }

        var rand = level.getRandom();
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.5;
        double cz = pos.getZ() + 0.5;

        // Disabled cauldron heavy warning smoke
        if (be.isDisabled()) {
            if (rand.nextInt(2) == 0) {
                level.addParticle(ParticleTypes.LARGE_SMOKE,
                        cx + (rand.nextDouble() - 0.5) * 0.95,
                        pos.getY() + 0.35 + rand.nextDouble() * 0.75,
                        cz + (rand.nextDouble() - 0.5) * 0.95,
                        0.0, 0.035, 0.0);
            }
            return;
        }

        // Damaged cauldron warning smoke
        if (be.integrity < be.getMaxIntegrity() && rand.nextInt(4) == 0) {
            level.addParticle(ParticleTypes.SMOKE,
                    cx + (rand.nextDouble() - 0.5) * 1.1,
                    pos.getY() + 0.3 + rand.nextDouble() * 0.7,
                    cz + (rand.nextDouble() - 0.5) * 1.1,
                    0.0, 0.02, 0.0);
        }

        // Lihuo Crimson-Gold Cauldron flame-reactive top volcanic mouth, 4 corner braziers, surge & overheat heat-wave particles
        if (be.getCauldronType().isLihuo() && be.isAnyFlameLit()) {
            var flameParticle = (be.soulLit && !be.ordinaryLit)
                    ? ParticleTypes.SOUL_FIRE_FLAME
                    : (be.soulLit && be.ordinaryLit && rand.nextBoolean() ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME);
            // Volcanic mouth rising embers & flame
            if (rand.nextInt(2) == 0 || be.fanSurgeTicks > 0) {
                int count = be.fanSurgeTicks > 0 ? (2 + be.fanComboStage) : 1;
                for (int i = 0; i < count; i++) {
                    level.addParticle(flameParticle,
                            cx + (rand.nextDouble() - 0.5) * 0.55,
                            pos.getY() + 1.48 + rand.nextDouble() * 0.18,
                            cz + (rand.nextDouble() - 0.5) * 0.55,
                            (rand.nextDouble() - 0.5) * 0.015,
                            0.045 + (be.fanSurgeTicks > 0 ? 0.025 * be.fanComboStage : 0.0),
                            (rand.nextDouble() - 0.5) * 0.015);
                }
                if (be.fanSurgeTicks > 0 && rand.nextInt(2) == 0) {
                    level.addParticle(ParticleTypes.LAVA,
                            cx + (rand.nextDouble() - 0.5) * 0.4,
                            pos.getY() + 1.55,
                            cz + (rand.nextDouble() - 0.5) * 0.4,
                            0.0, 0.08, 0.0);
                }
            }
            // 4 diagonal upper corner braziers subtle sparks
            if (rand.nextInt(3) == 0) {
                int corner = rand.nextInt(4);
                double sx = (corner == 0 || corner == 2) ? -1.02 : 1.02;
                double sz = (corner == 0 || corner == 1) ? -1.02 : 1.02;
                level.addParticle(flameParticle,
                        cx + sx + (rand.nextDouble() - 0.5) * 0.12,
                        pos.getY() + 1.18 + rand.nextDouble() * 0.12,
                        cz + sz + (rand.nextDouble() - 0.5) * 0.12,
                        0.0, 0.025, 0.0);
            }
            // Overheat-alarm heat wave ring warning around furnace perimeter
            if (be.isOverheatAlarmActive()) {
                if (rand.nextInt(2) == 0) {
                    double angle = rand.nextDouble() * Math.PI * 2.0;
                    double rad = 1.45 + rand.nextDouble() * 0.85;
                    level.addParticle(ParticleTypes.FLAME,
                            cx + Math.cos(angle) * rad,
                            pos.getY() + 0.15 + rand.nextDouble() * 0.9,
                            cz + Math.sin(angle) * rad,
                            Math.cos(angle) * 0.02, 0.03, Math.sin(angle) * 0.02);
                }
                if (level.getGameTime() % 30 == 0) {
                    level.playLocalSound(cx, cy, cz, SoundEvents.BLAZE_AMBIENT,
                            SoundSource.BLOCKS, 0.25f, 1.35f, false);
                }
            }
        }

        // Xuanbing Cold-Jade Cauldron frost aura snowflakes
        if (be.getCauldronType().isXuanbing() && be.behavior instanceof XuanbingCauldronBehavior xb) {
            if (xb.isColdAuraReady() && rand.nextInt(xb.getColdTier() >= 2 ? 2 : 4) == 0) {
                level.addParticle(ParticleTypes.SNOWFLAKE,
                        cx + (rand.nextDouble() - 0.5) * 2.1,
                        pos.getY() + 0.9 + rand.nextDouble() * 0.9,
                        cz + (rand.nextDouble() - 0.5) * 2.1,
                        (rand.nextDouble() - 0.5) * 0.01, -0.02, (rand.nextDouble() - 0.5) * 0.01);
            }
        }

        // Jiuxiao Thunder-Drawing Cauldron crackling purple sparks & amethyst spire resonance particles
        if (be.getCauldronType().isJiuxiao() && be.isAnyFlameLit()) {
            int effSpires = (be.behavior instanceof JiuxiaoCauldronBehavior jb) ? jb.getEffectiveSpires() : 0;
            if (rand.nextInt(Math.max(1, 3 - Math.min(2, effSpires))) == 0) {
                level.addParticle(ParticleTypes.WITCH,
                        cx + (rand.nextDouble() - 0.5) * 0.65,
                        pos.getY() + 1.55 + rand.nextDouble() * 0.55,
                        cz + (rand.nextDouble() - 0.5) * 0.65,
                        0.0, 0.04, 0.0);
            }
            if (effSpires > 0 && rand.nextInt(3) == 0) {
                level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                        cx + (rand.nextDouble() - 0.5) * 1.1,
                        pos.getY() + 1.35 + rand.nextDouble() * 0.7,
                        cz + (rand.nextDouble() - 0.5) * 1.1,
                        (rand.nextDouble() - 0.5) * 0.05, 0.05, (rand.nextDouble() - 0.5) * 0.05);
            }
        }

        // Tribulation storm clouds, localized rain/wind particles & rolling thunder ambiance
        if (be.cloudIntensity > 0.01f || be.tribulationWarningTicks > 0 || be.cloudFlashTicks > 0) {
            emitTribulationStormAmbiance(level, pos, be);
        }

        // Tribulation pre-strike electric spark warning around the top gourd
        if (be.tribulationWarningTicks > 0) {
            for (int i = 0; i < 2; i++) {
                level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                        cx + (rand.nextDouble() - 0.5) * 1.2,
                        pos.getY() + 1.35 + rand.nextDouble() * 0.85,
                        cz + (rand.nextDouble() - 0.5) * 1.2,
                        (rand.nextDouble() - 0.5) * 0.06, 0.04, (rand.nextDouble() - 0.5) * 0.06);
            }
        }

        if (!be.isAnyFlameLit() && be.outputs.isEmpty()) {
            return;
        }

        if (be.isAnyFlameLit() && rand.nextInt(3) == 0) {
            double sx = cx + (rand.nextDouble() - 0.5) * 1.05;
            double sz = cz + (rand.nextDouble() - 0.5) * 1.05;
            double sy = pos.getY() + 1.35 + rand.nextDouble() * 0.55;
            level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, sx, sy, sz, 0.0, 0.028, 0.0);
        }

        if (be.isAnyFlameLit() && rand.nextInt(2) == 0) {
            double gx = cx + (rand.nextDouble() - 0.5) * 1.35;
            double gy = pos.getY() + 1.2 + rand.nextDouble() * 0.9;
            double gz = cz + (rand.nextDouble() - 0.5) * 1.35;
            if (be.soulLit && rand.nextBoolean()) {
                level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, gx, gy, gz, 0.0, 0.015, 0.0);
            } else {
                level.addParticle(ParticleTypes.END_ROD, gx, gy, gz, 0.0, 0.015, 0.0);
            }
        }

        if (be.isAnyFlameLit() && !be.hasNoIngredients() && be.isThermalEvaluationActive()) {
            emitThermalSensoryParticles(level, pos, state, be);
        }

        if (be.stage == AlchemyStage.MELTING_MAIN && be.isAnyFlameLit() && rand.nextInt(2) == 0) {
            level.addParticle(ParticleTypes.ENCHANT,
                    cx + (rand.nextDouble() - 0.5) * 0.5,
                    cy + 0.05 + rand.nextDouble() * 0.3,
                    cz + (rand.nextDouble() - 0.5) * 0.5,
                    0.0, 0.03, 0.0);
        }

        if (be.stage == AlchemyStage.AUX_TUNING && be.turbidLiquid && rand.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.SMOKE,
                    cx + (rand.nextDouble() - 0.5) * 0.45,
                    cy + 0.1 + rand.nextDouble() * 0.2,
                    cz + (rand.nextDouble() - 0.5) * 0.45,
                    0.0, 0.025, 0.0);
        }

        if (state.getValue(AlchemyFurnaceBlock.SEALED) && be.brewProgress > 0 && rand.nextInt(2) == 0) {
            level.addParticle(ParticleTypes.ENCHANT,
                    cx + (rand.nextDouble() - 0.5) * 0.65,
                    cy + 0.15,
                    cz + (rand.nextDouble() - 0.5) * 0.65,
                    0.0, 0.03, 0.0);
        }
    }

    private static void emitThermalSensoryParticles(Level level, BlockPos pos, BlockState state, AlchemyFurnaceBlockEntity be) {
        var rand = level.getRandom();
        Direction facing = state.getValue(AlchemyFurnaceBlock.FACING);
        double frontX = pos.getX() + 0.5 + facing.getStepX() * 0.65;
        double frontY = pos.getY() + 0.45;
        double frontZ = pos.getZ() + 0.5 + facing.getStepZ() * 0.65;
        long gameTime = level.getGameTime();

        switch (be.getThermalState()) {
            case OVERCOOLED -> {
                // Hard sensory cutoff: downward snowflakes + low frost crackle
                if (rand.nextInt(2) == 0) {
                    level.addParticle(ParticleTypes.SNOWFLAKE,
                            frontX + (rand.nextDouble() - 0.5) * 0.6,
                            frontY + 0.15 + rand.nextDouble() * 0.25,
                            frontZ + (rand.nextDouble() - 0.5) * 0.6,
                            0.0, -0.025, 0.0);
                }
                if (gameTime % 34 == 0) {
                    level.playLocalSound(frontX, frontY, frontZ, SoundEvents.GLASS_HIT,
                            SoundSource.BLOCKS, 0.22f, 0.52f, false);
                }
            }
            case COOL -> {
                if (rand.nextInt(4) == 0) {
                    level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                            frontX + (rand.nextDouble() - 0.5) * 0.5,
                            frontY - 0.05 + rand.nextDouble() * 0.2,
                            frontZ + (rand.nextDouble() - 0.5) * 0.5,
                            0.0, 0.014, 0.0);
                }
            }
            case BALANCED -> {
                if (rand.nextInt(3) == 0) {
                    double ang = (gameTime * 0.14) + rand.nextDouble() * 0.5;
                    level.addParticle(ParticleTypes.END_ROD,
                            pos.getX() + 0.5 + Math.cos(ang) * 0.32,
                            pos.getY() + 0.35 + rand.nextDouble() * 0.25,
                            pos.getZ() + 0.5 + Math.sin(ang) * 0.32,
                            0.0, 0.018, 0.0);
                }
            }
            case WARM -> {
                if (rand.nextInt(4) == 0) {
                    level.addParticle(ParticleTypes.SMALL_FLAME,
                            frontX + (rand.nextDouble() - 0.5) * 0.5,
                            frontY - 0.05 + rand.nextDouble() * 0.2,
                            frontZ + (rand.nextDouble() - 0.5) * 0.5,
                            0.0, 0.018, 0.0);
                }
            }
            case OVERHEATED -> {
                // Hard sensory cutoff: controlled scorch smoke + embers + hiss without obscuring the front window/plaque
                if (rand.nextInt(3) == 0) {
                    level.addParticle(ParticleTypes.SMOKE,
                            frontX + (rand.nextDouble() - 0.5) * 0.45,
                            frontY + 0.12 + rand.nextDouble() * 0.18,
                            frontZ + (rand.nextDouble() - 0.5) * 0.45,
                            0.0, 0.032, 0.0);
                }
                if (rand.nextInt(4) == 0) {
                    level.addParticle(ParticleTypes.LARGE_SMOKE,
                            pos.getX() + 0.5 + (rand.nextDouble() - 0.5) * 0.75,
                            pos.getY() + 1.15 + rand.nextDouble() * 0.25,
                            pos.getZ() + 0.5 + (rand.nextDouble() - 0.5) * 0.75,
                            0.0, 0.045, 0.0);
                }
                if (rand.nextInt(5) == 0) {
                    level.addParticle(ParticleTypes.LAVA,
                            frontX + (rand.nextDouble() - 0.5) * 0.4,
                            frontY + rand.nextDouble() * 0.18,
                            frontZ + (rand.nextDouble() - 0.5) * 0.4,
                            0.0, 0.02, 0.0);
                }
                if (gameTime % 50 == 0) {
                    level.playLocalSound(frontX, frontY, frontZ, SoundEvents.FIRE_EXTINGUISH,
                            SoundSource.BLOCKS, 0.18f, 1.75f, false);
                }
            }
        }
    }

    private static void emitTribulationStormAmbiance(Level level, BlockPos pos, AlchemyFurnaceBlockEntity be) {
        var rand = level.getRandom();
        float intensity = Math.max(be.cloudIntensity, be.tribulationWarningTicks > 0 ? 0.5f : 0.0f);
        if (intensity <= 0.01f) {
            return;
        }

        double cx = pos.getX() + 0.5;
        double cz = pos.getZ() + 0.5;
        float vortexScale = switch (be.getSkyVortexTier()) {
            case 3 -> 1.6f;
            case 2 -> 1.15f;
            default -> 0.8f;
        };

        // Upward-spiraling spirit sparks & static rising from the cauldron gourd toward the high-sky vortex eye
        if (intensity > 0.20f) {
            int sparkCount = intensity > 0.70f ? 2 : 1;
            for (int i = 0; i < sparkCount; i++) {
                double ang = rand.nextDouble() * Math.PI * 2.0;
                double dist = (0.7 + rand.nextDouble() * 1.1) * vortexScale;
                double dx = Math.cos(ang);
                double dz = Math.sin(ang);
                level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                        cx + dx * dist,
                        pos.getY() + 2.3 + rand.nextDouble() * 3.8,
                        cz + dz * dist,
                        -dx * 0.028 - dz * 0.022, 0.14 + intensity * 0.08, -dz * 0.028 + dx * 0.022);
            }
            if (intensity >= 0.60f && rand.nextInt(3) == 0) {
                level.addParticle(ParticleTypes.END_ROD,
                        cx + (rand.nextDouble() - 0.5) * 0.8,
                        pos.getY() + 2.4 + rand.nextDouble() * 2.4,
                        cz + (rand.nextDouble() - 0.5) * 0.8,
                        0.0, 0.18, 0.0);
            }
        }

        // Subtle high-tension static charge hum right before each lightning bolt drops
        long gameTime = level.getGameTime();
        if (be.tribulationWarningTicks > 0 && gameTime % 16 == 0) {
            float urgency = Mth.clamp(1.0f - (be.tribulationWarningTicks / (float) TRIBULATION_WARNING_WINDOW), 0.15f, 1.0f);
            level.playLocalSound(cx, pos.getY() + 2.2, cz, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS,
                    0.18f + 0.24f * urgency, 1.35f + 0.45f * urgency, false);
        }
    }

    private void executeTribulationStrike(ServerLevel level, BlockPos pos, AlchemyRecipe recipe,
                                          AuxiliaryEvaluator.AuxSummary aux, boolean validPlaqueMounted,
                                          TribulationSchedule.TribulationLevel tribLevel, int projectedPurity) {
        int strikeIdx0 = tribulationStrikesTriggered;
        tribulationStrikesTriggered++;
        tribulationWarningTicks = 0;
        cloudFlashTicks = tribLevel == TribulationSchedule.TribulationLevel.GRAND ? 12 : 8;

        List<BlockPos> plainRods = new ArrayList<>();
        List<BlockPos> amethystSpires = new ArrayList<>();
        boolean hasHeavyCanopy = false;
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                for (int dy = -2; dy <= 5; dy++) {
                    BlockPos check = pos.offset(dx, dy, dz);
                    BlockState bs = level.getBlockState(check);
                    if (bs.is(Blocks.LIGHTNING_ROD)) {
                        if (level.getBlockState(check.below()).is(Blocks.AMETHYST_BLOCK)) {
                            amethystSpires.add(check);
                        } else {
                            plainRods.add(check);
                        }
                    }
                    if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1 && dy >= 3 && dy <= 5
                            && (bs.is(Blocks.OBSIDIAN) || bs.is(Blocks.CRYING_OBSIDIAN)
                            || bs.is(Blocks.COPPER_BLOCK) || bs.is(Blocks.CUT_COPPER)
                            || bs.is(Blocks.IRON_BLOCK) || bs.is(Blocks.NETHERITE_BLOCK))) {
                        hasHeavyCanopy = true;
                    }
                }
            }
        }

        int rodCount = Math.min(4, plainRods.size());
        float rawRodShield = switch (rodCount) {
            case 0 -> 0.0f;
            case 1 -> 0.35f;
            case 2 -> 0.62f;
            case 3 -> 0.78f;
            default -> 0.85f;
        };
        float rodShield = Math.min(rawRodShield, behavior.maxVanillaRodShield());
        float canopyShield = hasHeavyCanopy ? 0.10f : 0.0f;
        float auxShield = aux.tribulationReduction();
        float plaqueMult = validPlaqueMounted ? 0.88f : 1.0f;
        float unmountedPenalty = (tribLevel != TribulationSchedule.TribulationLevel.GRAND && recipe.tier() >= 3 && !validPlaqueMounted) ? 4.0f : 0.0f;

        float baseArmorWear = TribulationSchedule.baseStructuralWearFor(tribLevel, strikeIdx0, projectedPurity);
        float baseDamage = TribulationSchedule.baseEntityDamageFor(tribLevel, strikeIdx0);

        float totalMult = (1.0f - rodShield) * (1.0f - canopyShield) * (1.0f - auxShield) * plaqueMult * behavior.tribulationWearMultiplier(this);
        int computedWear = Math.max(1, Math.round((baseArmorWear + unmountedPenalty) * totalMult));
        // Guarantee GRAND single strike never one-shots a freshly repaired full-100 cauldron (leaves >= 8 HP)
        if (tribLevel == TribulationSchedule.TribulationLevel.GRAND) {
            computedWear = Math.min(computedWear, Math.max(1, getMaxIntegrity() - 8));
        }

        // Fire cancellable/mutable Tribulation Strike event for downstream formation/ward/cultivation mods
        AlchemyEvents.CauldronTribulationStrikeEvent strikeEvent = new AlchemyEvents.CauldronTribulationStrikeEvent(
                level, pos, this, tribLevel.code(), tribulationStrikesTriggered, tribLevel.totalStrikes(),
                baseDamage, computedWear
        );
        NeoForge.EVENT_BUS.post(strikeEvent);
        if (strikeEvent.isCanceled()) {
            syncToClient();
            return;
        }

        int structuralWear = strikeEvent.getStructuralWear();
        float effectiveDamage = strikeEvent.getEntityDamage();
        integrity = Math.max(0, integrity - structuralWear);

        // Visual-only bolt striking cauldron crown (plus diverted bolt on plain rods or resonance bolt on amethyst spires)
        spawnVisualLightning(level, Vec3.atBottomCenterOf(pos.above(2)));
        if (rodCount > 0) {
            BlockPos rodPos = plainRods.get((tribulationStrikesTriggered - 1) % plainRods.size());
            spawnVisualLightning(level, Vec3.atBottomCenterOf(rodPos.above()));
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    rodPos.getX() + 0.5, rodPos.getY() + 0.8, rodPos.getZ() + 0.5,
                    16, 0.25, 0.25, 0.25, 0.08);
        }
        if (tribLevel == TribulationSchedule.TribulationLevel.GRAND && !amethystSpires.isEmpty()) {
            BlockPos spirePos = amethystSpires.get((tribulationStrikesTriggered - 1) % amethystSpires.size());
            spawnVisualLightning(level, Vec3.atBottomCenterOf(spirePos.above()));
            level.sendParticles(ParticleTypes.WITCH,
                    spirePos.getX() + 0.5, spirePos.getY() + 0.8, spirePos.getZ() + 0.5,
                    18, 0.3, 0.35, 0.3, 0.06);
        }

        // Range-based catalysis: mature Tier-3 terrestrial herbs near furnace, rods, or thunder spires mutate into Thundervein Vine
        List<BlockPos> allConductors = new ArrayList<>(plainRods.size() + amethystSpires.size());
        allConductors.addAll(plainRods);
        allConductors.addAll(amethystSpires);
        SpiritHerbCatalysisHandler.tryCatalyzeThunderveinVine(level, pos, allConductors);

        float thunderPitch = tribLevel == TribulationSchedule.TribulationLevel.GRAND ? 0.72f : (tribLevel == TribulationSchedule.TribulationLevel.MEDIUM ? 0.85f : 1.0f);
        level.playSound(null, pos, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.BLOCKS, 1.45f, thunderPitch);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                pos.getX() + 0.5, pos.getY() + 1.8, pos.getZ() + 0.5,
                tribLevel == TribulationSchedule.TribulationLevel.GRAND ? 42 : 28, 0.65, 0.5, 0.65, 0.14);
        if (tribLevel == TribulationSchedule.TribulationLevel.GRAND) {
            level.sendParticles(ParticleTypes.WITCH,
                    pos.getX() + 0.5, pos.getY() + 1.3, pos.getZ() + 0.5,
                    28, 0.85, 0.5, 0.85, 0.08);
        }

        // Radiate distance-decaying thunder shock out to 5.0 blocks from cauldron center
        Vec3 center = pos.getCenter();
        float rodDampen = rodCount > 0 ? Math.max(1.0f - behavior.maxVanillaRodShield(), 1.0f - rodCount * 0.14f) : 1.0f;
        AABB box = AABB.ofSize(center, TRIBULATION_RADIUS * 2.0 + 0.5, TRIBULATION_RADIUS * 2.0 + 0.5, TRIBULATION_RADIUS * 2.0 + 0.5);
        List<LivingEntity> nearby = level.getEntitiesOfClass(LivingEntity.class, box);
        for (LivingEntity entity : nearby) {
            double dist = entity.position().distanceTo(center);
            if (dist <= TRIBULATION_RADIUS) {
                float falloff = (float) Math.max(0.0, 1.0 - (dist / TRIBULATION_RADIUS));
                float dmg = effectiveDamage * falloff * rodDampen;
                if (dmg >= 0.5f) {
                    entity.hurt(level.damageSources().lightningBolt(), dmg);
                }
            }
        }

        // Medium Tribulation signature mechanic: 1-2 scatter purple spark arcs splashing at 2.2..4.0 blocks radius
        if (tribLevel == TribulationSchedule.TribulationLevel.MEDIUM) {
            int scatterCount = strikeIdx0 >= 4 ? 2 : 1;
            var rand = level.getRandom();
            for (int s = 0; s < scatterCount; s++) {
                double ang = rand.nextDouble() * Math.PI * 2.0;
                double rad = 2.2 + rand.nextDouble() * 1.8;
                double sx = center.x + Math.cos(ang) * rad;
                double sy = pos.getY() + 0.25;
                double sz = center.z + Math.sin(ang) * rad;
                level.sendParticles(ParticleTypes.WITCH, sx, sy, sz, 14, 0.35, 0.25, 0.35, 0.04);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, sx, sy + 0.2, sz, 12, 0.3, 0.3, 0.3, 0.08);
                AABB scatterBox = new AABB(sx - 1.1, sy - 0.5, sz - 1.1, sx + 1.1, sy + 1.6, sz + 1.1);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, scatterBox)) {
                    e.hurt(level.damageSources().lightningBolt(), 2.5f);
                }
            }
        }

        if (integrity <= 0) {
            shatterCauldron(level, pos);
            return;
        }

        if (integrity <= 40) {
            AABB msgBox = AABB.ofSize(center, 16.0, 10.0, 16.0);
            for (Player p : level.getEntitiesOfClass(Player.class, msgBox)) {
                p.displayClientMessage(Component.translatable("message.aewcys_alchemy.cauldron_damaged", integrity, getMaxIntegrity()), true);
            }
        }
        syncToClient();
    }

    private static void spawnVisualLightning(ServerLevel level, Vec3 at) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(at);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
    }

    public void shatterCauldron(ServerLevel level, BlockPos pos) {
        level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                2.5f, false, Level.ExplosionInteraction.NONE);
        level.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                32, 0.8, 0.8, 0.8, 0.05);

        if (!mountedPlaque.isEmpty()) {
            Block.popResource(level, pos, mountedPlaque.copy());
            mountedPlaque = ItemStack.EMPTY;
        }
        Block.popResource(level, pos, new ItemStack(AewcysAlchemyRegistries.CHARRED_PILL.get(), 2));
        ingredients.clear();
        outputs.clear();
        clearCloudState();
        TribulationWeatherManager.releaseStormDemand(level, pos);

        AABB msgBox = AABB.ofSize(pos.getCenter(), 18.0, 10.0, 18.0);
        for (Player p : level.getEntitiesOfClass(Player.class, msgBox)) {
            p.displayClientMessage(Component.translatable("message.aewcys_alchemy.cauldron_shattered"), true);
        }

        if (getBlockState().getBlock() instanceof AlchemyFurnaceBlock furnaceBlock) {
            Direction facing = getBlockState().getValue(AlchemyFurnaceBlock.FACING);
            for (int part = 0; part < AlchemyFurnaceBlock.PART_COUNT; part++) {
                BlockPos targetPos = furnaceBlock.getPartPos(pos, facing, part);
                if (level.getBlockState(targetPos).is(furnaceBlock)) {
                    level.setBlock(targetPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
    }

    /**
     * Applies non-tribulation structural wear (e.g., thermal overcool/overheat strain).
     * Never shatters the cauldron: reaching 0 integrity disables the cauldron until repaired.
     */
    public void applyNonTribulationWear(ServerLevel level, BlockPos pos, int amount, AlchemyThermalEvaluator.ThermalState cause) {
        if (amount <= 0 || isDisabled()) {
            return;
        }
        integrity = Math.max(0, integrity - amount);
        if (integrity <= 0) {
            disableCauldron(level, pos, cause);
            return;
        }
        if (integrity <= 40) {
            AABB msgBox = AABB.ofSize(pos.getCenter(), 16.0, 10.0, 16.0);
            for (Player p : level.getEntitiesOfClass(Player.class, msgBox)) {
                p.displayClientMessage(Component.translatable("message.aewcys_alchemy.cauldron_damaged", integrity, getMaxIntegrity()), true);
            }
        }
        syncToClient();
    }

    /**
     * Disables the cauldron in-place (integrity = 0) without shattering blocks or destroying items.
     * Players must repair with gold ingot, copper ingot, or brick before lighting, sealing, or loading again.
     */
    public void disableCauldron(ServerLevel level, BlockPos pos, AlchemyThermalEvaluator.ThermalState cause) {
        integrity = 0;
        ordinaryLit = false;
        soulLit = false;
        resetBrewState();
        clearCloudState();
        TribulationWeatherManager.releaseStormDemand(level, pos);

        BlockState state = getBlockState();
        if (state.getBlock() instanceof AlchemyFurnaceBlock furnaceBlock) {
            furnaceBlock.setStructureState(level, pos, state, false, false);
        }

        level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5,
                28, 0.55, 0.45, 0.55, 0.04);
        level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.85f, 0.65f);
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.9f, 0.85f);

        String key = cause == AlchemyThermalEvaluator.ThermalState.OVERCOOLED
                ? "message.aewcys_alchemy.cauldron_disabled_overcooled"
                : cause == AlchemyThermalEvaluator.ThermalState.OVERHEATED
                ? "message.aewcys_alchemy.cauldron_disabled_overheated"
                : "message.aewcys_alchemy.cauldron_disabled";
        AABB msgBox = AABB.ofSize(pos.getCenter(), 18.0, 10.0, 18.0);
        for (Player p : level.getEntitiesOfClass(Player.class, msgBox)) {
            p.displayClientMessage(Component.translatable(key), true);
        }
        syncToClient();
    }

    public void playThermalStateCueIfBalanced(Level level, BlockPos pos) {
        if (level == null || !isAnyFlameLit() || hasNoIngredients() || !isThermalEvaluationActive()) {
            return;
        }
        if (getThermalState() == getProjectedPreferredThermal()) {
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.75f, 1.45f);
        }
    }

    private void resetTwoStageState() {
        stage = outputs.isEmpty() ? AlchemyStage.MAIN_LOADING : AlchemyStage.FINISHED;
        meltTicks = 0;
        meltedMainCount = 0;
        targetBatch = 0;
        projectedActualBatch = 0;
        turbidLiquid = false;
        plaqueReady = false;
        plaqueMainCount = 0;
        lastOperatorUuid = null;
        cachedCondenseEval = null;
        cachedPreviewSignature = Long.MIN_VALUE;
        resetBrewState();
    }

    private int compactMainSlots() {
        List<ItemStack> compacted = new ArrayList<>();
        for (int i = 0; i < MAX_MAIN_SLOTS; i++) {
            ItemStack s = ingredients.get(i);
            if (!s.isEmpty()) {
                compacted.add(s);
            }
            ingredients.set(i, ItemStack.EMPTY);
        }
        for (int i = 0; i < compacted.size(); i++) {
            ingredients.set(i, compacted.get(i));
        }
        return compacted.size();
    }

    private int computeMainMinCount(int mainCount) {
        int min = Integer.MAX_VALUE;
        int limit = Math.min(mainCount, INGREDIENT_SLOTS);
        for (int i = 0; i < limit; i++) {
            ItemStack s = ingredients.get(i);
            if (!s.isEmpty()) {
                min = Math.min(min, s.getCount());
            }
        }
        return min == Integer.MAX_VALUE ? 0 : min;
    }

    public int computeCurrentActualBatch() {
        if (targetBatch <= 0) {
            return 0;
        }
        int actual = targetBatch;
        for (int i = meltedMainCount; i < INGREDIENT_SLOTS; i++) {
            ItemStack s = ingredients.get(i);
            if (!s.isEmpty()) {
                actual = Math.min(actual, s.getCount());
            }
        }
        return Math.max(0, actual);
    }

    private void completeMainMelt(ServerLevel level, BlockPos pos) {
        Optional<RecipeHolder<AlchemyRecipe>> matchedMain = findExplicitMainRecipe(level);
        if (matchedMain.isPresent()) {
            List<ItemStack> explicitMains = new ArrayList<>();
            int mainLimit = Math.min(meltedMainCount, MAX_MAIN_SLOTS);
            for (int i = 0; i < mainLimit; i++) {
                ItemStack s = ingredients.get(i);
                if (!s.isEmpty()) {
                    explicitMains.add(s);
                }
            }
            if (getCauldronType().charsColdOrDelicate() && isColdOrDelicateMain(explicitMains)) {
                turbidLiquid = true;
                auraColor = MedicinalLiquidData.TURBID_COLOR;
                meltTicks = getMeltDurationTicks();
                stage = AlchemyStage.AUX_TUNING;
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0f, 0.58f);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 0.85, pos.getZ() + 0.5,
                        24, 0.4, 0.3, 0.4, 0.05);
                level.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5,
                        10, 0.3, 0.2, 0.3, 0.04);
                AABB msgBox = AABB.ofSize(pos.getCenter(), 14.0, 8.0, 14.0);
                for (Player p : level.getEntitiesOfClass(Player.class, msgBox)) {
                    p.displayClientMessage(Component.translatable("message.aewcys_alchemy.lihuo_charred_delicate"), true);
                }
                applyNonTribulationWear(level, pos, 15, AlchemyThermalEvaluator.ThermalState.OVERHEATED);
                return;
            }
            turbidLiquid = false;
            auraColor = matchedMain.get().value().auraColor();
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.85f, 1.25f);
            level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    16, 0.3, 0.2, 0.3, 0.04);
        } else {
            turbidLiquid = true;
            auraColor = MedicinalLiquidData.TURBID_COLOR;
            level.playSound(null, pos, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, SoundSource.BLOCKS, 0.85f, 0.65f);
            level.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    14, 0.3, 0.2, 0.3, 0.02);

            List<ItemStack> explicitMains = new ArrayList<>();
            int mainLimit = Math.min(meltedMainCount, MAX_MAIN_SLOTS);
            for (int i = 0; i < mainLimit; i++) {
                ItemStack s = ingredients.get(i);
                if (!s.isEmpty()) {
                    explicitMains.add(s);
                }
            }
            List<AlchemyRecipe> allRecipes = level.getRecipeManager()
                    .getAllRecipesFor(AewcysAlchemyRegistries.ALCHEMY_RECIPE_TYPE.get())
                    .stream()
                    .map(RecipeHolder::value)
                    .toList();
            AlchemyRecipe.TurbidDiagnosis diag = AlchemyRecipe.diagnoseFailedMains(allRecipes, explicitMains);
            AABB msgBox = AABB.ofSize(pos.getCenter(), 12.0, 8.0, 12.0);
            for (Player p : level.getEntitiesOfClass(Player.class, msgBox)) {
                p.displayClientMessage(Component.translatable(diag.translationKey()), true);
            }
        }
        meltTicks = getMeltDurationTicks();
        stage = AlchemyStage.AUX_TUNING;
        syncToClient();
    }

    public boolean tryStartMainMelt(Player player) {
        if (isDisabled()) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.cauldron_disabled_repair_first"), true);
            return false;
        }
        if (stage != AlchemyStage.MAIN_LOADING) {
            return false;
        }
        if (!isAnyFlameLit()) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.ignite_before_melt"), true);
            return false;
        }
        if (level instanceof ServerLevel sl) {
            Optional<Component> blocked = behavior.validateCanStartMelt(sl, worldPosition, this);
            if (blocked.isPresent()) {
                player.displayClientMessage(blocked.get(), true);
                syncToClient();
                return false;
            }
        }
        int count;
        if (plaqueMainCount > 0 && hasFilledMainPrefix(plaqueMainCount)) {
            // Preserve plaque main/aux partition so any pre-loaded aux items stay in [meltedMainCount .. 6]
            count = plaqueMainCount;
        } else {
            count = compactMainSlots();
        }
        if (count <= 0) {
            return false;
        }
        meltedMainCount = count;
        lastOperatorUuid = player.getUUID();
        targetBatch = Math.min(getCauldronType().maxBatch(), computeMainMinCount(count));
        meltTicks = 0;
        turbidLiquid = false;
        plaqueReady = false;
        plaqueMainCount = 0;
        stage = AlchemyStage.MELTING_MAIN;
        if (level != null) {
            level.playSound(null, worldPosition, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 0.8f, 1.15f);
        }
        player.displayClientMessage(Component.translatable("message.aewcys_alchemy.melting_started", targetBatch), true);
        syncToClient();
        return true;
    }

    private boolean hasFilledMainPrefix(int prefixLen) {
        if (prefixLen <= 0 || prefixLen > MAX_MAIN_SLOTS) {
            return false;
        }
        for (int i = 0; i < prefixLen; i++) {
            if (ingredients.get(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private boolean hasNonEmptyInRange(int startInclusive, int endExclusive) {
        int start = Math.max(0, startInclusive);
        int end = Math.min(INGREDIENT_SLOTS, endExclusive);
        for (int i = start; i < end; i++) {
            if (!ingredients.get(i).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public boolean tryStartCondensingFromPlaque(Player player) {
        if (isDisabled()) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.cauldron_disabled_repair_first"), true);
            return false;
        }
        if (stage != AlchemyStage.MAIN_LOADING || !plaqueReady) {
            return false;
        }
        if (!isAnyFlameLit()) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.ignite_before_condense"), true);
            return false;
        }
        if (level instanceof ServerLevel sl) {
            Optional<Component> blocked = behavior.validateCanStartCondensing(sl, worldPosition, this);
            if (blocked.isPresent()) {
                player.displayClientMessage(blocked.get(), true);
                syncToClient();
                return false;
            }
        }
        if (level == null) {
            return false;
        }
        int resolvedMains = plaqueMainCount;
        if (resolvedMains <= 0) {
            Optional<MatchedRecipe> bestOpt = findBestRecipe(level);
            if (bestOpt.isEmpty()) {
                plaqueReady = false;
                return false;
            }
            resolvedMains = bestOpt.get().partition().mainStacks().size();
        }
        meltedMainCount = Math.min(MAX_MAIN_SLOTS, resolvedMains);
        Optional<MatchedRecipe> matchedOpt = findPartitionedRecipe(level);
        if (matchedOpt.isEmpty()) {
            matchedOpt = findBestRecipe(level);
        }
        if (matchedOpt.isPresent()) {
            AlchemyRecipe recipe = matchedOpt.get().holder().value();
            if (!recipe.flameRequirement().matches(ordinaryLit, soulLit)) {
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.need_flame_to_condense",
                        Component.translatable(recipe.flameRequirement().translationKey())), true);
                meltedMainCount = 0;
                return false;
            }
            auraColor = recipe.auraColor();
        }
        targetBatch = computeMainMinCount(meltedMainCount);
        lastOperatorUuid = player.getUUID();
        turbidLiquid = false;
        meltTicks = getMeltDurationTicks();
        stage = AlchemyStage.CONDENSING;
        lastOperatorUuid = player.getUUID();
        syncToClient();
        return true;
    }

    public boolean tryStartCondensingFromAux(Player player) {
        if (isDisabled()) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.cauldron_disabled_repair_first"), true);
            return false;
        }
        if (stage != AlchemyStage.AUX_TUNING) {
            return false;
        }
        if (!isAnyFlameLit()) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.ignite_before_condense"), true);
            return false;
        }
        if (level instanceof ServerLevel sl) {
            Optional<Component> blocked = behavior.validateCanStartCondensing(sl, worldPosition, this);
            if (blocked.isPresent()) {
                player.displayClientMessage(blocked.get(), true);
                syncToClient();
                return false;
            }
        }
        if (!turbidLiquid && level != null) {
            Optional<MatchedRecipe> matchedOpt = findPartitionedRecipe(level);
            if (matchedOpt.isPresent()) {
                AlchemyRecipe recipe = matchedOpt.get().holder().value();
                if (!recipe.flameRequirement().matches(ordinaryLit, soulLit)) {
                    player.displayClientMessage(Component.translatable("message.aewcys_alchemy.need_flame_to_condense",
                            Component.translatable(recipe.flameRequirement().translationKey())), true);
                    return false;
                }
            }
        }
        int actual = computeCurrentActualBatch();
        if (actual <= 0) {
            return false;
        }
        stage = AlchemyStage.CONDENSING;
        lastOperatorUuid = player.getUUID();
        syncToClient();
        if (actual < targetBatch) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.batch_reduced_warning", actual, targetBatch), true);
        }
        return true;
    }

    public void onUnsealedByPlayer() {
        if (stage == AlchemyStage.CONDENSING) {
            if (plaqueReady) {
                stage = AlchemyStage.MAIN_LOADING;
                meltedMainCount = 0;
                meltTicks = 0;
            } else if (meltedMainCount > 0) {
                stage = AlchemyStage.AUX_TUNING;
            } else {
                stage = AlchemyStage.MAIN_LOADING;
            }
        } else if (stage == AlchemyStage.FINISHED && outputs.isEmpty()) {
            stage = AlchemyStage.MAIN_LOADING;
        }
        syncToClient();
    }

    public boolean canWashLiquid() {
        if (stage == AlchemyStage.AUX_TUNING) {
            return true;
        }
        if (stage == AlchemyStage.MELTING_MAIN && !isAnyFlameLit()) {
            return true;
        }
        return isDisabled() && meltedMainCount > 0;
    }

    public boolean tryWashChamber(Player player) {
        if (!canWashLiquid()) {
            return false;
        }
        for (int i = 0; i < INGREDIENT_SLOTS; i++) {
            ingredients.set(i, ItemStack.EMPTY);
        }
        resetTwoStageState();
        if (level != null) {
            level.playSound(null, worldPosition, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.85f, 1.15f);
            if (level instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.SPLASH,
                        worldPosition.getX() + 0.5, worldPosition.getY() + 0.55, worldPosition.getZ() + 0.5,
                        22, 0.35, 0.25, 0.35, 0.08);
                sl.sendParticles(ParticleTypes.CLOUD,
                        worldPosition.getX() + 0.5, worldPosition.getY() + 0.6, worldPosition.getZ() + 0.5,
                        12, 0.3, 0.2, 0.3, 0.03);
            }
        }
        player.displayClientMessage(Component.translatable("message.aewcys_alchemy.chamber_washed"), true);
        syncToClient();
        return true;
    }

    public boolean tryScoopLiquidToBottle(ItemStack glassBottleStack, Player player) {
        if (isDisabled() || stage != AlchemyStage.AUX_TUNING || meltedMainCount <= 0 || targetBatch <= 0) {
            return false;
        }
        List<String> mainIds = new ArrayList<>();
        for (int i = 0; i < meltedMainCount; i++) {
            ItemStack main = ingredients.get(i);
            if (!main.isEmpty()) {
                mainIds.add(BuiltInRegistries.ITEM.getKey(main.getItem()).toString());
            }
        }
        if (mainIds.isEmpty()) {
            return false;
        }
        MedicinalLiquidData data = new MedicinalLiquidData(
                turbidLiquid,
                mainIds,
                targetBatch,
                turbidLiquid ? MedicinalLiquidData.TURBID_COLOR : auraColor,
                turbidLiquid ? 0 : projectedTier
        );

        // Safely return any unmelted aux items before clearing the chamber
        for (int i = meltedMainCount; i < INGREDIENT_SLOTS; i++) {
            ItemStack aux = ingredients.get(i);
            if (!aux.isEmpty()) {
                giveOrDrop(player, aux.copy());
            }
        }
        for (int i = 0; i < INGREDIENT_SLOTS; i++) {
            ingredients.set(i, ItemStack.EMPTY);
        }
        resetTwoStageState();

        if (!player.getAbilities().instabuild) {
            glassBottleStack.shrink(1);
        }
        giveOrDrop(player, MedicinalLiquidBottleItem.createFilled(data));

        if (level != null) {
            level.playSound(null, worldPosition, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.9f, 1.1f);
        }
        player.displayClientMessage(Component.translatable(
                data.turbid() ? "message.aewcys_alchemy.scooped_turbid_liquid" : "message.aewcys_alchemy.scooped_liquid",
                data.batchCount()), true);
        syncToClient();
        return true;
    }

    public boolean tryPourLiquidFromBottle(ItemStack liquidBottleStack, Player player) {
        if (isDisabled()) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.cauldron_disabled_repair_first"), true);
            return false;
        }
        if (stage == AlchemyStage.FINISHED && outputs.isEmpty()) {
            stage = AlchemyStage.MAIN_LOADING;
        }
        if (stage != AlchemyStage.MAIN_LOADING || !hasNoIngredients() || !outputs.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.empty_cauldron_to_pour"), true);
            return false;
        }
        MedicinalLiquidData data = MedicinalLiquidBottleItem.getLiquidData(liquidBottleStack);
        if (!data.isValid() || data.mainIngredientIds().size() > MAX_MAIN_SLOTS) {
            return false;
        }
        List<ItemStack> restoredMains = new ArrayList<>();
        for (String id : data.mainIngredientIds()) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            Item item = rl != null ? BuiltInRegistries.ITEM.get(rl) : Items.AIR;
            if (item == Items.AIR) {
                return false;
            }
            restoredMains.add(new ItemStack(item, Math.min(64, data.batchCount())));
        }
        // Prevent smuggling cold/delicate liquid bottles into Lihuo Crimson Cauldron to bypass melt charring
        if (getCauldronType().charsColdOrDelicate() && !data.turbid() && isColdOrDelicateMain(restoredMains)) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.lihuo_reject_cold_liquid"), true);
            return false;
        }
        for (int i = 0; i < restoredMains.size(); i++) {
            ingredients.set(i, restoredMains.get(i));
        }
        meltedMainCount = restoredMains.size();
        targetBatch = Math.min(64, data.batchCount());
        turbidLiquid = data.turbid();
        auraColor = data.auraColor();
        meltTicks = getMeltDurationTicks();
        plaqueReady = false;
        plaqueMainCount = 0;
        stage = AlchemyStage.AUX_TUNING;

        if (!player.getAbilities().instabuild) {
            liquidBottleStack.shrink(1);
            giveOrDrop(player, new ItemStack(Items.GLASS_BOTTLE));
        }
        if (level != null) {
            level.playSound(null, worldPosition, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.9f, 1.0f);
        }
        player.displayClientMessage(Component.translatable("message.aewcys_alchemy.poured_liquid", targetBatch), true);
        syncToClient();
        return true;
    }

    public boolean tryRepair(ItemStack stack, Player player) {
        int maxInt = getMaxIntegrity();
        if (integrity >= maxInt) {
            return false;
        }
        int heal = 0;
        if (stack.is(Items.GOLD_INGOT)) {
            heal = 45;
        } else if (stack.is(Items.COPPER_INGOT)) {
            heal = 25;
        } else if (stack.is(Items.BRICK)) {
            heal = 15;
        }
        if (heal <= 0) {
            return false;
        }
        integrity = Math.min(maxInt, integrity + heal);
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        if (level != null) {
            level.playSound(null, worldPosition, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.7f, 1.3f);
            if (level instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.WAX_ON, worldPosition.getX() + 0.5, worldPosition.getY() + 0.6,
                        worldPosition.getZ() + 0.5, 14, 0.5, 0.4, 0.5, 0.05);
            }
        }
        player.displayClientMessage(Component.translatable("message.aewcys_alchemy.cauldron_repaired", integrity, maxInt), true);
        syncToClient();
        return true;
    }

    /**
     * Ticks Lihuo furnace pressure decay, rhythm combo expiry, cooling quench countdown,
     * and overheat-alarm proximity scorching (only active when pressure >= 70 or thermal state is OVERHEATED).
     */
    private boolean tickLihuoPressureAndAlarm(ServerLevel level, BlockPos pos) {
        boolean dirty = false;
        long now = level.getGameTime();

        if (fanSurgeTicks > 0) {
            fanSurgeTicks--;
            if (fanSurgeTicks == 0 || fanSurgeTicks % 10 == 0) {
                dirty = true;
            }
        }
        if (quenchCoolTicks > 0) {
            quenchCoolTicks--;
            if (quenchCoolTicks == 0 || quenchCoolTicks % 20 == 0) {
                dirty = true;
            }
        }
        if (fanComboStage > 0 && (now - lastFanGameTime) > FAN_OPTIMAL_MAX_TICKS) {
            fanComboStage = 0;
            dirty = true;
        }
        if (furnacePressure > 0 && now % 4 == 0) {
            int oldP = furnacePressure;
            int decay = isAnyFlameLit() ? 1 : 2;
            furnacePressure = Math.max(0, furnacePressure - decay);
            if (furnacePressure == 0
                    || furnacePressure % 8 == 0
                    || (oldP >= 60) != (furnacePressure >= 60)
                    || (oldP >= PRESSURE_DANGER_THRESHOLD) != (furnacePressure >= PRESSURE_DANGER_THRESHOLD)
                    || (oldP >= 85) != (furnacePressure >= 85)) {
                dirty = true;
            }
        }

        // Overheat-alarm proximity scorching: safe under normal ignition, scorches only during danger pressure or OVERHEATED
        if (isOverheatAlarmActive() && now % 20 == 0) {
            Vec3 center = pos.getCenter();
            AABB heatBox = AABB.ofSize(center, 5.6, 3.6, 5.6);
            boolean scorchedAny = false;
            for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, heatBox)) {
                if (!entity.isAlive() || entity.fireImmune() || entity.hasEffect(MobEffects.FIRE_RESISTANCE)) {
                    continue;
                }
                if (entity instanceof Player p && (p.isCreative() || p.isSpectator())) {
                    continue;
                }
                if (entity.position().distanceToSqr(center) <= 2.8 * 2.8) {
                    entity.hurt(level.damageSources().onFire(), 1.0f);
                    entity.igniteForSeconds(2.0f);
                    scorchedAny = true;
                    if (entity instanceof Player p) {
                        p.displayClientMessage(Component.translatable("message.aewcys_alchemy.lihuo_heatwave_scorch"), true);
                    }
                }
            }
            if (scorchedAny) {
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.55f, 1.45f);
                level.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 0.75, pos.getZ() + 0.5,
                        8, 0.9, 0.35, 0.9, 0.04);
            }
        }
        return dirty;
    }

    /**
     * Rhythm-based Palm Fan bellows stoking for Lihuo Crimson-Gold Cauldron:
     * - 2.0s < x < 4.0s: optimal cadence, escalates 2% -> 4% -> 6% -> 8%, rising pitch & flame burst, moderate pressure rise.
     * - x <= 2.0s: too fast rapid fanning, does not escalate combo, surges furnace pressure sharply toward overheat alarm.
     * - x > 4.0s (or first stroke): resets cadence to 2% (never resets total brew progress), mild pressure rise.
     */
    public boolean tryFanWithPalmFan(ItemStack fanStack, Player player, InteractionHand hand) {
        if (level == null || level.isClientSide()) {
            return false;
        }
        if (!getCauldronType().supportsPressureAndFan()) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.palm_fan_lihuo_only"), true);
            return false;
        }
        if (isDisabled()) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.cauldron_disabled_repair_first"), true);
            return false;
        }
        if (!isAnyFlameLit()) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.palm_fan_need_flame"), true);
            return false;
        }
        boolean melting = stage == AlchemyStage.MELTING_MAIN && meltedMainCount > 0;
        boolean condensing = stage == AlchemyStage.CONDENSING && getBlockState().getValue(AlchemyFurnaceBlock.SEALED) && !hasNoIngredients();
        if (!melting && !condensing) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.palm_fan_need_active_brew"), true);
            return false;
        }

        long now = level.getGameTime();
        long delta = lastFanGameTime >= 0 ? (now - lastFanGameTime) : Long.MAX_VALUE;

        int pressureGain;
        float soundPitch;
        String msgKey;
        boolean tooFast = false;

        if (delta > FAN_OPTIMAL_MAX_TICKS) {
            // Cadence start or gap > 4.0s -> reset progressive stage back to 2% without touching brew progress
            fanComboStage = 1;
            pressureGain = 8;
            soundPitch = 0.92f;
            msgKey = "message.aewcys_alchemy.palm_fan_start";
        } else if (delta > FAN_OPTIMAL_MIN_TICKS) {
            // Optimal rhythm: 2.0s < x < 4.0s -> escalate +2% up to 8%, rising pitch & particles, mild-to-rising pressure
            fanComboStage = Math.min(4, Math.max(1, fanComboStage) + 1);
            pressureGain = 6 + fanComboStage * 4; // +10 / +14 / +18 / +22
            soundPitch = 0.95f + (fanComboStage - 1) * 0.16f; // 0.95 -> 1.11 -> 1.27 -> 1.43
            msgKey = "message.aewcys_alchemy.palm_fan_optimal";
        } else {
            // Rapid fan: x <= 2.0s -> no combo escalation, sharp pressure spike toward overheat alarm
            fanComboStage = Math.max(1, fanComboStage);
            pressureGain = 34 + fanComboStage * 4;
            soundPitch = 1.65f;
            tooFast = true;
            msgKey = "message.aewcys_alchemy.palm_fan_too_fast";
        }

        int boostPercent = fanComboStage * 2;
        if (melting) {
            int meltDur = getMeltDurationTicks();
            int add = Math.max(1, Math.round(meltDur * (boostPercent / 100.0f)));
            meltTicks = Math.min(meltDur - 1, meltTicks + add);
        } else {
            int target = Math.max(1, brewTargetTicks);
            int add = Math.max(1, Math.round(target * (boostPercent / 100.0f)));
            brewProgress = Math.min(target - 1, brewProgress + add);
        }

        furnacePressure = Math.min(100, furnacePressure + pressureGain);
        lastFanGameTime = now;
        fanSurgeTicks = 18 + fanComboStage * 6;
        fanStack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));

        if (level instanceof ServerLevel sl) {
            var flameType = (soulLit && !ordinaryLit) ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME;
            int flameCount = tooFast ? 30 : (10 + fanComboStage * 9);
            double cx = worldPosition.getX() + 0.5;
            double cy = worldPosition.getY() + 1.5;
            double cz = worldPosition.getZ() + 0.5;
            sl.sendParticles(flameType, cx, cy, cz, flameCount, 0.38, 0.25 + fanComboStage * 0.08, 0.38, 0.06 + fanComboStage * 0.015);
            if (fanComboStage >= 2 || tooFast) {
                sl.sendParticles(ParticleTypes.LAVA, cx, cy + 0.1, cz,
                        tooFast ? 14 : (3 * fanComboStage), 0.32, 0.25, 0.32, 0.05);
            }
            if (tooFast) {
                sl.sendParticles(ParticleTypes.LARGE_SMOKE, cx, cy, cz, 12, 0.45, 0.25, 0.45, 0.04);
                sl.playSound(null, worldPosition, SoundEvents.BLAZE_SHOOT, SoundSource.BLOCKS, 0.85f, 1.55f);
                sl.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6f, 1.4f);
            } else {
                sl.playSound(null, worldPosition, SoundEvents.GHAST_SHOOT, SoundSource.BLOCKS, 0.38f + fanComboStage * 0.06f, soundPitch);
                sl.playSound(null, worldPosition, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.45f + fanComboStage * 0.08f, soundPitch);
            }
        }

        player.displayClientMessage(Component.translatable(msgKey, boostPercent, furnacePressure), true);
        syncToClient();
        return true;
    }

    /**
     * Applies snowball / ice cold quench to the Lihuo furnace body to vent pressure and grant a 12s -1 thermal buffer.
     */
    public boolean tryCoolQuench(ItemStack stack, Player player) {
        if (level == null || level.isClientSide() || isDisabled()) {
            return false;
        }
        if (!isAnyFlameLit() && furnacePressure <= 0) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.not_lit"), true);
            return false;
        }
        int pressureDrop = stack.is(Items.BLUE_ICE) ? 75 : (stack.is(Items.PACKED_ICE) ? 60 : 45);
        furnacePressure = Math.max(0, furnacePressure - pressureDrop);
        quenchCoolTicks = QUENCH_COOL_DURATION_TICKS;
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        if (level instanceof ServerLevel sl) {
            sl.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.9f, 1.2f);
            sl.sendParticles(ParticleTypes.CLOUD, worldPosition.getX() + 0.5, worldPosition.getY() + 0.95,
                    worldPosition.getZ() + 0.5, 22, 0.6, 0.4, 0.6, 0.04);
            sl.sendParticles(ParticleTypes.SNOWFLAKE, worldPosition.getX() + 0.5, worldPosition.getY() + 0.85,
                    worldPosition.getZ() + 0.5, 14, 0.55, 0.35, 0.55, 0.02);
        }
        player.displayClientMessage(Component.translatable("message.aewcys_alchemy.lihuo_quenched", furnacePressure), true);
        syncToClient();
        return true;
    }

    private boolean absorbNearbyItems(Level level, BlockPos pos) {
        if (isDisabled() || (stage != AlchemyStage.MAIN_LOADING && stage != AlchemyStage.AUX_TUNING)) {
            return false;
        }
        AABB box = new AABB(pos.getX() - 0.6, pos.getY() - 0.3, pos.getZ() - 0.6,
                pos.getX() + 1.6, pos.getY() + 1.1, pos.getZ() + 1.6);
        List<ItemEntity> entities = level.getEntitiesOfClass(ItemEntity.class, box, e -> !e.getItem().isEmpty() && e.isAlive());
        for (ItemEntity itemEntity : entities) {
            ItemStack stack = itemEntity.getItem();
            if (AewcysAlchemyDataMaps.getHerbProperties(stack) == null) {
                continue;
            }
            if (stage == AlchemyStage.MAIN_LOADING) {
                boolean duplicateBlocked = false;
                for (int i = 0; i < MAX_MAIN_SLOTS; i++) {
                    ItemStack existing = ingredients.get(i);
                    if (!existing.isEmpty() && existing.is(stack.getItem())
                            && (!ItemStack.isSameItemSameComponents(existing, stack) || existing.getCount() >= existing.getMaxStackSize())) {
                        duplicateBlocked = true;
                        break;
                    }
                }
                if (duplicateBlocked) {
                    continue;
                }
            }
            int maxMove = stack.getCount();
            if (stage == AlchemyStage.MAIN_LOADING) {
                for (int i = 0; i < MAX_MAIN_SLOTS; i++) {
                    ItemStack existing = ingredients.get(i);
                    if (!existing.isEmpty() && existing.is(stack.getItem())) {
                        maxMove = Math.min(maxMove, Math.max(0, existing.getMaxStackSize() - existing.getCount()));
                        break;
                    }
                }
            }
            if (maxMove <= 0) {
                continue;
            }
            int moved = stage == AlchemyStage.MAIN_LOADING
                    ? insertRangeUpTo(stack, maxMove, 0, MAX_MAIN_SLOTS, 64)
                    : insertRangeUpTo(stack, maxMove, meltedMainCount, INGREDIENT_SLOTS, Math.max(1, targetBatch));
            if (moved > 0) {
                if (stage == AlchemyStage.MAIN_LOADING) {
                    plaqueReady = false;
                }
                if (stack.isEmpty()) {
                    itemEntity.discard();
                } else {
                    itemEntity.setItem(stack);
                }
                level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.6f, 1.2f);
                return true;
            }
        }
        return false;
    }

    public boolean igniteOrdinary() {
        if (isDisabled() || ordinaryLit) {
            return false;
        }
        ordinaryLit = true;
        if (level instanceof ServerLevel serverLevel) {
            behavior.refreshImmediate(serverLevel, worldPosition, this);
            serverLevel.sendParticles(ParticleTypes.FLAME,
                    worldPosition.getX() + 0.35, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5,
                    14, 0.2, 0.2, 0.2, 0.03);
        }
        syncToClient();
        return true;
    }

    public boolean igniteSoul() {
        if (isDisabled() || soulLit) {
            return false;
        }
        soulLit = true;
        if (level instanceof ServerLevel serverLevel) {
            behavior.refreshImmediate(serverLevel, worldPosition, this);
            serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    worldPosition.getX() + 0.65, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5,
                    14, 0.2, 0.2, 0.2, 0.03);
        }
        syncToClient();
        return true;
    }

    public boolean extinguishAll(Level level, BlockPos pos) {
        if (!isAnyFlameLit()) {
            return false;
        }
        ordinaryLit = false;
        soulLit = false;
        resetBrewState();
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.CLOUD,
                    pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5,
                    18, 0.35, 0.25, 0.35, 0.04);
        }
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.8f, 1.0f);
        syncToClient();
        return true;
    }

    public boolean tryInsertIngredient(ItemStack stack, Player player, int maxToInsert) {
        if (isDisabled()) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.cauldron_disabled_repair_first"), true);
            return false;
        }
        if (stage == AlchemyStage.FINISHED && outputs.isEmpty()) {
            stage = AlchemyStage.MAIN_LOADING;
        }
        if (stage == AlchemyStage.MELTING_MAIN) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.melting_in_progress"), true);
            return false;
        }
        if (stage == AlchemyStage.CONDENSING) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.unseal_before_insert"), true);
            return false;
        }
        if (stage == AlchemyStage.FINISHED) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.harvest_before_insert"), true);
            return false;
        }

        if (AewcysAlchemyDataMaps.getHerbProperties(stack) == null) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.spirit_herbs_only"), true);
            return false;
        }

        int requested = Math.min(maxToInsert, stack.getCount());
        ItemStack probe = stack.copyWithCount(requested);
        ItemStack unlockSample = stack.copyWithCount(1);

        int inserted;
        if (stage == AlchemyStage.MAIN_LOADING) {
            // Prevent splitting two different maturities OR overflowing a duplicate herb into a 2nd main slot
            boolean hasPreloadedAux = plaqueMainCount > 0 && hasNonEmptyInRange(plaqueMainCount, INGREDIENT_SLOTS);
            if (!hasPreloadedAux) {
                int checkLimit = plaqueMainCount > 0 ? plaqueMainCount : MAX_MAIN_SLOTS;
                for (int i = 0; i < checkLimit; i++) {
                    ItemStack existing = ingredients.get(i);
                    if (!existing.isEmpty() && existing.is(probe.getItem())) {
                        if (!ItemStack.isSameItemSameComponents(existing, probe)) {
                            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.main_maturity_mismatch"), true);
                            return false;
                        }
                        int room = Math.max(0, existing.getMaxStackSize() - existing.getCount());
                        if (room <= 0) {
                            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.main_duplicate_herb_blocked"), true);
                            return false;
                        }
                        requested = Math.min(requested, room);
                        probe.setCount(requested);
                        break;
                    }
                }
            }
            int startInclusive = hasPreloadedAux ? plaqueMainCount : 0;
            int endExclusive = hasPreloadedAux ? INGREDIENT_SLOTS : MAX_MAIN_SLOTS;
            inserted = insertRangeUpTo(probe, requested, startInclusive, endExclusive, 64);
            if (inserted <= 0) {
                String msgKey = hasPreloadedAux
                        ? "message.aewcys_alchemy.chamber_full"
                        : "message.aewcys_alchemy.main_slots_full";
                player.displayClientMessage(Component.translatable(msgKey), true);
                return false;
            }
            if (!hasPreloadedAux) {
                plaqueMainCount = 0;
            }
        } else {
            // AUX_TUNING: insert strictly into aux partition [meltedMainCount .. 6]
            // Shift+Right-Click (maxToInsert > 1) auto-caps cleanly at targetBatch without spilling across extra slots
            int cap = Math.max(1, targetBatch);
            int auxRequested = requested;
            int perSlotCap = 64;
            if (maxToInsert > 1) {
                int existingSame = 0;
                for (int i = meltedMainCount; i < INGREDIENT_SLOTS; i++) {
                    ItemStack slot = ingredients.get(i);
                    if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, probe)) {
                        existingSame = slot.getCount();
                        break;
                    }
                }
                auxRequested = Math.min(requested, Math.max(0, cap - existingSame));
                perSlotCap = cap;
            }
            if (auxRequested <= 0) {
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.aux_batch_cap_reached", cap), true);
                return false;
            }
            ItemStack auxProbe = stack.copyWithCount(auxRequested);
            inserted = insertRangeUpTo(auxProbe, auxRequested, meltedMainCount, INGREDIENT_SLOTS, perSlotCap);
            if (inserted <= 0) {
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.chamber_full"), true);
                return false;
            }
        }

        if (!player.getAbilities().instabuild) {
            stack.shrink(inserted);
        }
        lastOperatorUuid = player.getUUID();
        if (level != null) {
            level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8f, 1.15f);
        }
        // Channel B: immediate player-triggered herb identification upon inserting into an ignited cauldron
        if (isAnyFlameLit()) {
            HerbIdentificationHandler.unlockFromCauldron(player, unlockSample);
        }
        syncToClient();
        playThermalStateCueIfBalanced(level, worldPosition);
        return true;
    }

    private int insertUpTo(ItemStack source, int maxCount) {
        return insertRangeUpTo(source, maxCount, 0, INGREDIENT_SLOTS, 64);
    }

    private int insertRangeUpTo(ItemStack source, int maxCount, int startSlot, int endSlotExclusive, int perSlotCap) {
        int remainingToTake = Math.min(maxCount, source.getCount());
        int totalMoved = 0;
        int effectiveMax = Math.min(source.getMaxStackSize(), Math.max(1, perSlotCap));

        for (int i = startSlot; i < endSlotExclusive && remainingToTake > 0; i++) {
            ItemStack slot = ingredients.get(i);
            if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, source) && slot.getCount() < effectiveMax) {
                int space = effectiveMax - slot.getCount();
                int move = Math.min(space, remainingToTake);
                slot.grow(move);
                source.shrink(move);
                remainingToTake -= move;
                totalMoved += move;
            }
        }

        for (int i = startSlot; i < endSlotExclusive && remainingToTake > 0; i++) {
            if (ingredients.get(i).isEmpty()) {
                int move = Math.min(effectiveMax, remainingToTake);
                ingredients.set(i, source.split(move));
                remainingToTake -= move;
                totalMoved += move;
                resetBrewState();
            }
        }
        return totalMoved;
    }

    public boolean tryExtractSingle(Player player) {
        if (!outputs.isEmpty()) {
            int lastIdx = outputs.size() - 1;
            ItemStack stack = outputs.get(lastIdx);
            ItemStack single = stack.split(1);
            if (stack.isEmpty()) {
                outputs.remove(lastIdx);
            }
            if (outputs.isEmpty()) {
                clearLastBrewSnapshot();
                if (stage == AlchemyStage.FINISHED) {
                    stage = AlchemyStage.MAIN_LOADING;
                }
            }
            giveOrDrop(player, single);
            if (level != null) {
                level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.85f, 1.35f);
            }
            syncToClient();
            return true;
        }

        if (stage == AlchemyStage.MELTING_MAIN) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.melting_in_progress"), true);
            return false;
        }

        // In AUX_TUNING, melted mains [0 .. meltedMainCount-1] are irreversible — only extract aux slots
        int minSlot = stage == AlchemyStage.AUX_TUNING ? meltedMainCount : 0;
        for (int i = INGREDIENT_SLOTS - 1; i >= minSlot; i--) {
            ItemStack slot = ingredients.get(i);
            if (!slot.isEmpty()) {
                ItemStack single = slot.split(1);
                if (slot.isEmpty()) {
                    resetBrewState();
                }
                if (stage == AlchemyStage.MAIN_LOADING) {
                    plaqueReady = false;
                    if (plaqueMainCount > 0 && i < plaqueMainCount && slot.isEmpty()) {
                        plaqueMainCount = 0;
                    }
                }
                giveOrDrop(player, single);
                if (level != null) {
                    level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.7f, 1.0f);
                }
                syncToClient();
                return true;
            }
        }
        return false;
    }

    public boolean tryHarvestToBottle(ItemStack bottleStack, Player player) {
        if (outputs.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.no_pills_ready"), true);
            return false;
        }
        PillBottleContents current = bottleStack.getOrDefault(AewcysAlchemyRegistries.PILL_BOTTLE_CONTENTS.get(), PillBottleContents.EMPTY);
        PillBottleContents.InsertResult result = current.insertAll(outputs);
        if (result.insertedCount() <= 0) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.bottle_full"), true);
            return false;
        }

        bottleStack.set(AewcysAlchemyRegistries.PILL_BOTTLE_CONTENTS.get(), result.updated());
        outputs.clear();
        outputs.addAll(result.leftovers());
        if (outputs.isEmpty()) {
            clearLastBrewSnapshot();
            if (stage == AlchemyStage.FINISHED) {
                stage = AlchemyStage.MAIN_LOADING;
            }
        }

        if (level != null) {
            level.playSound(null, worldPosition, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.BLOCKS, 0.9f, 1.4f);
        }
        player.displayClientMessage(Component.translatable("message.aewcys_alchemy.harvested_to_bottle",
                result.insertedCount(), result.updated().totalCount(), MAX_OUTPUT_PILLS), true);
        syncToClient();
        return true;
    }

    public boolean tryInscribePlaque(ItemStack plaqueStack, Player player) {
        if (!(plaqueStack.getItem() instanceof RecipePlaqueItem plaqueItem)) {
            return false;
        }
        if (outputs.isEmpty() || lastBrewResultId.isBlank()) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.no_pills_to_inscribe"), true);
            return false;
        }
        if (plaqueItem.getTier() < lastBrewTier) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.plaque_tier_too_low", lastBrewTier, plaqueItem.getTier()), true);
            return false;
        }

        AlchemyPlaqueData inscribed = new AlchemyPlaqueData(
                true,
                plaqueItem.getTier(),
                lastBrewRecipeId,
                lastBrewResultId,
                List.copyOf(lastBrewIngredientIds),
                lastBrewOrdFlame,
                lastBrewSoulFlame,
                lastBrewPurity,
                lastBrewTribulation,
                lastBrewMainCount
        );

        ItemStack outPlaque;
        if (plaqueStack.getCount() == 1 && !player.getAbilities().instabuild) {
            plaqueStack.set(AewcysAlchemyRegistries.ALCHEMY_PLAQUE_DATA.get(), inscribed);
            outPlaque = plaqueStack;
        } else {
            outPlaque = new ItemStack(plaqueItem, 1);
            outPlaque.set(AewcysAlchemyRegistries.ALCHEMY_PLAQUE_DATA.get(), inscribed);
            if (!player.getAbilities().instabuild) {
                plaqueStack.shrink(1);
            }
            giveOrDrop(player, outPlaque);
        }

        if (level != null) {
            level.playSound(null, worldPosition, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 0.9f, 1.3f);
            if (level instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.ENCHANT, worldPosition.getX() + 0.5, worldPosition.getY() + 0.85,
                        worldPosition.getZ() + 0.5, 22, 0.4, 0.3, 0.4, 0.15);
            }
        }
        player.displayClientMessage(Component.translatable("message.aewcys_alchemy.plaque_inscribed", outPlaque.getHoverName()), true);
        return true;
    }

    public boolean tryMountPlaque(ItemStack plaqueStack, Player player) {
        if (!(plaqueStack.getItem() instanceof RecipePlaqueItem plaqueItem)) {
            return false;
        }
        AlchemyPlaqueData data = plaqueItem.getPlaqueData(plaqueStack);
        if (!data.recorded()) {
            return false;
        }

        ItemStack previous = mountedPlaque.copy();
        mountedPlaque = plaqueStack.copyWithCount(1);
        if (!player.getAbilities().instabuild) {
            plaqueStack.shrink(1);
        }
        if (!previous.isEmpty()) {
            giveOrDrop(player, previous);
        }

        if (level != null) {
            level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_PLACE, SoundSource.BLOCKS, 0.9f, 1.15f);
        }
        player.displayClientMessage(Component.translatable("message.aewcys_alchemy.plaque_mounted", mountedPlaque.getHoverName()), true);
        syncToClient();
        return true;
    }

    public boolean tryUnmountPlaque(Player player) {
        if (mountedPlaque.isEmpty()) {
            return false;
        }
        giveOrDrop(player, mountedPlaque.copy());
        mountedPlaque = ItemStack.EMPTY;
        plaqueReady = false;
        plaqueMainCount = 0;
        if (level != null) {
            level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.8f, 1.0f);
        }
        player.displayClientMessage(Component.translatable("message.aewcys_alchemy.plaque_unmounted"), true);
        syncToClient();
        return true;
    }

    public boolean tryOneClickLoadFromPlaque(Player player, boolean fullStack) {
        if (mountedPlaque.isEmpty() || !(mountedPlaque.getItem() instanceof RecipePlaqueItem plaqueItem)) {
            return false;
        }
        AlchemyPlaqueData data = plaqueItem.getPlaqueData(mountedPlaque);
        if (!data.recorded() || data.ingredientIds().isEmpty()) {
            return false;
        }

        if (isDisabled()) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.cauldron_disabled_repair_first"), true);
            return false;
        }
        if (stage == AlchemyStage.FINISHED && meltedMainCount == 0) {
            stage = AlchemyStage.MAIN_LOADING;
        }
        if (getBlockState().getValue(AlchemyFurnaceBlock.SEALED)) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.unseal_before_insert"), true);
            return false;
        }
        if (!isAnyFlameLit()) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.ignite_before_insert"), true);
            return false;
        }
        if ((data.ordinaryFlame() && !ordinaryLit) || (data.soulFlame() && !soulLit)) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.plaque_flame_missing"), true);
            return false;
        }

        int totalRecorded = data.ingredientIds().size();
        int rawMainCount = data.mainCount() > 0
                ? Math.min(totalRecorded, Math.min(MAX_MAIN_SLOTS, data.mainCount()))
                : Math.min(totalRecorded, MAX_MAIN_SLOTS);

        if (stage == AlchemyStage.MAIN_LOADING) {
            List<String> mainIds = data.ingredientIds().subList(0, rawMainCount);
            int actualSets = loadPlaqueIngredientSlice(player, mainIds, 0, MAX_MAIN_SLOTS, 64, fullStack, false);
            if (actualSets <= 0) {
                return false;
            }
            // Only main ingredients are loaded during MAIN_LOADING; auxiliaries wait until AUX_TUNING
            plaqueReady = false;
            int distinctMains = countDistinctValidItems(mainIds);
            plaqueMainCount = Math.min(MAX_MAIN_SLOTS, Math.max(1, distinctMains));
            lastOperatorUuid = player.getUUID();

            if (level != null) {
                level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.9f, 1.25f);
            }
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.plaque_loaded_main_sets", actualSets), true);
            if (isAnyFlameLit()) {
                HerbIdentificationHandler.unlockAllFromCauldron(player, ingredients);
            }
            syncToClient();
            playThermalStateCueIfBalanced(level, worldPosition);
            return true;
        }

        if (stage == AlchemyStage.AUX_TUNING) {
            if (turbidLiquid) {
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.plaque_load_turbid_blocked"), true);
                return false;
            }
            if (rawMainCount >= totalRecorded) {
                player.displayClientMessage(Component.translatable("message.aewcys_alchemy.plaque_no_aux_recorded"), true);
                return false;
            }
            List<String> auxIds = data.ingredientIds().subList(rawMainCount, totalRecorded);
            int auxStartSlot = Mth.clamp(meltedMainCount, 1, INGREDIENT_SLOTS - 1);
            int batchTarget = Math.max(1, targetBatch);
            int actualSets = loadPlaqueIngredientSlice(player, auxIds, auxStartSlot, INGREDIENT_SLOTS, batchTarget, fullStack, true);
            if (actualSets <= 0) {
                return false;
            }
            lastOperatorUuid = player.getUUID();

            if (level != null) {
                level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.9f, 1.35f);
            }
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.plaque_loaded_aux_sets", actualSets), true);
            if (isAnyFlameLit()) {
                HerbIdentificationHandler.unlockAllFromCauldron(player, ingredients);
            }
            syncToClient();
            playThermalStateCueIfBalanced(level, worldPosition);
            return true;
        }

        if (stage == AlchemyStage.MELTING_MAIN) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.melting_in_progress"), true);
        } else {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.plaque_load_wrong_stage"), true);
        }
        return false;
    }

    private int loadPlaqueIngredientSlice(Player player, List<String> itemIds,
                                          int startSlot, int endSlotExclusive,
                                          int targetCapPerItem, boolean fullStack, boolean isAuxPhase) {
        if (itemIds.isEmpty()) {
            return 0;
        }
        Map<Item, Integer> neededPerSet = new LinkedHashMap<>();
        for (String id : itemIds) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            Item item = rl != null ? BuiltInRegistries.ITEM.get(rl) : Items.AIR;
            if (item == Items.AIR) {
                return 0;
            }
            neededPerSet.merge(item, 1, Integer::sum);
        }

        int emptySlots = 0;
        for (int i = startSlot; i < endSlotExclusive; i++) {
            if (ingredients.get(i).isEmpty()) {
                emptySlots++;
            }
        }

        int maxSetsByChamber = targetCapPerItem;
        int neededNewSlots = 0;
        boolean alreadyAtBatchCap = isAuxPhase;
        for (Map.Entry<Item, Integer> entry : neededPerSet.entrySet()) {
            Item item = entry.getKey();
            int perSet = entry.getValue();
            int existingCount = 0;
            boolean hasExisting = false;
            for (int i = startSlot; i < endSlotExclusive; i++) {
                ItemStack slot = ingredients.get(i);
                if (!slot.isEmpty() && slot.is(item)) {
                    existingCount += slot.getCount();
                    hasExisting = true;
                }
            }
            if (!hasExisting) {
                neededNewSlots++;
            }
            int perSlotRemaining = Math.max(0, 64 - existingCount);
            int targetRemaining = isAuxPhase
                    ? Math.max(0, perSet * targetCapPerItem - existingCount)
                    : perSlotRemaining;
            if (targetRemaining > 0) {
                alreadyAtBatchCap = false;
            }
            int cap = Math.min(perSlotRemaining, targetRemaining);
            maxSetsByChamber = Math.min(maxSetsByChamber, cap / perSet);
        }
        if (isAuxPhase && alreadyAtBatchCap) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.plaque_aux_already_full", targetCapPerItem), true);
            return 0;
        }
        if (neededNewSlots > emptySlots || maxSetsByChamber <= 0) {
            player.displayClientMessage(Component.translatable("message.aewcys_alchemy.chamber_full"), true);
            return 0;
        }

        int actualSets = fullStack ? maxSetsByChamber : Math.min(1, maxSetsByChamber);
        boolean isCreative = player.isCreative() || player.getAbilities().instabuild;
        if (!isCreative) {
            String missingKey = isAuxPhase
                    ? "message.aewcys_alchemy.missing_aux_for_plaque"
                    : "message.aewcys_alchemy.missing_ingredient_for_plaque";
            for (Map.Entry<Item, Integer> entry : neededPerSet.entrySet()) {
                Item item = entry.getKey();
                int perSet = entry.getValue();
                // Plaque 1-click loading strictly pulls MATURE (1.0x) stacks only: never steals Century or sneaks Damaged herbs
                int inInv = ContainerHelper.clearOrCountMatchingItems(
                        player.getInventory(),
                        s -> s.is(item) && HerbMaturityData.getTier(s) == HerbMaturityData.Tier.MATURE,
                        0, true);
                if (inInv < perSet) {
                    player.displayClientMessage(Component.translatable(missingKey, item.getDescription()), true);
                    return 0;
                }
                actualSets = Math.min(actualSets, inInv / perSet);
            }
        }
        if (actualSets <= 0) {
            return 0;
        }

        for (Map.Entry<Item, Integer> entry : neededPerSet.entrySet()) {
            Item item = entry.getKey();
            int totalMove = entry.getValue() * actualSets;
            if (!isCreative) {
                ContainerHelper.clearOrCountMatchingItems(
                        player.getInventory(),
                        s -> s.is(item) && HerbMaturityData.getTier(s) == HerbMaturityData.Tier.MATURE,
                        totalMove, false);
            }
            insertRangeUpTo(new ItemStack(item, totalMove), totalMove, startSlot, endSlotExclusive, 64);
        }
        return actualSets;
    }

    private static int countDistinctValidItems(List<String> itemIds) {
        java.util.Set<Item> seen = new java.util.HashSet<>();
        for (String id : itemIds) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            Item item = rl != null ? BuiltInRegistries.ITEM.get(rl) : Items.AIR;
            if (item != Items.AIR) {
                seen.add(item);
            }
        }
        return seen.size();
    }

    private void giveOrDrop(Player player, ItemStack stack) {
        if (!player.addItem(stack)) {
            player.drop(stack, false);
        }
    }

    private ItemStack buildPillTemplate(ItemStack baseItem, PillQualityData quality) {
        ItemStack result = baseItem.copy();
        result.set(AewcysAlchemyRegistries.PILL_QUALITY.get(), quality.quantizedForStacking());
        return result;
    }

    public boolean isXuanbingOvercooledShift(AlchemyThermalEvaluator.ThermalAssessment thermal) {
        return getCauldronType().isXuanbing()
                && thermal != null
                && thermal.state() == AlchemyThermalEvaluator.ThermalState.OVERCOOLED
                && thermal.isFatalFailure();
    }

    /**
     * Checks whether at least one valid non-toxic catalyst (药引) has been placed in the Phase-2 aux slots.
     */
    public boolean hasValidAuxCatalyst() {
        if (meltedMainCount <= 0) {
            return false;
        }
        List<ItemStack> auxStacks = new ArrayList<>();
        for (int i = meltedMainCount; i < INGREDIENT_SLOTS; i++) {
            ItemStack s = ingredients.get(i);
            if (!s.isEmpty()) {
                auxStacks.add(s);
            }
        }
        return AuxiliaryEvaluator.evaluate(auxStacks, ordinaryLit, soulLit).hasValidCatalyst();
    }

    /**
     * When Xuanbing Cold-Jade Cauldron overcools a Warm/Hot/Blazing recipe by >= 2 thermal steps,
     * finds the nearest cold-leaning (OVERCOOLED or COOL) recipe matching tier, potency, and traits
     * to produce as a discounted cold-stagnation pill instead of burning to ash.
     */
    private RecipeHolder<AlchemyRecipe> findNearestColdShiftRecipe(Level level, RecipeHolder<AlchemyRecipe> original,
                                                                   List<ItemStack> mainStacks) {
        AlchemyRecipe orig = original.value();
        float origPot = orig.totalRequiredTraitPotency();
        java.util.Set<com.aewcys.alchemy.api.HerbTrait> mainTraits = java.util.EnumSet.noneOf(com.aewcys.alchemy.api.HerbTrait.class);
        for (ItemStack s : mainStacks) {
            HerbProperties props = AewcysAlchemyDataMaps.getHerbProperties(s);
            if (props != null) {
                props.primaryTrait().ifPresent(mainTraits::add);
                props.secondaryTrait().ifPresent(mainTraits::add);
            }
        }
        RecipeHolder<AlchemyRecipe> best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (RecipeHolder<AlchemyRecipe> holder : level.getRecipeManager().getAllRecipesFor(AewcysAlchemyRegistries.ALCHEMY_RECIPE_TYPE.get())) {
            AlchemyRecipe cand = holder.value();
            if (cand.preferredThermal() != AlchemyThermalEvaluator.ThermalState.OVERCOOLED
                    && cand.preferredThermal() != AlchemyThermalEvaluator.ThermalState.COOL) {
                continue;
            }
            int tierDiff = Math.abs(cand.tier() - orig.tier());
            double potDiff = Math.abs(cand.totalRequiredTraitPotency() - origPot) / Math.max(1.0, origPot);
            int sharedTraits = 0;
            for (AlchemyRecipe.TraitRequirement req : cand.traitRequirements()) {
                if (mainTraits.contains(req.trait())) {
                    sharedTraits++;
                }
            }
            double score = tierDiff * 100.0 + potDiff * 10.0 - sharedTraits * 2.5
                    + (cand.preferredThermal() == AlchemyThermalEvaluator.ThermalState.OVERCOOLED ? -0.5 : 0.0);
            if (score < bestScore) {
                bestScore = score;
                best = holder;
            }
        }
        return best != null ? best : original;
    }

    private PillQualityData currentQuality(AlchemyRecipe recipe, List<ItemStack> mainStacks,
                                           AuxiliaryEvaluator.AuxSummary aux,
                                           AlchemyThermalEvaluator.ThermalAssessment thermal, boolean validPlaqueMounted,
                                           int deductionImpurityPenalty, AlchemyRecipe.MatchMode matchMode,
                                           boolean requireCatalyst) {
        if (requireCatalyst && !aux.hasValidCatalyst()) {
            return PillQualityData.BURNED;
        }
        boolean coldShift = isXuanbingOvercooledShift(thermal);
        if (thermal.isFatalFailure() && !coldShift) {
            return PillQualityData.BURNED;
        }
        if (coldShift) {
            if (aux.ruinedByImpurity()) {
                return PillQualityData.BURNED;
            }
            int shiftedPurity = Mth.clamp(45 + Math.max(0, aux.purityDelta() / 2), 40, 55);
            return new PillQualityData(shiftedPurity, false, false, PillQualityData.COLD_SHIFT_DISCOUNT);
        }

        int base = AewcysAlchemyConfig.BASE_PURITY.getAsInt();
        base += behavior.adjustThermalPurityDelta(thermal);
        int rawMaturity = AuxiliaryEvaluator.evaluateMainMaturityPurity(mainStacks);
        base += behavior.adjustMainMaturityPurity(mainStacks, rawMaturity);
        if (matchMode == AlchemyRecipe.MatchMode.EXACT) {
            base += AlchemyRecipe.ANCIENT_FORMULA_PURITY_BONUS;
        }
        if (recipe.hasFiveElementResonance(ingredients)) {
            base += AlchemyRecipe.FIVE_ELEMENT_RESONANCE_BONUS;
        }
        base += PillQualityData.PillTier.fromLevel(recipe.tier()).tierDifficultyPenalty();
        if (validPlaqueMounted) {
            base += mountedPlaquePurityBonus();
        }
        CauldronType type = getCauldronType();
        if (type.yangPurityBonus() > 0
                && !turbidLiquid
                && computeMainThermalSum(mainStacks) >= 0
                && (thermal.state() == AlchemyThermalEvaluator.ThermalState.BALANCED
                || thermal.state() == AlchemyThermalEvaluator.ThermalState.WARM)) {
            base += type.yangPurityBonus();
        }
        base += behavior.bonusStabilizationPurity(mainStacks, thermal);
        base += aux.purityDelta();
        base -= Math.max(0, deductionImpurityPenalty);
        base += behavior.bonusThunderQuenchPurity(recipe.tier(), base);
        if (thermal.isOneStepOff()) {
            // 1-step thermal offset caps quality at REFINED (90) and cannot trigger tribulation
            base = Math.min(base, PillQualityData.QualityTier.REFINED.maxPurity());
        }
        return behavior.finalizePillQuality(base, aux.ruinedByImpurity(), mainStacks, ingredients, this);
    }

    private int countRemainingCapacityFor(ItemStack sample) {
        if (sample.isEmpty()) {
            return 0;
        }
        int maxStack = Math.max(1, sample.getMaxStackSize());
        int space = 0;
        for (ItemStack existing : outputs) {
            if (ItemStack.isSameItemSameComponents(existing, sample) && existing.getCount() < maxStack) {
                space += maxStack - existing.getCount();
            }
        }
        space += Math.max(0, MAX_OUTPUT_SLOTS - outputs.size()) * maxStack;
        return space;
    }

    private int getAvailableTurbidBatchCount() {
        int actual = computeCurrentActualBatch();
        if (actual <= 0) {
            return 0;
        }
        ItemStack sample = new ItemStack(AewcysAlchemyRegistries.CHARRED_PILL.get());
        int capacity = countRemainingCapacityFor(sample);
        return Math.min(actual, capacity);
    }

    private int getAvailableBatchCount(AlchemyRecipe recipe, List<ItemStack> mainStacks, AuxiliaryEvaluator.AuxSummary aux,
                                       AlchemyThermalEvaluator.ThermalAssessment thermal, RegistryAccess registries,
                                       int deductionImpurityPenalty, AlchemyRecipe.MatchMode matchMode) {
        int minIng;
        if (targetBatch > 0 && meltedMainCount > 0) {
            minIng = computeCurrentActualBatch();
        } else {
            minIng = Integer.MAX_VALUE;
            for (ItemStack stack : ingredients) {
                if (!stack.isEmpty()) {
                    minIng = Math.min(minIng, stack.getCount());
                }
            }
            if (minIng == Integer.MAX_VALUE) {
                minIng = 0;
            }
        }
        if (minIng <= 0) {
            return 0;
        }
        boolean validPlaque = hasValidMountedPlaqueFor(recipe.tier());
        PillQualityData quality = currentQuality(recipe, mainStacks, aux, thermal, validPlaque, deductionImpurityPenalty, matchMode, stage != AlchemyStage.MAIN_LOADING);
        ItemStack sample = quality.flawed()
                ? new ItemStack(AewcysAlchemyRegistries.CHARRED_PILL.get())
                : buildPillTemplate(recipe.assemble(new AlchemyRecipeInput(ingredients), registries), quality);
        int perBatch = Math.max(1, sample.getCount());
        int capacity = countRemainingCapacityFor(sample);
        int maxByOutput = capacity / perBatch;
        return Math.min(Math.min(minIng, maxByOutput), getCauldronType().maxBatch());
    }

    public Optional<BatchPreview> previewBatch() {
        if (level == null || isDisabled() || !isAnyFlameLit() || hasNoIngredients()) {
            return Optional.empty();
        }
        if (turbidLiquid) {
            int batchCount = getAvailableTurbidBatchCount();
            if (batchCount <= 0) {
                return Optional.empty();
            }
            return Optional.of(new BatchPreview(batchCount, batchCount, TURBID_CONDENSE_TICKS, 0, 0, false));
        }
        Optional<MatchedRecipe> matchedOpt = findPartitionedRecipe(level);
        if (matchedOpt.isEmpty()) {
            return Optional.empty();
        }
        MatchedRecipe matched = matchedOpt.get();
        AlchemyRecipe recipe = matched.holder().value();
        if (!recipe.flameRequirement().matches(ordinaryLit, soulLit)) {
            return Optional.empty();
        }
        AuxiliaryEvaluator.AuxSummary aux = AuxiliaryEvaluator.evaluate(matched.partition().auxStacks(), ordinaryLit, soulLit);
        AlchemyThermalEvaluator.ThermalAssessment thermal = evaluateCurrentThermal(recipe.preferredThermal());
        int batchCount = getAvailableBatchCount(recipe, matched.partition().mainStacks(), aux, thermal, level.registryAccess(), matched.deductionImpurityPenalty(), matched.matchMode());
        if (batchCount <= 0) {
            return Optional.empty();
        }
        boolean validPlaque = hasValidMountedPlaqueFor(recipe.tier());
        PillQualityData projected = currentQuality(recipe, matched.partition().mainStacks(), aux, thermal, validPlaque, matched.deductionImpurityPenalty(), matched.matchMode(), stage != AlchemyStage.MAIN_LOADING);
        float plaqueSpeed = validPlaque ? 0.90f : 1.0f;
        CauldronType type = getCauldronType();
        int effectiveBase = Math.max(12, Math.round(recipe.brewTicks() * aux.speedMultiplier() * plaqueSpeed * behavior.effectiveBrewTimeMultiplier(this)));
        int outputPerBatch = Math.max(1, recipe.result().getCount());
        int cauldronBatchBonus = (type.batchBonusDivisor() > 0 && batchCount >= type.batchBonusDivisor() && !projected.flawed())
                ? (batchCount / type.batchBonusDivisor())
                : 0;
        TribulationSchedule.TribulationLevel tribLevel = TribulationSchedule.TribulationLevel.fromQuality(projected, type);
        int baseBatchTicks = computeBatchTargetTicks(effectiveBase, batchCount, type.maxBatchDiscount());
        int totalTicks = TribulationSchedule.adjustBrewTargetTicks(baseBatchTicks, tribLevel);
        int discountPercent = computeDiscountPercent(batchCount, type.maxBatchDiscount());
        return Optional.of(new BatchPreview(batchCount, batchCount * outputPerBatch + cauldronBatchBonus, totalTicks, discountPercent,
                recipe.tier(), tribLevel != TribulationSchedule.TribulationLevel.NONE));
    }

    private void finishTurbidCondense(ServerLevel level, BlockPos pos,
                                      AlchemyThermalEvaluator.ThermalAssessment thermal, int batchCount) {
        int rem = batchCount;
        while (rem > 0) {
            int chunk = Math.min(64, rem);
            addOutputOrDrop(level, pos, new ItemStack(AewcysAlchemyRegistries.CHARRED_PILL.get(), chunk));
            rem -= chunk;
        }
        // Turbid waste never creates a plaque inscription snapshot
        clearLastBrewSnapshot();
        refundExcessAuxAndClearChamber(level, pos, batchCount);
        resetTwoStageState();
        stage = outputs.isEmpty() ? AlchemyStage.MAIN_LOADING : AlchemyStage.FINISHED;

        level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5,
                22, 0.35, 0.3, 0.35, 0.04);
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.9f, 0.7f);
        int wear = effectiveThermalWear(thermal);
        if (wear > 0) {
            applyNonTribulationWear(level, pos, wear, thermal.state());
            return;
        }
        syncToClient();
    }

    private void finishBatchCondense(ServerLevel level, BlockPos pos, RecipeHolder<AlchemyRecipe> recipeHolder,
                                     AlchemyRecipe.MatchPartition partition, AuxiliaryEvaluator.AuxSummary aux,
                                     AlchemyThermalEvaluator.ThermalAssessment thermal,
                                     int batchCount, boolean validPlaqueMounted, int deductionImpurityPenalty,
                                     AlchemyRecipe.MatchMode matchMode) {
        AlchemyRecipe recipe = recipeHolder.value();
        boolean coldShift = isXuanbingOvercooledShift(thermal);
        PillQualityData quality = currentQuality(recipe, partition.mainStacks(), aux, thermal, validPlaqueMounted, deductionImpurityPenalty, matchMode, true);

        if (quality.flawed()) {
            int rem = batchCount;
            while (rem > 0) {
                int chunk = Math.min(64, rem);
                addOutputOrDrop(level, pos, new ItemStack(AewcysAlchemyRegistries.CHARRED_PILL.get(), chunk));
                rem -= chunk;
            }
            clearLastBrewSnapshot();
            refundExcessAuxAndClearChamber(level, pos, batchCount);
            resetTwoStageState();
            stage = outputs.isEmpty() ? AlchemyStage.MAIN_LOADING : AlchemyStage.FINISHED;

            level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5,
                    20, 0.35, 0.3, 0.35, 0.04);
            level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.9f, 0.7f);
            int flawedWear = effectiveThermalWear(thermal);
            if (flawedWear > 0) {
                applyNonTribulationWear(level, pos, flawedWear, thermal.state());
                return;
            }
            syncToClient();
            return;
        }

        // Xuanbing Cold-Jade overcooled exception: shift to nearest cold-leaning pill with discounted efficacy
        RecipeHolder<AlchemyRecipe> effectiveHolder = coldShift
                ? findNearestColdShiftRecipe(level, recipeHolder, partition.mainStacks())
                : recipeHolder;
        AlchemyRecipe effectiveRecipe = effectiveHolder.value();

        // Hidden mutation check (only on non-shifted ancient/normal recipes + mutation catalyst + cooldown expired)
        boolean triggeredMutation = !coldShift && effectiveRecipe.matchesMutationCatalyst(partition.auxStacks())
                && level.getGameTime() >= nextMutationReadyTick;

        PillQualityData condensedQuality = quality.quantizedForStacking();
        ItemStack rawBase = effectiveRecipe.assemble(new AlchemyRecipeInput(ingredients), level.registryAccess());
        ItemStack baseResult = buildPillTemplate(rawBase, condensedQuality);
        AlchemyEvents.PillCondensedEvent event = new AlchemyEvents.PillCondensedEvent(level, pos, this, baseResult, condensedQuality);
        NeoForge.EVENT_BUS.post(event);
        ItemStack perBatchResult = event.getResult();

        CauldronType cauldronType = getCauldronType();
        int cauldronBatchBonus = (cauldronType.batchBonusDivisor() > 0 && batchCount >= cauldronType.batchBonusDivisor())
                ? (batchCount / cauldronType.batchBonusDivisor())
                : 0;
        int bonusYield = (batchCount >= 4 ? aux.bonusYieldPerBatch() * (batchCount / 4) : 0) + cauldronBatchBonus;
        int normalBatchSets = triggeredMutation ? Math.max(0, batchCount - 1) : batchCount;
        int normalToProduce = perBatchResult.getCount() * normalBatchSets + bonusYield;
        float successRate = coldShift ? 1.0f : behavior.condenseSuccessRate(effectiveRecipe.tier(), condensedQuality.qualityTier());
        int succeededNormal = 0;
        int charredLoss = 0;
        if (normalToProduce > 0) {
            if (successRate >= 0.999f) {
                succeededNormal = normalToProduce;
            } else {
                for (int idx = 0; idx < normalToProduce; idx++) {
                    if (level.random.nextFloat() < successRate) {
                        succeededNormal++;
                    } else {
                        charredLoss++;
                    }
                }
            }
            if (succeededNormal > 0) {
                int maxStack = Math.max(1, perBatchResult.getMaxStackSize());
                int rem = succeededNormal;
                while (rem > 0) {
                    int chunk = Math.min(maxStack, rem);
                    addOutputOrDrop(level, pos, perBatchResult.copyWithCount(chunk));
                    rem -= chunk;
                }
            }
            if (charredLoss > 0) {
                int remLoss = charredLoss;
                while (remLoss > 0) {
                    int chunk = Math.min(64, remLoss);
                    addOutputOrDrop(level, pos, new ItemStack(AewcysAlchemyRegistries.CHARRED_PILL.get(), chunk));
                    remLoss -= chunk;
                }
            }
        }

        ItemStack mutatedOut = ItemStack.EMPTY;
        if (triggeredMutation && recipe.mutationResult().isPresent()) {
            mutatedOut = buildPillTemplate(recipe.mutationResult().get(), condensedQuality);
            addOutputOrDrop(level, pos, mutatedOut);
            long cd = Math.round(AewcysAlchemyConfig.MUTATION_COOLDOWN_TICKS.getAsInt() * behavior.mutationCooldownMultiplier());
            nextMutationReadyTick = level.getGameTime() + Math.max(20L, cd);
            AABB msgBox = AABB.ofSize(pos.getCenter(), 14.0, 8.0, 14.0);
            for (Player p : level.getEntitiesOfClass(Player.class, msgBox)) {
                p.displayClientMessage(Component.translatable("message.aewcys_alchemy.mutation_triggered", mutatedOut.getHoverName()), true);
            }
            level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.9f, 1.4f);
        }

        // Save last brew snapshot BEFORE clearing slots so blank plaques can inscribe while pills remain inside
        // (Skip snapshot on Xuanbing overcooled cold-shift so players cannot inscribe a shifted accident)
        if (!coldShift && (succeededNormal > 0 || !mutatedOut.isEmpty())) {
            ItemStack snapshotResult = !mutatedOut.isEmpty() && batchCount == 1 ? mutatedOut : perBatchResult;
            recordLastBrewSnapshot(recipeHolder.id(), recipe, snapshotResult, condensedQuality.purity(), partition.mainStacks().size());
        } else {
            clearLastBrewSnapshot();
        }
        if (charredLoss > 0) {
            AABB lossBox = AABB.ofSize(pos.getCenter(), 14.0, 8.0, 14.0);
            for (Player p : level.getEntitiesOfClass(Player.class, lossBox)) {
                p.displayClientMessage(Component.translatable("message.aewcys_alchemy.condense_partial_charred",
                        succeededNormal + (mutatedOut.isEmpty() ? 0 : mutatedOut.getCount()), charredLoss), true);
            }
        }

        // Range-based catalysis: Dual-Flame Tier 4-5 non-flawed condense derives a Nine-Leaf Lingzhi sprout near Century Tier-4 herbs
        if (ordinaryLit && soulLit && recipe.tier() >= 4 && !quality.flawed()) {
            SpiritHerbCatalysisHandler.tryDeriveNineLeafLingzhi(level, pos);
        }

        refundExcessAuxAndClearChamber(level, pos, batchCount);
        resetTwoStageState();
        stage = outputs.isEmpty() ? AlchemyStage.MAIN_LOADING : AlchemyStage.FINISHED;

        level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 0.55, pos.getZ() + 0.5,
                22 + Math.min(28, batchCount / 2), 0.32, 0.25, 0.32, 0.05);
        level.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 0.65, pos.getZ() + 0.5,
                30 + Math.min(30, batchCount / 2), 0.4, 0.3, 0.4, 0.2);
        level.playSound(null, pos, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.BLOCKS, 1.0f, 1.2f);
        level.playSound(null, pos, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 0.6f, 1.6f);
        int wear = effectiveThermalWear(thermal);
        if (wear > 0) {
            applyNonTribulationWear(level, pos, wear, thermal.state());
            return;
        }
        syncToClient();
    }

    /**
     * Refunds any unconsumed auxiliary items beyond {@code actualBatch} safely to nearby player or world drop,
     * then clears all 7 chamber slots (excess melted main liquid is consumed with the pot to avoid stale residue).
     */
    private void refundExcessAuxAndClearChamber(ServerLevel level, BlockPos pos, int actualBatch) {
        int auxStart = meltedMainCount > 0 ? meltedMainCount : INGREDIENT_SLOTS;
        Player recipient = null;
        if (lastOperatorUuid != null) {
            Player op = level.getPlayerByUUID(lastOperatorUuid);
            if (op != null && op.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 144.0) {
                recipient = op;
            }
        }
        BlockPos dropPos = frontDropPos(pos);

        for (int i = auxStart; i < INGREDIENT_SLOTS; i++) {
            ItemStack auxSlot = ingredients.get(i);
            if (!auxSlot.isEmpty() && auxSlot.getCount() > actualBatch) {
                ItemStack refund = auxSlot.copyWithCount(auxSlot.getCount() - actualBatch);
                if (recipient != null) {
                    giveOrDrop(recipient, refund);
                } else {
                    Block.popResource(level, dropPos, refund);
                }
            }
        }
        for (int i = 0; i < INGREDIENT_SLOTS; i++) {
            ingredients.set(i, ItemStack.EMPTY);
        }
    }

    private void recordLastBrewSnapshot(ResourceLocation recipeId, AlchemyRecipe recipe, ItemStack result, int purity, int mainCount) {
        lastBrewRecipeId = recipeId.toString();
        lastBrewResultId = BuiltInRegistries.ITEM.getKey(result.getItem()).toString();
        lastBrewTier = Math.max(1, recipe.tier());
        lastBrewMainCount = Math.max(1, Math.min(MAX_MAIN_SLOTS, mainCount));
        lastBrewIngredientIds.clear();
        for (ItemStack slot : ingredients) {
            if (!slot.isEmpty()) {
                lastBrewIngredientIds.add(BuiltInRegistries.ITEM.getKey(slot.getItem()).toString());
            }
        }
        lastBrewOrdFlame = ordinaryLit;
        lastBrewSoulFlame = soulLit;
        lastBrewPurity = purity;
        lastBrewTribulation = recipe.tribulationStrikes() > 0;
    }

    private void clearLastBrewSnapshot() {
        lastBrewRecipeId = "";
        lastBrewResultId = "";
        lastBrewTier = 1;
        lastBrewMainCount = 0;
        lastBrewIngredientIds.clear();
        lastBrewOrdFlame = false;
        lastBrewSoulFlame = false;
        lastBrewPurity = 75;
        lastBrewTribulation = false;
    }

    private void shrinkAllActiveSlots(int batchCount) {
        for (int i = 0; i < INGREDIENT_SLOTS; i++) {
            ItemStack slot = ingredients.get(i);
            if (!slot.isEmpty()) {
                slot.shrink(batchCount);
            }
        }
    }

    private BlockPos frontDropPos(BlockPos pos) {
        Direction facing = getBlockState().hasProperty(AlchemyFurnaceBlock.FACING)
                ? getBlockState().getValue(AlchemyFurnaceBlock.FACING)
                : Direction.NORTH;
        return pos.relative(facing);
    }

    private void addOutputOrDrop(ServerLevel level, BlockPos pos, ItemStack incoming) {
        if (incoming.isEmpty()) {
            return;
        }
        ItemStack rem = insertOutputRemainder(incoming);
        if (!rem.isEmpty()) {
            Block.popResource(level, frontDropPos(pos), rem);
        }
    }

    private boolean addOutputStack(ItemStack incoming) {
        return insertOutputRemainder(incoming).isEmpty();
    }

    private ItemStack insertOutputRemainder(ItemStack incoming) {
        if (incoming.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack rem = incoming.copy();
        int maxStack = Math.max(1, rem.getMaxStackSize());
        for (ItemStack existing : outputs) {
            if (!rem.isEmpty() && ItemStack.isSameItemSameComponents(existing, rem) && existing.getCount() < maxStack) {
                int move = Math.min(maxStack - existing.getCount(), rem.getCount());
                existing.grow(move);
                rem.shrink(move);
            }
        }
        while (!rem.isEmpty() && outputs.size() < MAX_OUTPUT_SLOTS) {
            int move = Math.min(maxStack, rem.getCount());
            outputs.add(rem.split(move));
        }
        return rem;
    }

    /**
     * Matches against the melted main-ingredient slice [0 .. meltedMainCount-1]
     * using exact signature matching first, then Mi Chang Sheng trait deduction.
     */
    public Optional<RecipeHolder<AlchemyRecipe>> findExplicitMainRecipe(Level level) {
        return findExplicitMainMatch(level, List.of()).map(MatchedRecipe::holder);
    }

    private Optional<MatchedRecipe> findExplicitMainMatch(Level level, List<ItemStack> auxStacks) {
        if (meltedMainCount <= 0) {
            return Optional.empty();
        }
        List<ItemStack> mains = new ArrayList<>(meltedMainCount);
        for (int i = 0; i < meltedMainCount; i++) {
            ItemStack s = ingredients.get(i);
            if (!s.isEmpty()) {
                mains.add(s);
            }
        }
        if (mains.isEmpty()) {
            return Optional.empty();
        }
        List<RecipeHolder<AlchemyRecipe>> all = level.getRecipeManager().getAllRecipesFor(AewcysAlchemyRegistries.ALCHEMY_RECIPE_TYPE.get());
        MatchedRecipe best = null;
        for (RecipeHolder<AlchemyRecipe> holder : all) {
            Optional<AlchemyRecipe.MatchResult> resOpt = holder.value().matchExplicitMainsWithDeduction(mains, auxStacks);
            if (resOpt.isEmpty()) {
                continue;
            }
            AlchemyRecipe.MatchResult res = resOpt.get();
            MatchedRecipe candidate = new MatchedRecipe(holder, res.partition(), res.mode(), res.impurityPenalty());
            if (best == null || isBetterMatch(candidate, best)) {
                best = candidate;
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * Resolves a recipe using the explicit [0 .. meltedMainCount-1] main / [meltedMainCount .. 6] aux partition
     * when mains have been melted or explicitly partitioned, falling back to full matching otherwise.
     */
    public Optional<MatchedRecipe> findPartitionedRecipe(Level level) {
        if (meltedMainCount > 0) {
            List<ItemStack> aux = new ArrayList<>();
            for (int i = meltedMainCount; i < INGREDIENT_SLOTS; i++) {
                ItemStack s = ingredients.get(i);
                if (!s.isEmpty()) {
                    aux.add(s);
                }
            }
            return findExplicitMainMatch(level, aux);
        }
        return findBestRecipe(level);
    }

    public Optional<MatchedRecipe> findBestRecipe(Level level) {
        List<RecipeHolder<AlchemyRecipe>> all = level.getRecipeManager().getAllRecipesFor(AewcysAlchemyRegistries.ALCHEMY_RECIPE_TYPE.get());
        AlchemyRecipeInput input = new AlchemyRecipeInput(ingredients);
        MatchedRecipe best = null;
        for (RecipeHolder<AlchemyRecipe> holder : all) {
            Optional<AlchemyRecipe.MatchResult> resOpt = holder.value().matchPartitionWithDeduction(input);
            if (resOpt.isEmpty()) {
                continue;
            }
            AlchemyRecipe.MatchResult res = resOpt.get();
            MatchedRecipe candidate = new MatchedRecipe(holder, res.partition(), res.mode(), res.impurityPenalty());
            if (best == null || isBetterMatch(candidate, best)) {
                best = candidate;
            }
        }
        return Optional.ofNullable(best);
    }

    private boolean isBetterMatch(MatchedRecipe candMatch, MatchedRecipe currMatch) {
        AlchemyRecipe candidate = candMatch.holder().value();
        AlchemyRecipe current = currMatch.holder().value();
        boolean candFullExact = candMatch.matchMode() == AlchemyRecipe.MatchMode.EXACT
                && (meltedMainCount > 0 || candMatch.partition().auxStacks().isEmpty());
        boolean currFullExact = currMatch.matchMode() == AlchemyRecipe.MatchMode.EXACT
                && (meltedMainCount > 0 || currMatch.partition().auxStacks().isEmpty());
        if (candFullExact != currFullExact) {
            // An exact 1-to-1 ancient formula (even with Century 1.5x herbs) never gets hijacked by free deduction
            return candFullExact;
        }
        if (candidate.tier() != current.tier()) {
            return candidate.tier() > current.tier();
        }
        boolean candExact = candMatch.matchMode() == AlchemyRecipe.MatchMode.EXACT;
        boolean currExact = currMatch.matchMode() == AlchemyRecipe.MatchMode.EXACT;
        if (candExact != currExact) {
            return candExact;
        }
        if (candExact) {
            int candMain = candidate.ingredients().size();
            int currMain = current.ingredients().size();
            if (candMain != currMain) {
                return candMain > currMain;
            }
        } else {
            boolean candReqElem = candidate.requiredElement().isPresent();
            boolean currReqElem = current.requiredElement().isPresent();
            if (candReqElem != currReqElem) {
                // Dedicated functional trait recipes take priority over generic elemental Spirit-Root deduction
                return !candReqElem;
            }
            int candTraits = candidate.traitRequirements().size();
            int currTraits = current.traitRequirements().size();
            if (candTraits != currTraits) {
                return candTraits > currTraits;
            }
            float candPot = candidate.totalRequiredTraitPotency();
            float currPot = current.totalRequiredTraitPotency();
            if (Math.abs(candPot - currPot) > 0.01f) {
                return candPot > currPot;
            }
        }
        boolean candFlame = candidate.flameRequirement().matches(ordinaryLit, soulLit);
        boolean currFlame = current.flameRequirement().matches(ordinaryLit, soulLit);
        if (candFlame != currFlame) {
            return candFlame;
        }
        return candMatch.deductionImpurityPenalty() < currMatch.deductionImpurityPenalty();
    }

    public boolean hasValidMountedPlaqueFor(int recipeTier) {
        if (mountedPlaque.isEmpty() || !(mountedPlaque.getItem() instanceof RecipePlaqueItem item)) {
            return false;
        }
        AlchemyPlaqueData data = item.getPlaqueData(mountedPlaque);
        return data.recorded() && item.getTier() >= recipeTier;
    }

    public int mountedPlaquePurityBonus() {
        if (mountedPlaque.isEmpty() || !(mountedPlaque.getItem() instanceof RecipePlaqueItem item)) {
            return 0;
        }
        return item.getPillTier().plaquePurityBonus();
    }

    public boolean isOrdinaryLit() {
        return ordinaryLit;
    }

    public boolean isSoulLit() {
        return soulLit;
    }

    public boolean isAnyFlameLit() {
        return ordinaryLit || soulLit;
    }

    public NonNullList<ItemStack> getIngredients() {
        return ingredients;
    }

    public List<ItemStack> getOutputs() {
        return outputs;
    }

    public ItemStack getMountedPlaque() {
        return mountedPlaque;
    }

    public int getIntegrity() {
        return integrity;
    }

    public boolean isDisabled() {
        return integrity <= 0;
    }

    public int getNetThermal() {
        return netThermal;
    }

    public AlchemyThermalEvaluator.ThermalState getThermalState() {
        return AlchemyThermalEvaluator.ThermalState.byOrdinal(thermalStateOrdinal);
    }

    public AlchemyThermalEvaluator.ThermalState getProjectedPreferredThermal() {
        return AlchemyThermalEvaluator.ThermalState.byOrdinal(projectedPreferredThermalOrdinal);
    }

    public AlchemyStage getStage() {
        return stage;
    }

    public int getMeltTicks() {
        return meltTicks;
    }

    public int getMeltedMainCount() {
        return meltedMainCount;
    }

    public int getTargetBatch() {
        return targetBatch;
    }

    public int getProjectedActualBatch() {
        return projectedActualBatch;
    }

    public boolean isTurbidLiquid() {
        return turbidLiquid;
    }

    public boolean isPlaqueReady() {
        return plaqueReady;
    }

    public int getPlaqueMainCount() {
        return plaqueMainCount;
    }

    public boolean isThermalEvaluationActive() {
        return stage == AlchemyStage.AUX_TUNING
                || stage == AlchemyStage.CONDENSING
                || (stage == AlchemyStage.MAIN_LOADING && plaqueReady);
    }

    public int getAuxSlotCount() {
        if (meltedMainCount <= 0) {
            return 0;
        }
        int count = 0;
        for (int i = meltedMainCount; i < INGREDIENT_SLOTS; i++) {
            if (!ingredients.get(i).isEmpty()) {
                count++;
            }
        }
        return count;
    }

    public long getNextMutationReadyTick() {
        return nextMutationReadyTick;
    }

    public void setNextMutationReadyTick(long tick) {
        this.nextMutationReadyTick = tick;
    }

    public int getTribulationWarningTicks() {
        return tribulationWarningTicks;
    }

    public int getTribulationTier() {
        return tribulationTier;
    }

    public float getCloudIntensity() {
        return cloudIntensity;
    }

    public int getCloudFlashTicks() {
        return cloudFlashTicks;
    }

    public int getCloudFadeTicks() {
        return cloudFadeTicks;
    }

    public int getExpectedPurity() {
        return expectedPurity;
    }

    public boolean isExpectedFlawed() {
        return expectedFlawed;
    }

    /**
     * 0 = inactive, 1 = Minor Tribulation (5-block @ +15), 2 = Medium (10 @ +20), 3 = Grand (20 @ +30 gold-violet).
     */
    public int getSkyVortexTier() {
        if (cloudIntensity <= 0.005f) {
            return 0;
        }
        if (activeTribulationLevel >= 1) {
            return Mth.clamp(activeTribulationLevel, 1, 3);
        }
        if (!expectedFlawed && expectedPurity >= PillQualityData.GRAND_TRIBULATION_PURITY) {
            return 3;
        }
        if (!expectedFlawed && expectedPurity >= PillQualityData.MEDIUM_TRIBULATION_PURITY) {
            return 2;
        }
        return 1;
    }

    public int getActiveTribulationLevel() {
        return activeTribulationLevel;
    }

    public boolean isTribulationEpilogue() {
        return tribulationEpilogue;
    }

    public int getTribulationStrikesTriggered() {
        return tribulationStrikesTriggered;
    }

    public int getTribulationTotalStrikes() {
        return TribulationSchedule.TribulationLevel.byCode(activeTribulationLevel).totalStrikes();
    }

    public float getSkyVortexDiameter() {
        return switch (getSkyVortexTier()) {
            case 3 -> 20.0f;
            case 2 -> 10.0f;
            case 1 -> 5.0f;
            default -> 0.0f;
        };
    }

    public float getSkyVortexHeightOffset() {
        return switch (getSkyVortexTier()) {
            case 3 -> 30.0f;
            case 2 -> 20.0f;
            case 1 -> 15.0f;
            default -> 0.0f;
        };
    }

    public int getTotalOutputCount() {
        int total = 0;
        for (ItemStack s : outputs) {
            total += s.getCount();
        }
        return total;
    }

    public int getBrewProgress() {
        return brewProgress;
    }

    public int getBrewTargetTicks() {
        return brewTargetTicks;
    }

    public int getActiveBatchCount() {
        return activeBatchCount;
    }

    public int getAuraColor() {
        return auraColor;
    }

    public int getOccupiedSlotCount() {
        int count = 0;
        for (ItemStack stack : ingredients) {
            if (!stack.isEmpty()) {
                count++;
            }
        }
        return count;
    }

    public int getProjectedMatchState() {
        return projectedMatchState;
    }

    public int getProjectedRequiredFlame() {
        return projectedRequiredFlame;
    }

    public int getProjectedTier() {
        return projectedTier;
    }

    public boolean isProjectedTribulation() {
        return projectedTribulation;
    }

    public boolean hasNoIngredients() {
        for (ItemStack stack : ingredients) {
            if (!stack.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    public NonNullList<ItemStack> getDrops() {
        NonNullList<ItemStack> drops = NonNullList.create();
        for (ItemStack stack : ingredients) {
            if (!stack.isEmpty()) {
                drops.add(stack);
            }
        }
        for (ItemStack stack : outputs) {
            if (!stack.isEmpty()) {
                drops.add(stack);
            }
        }
        if (!mountedPlaque.isEmpty()) {
            drops.add(mountedPlaque.copy());
        }
        return drops;
    }

    public float getProjectedColdBoost() {
        return projectedColdBoost;
    }

    public int getFurnacePressure() {
        return furnacePressure;
    }

    public int getFanComboStage() {
        return fanComboStage;
    }

    public long getLastFanGameTime() {
        return lastFanGameTime;
    }

    public int getFanSurgeTicks() {
        return fanSurgeTicks;
    }

    public int getQuenchCoolTicks() {
        return quenchCoolTicks;
    }

    private void refreshProjectedPreview() {
        projectedActualBatch = meltedMainCount > 0 ? computeCurrentActualBatch() : 0;

        if (level == null || level.isClientSide() || hasNoIngredients() || isDisabled()) {
            projectedMatchState = 0;
            projectedRequiredFlame = 0;
            projectedTier = 0;
            projectedTribulation = false;
            projectedPreferredThermalOrdinal = AlchemyThermalEvaluator.ThermalState.BALANCED.ordinal();
            updateProjectedThermalState(AlchemyThermalEvaluator.ThermalState.BALANCED);
            return;
        }
        if (turbidLiquid) {
            projectedMatchState = 0;
            projectedRequiredFlame = 0;
            projectedTier = 0;
            projectedTribulation = false;
            projectedPreferredThermalOrdinal = AlchemyThermalEvaluator.ThermalState.BALANCED.ordinal();
            expectedPurity = 5;
            expectedFlawed = true;
            updateProjectedThermalState(AlchemyThermalEvaluator.ThermalState.BALANCED);
            return;
        }
        Optional<MatchedRecipe> matchedOpt = findPartitionedRecipe(level);
        if (matchedOpt.isEmpty()) {
            projectedMatchState = 0;
            projectedRequiredFlame = 0;
            projectedTier = 0;
            projectedTribulation = false;
            projectedPreferredThermalOrdinal = AlchemyThermalEvaluator.ThermalState.BALANCED.ordinal();
            updateProjectedThermalState(AlchemyThermalEvaluator.ThermalState.BALANCED);
            return;
        }
        MatchedRecipe matched = matchedOpt.get();
        AlchemyRecipe recipe = matched.holder().value();
        projectedPreferredThermalOrdinal = recipe.preferredThermal().ordinal();
        updateProjectedThermalState(recipe.preferredThermal());

        boolean validPlaqueMounted = hasValidMountedPlaqueFor(recipe.tier());
        AuxiliaryEvaluator.AuxSummary aux = AuxiliaryEvaluator.evaluate(matched.partition().auxStacks(), ordinaryLit, soulLit);
        AlchemyThermalEvaluator.ThermalAssessment thermal = evaluateCurrentThermal(recipe.preferredThermal());
        PillQualityData projected = currentQuality(recipe, matched.partition().mainStacks(), aux, thermal, validPlaqueMounted, matched.deductionImpurityPenalty(), matched.matchMode(), stage != AlchemyStage.MAIN_LOADING);

        projectedTier = recipe.tier();
        projectedRequiredFlame = recipe.flameRequirement().ordinal();
        projectedTribulation = TribulationSchedule.TribulationLevel.fromQuality(projected, getCauldronType()) != TribulationSchedule.TribulationLevel.NONE;
        expectedPurity = projected.purity();
        expectedFlawed = projected.flawed();
        projectedColdBoost = projected.coldBoost();
        projectedMatchState = recipe.flameRequirement().matches(ordinaryLit, soulLit) ? 2 : 1;
    }

    private void updateProjectedThermalState(AlchemyThermalEvaluator.ThermalState preferred) {
        if (isThermalEvaluationActive()) {
            AlchemyThermalEvaluator.ThermalAssessment thermal = evaluateCurrentThermal(preferred);
            netThermal = thermal.netThermal();
            thermalStateOrdinal = thermal.state().ordinal();
        } else {
            netThermal = 0;
            thermalStateOrdinal = AlchemyThermalEvaluator.ThermalState.BALANCED.ordinal();
        }
    }

    private long computeEvalSignature() {
        long h = 1469598103934665603L;
        h = (h ^ stage.ordinal()) * 1099511628211L;
        h = (h ^ meltedMainCount) * 1099511628211L;
        h = (h ^ targetBatch) * 1099511628211L;
        h = (h ^ (turbidLiquid ? 1L : 0L)) * 1099511628211L;
        h = (h ^ (plaqueReady ? 1L : 0L)) * 1099511628211L;
        h = (h ^ plaqueMainCount) * 1099511628211L;
        h = (h ^ (ordinaryLit ? 1L : 0L)) * 1099511628211L;
        h = (h ^ (soulLit ? 1L : 0L)) * 1099511628211L;
        h = (h ^ (isDisabled() ? 1L : 0L)) * 1099511628211L;
        h = (h ^ getExtraThermalOffset()) * 1099511628211L;

        int behaviorToken = 0;
        if (behavior instanceof XuanbingCauldronBehavior xb) {
            behaviorToken = xb.getColdTier();
        } else if (behavior instanceof JiuxiaoCauldronBehavior jb) {
            behaviorToken = jb.getEffectiveSpires();
        }
        h = (h ^ behaviorToken) * 1099511628211L;

        if (!mountedPlaque.isEmpty()) {
            h = (h ^ Item.getId(mountedPlaque.getItem())) * 1099511628211L;
            h = (h ^ mountedPlaque.getCount()) * 1099511628211L;
            if (mountedPlaque.getItem() instanceof RecipePlaqueItem rp) {
                AlchemyPlaqueData pData = rp.getPlaqueData(mountedPlaque);
                h = (h ^ (pData.recorded() ? 1L : 0L)) * 1099511628211L;
                h = (h ^ rp.getTier()) * 1099511628211L;
            }
        }

        for (int i = 0; i < INGREDIENT_SLOTS; i++) {
            ItemStack s = ingredients.get(i);
            if (s.isEmpty()) {
                h = (h ^ -1L) * 1099511628211L;
            } else {
                h = (h ^ Item.getId(s.getItem())) * 1099511628211L;
                h = (h ^ s.getCount()) * 1099511628211L;
                h = (h ^ HerbMaturityData.getTier(s).ordinal()) * 1099511628211L;
            }
        }

        h = (h ^ outputs.size()) * 1099511628211L;
        for (ItemStack out : outputs) {
            if (!out.isEmpty()) {
                h = (h ^ Item.getId(out.getItem())) * 1099511628211L;
                h = (h ^ out.getCount()) * 1099511628211L;
                h = (h ^ Objects.hashCode(out.get(AewcysAlchemyRegistries.PILL_QUALITY.get()))) * 1099511628211L;
            }
        }
        return h;
    }

    private CachedCondenseEval evaluateCondenseState(Level level, long signature) {
        Optional<MatchedRecipe> matchedOpt = findPartitionedRecipe(level);
        if (matchedOpt.isEmpty()) {
            return new CachedCondenseEval(signature, null, AuxiliaryEvaluator.AuxSummary.NONE,
                    AlchemyThermalEvaluator.ThermalAssessment.NEUTRAL, 0, PillQualityData.BURNED,
                    TribulationSchedule.TribulationLevel.NONE, Math.max(1, brewTargetTicks), auraColor);
        }
        MatchedRecipe matched = matchedOpt.get();
        AlchemyRecipe recipe = matched.holder().value();
        AlchemyThermalEvaluator.ThermalAssessment thermal = evaluateCurrentThermal(recipe.preferredThermal());
        boolean flameOk = recipe.flameRequirement().matches(ordinaryLit, soulLit);
        AuxiliaryEvaluator.AuxSummary aux = AuxiliaryEvaluator.evaluate(matched.partition().auxStacks(), ordinaryLit, soulLit);
        int batchCount = flameOk ? getAvailableBatchCount(recipe, matched.partition().mainStacks(), aux, thermal, level.registryAccess(), matched.deductionImpurityPenalty(), matched.matchMode()) : 0;
        if (batchCount <= 0) {
            return new CachedCondenseEval(signature, matched, aux, thermal, 0, PillQualityData.BURNED,
                    TribulationSchedule.TribulationLevel.NONE, Math.max(1, brewTargetTicks), recipe.auraColor());
        }
        boolean validPlaqueMounted = hasValidMountedPlaqueFor(recipe.tier());
        float plaqueSpeed = validPlaqueMounted ? 0.90f : 1.0f;
        CauldronType type = getCauldronType();
        PillQualityData projected = currentQuality(recipe, matched.partition().mainStacks(), aux, thermal, validPlaqueMounted, matched.deductionImpurityPenalty(), matched.matchMode(), true);
        TribulationSchedule.TribulationLevel tribLevel = TribulationSchedule.TribulationLevel.fromQuality(projected, type);

        int effectiveBase = Math.max(12, Math.round(recipe.brewTicks() * aux.speedMultiplier() * plaqueSpeed * behavior.effectiveBrewTimeMultiplier(this)));
        int baseBatchTarget = computeBatchTargetTicks(effectiveBase, batchCount, type.maxBatchDiscount());
        int newTarget = TribulationSchedule.adjustBrewTargetTicks(baseBatchTarget, tribLevel);
        return new CachedCondenseEval(signature, matched, aux, thermal, batchCount, projected, tribLevel, newTarget, recipe.auraColor());
    }

    public void syncToClient() {
        if (level != null && !level.isClientSide()) {
            long sig = computeEvalSignature();
            if (sig != cachedPreviewSignature) {
                refreshProjectedPreview();
                cachedPreviewSignature = sig;
            }
        }
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saveSharedState(tag, registries);

        tag.putString("LastBrewRecipeId", lastBrewRecipeId);
        tag.putString("LastBrewResultId", lastBrewResultId);
        tag.putInt("LastBrewTier", lastBrewTier);
        tag.putInt("LastBrewMainCount", lastBrewMainCount);
        ListTag lastIngs = new ListTag();
        for (String id : lastBrewIngredientIds) {
            lastIngs.add(StringTag.valueOf(id));
        }
        tag.put("LastBrewIngredientIds", lastIngs);
        tag.putBoolean("LastBrewOrdFlame", lastBrewOrdFlame);
        tag.putBoolean("LastBrewSoulFlame", lastBrewSoulFlame);
        tag.putInt("LastBrewPurity", lastBrewPurity);
        tag.putBoolean("LastBrewTribulation", lastBrewTribulation);
        if (lastOperatorUuid != null) {
            tag.putUUID("LastOperator", lastOperatorUuid);
        }
    }

    private void saveSharedState(CompoundTag tag, HolderLookup.Provider registries) {
        ContainerHelper.saveAllItems(tag, ingredients, registries);
        ListTag outList = new ListTag();
        for (ItemStack s : outputs) {
            if (!s.isEmpty()) {
                outList.add(s.save(registries));
            }
        }
        tag.put("Outputs", outList);
        if (!mountedPlaque.isEmpty()) {
            tag.put("MountedPlaque", mountedPlaque.save(registries));
        }
        tag.putBoolean("OrdinaryLit", ordinaryLit);
        tag.putBoolean("SoulLit", soulLit);
        tag.putInt("BrewProgress", brewProgress);
        tag.putInt("BrewTargetTicks", brewTargetTicks);
        tag.putInt("ActiveBatchCount", activeBatchCount);
        tag.putInt("AuraColor", auraColor);
        tag.putInt("Integrity", integrity);
        tag.putLong("NextMutationReadyTick", nextMutationReadyTick);
        tag.putInt("TribulationStrikesTriggered", tribulationStrikesTriggered);
        tag.putInt("TribulationWarningTicks", tribulationWarningTicks);
        tag.putInt("TribulationTier", tribulationTier);
        tag.putInt("ActiveTribulationLevel", activeTribulationLevel);
        tag.putBoolean("TribulationEpilogue", tribulationEpilogue);
        tag.putFloat("CloudIntensity", cloudIntensity);
        tag.putInt("CloudFlashTicks", cloudFlashTicks);
        tag.putInt("CloudFadeTicks", cloudFadeTicks);
        tag.putInt("ExpectedPurity", expectedPurity);
        tag.putBoolean("ExpectedFlawed", expectedFlawed);
        tag.putFloat("ProjectedColdBoost", projectedColdBoost);
        tag.putInt("ProjectedMatchState", projectedMatchState);
        tag.putInt("ProjectedRequiredFlame", projectedRequiredFlame);
        tag.putInt("ProjectedTier", projectedTier);
        tag.putBoolean("ProjectedTribulation", projectedTribulation);
        tag.putBoolean("GatheringWarnSent", gatheringWarnSent);
        tag.putInt("NetThermal", netThermal);
        tag.putInt("ThermalState", thermalStateOrdinal);
        tag.putInt("ProjectedPreferredThermal", projectedPreferredThermalOrdinal);
        tag.putInt("FurnacePressure", furnacePressure);
        tag.putInt("FanComboStage", fanComboStage);
        tag.putLong("LastFanGameTime", lastFanGameTime);
        tag.putInt("FanSurgeTicks", fanSurgeTicks);
        tag.putInt("QuenchCoolTicks", quenchCoolTicks);
        CompoundTag behaviorTag = new CompoundTag();
        behavior.save(behaviorTag);
        if (!behaviorTag.isEmpty()) {
            tag.put("BehaviorData", behaviorTag);
        }
        tag.putInt("AlchemyStage", stage.ordinal());
        tag.putInt("MeltTicks", meltTicks);
        tag.putInt("MeltedMainCount", meltedMainCount);
        tag.putInt("TargetBatch", targetBatch);
        tag.putInt("ProjectedActualBatch", projectedActualBatch);
        tag.putBoolean("TurbidLiquid", turbidLiquid);
        tag.putBoolean("PlaqueReady", plaqueReady);
        tag.putInt("PlaqueMainCount", plaqueMainCount);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        for (int i = 0; i < INGREDIENT_SLOTS; i++) {
            ingredients.set(i, ItemStack.EMPTY);
        }
        ContainerHelper.loadAllItems(tag, ingredients, registries);
        outputs.clear();
        if (tag.contains("Outputs", Tag.TAG_LIST)) {
            ListTag outList = tag.getList("Outputs", Tag.TAG_COMPOUND);
            for (int i = 0; i < outList.size(); i++) {
                ItemStack.parse(registries, outList.getCompound(i)).ifPresent(outputs::add);
            }
        }
        mountedPlaque = tag.contains("MountedPlaque", Tag.TAG_COMPOUND)
                ? ItemStack.parse(registries, tag.getCompound("MountedPlaque")).orElse(ItemStack.EMPTY)
                : ItemStack.EMPTY;

        ordinaryLit = tag.getBoolean("OrdinaryLit");
        soulLit = tag.getBoolean("SoulLit");
        brewProgress = tag.getInt("BrewProgress");
        brewTargetTicks = Math.max(1, tag.getInt("BrewTargetTicks"));
        activeBatchCount = Math.max(0, tag.getInt("ActiveBatchCount"));
        auraColor = tag.contains("AuraColor") ? tag.getInt("AuraColor") : 0xFFD966;
        int maxInt = getMaxIntegrity();
        integrity = tag.contains("Integrity") ? Mth.clamp(tag.getInt("Integrity"), 0, maxInt) : maxInt;
        nextMutationReadyTick = tag.getLong("NextMutationReadyTick");
        tribulationStrikesTriggered = tag.getInt("TribulationStrikesTriggered");
        tribulationWarningTicks = tag.getInt("TribulationWarningTicks");
        tribulationTier = tag.getInt("TribulationTier");
        activeTribulationLevel = Mth.clamp(tag.getInt("ActiveTribulationLevel"), 0, 3);
        tribulationEpilogue = tag.getBoolean("TribulationEpilogue");
        cloudIntensity = Mth.clamp(tag.getFloat("CloudIntensity"), 0.0f, 1.0f);
        cloudFlashTicks = Math.max(0, tag.getInt("CloudFlashTicks"));
        cloudFadeTicks = Math.max(0, tag.getInt("CloudFadeTicks"));
        expectedPurity = tag.contains("ExpectedPurity") ? Mth.clamp(tag.getInt("ExpectedPurity"), 0, PillQualityData.MAX_PURITY) : 75;
        expectedFlawed = tag.getBoolean("ExpectedFlawed");
        projectedColdBoost = tag.contains("ProjectedColdBoost") ? tag.getFloat("ProjectedColdBoost") : 1.0f;
        projectedMatchState = tag.getInt("ProjectedMatchState");
        projectedRequiredFlame = tag.getInt("ProjectedRequiredFlame");
        projectedTier = tag.getInt("ProjectedTier");
        projectedTribulation = tag.getBoolean("ProjectedTribulation");
        gatheringWarnSent = tag.getBoolean("GatheringWarnSent");
        netThermal = tag.getInt("NetThermal");
        thermalStateOrdinal = tag.contains("ThermalState")
                ? tag.getInt("ThermalState")
                : AlchemyThermalEvaluator.ThermalState.BALANCED.ordinal();
        projectedPreferredThermalOrdinal = tag.contains("ProjectedPreferredThermal")
                ? tag.getInt("ProjectedPreferredThermal")
                : AlchemyThermalEvaluator.ThermalState.BALANCED.ordinal();
        furnacePressure = Mth.clamp(tag.getInt("FurnacePressure"), 0, 100);
        fanComboStage = Mth.clamp(tag.getInt("FanComboStage"), 0, 4);
        lastFanGameTime = tag.contains("LastFanGameTime") ? tag.getLong("LastFanGameTime") : -1000L;
        fanSurgeTicks = Math.max(0, tag.getInt("FanSurgeTicks"));
        quenchCoolTicks = Math.max(0, tag.getInt("QuenchCoolTicks"));
        if (tag.contains("BehaviorData", Tag.TAG_COMPOUND)) {
            behavior.load(tag.getCompound("BehaviorData"));
        }
        stage = AlchemyStage.byOrdinal(tag.getInt("AlchemyStage"));
        meltTicks = Math.max(0, tag.getInt("MeltTicks"));
        meltedMainCount = Mth.clamp(tag.getInt("MeltedMainCount"), 0, MAX_MAIN_SLOTS);
        targetBatch = Math.max(0, tag.getInt("TargetBatch"));
        projectedActualBatch = Math.max(0, tag.getInt("ProjectedActualBatch"));
        turbidLiquid = tag.getBoolean("TurbidLiquid");
        plaqueReady = tag.getBoolean("PlaqueReady");
        plaqueMainCount = Mth.clamp(tag.getInt("PlaqueMainCount"), 0, MAX_MAIN_SLOTS);

        lastBrewRecipeId = tag.getString("LastBrewRecipeId");
        lastBrewResultId = tag.getString("LastBrewResultId");
        lastBrewTier = Math.max(1, tag.getInt("LastBrewTier"));
        lastBrewMainCount = Mth.clamp(tag.getInt("LastBrewMainCount"), 0, MAX_MAIN_SLOTS);
        lastBrewIngredientIds.clear();
        if (tag.contains("LastBrewIngredientIds", Tag.TAG_LIST)) {
            ListTag lastIngs = tag.getList("LastBrewIngredientIds", Tag.TAG_STRING);
            for (int i = 0; i < lastIngs.size(); i++) {
                lastBrewIngredientIds.add(lastIngs.getString(i));
            }
        }
        lastBrewOrdFlame = tag.getBoolean("LastBrewOrdFlame");
        lastBrewSoulFlame = tag.getBoolean("LastBrewSoulFlame");
        lastBrewPurity = tag.contains("LastBrewPurity") ? tag.getInt("LastBrewPurity") : 75;
        lastBrewTribulation = tag.getBoolean("LastBrewTribulation");
        lastOperatorUuid = tag.hasUUID("LastOperator") ? tag.getUUID("LastOperator") : null;
        cachedCondenseEval = null;
        cachedPreviewSignature = Long.MIN_VALUE;
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel sl) {
            TribulationWeatherManager.releaseStormDemand(sl, worldPosition);
        }
        super.setRemoved();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveSharedState(tag, registries);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
