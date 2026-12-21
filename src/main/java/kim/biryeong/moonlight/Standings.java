package kim.biryeong.moonlight;

import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;

/** One personal best per account for each sort order. Equal scores share a place. */
final class Standings {
    record Line(int rank, UUID id, Journey.Result result) {}

    record Board(List<Line> rows, Line personal, int players) {}

    static Board board(Map<UUID, Records.Save> saves, UUID viewer, boolean hintsFirst) {
        var order = hintsFirst ? Journey.Result.HINTS : Journey.Result.TIME;
        List<Line> list = new ArrayList<>();
        saves.forEach(
                (id, s) -> {
                    var best = hintsFirst ? s.bestHints : s.bestTime;
                    if (best != null) list.add(new Line(0, id, best));
                });
        list.sort(Comparator.comparing(Line::result, order).thenComparing(Line::id));
        int rank = 0;
        Line personal = null;
        List<Line> top = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            Line a = list.get(i);
            if (i == 0 || order.compare(a.result, list.get(i - 1).result) != 0) rank = i + 1;
            if (i < 5 || viewer.equals(a.id)) {
                var entry = new Line(rank, a.id, a.result);
                if (i < 5) top.add(entry);
                if (viewer.equals(a.id)) personal = entry;
            }
        }
        return new Board(List.copyOf(top), personal, list.size());
    }

    private static final Map<ServerPlayer, Reading> open = new HashMap<>();
    private static final int DISPLAY_TICKS = 600;

    private static final class Reading {
        final Map<UUID, Records.Save> saves;
        final Journey journey;
        boolean hintsFirst, shift;
        int left = DISPLAY_TICKS;

        Reading(Map<UUID, Records.Save> saves, Journey journey, boolean hintsFirst, boolean shift) {
            this.saves = saves;
            this.journey = journey;
            this.hintsFirst = hintsFirst;
            this.shift = shift;
        }
    }

    static boolean visible(ServerPlayer player) {
        return open.containsKey(player);
    }

    static boolean swap(ServerPlayer player) {
        Reading page = open.get(player);
        if (page == null) return false;
        show(player, page.saves, !page.hintsFirst, page.journey);
        return true;
    }

    static void show(
            ServerPlayer player, Map<UUID, Records.Save> saves, boolean hintsFirst, Journey run) {
        var saved = saves.get(player.getUUID());
        if (run == null && saved != null) run = saved.journey;
        var page = new Reading(saves, run, hintsFirst, player.getLastClientInput().shift());
        boolean change = open.put(player, page) != null;
        var scores = board(saves, player.getUUID(), hintsFirst);
        player.connection.send(
                new ClientboundSetTitlesAnimationPacket(change ? 0 : 5, DISPLAY_TICKS, 0));
        player.connection.send(
                new ClientboundSetSubtitleTextPacket(
                        Observatory.ledger(scores, player.getUUID(), run)));
        player.connection.send(new ClientboundSetTitleTextPacket(Observatory.plate(hintsFirst)));
    }

    static void dismiss(ServerPlayer player) {
        if (open.remove(player) != null)
            player.connection.send(new ClientboundClearTitlesPacket(true));
    }

    static void forget(ServerPlayer player) {
        open.remove(player);
    }

    static void clear() {
        open.clear();
    }

    static void tick() {
        for (var it = open.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            var p = entry.getKey();
            var page = entry.getValue();
            boolean shift = p.getLastClientInput().shift();
            if (--page.left <= 0 || (shift && !page.shift)) {
                it.remove();
                p.connection.send(new ClientboundClearTitlesPacket(true));
            }
            page.shift = shift;
        }
    }

    private Standings() {}
}
