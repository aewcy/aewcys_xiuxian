package com.aewcys.immortality.client;

import com.aewcys.immortality.AewcysImmortalityConfig;
import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.CultivationAPI;
import com.aewcys.immortality.api.CultivationLoadoutData;
import com.aewcys.immortality.api.CultivationRealm;
import com.aewcys.immortality.api.GongfaDefinition;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.client.ui.MeridianDantianRenderer;
import com.aewcys.immortality.client.ui.SpiritRootArrayWidget;
import com.aewcys.immortality.client.ui.XianxiaWidgets;
import com.aewcys.immortality.logic.CultivationLogic;
import com.aewcys.immortality.logic.FlightHandler;
import com.aewcys.immortality.network.CultivationActionPayload;
import com.aewcys.immortality.network.EquipGongfaPayload;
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
 * - Tab 1 (功法·心诀): Equip learned cultivation manuals (requires main Gongfa to meditate or consume XP pills).
 * - Tab 2 (法宝·剑匣, Realm >= 2): 4 carved artifact slots + zero-JEI 9x4 backpack click-to-equip grid.
 */
public class CultivationMainScreen extends Screen {
    private static final ResourceLocation XUANZHI_TEX = ResourceLocation.fromNamespaceAndPath(
            AewcysImmortalityMod.MODID, "textures/gui/xuanzhi_scroll.png");

    private static final String[] SLOT_TITLES = {"本命剑匣", "护身法宝", "辅修灵宝", "遁法术诀"};

    private int activeTab = 0; // 0 = Inner Vision, 1 = Gongfa, 2 = Loadout (Realm >= 2)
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

    // Loadout slot layout coordinates (when activeTab == 2)
    private int invBaseX;
    private int invBaseY;
    private final int[] loadoutSlotX = new int[CultivationLoadoutData.SLOT_COUNT];
    private final int[] loadoutSlotY = new int[CultivationLoadoutData.SLOT_COUNT];
    private int loadoutPreviewX;
    private int loadoutPreviewY;
    private int loadoutPreviewW;
    private int loadoutPreviewH;
    private int breakBtnX;
    private int breakBtnY;
    private int breakBtnW;
    private int breakBtnH;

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
        boolean gongfaUnlocked = this.lastSeenData.canCultivate() || !this.lastSeenData.gongfa().learnedIds().isEmpty();
        if (!gongfaUnlocked && activeTab == 1) {
            activeTab = 0;
        }
        if (realm < 2 && activeTab == 2) {
            activeTab = 0;
        }
        if (activeTab > 2 || activeTab < 0) {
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
        this.heroW = Mth.clamp(Math.round(this.panelW * (activeTab == 2 ? 0.25f : 0.26f)), 108, 150);
        this.heroH = contentH;

        int gap = 10;
        this.rightX = this.heroX + this.heroW + gap;
        this.rightY = this.heroY;
        this.rightW = this.leftPos + this.panelW - padX - this.rightX;
        this.rightH = contentH;

        // Symmetrical Artifact Altar above the 9x4 backpack grid:
        // Left 2 slots (本命剑匣, 护身法宝) | Center seated portrait | Right 2 slots (辅修灵宝, 遁法术诀)
        this.invBaseX = this.rightX + Math.max(8, (this.rightW - 180) / 2);
        this.invBaseY = this.rightY + this.rightH - 90;

        int altarTop = this.rightY + 24;
        int altarBottom = this.invBaseY - 22;
        int altarH = Math.max(76, altarBottom - altarTop);
        int centerX = this.rightX + this.rightW / 2;
        this.loadoutPreviewW = Mth.clamp(Math.min(this.rightW - 148, altarH - 4), 56, 108);
        this.loadoutPreviewH = Mth.clamp(altarH - 2, 68, 128);
        this.loadoutPreviewX = centerX - this.loadoutPreviewW / 2;
        this.loadoutPreviewY = altarTop + (altarH - this.loadoutPreviewH) / 2;

        int colOffset = this.loadoutPreviewW / 2 + 26;
        int rowTopY = this.loadoutPreviewY + Math.max(8, this.loadoutPreviewH / 4 - 8);
        int rowBotY = this.loadoutPreviewY + Math.max(rowTopY - this.loadoutPreviewY + 38, (this.loadoutPreviewH * 3) / 4 - 10);
        // 0 = Sword (top-left), 1 = Defense (bottom-left), 2 = Auxiliary (top-right), 3 = Technique (bottom-right)
        this.loadoutSlotX[0] = centerX - colOffset - 8;
        this.loadoutSlotY[0] = rowTopY;
        this.loadoutSlotX[1] = centerX - colOffset - 8;
        this.loadoutSlotY[1] = rowBotY;
        this.loadoutSlotX[2] = centerX + colOffset - 8;
        this.loadoutSlotY[2] = rowTopY;
        this.loadoutSlotX[3] = centerX + colOffset - 8;
        this.loadoutSlotY[3] = rowBotY;

        // Progressive Top Tabs with crisp icons (never show un-unlocked tabs)
        int tabX = this.leftPos + padX;
        int tabW = (this.panelW < 450 && realm >= 2) ? 58 : 66;
        int tabStep = tabW + 3;
        this.addRenderableWidget(new XianxiaWidgets.XianxiaTabButton(
                tabX, this.topPos + 11, tabW, 20,
                Component.literal("内视·道身"),
                XianxiaWidgets.IconKind.INNER_TAB,
                activeTab == 0 && !showSettingsView,
                () -> {
                    activeTab = 0;
                    showSettingsView = false;
                    this.rebuildWidgets();
                }
        ));
        int nextTabIdx = 1;
        if (gongfaUnlocked) {
            this.addRenderableWidget(new XianxiaWidgets.XianxiaTabButton(
                    tabX + nextTabIdx * tabStep, this.topPos + 11, tabW, 20,
                    Component.literal("功法·心诀"),
                    XianxiaWidgets.IconKind.SPELL,
                    activeTab == 1 && !showSettingsView,
                    () -> {
                        activeTab = 1;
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
                    XianxiaWidgets.IconKind.SWORD_TAB,
                    activeTab == 2 && !showSettingsView,
                    () -> {
                        activeTab = 2;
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
        } else if (activeTab == 1) {
            buildGongfaButtons(this.lastSeenData);
        }
    }

    private void buildGongfaButtons(PlayerCultivationData d) {
        int rx = this.rightX + 10;
        int rw = this.rightW - 20;
        int ry = this.rightY + 10;

        GongfaDefinition equipped = d.equippedGongfa();
        if (equipped != null) {
            this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                    rx + rw - 52, ry + 32, 44, 16,
                    Component.literal("卸下"),
                    XianxiaWidgets.ButtonStyle.SUBTLE,
                    btn -> PacketDistributor.sendToServer(new EquipGongfaPayload(""))
            ));
        }

        int listY = ry + 92;
        int maxRows = Math.max(1, (this.rightY + this.rightH - 12 - listY) / 44);
        var learned = d.gongfa().learnedIds();
        int row = 0;
        for (String gid : learned) {
            if (row >= maxRows) {
                break;
            }
            GongfaDefinition def = GongfaDefinition.get(gid);
            if (def == null) {
                continue;
            }
            boolean isEq = equipped != null && equipped.id().equals(def.id());
            int rowY = listY + row * 44;
            XianxiaWidgets.XianxiaButton btn = new XianxiaWidgets.XianxiaButton(
                    rx + rw - 54, rowY + 11, 46, 17,
                    Component.literal(isEq ? "运转中" : "主修"),
                    isEq ? XianxiaWidgets.ButtonStyle.JADE : XianxiaWidgets.ButtonStyle.CRIMSON_GOLD,
                    b -> PacketDistributor.sendToServer(new EquipGongfaPayload(def.id()))
            );
            btn.active = !isEq;
            this.addRenderableWidget(btn);
            row++;
        }
    }

    private int computeEmbeddedRadarY(PlayerCultivationData d) {
        int ry = this.rightY + 10;
        int cursorY = ry + 24 + (d.realm().level() >= 2 ? 12 : 0);
        int barY = cursorY + 7;
        boolean showCombatRow = this.rightH >= 198;
        return barY + (showCombatRow ? 66 : 56);
    }

    private void buildEmbeddedRadarButtons(PlayerCultivationData d) {
        int rx = this.rightX + 10;
        int rw = this.rightW - 20;
        int areaY = computeEmbeddedRadarY(d);
        int areaH = (this.rightY + this.rightH - 25) - areaY;
        if (areaH < 54) {
            return;
        }
        int unspent = d.stats().unspentPoints();
        var st = d.stats();
        for (int i = 0; i < 5; i++) {
            final int statIdx = i;
            int[] lay = com.aewcys.immortality.client.ui.FiveStatsRadarRenderer
                    .computeCompactVertexLayout(rx, areaY, rw, areaH, this.font, i, st.getStat(i));
            XianxiaWidgets.XianxiaButton plusBtn = new XianxiaWidgets.XianxiaButton(
                    lay[2], lay[3], 11, 11, Component.literal("+"),
                    XianxiaWidgets.ButtonStyle.JADE,
                    btn -> PacketDistributor.sendToServer(
                            new com.aewcys.immortality.network.AllocateStatPayload(statIdx, Screen.hasShiftDown() ? 5 : 1))
            );
            plusBtn.active = unspent >= 1;
            this.addRenderableWidget(plusBtn);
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
        int btnH = 15;

        long nowTick = this.minecraft != null && this.minecraft.level != null ? this.minecraft.level.getGameTime() : 0L;
        CultivationLogic.BreakthroughPreview bp = CultivationLogic.computeBreakthroughPreview(d, nowTick);
        int pct = Math.round(bp.finalChance() * 100.0f);
        String verb = realm == 0 ? "冲击炼气" : "冲击破境";
        String breakLabel;
        if (bp.isApex()) {
            breakLabel = "仙途圆满";
        } else if (bp.ready()) {
            breakLabel = String.format("%s（成功率 %d%%）", verb, pct);
        } else {
            breakLabel = verb;
        }
        int otherW = count == 1 ? 0 : (count == 2
                ? Mth.clamp((availW - gapX) / 3, 48, 64)
                : Mth.clamp((availW - gapX * 2) / 4, 44, 56));
        int maxBreakW = count == 1 ? availW : Math.max(76, availW - (otherW + gapX) * (count - 1));
        int breakW = Mth.clamp(this.font.width(breakLabel) + 20, count == 1 ? 108 : 88, maxBreakW);
        if (bp.ready() && this.font.width(breakLabel) + 8 > breakW) {
            breakLabel = String.format("%s·成%d%%", verb, pct);
        }
        int rowW = breakW + (count - 1) * (otherW + gapX);
        int bx = this.rightX + (this.rightW - rowW) / 2;
        int by = this.rightY + this.rightH - 22;
        this.breakBtnX = bx;
        this.breakBtnY = by;
        this.breakBtnW = breakW;
        this.breakBtnH = btnH;
        XianxiaWidgets.XianxiaButton breakBtn = new XianxiaWidgets.XianxiaButton(
                bx, by, breakW, btnH,
                Component.literal(breakLabel),
                XianxiaWidgets.ButtonStyle.CRIMSON_GOLD,
                btn -> PacketDistributor.sendToServer(new CultivationActionPayload(CultivationActionPayload.Action.ATTEMPT_BREAKTHROUGH))
        );
        breakBtn.active = d.canCultivate();
        this.addRenderableWidget(breakBtn);

        int nextX = bx + breakW + gapX;
        if (realm >= 3) {
            this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                    nextX, by, otherW, btnH,
                    Component.literal(d.qiShieldEnabled() ? "灵盾:开" : "灵盾:关"),
                    d.qiShieldEnabled() ? XianxiaWidgets.ButtonStyle.JADE : XianxiaWidgets.ButtonStyle.SUBTLE,
                    btn -> PacketDistributor.sendToServer(new CultivationActionPayload(CultivationActionPayload.Action.TOGGLE_QI_SHIELD))
            ));
            nextX += otherW + gapX;
        }
        if (realm >= 2) {
            this.addRenderableWidget(new XianxiaWidgets.XianxiaButton(
                    nextX, by, otherW, btnH,
                    Component.literal("神通调控"),
                    XianxiaWidgets.ButtonStyle.JADE,
                    btn -> {
                        showTuningSubView = true;
                        showDetailsSubView = false;
                        this.rebuildWidgets();
                    }
            ));
        }

        if (realm >= 1) {
            buildEmbeddedRadarButtons(d);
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

        // Pre-draw Gongfa inner card backgrounds BEFORE super.render() so buttons ALWAYS sit crisply on top!
        PlayerCultivationData d = ClientCultivationCache.get();
        if (!showSettingsView && activeTab == 1 && (d.canCultivate() || !d.gongfa().learnedIds().isEmpty())) {
            int rx = this.rightX + 10;
            int rw = this.rightW - 20;
            int ry = this.rightY + 10;
            GongfaDefinition eq = d.equippedGongfa();
            XianxiaWidgets.drawInnerCard(gg, rx, ry + 13, rw, 54, 0xEEFBF6E8,
                    eq != null ? XianxiaWidgets.JADE_PRIMARY : XianxiaWidgets.CINNABAR);
            XianxiaWidgets.drawBorder(gg, rx + 2, ry + 15, rw - 4, 50,
                    eq != null ? 0x55206A52 : 0x559E332B);
            XianxiaWidgets.drawDivider(gg, rx, ry + 73, rw);
            int listY = ry + 92;
            var learned = d.gongfa().learnedIds();
            if (learned.isEmpty()) {
                XianxiaWidgets.drawInnerCard(gg, rx, listY, rw, 44, 0xCCFBF5E8, XianxiaWidgets.PAPER_BORDER);
            } else {
                int maxRows = Math.max(1, (this.rightY + this.rightH - 12 - listY) / 44);
                int row = 0;
                for (String gid : learned) {
                    if (row >= maxRows) break;
                    GongfaDefinition def = GongfaDefinition.get(gid);
                    if (def == null) continue;
                    boolean isEq = eq != null && eq.id().equals(def.id());
                    int rowY = listY + row * 44;
                    XianxiaWidgets.drawInnerCard(gg, rx, rowY, rw, 38,
                            isEq ? 0xF2EEF7F1 : 0xE6FBF5E8,
                            isEq ? XianxiaWidgets.JADE_PRIMARY : XianxiaWidgets.PAPER_BORDER);
                    row++;
                }
            }
        }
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
        } else if (activeTab == 2 && d.realm().level() >= 2) {
            renderLoadoutTab(gg, d, mouseX, mouseY);
        } else if (activeTab == 1 && (d.canCultivate() || !d.gongfa().learnedIds().isEmpty())) {
            renderGongfaTab(gg, d, mouseX, mouseY);
        } else {
            renderInnerVisionTab(gg, d, mouseX, mouseY);
        }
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

        // Block 1: Stage-appropriate realm & spirit summary (high-contrast ink on bright Xuanzhi — NO white-on-cream!)
        Component realmLine = Component.literal("当前境界：")
                .append(Component.literal(d.realm().displayName().getString()).withStyle(style -> style.withColor(parchmentRealmColor(d.realm()))));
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
            if (!d.hasEquippedMainGongfa()) {
                boolean hasAnyLearned = !d.gongfa().learnedIds().isEmpty();
                String hint = hasAnyLearned
                        ? "已参悟功法！请点上方「功法·心诀」装配后方可吐纳。"
                        : "请持获赠的【引气诀】长按右键参悟学习。";
                gg.drawString(this.font, this.font.plainSubstrByWidth(hint, rw),
                        rx, barY + 16, XianxiaWidgets.CINNABAR, false);
            } else if (d.cultivationXp() >= 100.0) {
                gg.drawString(this.font, "引气已圆融，点击下方【冲击炼气】踏入仙途。",
                        rx, barY + 16, XianxiaWidgets.CINNABAR, false);
            } else {
                GongfaDefinition eq = d.equippedGongfa();
                String hint = "主修【" + (eq != null ? eq.plainName() : "") + "】· 坐上【蒲团】打坐吐纳，满百即可突破。";
                gg.drawString(this.font, this.font.plainSubstrByWidth(hint, rw),
                        rx, barY + 16, XianxiaWidgets.INK_MUTED, false);
            }
            return;
        }

        double maxXp = Math.max(1.0, d.requiredXpForCurrentStage());
        float xpRatio = (float) Mth.clamp(d.cultivationXp() / maxXp, 0.0, 1.0);
        XianxiaWidgets.drawMiniIcon(gg, rx, barY + 1, XianxiaWidgets.IconKind.XP, 0xFFC89B3C);
        XianxiaWidgets.drawProgressBar(gg, this.font, rx + 9, barY, rw - 9, 7, xpRatio,
                0xFF1F6E52, 0xFF47B386, "修为吐纳", String.format("%.0f/%.0f", d.cultivationXp(), maxXp));

        double maxSp = this.minecraft != null && this.minecraft.player != null
                ? Math.max(1.0, CultivationLogic.getMaxSpiritEnergy(this.minecraft.player))
                : Math.max(1.0, d.realm().baseMaxSpiritEnergy());
        float spRatio = (float) Mth.clamp(d.spiritEnergy() / maxSp, 0.0, 1.0);
        XianxiaWidgets.drawMiniIcon(gg, rx, barY + 13, XianxiaWidgets.IconKind.SPIRIT, 0xFF3DA4D6);
        XianxiaWidgets.drawProgressBar(gg, this.font, rx + 9, barY + 12, rw - 9, 7, spRatio,
                0xFF206C94, 0xFF56B4E0, "丹田灵力", String.format("%.0f/%.0f", d.spiritEnergy(), maxSp));

        float tox = d.pillToxicity();
        float toxRatio = Mth.clamp(tox / 100.0f, 0.0f, 1.0f);
        int toxDark = tox >= 50f ? 0xFFA62828 : (tox >= 25f ? 0xFF9E6418 : 0xFF6A5878);
        int toxBright = tox >= 50f ? 0xFFDB5858 : (tox >= 25f ? 0xFFD99A3B : 0xFFA086B8);
        int toxTextCol = tox >= 50f ? XianxiaWidgets.CINNABAR : (tox >= 25f ? XianxiaWidgets.GOLD_ACCENT : XianxiaWidgets.INK_MUTED);
        XianxiaWidgets.drawMiniIcon(gg, rx, barY + 25, XianxiaWidgets.IconKind.TOXICITY, toxBright);
        XianxiaWidgets.drawFixedProgressBar(gg, this.font, rx + 9, barY + 24, rw - 9,
                48, Math.min(82, Math.max(66, Math.round((rw - 9) * 0.28f))), 7,
                toxRatio, toxDark, toxBright, "丹毒积郁", String.format("%.0f/100", tox), toxTextCol);

        int statusY = barY + 36;
        long nowTick = this.minecraft != null && this.minecraft.level != null ? this.minecraft.level.getGameTime() : 0L;
        double insight = this.minecraft != null && this.minecraft.player != null
                ? CultivationAPI.getInsight(this.minecraft.player) : 10.0;
        String mindDesc = describeMindset(d.mindset(), d.dao().isMindsetLocked(nowTick), creative);
        String insDesc = describeInsight(insight, creative);
        String extraStatus = buildExtraStatusLine(d, nowTick, creative);
        String mindLine = !d.hasEquippedMainGongfa()
                ? "主修未装配(停涨) · 心境：" + mindDesc + " · 悟性：" + insDesc
                : "心境：" + mindDesc + " · 悟性：" + insDesc
                        + (extraStatus.isEmpty() ? "" : " · " + extraStatus);
        XianxiaWidgets.drawMiniIcon(gg, rx, statusY + 1, XianxiaWidgets.IconKind.MINDSET,
                d.hasEquippedMainGongfa() ? 0xFF288266 : XianxiaWidgets.CINNABAR);
        gg.drawString(this.font, this.font.plainSubstrByWidth(mindLine, rw - 9), rx + 9, statusY,
                !d.hasEquippedMainGongfa() || ((d.mindset() < 20f || d.mindset() > 85f) && !d.dao().isMindsetLocked(nowTick))
                        ? XianxiaWidgets.CINNABAR : XianxiaWidgets.INK_DARK, false);

        // Compact scannable combat snapshot strip (only when panel height comfortably allows it)
        if (this.rightH >= 198 && this.minecraft != null && this.minecraft.player != null) {
            var p = this.minecraft.player;
            int cy = statusY + 13;
            int sx = rx;
            int hpMax = Math.round(p.getMaxHealth());
            double atkM = CultivationAPI.getEffectiveAttackMultiplier(p);
            double spM = CultivationAPI.getSpellPower(p) * d.tuning().attackPowerScale();
            float mineM = CultivationAPI.getEffectiveMiningSpeedMultiplier(p);
            int armor = Math.round((float) p.getAttributeValue(Attributes.ARMOR));
            String[] tokens = {
                    "血" + hpMax,
                    String.format("攻×%.1f", atkM),
                    String.format("法×%.1f", spM),
                    String.format("掘×%.1f", mineM),
                    "护" + armor
            };
            XianxiaWidgets.IconKind[] kinds = {
                    XianxiaWidgets.IconKind.HEALTH,
                    XianxiaWidgets.IconKind.ATTACK,
                    XianxiaWidgets.IconKind.SPELL,
                    XianxiaWidgets.IconKind.MINING,
                    XianxiaWidgets.IconKind.ARMOR
            };
            int gap = Math.max(4, Math.min(12, (rw - 185) / 4));
            for (int i = 0; i < tokens.length; i++) {
                int tw = this.font.width(tokens[i]);
                if (sx + 9 + tw > rx + rw) {
                    break;
                }
                XianxiaWidgets.drawMiniIcon(gg, sx, cy + 1, kinds[i], XianxiaWidgets.INK_DARK);
                gg.drawString(this.font, tokens[i], sx + 9, cy, XianxiaWidgets.INK_MUTED, false);
                sx += 9 + tw + gap;
            }
        }

        // Embedded compact element-colored Five-Stat Pentagon Radar Chart
        int radarY = computeEmbeddedRadarY(d);
        int radarH = (this.rightY + this.rightH - 25) - radarY;
        if (radarH >= 54) {
            com.aewcys.immortality.client.ui.FiveStatsRadarRenderer.renderCompactRadar(
                    gg, this.font, rx, radarY, rw, radarH, d, mouseX, mouseY);
        }

        // Transparent Breakthrough Preparation Tooltip on hovering [冲击破境]
        if (d.canCultivate()
                && mouseX >= this.breakBtnX && mouseX <= this.breakBtnX + this.breakBtnW
                && mouseY >= this.breakBtnY && mouseY <= this.breakBtnY + this.breakBtnH) {
            renderBreakthroughTooltip(gg, d, nowTick, mouseX, mouseY);
        }
    }

    private void renderBreakthroughTooltip(GuiGraphics gg, PlayerCultivationData d, long nowTick, int mouseX, int mouseY) {
        CultivationLogic.BreakthroughPreview bp = CultivationLogic.computeBreakthroughPreview(d, nowTick);
        java.util.List<Component> tips = new java.util.ArrayList<>();
        if (bp.isApex()) {
            tips.add(Component.literal("【仙途圆满】已至最高境界").withStyle(net.minecraft.ChatFormatting.GOLD));
            gg.renderComponentTooltip(this.font, tips, mouseX, mouseY);
            return;
        }
        tips.add(Component.literal("【破境筹备】" + bp.currentRealm().displayName().getString()
                + " → " + bp.targetRealm().displayName().getString()).withStyle(net.minecraft.ChatFormatting.GOLD));
        if (!bp.ready()) {
            if (bp.currentRealm() == CultivationRealm.MORTAL) {
                tips.add(Component.literal(String.format("未就绪：引气需满 100（当前 %.0f）或服开脉丹", d.cultivationXp()))
                        .withStyle(net.minecraft.ChatFormatting.YELLOW));
            } else if (d.subStage() < 3) {
                tips.add(Component.literal("未就绪：需先打坐/服丹晋入【圆满】小阶")
                        .withStyle(net.minecraft.ChatFormatting.YELLOW));
            } else {
                double req = bp.currentRealm().xpRequiredForSubStage(3);
                tips.add(Component.literal(String.format("未就绪：尚差 %.0f 修为（当前 %.0f/%.0f）",
                        Math.max(0, req - d.cultivationXp()), d.cultivationXp(), req))
                        .withStyle(net.minecraft.ChatFormatting.YELLOW));
            }
        }
        tips.add(Component.literal(String.format("预计成功率：%d%%（保底范围 10%%–100%%）",
                Math.round(bp.finalChance() * 100.0f)))
                .withStyle(bp.ready() ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.AQUA));
        tips.add(Component.literal(String.format("· 境界基础：+%d%%", Math.round(bp.baseChance() * 100.0f)))
                .withStyle(net.minecraft.ChatFormatting.GRAY));
        if (bp.pillBonus() > 0.001f) {
            tips.add(Component.literal(String.format("· 丹药护脉：+%d%%", Math.round(bp.pillBonus() * 100.0f)))
                    .withStyle(net.minecraft.ChatFormatting.GREEN));
        } else {
            tips.add(Component.literal("· 丹药护脉：未服对应破境丹（可显著提概率与品阶）")
                    .withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        }
        if (Math.abs(bp.stabilityBonus()) > 0.001f) {
            tips.add(Component.literal(String.format("· 根基稳固：%+.0f%%", bp.stabilityBonus() * 100.0f))
                    .withStyle(bp.stabilityBonus() >= 0 ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.RED));
        }
        if (bp.pityBonus() > 0.001f) {
            tips.add(Component.literal(String.format("· 道悟保底：+%d%%（上次冲关失败积累）", Math.round(bp.pityBonus() * 100.0f)))
                    .withStyle(net.minecraft.ChatFormatting.YELLOW));
        }
        if (Math.abs(bp.mindsetAdj()) > 0.001f) {
            tips.add(Component.literal(String.format("· 心境状态：%+.0f%%", bp.mindsetAdj() * 100.0f))
                    .withStyle(bp.mindsetAdj() >= 0 ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.RED));
        }
        if (bp.toxPenalty() > 0.001f) {
            tips.add(Component.literal(String.format("· 丹毒反噬：-%d%%（可服清毒丹化解）", Math.round(bp.toxPenalty() * 100.0f)))
                    .withStyle(net.minecraft.ChatFormatting.RED));
        }
        if (bp.rootPenalty() > 0.001f) {
            tips.add(Component.literal(String.format("· 灵根杂驳：-%d%%", Math.round(bp.rootPenalty() * 100.0f)))
                    .withStyle(net.minecraft.ChatFormatting.RED));
        }
        if (bp.targetRealm() == CultivationRealm.FOUNDATION) {
            tips.add(Component.literal("· 预计道基：" + bp.projectedFoundation().displayName().getString())
                    .withStyle(net.minecraft.ChatFormatting.GOLD));
        } else if (bp.targetRealm() == CultivationRealm.GOLDEN_CORE) {
            tips.add(Component.literal("· 预计结丹：" + bp.projectedCoreGrade() + " 品金丹")
                    .withStyle(net.minecraft.ChatFormatting.GOLD));
        }
        gg.renderComponentTooltip(this.font, tips, mouseX, mouseY);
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

    private static int parchmentRealmColor(CultivationRealm realm) {
        return switch (realm) {
            case MORTAL -> 0x5E564C;
            case QI_REFINING -> 0x1F5E6B; // Crisp deep slate-teal instead of invisible white!
            case FOUNDATION -> 0x9B6A12;
            case GOLDEN_CORE -> 0x1D6E46;
            case NASCENT_SOUL -> 0x7A38A3;
            case DEITY_TRANSFORM -> 0x166A8A;
            case DAO_HARMONY -> 0x9C630A;
            case IMMORTAL -> 0x872B8A;
        };
    }

    private static int drawInlineBadge(GuiGraphics gg, net.minecraft.client.gui.Font font,
                                       int x, int y, String text, int bg, int border, int textColor) {
        int w = font.width(text) + 8;
        gg.fill(x, y, x + w, y + 12, bg);
        XianxiaWidgets.drawBorder(gg, x, y, w, 12, border);
        gg.drawString(font, text, x + 4, y + 2, textColor, false);
        return x + w + 4;
    }

    private static int[] gradeTagColors(com.aewcys.immortality.api.GongfaBookGrade grade) {
        return switch (grade) {
            case LOW -> new int[]{0xFFECE4D2, 0xFF7D725F, 0xFF3A3226};    // Deep ink on warm linen (zero white-on-white!)
            case MID -> new int[]{0xFFF4EBC9, 0xFF9F7A22, 0xFF6B4C08};
            case HIGH -> new int[]{0xFFDBEBEF, 0xFF287283, 0xFF154E5C};
            case HEAVEN -> new int[]{0xFFECDEF0, 0xFF83429A, 0xFF56236A};
        };
    }

    private void renderGongfaTab(GuiGraphics gg, PlayerCultivationData d, int mouseX, int mouseY) {
        int lx = this.heroX + 8;
        int ly = this.heroY + 8;
        int previewW = this.heroW - 16;
        int previewH = Math.min(114, Math.max(76, this.heroH - 84));
        XianxiaWidgets.drawInnerCard(gg, lx, ly, previewW, previewH, 0xCCFBF5E8, XianxiaWidgets.PAPER_BORDER);
        MeridianDantianRenderer.renderCompactSeatedPortrait(gg, lx, ly, previewW, previewH, d);

        GongfaDefinition equipped = d.equippedGongfa();
        int sumY = ly + previewH + 8;
        int maxW = Math.max(48, this.heroW - 16);
        int lcx = this.heroX + this.heroW / 2;
        XianxiaWidgets.drawDivider(gg, lx, sumY - 3, maxW);
        if (equipped != null) {
            String eqTitle = this.font.plainSubstrByWidth("主修 · " + equipped.plainName(), maxW);
            XianxiaWidgets.drawCenteredInk(gg, this.font, eqTitle, lcx, sumY + 2, XianxiaWidgets.JADE_PRIMARY);
            String meta = this.font.plainSubstrByWidth(
                    equipped.grade().gradeLabel().getString() + " · " + equipped.elementLabel().getString(), maxW);
            XianxiaWidgets.drawCenteredInk(gg, this.font, meta, lcx, sumY + 15, XianxiaWidgets.INK_DARK);
            XianxiaWidgets.drawCenteredInk(gg, this.font,
                    String.format("吐纳倍率 ×%.2f", equipped.effectiveMultiplierForRealm(d.realm())),
                    lcx, sumY + 28, XianxiaWidgets.GOLD_ACCENT);
        } else {
            XianxiaWidgets.drawCenteredInk(gg, this.font, "主修：未装配", lcx, sumY + 4, XianxiaWidgets.CINNABAR);
            XianxiaWidgets.drawCenteredInk(gg, this.font, "吐纳与修为丹暂歇", lcx, sumY + 18, XianxiaWidgets.INK_MUTED);
        }
        XianxiaWidgets.drawCenteredInk(gg, this.font,
                "已悟：" + d.gongfa().learnedIds().size() + " 门",
                lcx, this.heroY + this.heroH - 16, XianxiaWidgets.INK_MUTED);

        // Right Stage foreground (cards already painted in renderBackground so buttons stay crisp on top!)
        int rx = this.rightX + 10;
        int rw = this.rightW - 20;
        int ry = this.rightY + 10;

        gg.drawString(this.font, "【主修功法】", rx, ry, XianxiaWidgets.CINNABAR, false);

        int slotX = rx + 10;
        int slotY = ry + 22;
        gg.fill(slotX, slotY, slotX + 36, slotY + 36, 0xFFEEE5D2);
        XianxiaWidgets.drawBorder(gg, slotX, slotY, 36, 36, equipped != null ? XianxiaWidgets.JADE_PRIMARY : XianxiaWidgets.PAPER_BORDER);
        XianxiaWidgets.drawBorder(gg, slotX + 2, slotY + 2, 32, 32, 0x66B08E48);
        ItemStack hovered = ItemStack.EMPTY;
        if (equipped != null) {
            ItemStack iconStack = GongfaDefinition.createBookStack(equipped);
            gg.pose().pushPose();
            gg.pose().translate(slotX + 2, slotY + 2, 0);
            gg.pose().scale(2.0f, 2.0f, 1.0f);
            gg.renderItem(iconStack, 0, 0);
            gg.pose().popPose();
            if (mouseX >= slotX && mouseX <= slotX + 36 && mouseY >= slotY && mouseY <= slotY + 36) {
                hovered = iconStack;
            }
            int tx = slotX + 44;
            int bx = tx;
            gg.drawString(this.font, equipped.plainName(), bx, ry + 22, XianxiaWidgets.INK_DARK, false);
            bx += this.font.width(equipped.plainName()) + 6;
            int[] gc = gradeTagColors(equipped.grade());
            bx = drawInlineBadge(gg, this.font, bx, ry + 20, equipped.grade().gradeLabel().getString(), gc[0], gc[1], gc[2]);
            bx = drawInlineBadge(gg, this.font, bx, ry + 20, equipped.elementLabel().getString(), 0xFFDFEFF2, 0xFF3A7B8C, 0xFF1A5261);
            drawInlineBadge(gg, this.font, bx, ry + 20,
                    String.format("×%.2f", equipped.effectiveMultiplierForRealm(d.realm())), 0xFFF4E7C8, 0xFF9F7A22, 0xFF6B4C08);

            int descMaxW = Math.max(60, rw - 116);
            String desc = this.font.plainSubstrByWidth(Component.translatable(equipped.descKey()).getString(), descMaxW);
            gg.drawString(this.font, desc, tx, ry + 38, XianxiaWidgets.INK_MUTED, false);
            String rec = "适用：" + Component.translatable(equipped.recommendedRealmKey()).getString();
            gg.drawString(this.font, this.font.plainSubstrByWidth(rec, descMaxW), tx, ry + 50, XianxiaWidgets.JADE_PRIMARY, false);
        } else {
            gg.drawString(this.font, "尚未装配主修功法", slotX + 44, ry + 27, XianxiaWidgets.CINNABAR, false);
            String tip = d.gongfa().learnedIds().isEmpty()
                    ? "请持获赠的【引气诀】长按右键参悟学习"
                    : "点击下方已悟功法右侧【主修】即可运转";
            gg.drawString(this.font, this.font.plainSubstrByWidth(tip, Math.max(60, rw - 64)),
                    slotX + 44, ry + 43, XianxiaWidgets.INK_MUTED, false);
        }

        gg.drawString(this.font, "【已悟功法】", rx, ry + 79, XianxiaWidgets.INK_DARK, false);

        int listY = ry + 92;
        var learned = d.gongfa().learnedIds();
        if (learned.isEmpty()) {
            XianxiaWidgets.drawCenteredInk(gg, this.font, "尚未参悟任何功法 · 手持功法书长按右键学习",
                    rx + rw / 2, listY + 18, XianxiaWidgets.INK_MUTED);
        } else {
            int maxRows = Math.max(1, (this.rightY + this.rightH - 12 - listY) / 44);
            int row = 0;
            for (String gid : learned) {
                if (row >= maxRows) {
                    break;
                }
                GongfaDefinition def = GongfaDefinition.get(gid);
                if (def == null) {
                    continue;
                }
                boolean isEq = equipped != null && equipped.id().equals(def.id());
                int rowY = listY + row * 44;
                ItemStack iconStack = GongfaDefinition.createBookStack(def);
                gg.renderItem(iconStack, rx + 9, rowY + 11);
                if (mouseX >= rx + 7 && mouseX <= rx + 27 && mouseY >= rowY + 9 && mouseY <= rowY + 29) {
                    hovered = iconStack;
                }
                int tx = rx + 32;
                int bx = tx;
                gg.drawString(this.font, def.plainName(), bx, rowY + 8,
                        isEq ? XianxiaWidgets.JADE_PRIMARY : XianxiaWidgets.INK_DARK, false);
                bx += this.font.width(def.plainName()) + 6;
                int[] gc = gradeTagColors(def.grade());
                bx = drawInlineBadge(gg, this.font, bx, rowY + 6, def.grade().gradeLabel().getString(), gc[0], gc[1], gc[2]);
                drawInlineBadge(gg, this.font, bx, rowY + 6, def.elementLabel().getString(), 0xFFDFEFF2, 0xFF3A7B8C, 0xFF1A5261);

                String sub = String.format("吐纳倍率 ×%.2f · 适用：%s",
                        def.effectiveMultiplierForRealm(d.realm()),
                        Component.translatable(def.recommendedRealmKey()).getString());
                gg.drawString(this.font, this.font.plainSubstrByWidth(sub, Math.max(60, rw - 98)),
                        tx, rowY + 23, XianxiaWidgets.INK_MUTED, false);
                row++;
            }
        }

        if (!hovered.isEmpty()) {
            gg.renderTooltip(this.font, hovered, mouseX, mouseY);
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

        // Compact equipped summary list on left sidebar (eliminates awkward blank gap!)
        int summaryY = textY + (realm == 2 ? 32 : 44);
        XianxiaWidgets.drawDivider(gg, lx, summaryY - 6, this.heroW - 16);
        int maxSumW = Math.max(48, this.heroW - 16);
        for (int i = 0; i < CultivationLoadoutData.SLOT_COUNT; i++) {
            ItemStack eq = loadout.get(i);
            String label = SLOT_TITLES[i].substring(0, 2) + "：" + (eq.isEmpty() ? "空" : eq.getHoverName().getString());
            gg.drawString(this.font, this.font.plainSubstrByWidth(label, maxSumW), lx, summaryY + i * 12,
                    eq.isEmpty() ? XianxiaWidgets.INK_MUTED : XianxiaWidgets.JADE_PRIMARY, false);
        }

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

        // Right Stage: Symmetrical Artifact Altar framing compact clean cultivator + 9x4 Backpack Picker
        XianxiaWidgets.drawCenteredInk(gg, this.font, "选定法宝槽后点选行囊装入，点击已装法宝可卸下",
                this.rightX + this.rightW / 2, this.rightY + 8, XianxiaWidgets.INK_DARK);

        // Center clean framed portrait (no held pickaxe!)
        XianxiaWidgets.drawInnerCard(gg, this.loadoutPreviewX, this.loadoutPreviewY,
                this.loadoutPreviewW, this.loadoutPreviewH, 0xCCFBF5E8, XianxiaWidgets.PAPER_BORDER);
        MeridianDantianRenderer.renderCompactSeatedPortrait(gg,
                this.loadoutPreviewX, this.loadoutPreviewY, this.loadoutPreviewW, this.loadoutPreviewH, d);

        ItemStack hoveredStack = ItemStack.EMPTY;
        for (int i = 0; i < CultivationLoadoutData.SLOT_COUNT; i++) {
            int sx = this.loadoutSlotX[i];
            int sy = this.loadoutSlotY[i];
            XianxiaWidgets.drawLoadoutSlotFrame(gg, sx, sy, i == 0);
            if (selectedLoadoutSlot == i) {
                XianxiaWidgets.drawBorder(gg, sx - 8, sy - 8, 32, 32, XianxiaWidgets.CINNABAR);
            }
            ItemStack st = loadout.get(i);
            if (!st.isEmpty()) {
                gg.renderItem(st, sx, sy);
                gg.renderItemDecorations(this.font, st, sx, sy);
            }
            XianxiaWidgets.drawCenteredInk(gg, this.font, SLOT_TITLES[i], sx + 8, sy + 24,
                    i == 0 ? XianxiaWidgets.GOLD_ACCENT : XianxiaWidgets.INK_MUTED);
            if (mouseX >= sx - 6 && mouseX <= sx + 22 && mouseY >= sy - 6 && mouseY <= sy + 22 && !st.isEmpty()) {
                hoveredStack = st;
            }
        }

        XianxiaWidgets.drawDivider(gg, this.rightX + 10, this.invBaseY - 19, this.rightW - 20);
        gg.drawString(this.font, "随身行囊（" + (selectedLoadoutSlot == 0 ? "点击长剑入本命剑匣" : "点击物品置入【" + SLOT_TITLES[selectedLoadoutSlot] + "】") + "）",
                this.invBaseX, this.invBaseY - 13, XianxiaWidgets.INK_MUTED, false);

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
        if (activeTab == 2 && !showSettingsView && d.realm().level() >= 2 && button == 0) {
            CultivationLoadoutData loadout = ClientCultivationCache.getLoadout();
            for (int i = 0; i < CultivationLoadoutData.SLOT_COUNT; i++) {
                int sx = this.loadoutSlotX[i];
                int sy = this.loadoutSlotY[i];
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
