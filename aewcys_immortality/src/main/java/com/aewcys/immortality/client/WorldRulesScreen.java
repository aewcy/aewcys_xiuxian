package com.aewcys.immortality.client;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.WorldCultivationRules;
import com.aewcys.immortality.client.ui.XianxiaWidgets;
import com.aewcys.immortality.network.UpdateWorldRulesPayload;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * OP / Creative-only [\] world-rule tuning screen ("天道调律") for mapmakers & hosts.
 * Allows adjusting realm HP/power/spirit curves, cross-realm suppression, flight cost, and 5-stat rules live.
 */
public class WorldRulesScreen extends Screen {
    private static final ResourceLocation XUANZHI_TEX = ResourceLocation.fromNamespaceAndPath(
            AewcysImmortalityMod.MODID, "textures/gui/xuanzhi_scroll.png");

    private WorldCultivationRules draft;
    private int panelW;
    private int panelH;
    private int leftPos;
    private int topPos;

    public WorldRulesScreen() {
        super(Component.translatable("screen.aewcys_immortality.world_rules.title"));
        this.draft = ClientCultivationCache.getWorldRules();
    }

    @Override
    protected void init() {
        super.init();
        this.panelW = Mth.clamp(Math.round(this.width * 0.72f), 400, 560);
        this.panelH = Math.min(Math.max(240, this.height - 6), Mth.clamp(Math.round(this.height * 0.86f), 288, 386));
        this.leftPos = (this.width - this.panelW) / 2;
        this.topPos = (this.height - this.panelH) / 2;

        int padX = 18;
        int innerW = this.panelW - padX * 2;

        // Preset strip
        int pGap = 6;
        int pW = (innerW - pGap * 3) / 4;
        int pY = this.topPos + 34;
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                this.leftPos + padX, pY, pW, 17, Component.literal("低倍率"), XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> { draft = WorldCultivationRules.PRESET_RESTRAINED; this.rebuildWidgets(); }
        ));
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                this.leftPos + padX + (pW + pGap), pY, pW, 17, Component.literal("标准"), XianxiaWidgets.ButtonStyle.JADE,
                btn -> { draft = WorldCultivationRules.DEFAULT; this.rebuildWidgets(); }
        ));
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                this.leftPos + padX + (pW + pGap) * 2, pY, pW, 17, Component.literal("高倍率"), XianxiaWidgets.ButtonStyle.CRIMSON_GOLD,
                btn -> { draft = WorldCultivationRules.PRESET_OVERPOWERED; this.rebuildWidgets(); }
        ));
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                this.leftPos + padX + (pW + pGap) * 3, pY, pW, 17, Component.literal("恢复默认"), XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> { draft = WorldCultivationRules.DEFAULT; this.rebuildWidgets(); }
        ));

        // 2-column compact rule rows (8 numeric + 4 toggles)
        int colGap = 12;
        int colW = (innerW - colGap) / 2;
        int leftCol = this.leftPos + padX;
        int rightCol = leftCol + colW + colGap;
        int rowStart = pY + 26;
        int rowH = 26;

        addFloatRow(leftCol, rowStart, colW, "血量倍率", -0.25f, 0.25f, 0.1f, 5.0f,
                () -> draft.healthScale(),
                v -> draft = new WorldCultivationRules(v, draft.powerScale(), draft.spiritScale(), draft.realmSuppressionRatio(),
                        draft.flightCostScale(), draft.pointsPerSubStage(), draft.majorBreakthroughPointsScalePct(),
                        draft.grantQualityBonusPoints(), draft.statPointEffectScale(),
                        draft.fallImmuneAtGoldenCore(), draft.envResistAtGoldenCore(), draft.vanillaBossAsQiRefining(), draft.deathPenaltyMode()));
        addFloatRow(leftCol, rowStart + rowH, colW, "攻击/法伤倍率", -0.25f, 0.25f, 0.1f, 5.0f,
                () -> draft.powerScale(),
                v -> draft = new WorldCultivationRules(draft.healthScale(), v, draft.spiritScale(), draft.realmSuppressionRatio(),
                        draft.flightCostScale(), draft.pointsPerSubStage(), draft.majorBreakthroughPointsScalePct(),
                        draft.grantQualityBonusPoints(), draft.statPointEffectScale(),
                        draft.fallImmuneAtGoldenCore(), draft.envResistAtGoldenCore(), draft.vanillaBossAsQiRefining(), draft.deathPenaltyMode()));
        addFloatRow(leftCol, rowStart + rowH * 2, colW, "灵力/回灵倍率", -0.25f, 0.25f, 0.1f, 5.0f,
                () -> draft.spiritScale(),
                v -> draft = new WorldCultivationRules(draft.healthScale(), draft.powerScale(), v, draft.realmSuppressionRatio(),
                        draft.flightCostScale(), draft.pointsPerSubStage(), draft.majorBreakthroughPointsScalePct(),
                        draft.grantQualityBonusPoints(), draft.statPointEffectScale(),
                        draft.fallImmuneAtGoldenCore(), draft.envResistAtGoldenCore(), draft.vanillaBossAsQiRefining(), draft.deathPenaltyMode()));
        addFloatRow(leftCol, rowStart + rowH * 3, colW, "跨境减伤/每境", -0.05f, 0.05f, 0.0f, 0.90f,
                () -> draft.realmSuppressionRatio(),
                v -> draft = new WorldCultivationRules(draft.healthScale(), draft.powerScale(), draft.spiritScale(), v,
                        draft.flightCostScale(), draft.pointsPerSubStage(), draft.majorBreakthroughPointsScalePct(),
                        draft.grantQualityBonusPoints(), draft.statPointEffectScale(),
                        draft.fallImmuneAtGoldenCore(), draft.envResistAtGoldenCore(), draft.vanillaBossAsQiRefining(), draft.deathPenaltyMode()));

        addFloatRow(rightCol, rowStart, colW, "飞行耗灵倍率", -0.2f, 0.2f, 0.1f, 5.0f,
                () -> draft.flightCostScale(),
                v -> draft = new WorldCultivationRules(draft.healthScale(), draft.powerScale(), draft.spiritScale(), draft.realmSuppressionRatio(),
                        v, draft.pointsPerSubStage(), draft.majorBreakthroughPointsScalePct(),
                        draft.grantQualityBonusPoints(), draft.statPointEffectScale(),
                        draft.fallImmuneAtGoldenCore(), draft.envResistAtGoldenCore(), draft.vanillaBossAsQiRefining(), draft.deathPenaltyMode()));
        addIntRow(rightCol, rowStart + rowH, colW, "每小阶点数", -1, 1, 0, 5,
                () -> draft.pointsPerSubStage(),
                v -> draft = new WorldCultivationRules(draft.healthScale(), draft.powerScale(), draft.spiritScale(), draft.realmSuppressionRatio(),
                        draft.flightCostScale(), v, draft.majorBreakthroughPointsScalePct(),
                        draft.grantQualityBonusPoints(), draft.statPointEffectScale(),
                        draft.fallImmuneAtGoldenCore(), draft.envResistAtGoldenCore(), draft.vanillaBossAsQiRefining(), draft.deathPenaltyMode()));
        addIntRow(rightCol, rowStart + rowH * 2, colW, "大境点数%", -25, 25, 0, 300,
                () -> draft.majorBreakthroughPointsScalePct(),
                v -> draft = new WorldCultivationRules(draft.healthScale(), draft.powerScale(), draft.spiritScale(), draft.realmSuppressionRatio(),
                        draft.flightCostScale(), draft.pointsPerSubStage(), v,
                        draft.grantQualityBonusPoints(), draft.statPointEffectScale(),
                        draft.fallImmuneAtGoldenCore(), draft.envResistAtGoldenCore(), draft.vanillaBossAsQiRefining(), draft.deathPenaltyMode()));
        addFloatRow(rightCol, rowStart + rowH * 3, colW, "五维收益倍率", -0.1f, 0.1f, 0.1f, 3.0f,
                () -> draft.statPointEffectScale(),
                v -> draft = new WorldCultivationRules(draft.healthScale(), draft.powerScale(), draft.spiritScale(), draft.realmSuppressionRatio(),
                        draft.flightCostScale(), draft.pointsPerSubStage(), draft.majorBreakthroughPointsScalePct(),
                        draft.grantQualityBonusPoints(), v,
                        draft.fallImmuneAtGoldenCore(), draft.envResistAtGoldenCore(), draft.vanillaBossAsQiRefining(), draft.deathPenaltyMode()));

        // Boolean rule toggles
        int togY = rowStart + rowH * 4 + 6;
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                leftCol, togY, colW, 18,
                Component.literal("破境品质奖点：" + (draft.grantQualityBonusPoints() ? "开" : "关")),
                draft.grantQualityBonusPoints() ? XianxiaWidgets.ButtonStyle.JADE : XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> {
                    draft = new WorldCultivationRules(draft.healthScale(), draft.powerScale(), draft.spiritScale(),
                            draft.realmSuppressionRatio(), draft.flightCostScale(), draft.pointsPerSubStage(),
                            draft.majorBreakthroughPointsScalePct(), !draft.grantQualityBonusPoints(),
                            draft.statPointEffectScale(), draft.fallImmuneAtGoldenCore(),
                            draft.envResistAtGoldenCore(), draft.vanillaBossAsQiRefining(), draft.deathPenaltyMode());
                    this.rebuildWidgets();
                }
        ));
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                rightCol, togY, colW, 18,
                Component.literal("金丹免摔落：" + (draft.fallImmuneAtGoldenCore() ? "开" : "关")),
                draft.fallImmuneAtGoldenCore() ? XianxiaWidgets.ButtonStyle.JADE : XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> {
                    draft = new WorldCultivationRules(draft.healthScale(), draft.powerScale(), draft.spiritScale(),
                            draft.realmSuppressionRatio(), draft.flightCostScale(), draft.pointsPerSubStage(),
                            draft.majorBreakthroughPointsScalePct(), draft.grantQualityBonusPoints(),
                            draft.statPointEffectScale(), !draft.fallImmuneAtGoldenCore(),
                            draft.envResistAtGoldenCore(), draft.vanillaBossAsQiRefining(), draft.deathPenaltyMode());
                    this.rebuildWidgets();
                }
        ));
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                leftCol, togY + 23, colW, 18,
                Component.literal("金丹岩浆/爆炸10%：" + (draft.envResistAtGoldenCore() ? "开" : "关")),
                draft.envResistAtGoldenCore() ? XianxiaWidgets.ButtonStyle.JADE : XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> {
                    draft = new WorldCultivationRules(draft.healthScale(), draft.powerScale(), draft.spiritScale(),
                            draft.realmSuppressionRatio(), draft.flightCostScale(), draft.pointsPerSubStage(),
                            draft.majorBreakthroughPointsScalePct(), draft.grantQualityBonusPoints(),
                            draft.statPointEffectScale(), draft.fallImmuneAtGoldenCore(),
                            !draft.envResistAtGoldenCore(), draft.vanillaBossAsQiRefining(), draft.deathPenaltyMode());
                    this.rebuildWidgets();
                }
        ));
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                rightCol, togY + 23, colW, 18,
                Component.literal("原版强怪视作炼气：" + (draft.vanillaBossAsQiRefining() ? "开" : "关")),
                draft.vanillaBossAsQiRefining() ? XianxiaWidgets.ButtonStyle.JADE : XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> {
                    draft = new WorldCultivationRules(draft.healthScale(), draft.powerScale(), draft.spiritScale(),
                            draft.realmSuppressionRatio(), draft.flightCostScale(), draft.pointsPerSubStage(),
                            draft.majorBreakthroughPointsScalePct(), draft.grantQualityBonusPoints(),
                            draft.statPointEffectScale(), draft.fallImmuneAtGoldenCore(),
                            draft.envResistAtGoldenCore(), !draft.vanillaBossAsQiRefining(), draft.deathPenaltyMode());
                    this.rebuildWidgets();
                }
        ));

        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                leftCol, togY + 46, innerW, 19,
                Component.literal("死亡惩罚规则：" + draft.deathPenaltyLabel() + "（点此切换：一死重修 / 跌落一境 / 保留修为）"),
                draft.deathPenaltyMode() == WorldCultivationRules.DEATH_REINCARNATE
                        ? XianxiaWidgets.ButtonStyle.CRIMSON_GOLD
                        : (draft.deathPenaltyMode() == WorldCultivationRules.DEATH_DROP_REALM
                        ? XianxiaWidgets.ButtonStyle.JADE : XianxiaWidgets.ButtonStyle.SUBTLE),
                btn -> {
                    draft = draft.withDeathPenalty((draft.deathPenaltyMode() + 1) % 3);
                    this.rebuildWidgets();
                }
        ));

        // Bottom actions
        int botY = this.topPos + this.panelH - 28;
        int saveW = 140;
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                this.leftPos + this.panelW / 2 - saveW - 6, botY, saveW, 20,
                Component.literal("保存并同步全服"),
                XianxiaWidgets.ButtonStyle.CRIMSON_GOLD,
                btn -> {
                    PacketDistributor.sendToServer(new UpdateWorldRulesPayload(draft));
                    this.onClose();
                }
        ));
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                this.leftPos + this.panelW / 2 + 6, botY, 76, 20,
                Component.literal("取消"),
                XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> this.onClose()
        ));
    }

    private void addFloatRow(int x, int y, int w, String label, float down, float up, float min, float max,
                             java.util.function.Supplier<Float> getter, java.util.function.Consumer<Float> setter) {
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                x + w - 44, y + 3, 20, 16, Component.literal("-"), XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> {
                    setter.accept(Mth.clamp(Math.round((getter.get() + down) * 100.0f) / 100.0f, min, max));
                    this.rebuildWidgets();
                }
        ));
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                x + w - 21, y + 3, 20, 16, Component.literal("+"), XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> {
                    setter.accept(Mth.clamp(Math.round((getter.get() + up) * 100.0f) / 100.0f, min, max));
                    this.rebuildWidgets();
                }
        ));
    }

    private void addIntRow(int x, int y, int w, String label, int down, int up, int min, int max,
                           java.util.function.Supplier<Integer> getter, java.util.function.Consumer<Integer> setter) {
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                x + w - 44, y + 3, 20, 16, Component.literal("-"), XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> {
                    setter.accept(Mth.clamp(getter.get() + down, min, max));
                    this.rebuildWidgets();
                }
        ));
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                x + w - 21, y + 3, 20, 16, Component.literal("+"), XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> {
                    setter.accept(Mth.clamp(getter.get() + up, min, max));
                    this.rebuildWidgets();
                }
        ));
    }

    @Override
    public void renderBackground(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(gg, mouseX, mouseY, partialTick);
        RenderSystem.enableBlend();
        gg.blit(XUANZHI_TEX, this.leftPos, this.topPos, this.panelW, this.panelH, 0, 0, 800, 480, 800, 480);
        RenderSystem.disableBlend();
        XianxiaWidgets.drawDivider(gg, this.leftPos + 18, this.topPos + 29, this.panelW - 36);
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        super.render(gg, mouseX, mouseY, partialTick);
        int padX = 18;
        int innerW = this.panelW - padX * 2;
        int colGap = 12;
        int colW = (innerW - colGap) / 2;
        int leftCol = this.leftPos + padX;
        int rightCol = leftCol + colW + colGap;
        int rowStart = this.topPos + 60;
        int rowH = 26;

        gg.drawString(this.font, "天道调律 · 世界规则设置（仅房主/OP/创造）",
                this.leftPos + padX, this.topPos + 14, XianxiaWidgets.CINNABAR, false);
        String hint = "[\\] 开关 · 雷电不受境界减伤";
        gg.drawString(this.font, hint, this.leftPos + this.panelW - padX - this.font.width(hint),
                this.topPos + 14, XianxiaWidgets.INK_MUTED, false);

        drawValRow(gg, leftCol, rowStart, colW, "血量倍率", String.format("×%.2f", draft.healthScale()));
        drawValRow(gg, leftCol, rowStart + rowH, colW, "攻击/法伤倍率", String.format("×%.2f", draft.powerScale()));
        drawValRow(gg, leftCol, rowStart + rowH * 2, colW, "灵力/回灵倍率", String.format("×%.2f", draft.spiritScale()));
        drawValRow(gg, leftCol, rowStart + rowH * 3, colW, "跨境减伤/每境", Math.round(draft.realmSuppressionRatio() * 100.0f) + "%");

        drawValRow(gg, rightCol, rowStart, colW, "飞行耗灵倍率", String.format("×%.2f", draft.flightCostScale()));
        drawValRow(gg, rightCol, rowStart + rowH, colW, "每小阶点数", draft.pointsPerSubStage() + " 点");
        drawValRow(gg, rightCol, rowStart + rowH * 2, colW, "大境点数%", draft.majorBreakthroughPointsScalePct() + "%");
        drawValRow(gg, rightCol, rowStart + rowH * 3, colW, "五维收益倍率", String.format("×%.2f", draft.statPointEffectScale()));

        String foot = String.format("真仙基准 · 血量 %d · 攻击 ×%.0f · 每高一境减伤 %d%% · 死亡：%s",
                Math.round(3200.0f * draft.healthScale()),
                120.0f * draft.powerScale(),
                Math.round(draft.realmSuppressionRatio() * 100.0f),
                draft.deathPenaltyLabel());
        gg.drawString(this.font, foot,
                this.leftPos + (this.panelW - this.font.width(foot)) / 2,
                this.topPos + this.panelH - 46, XianxiaWidgets.JADE_PRIMARY, false);
    }

    private void drawValRow(GuiGraphics gg, int x, int y, int w, String label, String value) {
        XianxiaWidgets.drawInnerCard(gg, x, y, w, 22, 0xB8FBF5E8, XianxiaWidgets.PAPER_BORDER);
        gg.drawString(this.font, label, x + 6, y + 7, XianxiaWidgets.INK_DARK, false);
        gg.drawString(this.font, value, x + w - 49 - this.font.width(value), y + 7, XianxiaWidgets.JADE_PRIMARY, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
