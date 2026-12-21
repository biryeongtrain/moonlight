package kim.biryeong.moonlight.mixin;

import kim.biryeong.moonlight.Moonlight;

import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSpectatorActionPacket;
import net.minecraft.network.protocol.game.ServerboundTeleportToEntityPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class HandInput {
    @Shadow public ServerPlayer player;

    // Vanilla spectator shortcuts may otherwise jump to unrelated dimensions or cameras.
    @Inject(
            method = "handleTeleportToEntityPacket",
            at =
                    @At(
                            value = "INVOKE",
                            target = "Lnet/minecraft/server/level/ServerPlayer;isSpectator()Z"),
            cancellable = true)
    private void moonlight$keepRoom(ServerboundTeleportToEntityPacket packet, CallbackInfo ci) {
        if (Moonlight.observing(player)) ci.cancel();
    }

    @Inject(
            method = "handleSpectatorAction",
            at =
                    @At(
                            value = "INVOKE",
                            target = "Lnet/minecraft/server/level/ServerPlayer;isSpectator()Z"),
            cancellable = true)
    private void moonlight$keepCamera(ServerboundSpectatorActionPacket packet, CallbackInfo ci) {
        if (Moonlight.observing(player)) ci.cancel();
    }

    // getAction is read after vanilla's server thread and client-loaded checks.
    @Inject(
            method = "handlePlayerAction",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket;getAction()Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action;"),
            cancellable = true)
    private void moonlight$swap(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        if (packet.getAction() == ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND
                && Moonlight.swap(player)) ci.cancel();
    }
}
