package com.aewcys.immortality.client;

import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/**
 * Continuous sustained supersonic jet-wash / Dao-light airstream roar exclusive to [F] 遁光化虹.
 * Smoothly swells in on Escape-Light ignition so high-speed flight maintains unbroken sonic power
 * with zero silent drop-off after the initial N-wave shock boom.
 */
public final class SupersonicFlightSoundInstance extends AbstractTickableSoundInstance {
    private final LocalPlayer player;
    private float smoothedGain = 0.05f;

    public SupersonicFlightSoundInstance(LocalPlayer player) {
        super(AewcysImmortalityRegistries.FLIGHT_SUPERSONIC_LOOP.get(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
        this.player = player;
        this.looping = true;
        this.delay = 0;
        this.attenuation = Attenuation.NONE;
        this.relative = false;
        this.x = player.getX();
        this.y = player.getY();
        this.z = player.getZ();
        this.volume = 0.05f;
        this.pitch = 0.92f;
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (this.player == null || this.player.isRemoved() || this.player.isSpectator() || mc.player != this.player || !this.player.getAbilities().flying) {
            this.stop();
            return;
        }
        int realm = ClientCultivationCache.get().realm().level();
        if (realm < 2) {
            this.stop();
            return;
        }

        this.x = this.player.getX();
        this.y = this.player.getY();
        this.z = this.player.getZ();

        boolean escapeActive = FlightVisualRenderer.isEscapeLightClient(this.player);
        float bps = (float) (this.player.getDeltaMovement().length() * 20.0);

        float targetGain = 0.0f;
        if (escapeActive) {
            float machNorm = Mth.clamp((bps - 90.0f) / 360.0f, 0.0f, 1.0f);
            targetGain = Mth.lerp(machNorm, 0.56f, 0.94f);
        }

        float rate = escapeActive ? 0.22f : 0.28f;
        this.smoothedGain = Mth.lerp(rate, this.smoothedGain, targetGain);

        if (!escapeActive && this.smoothedGain < 0.015f) {
            this.stop();
            return;
        }

        this.volume = Mth.clamp(this.smoothedGain, 0.01f, 0.96f);
        float pitchNorm = Mth.clamp((bps - 100.0f) / 380.0f, 0.0f, 1.0f);
        this.pitch = Mth.lerp(pitchNorm, 0.90f, 1.24f);
    }
}
