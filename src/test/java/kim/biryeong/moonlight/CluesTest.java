package kim.biryeong.moonlight;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.world.phys.Vec3;

import org.junit.jupiter.api.Test;

import qfx.OpticalTerrain;

import java.util.Arrays;

class CluesTest {
    private LightLab scene(int r, int... d) {
        return new LightLab(r, d, Vec3.ZERO, OpticalTerrain.EMPTY);
    }

    @Test
    void allHintsAreObservations() {
        for (int i = 1; i <= 11; i++) {
            assertEquals(3, Arrays.stream(Puzzle.HINT[i]).distinct().count());
            for (String hint : Puzzle.HINT[i]) {
                assertFalse(hint.isBlank());
                assertFalse(hint.matches(".*[0-9／＼△◇≈].*"), hint);
            }
        }
        assertFalse(Diagram.read(scene(8, 0, 0, 0), -1, 0, 0).contains("어깨   4"));
    }

    @Test
    void onlyActualWhiteLightActivatesThePrismMark() {
        for (int room : new int[] {3, 5}) {
            int[] d = Puzzle.initial(room);
            var start = new LightLab(room, d, Vec3.ZERO, OpticalTerrain.EMPTY, 0, false);
            assertEquals(room == 5, start.crossesPrismMark());
            if (room == 3) d[0] = 1;
            var active = new LightLab(room, d, Vec3.ZERO, OpticalTerrain.EMPTY, 0, false);
            assertTrue(active.crossesPrismMark());
            var rotated = Mount.empty();
            rotated[0] = active.mount(0).rotate(0, 0);
            assertFalse(
                    new LightLab(room, d, Vec3.ZERO, OpticalTerrain.EMPTY, 0, rotated, -1)
                            .crossesPrismMark());
        }
    }

    @Test
    void starRingsRequireEmptySkyAndWaterAndAnIncomingRay() {
        for (int i = 0; i < 5; i++) {
            var l = scene(6, i, i, i);
            for (int k = 0; k < 3; k++) assertEquals(i == new int[] {3, 0, 2}[k], l.starPair(k));
        }
        var rotated = Mount.empty();
        rotated[0] = scene(6, 3, 0, 2).mount(0).rotate(0, 0);
        var l =
                new LightLab(
                        6, new int[] {3, 0, 2}, Vec3.ZERO, OpticalTerrain.EMPTY, 0, rotated, -1);
        assertFalse(l.starPair(0));
    }

    @Test
    void lampAndInkFeedbackMatchesTheControlThatMoved() {
        var l = scene(7, 0, 1, 2, 1);
        for (int i = 0; i < 4; i++) assertTrue(l.windowLit(i));
        var b = new LightLab(7, l.s, Vec3.ZERO, (x, y, z) -> x == 2 && y == 2 && z == 7 ? 3 : 0);
        assertFalse(b.windowLit(2));
        var a = scene(8, 0, 0, 0);
        for (int k = 0; k < 3; k++) {
            var after = scene(8, Puzzle.step(8, a.s, k, 1, a));
            var motion = Clues.rowMotion(a, after, k);
            assertEquals(2, motion.chars().filter(c -> c == '→').count());
            assertFalse(motion.contains(Puzzle.MARK[1 << ((k + 2) % 3)]));
        }
    }

    @Test
    void eachExitUsesThePhysicalPath() {
        var l = scene(10, 1, 1, 0, 1, 0, 0, 0);
        for (int k = 0; k < 3; k++) {
            assertTrue(l.exitLit(k));
            assertFalse(l.reverse(k).truncated());
        }
    }
}
