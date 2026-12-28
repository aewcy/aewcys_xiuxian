package com.aewcys.immortality.client.render;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.BodyElement;
import com.aewcys.immortality.item.SpiritTestingOrbItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Hands-free ceremonial Spirit Testing Orb (测灵球) renderer:
 * Hold right-click 1.2s to awaken, then release — the orb floats out in front of the player
 * and performs a full 4-act ritual (15s on first awakening, 5s on repeat inspection):
 * - Act 1 (0%..33%): Suction & Qi gathering (fine curved filaments spiral inward into the orb)
 * - Act 2 (33%..67%): Sudden awakening wave + delicate Spirit Root spiral bloom (single = 3-shade concentration, multi = wispy colors)
 * - Act 3 (67%..90%): Serene hold as filaments fade & exact result message + 《引气诀》 arrive
 * - Act 4 (90%..100%): Graceful arc back down into the player's hand
 */
@EventBusSubscriber(modid = AewcysImmortalityMod.MODID, value = Dist.CLIENT)
public final class SpiritTestingOrbRenderer extends BlockEntityWithoutLevelRenderer {
    private static SpiritTestingOrbRenderer instance;

    private static final float[] IDLE_TINT = {1.0f, 1.0f, 1.0f};

    private static volatile boolean ritualActive = false;
    private static volatile long ritualStartMs = 0L;
    private static volatile int ritualDurationMs = 15_000;
    private static volatile List<PixelSphereRenderer.SpiralTint> ritualArms = List.of();
    private static volatile float[] ritualBaseTint = IDLE_TINT;
    private static volatile int lastCueStage = -1;

    public static SpiritTestingOrbRenderer getInstance() {
        if (instance == null) {
            Minecraft mc = Minecraft.getInstance();
            instance = new SpiritTestingOrbRenderer(mc);
        }
        return instance;
    }

    private SpiritTestingOrbRenderer(Minecraft mc) {
        super(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels());
    }

    public static void startRitual(boolean newlyTested, int durationMs, List<Integer> roots, boolean primordial) {
        ritualActive = true;
        ritualStartMs = Util.getMillis();
        ritualDurationMs = Math.max(3_000, durationMs);
        lastCueStage = 0;

        int[] weights = BodyElement.toArray(roots);
        List<PixelSphereRenderer.SpiralTint> arms = buildSpiralArms(weights, primordial);
        ritualArms = arms;

        if (primordial) {
            ritualBaseTint = new float[]{0.94f, 0.90f, 0.98f};
        } else {
            // Subtle average hue softly warming the outer jade orb shell (kept light & translucent!)
            float sumR = 0.0f, sumG = 0.0f, sumB = 0.0f, sumW = 0.0f;
            for (int i = 0; i < 5; i++) {
                if (weights[i] >= BodyElement.EFFECTIVE_ROOT_THRESHOLD) {
                    float[] c = PixelSphereRenderer.ELEMENT_SOFT_RGB[i];
                    sumR += c[0] * weights[i];
                    sumG += c[1] * weights[i];
                    sumB += c[2] * weights[i];
                    sumW += weights[i];
                }
            }
            if (sumW > 0.0f) {
                ritualBaseTint = new float[]{
                        Mth.lerp(0.32f, 1.0f, sumR / sumW),
                        Mth.lerp(0.32f, 1.0f, sumG / sumW),
                        Mth.lerp(0.32f, 1.0f, sumB / sumW)
                };
            } else {
                ritualBaseTint = IDLE_TINT;
            }
        }
    }

    private static List<PixelSphereRenderer.SpiralTint> buildSpiralArms(int[] weights, boolean primordial) {
        List<PixelSphereRenderer.SpiralTint> arms = new ArrayList<>();
        if (primordial) {
            // 5 whisper-delicate pastel arms for hidden Primordial Harmony root
            for (int i = 0; i < 5; i++) {
                float[] c = PixelSphereRenderer.ELEMENT_SOFT_RGB[i];
                arms.add(new PixelSphereRenderer.SpiralTint(c[0], c[1], c[2], 0.80f));
            }
            return arms;
        }

        List<Integer> activeIndices = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            if (weights[i] >= BodyElement.EFFECTIVE_ROOT_THRESHOLD) {
                activeIndices.add(i);
            }
        }
        if (activeIndices.isEmpty()) {
            // Safety fallback to highest element
            int best = 0;
            for (int i = 1; i < 5; i++) {
                if (weights[i] > weights[best]) best = i;
            }
            activeIndices.add(best);
        }

        if (activeIndices.size() == 1) {
            // Single (Heavenly) Spirit Root: SAME element color in 3 concentration/brightness tiers!
            float[] c = PixelSphereRenderer.ELEMENT_SOFT_RGB[activeIndices.get(0)];
            arms.add(new PixelSphereRenderer.SpiralTint(c[0] * 0.62f, c[1] * 0.62f, c[2] * 0.62f, 0.90f)); // 深浓
            arms.add(new PixelSphereRenderer.SpiralTint(c[0], c[1], c[2], 0.98f));                         // 纯正
            arms.add(new PixelSphereRenderer.SpiralTint(
                    Math.min(1.0f, c[0] * 0.45f + 0.55f),
                    Math.min(1.0f, c[1] * 0.45f + 0.55f),
                    Math.min(1.0f, c[2] * 0.45f + 0.55f),
                    0.85f));                                                                                // 澄亮
            return arms;
        }

        // Multi-element roots (2..5): 1 translucent wisp arm per effective root, softly weighted by proportion
        int maxW = 1;
        for (int idx : activeIndices) {
            if (weights[idx] > maxW) maxW = weights[idx];
        }
        for (int idx : activeIndices) {
            float[] c = PixelSphereRenderer.ELEMENT_SOFT_RGB[idx];
            float weightFactor = 0.66f + 0.34f * (weights[idx] / (float) maxW);
            arms.add(new PixelSphereRenderer.SpiralTint(c[0], c[1], c[2], weightFactor));
        }
        return arms;
    }

    @SubscribeEvent
    static void onClientTickPost(ClientTickEvent.Post event) {
        if (!ritualActive) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            ritualActive = false;
            return;
        }
        // Cancel client animation cleanly if player switches completely away from the orb
        boolean holdingOrb = player.getMainHandItem().getItem() instanceof SpiritTestingOrbItem
                || player.getOffhandItem().getItem() instanceof SpiritTestingOrbItem;
        if (!holdingOrb) {
            ritualActive = false;
            return;
        }
        long elapsed = Util.getMillis() - ritualStartMs;
        if (elapsed >= ritualDurationMs) {
            ritualActive = false;
            return;
        }
        float frac = elapsed / (float) ritualDurationMs;
        // Soft ceremonial sound cues matching the 4 visual acts
        if (frac >= 0.14f && lastCueStage < 1) {
            lastCueStage = 1;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.78f, 0.38f));
        } else if (frac >= 0.27f && lastCueStage < 2) {
            lastCueStage = 2;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.05f, 0.48f));
        } else if (frac >= 0.333f && lastCueStage < 3) {
            lastCueStage = 3; // Reveal snap!
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.18f, 0.78f));
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BEACON_POWER_SELECT, 1.25f, 0.35f));
        } else if (frac >= 0.667f && lastCueStage < 4) {
            lastCueStage = 4; // Confirmation hold chime!
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_CLUSTER_PLACE, 1.15f, 0.45f));
        } else if (frac >= 0.90f && lastCueStage < 5) {
            lastCueStage = 5; // Gentle return hum
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_STEP, 0.92f, 0.32f));
        }
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext displayContext,
                             PoseStack poseStack, MultiBufferSource buffer,
                             int packedLight, int packedOverlay) {
        boolean isGround = displayContext == ItemDisplayContext.GROUND;
        float localCy = isGround ? 0.68f : 0.5f;
        float radius = isGround ? 0.21f : 0.18f;
        float phaseSeed = isGround ? 0.37f : 0.63f;

        PixelSphereRenderer.drawCenteredAtLocal(poseStack, buffer,
                0.5f, localCy, 0.5f, radius,
                1.0f, 1.0f, 1.0f,
                0.0f, phaseSeed, 0.0f, 0.0f, 0.08f,
                packedLight);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ItemStack stack = event.getItemStack();
        if (player == null || mc.level == null || stack.isEmpty() || !(stack.getItem() instanceof SpiritTestingOrbItem)) {
            return;
        }

        event.setCanceled(true);

        HumanoidArm arm = event.getHand() == InteractionHand.MAIN_HAND
                ? player.getMainArm()
                : player.getMainArm().getOpposite();
        float side = arm == HumanoidArm.RIGHT ? 1.0f : -1.0f;
        float time = PixelSphereRenderer.timeSeconds();

        float idleX = side * 0.50f;
        float idleY = -0.37f + event.getEquipProgress() * -0.42f + Mth.sin(time * 2.1f) * 0.010f;
        float idleZ = -0.82f;

        float centerX = 0.0f;
        float centerY = -0.14f + Mth.sin(time * 1.4f) * 0.012f;
        float centerZ = -0.70f;

        // Priority 1: Active hands-free 15s (or 5s inspect) 4-act ceremony
        if (ritualActive) {
            long elapsed = Util.getMillis() - ritualStartMs;
            float frac = Mth.clamp(elapsed / (float) ritualDurationMs, 0.0f, 1.0f);

            // Smooth position arc: float up cleanly (0..0.06), hold center (0.06..0.90), gently arc back into hand (0.90..1.0)
            float posBlend;
            float arcLift = 0.0f;
            if (frac < 0.06f) {
                float u = frac / 0.06f;
                posBlend = u * u * (3.0f - 2.0f * u);
            } else if (frac < 0.90f) {
                posBlend = 1.0f;
            } else {
                float u = (frac - 0.90f) / 0.10f;
                float ease = u * u * (3.0f - 2.0f * u);
                posBlend = 1.0f - ease;
                arcLift = Mth.sin(u * (float) Math.PI) * 0.06f; // Graceful curved return arc into hand!
            }

            // Act timings:
            // Act 1 (0.00..0.333): Suction filaments gather & accelerate
            // Act 2 (0.333..0.667): Sudden flash/ripple + delicate Spirit Root spiral bloom
            // Act 3 (0.667..0.900): Calm hold (filaments dissolve, text + 《引气诀》 arrive at 0.667)
            // Act 4 (0.900..1.000): Soft dissolve & return to hand
            float suctionIntensity;
            float pullSpeed;
            float spiralMix;
            float filamentColorBlend;
            float wave = 0.0f;
            float progress;
            float emissive;
            float swirlVeil;
            float tremor = 0.0f;

            if (frac < 0.333f) {
                float u = frac / 0.333f;
                suctionIntensity = Mth.clamp(0.18f + u * 0.92f, 0.0f, 1.0f);
                pullSpeed = Mth.lerp(u, 0.36f, 1.25f);
                spiralMix = 0.0f;
                filamentColorBlend = 0.0f;
                progress = u;
                emissive = Mth.lerp(u, 0.18f, 0.85f);
                swirlVeil = u * 0.55f;
                tremor = u * u * 0.009f;
            } else if (frac < 0.667f) {
                float u = (frac - 0.333f) / 0.334f;
                suctionIntensity = Mth.lerp(u, 0.95f, 0.55f);
                pullSpeed = Mth.lerp(u, 1.15f, 0.48f);
                spiralMix = smoothstep(0.0f, 0.28f, u);
                filamentColorBlend = smoothstep(0.0f, 0.35f, u);
                wave = u < 0.32f ? Mth.clamp(u / 0.32f, 0.02f, 0.98f) : 0.0f;
                progress = Mth.lerp(u, 0.92f, 0.42f);
                emissive = u < 0.22f ? Mth.lerp(u / 0.22f, 1.0f, 0.72f) : 0.66f;
                swirlVeil = Mth.lerp(u, 0.45f, 0.20f);
                tremor = u < 0.16f ? (1.0f - u / 0.16f) * 0.011f : 0.0f;
            } else if (frac < 0.90f) {
                float u = (frac - 0.667f) / 0.233f;
                suctionIntensity = Math.max(0.0f, (1.0f - u * 1.4f) * 0.50f);
                pullSpeed = 0.35f;
                spiralMix = 1.0f;
                filamentColorBlend = 1.0f;
                progress = 0.30f;
                emissive = Mth.lerp(u, 0.62f, 0.48f);
                swirlVeil = 0.12f;
            } else {
                float u = (frac - 0.90f) / 0.10f;
                suctionIntensity = 0.0f;
                pullSpeed = 0.25f;
                spiralMix = 1.0f - u;
                filamentColorBlend = 1.0f - u;
                progress = Mth.lerp(u, 0.26f, 0.0f);
                emissive = Mth.lerp(u, 0.46f, 0.08f);
                swirlVeil = 0.0f;
            }

            float shakeX = Mth.sin(time * 28.0f) * tremor;
            float shakeY = Mth.cos(time * 33.0f) * tremor;
            float cx = Mth.lerp(posBlend, idleX, centerX) + shakeX;
            float cy = Mth.lerp(posBlend, idleY, centerY) + arcLift + shakeY;
            float cz = Mth.lerp(posBlend, idleZ, centerZ);
            float radius = Mth.lerp(posBlend, 0.175f, 0.215f);

            float colorTintBlend = spiralMix * 0.85f;
            float br = Mth.lerp(colorTintBlend, 1.0f, ritualBaseTint[0]);
            float bg = Mth.lerp(colorTintBlend, 1.0f, ritualBaseTint[1]);
            float bb = Mth.lerp(colorTintBlend, 1.0f, ritualBaseTint[2]);

            // Subtle outer filaments spiraling smoothly into the orb
            PixelSphereRenderer.drawSuctionFilaments(event.getPoseStack(), event.getMultiBufferSource(),
                    cx, cy, cz, radius,
                    suctionIntensity, pullSpeed, filamentColorBlend, ritualArms);

            // Base crystal sphere + mist + soft reveal ripple
            PixelSphereRenderer.drawInViewSpace(event.getPoseStack(), event.getMultiBufferSource(),
                    cx, cy, cz, radius,
                    br, bg, bb,
                    progress, 0.12f, swirlVeil, wave, emissive,
                    event.getPackedLight());

            // Delicate single-root concentration / multi-root wispy orbiting spiral inside orb
            PixelSphereRenderer.drawRootSpiralArms(event.getPoseStack(), event.getMultiBufferSource(),
                    cx, cy, cz, radius,
                    ritualArms, spiralMix, 0.85f + progress * 0.55f);
            return;
        }

        // Priority 2: Brief 1.2s right-click hold trigger smoothly nudging orb upward before hands-free ceremony begins
        boolean usingThisHand = player.isUsingItem()
                && player.getUsedItemHand() == event.getHand()
                && player.getUseItemRemainingTicks() > 0;
        if (usingThisHand) {
            float partialTick = event.getPartialTick();
            float ticksUsed = Math.max(0.0f,
                    (SpiritTestingOrbItem.USE_DURATION_TICKS - player.getUseItemRemainingTicks()) + partialTick - 1.0f);
            float hold = Mth.clamp(ticksUsed / (float) SpiritTestingOrbItem.USE_DURATION_TICKS, 0.0f, 1.0f);
            float ease = hold * hold * (3.0f - 2.0f * hold);
            float cx = Mth.lerp(ease * 0.45f, idleX, centerX);
            float cy = Mth.lerp(ease * 0.45f, idleY, centerY);
            float cz = Mth.lerp(ease * 0.45f, idleZ, centerZ);
            float radius = Mth.lerp(ease, 0.175f, 0.195f);

            PixelSphereRenderer.drawSuctionFilaments(event.getPoseStack(), event.getMultiBufferSource(),
                    cx, cy, cz, radius, hold * 0.25f, 0.35f, 0.0f, List.of());
            PixelSphereRenderer.drawInViewSpace(event.getPoseStack(), event.getMultiBufferSource(),
                    cx, cy, cz, radius,
                    1.0f, 1.0f, 1.0f,
                    hold * 0.30f, 0.12f, hold * 0.20f, 0.0f, Mth.lerp(hold, 0.08f, 0.28f),
                    event.getPackedLight());
            return;
        }

        // Priority 3: Serene idle orb in side hand (never blocks crosshair, eats ambient/BSL shadows)
        PixelSphereRenderer.drawInViewSpace(event.getPoseStack(), event.getMultiBufferSource(),
                idleX, idleY, idleZ, 0.175f,
                1.0f, 1.0f, 1.0f,
                0.0f, 0.12f, 0.0f, 0.0f, 0.08f,
                event.getPackedLight());
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / Math.max(1.0e-5f, edge1 - edge0), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }
}
