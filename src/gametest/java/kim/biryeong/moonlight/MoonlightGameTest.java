package kim.biryeong.moonlight;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import qfx.OpticalTerrain;

public final class MoonlightGameTest {
    @GameTest
    public void moonlightAndOpticsLoadOnDedicatedServer(GameTestHelper context) {
        for (String id :
                new String[] {
                    Moonlight.MOD_ID,
                    "polymer-core",
                    "polymer-blocks",
                    "polymer-virtual-entity",
                    "qfx-engine"
                }) {
            if (!FabricLoader.getInstance().isModLoaded(id)) {
                context.fail(Component.literal("Required mod was not loaded: " + id));
                return;
            }
        }
        context.succeed();
    }

    @GameTest
    public void noBakedLightInObservatory(GameTestHelper context) {
        for (int room = 1; room <= 11; room++)
            if (Vault.emitters(room) != 0) {
                context.fail(Component.literal("Unexpected light block in room " + room));
                return;
            }
        context.succeed();
    }

    @GameTest
    public void loadedWorldObstructionsAndRecovery(GameTestHelper context) {
        var world = context.getLevel();
        var ref = context.absolutePos(BlockPos.ZERO);
        var base =
                new BlockPos((ref.getX() & ~15) + 8, world.getMaxY() - 20, (ref.getZ() & ~15) + 8);
        var eye = Vec3.atBottomCenterOf(base);
        var terrain = OpticalTerrain.loaded(world);
        // block strictly inside the indicated path, then restore its previous state.
        int[][] offsets = {
            {},
            {0, 6, 1},
            {-4, 1, 2},
            {-6, 1, 3},
            {-5, 2, 0},
            {-6, 1, 3},
            {-6, 4, -7},
            {0, 2, -7},
            {1, 3, -9},
            {0, 1, 0},
            {0, 1, -6},
            {0, 5, -10}
        };
        int[][] devices = {
            {},
            {2},
            {0, 1},
            {1, 1, 2, 0},
            {1, 3},
            {0, 0, 1, 1},
            {3, 0, 2},
            {0, 1, 2, 1},
            {4, 1, 3},
            {2, 4, 0, 3, 1, 0},
            {1, 1, 0, 1, 0, 0, 0},
            {0, 0, 1, 0, 2, 3, 0}
        };
        for (int i = 1; i <= 11; i++) {
            int[] p = offsets[i];
            var at = base.offset(p[0], p[1], p[2]);
            var prior = world.getBlockState(at);
            for (int slot : new int[] {1, 5, 16}) {
                var roomBase = Vault.position(slot, i);
                var actual =
                        new LightLab(
                                i,
                                devices[i],
                                Vault.origin(roomBase),
                                Vault.staticTerrain(i, roomBase));
                if (!(Puzzle.trigger(i) ? actual.active : actual.win)) {
                    context.fail(
                            Component.literal(
                                    "Architecture blocks room " + i + " at slot " + slot));
                    return;
                }
            }
            var before = new LightLab(i, devices[i], eye, terrain);
            boolean click = Puzzle.trigger(i);
            if (!(click ? before.active : before.win)) {
                context.fail(Component.literal("room " + i + " failed on clear terrain"));
                return;
            }
            long epoch = terrain.revision();
            try {
                world.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
                var interrupted = new LightLab(i, devices[i], eye, terrain);
                if (terrain.revision() <= epoch || interrupted.active || interrupted.win) {
                    context.fail(
                            Component.literal(
                                    "room "
                                            + i
                                            + " ignored obstacle at "
                                            + at
                                            + " revision="
                                            + terrain.revision()
                                            + " previous="
                                            + epoch));
                    return;
                }
                if (i == 8
                        && (interrupted.received[3] != 7
                                || interrupted.received[5] != 7
                                || interrupted.received[6] != 0)) {
                    context.fail(
                            Component.literal(
                                    "one covered end of the stroke must prevent the solution"));
                    return;
                }
            } finally {
                world.setBlockAndUpdate(at, prior);
            }
            var after = new LightLab(i, devices[i], eye, terrain);
            if (!(click ? after.active : after.win)) {
                context.fail(Component.literal("room " + i + " did not recover after obstruction"));
                return;
            }
        }
        context.succeed();
    }
}
