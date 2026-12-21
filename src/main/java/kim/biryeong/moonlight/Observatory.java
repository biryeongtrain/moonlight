package kim.biryeong.moonlight;

import net.minecraft.network.chat.*;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;

import java.util.*;

/** A private clock and a two-layer plate. See tools/observatory.cjs for the matching glyph grid. */
final class Observatory {
    private static final FontDescription FONT =
            new FontDescription.Resource(Moonlight.id("observatory"));
    private static final int CREAM = 0xfff0ce, GOLD = 0xf8ce81, ICE = 0xc7d9ef, JADE = 0xa6f3da;
    private static final String ALPHABET =
            "0123456789:./-?ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz_";

    private static String glyph(int n) {
        return String.valueOf((char) n);
    }

    private static String space(int amount) {
        if (Math.abs(amount) > 220)
            throw new IllegalArgumentException("Bad plate offset " + amount);
        return amount == 0 ? "" : glyph(0xe800 + amount);
    }

    private static MutableComponent ink(String s, int tint) {
        return Component.literal(s)
                .setStyle(Style.EMPTY.withoutShadow().withFont(FONT).withColor(tint));
    }

    private final ServerBossEvent clock =
            new ServerBossEvent(
                    UUID.randomUUID(),
                    Component.empty(),
                    BossEvent.BossBarColor.BLUE,
                    BossEvent.BossBarOverlay.PROGRESS);
    private long seconds = -1;
    private int hints = -1;

    void update(ServerPlayer player, Journey journey) {
        long elapsed = journey.duration(Journey.now()) / 1000;
        if (elapsed == seconds && journey.hints == hints) return;
        seconds = elapsed;
        hints = journey.hints;
        clock.setName(dial(seconds, hints));
        if (clock.getPlayers().isEmpty()) clock.addPlayer(player);
    }

    void remove() {
        clock.removeAllPlayers();
    }

    static Component dial(long seconds, int hints) {
        String time =
                String.format(
                        Locale.ROOT,
                        "%02d:%02d:%02d",
                        seconds / 3600,
                        seconds / 60 % 60,
                        seconds % 60);
        var b = new Strip();
        for (int i = 0; i < 3; i++) b.at(68 * i, glyph(0xe010 + i), 69, 0xffffff);
        b.digits(82, time, CREAM, 58);
        b.digits(177, Integer.toString(hints), JADE, 30);
        return b.finish(204);
    }

    /** Each strip is independently centered by the client. Offsets never depend on name width. */
    private static final class Strip {
        private int pen;
        private final MutableComponent value = Component.empty();

        void at(int x, String code, int width, int color) {
            value.append(ink(space(x - pen) + code, color));
            pen = x + width;
        }

        void digits(int middle, String text, int color, int available) {
            int step = Math.min(6, available / text.length());
            StringBuilder s = new StringBuilder();
            for (char ch : text.toCharArray())
                s.append(glyph(0xe030 + ch - '0')).append(space(step - 7));
            int width = step * text.length();
            at(middle - width / 2, s.toString(), width, color);
        }

        void field(int row, int x, String text, int tint, boolean centered) {
            StringBuilder s = new StringBuilder();
            int width = 0;
            for (char ch : text.toCharArray()) {
                int key = ALPHABET.indexOf(ch);
                if (key < 0 || (row >= 5 && key >= 15)) key = 14;
                int step = "ilIjtfr".indexOf(ch) >= 0 ? 2 : 3;
                s.append(glyph(0xe100 + 128 * row + key)).append(space(step - 4));
                width += step;
            }
            at((x - (centered ? width : 0)) / 2, s.toString(), width, tint);
        }

        void badge(int id, int x, int width, int color) {
            at(x / 2, glyph(0xe020 + id), width / 2 + 1, color);
        }

        void score(int row, Journey.Result result, int color) {
            field(row, 198, result.time(), color, true);
            field(row, 266, String.valueOf(result.hints()), color, true);
        }

        Component finish(int width) {
            return value.append(ink(space(width - pen), 0xffffff));
        }
    }

    static Component plate(boolean byHints) {
        var plate = new Strip();
        plate.at(-134, glyph(0xe015), 345, 0xffffff);
        for (int i = 0; i < 8; i++)
            plate.at((i % 4) * 19, glyph(0xe000 + (byHints ? 8 : 0) + i), 20, 0xffffff);
        return plate.finish(76);
    }

    static Component ledger(Standings.Board board, UUID viewer, Journey run) {
        Strip data = new Strip();
        if (board.rows().isEmpty()) data.badge(0, 100, 104, ICE);
        int row = 0;
        for (var line : board.rows()) {
            int color = line.id().equals(viewer) ? JADE : line.rank() == 1 ? GOLD : 0xedeff8;
            data.field(row, 30, Integer.toString(line.rank()), line.rank() <= 3 ? GOLD : ICE, true);
            String name = line.result().name();
            data.field(row, 54, name.substring(0, Math.min(16, name.length())), color, false);
            data.score(row, line.result(), color);
            row++;
        }
        var best = board.personal();
        if (best == null) data.badge(1, 70, 94, JADE);
        else {
            String rank = Integer.toString(best.rank()),
                    players = Integer.toString(board.players());
            if (rank.length() + players.length() <= 9) {
                int cursor = 64 + 6 * rank.length();
                data.field(5, 64, rank, JADE, false);
                data.badge(3, cursor, 10, JADE);
                data.field(5, cursor + 14, "/", ICE, false);
                data.field(5, cursor + 24, players, JADE, false);
                data.badge(4, cursor + 24 + 6 * players.length(), 10, JADE);
            } else {
                data.field(5, 64, rank, JADE, false);
                data.badge(3, 64 + 6 * rank.length(), 10, JADE);
            }
            data.score(5, best.result(), JADE);
            data.badge(5, 270 + 3 * Integer.toString(best.result().hints()).length(), 10, JADE);
        }
        if (run != null && run.finish != null) {
            if (run.partial) data.badge(2, 56, 100, ICE);
            data.score(6, run.finish, CREAM);
            data.badge(6, 270 + 3 * Integer.toString(run.finish.hints()).length(), 10, CREAM);
        } else data.badge(7, 106, 122, ICE);
        return data.finish(152);
    }
}
