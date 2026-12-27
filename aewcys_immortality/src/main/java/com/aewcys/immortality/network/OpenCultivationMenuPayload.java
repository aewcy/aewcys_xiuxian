package com.aewcys.immortality.network;

import com.aewcys.immortality.AewcysImmortalityMod;
import com.aewcys.immortality.api.StartMode;
import com.aewcys.immortality.logic.CultivationLogic;
import com.aewcys.immortality.menu.CultivationMenu;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client-to-server request to open the Cultivation Menu (Artifact/Spell loadout + Inner-Vision panel).
 */
public record OpenCultivationMenuPayload() implements CustomPacketPayload {
    public static final OpenCultivationMenuPayload INSTANCE = new OpenCultivationMenuPayload();

    public static final Type<OpenCultivationMenuPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AewcysImmortalityMod.MODID, "open_cultivation_menu"));

    public static final StreamCodec<ByteBuf, OpenCultivationMenuPayload> STREAM_CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(OpenCultivationMenuPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (CultivationLogic.getData(player).startMode() == StartMode.UNDECIDED
                    || CultivationLogic.getData(player).realm().level() < 2) {
                return;
            }
            player.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> new CultivationMenu(id, inv, p),
                    Component.translatable("screen.aewcys_immortality.main.title")
            ));
        });
    }
}
