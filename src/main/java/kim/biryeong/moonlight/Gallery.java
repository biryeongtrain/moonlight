package kim.biryeong.moonlight;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * A spectator owns a paused save, never the watched puzzle. Only live stages get a subscription.
 */
final class Gallery {
    final Round seat;
    private Round subject;
    private Stage bound;
    private boolean positioned;
    private net.minecraft.network.chat.Component caption;
    private Stage lastStage;
    private int seenRoom;
    private boolean wasBoard;

    Gallery(Round seat) {
        if (!seat.save.canWatch()) throw new IllegalStateException("Full clear required");
        this.seat = seat;
    }

    static boolean available(Round game) {
        return game != null
                && game.gallery == null
                && !game.save.paused
                && !game.closing
                && game.current != null
                && game.stage != null
                && game.player.level() == game.level
                && !game.player.hasDisconnected()
                && game.player.isAlive()
                && game.save.journey.finish == null;
    }

    static List<Round> choices(Collection<Round> games, Round self) {
        if (self == null || !self.save.canWatch()) return List.of();
        return games.stream()
                .filter(r -> r != self && available(r))
                .sorted(
                        Comparator.comparing(
                                r -> r.player.getPlainTextName(), String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    static <T> T cycle(List<T> values, T selected, int direction) {
        if (values.isEmpty()) return null;
        int index = selected == null ? -1 : values.indexOf(selected);
        if (index < 0) return values.get(direction < 0 ? values.size() - 1 : 0);
        return values.get(Math.floorMod(index + direction, values.size()));
    }

    void select(Round next, boolean stay) {
        seat.save.observe(next == null ? null : next.owner, stay, Journey.now());
        seat.persist();
        caption = null;
        positioned = false;
    }

    private void disconnect() {
        if (bound != null) bound.unwatch(seat.player);
        bound = null;
        subject = null;
        positioned = false;
    }

    void close() {
        disconnect();
    }

    void center() {
        Round location = subject != null ? subject : seat;
        if (location.current == null) return;
        Vec3 o = Vault.origin(location.current.base);
        var p = seat.player;
        if (p.getCamera() != p) p.setCamera(p);
        p.setGameMode(GameType.SPECTATOR);
        if (subject == null)
            p.teleportTo(seat.level, o.x + 4.5, o.y + 4.3, o.z + 10.7, Set.of(), 157, 15, true);
        else p.teleportTo(seat.level, o.x + 8.3, o.y + 5.5, o.z + 11.65, Set.of(), 133, 15, true);
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
        positioned = true;
    }

    void tick(Map<UUID, Round> games) {
        var save = seat.save;
        if (!save.canWatch()) {
            seat.pause();
            return;
        }
        Round next = null;
        if (!save.stayInOwnRoom) {
            if (save.followed != null) next = games.get(save.followed);
            if (!available(next)) {
                if (subject == null && positioned && seat.now % 10 != 0) next = null;
                else
                    next =
                            games.values().stream()
                                    .filter(Gallery::available)
                                    .findFirst()
                                    .orElse(null);
            }
        }
        if (next != null) {
            if (subject != next || bound != next.stage) {
                disconnect();
                seat.releaseRooms();
                subject = next;
                if (!next.owner.equals(save.followed)) {
                    save.followed = next.owner;
                    seat.persist();
                }
                center();
                bound = next.stage;
                bound.watch(seat.player);
            }
        } else {
            if (bound != null) {
                disconnect();
                if (save.followed != null) {
                    save.followed = null;
                    seat.persist();
                }
            }
            if (seat.current == null) {
                if (seat.waiting == null) seat.travel(seat.room());
                if (!seat.ready) return;
                seat.arrive();
            }
        }
        Round active = subject == null ? seat : subject;
        ServerPlayer p = seat.player;
        var at = p.position().subtract(Vault.origin(active.current.base));
        if (!positioned
                || !p.isSpectator()
                || p.getCamera() != p
                || p.level() != seat.level
                || Math.abs(at.x) > 12.1
                || at.z < -10.65
                || at.z > 12.8
                || at.y < 0
                || at.y > 11.4) center();
        if (subject == null && !seat.save.symbols && seat.lab != null) seat.stage.traceLights();
        int number = active.room();
        boolean board = Standings.visible(p);
        if (caption == null
                || seenRoom != number
                || board != wasBoard
                || lastStage != active.stage) {
            seenRoom = number;
            wasBoard = board;
            lastStage = active.stage;
            String message =
                    board
                            ? ""
                            : subject != null
                                    ? "관전  ·  "
                                            + subject.player.getPlainTextName()
                                            + "  /관전 다음  /월광"
                                    : save.stayInOwnRoom
                                            ? "나의 천문대   ·   /관전   /월광"
                                            : "관전 대기   ·   /관전 목록   /월광";
            caption = Guide.render(new Guide.View(number, -1, message, 0));
            p.sendOverlayMessage(caption);
        } else if (seat.now % 20 == 0) p.sendOverlayMessage(caption);
        seat.updateClock(active.save.journey);
    }
}
