package com.aewcys.immortality.client;

import com.aewcys.immortality.api.CultivationLoadoutData;
import com.aewcys.immortality.api.PlayerCultivationData;
import com.aewcys.immortality.api.StartMode;
import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import net.minecraft.client.Minecraft;

/**
 * Safe bridge from common/item code to client-only Screen classes.
 */
public final class ClientHooks {
    private ClientHooks() {
    }

    public static void applyClientCultivationSync(PlayerCultivationData data) {
        ClientCultivationCache.set(data);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && data != null) {
            mc.player.setData(AewcysImmortalityRegistries.CULTIVATION_DATA.get(), data);
        }
    }

    public static void applyClientLoadoutSync(CultivationLoadoutData loadout) {
        ClientCultivationCache.setLoadout(loadout);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && loadout != null) {
            mc.player.setData(AewcysImmortalityRegistries.CULTIVATION_LOADOUT.get(), loadout);
        }
    }

    public static void scheduleStartPromptCheck() {
        ClientCultivationCache.markPendingStartPrompt();
    }

    public static void openStartModeIfNoScreen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.screen == null && ClientCultivationCache.get().startMode() == StartMode.UNDECIDED) {
            mc.setScreen(new StartModeScreen());
        }
    }

    public static void openCultivationOrStartScreen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        if (ClientCultivationCache.get().startMode() == StartMode.UNDECIDED) {
            mc.setScreen(new StartModeScreen());
        } else {
            mc.setScreen(new CultivationMainScreen());
        }
    }

    public static void openDebugScreen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.setScreen(new DebugCultivationScreen());
        }
    }

    public static void startSpiritOrbRitual(boolean newlyTested, int durationMs, java.util.List<Integer> roots, boolean primordial) {
        com.aewcys.immortality.client.render.SpiritTestingOrbRenderer.startRitual(newlyTested, durationMs, roots, primordial);
    }
}
