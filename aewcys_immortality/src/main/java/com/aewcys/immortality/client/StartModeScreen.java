package com.aewcys.immortality.client;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.BodyElement;
import com.aewcys.immortality.api.StartMode;
import com.aewcys.immortality.api.WorldCultivationRules;
import com.aewcys.immortality.client.ui.SpiritRootArrayWidget;
import com.aewcys.immortality.client.ui.XianxiaWidgets;
import com.aewcys.immortality.network.SelectStartModePayload;
import com.aewcys.immortality.network.UpdateWorldRulesPayload;
import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * Dual-scroll Start Mode Selection Screen:
 * - Left scroll: Normal Mode with live Five-Element Spirit Root Array preview & aptitude choice
 * - Right scroll: True Cultivation Mode with Spirit Testing Orb awakening ritual
 */
public class StartModeScreen extends Screen {
    private static final ResourceLocation PANEL_TEX = ResourceLocation.fromNamespaceAndPath(
            AewcysImmortalityMod.MODID, "textures/gui/xuanzhi_scroll.png");

    private static final int PANEL_W = 384;
    private static final int PANEL_H = 252;

    private static final String[] PRESET_NAMES = {
            "均衡混元",
            "锐金天灵根",
            "青木天灵根",
            "坎水天灵根",
            "离火天灵根",
            "厚土天灵根",
            "火木双灵根"
    };
    private static final int[][] PRESET_ROOTS = {
            {200, 200, 200, 200, 200},
            {820, 45, 45, 45, 45},
            {45, 820, 45, 45, 45},
            {45, 45, 820, 45, 45},
            {45, 45, 45, 820, 45},
            {45, 45, 45, 45, 820},
            {60, 410, 60, 410, 60}
    };
    private static final int[] APTITUDES = {90, 100, 115, 130};
    private static final String[] APTITUDE_LABELS = {"凡资 · 90", "中资 · 100", "上资 · 115", "绝世 · 130"};

    private int presetIdx = 0;
    private int aptitudeIdx = 1;
    private int deathPenaltyDraft = WorldCultivationRules.DEATH_REINCARNATE;

    public StartModeScreen() {
        super(Component.translatable("screen.aewcys_immortality.start_mode.title"));
        this.deathPenaltyDraft = ClientCultivationCache.getWorldRules().deathPenaltyMode();
    }

    private boolean canEditWorldRule() {
        return this.minecraft != null && this.minecraft.player != null
                && (this.minecraft.player.isCreative()
                || this.minecraft.player.hasPermissions(2)
                || this.minecraft.hasSingleplayerServer());
    }

    private void syncDeathRuleIfPrivileged() {
        if (!canEditWorldRule()) {
            return;
        }
        WorldCultivationRules cur = ClientCultivationCache.getWorldRules();
        if (cur.deathPenaltyMode() != deathPenaltyDraft) {
            WorldCultivationRules updated = cur.withDeathPenalty(deathPenaltyDraft);
            ClientCultivationCache.setWorldRules(updated);
            PacketDistributor.sendToServer(new UpdateWorldRulesPayload(updated));
        }
    }

    @Override
    protected void init() {
        int left = this.width / 2 - PANEL_W / 2;
        int top = this.height / 2 - PANEL_H / 2;

        // Left Scroll: Normal Mode controls
        int lx = left + 22;
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                lx, top + 148, 160, 18,
                Component.literal("灵根预设：" + PRESET_NAMES[presetIdx]),
                XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> {
                    presetIdx = (presetIdx + 1) % PRESET_NAMES.length;
                    btn.setMessage(Component.literal("灵根预设：" + PRESET_NAMES[presetIdx]));
                }
        ));

        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                lx, top + 169, 160, 18,
                Component.literal("先天资质：" + APTITUDE_LABELS[aptitudeIdx]),
                XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> {
                    aptitudeIdx = (aptitudeIdx + 1) % APTITUDES.length;
                    btn.setMessage(Component.literal("先天资质：" + APTITUDE_LABELS[aptitudeIdx]));
                }
        ));

        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                lx, top + 192, 160, 21,
                Component.literal("正常入道 · 踏入仙途"),
                XianxiaWidgets.ButtonStyle.JADE,
                btn -> {
                    syncDeathRuleIfPrivileged();
                    int[] r = PRESET_ROOTS[presetIdx];
                    PacketDistributor.sendToServer(new SelectStartModePayload(
                            StartMode.NORMAL,
                            List.of(r[0], r[1], r[2], r[3], r[4]),
                            APTITUDES[aptitudeIdx]
                    ));
                    this.onClose();
                }
        ));

        // Right Scroll: True Cultivation Mode confirm
        int rx = left + 202;
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                rx, top + 192, 160, 21,
                Component.literal("真实修仙 · 问道测灵"),
                XianxiaWidgets.ButtonStyle.CRIMSON_GOLD,
                btn -> {
                    syncDeathRuleIfPrivileged();
                    PacketDistributor.sendToServer(new SelectStartModePayload(
                            StartMode.TRUE_CULTIVATION,
                            List.of(200, 200, 200, 200, 200),
                            100
                    ));
                    this.onClose();
                }
        ));

        // Bottom World Death Rule bar (editable ONLY by Host / OP / Creative)
        if (canEditWorldRule()) {
            this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                    left + 14, top + 224, PANEL_W - 28, 19,
                    Component.literal("全服死亡规则：" + WorldCultivationRules.deathPenaltyLabel(deathPenaltyDraft)
                            + "（房主/OP可调：一死重修 / 跌落一境 / 保留修为）"),
                    deathPenaltyDraft == WorldCultivationRules.DEATH_REINCARNATE
                            ? XianxiaWidgets.ButtonStyle.CRIMSON_GOLD
                            : (deathPenaltyDraft == WorldCultivationRules.DEATH_DROP_REALM
                            ? XianxiaWidgets.ButtonStyle.JADE : XianxiaWidgets.ButtonStyle.SUBTLE),
                    btn -> {
                        deathPenaltyDraft = (deathPenaltyDraft + 1) % 3;
                        syncDeathRuleIfPrivileged();
                        this.rebuildWidgets();
                    }
            ));
        }
    }

    @Override
    public void renderBackground(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(gg, mouseX, mouseY, partialTick);
        int left = this.width / 2 - PANEL_W / 2;
        int top = this.height / 2 - PANEL_H / 2;

        RenderSystem.enableBlend();
        gg.blit(PANEL_TEX, left, top, PANEL_W, PANEL_H, 0, 0, 800, 480, 800, 480);
        RenderSystem.disableBlend();

        XianxiaWidgets.drawInnerCard(gg, left + 14, top + 34, 176, 184, 0xBBFBF5E8, XianxiaWidgets.PAPER_BORDER);
        XianxiaWidgets.drawInnerCard(gg, left + 194, top + 34, 176, 184, 0xBBFDF7EA, XianxiaWidgets.GOLD_ACCENT);
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        super.render(gg, mouseX, mouseY, partialTick);
        int cx = this.width / 2;
        int left = cx - PANEL_W / 2;
        int top = this.height / 2 - PANEL_H / 2;

        gg.drawString(this.font, Component.literal("道途初启 · 选择本世修仙方式"),
                cx - this.font.width("道途初启 · 选择本世修仙方式") / 2, top + 12, XianxiaWidgets.CINNABAR, false);
        XianxiaWidgets.drawDivider(gg, left + 18, top + 24, PANEL_W - 36);

        // Left Scroll content + Five-Element Spirit Root preview wheel
        int lcx = left + 102;
        String leftHead = "【正常模式 · 自选根骨】";
        gg.drawString(this.font, leftHead, lcx - this.font.width(leftHead) / 2, top + 40, XianxiaWidgets.JADE_PRIMARY, false);
        int[] pr = PRESET_ROOTS[presetIdx];
        List<Integer> preview = BodyElement.normalizeToList(pr);
        SpiritRootArrayWidget.render(gg, this.font, lcx, top + 98, 92, preview, mouseX, mouseY, true);

        // Right Scroll content + Spirit Testing Orb showcase
        int rcx = left + 282;
        String rightHead = "【真实修仙 · 天命测灵】";
        gg.drawString(this.font, rightHead, rcx - this.font.width(rightHead) / 2, top + 40, XianxiaWidgets.GOLD_ACCENT, false);
        ItemStack orbStack = new ItemStack(AewcysImmortalityRegistries.SPIRIT_TESTING_ORB.get());
        gg.pose().pushPose();
        gg.pose().translate(rcx - 16, top + 62, 0);
        gg.pose().scale(2.0f, 2.0f, 1.0f);
        gg.renderItem(orbStack, 0, 0);
        gg.pose().popPose();

        if (!canEditWorldRule()) {
            String ruleText = "当前世界死亡规则：" + ClientCultivationCache.getWorldRules().deathPenaltyLabel() + "（由房主/OP统一设置）";
            gg.drawString(this.font, ruleText, cx - this.font.width(ruleText) / 2, top + 229, XianxiaWidgets.INK_MUTED, false);
        }

        String[] rightLines = {
                "开局隐去先天灵根与资质",
                "随身获赠一枚【测灵球】",
                "长按感应天地后显化命格",
                "凡胎初寿：75 ~ 105 岁",
                "每 0.5 游戏日增长一岁"
        };
        int[] lineYs = {106, 120, 134, 152, 166};
        int[] lineCols = {
                XianxiaWidgets.INK_DARK,
                XianxiaWidgets.JADE_PRIMARY,
                XianxiaWidgets.INK_MUTED,
                XianxiaWidgets.CINNABAR,
                XianxiaWidgets.INK_MUTED
        };
        for (int i = 0; i < rightLines.length; i++) {
            gg.drawString(this.font, rightLines[i], rcx - this.font.width(rightLines[i]) / 2,
                    top + lineYs[i], lineCols[i], false);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
