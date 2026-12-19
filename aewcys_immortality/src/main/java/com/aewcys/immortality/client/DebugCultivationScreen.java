package com.aewcys.immortality.client;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.BodyElement;
import com.aewcys.immortality.api.CultivationRealm;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.client.ui.SpiritRootArrayWidget;
import com.aewcys.immortality.client.ui.XianxiaWidgets;
import com.aewcys.immortality.network.DebugActionPayload;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * Refined Sandbox Debug Console opened by DebugRealmItem (造化试道简):
 * All actions update state live without closing the screen so alchemy pills can be tested smoothly.
 */
public class DebugCultivationScreen extends Screen {
    private static final ResourceLocation PANEL_TEX = ResourceLocation.fromNamespaceAndPath(
            AewcysImmortalityMod.MODID, "textures/gui/xuanzhi_scroll.png");

    private static final int PANEL_W = 384;
    private static final int PANEL_H = 236;

    private int selectedRealm = 0;
    private int selectedSub = 0;
    private PlayerCultivationData lastSeenData = ClientCultivationCache.get();

    public DebugCultivationScreen() {
        super(Component.translatable("screen.aewcys_immortality.debug.title"));
    }

    @Override
    protected void init() {
        PlayerCultivationData data = ClientCultivationCache.get();
        lastSeenData = data;
        selectedRealm = data.realm().level();
        selectedSub = data.subStage();

        int left = this.width / 2 - PANEL_W / 2;
        int top = this.height / 2 - PANEL_H / 2;

        // Left Column: 8-Realm Jump Matrix + SubStage + Lifespan/Toxicity/Reincarnation controls
        int lx = left + 18;
        for (int r = 0; r <= 7; r++) {
            final int realmIdx = r;
            CultivationRealm cr = CultivationRealm.fromLevel(r);
            boolean active = selectedRealm == realmIdx;
            this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                    lx + (r % 2) * 86, top + 40 + (r / 2) * 20, 82, 18,
                    cr.displayName(),
                    active ? XianxiaWidgets.ButtonStyle.CRIMSON_GOLD : XianxiaWidgets.ButtonStyle.JADE,
                    btn -> {
                        selectedRealm = realmIdx;
                        PacketDistributor.sendToServer(new DebugActionPayload(
                                DebugActionPayload.Op.SET_REALM, selectedRealm, selectedSub, 0f, List.of()
                        ));
                    }
            ));
        }

        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                lx, top + 124, 82, 18,
                Component.literal("小阶：" + CultivationRealm.subStageName(CultivationRealm.fromLevel(selectedRealm), selectedSub).getString()),
                XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> {
                    selectedSub = (selectedSub + 1) % 4;
                    PacketDistributor.sendToServer(new DebugActionPayload(
                            DebugActionPayload.Op.SET_REALM, selectedRealm, selectedSub, 0f, List.of()
                    ));
                }
        ));

        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                lx + 86, top + 124, 82, 18,
                Component.literal("填满修为灵力"),
                XianxiaWidgets.ButtonStyle.JADE,
                btn -> PacketDistributor.sendToServer(new DebugActionPayload(
                        DebugActionPayload.Op.FILL_XP_AND_SPIRIT, 0, 0, 0f, List.of()
                ))
        ));

        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                lx, top + 145, 82, 18,
                Component.literal("丹毒 +25"),
                XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> PacketDistributor.sendToServer(new DebugActionPayload(
                        DebugActionPayload.Op.SET_TOXICITY, 0, 0,
                        Math.min(100f, ClientCultivationCache.get().pillToxicity() + 25f), List.of()
                ))
        ));

        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                lx + 86, top + 145, 82, 18,
                Component.literal("清空丹毒"),
                XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> PacketDistributor.sendToServer(new DebugActionPayload(
                        DebugActionPayload.Op.SET_TOXICITY, 0, 0, 0f, List.of()
                ))
        ));

        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                lx, top + 166, 82, 18,
                Component.literal("大限前 1 岁"),
                XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> {
                    int almost = Math.max(1, ClientCultivationCache.get().maxLifespanYears() - 1);
                    PacketDistributor.sendToServer(new DebugActionPayload(
                            DebugActionPayload.Op.SET_AGE_YEARS, almost, 0, 0f, List.of()
                    ));
                }
        ));

        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                lx + 86, top + 166, 82, 18,
                Component.literal("寿元 +50 岁"),
                XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> PacketDistributor.sendToServer(new DebugActionPayload(
                        DebugActionPayload.Op.ADD_LIFESPAN_YEARS, 50, 0, 0f, List.of()
                ))
        ));

        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                lx, top + 188, 82, 19,
                Component.literal("强制轮回"),
                XianxiaWidgets.ButtonStyle.CRIMSON_GOLD,
                btn -> PacketDistributor.sendToServer(new DebugActionPayload(
                        DebugActionPayload.Op.TRIGGER_REINCARNATION, 0, 0, 0f, List.of()
                ))
        ));

        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                lx + 86, top + 188, 82, 19,
                Component.literal("重置开局"),
                XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> {
                    PacketDistributor.sendToServer(new DebugActionPayload(
                            DebugActionPayload.Op.RESET_TO_UNDECIDED, 0, 0, 0f, List.of()
                    ));
                    this.onClose();
                }
        ));

        // Right Column: Element Root presets + per-element +100 fine-tuning
        int rx = left + 202;
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                rx, top + 145, 53, 18,
                Component.literal("杂五根"),
                XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> PacketDistributor.sendToServer(new DebugActionPayload(
                        DebugActionPayload.Op.SET_ROOTS, 0, 0, 0f, List.of(260, 240, 210, 170, 120)
                ))
        ));
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                rx + 56, top + 145, 53, 18,
                Component.literal("火天根"),
                XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> PacketDistributor.sendToServer(new DebugActionPayload(
                        DebugActionPayload.Op.SET_ROOTS, 0, 0, 0f, List.of(40, 40, 40, 840, 40)
                ))
        ));
        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                rx + 112, top + 145, 53, 18,
                Component.literal("混元根"),
                XianxiaWidgets.ButtonStyle.SUBTLE,
                btn -> PacketDistributor.sendToServer(new DebugActionPayload(
                        DebugActionPayload.Op.SET_ROOTS, 0, 0, 0f, List.of(200, 200, 200, 200, 200)
                ))
        ));

        for (int e = 0; e < 5; e++) {
            final int elemIdx = e;
            BodyElement el = BodyElement.fromIndex(e);
            this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                    rx + e * 33, top + 168, 31, 18,
                    Component.literal("+" + el.displayName().getString()),
                    XianxiaWidgets.ButtonStyle.JADE,
                    btn -> {
                        int[] next = BodyElement.applySpiritRootBoost1000(
                                BodyElement.toArray(ClientCultivationCache.get().spiritRoots()), elemIdx, 120);
                        PacketDistributor.sendToServer(new DebugActionPayload(
                                DebugActionPayload.Op.SET_ROOTS, 0, 0, 0f, BodyElement.normalizeToList(next)
                        ));
                    }
            ));
        }

        this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                rx, top + 189, 165, 18,
                Component.literal("打开【修身内视面板 [K]】"),
                XianxiaWidgets.ButtonStyle.JADE,
                btn -> ClientHooks.openCultivationOrStartScreen()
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
        int left = this.width / 2 - PANEL_W / 2;
        int top = this.height / 2 - PANEL_H / 2;

        RenderSystem.enableBlend();
        gg.blit(PANEL_TEX, left, top, PANEL_W, PANEL_H, 0, 0, 800, 480, 800, 480);
        RenderSystem.disableBlend();

        XianxiaWidgets.drawInnerCard(gg, left + 14, top + 28, 174, 192, 0xBBFBF5E8, XianxiaWidgets.PAPER_BORDER);
        XianxiaWidgets.drawInnerCard(gg, left + 194, top + 28, 176, 192, 0xBBFBF5E8, XianxiaWidgets.PAPER_BORDER);
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        super.render(gg, mouseX, mouseY, partialTick);
        PlayerCultivationData d = ClientCultivationCache.get();
        int cx = this.width / 2;
        int left = cx - PANEL_W / 2;
        int top = this.height / 2 - PANEL_H / 2;

        String title = "造化试道简 · 修仙状态调试沙盒";
        gg.drawString(this.font, title, cx - this.font.width(title) / 2, top + 12, XianxiaWidgets.CINNABAR, false);
        XianxiaWidgets.drawDivider(gg, left + 18, top + 23, PANEL_W - 36);

        String leftHead = "境界与寿元调节";
        String rightHead = "五行灵脉沙盒（+灵根微调）";
        gg.drawString(this.font, leftHead, left + 101 - this.font.width(leftHead) / 2, top + 30, XianxiaWidgets.JADE_PRIMARY, false);
        gg.drawString(this.font, rightHead, left + 282 - this.font.width(rightHead) / 2, top + 30, XianxiaWidgets.GOLD_ACCENT, false);

        SpiritRootArrayWidget.render(gg, this.font, left + 282, top + 90, 96, d.spiritRoots(), mouseX, mouseY, true);

        String summary = String.format("当前：%s · 寿元 %d/%d · 丹毒 %.0f",
                d.realm().displayName().getString(), d.ageYears(), d.maxLifespanYears(), d.pillToxicity());
        gg.drawString(this.font, summary, left + 101 - this.font.width(summary) / 2, top + 210, XianxiaWidgets.INK_DARK, false);

        double insightVal = this.minecraft != null && this.minecraft.player != null
                ? com.aewcys.immortality.api.CultivationAPI.getInsight(this.minecraft.player) : 10.0;
        String detailSummary = String.format("资质:%d · 心境:%.0f · 悟性:%.0f",
                d.aptitude(), d.mindset(), insightVal);
        gg.drawString(this.font, detailSummary, left + 282 - this.font.width(detailSummary) / 2, top + 210, XianxiaWidgets.INK_DARK, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
