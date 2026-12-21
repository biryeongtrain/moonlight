package kim.biryeong.moonlight;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;

import org.junit.jupiter.api.Test;

import java.util.*;

class JourneyTest {
    static UUID id(int n) {
        return new UUID(0, n);
    }

    static void complete(Records.Save save, String name, int millis, int hints) {
        save.journey = new Journey();
        save.journey.hints = hints;
        for (int i = 1; i <= 11; i++) {
            save.room = i;
            save.journey.enter(i, 10);
            save.cleared(name, i == 11 ? 10 + millis : 10);
        }
    }

    @Test
    void timesAndCountsSurviveDisconnectResetAndRestart() {
        var s = new Records.Save();
        s.journey.enter(1, 100);
        for (int i = 0; i < 5; i++) assertEquals(i % 3, s.nextHint());
        s.hint = 0;
        s.journey.pause(620);
        Gson json = new Gson();
        var reload = json.fromJson(json.toJson(s), Records.Save.class);
        reload.journey.enter(1, 50000);
        assertEquals(0, reload.nextHint());
        reload.cleared("M", 50610);
        for (int r = 2; r <= 11; r++) {
            reload.room = r;
            reload.journey.enter(r, 50610);
            reload.cleared("M", 50700);
        }
        assertEquals(1220, reload.bestTime.millis());
        assertEquals(6, reload.bestTime.hints());
        reload.cleared("M", 80000);
        assertEquals(reload.bestTime, reload.bestHints);
        assertEquals("00:00:01.220", reload.bestTime.time());
        assertEquals(
                reload.bestTime, json.fromJson(json.toJson(reload), Records.Save.class).bestTime);
    }

    @Test
    void oldProgressAndSkippingDoNotProducePartialRecords() {
        var s =
                new Gson()
                        .fromJson("{\"version\":3,\"room\":9,\"completed\":8}", Records.Save.class);
        assertNotNull(s.journey);
        for (int i = 9; i <= 11; i++) {
            s.room = i;
            s.journey.enter(i, 0);
            s.cleared("old", 10);
        }
        assertTrue(s.journey.partial);
        assertNull(s.bestTime);
        complete(s, "new", 500, 3);
        assertEquals("new", s.bestTime.name());
    }

    @Test
    void independentPersonalBestsAndTies() {
        Map<UUID, Records.Save> all = new HashMap<>();
        for (int i = 0; i < 7; i++) {
            var s = new Records.Save();
            complete(s, "p" + i, i < 3 ? 1000 : 2000 + i, i == 2 ? 4 : 3);
            all.put(id(i), s);
        }
        var t = Standings.board(all, id(6), false);
        assertEquals(7, t.personal().rank());
        assertEquals(5, t.rows().size());
        assertEquals(List.of(1, 1, 3, 4, 5), t.rows().stream().map(Standings.Line::rank).toList());
        complete(all.get(id(6)), "p6", 5000, 0);
        assertEquals(7, Standings.board(all, id(6), false).personal().rank());
        assertEquals(1, Standings.board(all, id(6), true).personal().rank());
        assertNull(Standings.board(all, id(17), true).personal());
        assertEquals(0, Standings.board(Map.of(), id(17), true).players());
        assertEquals(7, Standings.board(all, id(6), true).players());
    }

    @Test
    void readingTheClockNeverChangesTheScore() {
        Journey j = new Journey();
        j.enter(1, 125);
        assertEquals(999, j.duration(1124));
        assertEquals(1000, j.duration(1125));
        assertEquals(0, j.elapsed);
        j.checkpoint(2125);
        assertEquals(3000, j.duration(3125));
        j.pause(3225);
        assertEquals(3100, j.duration(8000));
        j.enter(1, 10000);
        assertEquals(4100, j.duration(11000));
        j.cleared = 10;
        j.clear("test", 11, 12125);
        assertEquals(5225, j.duration(15000));
        assertEquals(j.finish.millis(), j.duration(17000));
    }

    @Test
    void noAutomaticInstructions() {
        for (int i = 1; i <= 11; i++) {
            var scene =
                    new LightLab(
                            i,
                            Puzzle.initial(i),
                            net.minecraft.world.phys.Vec3.ZERO,
                            qfx.OpticalTerrain.EMPTY);
            String automatic = Clues.progress(scene);
            for (String h : Puzzle.HINT[i]) assertFalse(automatic.contains(h));
            assertFalse(automatic.matches(".*(세요|보세요|해야|우클릭|따라가|돌리면|바꾸면|놓기|찾아).*"));
        }
    }
}
