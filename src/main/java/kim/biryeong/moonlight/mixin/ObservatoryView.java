package kim.biryeong.moonlight.mixin;

import kim.biryeong.moonlight.Moonlight;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A sealed 27 x 27 room spans four chunks, even from the opposite corner. Keep an extra ring for
 * connecting doors and QFX. Leave all other dimensions alone.
 */
@Mixin(ChunkMap.class)
abstract class ObservatoryView {
    @Inject(method = "getPlayerViewDistance", at = @At("RETURN"), cancellable = true)
    private void moonlight$indoorRange(
            ServerPlayer viewer, CallbackInfoReturnable<Integer> result) {
        if (viewer.level().dimension() == Moonlight.WORLD && result.getReturnValueI() > 3)
            result.setReturnValue(3);
    }
}
