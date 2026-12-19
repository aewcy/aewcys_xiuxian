package com.aewcys.immortality.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;

import java.util.List;

/**
 * Immutable persistent player cultivation state attached via NeoForge AttachmentType.
 * Grouped into three compact sub-records for clean DFU Codec serialization and StreamCodec syncing.
 */
public record PlayerCultivationData(
        IdentityState identity,
        ProgressionState progression,
        LifecycleState lifecycle,
        TuningState tuning,
        DaoState dao
) {
    public PlayerCultivationData(IdentityState identity, ProgressionState progression, LifecycleState lifecycle) {
        this(identity, progression, lifecycle, TuningState.DEFAULT, DaoState.DEFAULT);
    }

    public PlayerCultivationData(IdentityState identity, ProgressionState progression, LifecycleState lifecycle, TuningState tuning) {
        this(identity, progression, lifecycle, tuning, DaoState.DEFAULT);
    }

    public static final long TICKS_PER_YEAR = 12000L; // 0.5 Minecraft game day = 1 lifespan year
    public static final int INITIAL_LIFESPAN_MIN = 75;
    public static final int INITIAL_LIFESPAN_MAX = 105;
    public static final List<Integer> BALANCED_ROOTS = List.of(200, 200, 200, 200, 200);
    public static final List<Integer> ZERO_AFFINITIES = List.of(0, 0, 0, 0, 0);

    public static final PlayerCultivationData DEFAULT = new PlayerCultivationData(
            IdentityState.DEFAULT,
            ProgressionState.DEFAULT,
            LifecycleState.DEFAULT,
            TuningState.DEFAULT,
            DaoState.DEFAULT
    );

    public static final Codec<PlayerCultivationData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            IdentityState.CODEC.fieldOf("identity").forGetter(PlayerCultivationData::identity),
            ProgressionState.CODEC.fieldOf("progression").forGetter(PlayerCultivationData::progression),
            LifecycleState.CODEC.fieldOf("lifecycle").forGetter(PlayerCultivationData::lifecycle),
            TuningState.CODEC.optionalFieldOf("tuning", TuningState.DEFAULT).forGetter(PlayerCultivationData::tuning),
            DaoState.CODEC.optionalFieldOf("dao", DaoState.DEFAULT).forGetter(PlayerCultivationData::dao)
    ).apply(inst, PlayerCultivationData::new));

    public static final StreamCodec<ByteBuf, PlayerCultivationData> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public PlayerCultivationData decode(ByteBuf buf) {
            return new PlayerCultivationData(
                    IdentityState.STREAM_CODEC.decode(buf),
                    ProgressionState.STREAM_CODEC.decode(buf),
                    LifecycleState.STREAM_CODEC.decode(buf),
                    TuningState.STREAM_CODEC.decode(buf),
                    DaoState.STREAM_CODEC.decode(buf)
            );
        }

        @Override
        public void encode(ByteBuf buf, PlayerCultivationData value) {
            IdentityState.STREAM_CODEC.encode(buf, value.identity());
            ProgressionState.STREAM_CODEC.encode(buf, value.progression());
            LifecycleState.STREAM_CODEC.encode(buf, value.lifecycle());
            TuningState.STREAM_CODEC.encode(buf, value.tuning());
            DaoState.STREAM_CODEC.encode(buf, value.dao());
        }
    };

    public record IdentityState(
            StartMode startMode,
            boolean rootTested,
            List<Integer> spiritRoots,
            int aptitude,
            int reincarnationCount,
            boolean starterItemsGranted
    ) {
        public static final IdentityState DEFAULT = new IdentityState(
                StartMode.UNDECIDED, false, BALANCED_ROOTS, 100, 0, false
        );

        public static final Codec<IdentityState> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                StartMode.CODEC.optionalFieldOf("start_mode", StartMode.UNDECIDED).forGetter(IdentityState::startMode),
                Codec.BOOL.optionalFieldOf("root_tested", false).forGetter(IdentityState::rootTested),
                Codec.INT.listOf().optionalFieldOf("spirit_roots", BALANCED_ROOTS).forGetter(IdentityState::spiritRoots),
                Codec.INT.optionalFieldOf("aptitude", 100).forGetter(IdentityState::aptitude),
                Codec.INT.optionalFieldOf("reincarnation_count", 0).forGetter(IdentityState::reincarnationCount),
                Codec.BOOL.optionalFieldOf("starter_items_granted", false).forGetter(IdentityState::starterItemsGranted)
        ).apply(inst, IdentityState::new));

        public static final StreamCodec<ByteBuf, IdentityState> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public IdentityState decode(ByteBuf buf) {
                return new IdentityState(
                        StartMode.STREAM_CODEC.decode(buf),
                        buf.readBoolean(),
                        ByteBufCodecs.INT.apply(ByteBufCodecs.list()).decode(buf),
                        buf.readInt(),
                        buf.readInt(),
                        buf.readBoolean()
                );
            }

            @Override
            public void encode(ByteBuf buf, IdentityState v) {
                StartMode.STREAM_CODEC.encode(buf, v.startMode());
                buf.writeBoolean(v.rootTested());
                ByteBufCodecs.INT.apply(ByteBufCodecs.list()).encode(buf, v.spiritRoots());
                buf.writeInt(v.aptitude());
                buf.writeInt(v.reincarnationCount());
                buf.writeBoolean(v.starterItemsGranted());
            }
        };

        public IdentityState {
            spiritRoots = BodyElement.normalizeToList(BodyElement.toArray(spiritRoots));
            aptitude = Mth.clamp(aptitude, 50, 200);
            reincarnationCount = Math.max(0, reincarnationCount);
        }
    }

    public record ProgressionState(
            CultivationRealm realm,
            int subStage,
            double cultivationXp,
            double spiritEnergy,
            float foundationStability,
            FoundationGrade foundationGrade,
            int goldenCoreGrade,
            float pillToxicity,
            float bodyTemper,
            float breakthroughPity,
            boolean meditating,
            boolean qiShieldEnabled,
            boolean lightBodyEnabled
    ) {
        public static final ProgressionState DEFAULT = new ProgressionState(
                CultivationRealm.MORTAL, 0, 0.0, 0.0, 50.0f,
                FoundationGrade.NONE, 0, 0.0f, 0.0f, 0.0f,
                false, true, true
        );

        public static final Codec<ProgressionState> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                CultivationRealm.CODEC.optionalFieldOf("realm", CultivationRealm.MORTAL).forGetter(ProgressionState::realm),
                Codec.INT.optionalFieldOf("sub_stage", 0).forGetter(ProgressionState::subStage),
                Codec.DOUBLE.optionalFieldOf("cultivation_xp", 0.0).forGetter(ProgressionState::cultivationXp),
                Codec.DOUBLE.optionalFieldOf("spirit_energy", 0.0).forGetter(ProgressionState::spiritEnergy),
                Codec.FLOAT.optionalFieldOf("foundation_stability", 50.0f).forGetter(ProgressionState::foundationStability),
                FoundationGrade.CODEC.optionalFieldOf("foundation_grade", FoundationGrade.NONE).forGetter(ProgressionState::foundationGrade),
                Codec.INT.optionalFieldOf("golden_core_grade", 0).forGetter(ProgressionState::goldenCoreGrade),
                Codec.FLOAT.optionalFieldOf("pill_toxicity", 0.0f).forGetter(ProgressionState::pillToxicity),
                Codec.FLOAT.optionalFieldOf("body_temper", 0.0f).forGetter(ProgressionState::bodyTemper),
                Codec.FLOAT.optionalFieldOf("breakthrough_pity", 0.0f).forGetter(ProgressionState::breakthroughPity),
                Codec.BOOL.optionalFieldOf("meditating", false).forGetter(ProgressionState::meditating),
                Codec.BOOL.optionalFieldOf("qi_shield_enabled", true).forGetter(ProgressionState::qiShieldEnabled),
                Codec.BOOL.optionalFieldOf("light_body_enabled", true).forGetter(ProgressionState::lightBodyEnabled)
        ).apply(inst, ProgressionState::new));

        public static final StreamCodec<ByteBuf, ProgressionState> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public ProgressionState decode(ByteBuf buf) {
                return new ProgressionState(
                        CultivationRealm.STREAM_CODEC.decode(buf),
                        buf.readInt(),
                        buf.readDouble(),
                        buf.readDouble(),
                        buf.readFloat(),
                        FoundationGrade.STREAM_CODEC.decode(buf),
                        buf.readInt(),
                        buf.readFloat(),
                        buf.readFloat(),
                        buf.readFloat(),
                        buf.readBoolean(),
                        buf.readBoolean(),
                        buf.readBoolean()
                );
            }

            @Override
            public void encode(ByteBuf buf, ProgressionState v) {
                CultivationRealm.STREAM_CODEC.encode(buf, v.realm());
                buf.writeInt(v.subStage());
                buf.writeDouble(v.cultivationXp());
                buf.writeDouble(v.spiritEnergy());
                buf.writeFloat(v.foundationStability());
                FoundationGrade.STREAM_CODEC.encode(buf, v.foundationGrade());
                buf.writeInt(v.goldenCoreGrade());
                buf.writeFloat(v.pillToxicity());
                buf.writeFloat(v.bodyTemper());
                buf.writeFloat(v.breakthroughPity());
                buf.writeBoolean(v.meditating());
                buf.writeBoolean(v.qiShieldEnabled());
                buf.writeBoolean(v.lightBodyEnabled());
            }
        };

        public ProgressionState {
            subStage = Mth.clamp(subStage, 0, 3);
            cultivationXp = Math.max(0.0, cultivationXp);
            spiritEnergy = Math.max(0.0, spiritEnergy);
            foundationStability = Mth.clamp(foundationStability, 0.0f, 150.0f);
            goldenCoreGrade = Mth.clamp(goldenCoreGrade, 0, 9);
            pillToxicity = Mth.clamp(pillToxicity, 0.0f, 150.0f);
            bodyTemper = Math.max(0.0f, bodyTemper);
            breakthroughPity = Mth.clamp(breakthroughPity, 0.0f, 100.0f);
        }
    }

    public record LifecycleState(
            long ageTicks,
            long lastWorldTime,
            int maxLifespanYears,
            int breakthroughBoostTier,
            float breakthroughBoostStrength,
            boolean hasNirvanaShield,
            long immortalTraitExpireTick,
            long lastNirvanaTriggerTick
    ) {
        public static final LifecycleState DEFAULT = new LifecycleState(
                16 * TICKS_PER_YEAR, -1L, 90, 0, 0.0f, false, 0L, -1L
        );

        public static final Codec<LifecycleState> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                Codec.LONG.optionalFieldOf("age_ticks", 16 * TICKS_PER_YEAR).forGetter(LifecycleState::ageTicks),
                Codec.LONG.optionalFieldOf("last_world_time", -1L).forGetter(LifecycleState::lastWorldTime),
                Codec.INT.optionalFieldOf("max_lifespan_years", 90).forGetter(LifecycleState::maxLifespanYears),
                Codec.INT.optionalFieldOf("breakthrough_boost_tier", 0).forGetter(LifecycleState::breakthroughBoostTier),
                Codec.FLOAT.optionalFieldOf("breakthrough_boost_strength", 0.0f).forGetter(LifecycleState::breakthroughBoostStrength),
                Codec.BOOL.optionalFieldOf("has_nirvana_shield", false).forGetter(LifecycleState::hasNirvanaShield),
                Codec.LONG.optionalFieldOf("immortal_trait_expire_tick", 0L).forGetter(LifecycleState::immortalTraitExpireTick),
                Codec.LONG.optionalFieldOf("last_nirvana_trigger_tick", -1L).forGetter(LifecycleState::lastNirvanaTriggerTick)
        ).apply(inst, LifecycleState::new));

        public static final StreamCodec<ByteBuf, LifecycleState> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public LifecycleState decode(ByteBuf buf) {
                return new LifecycleState(
                        buf.readLong(),
                        buf.readLong(),
                        buf.readInt(),
                        buf.readInt(),
                        buf.readFloat(),
                        buf.readBoolean(),
                        buf.readLong(),
                        buf.readLong()
                );
            }

            @Override
            public void encode(ByteBuf buf, LifecycleState v) {
                buf.writeLong(v.ageTicks());
                buf.writeLong(v.lastWorldTime());
                buf.writeInt(v.maxLifespanYears());
                buf.writeInt(v.breakthroughBoostTier());
                buf.writeFloat(v.breakthroughBoostStrength());
                buf.writeBoolean(v.hasNirvanaShield());
                buf.writeLong(v.immortalTraitExpireTick());
                buf.writeLong(v.lastNirvanaTriggerTick());
            }
        };

        public LifecycleState {
            ageTicks = Math.max(0L, ageTicks);
            maxLifespanYears = Math.max(1, maxLifespanYears);
            breakthroughBoostTier = Mth.clamp(breakthroughBoostTier, 0, 7);
            breakthroughBoostStrength = Math.max(0.0f, breakthroughBoostStrength);
        }
    }

    /**
     * Extensible per-player runtime attribute scaling controls (flight speed, Escape-Light throttle,
     * and reserved slots for upcoming attack power & mining speed multipliers).
     */
    public record TuningState(
            float cruiseFlightScale,
            float escapeFlightScale,
            float attackPowerScale,
            float miningSpeedScale
    ) {
        public static final float MIN_SCALE = 0.01f;
        public static final float MAX_SCALE = 1.00f;
        public static final TuningState DEFAULT = new TuningState(MAX_SCALE, MAX_SCALE, MAX_SCALE, MAX_SCALE);

        public static final Codec<TuningState> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                Codec.FLOAT.optionalFieldOf("cruise_flight_scale", 1.0f).forGetter(TuningState::cruiseFlightScale),
                Codec.FLOAT.optionalFieldOf("escape_flight_scale", 1.0f).forGetter(TuningState::escapeFlightScale),
                Codec.FLOAT.optionalFieldOf("attack_power_scale", 1.0f).forGetter(TuningState::attackPowerScale),
                Codec.FLOAT.optionalFieldOf("mining_speed_scale", 1.0f).forGetter(TuningState::miningSpeedScale)
        ).apply(inst, TuningState::new));

        public static final StreamCodec<ByteBuf, TuningState> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public TuningState decode(ByteBuf buf) {
                return new TuningState(
                        buf.readFloat(),
                        buf.readFloat(),
                        buf.readFloat(),
                        buf.readFloat()
                );
            }

            @Override
            public void encode(ByteBuf buf, TuningState v) {
                buf.writeFloat(v.cruiseFlightScale());
                buf.writeFloat(v.escapeFlightScale());
                buf.writeFloat(v.attackPowerScale());
                buf.writeFloat(v.miningSpeedScale());
            }
        };

        public TuningState {
            cruiseFlightScale = Mth.clamp(cruiseFlightScale, MIN_SCALE, MAX_SCALE);
            escapeFlightScale = Mth.clamp(escapeFlightScale, MIN_SCALE, MAX_SCALE);
            attackPowerScale = Mth.clamp(attackPowerScale, MIN_SCALE, MAX_SCALE);
            miningSpeedScale = Mth.clamp(miningSpeedScale, MIN_SCALE, MAX_SCALE);
        }

        /**
         * Steps a tuning multiplier cleanly by 10% detents while landing cleanly on MIN_SCALE (1%) at bottom.
         */
        public static float stepScale10Pct(float current, int direction) {
            int curPct = Mth.clamp(Math.round(current * 100.0f), 1, 100);
            int nextPct;
            if (direction > 0) {
                nextPct = curPct < 10 ? 10 : Math.min(100, ((curPct / 10) + 1) * 10);
            } else {
                nextPct = curPct <= 10 ? 1 : Math.max(1, ((curPct - 1) / 10) * 10);
            }
            return nextPct / 100.0f;
        }

        public TuningState withCruiseFlightScale(float v) {
            return new TuningState(v, escapeFlightScale, attackPowerScale, miningSpeedScale);
        }

        public TuningState withEscapeFlightScale(float v) {
            return new TuningState(cruiseFlightScale, v, attackPowerScale, miningSpeedScale);
        }

        public TuningState withAttackPowerScale(float v) {
            return new TuningState(cruiseFlightScale, escapeFlightScale, v, miningSpeedScale);
        }

        public TuningState withMiningSpeedScale(float v) {
            return new TuningState(cruiseFlightScale, escapeFlightScale, attackPowerScale, v);
        }
    }

    /**
     * Extended Dao, Mindset, Insight, Tribulation Ward, and Five-Element Affinity state.
     * Supports modular pills, spells, arrays, and future Dao arts without breaking core records.
     */
    public record DaoState(
            float mindset,
            long mindsetLockExpireTick,
            int bonusInsight,
            int timedInsightBonus,
            long timedInsightExpireTick,
            double bonusMaxSpirit,
            float tribulationWardBonus,
            long tribulationWardExpireTick,
            boolean hongmengPhysique,
            List<Integer> elementAffinities
    ) {
        public static final float MINDSET_OPTIMAL_MIN = 40.0f;
        public static final float MINDSET_OPTIMAL_MAX = 65.0f;
        public static final DaoState DEFAULT = new DaoState(
                50.0f, 0L, 0, 0, 0L, 0.0, 0.0f, 0L, false, ZERO_AFFINITIES
        );

        public static final Codec<DaoState> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                Codec.FLOAT.optionalFieldOf("mindset", 50.0f).forGetter(DaoState::mindset),
                Codec.LONG.optionalFieldOf("mindset_lock_expire_tick", 0L).forGetter(DaoState::mindsetLockExpireTick),
                Codec.INT.optionalFieldOf("bonus_insight", 0).forGetter(DaoState::bonusInsight),
                Codec.INT.optionalFieldOf("timed_insight_bonus", 0).forGetter(DaoState::timedInsightBonus),
                Codec.LONG.optionalFieldOf("timed_insight_expire_tick", 0L).forGetter(DaoState::timedInsightExpireTick),
                Codec.DOUBLE.optionalFieldOf("bonus_max_spirit", 0.0).forGetter(DaoState::bonusMaxSpirit),
                Codec.FLOAT.optionalFieldOf("tribulation_ward_bonus", 0.0f).forGetter(DaoState::tribulationWardBonus),
                Codec.LONG.optionalFieldOf("tribulation_ward_expire_tick", 0L).forGetter(DaoState::tribulationWardExpireTick),
                Codec.BOOL.optionalFieldOf("hongmeng_physique", false).forGetter(DaoState::hongmengPhysique),
                Codec.INT.listOf().optionalFieldOf("element_affinities", ZERO_AFFINITIES).forGetter(DaoState::elementAffinities)
        ).apply(inst, DaoState::new));

        public static final StreamCodec<ByteBuf, DaoState> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public DaoState decode(ByteBuf buf) {
                return new DaoState(
                        buf.readFloat(),
                        buf.readLong(),
                        buf.readInt(),
                        buf.readInt(),
                        buf.readLong(),
                        buf.readDouble(),
                        buf.readFloat(),
                        buf.readLong(),
                        buf.readBoolean(),
                        ByteBufCodecs.INT.apply(ByteBufCodecs.list()).decode(buf)
                );
            }

            @Override
            public void encode(ByteBuf buf, DaoState v) {
                buf.writeFloat(v.mindset());
                buf.writeLong(v.mindsetLockExpireTick());
                buf.writeInt(v.bonusInsight());
                buf.writeInt(v.timedInsightBonus());
                buf.writeLong(v.timedInsightExpireTick());
                buf.writeDouble(v.bonusMaxSpirit());
                buf.writeFloat(v.tribulationWardBonus());
                buf.writeLong(v.tribulationWardExpireTick());
                buf.writeBoolean(v.hongmengPhysique());
                ByteBufCodecs.INT.apply(ByteBufCodecs.list()).encode(buf, v.elementAffinities());
            }
        };

        public DaoState {
            mindset = Mth.clamp(mindset, 0.0f, 100.0f);
            mindsetLockExpireTick = Math.max(0L, mindsetLockExpireTick);
            bonusInsight = Mth.clamp(bonusInsight, 0, 400);
            timedInsightBonus = Mth.clamp(timedInsightBonus, 0, 200);
            timedInsightExpireTick = Math.max(0L, timedInsightExpireTick);
            bonusMaxSpirit = Mth.clamp(bonusMaxSpirit, 0.0, 200_000.0);
            tribulationWardBonus = Mth.clamp(tribulationWardBonus, 0.0f, 0.60f);
            tribulationWardExpireTick = Math.max(0L, tribulationWardExpireTick);
            int[] clean = new int[5];
            for (int i = 0; i < 5; i++) {
                int raw = (elementAffinities != null && i < elementAffinities.size() && elementAffinities.get(i) != null)
                        ? elementAffinities.get(i) : 0;
                clean[i] = Mth.clamp(raw, 0, 200);
            }
            elementAffinities = List.of(clean[0], clean[1], clean[2], clean[3], clean[4]);
        }

        public boolean isOptimalMindset() {
            return mindset >= MINDSET_OPTIMAL_MIN && mindset <= MINDSET_OPTIMAL_MAX;
        }

        public boolean isMindsetLocked(long gameTime) {
            return mindsetLockExpireTick > gameTime;
        }

        public int effectiveInsightBonus(long gameTime) {
            return bonusInsight + (timedInsightExpireTick > gameTime ? timedInsightBonus : 0);
        }

        public float effectiveTribulationWard(long gameTime) {
            return tribulationWardExpireTick > gameTime ? tribulationWardBonus : 0.0f;
        }

        public int affinity(int index) {
            return (index >= 0 && index < 5) ? elementAffinities.get(index) : 0;
        }
    }

    public PlayerCultivationData {
        dao = dao != null ? dao : DaoState.DEFAULT;
        tuning = tuning != null ? tuning : TuningState.DEFAULT;
    }

    // Convenience accessors
    public StartMode startMode() {
        return identity.startMode();
    }

    public boolean rootTested() {
        return identity.rootTested();
    }

    public List<Integer> spiritRoots() {
        return identity.spiritRoots();
    }

    public int aptitude() {
        return identity.aptitude();
    }

    public int reincarnationCount() {
        return identity.reincarnationCount();
    }

    public boolean starterItemsGranted() {
        return identity.starterItemsGranted();
    }

    public CultivationRealm realm() {
        return progression.realm();
    }

    public int subStage() {
        return progression.subStage();
    }

    public double cultivationXp() {
        return progression.cultivationXp();
    }

    public double spiritEnergy() {
        return progression.spiritEnergy();
    }

    public float foundationStability() {
        return progression.foundationStability();
    }

    public FoundationGrade foundationGrade() {
        return progression.foundationGrade();
    }

    public int goldenCoreGrade() {
        return progression.goldenCoreGrade();
    }

    public float pillToxicity() {
        return progression.pillToxicity();
    }

    public float bodyTemper() {
        return progression.bodyTemper();
    }

    public float breakthroughPity() {
        return progression.breakthroughPity();
    }

    public boolean meditating() {
        return progression.meditating();
    }

    public boolean qiShieldEnabled() {
        return progression.qiShieldEnabled();
    }

    public boolean lightBodyEnabled() {
        return progression.lightBodyEnabled();
    }

    public long ageTicks() {
        return lifecycle.ageTicks();
    }

    public int ageYears() {
        return (int) (lifecycle.ageTicks() / TICKS_PER_YEAR);
    }

    public int maxLifespanYears() {
        return lifecycle.maxLifespanYears();
    }

    public int remainingLifespanYears() {
        return Math.max(0, maxLifespanYears() - ageYears());
    }

    public boolean canCultivate() {
        return identity.startMode() != StartMode.UNDECIDED && identity.rootTested();
    }

    public boolean canSeeSpiritRoots() {
        return identity.startMode() == StartMode.NORMAL || identity.rootTested();
    }

    public BodyElement.RootClassification rootClassification() {
        return BodyElement.classify(identity.spiritRoots());
    }

    public double requiredXpForCurrentStage() {
        return progression.realm().xpRequiredForSubStage(progression.subStage());
    }

    public float mindset() {
        return dao.mindset();
    }

    public boolean isMindsetOptimal() {
        return dao.isOptimalMindset();
    }

    public boolean hongmengPhysique() {
        return dao.hongmengPhysique();
    }

    public List<Integer> elementAffinities() {
        return dao.elementAffinities();
    }

    public PlayerCultivationData withIdentity(IdentityState next) {
        return new PlayerCultivationData(next, progression, lifecycle, tuning, dao);
    }

    public PlayerCultivationData withProgression(ProgressionState next) {
        return new PlayerCultivationData(identity, next, lifecycle, tuning, dao);
    }

    public PlayerCultivationData withLifecycle(LifecycleState next) {
        return new PlayerCultivationData(identity, progression, next, tuning, dao);
    }

    public PlayerCultivationData withTuning(TuningState next) {
        return new PlayerCultivationData(identity, progression, lifecycle, next != null ? next : TuningState.DEFAULT, dao);
    }

    public PlayerCultivationData withDao(DaoState next) {
        return new PlayerCultivationData(identity, progression, lifecycle, tuning, next != null ? next : DaoState.DEFAULT);
    }
}
