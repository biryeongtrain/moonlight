package kim.biryeong.moonlight;

import com.google.gson.*;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** One durable file per UUID. Writes are serialized so a reconnect cannot overtake its save. */
final class Records implements AutoCloseable {
    static final class Save {
        int version = 3, slot, room = 1, completed = 0, hint;
        int[] devices = Puzzle.initial(1);
        int lantern, readMask;
        // 0.3 saves deserialize with their prism already installed.
        int socket = 1;
        Mount[] mounts = Mount.empty();
        boolean symbols, poolAwake;
        boolean inside, observing, stayInOwnRoom, paused;
        UUID followed;
        String dimension, mode;
        double x, y, z;
        float yaw, pitch, saturation;
        int food;
        // Old saves without a snapshot fall back to the original game mode.
        Boolean returnMayFly, returnFlying;
        Journey journey = new Journey();
        Journey.Result bestTime, bestHints;

        // Only a contiguous, finished run unlocks other players' solutions.
        // Neither a personal best nor the furthest room proves that for this attempt.
        boolean canWatch() {
            return room == 11
                    && completed == 11
                    && journey.cleared == 11
                    && !journey.partial
                    && journey.finish != null;
        }

        void pause(long now) {
            journey.pause(now);
            paused = true;
            observing = stayInOwnRoom = false;
            followed = null;
        }

        boolean reconcileGallery(long now) {
            if (canWatch() || (!observing && !stayInOwnRoom && followed == null)) return false;
            pause(now);
            return true;
        }

        void observe(UUID target, boolean stay, long now) {
            if (!canWatch()) throw new IllegalStateException("Full clear required");
            paused = false;
            journey.pause(now);
            observing = true;
            stayInOwnRoom = stay;
            followed = target;
        }

        void resume() {
            paused = observing = stayInOwnRoom = false;
            followed = null;
            if (completed != 11) return;
            completed = 0;
            journey = new Journey();
            poolAwake = false;
            room = 1;
            devices = Puzzle.initial(1);
            socket = 0;
            mounts = Mount.empty();
            hint = lantern = readMask = 0;
        }

        void cleared(String name, long now) {
            journey.clear(name, room, now);
            completed = Math.max(completed, room);
            Journey.Result end = journey.finish;
            if (end == null || journey.partial) return;
            if (bestTime == null || Journey.Result.TIME.compare(end, bestTime) < 0) bestTime = end;
            if (bestHints == null || Journey.Result.HINTS.compare(end, bestHints) < 0)
                bestHints = end;
        }

        int nextHint() {
            int index = Math.floorMod(hint, 3);
            hint = (index + 1) % 3;
            journey.hints++;
            return index;
        }

        void rememberFlight(net.minecraft.world.entity.player.Abilities abilities) {
            returnMayFly = abilities.mayfly;
            returnFlying = abilities.flying;
        }

        void restoreFlight(net.minecraft.world.entity.player.Abilities abilities) {
            var prior =
                    net.minecraft.world.level.GameType.byName(
                            mode, net.minecraft.world.level.GameType.SURVIVAL);
            abilities.mayfly =
                    returnMayFly != null
                            ? returnMayFly
                            : (prior.isCreative()
                                    || prior == net.minecraft.world.level.GameType.SPECTATOR);
            abilities.flying =
                    abilities.mayfly
                            && (returnFlying != null
                                    ? returnFlying
                                    : prior == net.minecraft.world.level.GameType.SPECTATOR);
        }

        void remember(ServerPlayer p) {
            dimension = p.level().dimension().identifier().toString();
            x = p.getX();
            y = p.getY();
            z = p.getZ();
            yaw = p.getYRot();
            pitch = p.getXRot();
            rememberFlight(p.getAbilities());
            mode = p.gameMode.getGameModeForPlayer().getName();
            food = p.getFoodData().getFoodLevel();
            saturation = p.getFoodData().getSaturationLevel();
            inside = true;
        }
    }

    // Room 5 used to have a third, empty wall. Keep every other dial and free pose.
    static void migratePool(Save save) {
        if (save == null || save.room != 5 || save.devices == null || save.devices.length != 4)
            return;
        for (int i = 0; i < 3; i++) if (save.devices[i] == 2) save.devices[i] = 0;
    }

    private final Gson gson = new Gson();
    private final Path folder;
    private final Map<UUID, Save> data = new HashMap<>();
    private final ExecutorService io =
            Executors.newSingleThreadExecutor(
                    Thread.ofPlatform().name("Moonlight saves").factory());
    private int next = 1;

    Records(MinecraftServer server) {
        folder = server.getWorldPath(LevelResource.ROOT).resolve("moonlight");
        try {
            Files.createDirectories(folder);
            Set<Integer> occupied = new HashSet<>();
            try (var files = Files.newDirectoryStream(folder, "*.json")) {
                for (var f : files) {
                    Save a = gson.fromJson(Files.readString(f), Save.class);
                    migratePool(a);
                    if (a == null
                            || a.slot < 1
                            || !occupied.add(a.slot)
                            || a.version != 3
                            || a.socket < 0
                            || a.socket >= FloorPlan.SOCKETS.length
                            || !Mount.valid(a.room, a.mounts)
                            || !Puzzle.valid(a.room, a.devices))
                        throw new IOException("Invalid or duplicate moonlight record " + f);
                    data.put(UUID.fromString(f.getFileName().toString().replace(".json", "")), a);
                    next = Math.max(next, a.slot + 1);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    Map<UUID, Save> players() {
        return Collections.unmodifiableMap(data);
    }

    Save find(UUID id) {
        return data.get(id);
    }

    Save allocate(UUID id) {
        return data.computeIfAbsent(
                id,
                k -> {
                    var a = new Save();
                    a.slot = next++;
                    return a;
                });
    }

    CompletableFuture<Void> save(UUID id, Save a) {
        a.journey.checkpoint(Journey.now());
        String json = gson.toJson(a);
        return CompletableFuture.runAsync(
                        () -> {
                            Path p = folder.resolve(id + ".json"),
                                    part = folder.resolve(id + ".tmp");
                            try {
                                Files.writeString(part, json);
                                try {
                                    Files.move(
                                            part,
                                            p,
                                            StandardCopyOption.ATOMIC_MOVE,
                                            StandardCopyOption.REPLACE_EXISTING);
                                } catch (AtomicMoveNotSupportedException e) {
                                    Files.move(part, p, StandardCopyOption.REPLACE_EXISTING);
                                }
                            } catch (IOException e) {
                                throw new UncheckedIOException(e);
                            }
                        },
                        io)
                .whenComplete(
                        (v, e) -> {
                            if (e != null) Moonlight.LOG.error("Save failed for {}", id, e);
                        });
    }

    public void close() {
        io.close();
    }
}
