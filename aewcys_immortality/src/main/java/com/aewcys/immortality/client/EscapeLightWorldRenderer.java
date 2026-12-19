package com.aewcys.immortality.client;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.network.SyncFlightStatePayload;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pure Procedural OpenGL Dual-Pass Geometry Renderer (Zero Texture Artifacts, Shader-Agnostic):
 * - Pass 1 (Translucent Cloud-Mist): Long-range, 50s persistent Y>=280 Escape-Light twin sky contrails for both solo & multiplayer,
 *   using feathered multi-strip vertex alpha (no Sampler2 shader conflicts or premature tail popping).
 * - Pass 2 (Dual-Pass Additive Geometry + Quadratic Bezier + Layered Noise):
 *   Smooth C1 quadratic Bezier flight trails (1.35s glide tail), softly glowing outer Dao aura enveloping the visible
 *   gliding player, core beam, helical sword-qi ribbons, radial annulus shockwaves, and Mach vapor domes.
 */
@EventBusSubscriber(modid = AewcysImmortalityMod.MODID, value = Dist.CLIENT)
public final class EscapeLightWorldRenderer {
    // Longer graceful Escape-Light trajectory (~1.35s glide arc across turn curves)
    private static final int MAX_TRAIL_POINTS = 78;
    private static final long TRAIL_LIFE_MS = 1_350L;
    private static final long ESCAPE_CHARGE_DURATION_MS = 250L;

    // Long-lived, long-distance Escape-Light sky contrails (Y >= 280 & flight speed >= 26 b/s, 50s retention, ~7200 blocks capacity)
    private static final int MAX_CONTRAIL_POINTS = 2_400;
    private static final long CONTRAIL_LIFE_MS = 50_000L;
    private static final double CONTRAIL_ALTITUDE_MIN = 280.0;
    private static final double CONTRAIL_MIN_SPEED_BPS = 26.0;

    private static final int MAX_WIND_STREAKS = 128;
    private static final int MAX_MOTES = 140;
    private static final int MAX_SPLINE_VERTICES = (MAX_TRAIL_POINTS + 4) * 5;

    // 5-Tier Speed-Reactive Escape-Light Spectrum: <160 -> 160..350 -> 350..650 -> 650..900 -> >=900 b/s
    private static final float[] TIER_BPS = {0.0f, 160.0f, 350.0f, 650.0f, 900.0f};
    private static final String[] TIER_NAMES = {"素白流风", "碧青金虹", "炽金赤霄", "紫霄破虚", "太初极虹"};
    private static final int[] TIER_HUD_HEX = {0xFFE2F5FF, 0xFF66EEBE, 0xFFFFD05A, 0xFFCC8BFF, 0xFFFFF4DC};
    private static final int[][] TIER_PRIMARY_RGB = {
            {215, 244, 255}, // Tier 1: 素白流风
            {84, 244, 194},  // Tier 2: 碧青金虹
            {255, 198, 66},  // Tier 3: 炽金赤霄
            {194, 118, 255}, // Tier 4: 紫霄破虚
            {255, 247, 226}  // Tier 5: 太初曜白
    };
    private static final int[][] TIER_SECONDARY_RGB = {
            {138, 214, 248}, // 天青气纹
            {248, 214, 96},  // 旭金流芒
            {255, 118, 52},  // 赤霄炎彩
            {96, 222, 255},  // 玄电青虹
            {226, 152, 255}  // 幻彩紫金
    };
    private static final float[] TIER_INTENSITY = {0.64f, 0.86f, 1.02f, 1.15f, 1.28f};
    private static final float[] TIER_WIDTH_SCALE = {0.72f, 0.90f, 1.08f, 1.22f, 1.35f};
    private static final float[] TIER_WING_SPAN = {0.00f, 0.45f, 0.86f, 1.18f, 1.48f};
    private static final float[] TIER_DOME_ALPHA = {0.00f, 0.00f, 0.36f, 0.65f, 0.92f};
    private static final int[] TIER_HELIX_COUNT = {2, 4, 4, 5, 6};

    public record SpeedTierInfo(int tier, String name, int hudHex, int[] primaryRgb, int[] secondaryRgb) {
    }

    private static final class SpeedProfile {
        int r, g, b;
        int secR, secG, secB;
        int coreR, coreG, coreB;
        float intensity;
        float widthScale;
        float wingSpan;
        float domeAlpha;
        int helixCount;
        float speedBps;
    }

    private static final int[][] ELEMENT_RGB = {
            {255, 224, 96},   // Metal (金虹)
            {76, 255, 152},   // Wood  (青霓)
            {72, 226, 255},   // Water (碧流)
            {255, 112, 68},   // Fire  (赤霄)
            {255, 194, 78}    // Earth (玄黄)
    };
    private static final int[] PRIMORDIAL_RGB = {188, 134, 255};
    private static final int[] WHITE_RGB = {255, 255, 255};

    private record TrailSample(double x, double y, double z, long timeMs, boolean breakBefore) {
    }

    private record ContrailSample(
            double cx, double cy, double cz,
            double lx, double ly, double lz,
            double rx, double ry, double rz,
            double rightX, double rightY, double rightZ,
            long timeMs, boolean breakBefore
    ) {
    }

    private record LastPosSample(double x, double y, double z, long timeMs) {
    }

    private static final class WindStreak {
        Vec3 pos;
        Vec3 dir;
        float length;
        float speedPerTick;
        float life;
        float maxLife;
    }

    private static final class GlowMote {
        Vec3 pos;
        Vec3 vel;
        float size;
        int[] rgb;
        float life;
        float maxLife;
    }

    private static final class ShockRing {
        Vec3 origin;
        Vec3 forward;
        int[] rgb;
        float maxRadius;
        long startMs;
        long durationMs;
    }

    private static final Map<Integer, Deque<TrailSample>> TRAILS = new ConcurrentHashMap<>();
    private static final Set<Integer> TRAIL_NEEDS_BREAK = ConcurrentHashMap.newKeySet();
    private static final Map<Integer, Deque<ContrailSample>> CONTRAILS = new ConcurrentHashMap<>();
    private static final Set<Integer> CONTRAIL_NEEDS_BREAK = ConcurrentHashMap.newKeySet();
    private static final Map<Integer, LastPosSample> LAST_PLAYER_POS = new ConcurrentHashMap<>();
    private static final Map<Integer, Long> ESCAPE_START_MS = new ConcurrentHashMap<>();
    private static final Map<Integer, Long> CHARGE_START_MS = new ConcurrentHashMap<>();
    private static final Map<Integer, Float> SMOOTH_VISUAL_BPS = new ConcurrentHashMap<>();
    private static final SpeedProfile SCRATCH_PROFILE = new SpeedProfile();
    private static final List<WindStreak> WIND_STREAKS = new ArrayList<>(MAX_WIND_STREAKS);
    private static final List<GlowMote> MOTES = new ArrayList<>(MAX_MOTES);
    private static final List<ShockRing> SHOCK_RINGS = new ArrayList<>(16);
    private static final List<Player> ACTIVE_ESCAPE_SCRATCH = new ArrayList<>(8);
    private static final List<Player> ACTIVE_CHARGE_SCRATCH = new ArrayList<>(8);
    private static final List<TrailSample> CHAIN_SCRATCH = new ArrayList<>(MAX_TRAIL_POINTS + 4);
    private static final double[] SPLINE_X = new double[MAX_SPLINE_VERTICES];
    private static final double[] SPLINE_Y = new double[MAX_SPLINE_VERTICES];
    private static final double[] SPLINE_Z = new double[MAX_SPLINE_VERTICES];
    private static final float[] SPLINE_FADE = new float[MAX_SPLINE_VERTICES];
    private static final Random RNG = new Random();

    private EscapeLightWorldRenderer() {
    }

    public static void clearAll() {
        TRAILS.clear();
        TRAIL_NEEDS_BREAK.clear();
        CONTRAILS.clear();
        CONTRAIL_NEEDS_BREAK.clear();
        LAST_PLAYER_POS.clear();
        ESCAPE_START_MS.clear();
        CHARGE_START_MS.clear();
        SMOOTH_VISUAL_BPS.clear();
        WIND_STREAKS.clear();
        MOTES.clear();
        SHOCK_RINGS.clear();
    }

    public static void spawnShockRing(Player player, Vec3 forward, float maxRadius, long durationMs) {
        if (player == null || forward.lengthSqr() < 1e-6) {
            return;
        }
        float bps = SMOOTH_VISUAL_BPS.getOrDefault(player.getId(), (float) (player.getDeltaMovement().length() * 20.0));
        evaluateSpeedProfile(bps, SCRATCH_PROFILE);
        ShockRing ring = new ShockRing();
        ring.origin = player.position().add(0.0, 0.9, 0.0).add(forward.normalize().scale(0.95));
        ring.forward = forward.normalize();
        ring.rgb = new int[]{SCRATCH_PROFILE.r, SCRATCH_PROFILE.g, SCRATCH_PROFILE.b};
        ring.maxRadius = maxRadius;
        ring.startMs = System.currentTimeMillis();
        ring.durationMs = durationMs;
        SHOCK_RINGS.add(ring);
    }

    /**
     * Public shared tier classifier used by Flight HUD, K-menu speed preview, and 3D Escape-Light rendering.
     */
    public static SpeedTierInfo resolveSpeedTierInfo(float speedBps) {
        int idx = 0;
        for (int i = TIER_BPS.length - 1; i >= 0; i--) {
            if (speedBps >= TIER_BPS[i]) {
                idx = i;
                break;
            }
        }
        return new SpeedTierInfo(idx + 1, TIER_NAMES[idx], TIER_HUD_HEX[idx], TIER_PRIMARY_RGB[idx], TIER_SECONDARY_RGB[idx]);
    }

    private static void evaluateSpeedProfile(float speedBps, SpeedProfile out) {
        float clamped = Math.max(0.0f, speedBps);
        out.speedBps = clamped;
        int lower = 0;
        for (int i = TIER_BPS.length - 1; i >= 0; i--) {
            if (clamped >= TIER_BPS[i]) {
                lower = i;
                break;
            }
        }
        int upper = Math.min(TIER_BPS.length - 1, lower + 1);
        float blend = 0.0f;
        if (upper > lower) {
            float span = Math.max(1.0f, TIER_BPS[upper] - TIER_BPS[lower]);
            // Smooth cross-fade across the top 55% of each tier so speed adjustments glow continuously
            blend = Mth.clamp(((clamped - TIER_BPS[lower]) / span - 0.35f) / 0.65f, 0.0f, 1.0f);
        }

        out.r = Math.round(Mth.lerp(blend, TIER_PRIMARY_RGB[lower][0], TIER_PRIMARY_RGB[upper][0]));
        out.g = Math.round(Mth.lerp(blend, TIER_PRIMARY_RGB[lower][1], TIER_PRIMARY_RGB[upper][1]));
        out.b = Math.round(Mth.lerp(blend, TIER_PRIMARY_RGB[lower][2], TIER_PRIMARY_RGB[upper][2]));
        out.secR = Math.round(Mth.lerp(blend, TIER_SECONDARY_RGB[lower][0], TIER_SECONDARY_RGB[upper][0]));
        out.secG = Math.round(Mth.lerp(blend, TIER_SECONDARY_RGB[lower][1], TIER_SECONDARY_RGB[upper][1]));
        out.secB = Math.round(Mth.lerp(blend, TIER_SECONDARY_RGB[lower][2], TIER_SECONDARY_RGB[upper][2]));
        out.coreR = Math.min(255, Math.round(Mth.lerp(0.65f, out.r, 255)));
        out.coreG = Math.min(255, Math.round(Mth.lerp(0.65f, out.g, 255)));
        out.coreB = Math.min(255, Math.round(Mth.lerp(0.65f, out.b, 255)));

        out.intensity = Mth.lerp(blend, TIER_INTENSITY[lower], TIER_INTENSITY[upper]);
        out.widthScale = Mth.lerp(blend, TIER_WIDTH_SCALE[lower], TIER_WIDTH_SCALE[upper]);
        out.wingSpan = Mth.lerp(blend, TIER_WING_SPAN[lower], TIER_WING_SPAN[upper]);
        out.domeAlpha = Mth.lerp(blend, TIER_DOME_ALPHA[lower], TIER_DOME_ALPHA[upper]);
        out.helixCount = blend >= 0.55f ? TIER_HELIX_COUNT[upper] : TIER_HELIX_COUNT[lower];
    }

    public static void tickWindAndMotes(LocalPlayer player, float speedBps, Vec3 lookDir, boolean escapeActive, boolean chargingActive) {
        Iterator<WindStreak> it = WIND_STREAKS.iterator();
        while (it.hasNext()) {
            WindStreak ws = it.next();
            ws.life += 1.0f;
            ws.pos = ws.pos.subtract(ws.dir.scale(ws.speedPerTick));
            if (ws.life >= ws.maxLife) {
                it.remove();
            }
        }

        Iterator<GlowMote> mit = MOTES.iterator();
        while (mit.hasNext()) {
            GlowMote m = mit.next();
            m.life += 1.0f;
            m.pos = m.pos.add(m.vel);
            if (m.life >= m.maxLife) {
                mit.remove();
            }
        }

        if (!player.getAbilities().flying || lookDir.lengthSqr() < 1e-6) {
            return;
        }

        Vec3 fwd = lookDir.normalize();
        Vec3 upRef = Math.abs(fwd.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = fwd.cross(upRef).normalize();
        Vec3 up = right.cross(fwd).normalize();

        if (chargingActive) {
            int[] rgb = resolvePlayerDaoColor(player);
            Vec3 center = player.position().add(0.0, 0.92, 0.0);
            for (int i = 0; i < 3 && MOTES.size() < MAX_MOTES; i++) {
                double ang = RNG.nextDouble() * Math.PI * 2.0;
                double elev = (RNG.nextDouble() - 0.5) * Math.PI * 0.75;
                double rad = 1.9 + RNG.nextDouble() * 1.4;
                Vec3 dirOut = right.scale(Math.cos(ang) * Math.cos(elev))
                        .add(up.scale(Math.sin(elev)))
                        .add(fwd.scale(Math.sin(ang) * Math.cos(elev)))
                        .normalize();
                GlowMote gm = new GlowMote();
                gm.pos = center.add(dirOut.scale(rad));
                gm.vel = dirOut.scale(-0.22 - RNG.nextDouble() * 0.12);
                gm.size = 0.052f + RNG.nextFloat() * 0.045f;
                gm.rgb = rgb;
                gm.life = 0.0f;
                gm.maxLife = 5.5f + RNG.nextFloat() * 3.0f;
                MOTES.add(gm);
            }
        } else if (escapeActive) {
            evaluateSpeedProfile(speedBps, SCRATCH_PROFILE);
            int[] priRgb = new int[]{SCRATCH_PROFILE.r, SCRATCH_PROFILE.g, SCRATCH_PROFILE.b};
            int[] secRgb = new int[]{SCRATCH_PROFILE.secR, SCRATCH_PROFILE.secG, SCRATCH_PROFILE.secB};
            Vec3 tailOrigin = player.position().add(0.0, 0.92, 0.0).subtract(fwd.scale(0.65));
            int moteBurst = speedBps >= 650.0f ? 5 : (speedBps >= 320.0f ? 4 : 3);
            for (int i = 0; i < moteBurst && MOTES.size() < MAX_MOTES; i++) {
                double ang = RNG.nextDouble() * Math.PI * 2.0;
                double rad = 0.15 + RNG.nextDouble() * (0.48 + SCRATCH_PROFILE.wingSpan * 0.35);
                Vec3 offset = right.scale(Math.cos(ang) * rad).add(up.scale(Math.sin(ang) * rad));
                GlowMote gm = new GlowMote();
                gm.pos = tailOrigin.add(offset).subtract(fwd.scale(RNG.nextDouble() * (1.9 + SCRATCH_PROFILE.wingSpan * 0.8)));
                gm.vel = offset.scale(0.035).subtract(fwd.scale(0.14 + RNG.nextDouble() * 0.16));
                gm.size = (0.070f + RNG.nextFloat() * 0.095f) * Mth.clamp(SCRATCH_PROFILE.intensity, 0.8f, 1.35f);
                gm.rgb = (i % 2 == 0) ? priRgb : secRgb;
                gm.life = 0.0f;
                gm.maxLife = 12.0f + RNG.nextFloat() * 8.0f;
                MOTES.add(gm);
            }
        }

        if (speedBps < 60.0f) {
            return;
        }

        Vec3 eye = player.getEyePosition();
        int spawnCount = speedBps >= 700.0f ? 15 : (speedBps >= 280.0f ? 11 : (speedBps >= 110.0f ? 7 : 3));
        for (int i = 0; i < spawnCount && WIND_STREAKS.size() < MAX_WIND_STREAKS; i++) {
            double ang = RNG.nextDouble() * Math.PI * 2.0;
            double radius = 4.2 + RNG.nextDouble() * 11.5;
            double ahead = 14.0 + RNG.nextDouble() * 44.0;
            Vec3 radial = right.scale(Math.cos(ang) * radius).add(up.scale(Math.sin(ang) * radius));

            WindStreak ws = new WindStreak();
            ws.pos = eye.add(fwd.scale(ahead)).add(radial);
            ws.dir = fwd;
            ws.length = Mth.clamp(speedBps * 0.045f, 2.0f, 16.0f);
            ws.speedPerTick = Mth.clamp(speedBps * 0.078f, 2.0f, 22.0f);
            ws.life = 0.0f;
            ws.maxLife = 4.5f + RNG.nextFloat() * 4.5f;
            WIND_STREAKS.add(ws);
        }
    }

    @SubscribeEvent
    static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        long nowMs = System.currentTimeMillis();
        float timeSec = (nowMs & 0xFFFFFL) * 0.001f;
        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();

        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        ps.translate(-camPos.x, -camPos.y, -camPos.z);
        Matrix4f mat = ps.last().pose();

        // Reuse frame scratch lists to keep per-frame heap allocation near zero
        ACTIVE_ESCAPE_SCRATCH.clear();
        ACTIVE_CHARGE_SCRATCH.clear();

        for (Player player : mc.level.players()) {
            int pid = player.getId();
            double rx = player.getX();
            double ry = player.getY();
            double rz = player.getZ();
            // Manual partialTick interpolation avoids allocating intermediate Vec3 instances on hot render path
            double px = Mth.lerp(pt, player.xo, rx);
            double py = Mth.lerp(pt, player.yo, ry) + 0.85;
            double pz = Mth.lerp(pt, player.zo, rz);

            // Compute actual displacement speed (so connected multiplayer players also produce sky contrails!)
            LastPosSample prevPos = LAST_PLAYER_POS.get(pid);
            double dispDx = 0.0, dispDy = 0.0, dispDz = 0.0;
            double dispBps = 0.0;
            if (prevPos != null) {
                long dtMs = Math.max(1L, nowMs - prevPos.timeMs());
                double dx = px - prevPos.x();
                double dy = py - prevPos.y();
                double dz = pz - prevPos.z();
                double lenSq = dx * dx + dy * dy + dz * dz;
                if (dtMs <= 450L && lenSq > 1e-6 && lenSq < 400.0) {
                    dispDx = dx;
                    dispDy = dy;
                    dispDz = dz;
                    dispBps = Math.sqrt(lenSq) / (dtMs * 0.001);
                }
            }
            if (prevPos == null || Math.abs(px - prevPos.x()) + Math.abs(py - prevPos.y()) + Math.abs(pz - prevPos.z()) > 1e-4) {
                LAST_PLAYER_POS.put(pid, new LastPosSample(px, py, pz, nowMs));
            }

            Vec3 velVec = player.getDeltaMovement();
            double velLenSq = velVec.lengthSqr();
            double velBps = Math.sqrt(velLenSq) * 20.0;
            double effectiveBps = Math.max(velBps, dispBps);
            float prevVisBps = SMOOTH_VISUAL_BPS.getOrDefault(pid, (float) effectiveBps);
            SMOOTH_VISUAL_BPS.put(pid, Mth.lerp(0.24f, prevVisBps, (float) effectiveBps));

            double mvX, mvY, mvZ;
            if (velLenSq > 1e-5) {
                mvX = velVec.x; mvY = velVec.y; mvZ = velVec.z;
            } else if (dispBps > 0.01) {
                mvX = dispDx; mvY = dispDy; mvZ = dispDz;
            } else {
                Vec3 look = player.getLookAngle();
                mvX = look.x; mvY = look.y; mvZ = look.z;
            }
            double mvLenSq = mvX * mvX + mvY * mvY + mvZ * mvZ;

            boolean charging = player.getAbilities().flying && FlightVisualRenderer.isEscapeChargingClient(player);
            boolean escape = !charging && player.getAbilities().flying && FlightVisualRenderer.isEscapeLightClient(player);

            // A) High-altitude persistent Escape-Light contrails (Y >= 280 & Escape-Light active, break cleanly on gaps)
            Deque<ContrailSample> contrail = CONTRAILS.computeIfAbsent(pid, id -> new ArrayDeque<>());
            while (!contrail.isEmpty() && nowMs - contrail.peekLast().timeMs() > CONTRAIL_LIFE_MS) {
                contrail.removeLast();
            }
            boolean flyingHighFast = escape
                    && ry >= CONTRAIL_ALTITUDE_MIN
                    && effectiveBps >= CONTRAIL_MIN_SPEED_BPS
                    && mvLenSq > 1e-6;
            if (flyingHighFast) {
                double invMv = 1.0 / Math.sqrt(mvLenSq);
                double fx = mvX * invMv, fy = mvY * invMv, fz = mvZ * invMv;
                // right = normalize(fwd x upRef), where upRef is (1,0,0) if |fy| > 0.9 else (0,1,0)
                double rxAxis, ryAxis, rzAxis;
                if (Math.abs(fy) > 0.9) {
                    rxAxis = 0.0; ryAxis = fz; rzAxis = -fy;
                } else {
                    rxAxis = -fz; ryAxis = 0.0; rzAxis = fx;
                }
                double rLenSq = rxAxis * rxAxis + ryAxis * ryAxis + rzAxis * rzAxis;
                if (rLenSq > 1e-8) {
                    double invR = 1.0 / Math.sqrt(rLenSq);
                    rxAxis *= invR; ryAxis *= invR; rzAxis *= invR;
                } else {
                    rxAxis = 1.0; ryAxis = 0.0; rzAxis = 0.0;
                }
                double cx = px - fx * 0.35;
                double cy = py - fy * 0.35;
                double cz = pz - fz * 0.35;
                boolean needBreak = CONTRAIL_NEEDS_BREAK.remove(pid);
                ContrailSample head = contrail.peekFirst();
                double headDistSq = head == null ? 999.0
                        : ((head.cx() - cx) * (head.cx() - cx) + (head.cy() - cy) * (head.cy() - cy) + (head.cz() - cz) * (head.cz() - cz));
                if (head != null && headDistSq > 484.0) {
                    needBreak = true;
                }
                if (needBreak || head == null || headDistSq >= 9.0) {
                    double wx = rxAxis * 0.50;
                    double wy = ryAxis * 0.50;
                    double wz = rzAxis * 0.50;
                    contrail.addFirst(new ContrailSample(
                            cx, cy, cz,
                            cx - wx, cy - wy, cz - wz,
                            cx + wx, cy + wy, cz + wz,
                            rxAxis, ryAxis, rzAxis,
                            nowMs, needBreak
                    ));
                    while (contrail.size() > MAX_CONTRAIL_POINTS) {
                        contrail.removeLast();
                    }
                }
            } else {
                CONTRAIL_NEEDS_BREAK.add(pid);
            }

            // B) Escape-Light & Charge state sampling
            if (charging) {
                CHARGE_START_MS.putIfAbsent(pid, nowMs);
                ACTIVE_CHARGE_SCRATCH.add(player);
            } else {
                CHARGE_START_MS.remove(pid);
            }

            Deque<TrailSample> trail = TRAILS.computeIfAbsent(pid, id -> new ArrayDeque<>());
            while (!trail.isEmpty() && nowMs - trail.peekLast().timeMs() > TRAIL_LIFE_MS) {
                trail.removeLast();
            }
            if (escape) {
                ESCAPE_START_MS.putIfAbsent(pid, nowMs);
                ACTIVE_ESCAPE_SCRATCH.add(player);
                boolean tBreak = TRAIL_NEEDS_BREAK.remove(pid);
                TrailSample head = trail.peekFirst();
                double headDistSq = head == null ? 999.0
                        : ((head.x() - px) * (head.x() - px) + (head.y() - py) * (head.y() - py) + (head.z() - pz) * (head.z() - pz));
                if (head != null && headDistSq > 576.0) {
                    tBreak = true;
                }
                if (tBreak || head == null || headDistSq >= 0.14) {
                    trail.addFirst(new TrailSample(px, py, pz, nowMs, tBreak));
                    while (trail.size() > MAX_TRAIL_POINTS) {
                        trail.removeLast();
                    }
                }
            } else {
                ESCAPE_START_MS.remove(pid);
                TRAIL_NEEDS_BREAK.add(pid);
            }
        }

        // OpenGL State Setup for Procedural Dual-Pass Geometry
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        // =========================================================================
        // PASS 1: Translucent Long-Range Sky Contrails (SRC_ALPHA, ONE_MINUS_SRC_ALPHA)
        // Zero textures -> never hits BSL Sampler2 issues & shows crisp milky white across clouds/sky!
        // =========================================================================
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA
        );
        BufferBuilder contrailBb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Deque<ContrailSample> contrail : CONTRAILS.values()) {
            if (contrail.size() >= 2) {
                drawHighAltitudeContrails(contrailBb, mat, contrail, camPos, nowMs);
            }
        }
        MeshData contrailMesh = contrailBb.build();
        if (contrailMesh != null) {
            BufferUploader.drawWithShader(contrailMesh);
        }

        // =========================================================================
        // PASS 2: Feathered Procedural Additive Geometry Glow (SRC_ALPHA, ONE)
        // Vertex alpha scales RGB cleanly in BOTH Vanilla and Iris shaders — ZERO opaque square artifacts!
        // =========================================================================
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        BufferBuilder glowBb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        // 2a) Visible Gliding Daoist Escape-Light Aura Envelope + Quadratic Bezier Trails + Layered Noise Filaments
        for (Player player : mc.level.players()) {
            boolean escape = ACTIVE_ESCAPE_SCRATCH.contains(player);
            boolean hideSelfCore = (player == mc.player && mc.options.getCameraType().isFirstPerson());
            float visBps = SMOOTH_VISUAL_BPS.getOrDefault(player.getId(), (float) (player.getDeltaMovement().length() * 20.0));
            evaluateSpeedProfile(visBps, SCRATCH_PROFILE);

            if (escape && !hideSelfCore) {
                drawTranslucentEscapeEnvelope(glowBb, mat, player, pt, camPos, nowMs, timeSec, SCRATCH_PROFILE);
            }

            Deque<TrailSample> trail = TRAILS.get(player.getId());
            if (trail != null && trail.size() >= 2) {
                drawQuadraticBezierTrail(glowBb, mat, trail, escape ? player : null, pt, camPos, nowMs, timeSec, SCRATCH_PROFILE);
            } else if (player.getAbilities().flying && !escape && FlightVisualRenderer.isFreeAirFlying(player)) {
                Vec3 vel = player.getDeltaMovement();
                float bps = (float) (vel.length() * 20.0);
                if (bps >= 52.0f && vel.lengthSqr() > 1e-6) {
                    drawWingtipVaporRibbons(glowBb, mat, player, pt, vel, bps, camPos);
                }
            }
        }

        // 2b) Charge Implosion Slender Halo & Inward Filaments (soft alpha prevents BSL white-bloom washout!)
        for (Player cp : ACTIVE_CHARGE_SCRATCH) {
            float prog = Mth.clamp((nowMs - CHARGE_START_MS.getOrDefault(cp.getId(), nowMs)) / (float) ESCAPE_CHARGE_DURATION_MS, 0.0f, 1.0f);
            Vec3 fwd = cp.getLookAngle().lengthSqr() > 1e-6 ? cp.getLookAngle().normalize() : new Vec3(0, 0, 1);
            Vec3 center = cp.getPosition(pt).add(0.0, 0.90, 0.0).add(fwd.scale(0.65));
            float contractRadius = Mth.lerp(prog * prog, 2.25f, 0.42f);
            int chargeAlpha = Math.round(Mth.lerp(prog, 38.0f, 82.0f));
            int[] rgb = resolvePlayerDaoColor(cp);
            drawRadialAnnulusRing(glowBb, mat, center, fwd, contractRadius, 0.085f, rgb, chargeAlpha);
            // 6 delicate converging wisps toward body core
            Vec3 upRefC = Math.abs(fwd.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 rightC = fwd.cross(upRefC).normalize();
            Vec3 upC = rightC.cross(fwd).normalize();
            for (int w = 0; w < 6; w++) {
                double ang = (w / 6.0) * Math.PI * 2.0 + timeSec * 4.2;
                Vec3 dirW = rightC.scale(Math.cos(ang)).add(upC.scale(Math.sin(ang)));
                Vec3 wOut = center.add(dirW.scale(contractRadius * 1.15f));
                Vec3 wIn = center.add(dirW.scale(Math.max(0.18f, contractRadius * 0.48f)));
                Vec3 sideW = fwd.cross(dirW);
                emitFeatheredSegment(glowBb, mat, wIn, wOut, sideW, 0.025f, 0.008f,
                        rgb[0], rgb[1], rgb[2], chargeAlpha, rgb[0], rgb[1], rgb[2], 0);
            }
        }

        Iterator<ShockRing> rit = SHOCK_RINGS.iterator();
        while (rit.hasNext()) {
            ShockRing ring = rit.next();
            long elapsed = nowMs - ring.startMs;
            if (elapsed >= ring.durationMs) {
                rit.remove();
                continue;
            }
            float progress = elapsed / (float) ring.durationMs;
            float radius = Mth.lerp((float) Math.pow(progress, 0.56), 0.7f, ring.maxRadius);
            int ringAlpha = Math.round((1.0f - progress) * (1.0f - progress) * 205.0f);
            if (ringAlpha > 3) {
                drawRadialAnnulusRing(glowBb, mat, ring.origin, ring.forward, radius, 0.34f + progress * 0.25f, ring.rgb, ringAlpha);
            }
            int coneAlpha = Math.round((1.0f - progress) * (1.0f - progress) * 135.0f);
            if (coneAlpha > 3) {
                drawMachVaporCone(glowBb, mat, ring.origin, ring.forward, radius * 0.92f, ring.rgb, coneAlpha);
            }
        }

        // 2c) Feathered Peripheral 3D Speed Streaks & Convergence / Trail Motes (zero-alloc primitive math)
        for (WindStreak ws : WIND_STREAKS) {
            float fade = 1.0f - (ws.life / ws.maxLife);
            int alpha = Math.round(fade * 68.0f);
            if (alpha <= 3) {
                continue;
            }
            double x0 = ws.pos.x, y0 = ws.pos.y, z0 = ws.pos.z;
            double x1 = x0 - ws.dir.x * ws.length;
            double y1 = y0 - ws.dir.y * ws.length;
            double z1 = z0 - ws.dir.z * ws.length;
            double tx = camPos.x - x0, ty = camPos.y - y0, tz = camPos.z - z0;
            double sx = ws.dir.y * tz - ws.dir.z * ty;
            double sy = ws.dir.z * tx - ws.dir.x * tz;
            double sz = ws.dir.x * ty - ws.dir.y * tx;
            double sLenSq = sx * sx + sy * sy + sz * sz;
            if (sLenSq < 1e-6) {
                continue;
            }
            double invS = 1.0 / Math.sqrt(sLenSq);
            emitFeatheredSegmentRaw(glowBb, mat, x0, y0, z0, x1, y1, z1, sx * invS, sy * invS, sz * invS,
                    0.032f, 0.005f, 215, 242, 255, alpha, 150, 224, 255, 0);
        }

        for (GlowMote gm : MOTES) {
            float fade = 1.0f - (gm.life / gm.maxLife);
            int a = Math.round(fade * fade * 175.0f);
            if (a <= 3) {
                continue;
            }
            float sz = gm.size * (0.4f + 0.6f * fade);
            drawSoftRadialDisc(glowBb, mat, gm.pos, camPos, sz * 1.45f, gm.rgb[0], gm.rgb[1], gm.rgb[2], Math.round(a * 0.72f));
            drawSoftRadialDisc(glowBb, mat, gm.pos, camPos, sz * 0.60f, 255, 255, 255, a);
        }

        MeshData glowMesh = glowBb.build();
        if (glowMesh != null) {
            BufferUploader.drawWithShader(glowMesh);
        }

        // Restore GL state cleanly
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        ps.popPose();
    }

    /**
     * Wraps the visible horizontal-gliding cultivator in a sleek, speed-reactive Sword-Light aura,
     * swept wing-pinions (Tier 2+) & forward hyper-Mach bow cone (Tier 3+) while keeping player clear.
     */
    private static void drawTranslucentEscapeEnvelope(BufferBuilder bb, Matrix4f mat, Player player, float pt,
                                                      Vec3 camPos, long nowMs, float timeSec, SpeedProfile profile) {
        Vec3 center = player.getPosition(pt).add(0.0, 0.85, 0.0);
        if (center.distanceTo(camPos) < 1.35) {
            return;
        }
        long ageMs = nowMs - ESCAPE_START_MS.getOrDefault(player.getId(), nowMs);
        float burst = ageMs < 450L ? Mth.lerp(ageMs / 450.0f, 1.35f, 1.0f) : 1.0f;

        Vec3 vel = player.getDeltaMovement();
        Vec3 fwd = vel.lengthSqr() > 1e-4 ? vel.normalize() : player.getLookAngle().normalize();
        Vec3 upRef = Math.abs(fwd.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = fwd.cross(upRef).normalize();
        Vec3 up = right.cross(fwd).normalize();

        int haloAlpha = Math.round(74.0f * profile.intensity);
        int coreAlpha = Math.round(54.0f * profile.intensity);
        drawSoftRadialDisc(bb, mat, center, camPos, 1.35f * burst * profile.widthScale, profile.r, profile.g, profile.b, haloAlpha);
        drawSoftRadialDisc(bb, mat, center, camPos, 0.65f * burst * profile.widthScale, profile.coreR, profile.coreG, profile.coreB, coreAlpha);

        // Sweeping crescent bow-wave aura enveloping shoulders without covering silhouette
        Vec3 nose = center.add(fwd.scale((1.05 + profile.wingSpan * 0.22) * burst));
        Vec3 skirt = center.subtract(fwd.scale((1.35 + profile.wingSpan * 0.45) * burst));
        int bowAlpha = Math.round(58.0f * profile.intensity);
        int slices = 20;
        for (int i = 0; i < slices; i++) {
            double a0 = (i / (double) slices) * Math.PI * 2.0;
            double a1 = ((i + 1) / (double) slices) * Math.PI * 2.0;
            float n0 = 0.88f + 0.16f * layeredNoise(i * 0.45f, 1, timeSec * 1.4f);
            float n1 = 0.88f + 0.16f * layeredNoise((i + 1) * 0.45f, 1, timeSec * 1.4f);
            Vec3 d0 = right.scale(Math.cos(a0)).add(up.scale(Math.sin(a0)));
            Vec3 d1 = right.scale(Math.cos(a1)).add(up.scale(Math.sin(a1)));

            Vec3 pNose0 = nose.add(d0.scale(0.08));
            Vec3 pNose1 = nose.add(d1.scale(0.08));
            Vec3 pMid0 = center.add(d0.scale(0.76 * burst * n0 * profile.widthScale));
            Vec3 pMid1 = center.add(d1.scale(0.76 * burst * n1 * profile.widthScale));
            Vec3 pSkirt0 = skirt.add(d0.scale(0.95 * burst * n0 * profile.widthScale));
            Vec3 pSkirt1 = skirt.add(d1.scale(0.95 * burst * n1 * profile.widthScale));

            emitQuad(bb, mat, pNose0, pNose1, pMid1, pMid0,
                    profile.coreR, profile.coreG, profile.coreB, 0, profile.r, profile.g, profile.b, bowAlpha);
            emitQuad(bb, mat, pMid0, pMid1, pSkirt1, pSkirt0,
                    profile.r, profile.g, profile.b, bowAlpha, profile.secR, profile.secG, profile.secB, 0);
        }

        // Speed-Tier Swept Sword-Light Wing Pinions (Tier 2+)
        if (profile.wingSpan > 0.08f) {
            float wingOut = 0.56f + profile.wingSpan * 1.25f;
            float wingBack = 1.55f + profile.wingSpan * 2.35f;
            int wingAlpha = Math.round(88.0f * Mth.clamp(profile.wingSpan, 0.25f, 1.3f));
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 root0 = center.add(fwd.scale(0.28)).add(right.scale(0.32 * sign)).add(up.scale(0.10));
                Vec3 root1 = center.subtract(fwd.scale(0.85)).add(right.scale(0.26 * sign)).add(up.scale(0.06));
                Vec3 tipOuter = center.subtract(fwd.scale(wingBack)).add(right.scale(wingOut * sign)).add(up.scale(0.38 * profile.wingSpan));
                Vec3 tipInner = tipOuter.subtract(fwd.scale(0.75 * profile.wingSpan)).subtract(right.scale(0.30 * sign));

                emitQuad(bb, mat, root0, tipOuter, tipInner, root1,
                        profile.coreR, profile.coreG, profile.coreB, wingAlpha,
                        profile.secR, profile.secG, profile.secB, 0);
                // Mirrored secondary lower fin for depth when banking
                Vec3 tipLow = tipOuter.subtract(up.scale(0.55 * profile.wingSpan));
                emitQuad(bb, mat, root0, tipLow, tipInner, root1,
                        profile.r, profile.g, profile.b, Math.round(wingAlpha * 0.65f),
                        profile.secR, profile.secG, profile.secB, 0);
            }
        }

        // Sustained Supersonic Forward Bow Dome (Tier 3+: 350+ b/s)
        if (profile.domeAlpha > 0.05f) {
            float pulse = 0.90f + 0.14f * Mth.sin(timeSec * 14.0f);
            float domeRadius = (1.55f + profile.wingSpan * 0.68f) * burst * pulse;
            int dAlpha = Math.round(54.0f * profile.domeAlpha);
            int[] domeRgb = new int[]{profile.secR, profile.secG, profile.secB};
            drawMachVaporCone(bb, mat, center.add(fwd.scale(1.18)), fwd, domeRadius, domeRgb, dAlpha);
        }
    }

    /**
     * Evaluates C1 midpoint-anchored quadratic Bezier curve across sampled trail points,
     * rendering Dual-Pass procedural glow ribbons with zero per-frame List/Vec3 allocations.
     */
    private static void drawQuadraticBezierTrail(BufferBuilder bb, Matrix4f mat, Deque<TrailSample> rawSamples,
                                                 Player livePlayer, float pt, Vec3 camPos, long nowMs, float timeSec, SpeedProfile profile) {
        CHAIN_SCRATCH.clear();
        if (livePlayer != null) {
            double lx = Mth.lerp(pt, livePlayer.xo, livePlayer.getX());
            double ly = Mth.lerp(pt, livePlayer.yo, livePlayer.getY()) + 0.85;
            double lz = Mth.lerp(pt, livePlayer.zo, livePlayer.getZ());
            CHAIN_SCRATCH.add(new TrailSample(lx, ly, lz, nowMs, false));
        }
        for (TrailSample ts : rawSamples) {
            CHAIN_SCRATCH.add(ts);
            if (ts.breakBefore()) {
                renderBezierChain(bb, mat, CHAIN_SCRATCH, camPos, nowMs, timeSec, profile);
                CHAIN_SCRATCH.clear();
            }
        }
        if (CHAIN_SCRATCH.size() >= 2) {
            renderBezierChain(bb, mat, CHAIN_SCRATCH, camPos, nowMs, timeSec, profile);
        }
        CHAIN_SCRATCH.clear();
    }

    private static void renderBezierChain(BufferBuilder bb, Matrix4f mat, List<TrailSample> raw,
                                          Vec3 camPos, long nowMs, float timeSec, SpeedProfile profile) {
        int rn = raw.size();
        if (rn < 2) {
            return;
        }
        int n = 0;

        if (rn == 2) {
            TrailSample s0 = raw.get(0);
            TrailSample s1 = raw.get(1);
            SPLINE_X[0] = s0.x(); SPLINE_Y[0] = s0.y(); SPLINE_Z[0] = s0.z();
            SPLINE_FADE[0] = Mth.clamp(1.0f - (nowMs - s0.timeMs()) / (float) TRAIL_LIFE_MS, 0.0f, 1.0f);
            SPLINE_X[1] = s1.x(); SPLINE_Y[1] = s1.y(); SPLINE_Z[1] = s1.z();
            SPLINE_FADE[1] = Mth.clamp(1.0f - (nowMs - s1.timeMs()) / (float) TRAIL_LIFE_MS, 0.0f, 1.0f);
            n = 2;
        } else {
            int sub = 4;
            for (int i = 0; i < rn - 1; i++) {
                TrailSample cur = raw.get(i);
                TrailSample nxt = raw.get(i + 1);
                double pAx, pAy, pAz;
                if (i == 0) {
                    pAx = cur.x(); pAy = cur.y(); pAz = cur.z();
                } else {
                    TrailSample prv = raw.get(i - 1);
                    pAx = (prv.x() + cur.x()) * 0.5;
                    pAy = (prv.y() + cur.y()) * 0.5;
                    pAz = (prv.z() + cur.z()) * 0.5;
                }
                double cx = cur.x(), cy = cur.y(), cz = cur.z();
                double pBx, pBy, pBz;
                if (i == rn - 2) {
                    pBx = nxt.x(); pBy = nxt.y(); pBz = nxt.z();
                } else {
                    pBx = (cur.x() + nxt.x()) * 0.5;
                    pBy = (cur.y() + nxt.y()) * 0.5;
                    pBz = (cur.z() + nxt.z()) * 0.5;
                }
                float fA = Mth.clamp(1.0f - (nowMs - cur.timeMs()) / (float) TRAIL_LIFE_MS, 0.0f, 1.0f);
                float fB = Mth.clamp(1.0f - (nowMs - nxt.timeMs()) / (float) TRAIL_LIFE_MS, 0.0f, 1.0f);

                int steps = (i == rn - 2) ? sub + 1 : sub;
                for (int s = 0; s < steps && n < MAX_SPLINE_VERTICES; s++) {
                    float t = s / (float) sub;
                    float u = 1.0f - t;
                    double w0 = u * u, w1 = 2.0 * u * t, w2 = t * t;
                    SPLINE_X[n] = w0 * pAx + w1 * cx + w2 * pBx;
                    SPLINE_Y[n] = w0 * pAy + w1 * cy + w2 * pBy;
                    SPLINE_Z[n] = w0 * pAz + w1 * cz + w2 * pBz;
                    SPLINE_FADE[n] = Mth.lerp(t, fA, fB);
                    n++;
                }
            }
        }

        double camX = camPos.x, camY = camPos.y, camZ = camPos.z;
        int rPri = profile.r, gPri = profile.g, bPri = profile.b;
        int rSec = profile.secR, gSec = profile.secG, bSec = profile.secB;
        int rCore = profile.coreR, gCore = profile.coreG, bCore = profile.coreB;
        float invMax = 1.0f / Math.max(1, n - 1);
        float wScale = profile.widthScale;
        float iScale = profile.intensity;
        int helixCount = profile.helixCount;

        for (int i = 0; i < n - 1; i++) {
            double x0 = SPLINE_X[i], y0 = SPLINE_Y[i], z0 = SPLINE_Z[i];
            double x1 = SPLINE_X[i + 1], y1 = SPLINE_Y[i + 1], z1 = SPLINE_Z[i + 1];
            float t0 = i * invMax;
            float t1 = (i + 1) * invMax;

            double dc0x = camX - x0, dc0y = camY - y0, dc0z = camZ - z0;
            double dc1x = camX - x1, dc1y = camY - y1, dc1z = camZ - z1;
            float camFade0 = Mth.clamp((float) ((Math.sqrt(dc0x * dc0x + dc0y * dc0y + dc0z * dc0z) - 1.15) / 1.75), 0.0f, 1.0f);
            float camFade1 = Mth.clamp((float) ((Math.sqrt(dc1x * dc1x + dc1y * dc1y + dc1z * dc1z) - 1.15) / 1.75), 0.0f, 1.0f);
            float age0 = SPLINE_FADE[i] * camFade0;
            float age1 = SPLINE_FADE[i + 1] * camFade1;
            if (age0 <= 0.01f && age1 <= 0.01f) {
                continue;
            }

            double dx = x0 - x1, dy = y0 - y1, dz = z0 - z1;
            double dLenSq = dx * dx + dy * dy + dz * dz;
            if (dLenSq < 1e-6) {
                continue;
            }
            double invD = 1.0 / Math.sqrt(dLenSq);
            dx *= invD; dy *= invD; dz *= invD;

            // sideCam = normalize(dir x (camPos - s0))
            double scx = dy * dc0z - dz * dc0y;
            double scy = dz * dc0x - dx * dc0z;
            double scz = dx * dc0y - dy * dc0x;
            double scLenSq = scx * scx + scy * scy + scz * scz;
            if (scLenSq < 1e-6) {
                scx = 1.0; scy = 0.0; scz = 0.0;
            } else {
                double invSc = 1.0 / Math.sqrt(scLenSq);
                scx *= invSc; scy *= invSc; scz *= invSc;
            }
            // sidePerp = normalize(sideCam x dir)
            double spx = scy * dz - scz * dy;
            double spy = scz * dx - scx * dz;
            double spz = scx * dy - scy * dx;
            double spLenSq = spx * spx + spy * spy + spz * spz;
            if (spLenSq > 1e-8) {
                double invSp = 1.0 / Math.sqrt(spLenSq);
                spx *= invSp; spy *= invSp; spz *= invSp;
            }

            float n0 = 1.0f + 0.20f * layeredNoise(t0 * 14.0f, 0, timeSec);
            float n1 = 1.0f + 0.20f * layeredNoise(t1 * 14.0f, 0, timeSec);
            float env0 = (1.0f - t0) * (0.35f + 0.65f * (1.0f - t0));
            float env1 = (1.0f - t1) * (0.35f + 0.65f * (1.0f - t1));

            float wAura0 = Math.max(0.03f, env0 * 0.68f * n0 * wScale);
            float wAura1 = Math.max(0.02f, env1 * 0.68f * n1 * wScale);
            float wCore0 = Math.max(0.014f, env0 * 0.19f * Mth.clamp(wScale, 0.8f, 1.25f));
            float wCore1 = Math.max(0.008f, env1 * 0.19f * Mth.clamp(wScale, 0.8f, 1.25f));

            int aAura0 = Math.min(240, Math.round((1.0f - t0 * 0.85f) * age0 * (104.0f + 22.0f * n0) * iScale));
            int aAura1 = Math.min(240, Math.round((1.0f - t1 * 0.85f) * age1 * (104.0f + 22.0f * n1) * iScale));
            int aCore0 = Math.min(250, Math.round((1.0f - t0 * 0.90f) * age0 * 190.0f * iScale));
            int aCore1 = Math.min(250, Math.round((1.0f - t1 * 0.90f) * age1 * 190.0f * iScale));

            emitFeatheredSegmentRaw(bb, mat, x0, y0, z0, x1, y1, z1, scx, scy, scz,
                    wAura0, wAura1, rPri, gPri, bPri, aAura0, rSec, gSec, bSec, aAura1);
            emitFeatheredSegmentRaw(bb, mat, x0, y0, z0, x1, y1, z1, spx, spy, spz,
                    wAura0 * 0.72f, wAura1 * 0.72f,
                    rSec, gSec, bSec, Math.round(aAura0 * 0.68f), rPri, gPri, bPri, Math.round(aAura1 * 0.68f));
            emitFeatheredSegmentRaw(bb, mat, x0, y0, z0, x1, y1, z1, scx, scy, scz,
                    wCore0, wCore1, rCore, gCore, bCore, aCore0, rCore, gCore, bCore, aCore1);

            // Speed-tiered helical sword-qi filaments (2..6 strands scaling seamlessly with velocity)
            float rHelix0 = Mth.sin(Math.min(1.0f, t0 * 1.15f) * (Mth.PI * 0.85f)) * 0.56f * wScale;
            float rHelix1 = Mth.sin(Math.min(1.0f, t1 * 1.15f) * (Mth.PI * 0.85f)) * 0.56f * wScale;
            float fw0 = Math.max(0.012f, (1.0f - t0) * 0.062f * Mth.clamp(wScale, 0.85f, 1.25f));
            float fw1 = Math.max(0.008f, (1.0f - t1) * 0.062f * Mth.clamp(wScale, 0.85f, 1.25f));
            int fa0 = Math.min(230, Math.round((1.0f - t0) * age0 * 150.0f * iScale));
            int fa1 = Math.min(230, Math.round((1.0f - t1) * age1 * 150.0f * iScale));

            float angStep = Mth.TWO_PI / Math.max(1, helixCount);
            float spinRate = 1.8f + (wScale - 0.7f) * 1.6f;
            for (int f = 0; f < helixCount; f++) {
                float angBase = f * angStep + timeSec * spinRate;
                float ang0 = angBase + t0 * (6.8f + helixCount * 0.6f) + 0.45f * layeredNoise(t0 * 8.0f, f + 2, timeSec);
                float ang1 = angBase + t1 * (6.8f + helixCount * 0.6f) + 0.45f * layeredNoise(t1 * 8.0f, f + 2, timeSec);
                float c0 = Mth.cos(ang0) * rHelix0, s0h = Mth.sin(ang0) * rHelix0;
                float c1 = Mth.cos(ang1) * rHelix1, s1h = Mth.sin(ang1) * rHelix1;
                double fx0 = x0 + scx * c0 + spx * s0h;
                double fy0 = y0 + scy * c0 + spy * s0h;
                double fz0 = z0 + scz * c0 + spz * s0h;
                double fx1 = x1 + scx * c1 + spx * s1h;
                double fy1 = y1 + scy * c1 + spy * s1h;
                double fz1 = z1 + scz * c1 + spz * s1h;
                int rF = (f % 3 == 0) ? rCore : ((f % 3 == 1) ? rPri : rSec);
                int gF = (f % 3 == 0) ? gCore : ((f % 3 == 1) ? gPri : gSec);
                int bF = (f % 3 == 0) ? bCore : ((f % 3 == 1) ? bPri : bSec);
                emitFeatheredSegmentRaw(bb, mat, fx0, fy0, fz0, fx1, fy1, fz1, scx, scy, scz,
                        fw0, fw1, rF, gF, bF, fa0, rF, gF, bF, fa1);
            }
        }
    }

    /**
     * Renders long-lived, long-range milky-white dual Escape-Light sky contrails (Y >= 280),
     * iterating the deque in-place with zero heap allocations.
     */
    private static void drawHighAltitudeContrails(BufferBuilder bb, Matrix4f mat,
                                                  Deque<ContrailSample> samples, Vec3 camPos, long nowMs) {
        Iterator<ContrailSample> it = samples.iterator();
        if (!it.hasNext()) {
            return;
        }
        double camX = camPos.x, camY = camPos.y, camZ = camPos.z;
        ContrailSample a = it.next();
        while (it.hasNext()) {
            ContrailSample b = it.next();
            if (a.breakBefore()) {
                a = b;
                continue;
            }
            float age0 = Mth.clamp((nowMs - a.timeMs()) / (float) CONTRAIL_LIFE_MS, 0.0f, 1.0f);
            float age1 = Mth.clamp((nowMs - b.timeMs()) / (float) CONTRAIL_LIFE_MS, 0.0f, 1.0f);
            if (age0 >= 0.99f && age1 >= 0.99f) {
                a = b;
                continue;
            }

            float rawLife0 = age0 < 0.015f ? age0 / 0.015f : Math.max(0.0f, 1.0f - (age0 - 0.015f) / 0.985f);
            float rawLife1 = age1 < 0.015f ? age1 / 0.015f : Math.max(0.0f, 1.0f - (age1 - 0.015f) / 0.985f);
            float lifeAlpha0 = Mth.clamp(Mth.lerp(0.70f, rawLife0, Mth.sqrt(Math.max(0.0f, rawLife0))), 0.0f, 1.0f);
            float lifeAlpha1 = Mth.clamp(Mth.lerp(0.70f, rawLife1, Mth.sqrt(Math.max(0.0f, rawLife1))), 0.0f, 1.0f);

            emitContrailRibbon(bb, mat, a.lx(), a.ly(), a.lz(), b.lx(), b.ly(), b.lz(),
                    a.rightX(), a.rightY(), a.rightZ(), camX, camY, camZ, age0, age1, lifeAlpha0, lifeAlpha1);
            emitContrailRibbon(bb, mat, a.rx(), a.ry(), a.rz(), b.rx(), b.ry(), b.rz(),
                    a.rightX(), a.rightY(), a.rightZ(), camX, camY, camZ, age0, age1, lifeAlpha0, lifeAlpha1);
            a = b;
        }
    }

    private static void emitContrailRibbon(BufferBuilder bb, Matrix4f mat,
                                           double x0, double y0, double z0,
                                           double x1, double y1, double z1,
                                           double fallbackRx, double fallbackRy, double fallbackRz,
                                           double camX, double camY, double camZ,
                                           float age0, float age1, float lifeAlpha0, float lifeAlpha1) {
        double sdX = x0 - x1, sdY = y0 - y1, sdZ = z0 - z1;
        double segLenSq = sdX * sdX + sdY * sdY + sdZ * sdZ;
        if (segLenSq < 1e-6 || segLenSq > 484.0) {
            return;
        }
        double d0x = camX - x0, d0y = camY - y0, d0z = camZ - z0;
        double d1x = camX - x1, d1y = camY - y1, d1z = camZ - z1;
        double dist0Sq = d0x * d0x + d0y * d0y + d0z * d0z;
        double dist1Sq = d1x * d1x + d1y * d1y + d1z * d1z;
        float dist0 = (float) Math.sqrt(dist0Sq);
        float dist1 = (float) Math.sqrt(dist1Sq);
        float camFade0 = Mth.clamp((dist0 - 1.7f) / 2.4f, 0.0f, 1.0f);
        float camFade1 = Mth.clamp((dist1 - 1.7f) / 2.4f, 0.0f, 1.0f);
        int alpha0 = Math.round(lifeAlpha0 * camFade0 * 145.0f);
        int alpha1 = Math.round(lifeAlpha1 * camFade1 * 145.0f);
        if (alpha0 <= 2 && alpha1 <= 2) {
            return;
        }

        double invSeg = 1.0 / Math.sqrt(segLenSq);
        double dirX = sdX * invSeg, dirY = sdY * invSeg, dirZ = sdZ * invSeg;
        double scx = dirY * d0z - dirZ * d0y;
        double scy = dirZ * d0x - dirX * d0z;
        double scz = dirX * d0y - dirY * d0x;
        double scLenSq = scx * scx + scy * scy + scz * scz;
        if (scLenSq < 1e-6) {
            scx = fallbackRx; scy = fallbackRy; scz = fallbackRz;
        } else {
            double invSc = 1.0 / Math.sqrt(scLenSq);
            scx *= invSc; scy *= invSc; scz *= invSc;
        }

        float w0 = 0.090f + age0 * 0.46f;
        float w1 = 0.090f + age1 * 0.46f;
        emitFeatheredSegmentRaw(bb, mat, x0, y0, z0, x1, y1, z1, scx, scy, scz,
                w0, w1, 245, 249, 255, alpha0, 242, 247, 255, alpha1);

        // Close-up crossed perpendicular pass for volumetric density (< 48 blocks from camera)
        if (dist0Sq < 2304.0) {
            double spx = scy * dirZ - scz * dirY;
            double spy = scz * dirX - scx * dirZ;
            double spz = scx * dirY - scy * dirX;
            double spLenSq = spx * spx + spy * spy + spz * spz;
            if (spLenSq > 1e-8) {
                double invSp = 1.0 / Math.sqrt(spLenSq);
                emitFeatheredSegmentRaw(bb, mat, x0, y0, z0, x1, y1, z1, spx * invSp, spy * invSp, spz * invSp,
                        w0 * 0.68f, w1 * 0.68f,
                        245, 249, 255, Math.round(alpha0 * 0.72f), 242, 247, 255, Math.round(alpha1 * 0.72f));
            }
        }
    }

    private static void drawWingtipVaporRibbons(BufferBuilder bb, Matrix4f mat, Player player, float pt,
                                                Vec3 vel, float bps, Vec3 camPos) {
        Vec3 fwd = vel.normalize();
        Vec3 upRef = Math.abs(fwd.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = fwd.cross(upRef).normalize();
        Vec3 center = player.getPosition(pt).add(0.0, 0.88, 0.0);
        float len = Mth.clamp(bps * 0.024f, 1.0f, 3.8f);
        int alpha = Mth.clamp(Math.round((bps - 52.0f) * 0.95f), 20, 92);

        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 p0 = center.add(right.scale(0.42 * sign));
            Vec3 p1 = p0.subtract(fwd.scale(len)).add(right.scale(0.14 * sign));
            Vec3 sideVec = fwd.cross(camPos.subtract(p0));
            if (sideVec.lengthSqr() < 1e-6) {
                continue;
            }
            emitFeatheredSegment(bb, mat, p0, p1, sideVec.normalize(), 0.055f, 0.015f,
                    220, 246, 255, alpha, 140, 220, 255, 0);
        }
    }

    /**
     * Draws a seamless 28-segment circular annulus using feathered inner(0) -> ridge(alpha) -> outer(0) vertex alpha.
     */
    private static void drawRadialAnnulusRing(BufferBuilder bb, Matrix4f mat, Vec3 origin, Vec3 fwd,
                                              float radius, float bandHalfWidth, int[] rgb, int alpha) {
        if (alpha <= 2 || radius <= 0.05f) {
            return;
        }
        Vec3 upRef = Math.abs(fwd.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = fwd.cross(upRef).normalize();
        Vec3 up = right.cross(fwd).normalize();

        float rIn = Math.max(0.02f, radius - bandHalfWidth);
        float rOut = radius + bandHalfWidth;
        int r = Math.min(255, rgb[0] + 80);
        int g = Math.min(255, rgb[1] + 80);
        int b = Math.min(255, rgb[2] + 80);

        int segs = 28;
        for (int i = 0; i < segs; i++) {
            double a0 = (i / (double) segs) * Math.PI * 2.0;
            double a1 = ((i + 1) / (double) segs) * Math.PI * 2.0;
            Vec3 d0 = right.scale(Math.cos(a0)).add(up.scale(Math.sin(a0)));
            Vec3 d1 = right.scale(Math.cos(a1)).add(up.scale(Math.sin(a1)));

            Vec3 in0 = origin.add(d0.scale(rIn));
            Vec3 in1 = origin.add(d1.scale(rIn));
            Vec3 mid0 = origin.add(d0.scale(radius));
            Vec3 mid1 = origin.add(d1.scale(radius));
            Vec3 out0 = origin.add(d0.scale(rOut));
            Vec3 out1 = origin.add(d1.scale(rOut));

            emitQuad(bb, mat, in0, in1, mid1, mid0, r, g, b, 0, 255, 255, 255, alpha);
            emitQuad(bb, mat, mid0, mid1, out1, out0, 255, 255, 255, alpha, r, g, b, 0);
        }
    }

    /**
     * Draws a soft radial glow disc out of triangular fan wedges fading to 0 alpha at rim (no quad corner clipping).
     */
    private static void drawSoftRadialDisc(BufferBuilder bb, Matrix4f mat, Vec3 center, Vec3 camPos,
                                           float radius, int r, int g, int b, int centerAlpha) {
        if (centerAlpha <= 2 || radius <= 0.01f) {
            return;
        }
        Vec3 view = camPos.subtract(center);
        if (view.lengthSqr() < 1e-6) {
            return;
        }
        view = view.normalize();
        Vec3 upRef = Math.abs(view.y) > 0.92 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = view.cross(upRef).normalize().scale(radius);
        Vec3 up = right.cross(view).normalize().scale(radius);

        int segs = 16;
        for (int i = 0; i < segs; i++) {
            double a0 = (i / (double) segs) * Math.PI * 2.0;
            double a1 = ((i + 1) / (double) segs) * Math.PI * 2.0;
            Vec3 p0 = center.add(right.scale(Math.cos(a0))).add(up.scale(Math.sin(a0)));
            Vec3 p1 = center.add(right.scale(Math.cos(a1))).add(up.scale(Math.sin(a1)));
            // Degenerate quad acting as triangle fan: center(centerAlpha) -> center(centerAlpha) -> p1(0) -> p0(0)
            emitQuad(bb, mat, center, center, p1, p0, r, g, b, centerAlpha, r, g, b, 0);
        }
    }

    private static void drawMachVaporCone(BufferBuilder bb, Matrix4f mat, Vec3 origin, Vec3 fwd,
                                          float radius, int[] rgb, int alpha) {
        Vec3 upRef = Math.abs(fwd.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = fwd.cross(upRef).normalize();
        Vec3 up = right.cross(fwd).normalize();

        Vec3 noseCenter = origin.add(fwd.scale(radius * 0.52f));
        Vec3 midCenter = origin.add(fwd.scale(radius * 0.12f));
        Vec3 skirtCenter = origin.subtract(fwd.scale(radius * 0.68f));
        float rNose = radius * 0.10f;
        float rMid = radius * 0.56f;
        float rSkirt = radius * 1.04f;
        int segs = 24;

        int r = Math.min(255, rgb[0] + 100);
        int g = Math.min(255, rgb[1] + 100);
        int b = Math.min(255, rgb[2] + 100);

        for (int i = 0; i < segs; i++) {
            double a0 = (i / (double) segs) * Math.PI * 2.0;
            double a1 = ((i + 1) / (double) segs) * Math.PI * 2.0;
            Vec3 d0 = right.scale(Math.cos(a0)).add(up.scale(Math.sin(a0)));
            Vec3 d1 = right.scale(Math.cos(a1)).add(up.scale(Math.sin(a1)));

            Vec3 n0 = noseCenter.add(d0.scale(rNose));
            Vec3 n1 = noseCenter.add(d1.scale(rNose));
            Vec3 m0 = midCenter.add(d0.scale(rMid));
            Vec3 m1 = midCenter.add(d1.scale(rMid));
            Vec3 s0 = skirtCenter.add(d0.scale(rSkirt));
            Vec3 s1 = skirtCenter.add(d1.scale(rSkirt));

            emitQuad(bb, mat, n0, n1, m1, m0, 255, 255, 255, 0, 255, 255, 255, alpha);
            emitQuad(bb, mat, m0, m1, s1, s0, 255, 255, 255, alpha, r, g, b, 0);
        }
    }

    /**
     * Emits a feathered 2-quad strip with alpha=0 along BOTH left & right outer borders and peak alpha along center spine.
     */
    private static void emitFeatheredSegment(BufferBuilder bb, Matrix4f mat,
                                             Vec3 p0, Vec3 p1, Vec3 lateralAxis,
                                             float halfW0, float halfW1,
                                             int r0, int g0, int b0, int a0,
                                             int r1, int g1, int b1, int a1) {
        emitFeatheredSegmentRaw(bb, mat, p0.x, p0.y, p0.z, p1.x, p1.y, p1.z,
                lateralAxis.x, lateralAxis.y, lateralAxis.z,
                halfW0, halfW1, r0, g0, b0, a0, r1, g1, b1, a1);
    }

    private static void emitFeatheredSegmentRaw(BufferBuilder bb, Matrix4f mat,
                                                double x0, double y0, double z0,
                                                double x1, double y1, double z1,
                                                double ax, double ay, double az,
                                                float halfW0, float halfW1,
                                                int r0, int g0, int b0, int a0,
                                                int r1, int g1, int b1, int a1) {
        if (a0 <= 2 && a1 <= 2) {
            return;
        }
        float fx0 = (float) x0, fy0 = (float) y0, fz0 = (float) z0;
        float fx1 = (float) x1, fy1 = (float) y1, fz1 = (float) z1;
        float ox0 = (float) (ax * halfW0), oy0 = (float) (ay * halfW0), oz0 = (float) (az * halfW0);
        float ox1 = (float) (ax * halfW1), oy1 = (float) (ay * halfW1), oz1 = (float) (az * halfW1);

        // Left half: outerLeft(0) -> center(a)
        bb.addVertex(mat, fx0 + ox0, fy0 + oy0, fz0 + oz0).setColor(r0, g0, b0, 0);
        bb.addVertex(mat, fx0, fy0, fz0).setColor(r0, g0, b0, a0);
        bb.addVertex(mat, fx1, fy1, fz1).setColor(r1, g1, b1, a1);
        bb.addVertex(mat, fx1 + ox1, fy1 + oy1, fz1 + oz1).setColor(r1, g1, b1, 0);

        // Right half: center(a) -> outerRight(0)
        bb.addVertex(mat, fx0, fy0, fz0).setColor(r0, g0, b0, a0);
        bb.addVertex(mat, fx0 - ox0, fy0 - oy0, fz0 - oz0).setColor(r0, g0, b0, 0);
        bb.addVertex(mat, fx1 - ox1, fy1 - oy1, fz1 - oz1).setColor(r1, g1, b1, 0);
        bb.addVertex(mat, fx1, fy1, fz1).setColor(r1, g1, b1, a1);
    }

    private static void emitQuad(BufferBuilder bb, Matrix4f mat,
                                 Vec3 v0, Vec3 v1, Vec3 v2, Vec3 v3,
                                 int r0, int g0, int b0, int a0,
                                 int r1, int g1, int b1, int a1) {
        bb.addVertex(mat, (float) v0.x, (float) v0.y, (float) v0.z).setColor(r0, g0, b0, a0);
        bb.addVertex(mat, (float) v1.x, (float) v1.y, (float) v1.z).setColor(r0, g0, b0, a0);
        bb.addVertex(mat, (float) v2.x, (float) v2.y, (float) v2.z).setColor(r1, g1, b1, a1);
        bb.addVertex(mat, (float) v3.x, (float) v3.y, (float) v3.z).setColor(r1, g1, b1, a1);
    }

    private static float layeredNoise(float x, int seed, float timeSec) {
        float p = seed * 2.13f;
        float n1 = Mth.sin(x * 1.15f - timeSec * 10.5f + p);
        float n2 = Mth.sin(x * 2.75f + timeSec * 16.0f + p * 1.7f) * 0.5f;
        float n3 = Mth.cos(x * 6.10f - timeSec * 22.0f + p * 2.3f) * 0.25f;
        return (n1 + n2 + n3) / 1.75f;
    }

    private static int[] resolvePlayerDaoColor(Player player) {
        SyncFlightStatePayload fs = ClientCultivationCache.getFlightState(player.getId());
        if (player == Minecraft.getInstance().player) {
            var data = ClientCultivationCache.get();
            if (data.rootClassification().primordial()) {
                return PRIMORDIAL_RGB;
            }
            return ELEMENT_RGB[Mth.clamp(data.rootClassification().dominant().index(), 0, 4)];
        }
        int idx = fs != null ? Mth.clamp(fs.dominantElementIndex(), 0, 4) : 1;
        return ELEMENT_RGB[idx];
    }
}
