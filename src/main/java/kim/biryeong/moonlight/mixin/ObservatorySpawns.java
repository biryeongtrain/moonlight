package kim.biryeong.moonlight.mixin;

import java.util.List;
import kim.biryeong.moonlight.Moonlight;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The observatory never uses natural spawns. In 26.3 SPAWN_MOBS is server-wide.
 * Skip just the candidate search in our dimension, preserving other worlds and chunk ticks.
 */
@Mixin(NaturalSpawner.class)
abstract class ObservatorySpawns {
    @Inject(method = "spawnForChunk", at = @At("HEAD"), cancellable = true)
    private static void moonlight$skipInObservatory(
            ServerLevel level, LevelChunk chunk, NaturalSpawner.SpawnState state,
            List<MobCategory> categories, CallbackInfo callback) {
        if (level.dimension() == Moonlight.WORLD) callback.cancel();
    }
}
