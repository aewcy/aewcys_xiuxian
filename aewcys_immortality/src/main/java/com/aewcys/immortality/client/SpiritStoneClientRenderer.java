package com.aewcys.immortality.client;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.SpiritStoneData;
import com.aewcys.immortality.api.SpiritStoneGrade;
import com.aewcys.immortality.item.SpiritStoneItem;
import com.aewcys.immortality.logic.CultivationLogic;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * First-person floating Spirit Stone dissipation animation:
 * While holding right-click, glides the stone from hand to lower-center in front of the player,
 * gently pulses in sync with eating-like absorption, sheds a spiritual aura, and gradually turns
 * translucent/smaller as spirit capacity is absorbed.
 */
@EventBusSubscriber(modid = AewcysImmortalityMod.MODID, value = Dist.CLIENT)
public final class SpiritStoneClientRenderer {
    private static final ResourceLocation ORB_GLOW =
            ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "textures/vfx/orb_glow.png");

    private static boolean sessionActive = false;
    private static Item sessionItem = null;
    private static InteractionHand sessionHand = null;
    private static double sessionStartStoneSpirit = 0.0;
    private static double sessionInitialMissing = 0.0;
    private static float lastTicksUsed = 0.0f;

    private SpiritStoneClientRenderer() {
    }

    @SubscribeEvent
    static void onClientTickPost(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !player.isUsingItem() || !(player.getUseItem().getItem() instanceof SpiritStoneItem)) {
            sessionActive = false;
            sessionItem = null;
            sessionHand = null;
            lastTicksUsed = 0.0f;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ItemStack stack = event.getItemStack();
        if (player == null || mc.level == null || stack.isEmpty() || !(stack.getItem() instanceof SpiritStoneItem stoneItem)) {
            return;
        }
        if (!player.isUsingItem() || player.getUsedItemHand() != event.getHand() || player.getUseItemRemainingTicks() <= 0) {
            return;
        }

        event.setCanceled(true);

        float partialTick = event.getPartialTick();
        float ticksUsed = Math.max(0.0f,
                (SpiritStoneItem.USE_DURATION_TICKS - player.getUseItemRemainingTicks()) + partialTick - 1.0f);

        SpiritStoneGrade grade = stoneItem.grade();
        if (!sessionActive || sessionItem != stoneItem || sessionHand != event.getHand()
                || ticksUsed + 0.5f < lastTicksUsed) {
            sessionActive = true;
            sessionItem = stoneItem;
            sessionHand = event.getHand();
            sessionStartStoneSpirit = SpiritStoneData.fromStack(stack, grade).remainingSpirit();
            double maxSpirit = CultivationLogic.getMaxSpiritEnergy(player);
            sessionInitialMissing = Math.max(0.0, maxSpirit - ClientCultivationCache.get().spiritEnergy());
        }
        lastTicksUsed = ticksUsed;

        double estDrained = estimateDrainedSpirit(grade, ticksUsed);
        double maxDrainThisHold = Math.min(sessionStartStoneSpirit, Math.max(0.01, sessionInitialMissing));
        estDrained = Math.min(estDrained, maxDrainThisHold);

        double liveStoneRemaining = Math.max(0.0, sessionStartStoneSpirit - estDrained);
        float capRemainingRatio = (float) Mth.clamp(liveStoneRemaining / Math.max(1.0, grade.maxSpirit()), 0.0, 1.0);
        float holdProgress = (float) Mth.clamp(estDrained / Math.max(0.01, maxDrainThisHold), 0.0, 1.0);

        float glide = Mth.clamp(ticksUsed / 5.0f, 0.0f, 1.0f);
        float ease = glide * glide * (3.0f - 2.0f * glide);

        HumanoidArm arm = (event.getHand() == InteractionHand.MAIN_HAND)
                ? player.getMainArm()
                : player.getMainArm().getOpposite();
        float side = (arm == HumanoidArm.RIGHT) ? 1.0f : -1.0f;

        float startX = side * 0.56f;
        float startY = -0.52f + event.getEquipProgress() * -0.6f;
        float startZ = -0.72f;

        // Float to lower-center cleanly between crosshair and bottom Spirit Orb HUD
        float hoverY = Mth.sin(ticksUsed * 0.16f) * 0.012f;
        float eatPulse = ticksUsed > 4.0f
                ? Mth.abs(Mth.cos(ticksUsed / 4.0f * (float) Math.PI)) * 0.028f
                : 0.0f;
        float targetX = 0.0f;
        float targetY = -0.15f + hoverY + eatPulse * 0.40f;
        float targetZ = -0.82f + eatPulse * 0.55f;

        float curX = Mth.lerp(ease, startX, targetX);
        float curY = Mth.lerp(ease, startY, targetY);
        float curZ = Mth.lerp(ease, startZ, targetZ);

        // Smooth scale reduction + alpha translucency as the stone slowly dissipates
        float baseAlpha = Mth.clamp(0.28f + 0.72f * capRemainingRatio, 0.25f, 1.0f);
        float activeFade = 1.0f - 0.58f * holdProgress;
        float shimmer = ticksUsed > 4.0f ? 0.07f * (0.5f + 0.5f * Mth.sin(ticksUsed * 0.45f)) : 0.0f;
        float alpha = Mth.clamp(Mth.lerp(ease, 1.0f, baseAlpha * activeFade - shimmer), 0.15f, 1.0f);

        float idleScale = 0.28f;
        float capScale = 0.21f + 0.13f * capRemainingRatio;
        float targetScale = capScale * (1.0f - 0.26f * holdProgress);
        float scale = Mth.lerp(ease, idleScale, targetScale);

        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();

        poseStack.pushPose();
        poseStack.translate(curX, curY, curZ);

        // Soft spiritual halo floating immediately behind the absorbing stone
        float haloAlpha = Mth.clamp(0.42f * ease * (0.35f + 0.65f * alpha), 0.0f, 0.55f);
        if (haloAlpha > 0.01f) {
            renderAuraHalo(poseStack, buffers, grade.auraRgb(), scale * 0.95f, haloAlpha);
        }

        float rotY = Mth.lerp(ease, side * 18.0f, Mth.sin(ticksUsed * 0.09f) * 14.0f);
        float rotX = Mth.lerp(ease, 0.0f, -6.0f + eatPulse * 90.0f);
        poseStack.mulPose(Axis.YP.rotationDegrees(rotY));
        poseStack.mulPose(Axis.XP.rotationDegrees(rotX));
        poseStack.scale(scale, scale, scale);

        int blendedLight = ease > 0.35f ? LightTexture.FULL_BRIGHT : event.getPackedLight();
        MultiBufferSource alphaBuffers = new TranslucentAlphaBuffers(buffers, alpha);

        mc.getItemRenderer().renderStatic(
                stack,
                ItemDisplayContext.FIXED,
                blendedLight,
                OverlayTexture.NO_OVERLAY,
                poseStack,
                alphaBuffers,
                mc.level,
                player.getId()
        );

        poseStack.popPose();
    }

    private static double estimateDrainedSpirit(SpiritStoneGrade grade, float ticksUsed) {
        if (ticksUsed < 4.0f) {
            return 0.0;
        }
        int fullTicks = (int) Math.floor(ticksUsed);
        double total = 0.0;
        for (int t = 4; t <= fullTicks; t++) {
            total += grade.absorbRateAtTick(t);
        }
        float frac = ticksUsed - fullTicks;
        if (frac > 0.0f) {
            total += grade.absorbRateAtTick(fullTicks + 1) * frac;
        }
        return total;
    }

    private static void renderAuraHalo(PoseStack poseStack, MultiBufferSource buffers,
                                       Vector3f rgb, float halfSize, float alpha) {
        poseStack.pushPose();
        poseStack.translate(0.0f, 0.0f, -0.04f);
        PoseStack.Pose pose = poseStack.last();
        Matrix4f mat = pose.pose();
        // COLOR_WRITE-only emissive translucent glow avoids writing depth over particles or tilted stone edges
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(ORB_GLOW, false));
        int r = Mth.clamp(Math.round(rgb.x() * 255.0f), 0, 255);
        int g = Mth.clamp(Math.round(rgb.y() * 255.0f), 0, 255);
        int b = Mth.clamp(Math.round(rgb.z() * 255.0f), 0, 255);
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);

        vc.addVertex(mat, -halfSize, -halfSize, 0.0f).setColor(r, g, b, a).setUv(0.0f, 1.0f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0.0f, 0.0f, 1.0f);
        vc.addVertex(mat, halfSize, -halfSize, 0.0f).setColor(r, g, b, a).setUv(1.0f, 1.0f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0.0f, 0.0f, 1.0f);
        vc.addVertex(mat, halfSize, halfSize, 0.0f).setColor(r, g, b, a).setUv(1.0f, 0.0f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0.0f, 0.0f, 1.0f);
        vc.addVertex(mat, -halfSize, halfSize, 0.0f).setColor(r, g, b, a).setUv(0.0f, 0.0f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0.0f, 0.0f, 1.0f);
        poseStack.popPose();
    }

    private static final class TranslucentAlphaBuffers implements MultiBufferSource {
        private final MultiBufferSource delegate;
        private final float alphaScale;

        TranslucentAlphaBuffers(MultiBufferSource delegate, float alphaScale) {
            this.delegate = delegate;
            this.alphaScale = alphaScale;
        }

        @Override
        public VertexConsumer getBuffer(RenderType renderType) {
            RenderType target = renderType.isOutline() ? renderType : Sheets.translucentItemSheet();
            return new AlphaVertexConsumer(delegate.getBuffer(target), alphaScale);
        }
    }

    private static final class AlphaVertexConsumer implements VertexConsumer {
        private final VertexConsumer delegate;
        private final float alphaScale;

        AlphaVertexConsumer(VertexConsumer delegate, float alphaScale) {
            this.delegate = delegate;
            this.alphaScale = alphaScale;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return delegate.addVertex(x, y, z);
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            int scaledA = Mth.clamp(Math.round(alpha * alphaScale), 0, 255);
            return delegate.setColor(red, green, blue, scaledA);
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return delegate.setUv(u, v);
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return delegate.setUv1(u, v);
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return delegate.setUv2(u, v);
        }

        @Override
        public VertexConsumer setNormal(float normalX, float normalY, float normalZ) {
            return delegate.setNormal(normalX, normalY, normalZ);
        }

        @Override
        public void putBulkData(PoseStack.Pose pose, BakedQuad quad, float[] brightness,
                                float red, float green, float blue, float alpha,
                                int[] lightmap, int packedOverlay, boolean readExistingColor) {
            delegate.putBulkData(pose, quad, brightness, red, green, blue,
                    Mth.clamp(alpha * alphaScale, 0.0f, 1.0f), lightmap, packedOverlay, readExistingColor);
        }
    }
}
