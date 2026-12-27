package com.aewcys.immortality.client;

import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/**
 * Player-locked continuous Xianxia high-altitude wind & sword-qi hum sound loop.
 * Uses Attenuation.NONE and updates xyz every tick so ultra-fast flight never outruns the sound source.
 */
public final class MachFlightSoundInstance extends AbstractTickableSoundInstance {
    private final LocalPlayer player;

    public MachFlightSoundInstance(LocalPlayer player) {
        super(AewcysImmortalityRegistries.FLIGHT_WIND_LOOP.get(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
        this.player = player;
        this.looping = true;
        this.delay = 0;
        this.attenuation = Attenuation.NONE;
        this.relative = false;
        this.x = player.getX();
        this.y = player.getY();
        this.z = player.getZ();
        this.volume = 0.05f;
        this.pitch = 0.82f;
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
        if (bps < 12.0f) {
            this.volume = 0.035f;
            this.pitch = 0.80f;
            return;
        }

        // Gentle wind bed stays serene during normal/Ctrl flight, and softens slightly under supersonic_loop during [F]
        float sub = Mth.clamp((bps - 12.0f) / 140.0f, 0.0f, 1.0f);
        float baseVol = Mth.lerp(sub * sub, 0.06f, 0.26f);
        this.volume = escapeActive ? Math.min(0.18f, baseVol) : baseVol;
        this.pitch = Mth.lerp(sub, 0.84f, 1.06f);
    }
}
