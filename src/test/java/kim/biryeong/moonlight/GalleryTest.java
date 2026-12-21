package kim.biryeong.moonlight;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;

import org.junit.jupiter.api.Test;

import java.util.*;

class GalleryTest {
    @Test
    void wrapsAndRecoversWhenTargetIsGone() {
        var live = List.of("A", "B", "C");
        assertEquals("A", Gallery.cycle(live, "C", 1));
        assertEquals("C", Gallery.cycle(live, "A", -1));
        assertEquals("A", Gallery.cycle(live, "quit", 1));
        assertEquals("C", Gallery.cycle(live, null, -1));
        assertNull(Gallery.cycle(List.of(), null, 1));
        assertEquals("A", Gallery.cycle(List.of("A"), "A", 1));
    }

    @Test
    void ownRoomPauseSurvivesReconnectWithoutObservation() {
        var s = new Records.Save();
        s.room = 5;
        s.completed = s.journey.cleared = 4;
        s.devices = Puzzle.initial(5);
        s.journey.enter(5, 50);
        s.nextHint();
        UUID id = UUID.randomUUID();
        assertFalse(s.canWatch());
        assertThrows(IllegalStateException.class, () -> s.observe(id, false, 123));
        s.pause(123);
        Gson json = new Gson();
        var b = json.fromJson(json.toJson(s), Records.Save.class);
        assertTrue(b.paused);
        assertFalse(b.observing);
        assertNull(b.followed);
        assertEquals(73, b.journey.duration(9000));
        assertThrows(IllegalStateException.class, () -> b.observe(null, true, 9500));
        b.resume();
        assertFalse(b.observing);
        assertFalse(b.stayInOwnRoom);
        assertNull(b.followed);
        b.journey.enter(5, 10000);
        assertEquals(78, b.journey.duration(10005));
        assertEquals(1, b.journey.hints);
        assertArrayEquals(s.devices, b.devices);
        assertEquals(5, b.room);
    }

    @Test
    void everyRoomMustBeClearedInThisAttempt() {
        var s = new Records.Save();
        for (int room = 1; room <= 11; room++) {
            s.room = room;
            s.journey.enter(room, room * 100);
            assertFalse(s.canWatch());
            s.cleared("guest", room * 100 + 50);
            assertEquals(room == 11, s.canWatch());
        }
        UUID target = UUID.randomUUID();
        s.observe(target, false, 1400);
        var gson = new Gson();
        var connected = gson.fromJson(gson.toJson(s), Records.Save.class);
        assertTrue(connected.canWatch());
        assertFalse(connected.reconcileGallery(2000));
        assertEquals(target, connected.followed);
        connected.resume();
        assertNotNull(connected.bestTime);
        assertFalse(connected.canWatch());
        assertFalse(connected.paused);
    }

    @Test
    void skippedRoomsAndOldGallerySavesFailClosed() {
        var s = new Records.Save();
        s.room = 11;
        s.journey.enter(11, 1);
        s.cleared("skipped", 200);
        assertTrue(s.journey.partial);
        assertFalse(s.canWatch());
        s.followed = UUID.randomUUID();
        s.observing = true;
        assertTrue(s.reconcileGallery(501));
        assertTrue(s.paused);
        assertFalse(s.observing);
        assertNull(s.followed);
        assertFalse(s.reconcileGallery(502));
        assertThrows(IllegalStateException.class, () -> s.observe(UUID.randomUUID(), false, 503));
        s.resume();
        assertEquals(1, s.room);
        assertFalse(s.canWatch());
    }

    @Test
    void legacyCompletionCounterAloneIsInsufficient() {
        var s =
                new Gson()
                        .fromJson(
                                "{\"room\":11,\"completed\":11,\"observing\":true}",
                                Records.Save.class);
        assertFalse(s.canWatch());
        assertTrue(s.reconcileGallery(1));
        assertFalse(s.observing);
        assertTrue(s.paused);
        assertNull(s.bestTime);
    }

    @Test
    void completedResultStaysUntilNewStart() {
        var s = new Records.Save();
        s.room = 11;
        s.journey.cleared = 10;
        s.journey.enter(11, 1);
        s.cleared("guest", 240);
        s.observe(null, false, 400);
        assertEquals(239, s.journey.finish.millis());
        s.resume();
        assertEquals(1, s.room);
        assertArrayEquals(Puzzle.initial(1), s.devices);
        assertEquals(0, s.journey.elapsed);
        assertEquals(239, s.bestTime.millis());
        assertEquals(s.bestHints, s.bestTime);
    }
}
