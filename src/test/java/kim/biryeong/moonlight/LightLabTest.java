package kim.biryeong.moonlight;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.world.phys.Vec3;

import org.junit.jupiter.api.Test;

import qfx.*;

import java.util.*;

class LightLabTest {
    static String data(LightLab l) {
        StringBuilder out = new StringBuilder();
        switch (l.room) {
            case 3, 5, 7, 11 -> {
                int n = l.room == 11 ? 9 : l.room == 7 ? 4 : 3;
                for (int i = 0; i < n; i++) out.append(l.received[i]);
            }
            case 6 -> {
                for (int i = 0; i < 3; i++)
                    out.append(
                            !LightLab.has(LightLab.SKY[i], l.s[i])
                                            && !LightLab.has(LightLab.POOL[i], l.row[i])
                                    ? 1
                                    : 0);
            }
            case 8 -> {
                for (int i = 0; i < 3; i++) out.append(l.row[i]);
            }
            case 9 -> {
                for (int k = 0; k < 2; k++)
                    for (int i = 0; i < 9; i++) if ((l.masks[k] & (1 << i)) != 0) out.append(i);
            }
            case 10 -> {
                for (int i = 0; i < 3; i++) out.append(l.received[i] == (1 << i) ? 1 : 0);
            }
            default -> out.append('-');
        }
        return out.toString();
    }

    @Test
    void allReachableStatesMatchBrowserOracle() throws Exception {
        int n = 0, transitions = 0;
        var digest = java.security.MessageDigest.getInstance("SHA-256");
        int[] solved = new int[12];
        var bad = new TreeMap<Integer, String>();
        try (var reader =
                new Scanner(
                        Objects.requireNonNull(getClass().getResourceAsStream("/reference.txt")))) {
            while (reader.hasNextLine()) {
                String line = reader.nextLine();
                String[] t = line.split(" ");
                int r = Integer.parseInt(t[0]);
                int[] s = t[1].chars().map(i -> i - 48).toArray();
                var l = new LightLab(r, s, new Vec3(-1023.5, 80, 2048.5), OpticalTerrain.EMPTY);
                n++;
                if (l.win) solved[r]++;
                assertTrue(Puzzle.valid(r, s));
                // The optional lantern in 08 does not change the optical puzzle's coordinates.
                int actions = r == 8 ? 3 : Puzzle.count(r);
                for (int k = 0; k < actions; k++)
                    for (int dir = -1; dir <= 1; dir += 2) {
                        int[] child = Puzzle.step(r, s, k, dir, l);
                        StringBuilder key = new StringBuilder();
                        for (int v : child) key.append(v);
                        String edge = r + " " + t[1] + " " + k + " " + dir + " " + key + "\n";
                        digest.update(edge.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                        transitions++;
                    }
                assertFalse(Diagram.read(l, -1, 0, 0).isBlank());
                String actual =
                        r
                                + " "
                                + t[1]
                                + " "
                                + (l.win ? 1 : 0)
                                + " "
                                + (l.active ? 1 : 0)
                                + " "
                                + (l.split && r == 3 ? 1 : 0)
                                + " "
                                + (l.revealed ? 1 : 0)
                                + " "
                                + data(l);
                if (!actual.equals(line) || l.bench.paths().truncated())
                    bad.putIfAbsent(r, line + " vs " + actual);
            }
        }
        assertEquals(7785, n);
        try (var scanner =
                new Scanner(
                        Objects.requireNonNull(
                                getClass().getResourceAsStream("/transitions.sha256")))) {
            assertEquals(scanner.nextInt(), transitions);
            assertEquals(scanner.next(), HexFormat.of().formatHex(digest.digest()));
        }
        assertEquals(Map.of(), bad, Arrays.toString(solved));
        for (int r = 1; r <= 11; r++) assertEquals(1, solved[r], "room " + r);
    }

    @Test
    void allSixOrdersAndDoublePress() {
        for (String order : List.of("012", "021", "102", "120", "201", "210")) {
            int[] s = Puzzle.initial(2);
            for (char c : order.toCharArray()) {
                int k = c - 48;
                int old = s[0];
                s = Puzzle.step(2, s, k, 1, lab(2, s));
                assertEquals(old, s[0]);
                s = Puzzle.step(2, s, 3, 1, lab(2, s));
                assertEquals(old | (1 << k), s[0]);
                assertArrayEquals(s, Puzzle.step(2, s, 3, 1, lab(2, s)));
            }
            assertTrue(lab(2, s).win);
        }
    }

    private static LightLab lab(int r, int... s) {
        return new LightLab(r, s, Vec3.ZERO, OpticalTerrain.EMPTY);
    }

    @Test
    void blockersCannotImpersonateSensorsOrShadows() {
        int[][] answer = {
            {},
            {2},
            {0, 1},
            {1, 1, 2, 0},
            {1, 3},
            {0, 0, 1, 1},
            {3, 0, 2},
            {0, 1, 2, 1},
            {4, 1, 3},
            {2, 4, 0, 3, 1, 1},
            {1, 1, 0, 1, 0, 0, 0},
            {0, 0, 1, 0, 2, 3, 1}
        };
        for (int r = 1; r <= 11; r++) {
            LightLab v = lab(r, answer[r]);
            assertTrue(r == 2 ? v.active : v.win, "clear " + r);
            LightLab b = new LightLab(r, answer[r], Vec3.ZERO, (x, y, z) -> 3);
            assertFalse(b.active || b.win, "solid " + r);
        }
        assertTrue(lab(10, answer[10]).bench.paths().segments().size() == 11);
    }

    @Test
    void reverseTraceAndMazeShareTheSameSevenMirrors() {
        LightLab v = lab(10, 1, 1, 0, 1, 0, 0, 0);
        int[][] expected = {{10, 11, 12}, {13, 15, 14}, {16, 12}};
        for (int i = 0; i < 3; i++) {
            assertArrayEquals(
                    expected[i],
                    v.traces.get(i).segments().stream()
                            .filter(q -> q.event() == BeamTrace.Event.REFLECT)
                            .mapToInt(BeamTrace.Segment::objectId)
                            .toArray());
            assertArrayEquals(
                    expected[i],
                    v.reverse(i).segments().reversed().stream()
                            .filter(q -> q.event() == BeamTrace.Event.REFLECT)
                            .mapToInt(BeamTrace.Segment::objectId)
                            .toArray());
        }
        assertTrue(v.win);
    }

    @Test
    void eachChannelCanBeInterruptedIndependently() {
        int[] s = {1, 1, 2, 0};
        // Intercept only the selected branch after reflection.
        Vec3 origin = new Vec3(.5, 80, .5);
        var original = new LightLab(3, s, origin, OpticalTerrain.EMPTY);
        for (int i = 0; i < 3; i++) {
            int id = 50 + i;
            Vec3 pos =
                    original.traces.getFirst().segments().stream()
                            .filter(p -> p.objectId() == id)
                            .findFirst()
                            .orElseThrow()
                            .to();
            var blocked =
                    new LightLab(
                            3,
                            s,
                            origin,
                            (x, b, z) ->
                                    x == (int) Math.floor(pos.x)
                                                    && b == (int) Math.floor(pos.y)
                                                    && z == (int) Math.floor(pos.z)
                                            ? 3
                                            : 0);
            assertFalse(blocked.win);
            for (int j = 0; j < 3; j++)
                assertEquals(i == j ? 0 : original.received[j], blocked.received[j]);
        }
    }

    @Test
    void colourAtTwoTipsIsRequiredEvenWhenCentreIsWhite() {
        LightLab v =
                new LightLab(
                        8,
                        new int[] {4, 1, 3},
                        new Vec3(.5, 80, .5),
                        (x, y, z) -> x == 1 && y == 83 && z == -9 ? 3 : 0);
        assertEquals(7, v.received[3]);
        assertEquals(7, v.received[5]);
        assertEquals(0, v.received[6]);
        assertFalse(v.win);
    }

    @Test
    void missingRayCannotHideBehindAnIdenticalMixedColour() {
        var v = lab(7, 0, 1, 2, 1);
        assertTrue(v.win);
        // Bottom window receives cyan and magenta. The shared blue spectrum is
        // present twice, so both paths must remain valid.
        for (int i = 0; i < 4; i++) assertEquals(v.goal[i], v.received[i]);
        assertEquals(8, v.traces.size());
        var b = new LightLab(7, v.s, Vec3.ZERO, (x, y, z) -> x == 2 && y == 2 && z == 7 ? 3 : 0);
        assertFalse(b.win);
    }

    @Test
    void prismMustBeSeatedInTheActualPath() {
        for (int r : new int[] {3, 5}) {
            int[] state = r == 3 ? new int[] {1, 1, 2, 0} : new int[] {0, 0, 1, 1};
            for (int i = 0; i < 3; i++)
                for (boolean carried : new boolean[] {false, true}) {
                    var l = new LightLab(r, state, Vec3.ZERO, OpticalTerrain.EMPTY, i, carried);
                    assertEquals(!carried && i == 1, l.win);
                    assertEquals(!carried && i == 1, l.split);
                    if (!carried)
                        assertEquals(LightLab.socketPoint(i), l.bench.get(1).pose().center());
                    else for (int t = 0; t < 3; t++) assertEquals(0, l.received[t]);
                }
        }
    }

    @Test
    void allStationsAreLocalAndReachableOnlyByMoving() {
        for (int r = 1; r <= 11; r++) {
            var v = lab(r, Puzzle.initial(r));
            Set<net.minecraft.core.BlockPos> sockets = new HashSet<>();
            for (int k : FloorPlan.actions(r)) {
                var p = FloorPlan.base(r, v.s, k);
                assertTrue(sockets.add(p));
                assertFalse(FloorPlan.well(r, p.getX(), p.getZ()), "pool " + r + " " + p);
                assertTrue(Math.abs(p.getX()) < 10 && Math.abs(p.getZ()) < 10);
            }
            double span =
                    sockets.stream()
                            .flatMap(a -> sockets.stream().map(b -> a.distSqr(b)))
                            .mapToDouble(x -> x)
                            .max()
                            .orElse(0);
            if (r > 1) assertTrue(span > 64, "fixed position can solve room " + r);
            // 04's silver relay and 05's fixed feeder have no player controls.
            for (var mirror : v.mirrors)
                if ((r != 4 || mirror == v.mirrors.getFirst())
                        && (r != 5 || mirror != v.mirrors.getFirst()))
                    assertTrue(
                            sockets.stream()
                                    .anyMatch(
                                            p ->
                                                    Math.hypot(
                                                                    p.getX() - mirror.x,
                                                                    p.getZ() - mirror.z)
                                                            < .6),
                            "remote mirror " + r);
        }
    }
}
