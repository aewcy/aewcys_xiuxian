package com.aewcys.immortality.client.ui;

import com.aewcys.immortality.api.BodyElement;
import com.aewcys.immortality.api.CultivationRealm;
import com.aewcys.immortality.api.FoundationGrade;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Renders a calm, upright cultivator model (locked facing front via PlayerModelMixin)
 * with anatomically proportional Twelve-Meridian lines and an evolving Dantian core
 * anchored strictly inside the lower abdomen.
 */
public final class MeridianDantianRenderer {
    private static final ThreadLocal<Boolean> RENDERING_PORTRAIT = ThreadLocal.withInitial(() -> false);

    private MeridianDantianRenderer() {
    }

    public static boolean isRenderingPortrait() {
        return RENDERING_PORTRAIT.get();
    }

    public static void renderHeroStage(GuiGraphics gg, Font font, int stageX, int stageY, int stageW, int stageH,
                                       PlayerCultivationData data, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        int cx = stageX + stageW / 2;

        // Compute scale & anchor from both height and narrower hero box width
        int entityScale = Mth.clamp(Math.round(Math.min(stageH * 0.39f, stageW * 0.45f)), 32, 62);
        int footY = stageY + Math.round(stageH * 0.80f);

        // Soft ink-jade floor pedestal strictly beneath the feet
        drawDisc(gg, cx, footY + 3, Math.round(entityScale * 0.56f), 0x1E176148);
        drawRing(gg, cx, footY + 3, Math.round(entityScale * 0.54f), 0x608C5B10);
        drawRing(gg, cx, footY + 3, Math.round(entityScale * 0.36f), 0x38176148);

        if (mc.player != null) {
            RENDERING_PORTRAIT.set(true);
            float savedYBodyRot = mc.player.yBodyRot;
            float savedYBodyRotO = mc.player.yBodyRotO;
            float savedYHeadRot = mc.player.yHeadRot;
            float savedYHeadRotO = mc.player.yHeadRotO;
            float savedXRot = mc.player.getXRot();
            float savedXRotO = mc.player.xRotO;
            try {
                // Force steady front-facing inner-vision posture with zero mouse twitch
                mc.player.yBodyRot = 180.0f;
                mc.player.yBodyRotO = 180.0f;
                mc.player.yHeadRot = 180.0f;
                mc.player.yHeadRotO = 180.0f;
                mc.player.setXRot(0.0f);
                mc.player.xRotO = 0.0f;

                Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI);
                gg.enableScissor(stageX + 4, stageY + 4, stageX + stageW - 4, stageY + stageH - 22);
                InventoryScreen.renderEntityInInventory(
                        gg,
                        (float) cx,
                        (float) footY,
                        (float) entityScale,
                        new Vector3f(0.0f, 0.0f, 0.0f),
                        pose,
                        null,
                        mc.player
                );
                gg.disableScissor();
            } finally {
                mc.player.yBodyRot = savedYBodyRot;
                mc.player.yBodyRotO = savedYBodyRotO;
                mc.player.yHeadRot = savedYHeadRot;
                mc.player.yHeadRotO = savedYHeadRotO;
                mc.player.setXRot(savedXRot);
                mc.player.xRotO = savedXRotO;
                RENDERING_PORTRAIT.set(false);
            }
        }

        // Anchor every anatomical meridian point directly to (cx, footY, entityScale)
        double timeSec = (System.currentTimeMillis() % 120000L) / 1000.0;
        float pulseSpeed = data.meditating() ? 3.2f : 1.5f;
        float pulse = 0.5f + 0.5f * (float) Math.sin(timeSec * pulseSpeed);

        int headY = footY - Math.round(entityScale * 1.62f);
        int neckY = footY - Math.round(entityScale * 1.38f);
        int chestY = footY - Math.round(entityScale * 1.15f);
        int dantianY = footY - Math.round(entityScale * 0.90f); // exact lower abdomen!
        int shoulderX = Math.round(entityScale * 0.28f);
        int shoulderY = footY - Math.round(entityScale * 1.32f);
        int handX = Math.round(entityScale * 0.34f);
        int handY = footY - Math.round(entityScale * 0.84f);
        int hipX = Math.round(entityScale * 0.12f);
        int hipY = footY - Math.round(entityScale * 0.72f);
        int ankleY = footY - Math.round(entityScale * 0.14f);

        gg.pose().pushPose();
        gg.pose().translate(0.0f, 0.0f, 180.0f);
        RenderSystem.enableBlend();

        int veinCol = meridianColor(data, pulse);
        int veinGlow = (veinCol & 0x00FFFFFF) | 0x36000000;

        // Subtle anatomical meridian channels strictly inside torso/arms/legs
        drawVein(gg, cx, headY, cx, dantianY, veinCol, veinGlow);
        drawVein(gg, cx, neckY, cx - shoulderX, shoulderY, veinCol, veinGlow);
        drawVein(gg, cx - shoulderX, shoulderY, cx - handX, handY, veinCol, veinGlow);
        drawVein(gg, cx, neckY, cx + shoulderX, shoulderY, veinCol, veinGlow);
        drawVein(gg, cx + shoulderX, shoulderY, cx + handX, handY, veinCol, veinGlow);
        drawVein(gg, cx, dantianY, cx - hipX, hipY, veinCol, veinGlow);
        drawVein(gg, cx - hipX, hipY, cx - hipX, ankleY, veinCol, veinGlow);
        drawVein(gg, cx, dantianY, cx + hipX, hipY, veinCol, veinGlow);
        drawVein(gg, cx + hipX, hipY, cx + hipX, ankleY, veinCol, veinGlow);

        if (data.rootTested()) {
            float cycle = (float) ((timeSec * (data.meditating() ? 0.65 : 0.30)) % 1.0);
            int qy = Math.round(Mth.lerp(cycle, ankleY, headY));
            drawDisc(gg, cx, qy, 2, (veinCol & 0x00FFFFFF) | 0xCC000000);
            drawDisc(gg, cx, chestY, 2, veinGlow);
        }

        // Evolving Dantian Core centered strictly in the lower abdomen
        renderDantianCore(gg, cx, dantianY, entityScale, data, timeSec, pulse);

        // Clean Dantian caption seal cleanly below the feet/pedestal (no overlap with ankles)
        Component stageTag = buildDantianLabel(data);
        int tw = font.width(stageTag);
        int tagY = stageY + stageH - 18;
        gg.fill(cx - tw / 2 - 8, tagY, cx + tw / 2 + 8, tagY + 14, 0xE6FAF4E6);
        XianxiaWidgets.drawBorder(gg, cx - tw / 2 - 8, tagY, tw + 16, 14, XianxiaWidgets.PAPER_BORDER);
        gg.drawString(font, stageTag, cx - tw / 2, tagY + 3, XianxiaWidgets.INK_DARK, false);

        // Hover Dantian tooltip
        int dx = mouseX - cx;
        int dy = mouseY - dantianY;
        if (dx * dx + dy * dy <= 18 * 18) {
            gg.renderComponentTooltip(font, buildDantianTooltip(data), mouseX, mouseY);
        }

        RenderSystem.disableBlend();
        gg.pose().popPose();
    }

    private static void renderDantianCore(GuiGraphics gg, int cx, int cy, int entityScale,
                                          PlayerCultivationData data, double timeSec, float pulse) {
        int realm = data.realm().level();
        if (realm == 0) {
            int col = data.rootTested() ? 0xAA298C7E : 0x447C7466;
            drawDisc(gg, cx, cy, 4, col);
            drawRing(gg, cx, cy, 6, (col & 0x00FFFFFF) | 0x44000000);
            return;
        }
        if (realm == 1) {
            drawDisc(gg, cx, cy, 7, 0x4442C8E8);
            drawRing(gg, cx, cy, 7, 0xAA3CB8D8);
            for (int i = 0; i < 3; i++) {
                double ang = timeSec * 2.4 + i * (Math.PI * 2.0 / 3.0);
                int ox = cx + (int) Math.round(Math.cos(ang) * 5.0);
                int oy = cy + (int) Math.round(Math.sin(ang) * 5.0);
                drawDisc(gg, ox, oy, 2, 0xCC8CEEFF);
            }
            return;
        }
        if (realm == 2) {
            int daoColor = data.foundationGrade() == FoundationGrade.HEAVEN_DAO ? 0xFFE5B440 : 0xFF228C66;
            drawDisc(gg, cx, cy, 9, (daoColor & 0x00FFFFFF) | 0x38000000);
            gg.fill(cx - 7, cy + 2, cx + 8, cy + 5, 0xEE5E4B2C);
            gg.fill(cx - 5, cy - 1, cx + 6, cy + 2, daoColor);
            drawRing(gg, cx, cy, 8, (daoColor & 0x00FFFFFF) | 0xAA000000);
            return;
        }
        if (realm == 3) {
            int auraR = Math.round(10 + pulse * 2);
            drawDisc(gg, cx, cy, auraR, 0x44FFBE3B);
            drawDisc(gg, cx, cy, 6, 0xFFE8A424);
            drawDisc(gg, cx, cy, 4, 0xFFFFDF73);
            drawDisc(gg, cx - 1, cy - 1, 2, 0xFFFFF8DC);
            for (int i = 0; i < 4; i++) {
                double ang = timeSec * 1.8 + i * (Math.PI / 2.0);
                int rx = cx + (int) Math.round(Math.cos(ang) * 8.0);
                int ry = cy + (int) Math.round(Math.sin(ang) * 8.0);
                gg.fill(rx - 1, ry - 1, rx + 2, ry + 2, 0xCCFFD966);
            }
            return;
        }

        int haloCol = realm >= 6 ? 0xDDEFC14A : 0xDDC77DFF;
        drawDisc(gg, cx, cy, 12, (haloCol & 0x00FFFFFF) | 0x38000000);
        drawRing(gg, cx, cy, 11, haloCol);
        gg.fill(cx - 6, cy + 3, cx + 7, cy + 6, 0xEED49B35);
        drawDisc(gg, cx, cy - 3, 2, 0xFFFFEAB5);
        gg.fill(cx - 3, cy - 1, cx + 4, cy + 4, 0xEE75E2B8);
        if (realm >= 5) {
            for (int i = 0; i < 6; i++) {
                double ang = -timeSec * 1.4 + i * (Math.PI / 3.0);
                int hx = cx + (int) Math.round(Math.cos(ang) * 12.0);
                int hy = cy + (int) Math.round(Math.sin(ang) * 12.0);
                gg.fill(hx, hy, hx + 2, hy + 2, 0xEEFFF0B2);
            }
        }
    }

    private static int meridianColor(PlayerCultivationData data, float pulse) {
        int alpha = Math.round((data.meditating() ? 155 : 92) + pulse * 50);
        int base = switch (data.realm().level()) {
            case 0 -> data.rootTested() ? 0x268C7E : 0x7A7266;
            case 1 -> 0x20889C;
            case 2 -> 0x1A7D56;
            case 3 -> 0xC28218;
            case 4 -> 0x8F44BE;
            default -> 0xB8891E;
        };
        return (alpha << 24) | (base & 0x00FFFFFF);
    }

    private static Component buildDantianLabel(PlayerCultivationData data) {
        return switch (data.realm().level()) {
            case 0 -> Component.literal(data.rootTested() ? "丹田：初感灵气" : "丹田：凡胎未开");
            case 1 -> Component.literal("丹田：气海旋涡");
            case 2 -> Component.literal("丹田：").append(data.foundationGrade().displayName());
            case 3 -> Component.literal(data.goldenCoreGrade() > 0
                    ? "丹田：" + data.goldenCoreGrade() + "品金丹"
                    : "丹田：金丹初凝");
            case 4 -> Component.literal("丹田：元婴坐莲");
            default -> Component.literal("丹田：").append(data.realm().displayName());
        };
    }

    private static List<Component> buildDantianTooltip(PlayerCultivationData data) {
        List<Component> lines = new ArrayList<>();
        lines.add(buildDantianLabel(data).copy().withStyle(ChatFormatting.GOLD));
        if (data.realm().level() == 0) {
            if (!data.rootTested()) {
                lines.add(Component.literal("尚未开脉，请使用【测灵球】感应灵根").withStyle(ChatFormatting.GRAY));
            } else if (data.cultivationXp() >= 100.0) {
                lines.add(Component.literal("引气已满，点击【冲击炼气】即可踏入仙途").withStyle(ChatFormatting.GREEN));
            } else {
                lines.add(Component.literal("灵脉已开，坐上【蒲团】即可吐纳引气").withStyle(ChatFormatting.GRAY));
            }
        } else {
            lines.add(Component.literal("境界：").withStyle(ChatFormatting.GRAY)
                    .append(data.realm().displayName())
                    .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(CultivationRealm.subStageName(data.realm(), data.subStage()).copy().withStyle(ChatFormatting.AQUA)));
            if (data.realm().level() >= 2) {
                lines.add(Component.literal(String.format("道基稳固：%.0f%%  ·  体魄淬炼：%.0f",
                        data.foundationStability(), data.bodyTemper())).withStyle(ChatFormatting.GREEN));
            }
            if (data.canSeeSpiritRoots()) {
                BodyElement.RootClassification rc = data.rootClassification();
                lines.add(Component.literal("主灵脉：").withStyle(ChatFormatting.GRAY).append(rc.grade().displayName()));
            }
        }
        return lines;
    }

    private static void drawVein(GuiGraphics gg, int x0, int y0, int x1, int y1, int coreCol, int glowCol) {
        drawLine(gg, x0, y0, x1, y1, coreCol);
        drawLine(gg, x0 + 1, y0, x1 + 1, y1, glowCol);
    }

    private static void drawLine(GuiGraphics gg, int x0, int y0, int x1, int y1, int col) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        if (steps <= 0) {
            gg.fill(x0, y0, x0 + 1, y0 + 1, col);
            return;
        }
        for (int i = 0; i <= steps; i++) {
            int px = x0 + Math.round((x1 - x0) * (i / (float) steps));
            int py = y0 + Math.round((y1 - y0) * (i / (float) steps));
            gg.fill(px, py, px + 1, py + 1, col);
        }
    }

    private static void drawDisc(GuiGraphics gg, int cx, int cy, int r, int col) {
        for (int dy = -r; dy <= r; dy++) {
            int span = (int) Math.floor(Math.sqrt(r * r - dy * dy));
            gg.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, col);
        }
    }

    private static void drawRing(GuiGraphics gg, int cx, int cy, int r, int col) {
        int steps = Math.max(20, r * 6);
        for (int i = 0; i < steps; i++) {
            double a = (i / (double) steps) * Math.PI * 2.0;
            int px = cx + (int) Math.round(Math.cos(a) * r);
            int py = cy + (int) Math.round(Math.sin(a) * r);
            gg.fill(px, py, px + 1, py + 1, col);
        }
    }
}
