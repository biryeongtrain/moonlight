package kim.biryeong.moonlight;

import java.util.Comparator;
import java.util.Locale;

/** Only the accumulated duration is saved. A monotonic timestamp belongs to one connection. */
final class Journey {
    record Result(String name, long millis, int hints) {
        static final Comparator<Result> TIME =
                Comparator.comparingLong(Result::millis).thenComparingInt(Result::hints);
        static final Comparator<Result> HINTS =
                Comparator.comparingInt(Result::hints).thenComparingLong(Result::millis);

        String time() {
            return String.format(
                    Locale.ROOT,
                    "%02d:%02d:%02d.%03d",
                    millis / 3600000,
                    millis / 60000 % 60,
                    millis / 1000 % 60,
                    millis % 1000);
        }
    }

    long elapsed;
    int hints, cleared;
    boolean partial;
    Result finish;
    private transient long anchor;
    private transient boolean running;

    static long now() {
        return System.nanoTime() / 1_000_000L;
    }

    void enter(int room, long now) {
        if (finish != null) return;
        // A returning player can still be standing at the previous open door.
        if (room != cleared + 1 && room != cleared) partial = true;
        if (!running) {
            anchor = now;
            running = true;
        }
    }

    long duration(long now) {
        return elapsed + (running ? Math.max(0, now - anchor) : 0L);
    }

    void checkpoint(long now) {
        if (running) {
            elapsed = duration(now);
            anchor = now;
        }
    }

    void pause(long now) {
        checkpoint(now);
        running = false;
    }

    void clear(String name, int room, long now) {
        if (finish != null || room == cleared) return;
        if (room != cleared + 1) partial = true;
        cleared = room;
        if (room == 11) {
            pause(now);
            finish = new Result(name, elapsed, hints);
        }
    }
}
