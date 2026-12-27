package com.aewcys.immortality.client;

import com.aewcys.immortality.AewcysImmortalityConfig;
import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.CultivationAPI;
import com.aewcys.immortality.api.CultivationLoadoutData;
import com.aewcys.immortality.api.CultivationRealm;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.client.ui.MeridianDantianRenderer;
import com.aewcys.immortality.client.ui.SpiritRootArrayWidget;
import com.aewcys.immortality.client.ui.XianxiaWidgets;
import com.aewcys.immortality.logic.CultivationLogic;
import com.aewcys.immortality.logic.FlightHandler;
import com.aewcys.immortality.network.CultivationActionPayload;
import com.aewcys.immortality.network.EquipLoadoutPayload;
import com.aewcys.immortality.network.UpdateTuningPayload;
import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Pure-Screen Bright Xuanzhi Inner-Vision Cultivation UI (never triggers JEI sidebars):
 * - Progressive disclosure: hides Sword/Artifact Loadout & future-realm flight rules until unlocked.
 * - Tab 0 (内视·道身): Upright meridian-aligned 3D cultivator + rhythmic right card (flips cleanly to Root/Stats).
 * - Tab 1 (法宝·剑匣, Realm >= 2): 4 carved artifact slots + zero-JEI 9x4 backpack click-to-equip grid.
 */
public class CultivationMainScreen extends Screen {
    private static final ResourceLocation XUANZHI_TEX = ResourceLocation.fromNamespaceAndPath(
            AewcysImmortalityMod.MODID, "textures/gui/xuanzhi_scroll.png");

    private static final String[] SLOT_TITLES = {"本命剑匣", "护身法宝", "辅修灵宝", "遁法术诀"};

    private int activeTab = 0; // 0 = Inner Vision, 1 = Loadout (Realm >= 2)
    private boolean showDetailsSubView = false;
    private boolean showTuningSubView = false;
    private boolean showSettingsView = false;
    private UpdateTuningPayload.StatKey draggingTuningKey = null;
    private int selectedLoadoutSlot = 0;
    private PlayerCultivationData lastSeenData = ClientCultivationCache.get();

    private int panelW;
    private int panelH;
    private int leftPos;
    private int topPos;
    private int heroX;
    private int heroY;
    private int heroW;
    private int heroH;
    private int rightX;
    private int rightY;
    private int rightW;
    private int rightH;

    // Loadout slot layout coordinates (when activeTab == 1)
    private int loadoutBaseX;
    private int loadoutBaseY;
    private int invBaseX;
    private int invBaseY;

    public CultivationMainScreen() {
        super(Component.translatable("screen.aewcys_immortality.main.title"));
    }

    @Override
    protected void init() {
        super.init();
        this.panelW = Mth.clamp(Math.round(this.width * 0.78f), 390, 620);
        this.panelH = Mth.clamp(Math.round(this.height * 0.82f), 226, 396);
        this.leftPos = (this.width - this.panelW) / 2;
        this.topPos = (this.height - this.panelH) / 2;

        this.lastSeenData = ClientCultivationCache.get();
        int realm = this.lastSeenData.realm().level();
        if (realm < 2 && activeTab == 1) {
            activeTab = 0;
        }
        if (realm < 1 && activeTab == 2) {
            activeTab = 0;
        }
        if (realm < 2) {
            showTuningSubView = false;
        }
        if (!this.lastSeenData.canSeeSpiritRoots()) {
            showDetailsSubView = false;
        }

        int padX = 18;
        int headerH = 36;
        int contentH = this.panelH - headerH - 14;

        this.heroX = this.leftPos + padX;
        this.heroY = this.topPos + headerH;
        this.heroW = Mth.clamp(Math.round(this.panelW * (activeTab == 1 ? 0.25f : 0.26f)), 108, 150);
        this.heroH = contentH;

        int gap = 10;
        this.rightX = this.heroX + this.heroW + gap;
        this.rightY = this.heroY;
        this.rightW = this.leftPos + this.panelW - padX - this.rightX;
        this.rightH = contentH;

        int totalLoadoutW = 3 * 46 + 16;
        this.loadoutBaseX = this.rightX + Math.max(8, (this.rightW - totalLoadoutW) / 2);
        this.loadoutBaseY = this.rightY + 34;
        this.invBaseX = this.rightX + Math.max(8, (this.rightW - 180) / 2);
        this.invBaseY = this.rightY + this.rightH - 90;

        // Progressive Top Tabs (never show un-unlocked tabs)
        int tabX = this.leftPos + padX;
        int tabW = 62;
        int tabStep = tabW + 4;
        this.addRenderableWidget(new XianxiaWidgets.XianxiaTabButton(
                tabX, this.topPos + 11, tabW, 20,
                Component.literal("内视·道身"),
                activeTab == 0 && !showSettingsView,
                () -> {
                    activeTab = 0;
                    showSettingsView = false;
                    this.rebuildWidgets();
                }
        ));
        int nextTabIdx = 1;
        if (realm >= 1) {
            this.addRenderableWidget(new XianxiaWidgets.XianxiaTabButton(
                    tabX + nextTabIdx * tabStep, this.topPos + 11, tabW, 20,
                    Component.literal("五元·加点"),
                    activeTab == 2 && !showSettingsView,
                    () -> {
                        activeTab = 2;
                        showSettingsView = false;
                        showTuningSubView = false;
                        this.rebuildWidgets();
                    }
            ));
            nextTabIdx++;
        }
        if (realm >= 2) {
            this.addRenderableWidget(new XianxiaWidgets.XianxiaTabButton(
                    tabX + nextTabIdx * tabStep, this.topPos + 11, tabW, 20,
                    Component.literal("法宝·剑匣"),
                    activeTab == 1 && !showSettingsView,
                    () -> {
                        activeTab = 1;
                        showSettingsView = false;
                        showTuningSubView = false;
                        this.rebuildWidgets();
                    }
            ));
        }

        // Subtle Settings toggle seal on top-right
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                this.leftPos + this.panelW - padX - 40, this.topPos + 12, 40, 17,
                Component.literal(showSettingsView ? "返回" : "设置"),
                showSettingsView ? XianxiaWidgets.ButtonStyle.CRIMSON_GOLD : XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> {
                    showSettingsView = !showSettingsView;
                    if (showSettingsView) {
                        showTuningSubView = false;
                    }
                    this.rebuildWidgets();
                }
        ));

        if (showSettingsView) {
            buildSettingsButtons();
        } else if (activeTab == 0) {
            buildInnerVisionButtons(this.lastSeenData);
        } else if (activeTab == 2 && realm >= 1) {
            buildFiveStatsButtons(this.lastSeenData);
        }
    }

    private void buildFiveStatsButtons(PlayerCultivationData d) {
        int rx = this.rightX + 10;
        int rw = this.rightW - 20;
        int rowStart = this.rightY + 34;
        int rowStride = 28;
        int unspent = d.stats().unspentPoints();
        for (int i = 0; i < 5; i++) {
            final int statIdx = i;
            int ry = rowStart + i * rowStride;
            XianxiaWidgets.XianxiaButton plus1 = new XianxiaWidgets.XianxiaButton(
                    rx + rw - 52, ry + 5, 23, 15, Component.literal("+1"),
                    XianxiaWidgets.ButtonStyle.JADE,
                    btn -> PacketDistributor.sendToServer(new com.aewcys.immortality.network.AllocateStatPayload(statIdx, 1))
            );
            plus1.active = unspent >= 1;
            this.addRenderableWidget(plus1);

            XianxiaWidgets.XianxiaButton plus5 = new XianxiaWidgets.XianxiaButton(
                    rx + rw - 26, ry + 5, 23, 15, Component.literal("+5"),
                    XianxiaWidgets.ButtonStyle.CRIMSON_GOLD,
                    btn -> PacketDistributor.sendToServer(new com.aewcys.immortality.network.AllocateStatPayload(statIdx, 5))
            );
            plus5.active = unspent >= 5;
            this.addRenderableWidget(plus5);
        }
    }

    private void buildInnerVisionButtons(PlayerCultivationData d) {
        if (showTuningSubView && d.realm().level() >= 2) {
            buildTuningButtons(d);
            return;
        }

        if (d.canSeeSpiritRoots()) {
            this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                    this.rightX + this.rightW - 76, this.rightY + 8, 66, 15,
                    Component.literal(showDetailsSubView ? "返回修行" : "灵脉·属性"),
                    XianxiaWidgets.ButtonStyle.SUBTLE,
                    btn -> {
                        showDetailsSubView = !showDetailsSubView;
                        showTuningSubView = false;
                        this.rebuildWidgets();
                    }
            ));
        }

        if (showDetailsSubView) {
            return;
        }

        int realm = d.realm().level();
        int gapX = 5;
        int availW = Math.max(160, this.rightW - 20);
        int count = realm >= 3 ? 3 : (realm >= 2 ? 2 : 1);
        int btnW = Mth.clamp((availW - gapX * (count - 1)) / count, 64, 108);
        int btnH = 15;
        int rowW = btnW * count + gapX * (count - 1);
        int bx = this.rightX + (this.rightW - rowW) / 2;
        int by = this.rightY + this.rightH - 22;

        String breakLabel = realm == 0 ? "冲击炼气" : "冲击破境";
        XianxiaWidgets.XianxiaButton breakBtn = new XianxiaWidgets.XianxiaButton(
                bx, by, btnW, btnH,
                Component.literal(breakLabel),
                XianxiaWidgets.ButtonStyle.CRIMSON_GOLD,
                btn -> PacketDistributor.sendToServer(new CultivationActionPayload(CultivationActionPayload.Action.ATTEMPT_BREAKTHROUGH))
        );
        breakBtn.active = d.canCultivate();
        this.addRenderableWidget(breakBtn);

        int nextIdx = 1;
        if (realm >= 3) {
            this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                    bx + nextIdx * (btnW + gapX), by, btnW, btnH,
                    Component.literal(d.qiShieldEnabled() ? "灵盾:开" : "灵盾:关"),
                    d.qiShieldEnabled() ? XianxiaWidgets.ButtonStyle.JADE : XianxiaWidgets.ButtonStyle.SUBTLE,
                    btn -> PacketDistributor.sendToServer(new CultivationActionPayload(CultivationActionPayload.Action.TOGGLE_QI_SHIELD))
            ));
            nextIdx++;
        }
        if (realm >= 2) {
            this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                    bx + nextIdx * (btnW + gapX), by, btnW, btnH,
                    Component.literal("神通调控"),
                    XianxiaWidgets.ButtonStyle.JADE,
                    btn -> {
                        showTuningSubView = true;
                        showDetailsSubView = false;
                        this.rebuildWidgets();
                    }
            ));
        }
    }

    private void buildTuningButtons(PlayerCultivationData d) {
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                this.rightX + this.rightW - 80, this.rightY + 7, 68, 15,
                Component.literal("返回修行"),
                XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> {
                    showTuningSubView = false;
                    draggingTuningKey = null;
                    this.rebuildWidgets();
                }
        ));

        int realm = d.realm().level();
        int rx = this.rightX + 10;
        int rw = this.rightW - 20;
        int cardStartY = this.rightY + 26;
        int cardStride = 34;

        UpdateTuningPayload.StatKey[] keys = {
                UpdateTuningPayload.StatKey.CRUISE_FLIGHT_SCALE,
                UpdateTuningPayload.StatKey.ESCAPE_FLIGHT_SCALE,
                UpdateTuningPayload.StatKey.ATTACK_POWER_SCALE,
                UpdateTuningPayload.StatKey.MINING_SPEED_SCALE
        };
        float minScale = PlayerCultivationData.TuningState.MIN_SCALE;
        for (int i = 0; i < keys.length; i++) {
            final UpdateTuningPayload.StatKey statKey = keys[i];
            boolean adjustable = isTuningKeyUnlocked(statKey, realm);
            int cardY = cardStartY + i * cardStride;
            int btnBaseX = rx + rw - 64;
            int btnY = cardY + 15;

            XianxiaWidgets.XianxiaButton minusBtn = new XianxiaWidgets.XianxiaButton(
                    btnBaseX, btnY, 18, 13, Component.literal("-"), XianxiaWidgets.ButtonStyle.SUBTLE,
                    btn -> stepTuningScale(statKey, -1, minScale)
            );
            minusBtn.active = adjustable;
            this.addRenderableWidget(minusBtn);

            XianxiaWidgets.XianxiaButton plusBtn = new XianxiaWidgets.XianxiaButton(
                    btnBaseX + 20, btnY, 18, 13, Component.literal("+"), XianxiaWidgets.ButtonStyle.SUBTLE,
                    btn -> stepTuningScale(statKey, 1, minScale)
            );
            plusBtn.active = adjustable;
            this.addRenderableWidget(plusBtn);

            XianxiaWidgets.XianxiaButton maxBtn = new XianxiaWidgets.XianxiaButton(
                    btnBaseX + 40, btnY, 20, 13, Component.literal("满"), XianxiaWidgets.ButtonStyle.JADE,
                    btn -> applyTuningScale(statKey, PlayerCultivationData.TuningState.MAX_SCALE, minScale)
            );
            maxBtn.active = adjustable;
            this.addRenderableWidget(maxBtn);
        }
    }

    private static boolean isTuningKeyUnlocked(UpdateTuningPayload.StatKey key, int realmLevel) {
        return switch (key) {
            case CRUISE_FLIGHT_SCALE -> realmLevel >= 3;
            case ESCAPE_FLIGHT_SCALE -> realmLevel >= 4;
            case ATTACK_POWER_SCALE, MINING_SPEED_SCALE -> realmLevel >= 2;
        };
    }

    private void stepTuningScale(UpdateTuningPayload.StatKey key, int dir, float minScale) {
        float cur = getTuningScale(ClientCultivationCache.get(), key);
        applyTuningScale(key, PlayerCultivationData.TuningState.stepScale10Pct(cur, dir), minScale);
    }

    private void applyTuningScale(UpdateTuningPayload.StatKey key, float rawScale, float minScale) {
        float quantized = Math.round(rawScale * 100.0f) / 100.0f;
        float clamped = Mth.clamp(quantized, minScale, PlayerCultivationData.TuningState.MAX_SCALE);
        ClientCultivationCache.updateLocalTuning(key, clamped);
        PacketDistributor.sendToServer(new UpdateTuningPayload(key, clamped, false));
    }

    private static float getTuningScale(PlayerCultivationData d, UpdateTuningPayload.StatKey key) {
        var t = d.tuning();
        return switch (key) {
            case CRUISE_FLIGHT_SCALE -> t.cruiseFlightScale();
            case ESCAPE_FLIGHT_SCALE -> t.escapeFlightScale();
            case ATTACK_POWER_SCALE -> t.attackPowerScale();
            case MINING_SPEED_SCALE -> t.miningSpeedScale();
        };
    }

    private void buildSettingsButtons() {
        int bx = this.rightX + 14;
        int bw = this.rightW - 28;
        int by = this.rightY + 46;

        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                bx, by, bw, 20,
                Component.literal(AewcysImmortalityConfig.isHudEnabled() ? "江湖灵气 HUD：开启" : "江湖灵气 HUD：关闭"),
                AewcysImmortalityConfig.isHudEnabled() ? XianxiaWidgets.ButtonStyle.JADE : XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> {
                    AewcysImmortalityConfig.toggleHudEnabled();
                    this.rebuildWidgets();
                }
        ));

        int halfW = (bw - 8) / 2;
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                bx, by + 28, halfW, 19,
                Component.literal("名帖上移 ▲"),
                XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> {
                    AewcysImmortalityConfig.adjustHudOffsetY(-4);
                    this.rebuildWidgets();
                }
        ));
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                bx + halfW + 8, by + 28, halfW, 19,
                Component.literal("名帖下移 ▼"),
                XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> {
                    AewcysImmortalityConfig.adjustHudOffsetY(4);
                    this.rebuildWidgets();
                }
        ));
    }

    @Override
    public void tick() {
        super.tick();
        PlayerCultivationData latest = ClientCultivationCache.get();
        if (!latest.equals(lastSeenData)) {
            this.rebuildWidgets();
        }
    }

    @Override
    public void renderBackground(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(gg, mouseX, mouseY, partialTick);

        RenderSystem.enableBlend();
        gg.blit(XUANZHI_TEX, this.leftPos, this.topPos, this.panelW, this.panelH, 0, 0, 800, 480, 800, 480);
        RenderSystem.disableBlend();

        XianxiaWidgets.drawDivider(gg, this.leftPos + 18, this.topPos + 33, this.panelW - 36);
        XianxiaWidgets.drawInnerCard(gg, this.heroX, this.heroY, this.heroW, this.heroH, 0x6EFBF5E8, XianxiaWidgets.PAPER_BORDER);
        XianxiaWidgets.drawInnerCard(gg, this.rightX, this.rightY, this.rightW, this.rightH, 0x9AFDF9EF, XianxiaWidgets.PAPER_BORDER);
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        super.render(gg, mouseX, mouseY, partialTick);

        PlayerCultivationData d = ClientCultivationCache.get();
        String ageText = String.format("骨龄 %d 岁 · 寿元 %d/%d", d.ageYears(), d.ageYears(), d.maxLifespanYears());
        gg.drawString(this.font, ageText,
                this.leftPos + this.panelW - 66 - this.font.width(ageText),
                this.topPos + 16, XianxiaWidgets.INK_MUTED, false);

        if (showSettingsView) {
            renderSettingsView(gg);
        } else if (activeTab == 2 && d.realm().level() >= 1) {
            renderFiveStatsTab(gg, d, mouseX, mouseY);
        } else if (activeTab == 1 && d.realm().level() >= 2) {
            renderLoadoutTab(gg, d, mouseX, mouseY);
        } else {
            renderInnerVisionTab(gg, d, mouseX, mouseY);
        }
    }

    private void renderFiveStatsTab(GuiGraphics gg, PlayerCultivationData d, int mouseX, int mouseY) {
        MeridianDantianRenderer.renderHeroStage(gg, this.font, this.heroX, this.heroY, this.heroW, this.heroH, d, mouseX, mouseY);
        int rx = this.rightX + 10;
        int rw = this.rightW - 20;
        int ry = this.rightY + 8;
        var st = d.stats();
        var rules = ClientCultivationCache.getWorldRules();
        float s = rules.statPointEffectScale();

        gg.drawString(this.font, "【五元根骨 · 属性加点】", rx, ry, XianxiaWidgets.CINNABAR, false);
        String ptBadge = "待分配：" + st.unspentPoints() + " 点";
        int badgeCol = st.unspentPoints() > 0 ? 0xFF1F7A54 : XianxiaWidgets.INK_MUTED;
        gg.drawString(this.font, ptBadge, rx + rw - this.font.width(ptBadge), ry, badgeCol, false);
        XianxiaWidgets.drawDivider(gg, rx, ry + 13, rw);
        gg.drawString(this.font, "1-15点满额 · 16-30点七折 · 31+点四折（寿终轮回清零）", rx, ry + 16, XianxiaWidgets.INK_MUTED, false);

        String[] names = {"体魄", "锋芒", "神识", "气海", "道心"};
        String[] descTemplates = {
                "血量+%.0f%% · 减伤+%.1f%%",
                "物攻+%.0f%% · 采掘+%.0f%%",
                "法伤+%.0f%% · 神识+%.0f%%",
                "灵力+%.0f%% · 回灵+%.0f%%",
                "修速+%.0f%% · 抗毒+%.0f%%"
        };
        int rowStart = this.rightY + 34;
        int rowStride = 28;
        for (int i = 0; i < 5; i++) {
            int raw = st.getStat(i);
            double eff = PlayerCultivationData.StatsState.effectivePoints(raw);
            int y = rowStart + i * rowStride;
            XianxiaWidgets.drawInnerCard(gg, rx, y, rw, 25, 0xB8FBF5E8, XianxiaWidgets.PAPER_BORDER);

            String title = names[i] + "  " + raw;
            gg.drawString(this.font, title, rx + 6, y + 4, XianxiaWidgets.INK_DARK, false);
            String effect = switch (i) {
                case 0 -> String.format(descTemplates[0], eff * 4.0 * s, Math.min(60.0, eff * 1.2 * s));
                case 1 -> String.format(descTemplates[1], eff * 4.0 * s, eff * 2.5 * s);
                case 2 -> String.format(descTemplates[2], eff * 4.0 * s, eff * 4.0 * s);
                case 3 -> String.format(descTemplates[3], eff * 4.0 * s, eff * 3.5 * s);
                default -> String.format(descTemplates[4], eff * 3.5 * s, eff * 3.0 * s);
            };
            String fitEffect = this.font.plainSubstrByWidth(effect, Math.max(90, rw - 64));
            gg.drawString(this.font, fitEffect, rx + 6, y + 14, XianxiaWidgets.JADE_PRIMARY, false);
        }

        String foot = "提示：神识探矿留待功法阶段联动；当前总已投 " + st.totalAllocated() + " 点";
        gg.drawString(this.font, this.font.plainSubstrByWidth(foot, rw), rx, this.rightY + this.rightH - 12, XianxiaWidgets.INK_MUTED, false);
    }

    private void renderInnerVisionTab(GuiGraphics gg, PlayerCultivationData d, int mouseX, int mouseY) {
        MeridianDantianRenderer.renderHeroStage(gg, this.font, this.heroX, this.heroY, this.heroW, this.heroH, d, mouseX, mouseY);

        if (showTuningSubView && d.realm().level() >= 2) {
            renderTuningSubView(gg, d);
            return;
        }
        if (showDetailsSubView && d.canSeeSpiritRoots()) {
            renderSpiritAndAttributesSubView(gg, d, mouseX, mouseY);
            return;
        }

        int rx = this.rightX + 10;
        int rw = this.rightW - 20;
        int ry = this.rightY + 10;
        int realm = d.realm().level();

        // Block 1: Stage-appropriate realm & spirit summary (tight vertical rhythm, no future-realm spoilers)
        Component realmLine = Component.literal("当前境界：").append(d.realm().displayName());
        if (realm >= 1) {
            realmLine = realmLine.copy().append(Component.literal(" · "))
                    .append(CultivationRealm.subStageName(d.realm(), d.subStage()));
        }
        gg.drawString(this.font, realmLine, rx, ry, XianxiaWidgets.INK_DARK, false);

        if (!d.canSeeSpiritRoots()) {
            gg.drawString(this.font, "灵根：潜藏未显", rx, ry + 12, XianxiaWidgets.INK_MUTED, false);
            XianxiaWidgets.drawDivider(gg, rx, ry + 26, rw);
            gg.drawString(this.font, "【真实修仙 · 问道初启】", rx, ry + 34, XianxiaWidgets.CINNABAR, false);
            gg.drawString(this.font, "凡胎未开，尚不可吐纳灵气。", rx, ry + 48, XianxiaWidgets.INK_DARK, false);
            gg.drawString(this.font, "请持随身【测灵球】右键长按感应天地。", rx, ry + 61, XianxiaWidgets.JADE_PRIMARY, false);
            return;
        }

        boolean creative = isCreativeMode();
        String aptText = describeAptitude(d.aptitude(), creative);
        String rootSummary = "灵根：" + d.rootClassification().grade().displayName().getString()
                + " | 资质：" + aptText
                + (d.hongmengPhysique() ? " · 鸿蒙道体" : "");
        gg.drawString(this.font, rootSummary, rx, ry + 12, XianxiaWidgets.JADE_PRIMARY, false);

        int cursorY = ry + 24;
        if (realm >= 2) {
            gg.drawString(this.font, buildUnlockedFlightLine(d, creative), rx, cursorY, XianxiaWidgets.GOLD_ACCENT, false);
            cursorY += 12;
        }

        XianxiaWidgets.drawDivider(gg, rx, cursorY + 2, rw);
        int barY = cursorY + 7;

        // Block 2: Fixed-width aligned single-row progress bars with compact numeric readouts
        if (realm == 0) {
            float ratio = (float) Mth.clamp(d.cultivationXp() / 100.0, 0.0, 1.0);
            XianxiaWidgets.drawProgressBar(gg, this.font, rx, barY, rw, 7, ratio,
                    0xFF1F6E52, 0xFF47B386, "引气感灵", String.format("%.0f/100", d.cultivationXp()));
            if (d.cultivationXp() >= 100.0) {
                gg.drawString(this.font, "引气已圆融，点击下方【冲击炼气】踏入仙途。",
                        rx, barY + 16, XianxiaWidgets.CINNABAR, false);
            } else {
                gg.drawString(this.font, "制作【蒲团】放在地上右键打坐吐纳，满百即可突破。",
                        rx, barY + 16, XianxiaWidgets.INK_MUTED, false);
            }
            return;
        }

        double maxXp = Math.max(1.0, d.requiredXpForCurrentStage());
        float xpRatio = (float) Mth.clamp(d.cultivationXp() / maxXp, 0.0, 1.0);
        XianxiaWidgets.drawProgressBar(gg, this.font, rx, barY, rw, 7, xpRatio,
                0xFF1F6E52, 0xFF47B386, "修为吐纳", String.format("%.0f/%.0f", d.cultivationXp(), maxXp));

        double maxSp = this.minecraft != null && this.minecraft.player != null
                ? Math.max(1.0, CultivationLogic.getMaxSpiritEnergy(this.minecraft.player))
                : Math.max(1.0, d.realm().baseMaxSpiritEnergy());
        float spRatio = (float) Mth.clamp(d.spiritEnergy() / maxSp, 0.0, 1.0);
        XianxiaWidgets.drawProgressBar(gg, this.font, rx, barY + 14, rw, 7, spRatio,
                0xFF206C94, 0xFF56B4E0, "丹田灵力", String.format("%.0f/%.0f", d.spiritEnergy(), maxSp));

        float tox = d.pillToxicity();
        float toxRatio = Mth.clamp(tox / 100.0f, 0.0f, 1.0f);
        int toxDark = tox >= 50f ? 0xFFA62828 : (tox >= 25f ? 0xFF9E6418 : 0xFF6A5878);
        int toxBright = tox >= 50f ? 0xFFDB5858 : (tox >= 25f ? 0xFFD99A3B : 0xFFA086B8);
        int toxTextCol = tox >= 50f ? XianxiaWidgets.CINNABAR : (tox >= 25f ? XianxiaWidgets.GOLD_ACCENT : XianxiaWidgets.INK_MUTED);
        XianxiaWidgets.drawFixedProgressBar(gg, this.font, rx, barY + 28, rw,
                48, Math.min(82, Math.max(66, Math.round(rw * 0.28f))), 7,
                toxRatio, toxDark, toxBright, "丹毒积郁", String.format("%.0f/100", tox), toxTextCol);

        int statusY = barY + 44;
        long nowTick = this.minecraft != null && this.minecraft.level != null ? this.minecraft.level.getGameTime() : 0L;
        double insight = this.minecraft != null && this.minecraft.player != null
                ? CultivationAPI.getInsight(this.minecraft.player) : 10.0;
        String mindDesc = describeMindset(d.mindset(), d.dao().isMindsetLocked(nowTick), creative);
        String insDesc = describeInsight(insight, creative);
        String mindLine = "心境：" + mindDesc + " · 悟性：" + insDesc;
        gg.drawString(this.font, this.font.plainSubstrByWidth(mindLine, rw), rx, statusY,
                (d.mindset() < 20f || d.mindset() > 85f) && !d.dao().isMindsetLocked(nowTick)
                        ? XianxiaWidgets.CINNABAR : XianxiaWidgets.INK_DARK, false);

        String extraStatus = buildExtraStatusLine(d, nowTick, creative);
        if (!extraStatus.isEmpty()) {
            gg.drawString(this.font, this.font.plainSubstrByWidth(extraStatus, rw),
                    rx, statusY + 12, tox >= 50f ? XianxiaWidgets.CINNABAR : XianxiaWidgets.JADE_PRIMARY, false);
        }
    }

    private static String buildExtraStatusLine(PlayerCultivationData d, long nowTick, boolean creative) {
        StringBuilder sb = new StringBuilder();
        if (d.pillToxicity() >= 50.0f) {
            sb.append(creative ? "丹毒过半(吐纳-25%)" : "丹毒淤积·灵脉滞涩");
        }
        if (d.lifecycle().hasNirvanaShield()) {
            if (!sb.isEmpty()) sb.append(" · ");
            sb.append("涅槃护魂:就绪");
        }
        long traitRem = d.lifecycle().immortalTraitExpireTick() - nowTick;
        if (traitRem > 0L) {
            if (!sb.isEmpty()) sb.append(" · ");
            sb.append(creative
                    ? "天品道韵:" + Math.max(1L, traitRem / 20L) + "s"
                    : "天品道韵·萦绕周身");
        }
        long wardRem = d.dao().tribulationWardExpireTick() - nowTick;
        if (wardRem > 0L) {
            if (!sb.isEmpty()) sb.append(" · ");
            sb.append(creative
                    ? "护劫:+" + Math.round(d.dao().tribulationWardBonus() * 100f) + "%"
                    : "护劫灵光·护体");
        }
        if (sb.isEmpty() && d.lifecycle().breakthroughBoostTier() >= d.realm().level() + 1) {
            sb.append("破境丹药护脉:已蓄力");
        }
        return sb.toString();
    }

    private void renderTuningSubView(GuiGraphics gg, PlayerCultivationData d) {
        int rx = this.rightX + 10;
        int rw = this.rightW - 20;
        int ry = this.rightY + 8;
        int realm = d.realm().level();

        gg.drawString(this.font, "【神通数值调控】", rx, ry, XianxiaWidgets.CINNABAR, false);
        XianxiaWidgets.drawDivider(gg, rx, ry + 14, rw);

        float minScale = PlayerCultivationData.TuningState.MIN_SCALE;
        int cardStartY = this.rightY + 26;
        int cardStride = 34;

        renderTuningSliderCard(
                gg, rx, cardStartY, rw, "御空平飞极速",
                realm >= 3
                        ? String.format("常态 %s/[Ctrl]%s 格/秒 (%d%%)",
                        formatBps(FlightHandler.getEffectiveBaseBps(d)),
                        formatBps(FlightHandler.getEffectiveCtrlSprintBps(d)),
                        Math.round(d.tuning().cruiseFlightScale() * 100.0f))
                        : "筑基御剑：创造均速 (~11/20)",
                d.tuning().cruiseFlightScale(), minScale, realm >= 3, 0xFF1F6E52, 0xFF47B386
        );

        float effEscape = FlightHandler.getEffectiveEscapeBps(d);
        var tier = EscapeLightWorldRenderer.resolveSpeedTierInfo(effEscape);
        String escapeMetric = realm >= 4
                ? String.format("%s 格/秒·%s (%d%%)", formatBps(effEscape), tier.name(),
                Math.round(d.tuning().escapeFlightScale() * 100.0f))
                : "元婴期解锁化虹";
        int fillLight = realm >= 4 ? (0xFF000000 | (tier.primaryRgb()[0] << 16) | (tier.primaryRgb()[1] << 8) | tier.primaryRgb()[2]) : 0xFF8C8476;
        renderTuningSliderCard(
                gg, rx, cardStartY + cardStride, rw, "身化遁光倍率",
                escapeMetric,
                realm >= 4 ? d.tuning().escapeFlightScale() : 0.0f, minScale, realm >= 4, 0xFF8C5B10, fillLight
        );

        double atkMult = this.minecraft != null && this.minecraft.player != null
                ? CultivationAPI.getEffectiveAttackMultiplier(this.minecraft.player) : 1.0;
        double spellPow = this.minecraft != null && this.minecraft.player != null
                ? CultivationAPI.getSpellPower(this.minecraft.player) * d.tuning().attackPowerScale() : 1.0;
        renderTuningSliderCard(
                gg, rx, cardStartY + cardStride * 2, rw, "攻伐神通威能",
                String.format("近战×%.2f · 法攻%.2f (%d%%)", atkMult, spellPow,
                        Math.round(d.tuning().attackPowerScale() * 100.0f)),
                d.tuning().attackPowerScale(), minScale, realm >= 2, 0xFF8A2B2B, 0xFFD9534F
        );

        float mineMult = this.minecraft != null && this.minecraft.player != null
                ? CultivationAPI.getEffectiveMiningSpeedMultiplier(this.minecraft.player) : 1.0f;
        renderTuningSliderCard(
                gg, rx, cardStartY + cardStride * 3, rw, "破障采掘灵效",
                String.format("采掘×%.2f (%d%%)", mineMult,
                        Math.round(d.tuning().miningSpeedScale() * 100.0f)),
                d.tuning().miningSpeedScale(), minScale, realm >= 2, 0xFF285F8A, 0xFF56B4E0
        );

        String tip = realm >= 4
                ? "提示：开启 [F] 化虹时，滚轮可直接调速并同步调节耗灵"
                : (realm == 3 ? "提示：金丹可调御空平飞，元婴后解锁 [F] 化虹"
                    : "提示：筑基起可调攻伐与采掘，金丹解锁御空，元婴解锁化虹");
        gg.drawString(this.font, tip, rx, this.rightY + this.rightH - 12, XianxiaWidgets.INK_MUTED, false);
    }

    private void renderTuningSliderCard(GuiGraphics gg, int x, int y, int w, String title, String metricText,
                                        float value, float minVal, boolean active, int fillDark, int fillBright) {
        XianxiaWidgets.drawInnerCard(gg, x, y, w, 31, 0xB8FBF5E8, XianxiaWidgets.PAPER_BORDER);
        gg.drawString(this.font, title, x + 6, y + 3, XianxiaWidgets.INK_DARK, false);
        int metricCol = active ? XianxiaWidgets.JADE_PRIMARY : XianxiaWidgets.INK_MUTED;
        String fitMetric = this.font.plainSubstrByWidth(metricText, Math.max(80, w - 82));
        gg.drawString(this.font, fitMetric, x + w - 6 - this.font.width(fitMetric), y + 3, metricCol, false);

        int trackX = x + 6;
        int trackY = y + 18;
        int trackW = w - 74;
        int trackH = 6;
        gg.fill(trackX, trackY, trackX + trackW, trackY + trackH, 0xFFDFD5BF);
        XianxiaWidgets.drawBorder(gg, trackX, trackY, trackW, trackH, 0xFFA28E68);
        if (active) {
            float maxVal = PlayerCultivationData.TuningState.MAX_SCALE;
            float ratio = Mth.clamp((value - minVal) / Math.max(0.01f, maxVal - minVal), 0.0f, 1.0f);
            int fillW = Math.round(trackW * ratio);
            if (fillW > 1) {
                gg.fillGradient(trackX + 1, trackY + 1, trackX + fillW - 1, trackY + trackH - 1, fillBright, fillDark);
            }
            int knobX = Mth.clamp(trackX + fillW - 2, trackX, trackX + trackW - 4);
            gg.fill(knobX, trackY - 2, knobX + 4, trackY + trackH + 2, 0xFFD9A642);
            XianxiaWidgets.drawBorder(gg, knobX, trackY - 2, 4, trackH + 4, 0xFF3E2D16);
        }
    }

    private void renderSpiritAndAttributesSubView(GuiGraphics gg, PlayerCultivationData d, int mouseX, int mouseY) {
        int rx = this.rightX + 12;
        int ry = this.rightY + 10;
        gg.drawString(this.font, "【五行灵脉与道体属性】", rx, ry, XianxiaWidgets.CINNABAR, false);
        XianxiaWidgets.drawDivider(gg, rx, ry + 16, this.rightW - 24);

        int wheelDiam = Mth.clamp(Math.min(this.rightW - 155, this.rightH - 52), 80, 120);
        int wcx = rx + wheelDiam / 2 + 4;
        int wcy = ry + 32 + wheelDiam / 2;
        SpiritRootArrayWidget.render(gg, this.font, wcx, wcy, wheelDiam, d.spiritRoots(), mouseX, mouseY, true);
        XianxiaWidgets.drawCenteredInk(gg, this.font, "悬停灵珠察看比重", wcx, wcy + wheelDiam / 2 + 6, XianxiaWidgets.INK_MUTED);

        int ax = wcx + wheelDiam / 2 + 14;
        int ay = ry + 26;
        if (this.minecraft != null && this.minecraft.player != null) {
            var p = this.minecraft.player;
            boolean creative = isCreativeMode();
            long nowTick = this.minecraft.level != null ? this.minecraft.level.getGameTime() : 0L;
            double maxSp = p.getAttributeValue(AewcysImmortalityRegistries.MAX_SPIRIT_ENERGY);
            double regen = p.getAttributeValue(AewcysImmortalityRegistries.SPIRIT_REGEN);
            double spellPow = p.getAttributeValue(AewcysImmortalityRegistries.SPELL_POWER);
            double insight = p.getAttributeValue(AewcysImmortalityRegistries.INSIGHT);
            double cultSpeed = p.getAttributeValue(AewcysImmortalityRegistries.CULTIVATION_SPEED);
            double sense = p.getAttributeValue(AewcysImmortalityRegistries.SPIRITUAL_SENSE_RANGE);
            double atk = p.getAttributeValue(Attributes.ATTACK_DAMAGE);
            double armor = p.getAttributeValue(Attributes.ARMOR);
            double toxRes = p.getAttributeValue(AewcysImmortalityRegistries.TOXICITY_RESISTANCE);
            double tribMit = p.getAttributeValue(AewcysImmortalityRegistries.TRIBULATION_MITIGATION);

            String[] lines = creative
                    ? new String[]{
                            String.format("灵力上限：%.0f  (回灵 %.1f/s)", maxSp, regen),
                            String.format("法术威能：%.2fx  ·  悟性：%.0f", spellPow, insight),
                            String.format("修炼倍率：%.2fx  ·  神识：%.0f 格", cultSpeed, sense),
                            String.format("物攻/护甲：%.1f / %.1f  (锻体 %.0f)", atk, armor, d.bodyTemper()),
                            String.format("心境：%.0f  ·  丹毒：%.0f%% (抗性%.0f%%)", d.mindset(), d.pillToxicity(), toxRes * 100.0),
                            String.format("渡劫减伤：%.0f%%  ·  第 %d 世", tribMit * 100.0, d.reincarnationCount()),
                            String.format("亲和%%：金%d 木%d 水%d 火%d 土%d",
                                    d.dao().affinity(0), d.dao().affinity(1), d.dao().affinity(2), d.dao().affinity(3), d.dao().affinity(4))
                    }
                    : new String[]{
                            String.format("灵力上限：%.0f  (回灵 %.1f/s)", maxSp, regen),
                            "灵脉：" + d.rootClassification().grade().displayName().getString()
                                    + " · 资质：" + describeAptitude(d.aptitude(), false),
                            "心境：" + describeMindset(d.mindset(), d.dao().isMindsetLocked(nowTick), false)
                                    + " · 悟性：" + describeInsight(insight, false),
                            "功法吞吐：" + describeCultSpeed(cultSpeed) + " · 神识：" + describeSense(sense),
                            "神通攻伐：" + describeSpellFlavor(spellPow) + " · 锻体：" + describeBodyFlavor(armor, d.bodyTemper()),
                            "辟毒渡劫：" + describeDefenseWardFlavor(toxRes, tribMit) + " · 第 " + d.reincarnationCount() + " 世",
                            describeAffinityFlavor(d)
                    };
            int maxLineW = Math.max(80, this.rightX + this.rightW - 8 - ax);
            for (int i = 0; i < lines.length; i++) {
                gg.drawString(this.font, this.font.plainSubstrByWidth(lines[i], maxLineW),
                        ax, ay + i * 15, XianxiaWidgets.INK_DARK, false);
            }
        }
    }

    private void renderLoadoutTab(GuiGraphics gg, PlayerCultivationData d, int mouseX, int mouseY) {
        int realm = d.realm().level();
        int lx = this.heroX + 8;
        int ly = this.heroY + 10;
        gg.drawString(this.font, "【御空神通】", lx, ly, XianxiaWidgets.CINNABAR, false);
        XianxiaWidgets.drawDivider(gg, lx, ly + 12, this.heroW - 16);

        int textY = ly + 19;
        if (realm == 2) {
            gg.drawString(this.font, "筑基 · 御剑飞行", lx, textY, XianxiaWidgets.JADE_PRIMARY, false);
            gg.drawString(this.font, "[Ctrl] 疾飞 · 禁遁光", lx, textY + 12, XianxiaWidgets.INK_MUTED, false);
        } else if (realm == 3) {
            gg.drawString(this.font, "金丹 · 御空遁光", lx, textY, XianxiaWidgets.JADE_PRIMARY, false);
            gg.drawString(this.font, "[Ctrl] 疾飞 · [F] 化虹", lx, textY + 12, XianxiaWidgets.INK_DARK, false);
            gg.drawString(this.font, "遁光时滚轮调速", lx, textY + 24, XianxiaWidgets.INK_MUTED, false);
        } else {
            gg.drawString(this.font, "元婴+ · 凌虚化虹", lx, textY, XianxiaWidgets.GOLD_ACCENT, false);
            gg.drawString(this.font, "[Ctrl] 疾飞 · [F] 化虹", lx, textY + 12, XianxiaWidgets.INK_DARK, false);
            gg.drawString(this.font, "滚轮调速 · 光随速变", lx, textY + 24, XianxiaWidgets.INK_MUTED, false);
        }

        CultivationLoadoutData loadout = ClientCultivationCache.getLoadout();
        ItemStack natalSword = loadout.getSwordSlot();
        int previewY = this.heroY + this.heroH - 46;
        if (!natalSword.isEmpty()) {
            gg.pose().pushPose();
            gg.pose().translate(this.heroX + this.heroW / 2.0f - 16.0f, previewY - 12.0f, 0.0f);
            gg.pose().scale(2.0f, 2.0f, 1.0f);
            gg.renderItem(natalSword, 0, 0);
            gg.pose().popPose();
        }
        String rawSwordNote = natalSword.isEmpty() ? "本命剑匣：空" : "剑匣：" + natalSword.getHoverName().getString();
        String swordNote = this.font.plainSubstrByWidth(rawSwordNote, Math.max(48, this.heroW - 12));
        XianxiaWidgets.drawCenteredInk(gg, this.font, swordNote, this.heroX + this.heroW / 2, this.heroY + this.heroH - 16, XianxiaWidgets.JADE_PRIMARY);

        // Right Stage: 4 Artifact Slots + 9x4 Backpack Picker (NO JEI)
        XianxiaWidgets.drawCenteredInk(gg, this.font, "点选下方行囊长剑置入首格，点击已装法宝可卸下",
                this.rightX + this.rightW / 2, this.rightY + 10, XianxiaWidgets.INK_DARK);

        ItemStack hoveredStack = ItemStack.EMPTY;
        for (int i = 0; i < CultivationLoadoutData.SLOT_COUNT; i++) {
            int sx = this.loadoutBaseX + i * 46;
            int sy = this.loadoutBaseY;
            XianxiaWidgets.drawLoadoutSlotFrame(gg, sx, sy, i == 0);
            if (selectedLoadoutSlot == i) {
                XianxiaWidgets.drawBorder(gg, sx - 8, sy - 8, 32, 32, XianxiaWidgets.CINNABAR);
            }
            ItemStack st = loadout.get(i);
            if (!st.isEmpty()) {
                gg.renderItem(st, sx, sy);
                gg.renderItemDecorations(this.font, st, sx, sy);
            }
            XianxiaWidgets.drawCenteredInk(gg, this.font, SLOT_TITLES[i], sx + 8, sy + 27,
                    i == 0 ? XianxiaWidgets.GOLD_ACCENT : XianxiaWidgets.INK_MUTED);
            if (mouseX >= sx - 6 && mouseX <= sx + 22 && mouseY >= sy - 6 && mouseY <= sy + 22 && !st.isEmpty()) {
                hoveredStack = st;
            }
        }

        gg.drawString(this.font, "随身行囊（点击长剑一键入匣）",
                this.invBaseX, this.invBaseY - 14, XianxiaWidgets.INK_MUTED, false);

        if (this.minecraft != null && this.minecraft.player != null) {
            var inv = this.minecraft.player.getInventory();
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 9; c++) {
                    int idx = 9 + r * 9 + c;
                    int sx = this.invBaseX + c * 20;
                    int sy = this.invBaseY + r * 20;
                    ItemStack st = inv.getItem(idx);
                    boolean swordHighlight = selectedLoadoutSlot == 0 && st.is(ItemTags.SWORDS);
                    XianxiaWidgets.drawBackpackSlotFrame(gg, sx, sy, swordHighlight);
                    if (!st.isEmpty()) {
                        gg.renderItem(st, sx, sy);
                        gg.renderItemDecorations(this.font, st, sx, sy);
                        if (mouseX >= sx - 1 && mouseX < sx + 17 && mouseY >= sy - 1 && mouseY < sy + 17) {
                            hoveredStack = st;
                        }
                    }
                }
            }
            for (int c = 0; c < 9; c++) {
                int sx = this.invBaseX + c * 20;
                int sy = this.invBaseY + 62;
                ItemStack st = inv.getItem(c);
                boolean swordHighlight = selectedLoadoutSlot == 0 && st.is(ItemTags.SWORDS);
                XianxiaWidgets.drawBackpackSlotFrame(gg, sx, sy, swordHighlight);
                if (!st.isEmpty()) {
                    gg.renderItem(st, sx, sy);
                    gg.renderItemDecorations(this.font, st, sx, sy);
                    if (mouseX >= sx - 1 && mouseX < sx + 17 && mouseY >= sy - 1 && mouseY < sy + 17) {
                        hoveredStack = st;
                    }
                }
            }
        }

        if (!hoveredStack.isEmpty()) {
            gg.renderTooltip(this.font, hoveredStack, mouseX, mouseY);
        }
    }

    private void renderSettingsView(GuiGraphics gg) {
        MeridianDantianRenderer.renderHeroStage(gg, this.font, this.heroX, this.heroY, this.heroW, this.heroH,
                ClientCultivationCache.get(), -1, -1);

        int rx = this.rightX + 14;
        int ry = this.rightY + 16;
        gg.drawString(this.font, "【天道法则与快捷键设置】", rx, ry, XianxiaWidgets.CINNABAR, false);
        XianxiaWidgets.drawDivider(gg, rx, ry + 16, this.rightW - 28);

        gg.drawString(this.font, "当前左上名帖纵距：" + AewcysImmortalityConfig.hudOffsetY() + " px",
                rx, ry + 90, XianxiaWidgets.INK_MUTED, false);

        String[] rules = {
                "· 时光流逝：0.5 游戏日 = 1 寿元年",
                "· 大限轮回：寿尽自动转世重修",
                "· [K] 打开内视道身面板",
                "· 蒲团打坐：右键坐上【蒲团】自动吐纳（[Shift] 起身）",
                "· [F] 金丹后御空切换遁光（飞时滚轮调速）"
        };
        for (int i = 0; i < rules.length; i++) {
            gg.drawString(this.font, rules[i], rx, ry + 114 + i * 17, XianxiaWidgets.INK_DARK, false);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        PlayerCultivationData d = ClientCultivationCache.get();
        if (activeTab == 0 && showTuningSubView && !showSettingsView && d.realm().level() >= 2 && button == 0) {
            UpdateTuningPayload.StatKey hit = hitTestTuningSlider(mouseX, mouseY, d.realm().level());
            if (hit != null) {
                draggingTuningKey = hit;
                updateSliderFromMouse(hit, mouseX);
                return true;
            }
        }
        if (activeTab == 1 && !showSettingsView && d.realm().level() >= 2 && button == 0) {
            CultivationLoadoutData loadout = ClientCultivationCache.getLoadout();
            for (int i = 0; i < CultivationLoadoutData.SLOT_COUNT; i++) {
                int sx = this.loadoutBaseX + i * 46;
                int sy = this.loadoutBaseY;
                if (mouseX >= sx - 8 && mouseX <= sx + 24 && mouseY >= sy - 8 && mouseY <= sy + 24) {
                    if (!loadout.get(i).isEmpty()) {
                        PacketDistributor.sendToServer(new EquipLoadoutPayload(-1, i, true));
                    } else {
                        selectedLoadoutSlot = i;
                    }
                    return true;
                }
            }
            if (this.minecraft != null && this.minecraft.player != null) {
                for (int r = 0; r < 3; r++) {
                    for (int c = 0; c < 9; c++) {
                        int sx = this.invBaseX + c * 20;
                        int sy = this.invBaseY + r * 20;
                        if (mouseX >= sx - 2 && mouseX < sx + 18 && mouseY >= sy - 2 && mouseY < sy + 18) {
                            PacketDistributor.sendToServer(new EquipLoadoutPayload(9 + r * 9 + c, selectedLoadoutSlot, false));
                            return true;
                        }
                    }
                }
                for (int c = 0; c < 9; c++) {
                    int sx = this.invBaseX + c * 20;
                    int sy = this.invBaseY + 62;
                    if (mouseX >= sx - 2 && mouseX < sx + 18 && mouseY >= sy - 2 && mouseY < sy + 18) {
                        PacketDistributor.sendToServer(new EquipLoadoutPayload(c, selectedLoadoutSlot, false));
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingTuningKey != null && button == 0) {
            updateSliderFromMouse(draggingTuningKey, mouseX);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (draggingTuningKey != null && button == 0) {
            draggingTuningKey = null;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private UpdateTuningPayload.StatKey hitTestTuningSlider(double mouseX, double mouseY, int realmLevel) {
        int rx = this.rightX + 10;
        int rw = this.rightW - 20;
        int trackX = rx + 6;
        int trackW = rw - 74;
        int cardStartY = this.rightY + 26;
        int cardStride = 34;
        UpdateTuningPayload.StatKey[] keys = {
                UpdateTuningPayload.StatKey.CRUISE_FLIGHT_SCALE,
                UpdateTuningPayload.StatKey.ESCAPE_FLIGHT_SCALE,
                UpdateTuningPayload.StatKey.ATTACK_POWER_SCALE,
                UpdateTuningPayload.StatKey.MINING_SPEED_SCALE
        };
        for (int i = 0; i < keys.length; i++) {
            if (!isTuningKeyUnlocked(keys[i], realmLevel)) {
                continue;
            }
            int trackY = cardStartY + i * cardStride + 18;
            if (mouseX >= trackX - 3 && mouseX <= trackX + trackW + 3 && mouseY >= trackY - 5 && mouseY <= trackY + 11) {
                return keys[i];
            }
        }
        return null;
    }

    private void updateSliderFromMouse(UpdateTuningPayload.StatKey key, double mouseX) {
        int rx = this.rightX + 10;
        int rw = this.rightW - 20;
        int trackX = rx + 6;
        int trackW = rw - 74;
        float ratio = Mth.clamp((float) ((mouseX - trackX) / Math.max(1, trackW)), 0.0f, 1.0f);
        float minVal = PlayerCultivationData.TuningState.MIN_SCALE;
        applyTuningScale(key, Mth.lerp(ratio, minVal, PlayerCultivationData.TuningState.MAX_SCALE), minVal);
    }

    private boolean isCreativeMode() {
        return this.minecraft != null && this.minecraft.player != null && this.minecraft.player.isCreative();
    }

    private static String describeAptitude(int aptitude, boolean creative) {
        String tier;
        if (aptitude >= 150) tier = "万古仙胚";
        else if (aptitude >= 130) tier = "天纵奇才";
        else if (aptitude >= 115) tier = "出类拔萃";
        else if (aptitude >= 100) tier = "上佳之姿";
        else if (aptitude >= 85) tier = "颇具灵慧";
        else if (aptitude >= 70) tier = "中人之姿";
        else tier = "凡骨平庸";
        return creative ? aptitude + "(" + tier + ")" : tier;
    }

    private static String describeMindset(float mindset, boolean locked, boolean creative) {
        String desc;
        if (locked) {
            desc = "明心不染(锁稳)";
        } else if (mindset >= 48.0f && mindset <= 57.0f) {
            desc = "虚静清明";
        } else if (mindset >= 40.0f && mindset <= 65.0f) {
            desc = "古井无波";
        } else if (mindset >= 25.0f && mindset < 40.0f) {
            desc = "微感懈怠";
        } else if (mindset < 25.0f) {
            desc = "道心消沉";
        } else if (mindset <= 80.0f) {
            desc = "意动微澜";
        } else {
            desc = "躁火攻心";
        }
        return creative ? String.format("%.0f(%s)", mindset, desc) : desc;
    }

    private static String describeInsight(double insight, boolean creative) {
        String tier;
        if (insight >= 110.0) tier = "慧根天纵";
        else if (insight >= 75.0) tier = "灵台通明";
        else if (insight >= 50.0) tier = "炉火纯青";
        else if (insight >= 35.0) tier = "融会贯通";
        else if (insight >= 25.0) tier = "心领神会";
        else if (insight >= 18.0) tier = "略有小成";
        else if (insight >= 12.0) tier = "初窥门径";
        else tier = "蒙昧初开";
        return creative ? String.format("%.0f(%s)", insight, tier) : tier;
    }

    private static String describeCultSpeed(double mult) {
        if (mult >= 3.2) return "吐纳如鲸";
        if (mult >= 2.0) return "一日千里";
        if (mult >= 1.2) return "顺畅明快";
        return "循序渐进";
    }

    private static String describeSense(double range) {
        if (range >= 48.0) return "神念覆域";
        if (range >= 24.0) return "洞若观火";
        if (range >= 10.0) return "灵觉敏锐";
        return "耳聪目明";
    }

    private static String describeSpellFlavor(double spellPow) {
        if (spellPow >= 2.6) return "移山填海";
        if (spellPow >= 1.9) return "威震八方";
        if (spellPow >= 1.35) return "真元凝实";
        return "初具法威";
    }

    private static String describeBodyFlavor(double armor, float temper) {
        double score = armor + temper * 0.12;
        if (score >= 22.0) return "万劫难伤";
        if (score >= 12.0) return "铜皮铁骨";
        if (score >= 5.0) return "筋骨强健";
        return "凡躯初炼";
    }

    private static String describeDefenseWardFlavor(double toxRes, double tribMit) {
        if (tribMit >= 0.25 || toxRes >= 1.45) return "万法难侵";
        if (tribMit >= 0.10 || toxRes >= 1.20) return "辟毒御雷";
        return "脏腑稳固";
    }

    private static String describeAffinityFlavor(PlayerCultivationData d) {
        String[] names = {"金", "木", "水", "火", "土"};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5; i++) {
            int val = d.dao().affinity(i);
            if (val > 0) {
                if (!sb.isEmpty()) sb.append(" · ");
                String depth = val >= 60 ? "浓烈" : (val >= 25 ? "淳厚" : "初显");
                sb.append(names[i]).append("行").append(depth);
            }
        }
        return sb.isEmpty() ? "五行亲和：尚待灵丹温养" : "亲和蕴灵：" + sb;
    }

    private static String formatBps(float bps) {
        return bps < 10.0f ? String.format("%.1f", bps) : String.format("%.0f", bps);
    }

    private String buildUnlockedFlightLine(PlayerCultivationData d, boolean creative) {
        int r = d.realm().level();
        FlightHandler.FlightEligibility elig = this.minecraft != null && this.minecraft.player != null
                ? FlightHandler.getFlightEligibility(this.minecraft.player, d)
                : FlightHandler.FlightEligibility.DISABLED;
        if (r == 2) {
            return elig.canFly()
                    ? "御剑飞行：剑意乘风 · 凌空起飞（筑基禁遁光）"
                    : "御剑飞行：请于【法宝·剑匣】置剑或手持长剑";
        }
        if (r == 3) {
            if (creative) {
                return String.format("金丹御空：%.0f 格/秒 · 化虹 %.0f 格/秒（滚轮调速）",
                        elig.baseBps(), elig.escapeBps());
            }
            var tier = EscapeLightWorldRenderer.resolveSpeedTierInfo(elig.escapeBps());
            String pace = elig.baseBps() >= 36f ? "疾风掠影" : (elig.baseBps() >= 18f ? "乘风而行" : "漫步云端");
            return "金丹御空：" + pace + " · 化虹·" + tier.name();
        }
        var tier = EscapeLightWorldRenderer.resolveSpeedTierInfo(elig.escapeBps());
        if (creative) {
            return String.format("凌虚御风：%.0f 格/秒 · 化虹 %.0f（%s）", elig.baseBps(), elig.escapeBps(), tier.name());
        }
        String skyPace = elig.baseBps() >= 80f ? "踏空惊鸿" : (elig.baseBps() >= 32f ? "凌虚渡云" : "闲庭踏空");
        return "凌虚御风：" + skyPace + " · 化虹·" + tier.name();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
