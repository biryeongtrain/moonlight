package kim.biryeong.moonlight;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

import javax.imageio.ImageIO;

class GuideTest {
    @Test
    void hiddenRowsAdaptToHealth() {
        assertEquals(0, Guide.extra(20, 0, 0));
        assertEquals(0, Guide.extra(20, 0, 20));
        assertEquals(0, Guide.extra(20, 20, 20));
        assertEquals(1, Guide.extra(40, 20, 20));
        assertEquals(2, Guide.extra(300, 0, 20));
    }

    @Test
    void allLettersAndControlsFitTheClientAtlas() throws IOException {
        Map<Integer, Integer> widths = new HashMap<>();
        try (var in = getClass().getResourceAsStream("/assets/moonlight/font/guide.json")) {
            assertNotNull(in);
            var fonts =
                    JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                            .getAsJsonObject();
            for (var provider : fonts.getAsJsonArray("providers")) {
                var p = provider.getAsJsonObject();
                if (p.has("advances")) {
                    p.getAsJsonObject("advances")
                            .entrySet()
                            .forEach(
                                    e ->
                                            widths.put(
                                                    e.getKey().codePointAt(0),
                                                    e.getValue().getAsInt()));
                    continue;
                }
                var cells = p.getAsJsonArray("chars").get(0).getAsString();
                var path =
                        p.get("file")
                                .getAsString()
                                .replace("moonlight:", "/assets/moonlight/textures/");
                int h = p.get("height").getAsInt();
                assertTrue(p.get("ascent").getAsInt() <= h);
                try (var stream = getClass().getResourceAsStream(path)) {
                    assertNotNull(stream, path);
                    var img = ImageIO.read(stream);
                    int w = img.getWidth() / cells.length();
                    assertTrue(w <= 256 && img.getHeight() <= 256, path);
                    for (int i = 0; i < cells.length(); i++) {
                        int x = (i + 1) * w - 1;
                        assertTrue((img.getRGB(x, 0) >>> 24) > 0, path);
                        assertNull(widths.put((int) cells.charAt(i), 1 + w * h / img.getHeight()));
                    }
                }
            }
        }
        for (int room = 1; room <= 11; room++) {
            for (int k = -1; k < 3; k++) {
                String prompt =
                        switch (k) {
                            case -1 -> "";
                            case 0 -> "거울   ·   우클릭 회전    F 이동    Shift + F 각도";
                            case 1 -> "-150.00° / 90.00°    Shift 미세    F 확정";
                            default -> "/월광 도움    ·    /힌트    ·    /순위";
                        };
                var view =
                        new Guide.View(
                                room, k < 0 ? -1 : (room - 1) * 3 + k, prompt, Math.max(0, k * 2));
                String code = Guide.render(view).getString();
                assertEquals(
                        288,
                        code.chars()
                                .map(
                                        ch ->
                                                Objects.requireNonNull(
                                                        widths.get(ch), Integer.toHexString(ch)))
                                .sum());
                assertEquals(
                        k < 0 ? 0 : 4,
                        code.chars().filter(ch -> ch >= 0xe040 && ch < 0xe0c4).count());
            }
        }
    }
}
