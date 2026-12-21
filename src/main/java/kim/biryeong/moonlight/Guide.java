package kim.biryeong.moonlight;

import net.minecraft.network.chat.*;
import net.minecraft.server.level.ServerPlayer;

/**
 * Player-local bottom panel. The action bar is drawn above the inventory and below titles.
 * Positions, keycaps and bitmap advances are shared with tools/guide.cjs.
 */
final class Guide {
    private static final FontDescription FONT = new FontDescription.Resource(Moonlight.id("guide"));
    private static final int WIDTH = 288,
            PANEL = 0xe000,
            LETTER = 0xe040,
            KEY = 0xe0d0,
            ARMOR = 0xe0e0;
    private static final int[] CAPS = {14, 26, 41, 32, 32, 32, 54, 54, 32, 54, 32};
    private static final int LETTER_TICKS = 280;
    private String message = "";
    private int until, letter = -1, letterUntil, refresh;
    private final StowedHands hands = new StowedHands();
    private View last;
    private Component cached;

    record View(int room, int letter, String message, int extra) {}

    void notice(String text, int now) {
        message = text;
        until = now + 60;
    }

    void letter(int room, int index, int now) {
        letter = (room - 1) * 3 + index;
        letterUntil = now + LETTER_TICKS;
    }

    void fold() {
        letter = -1;
    }

    void enter() {
        fold();
        until = 0;
        last = null;
    }

    static int extra(float maxHealth, float absorption, int armor) {
        int rows = (int) Math.ceil((Math.ceil(maxHealth) + Math.ceil(absorption)) / 20.0);
        int top = (armor > 0 ? 49 : 41) + (rows - 1) * Math.max(12 - rows, 3);
        return Math.clamp(Math.ceilDiv(top - 62, 24), 0, 4);
    }

    void update(Round game) {
        var p = game.player;
        int now = game.now;
        hands.update(p, now);
        if (now >= letterUntil) fold();
        boolean board = Standings.visible(p);
        int backing =
                extra(
                        Math.max(p.getHealth(), p.getMaxHealth()),
                        p.getAbsorptionAmount(),
                        p.getArmorValue());
        String body = board ? "" : now < until ? message : game.prompt();
        int note = board ? -1 : letter;
        if (last == null
                || last.room != game.room()
                || last.letter != note
                || last.extra != backing
                || !body.equals(last.message)) {
            last = new View(game.room(), note, body, backing);
            cached = render(last);
        } else if (now < refresh) return;
        p.sendOverlayMessage(cached);
        refresh = now + 20;
    }

    void close(ServerPlayer player) {
        hands.close(player);
        if (last != null) player.sendOverlayMessage(Component.empty());
        last = null;
        cached = null;
    }

    private static char skip(int pixels) {
        if (Math.abs(pixels) > 300) throw new IllegalArgumentException("Invalid guide offset");
        return (char) (0xe800 + pixels);
    }

    private static void band(StringBuilder out, int first, int parts, int width) {
        for (int i = 0; i < parts; i++) out.append((char) (first + i)).append(skip(-1));
        out.append(skip(-width * parts));
    }

    static String controls(String value) {
        if (value.startsWith("관전  ·") || value.startsWith("관전 대기") || value.startsWith("나의 천문대")) {
            return value.replace("/관전 다음", "\ue0d7")
                    .replace("/관전 목록", "\ue0d9")
                    .replace("/관전", "\ue0da")
                    .replace("/월광", "\ue0d8");
        }
        return value.strip()
                .replaceAll(" {2,}", "  ")
                .replace("Shift + F", "\ue0d2")
                .replace("Shift", "\ue0d1")
                .replace("우클릭", "\ue0d3")
                .replace("/월광 도움", "\ue0d6")
                .replace("/힌트", "\ue0d4")
                .replace("/순위", "\ue0d5")
                .replace("F", "\ue0d0");
    }

    static int width(char ch) {
        if (ch == ' ') return 4;
        if (ch >= KEY && ch < KEY + CAPS.length) return CAPS[ch - KEY];
        return ch < 128 ? 6 : 10;
    }

    /** Compress only the spacing of unusually long feedback (angles, direction lists). */
    static Component render(View v) {
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < v.extra; i++) {
            line.append(skip(48));
            band(line, ARMOR + i * 2, 2, 96);
            line.append(skip(-48));
        }
        band(line, v.message.isEmpty() ? 0xe030 : PANEL + (v.room - 1) * 4, 4, 72);
        if (v.letter >= 0) band(line, LETTER + 4 * v.letter, 4, 72);
        String text = controls(v.message);
        int pixels = 0;
        for (int i = 0; i < text.length(); i++) pixels += width(text.charAt(i));
        int trim = Math.max(0, pixels - 222);
        int start = 164 - Math.min(pixels, 222) / 2;
        line.append(skip(start));
        int cursor = start;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            int squeeze = trim * (i + 1) / text.length() - trim * i / text.length();
            line.append(ch);
            if (ch != ' ' || squeeze != 0) line.append(skip((ch == ' ' ? 0 : -1) - squeeze));
            cursor += width(ch) - squeeze;
        }
        line.append(skip(WIDTH - cursor));
        return Component.literal(line.toString())
                .setStyle(Style.EMPTY.withFont(FONT).withoutShadow());
    }
}
