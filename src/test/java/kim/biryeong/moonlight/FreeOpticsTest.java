package kim.biryeong.moonlight;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.world.phys.Vec3;

import org.junit.jupiter.api.Test;

import qfx.*;

class FreeOpticsTest {
    private LightLab scene(int r, int[] s, Mount[] mounts, int held) {
        return new LightLab(
                r, s, new Vec3(1435.5, 112, -177.5), OpticalTerrain.EMPTY, 0, mounts, held);
    }

    @Test
    void onlyThePrismCanBeTranslatedOrLiftedButAllMirrorsCanTurn() {
        for (int room = 1; room <= 11; room++) {
            int[] s = Puzzle.initial(room);
            var base = scene(room, s, Mount.empty(), -1);
            for (int i = 0; i < 8; i++) {
                if (base.homes[i] == null) continue;
                int id = Mount.body(i);
                assertEquals(i, Mount.slot(room, Mount.key(room, i)));
                var layout = Mount.empty();
                layout[i] = base.mount(i).move(-1.21, 2.59).rotate(17.23, -8.75);
                assertTrue(Mount.valid(room, layout));
                var next = scene(room, s, layout, -1);
                var actual = next.bench.get(id).pose();
                assertEquals(17.23, actual.yaw(), .00001);
                assertEquals(-8.75, actual.pitch(), .00001);
                var held = scene(room, s, layout, i);
                if (i != Mount.GLASS) {
                    assertFalse(Mount.portable(room, i));
                    assertEquals(base.center(i), next.center(i));
                    assertEquals(base.center(i), held.center(i));
                    assertEquals(actual, held.bench.get(id).pose());
                    assertFalse(held.carrying);
                    assertEquals(-1, held.lifted);
                    assertTrue(Mount.valid(room, next.mounts));
                    continue;
                }
                assertTrue(Mount.portable(room, i));
                assertEquals(-1.21, next.center(i).x - next.origin.x, .00001);
                assertTrue(held.carrying);
                assertFalse(held.win);
                assertThrows(IllegalArgumentException.class, () -> held.bench.get(id));
                assertTrue(
                        held.traces.stream()
                                .flatMap(t -> t.segments().stream())
                                .noneMatch(v -> v.objectId() == id));
            }
        }
    }

    @Test
    void separatePrismLocationAndActualRefraction() {
        int[] s = {1, 1, 2, 0};
        var layout = Mount.empty();
        layout[7] = new Mount(-5.3, 3., null, null);
        var variant = scene(3, s, layout, -1);
        assertTrue(variant.split);
        assertFalse(variant.win);
        layout[7] = layout[7].rotate(36, 12);
        assertNotEquals(variant.traces, scene(3, s, layout, -1).traces);
        layout[7] = new Mount(-4.03, 3., 0., 0.);
        assertTrue(scene(3, s, layout, -1).win);
        layout[7] = new Mount(-4., -1.8, null, null);
        assertFalse(scene(3, s, layout, -1).split);
    }

    @Test
    void poolRemembersOnlyDiscoveryAndStillRequiresAllThreeRays() {
        var layout = Mount.empty();
        layout[7] = new Mount(-4, 3., null, null);
        int[] off = {0, 0, 1, 0};
        assertFalse(scene(5, off, layout, -1).win);
        assertTrue(scene(5, new int[] {0, 0, 1, 1}, layout, -1).revealed);
        for (int i = 0; i < 8; i++) {
            int[] state = {i & 1, (i >> 1) & 1, (i >> 2) & 1, 0};
            var trial =
                    new LightLab(5, state, Vec3.ZERO, OpticalTerrain.EMPTY, 0, layout, -1, true);
            assertTrue(trial.revealed);
            assertEquals(i == 4, trial.win);
        }
        var held =
                new LightLab(5, off, Vec3.ZERO, OpticalTerrain.EMPTY, 0, layout, Mount.GLASS, true);
        assertTrue(held.revealed);
        assertFalse(held.win);
        layout[7] = layout[7].move(4, 8);
        assertFalse(new LightLab(5, off, Vec3.ZERO, OpticalTerrain.EMPTY, 0, layout, -1, true).win);
        var save = new Records.Save();
        save.room = 5;
        save.devices = new int[] {2, 1, 2, 1};
        Records.migratePool(save);
        assertArrayEquals(new int[] {0, 1, 0, 1}, save.devices);
        assertTrue(Puzzle.valid(5, save.devices));
    }

    @Test
    void physicalMirrorOverridesIndexedAnswer() {
        var layout = Mount.empty();
        var solution = scene(1, new int[] {2}, layout, -1);
        var pose = solution.bench.get(10).pose();
        layout[0] = solution.mount(0).rotate(pose.yaw(), pose.pitch());
        assertTrue(scene(1, new int[] {0}, layout, -1).win);
        layout[0] = layout[0].move(1.25, 2.6);
        assertTrue(scene(1, new int[] {2}, layout, -1).win);
        layout[0] = layout[0].indexed();
        var migrated = scene(1, new int[] {2}, layout, 0);
        assertTrue(migrated.win);
        assertNull(migrated.mounts[0]);
        layout[0] = new Mount(Double.NaN, 3, null, null);
        assertFalse(Mount.valid(1, layout));
    }
}
