package kim.biryeong.moonlight;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

class SonataTest {
    @Test
    void connectionsHaveIndependentClocksAndLateTicksNeverBurst() {
        var first = new Sonata(100);
        var second = new Sonata(2_100);
        assertFalse(first.due(1_099));
        assertTrue(first.due(1_100));
        assertFalse(second.due(1_100));
        assertTrue(second.due(3_100));
        assertFalse(first.due(1_100 + Sonata.LENGTH_MS - 1));
        assertTrue(first.due(1_100 + Sonata.LENGTH_MS));
        assertFalse(second.due(1_100 + Sonata.LENGTH_MS));
        long stalled = 20 * Sonata.LENGTH_MS;
        assertTrue(first.due(stalled));
        assertFalse(first.due(stalled));
        assertFalse(first.due(stalled + Sonata.LENGTH_MS - 1));
        assertTrue(first.due(stalled + Sonata.LENGTH_MS));
    }

    @Test
    void loopMatchesTheActualStereoStream() throws IOException {
        var entry =
                JsonParser.parseString(new String(asset("sounds.json"), StandardCharsets.UTF_8))
                        .getAsJsonObject()
                        .getAsJsonObject(Sonata.EVENT)
                        .getAsJsonArray("sounds")
                        .get(0)
                        .getAsJsonObject();
        assertTrue(entry.get("stream").getAsBoolean());
        assertEquals(1f, Sonata.MIN_SOUND);
        String name = entry.get("name").getAsString();
        assertTrue(name.startsWith("moonlight:"));
        var ogg =
                ByteBuffer.wrap(asset("sounds/" + name.substring("moonlight:".length()) + ".ogg"))
                        .order(ByteOrder.LITTLE_ENDIAN);

        // Vorbis identification header on page one and PCM frame count on the final Ogg page.
        int rate = 0;
        long frames = -1;
        while (ogg.hasRemaining()) {
            int page = ogg.position();
            assertEquals(0x5367674f, ogg.getInt(page)); // OggS
            int segments = Byte.toUnsignedInt(ogg.get(page + 26));
            int payload = page + 27 + segments;
            if (page == 0) {
                assertEquals(1, ogg.get(payload));
                assertEquals(
                        "vorbis",
                        new String(ogg.array(), payload + 1, 6, StandardCharsets.US_ASCII));
                assertEquals(2, ogg.get(payload + 11));
                rate = ogg.getInt(payload + 12);
            }
            if ((ogg.get(page + 5) & 4) != 0) frames = ogg.getLong(page + 6);
            int end = payload;
            for (int i = 0; i < segments; i++) end += Byte.toUnsignedInt(ogg.get(page + 27 + i));
            ogg.position(end);
        }
        assertTrue(rate > 0 && frames > 0);
        assertEquals(Sonata.LENGTH_MS, Math.round(frames * 1000.0 / rate));
    }

    private static byte[] asset(String path) throws IOException {
        try (var in = SonataTest.class.getResourceAsStream("/assets/moonlight/" + path)) {
            assertNotNull(in, path);
            return in.readAllBytes();
        }
    }
}
