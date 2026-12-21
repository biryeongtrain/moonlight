package kim.biryeong.moonlight;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.level.Level;

import org.slf4j.*;

import java.util.*;

public final class Moonlight implements ModInitializer {
    public static final String MOD_ID = "moonlight";
    static final Logger LOG = LoggerFactory.getLogger(MOD_ID);
    public static final ResourceKey<Level> WORLD =
            ResourceKey.create(Registries.DIMENSION, id("observatory"));

    static Identifier id(String s) {
        return Identifier.fromNamespaceAndPath(MOD_ID, s);
    }

    public static boolean swap(ServerPlayer player) {
        if (Standings.visible(player)) return Standings.swap(player);
        if (player.level().dimension() != WORLD) return false;
        Round game = games.get(player.getUUID());
        if (game == null || game.player != player) return false;
        game.hand();
        return true;
    }

    private static final Map<UUID, Round> games = new LinkedHashMap<>();
    private Records store;
    private int head;
    private static final boolean QA = Boolean.getBoolean("moonlight.qa");
    private long start;
    private final long[] times = new long[100];
    private int ticks;
    private final Map<ServerPlayer, Sonata> music = new HashMap<>();
    private final Map<ServerPlayer, Primer> priming = new HashMap<>();

    private void release(ServerPlayer p) {
        Primer a = priming.remove(p);
        if (a != null) a.close();
    }

    private void join(ServerPlayer p) {
        if (observing(p)
                || (games.containsKey(p.getUUID()) && games.get(p.getUUID()).save.paused)) {
            Round last = games.remove(p.getUUID());
            last.close();
            last.save.resume();
            last.persist();
        }
        if (games.containsKey(p.getUUID())) {
            games.get(p.getUUID()).notice("이미 당신의 달이 떠 있어요.");
            return;
        }
        var level = p.level().getServer().getLevel(WORLD);
        if (level == null) {
            p.sendSystemMessage(Component.literal("아직 천문대의 문이 열리지 않았어요."));
            return;
        }
        Standings.dismiss(p);
        games.put(p.getUUID(), new Round(p, store, store.allocate(p.getUUID()), level));
    }

    private void disconnect(ServerPlayer p) {
        music.remove(p);
        Standings.forget(p);
        Round game = games.remove(p.getUUID());
        if (game != null) game.close();
    }

    private int run(ServerPlayer p, String action) {
        Round g = games.get(p.getUUID());
        switch (action) {
            case "입장" -> join(p);
            case "순위" -> Standings.show(p, store.players(), false, null);
            case "도움" ->
                    p.sendSystemMessage(
                            Component.literal(
                                            "월광  ◇  /월광 입장 · 비행 · 취소 · 초기화 · 복귀 · 도형 · 나가기\n"
                                                + "/힌트  쪽지 열기  ·  /순위  완주 기록  ·  /관전 목록  이름 선택\n"
                                                + "점프 두 번으로 비행 전환 · 점프 상승 · 웅크리기 하강\n"
                                                + "삼각 유리만 F 집기 · 바닥에 F 놓기 · Shift+F 시선 회전 후 F 확정\n"
                                                + "웅크려 미세 조절 · 우클릭 눈금 · /월광 각도 <가로> <세로>")
                                    .withColor(0xffdc97));
            default -> {
                if (g == null) {
                    p.sendOverlayMessage(Component.literal("/월광 입장"));
                    return 0;
                }
                switch (action) {
                    case "나가기" -> {
                        return leave(g);
                    }
                    case "비행" -> g.toggleFlight();
                    case "도형" -> g.symbols();
                    case "취소" -> g.undo();
                    case "초기화" -> g.reset();
                    case "복귀" -> {
                        if (g.gallery != null || g.current != null) g.home();
                    }
                }
            }
        }
        return 1;
    }

    @Override
    public void onInitialize() {
        Vault.register();
        PolymerResourcePackUtils.addModAssets(MOD_ID);
        PolymerResourcePackUtils.RESOURCE_PACK_CREATION_EVENT.register(
                builder -> builder.addPreFinishTask(MoonShadows::install));
        ServerLifecycleEvents.SERVER_STARTED.register(
                s -> {
                    store = new Records(s);
                    Vault.prepare();
                    Stage.prepare();
                    for (int i = 1; i <= 11; i++)
                        new LightLab(
                                i,
                                Puzzle.initial(i),
                                net.minecraft.world.phys.Vec3.ZERO,
                                qfx.OpticalTerrain.EMPTY);
                });
        ServerLifecycleEvents.SERVER_STOPPING.register(
                s -> {
                    for (var g : games.values()) g.close();
                    games.clear();
                    Standings.clear();
                    priming.values().forEach(Primer::close);
                    priming.clear();
                    music.clear();
                    if (store != null) store.close();
                    store = null;
                });
        ServerPlayConnectionEvents.JOIN.register(
                (h, sender, s) -> {
                    var record = store.find(h.player.getUUID());
                    if ((record == null || !record.symbols)
                            && Boolean.parseBoolean(
                                    System.getProperty("moonlight.preload", "true")))
                        priming.put(h.player, new Primer(h.player));
                    // Only a new connection starts a session. Leaving in-game stays effective.
                    join(h.player);
                });
        ServerPlayConnectionEvents.DISCONNECT.register(
                (h, s) -> {
                    release(h.player);
                    disconnect(h.player);
                });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, d, v) -> e.level().dimension() != WORLD);
        UseBlockCallback.EVENT.register(
                (p, w, hand, hit) -> {
                    if (w.dimension() != WORLD) return InteractionResult.PASS;
                    var g = games.get(p.getUUID());
                    if (hand == InteractionHand.MAIN_HAND
                            && g != null
                            && g.use(hit, p.isShiftKeyDown()))
                        return InteractionResult.SUCCESS_SERVER;
                    return InteractionResult.FAIL;
                });
        AttackBlockCallback.EVENT.register(
                (p, w, h, pos, d) ->
                        w.dimension() == WORLD ? InteractionResult.FAIL : InteractionResult.PASS);
        UseItemCallback.EVENT.register(
                (p, w, h) ->
                        w.dimension() == WORLD ? InteractionResult.FAIL : InteractionResult.PASS);
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, access, env) -> register(dispatcher));
        if (QA) ServerTickEvents.START_SERVER_TICK.register(s -> start = System.nanoTime());
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
    }

    private void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
                Commands.literal("힌트")
                        .executes(
                                c -> {
                                    var p = c.getSource().getPlayerOrException();
                                    var round = games.get(p.getUUID());
                                    if (round == null || !round.hint()) {
                                        String unavailable = "아직 펼칠 수 있는 쪽지가 없어요.";
                                        if (round == null)
                                            p.sendOverlayMessage(Component.literal(unavailable));
                                        else if (round.gallery != null)
                                            p.sendSystemMessage(
                                                    Component.literal(unavailable)
                                                            .withColor(0xffdf9b));
                                        else round.notice(unavailable);
                                        return 0;
                                    }
                                    return 1;
                                }));
        var board =
                Commands.literal("순위")
                        .executes(c -> run(c.getSource().getPlayerOrException(), "순위"));
        board.then(
                Commands.literal("시간")
                        .executes(c -> run(c.getSource().getPlayerOrException(), "순위")));
        board.then(
                Commands.literal("힌트")
                        .executes(
                                c -> {
                                    Standings.show(
                                            c.getSource().getPlayerOrException(),
                                            store.players(),
                                            true,
                                            null);
                                    return 1;
                                }));
        board.then(
                Commands.literal("닫기")
                        .executes(
                                c -> {
                                    Standings.dismiss(c.getSource().getPlayerOrException());
                                    return 1;
                                }));
        dispatcher.register(board);
        dispatcher.register(watchCommand());
        for (String root : List.of("월광", "moonlight")) {
            var tree =
                    Commands.literal(root)
                            .executes(c -> run(c.getSource().getPlayerOrException(), "입장"));
            for (String command :
                    List.of(
                            "입장", "도움", "비행", "fly", "나가기", "순위", "취소", "초기화", "복귀", "도형", "start",
                            "leave")) {
                String action =
                        switch (command) {
                            case "start" -> "입장";
                            case "fly" -> "비행";
                            case "leave" -> "나가기";
                            default -> command;
                        };
                tree.then(
                        Commands.literal(command)
                                .executes(c -> run(c.getSource().getPlayerOrException(), action)));
            }
            tree.then(
                    Commands.literal("각도")
                            .then(
                                    Commands.argument(
                                                    "yaw",
                                                    com.mojang.brigadier.arguments
                                                            .DoubleArgumentType.doubleArg(
                                                            -180, 180))
                                            .then(
                                                    Commands.argument(
                                                                    "pitch",
                                                                    com.mojang.brigadier.arguments
                                                                            .DoubleArgumentType
                                                                            .doubleArg(-90, 90))
                                                            .executes(
                                                                    c -> {
                                                                        Round g =
                                                                                games.get(
                                                                                        c.getSource()
                                                                                                .getPlayerOrException()
                                                                                                .getUUID());
                                                                        if (g == null) return 0;
                                                                        g.degrees(
                                                                                c.getArgument(
                                                                                        "yaw",
                                                                                        Double
                                                                                                .class),
                                                                                c.getArgument(
                                                                                        "pitch",
                                                                                        Double
                                                                                                .class));
                                                                        return 1;
                                                                    }))));
            tree.then(watchCommand());
            dispatcher.register(tree);
        }
        java.util.function.Predicate<CommandSourceStack> operators =
                Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);
        var admin = Commands.literal("월광관리").requires(operators);
        for (String action : List.of("입장", "복귀", "나가기")) {
            var target =
                    Commands.argument("대상", EntityArgument.player())
                            .executes(c -> run(EntityArgument.getPlayer(c, "대상"), action));
            admin.then(Commands.literal(action).then(target));
        }
        dispatcher.register(admin);
        if (QA) {
            var action =
                    Commands.argument("action", StringArgumentType.greedyString())
                            .executes(this::qa);
            dispatcher.register(
                    Commands.literal("moonqa")
                            .requires(operators)
                            .then(
                                    Commands.argument("name", StringArgumentType.word())
                                            .then(action)));
        }
    }

    public static boolean observing(ServerPlayer p) {
        Round r = games.get(p.getUUID());
        return r != null && r.player == p && r.gallery != null;
    }

    private int leave(Round game) {
        if (game.save.canWatch()) return observe(game.player, "");
        game.pause();
        return 1;
    }

    private int observe(ServerPlayer p, String request) {
        Round own = games.get(p.getUUID());
        if (own == null) return 0;
        if (!own.save.canWatch()) {
            own.notice("열한 방을 모두 지나야 관전할 수 있어요.");
            return 0;
        }
        var options = Gallery.choices(games.values(), own);
        if (request.equals("목록")) {
            p.sendSystemMessage(
                    Component.literal(
                                    options.isEmpty()
                                            ? "지금은 다른 창에 불이 켜져 있지 않아요."
                                            : "관전할 이름을 선택하세요.")
                            .withColor(0xffdf9b));
            for (var other : options) {
                String name = other.player.getPlainTextName();
                p.sendSystemMessage(
                        Component.literal(
                                        "  ✧   "
                                                + name
                                                + "    ·    "
                                                + other.room()
                                                + "   "
                                                + Puzzle.NAMES[other.room()])
                                .withStyle(
                                        s ->
                                                s.withColor(0xcde4ff)
                                                        .withClickEvent(
                                                                new net.minecraft.network.chat
                                                                        .ClickEvent.RunCommand(
                                                                        "/관전 " + name))));
            }
            return 1;
        }
        boolean stay = request.equals("종료");
        if (stay && own.gallery == null) return 0;
        Round target = null;
        if (!stay) {
            if (request.isBlank() || request.equals("다음") || request.equals("이전")) {
                Round prior =
                        request.isBlank() || own.save.followed == null
                                ? null
                                : games.get(own.save.followed);
                target = Gallery.cycle(options, prior, request.equals("이전") ? -1 : 1);
            } else {
                target =
                        options.stream()
                                .filter(g -> g.player.getPlainTextName().equalsIgnoreCase(request))
                                .findFirst()
                                .orElse(null);
                if (target == null) {
                    p.sendSystemMessage(
                            Component.literal("지금 관전할 수 없는 이름이에요.   /관전 목록").withColor(0xffdf9b));
                    return 0;
                }
            }
        }
        own.watch(target, stay);
        return 1;
    }

    private com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> watchCommand() {
        return Commands.literal("관전")
                .executes(c -> observe(c.getSource().getPlayerOrException(), ""))
                .then(
                        Commands.argument("player", StringArgumentType.greedyString())
                                .suggests(
                                        (context, builder) -> {
                                            var p = context.getSource().getPlayerOrException();
                                            if (!games.containsKey(p.getUUID())
                                                    || !games.get(p.getUUID()).save.canWatch())
                                                return builder.buildFuture();
                                            var names =
                                                    new ArrayList<>(
                                                            List.of("목록", "다음", "이전", "종료"));
                                            for (Round r :
                                                    Gallery.choices(
                                                            games.values(), games.get(p.getUUID())))
                                                names.add(r.player.getPlainTextName());
                                            return net.minecraft.commands.SharedSuggestionProvider
                                                    .suggest(names, builder);
                                        })
                                .executes(
                                        c ->
                                                observe(
                                                        c.getSource().getPlayerOrException(),
                                                        StringArgumentType.getString(
                                                                c, "player"))));
    }

    /** Diagnostics for an isolated dedicated server started with -Dmoonlight.qa=true. */
    private int qa(CommandContext<CommandSourceStack> context) {
        var source = context.getSource();
        if (source.getEntity() != null) return 0;
        var players = source.getServer().getPlayerList();
        var p = players.getPlayerByName(StringArgumentType.getString(context, "name"));
        if (p == null) return 0;
        String op = StringArgumentType.getString(context, "action");
        if (op.equals("start")) return run(p, "입장");
        Round g = games.get(p.getUUID());
        if (g == null) return 0;
        if (g.gallery != null && op.equals("state")) {
            LOG.info(
                    "MOON_WATCH {} room={} target={} mode={} world={} tracks={} hints={} millis={}",
                    p.getPlainTextName(),
                    g.room(),
                    g.save.followed,
                    p.gameMode(),
                    p.level().dimension().identifier(),
                    qfx.Qfx.effects().stats(p).activeTracks(),
                    g.save.journey.hints,
                    g.save.journey.elapsed);
            return 1;
        }
        if (g.gallery != null && !op.equals("leave")) return 0;
        switch (op) {
            case "leave" -> {
                return run(p, "나가기");
            }
            case "undo" -> g.undo();
            case "reset" -> g.reset();
            case "home" -> {
                if (g.current != null) g.home();
            }
            case "walk" -> {
                if (g.opened && g.current != null) {
                    var o = Vault.origin(g.current.base);
                    p.teleportTo(o.x, o.y, o.z - 10.4);
                }
            }
            case "state" -> {}
            default -> {
                String[] tokens = op.split(" ");
                if (tokens.length != 2) return 0;
                int n;
                try {
                    n = Integer.parseInt(tokens[1]);
                } catch (NumberFormatException ignored) {
                    return 0;
                }
                if (tokens[0].equals("turn") && n != 0 && n >= -7 && n <= 7)
                    g.turn(Math.abs(n) - 1, Integer.signum(n));
                else if (tokens[0].equals("room") && n >= 1 && n <= 11) g.travel(n);
                else return 0;
            }
        }
        LightLab l = g.lab;
        if (l != null && g.current != null)
            LOG.info(
                    "MOON_QA {} {} r={} base={} d={} active={} split={} reveal={} win={} open={}"
                            + " waiting={} mask={} hits={} segments={} blocked={} ink={} lamp={}"
                            + " mode={} prism={} held={} lifted={} tune={} mayFly={} flying={}"
                            + " poses={}",
                    p.getScoreboardName(),
                    op,
                    g.room(),
                    g.current.base,
                    Arrays.toString(g.save.devices),
                    l.active,
                    l.split,
                    l.revealed,
                    l.win,
                    g.opened,
                    g.waiting != null,
                    Arrays.toString(l.masks),
                    Arrays.toString(l.received),
                    l.bench.paths().segments().size(),
                    l.blocked,
                    g.reading,
                    g.lantern,
                    g.save.symbols,
                    g.save.socket,
                    g.carrying,
                    g.lifted,
                    g.tuning,
                    p.getAbilities().mayfly,
                    p.getAbilities().flying,
                    new com.google.gson.Gson().toJson(g.save.mounts));
        return 1;
    }

    private void tick(MinecraftServer server) {
        Standings.tick();
        if (!priming.isEmpty()) priming.entrySet().removeIf(entry -> entry.getValue().done());
        if (!games.isEmpty()) {
            List<Round> all = List.copyOf(games.values());
            long deadline = System.nanoTime() + 1_500_000;
            for (int i = 0; i < all.size() && System.nanoTime() < deadline; i++)
                all.get((i + head) % all.size()).build(deadline, Math.max(1, 1024 / all.size()));
            head = (head + 1) % all.size();
            for (var g : all) {
                if (g.current == null && priming.containsKey(g.player) && ++g.loadingTicks < 65)
                    continue;
                release(g.player);
                g.tick(games);
                if (g.player.level() == g.level) {
                    long now = Journey.now();
                    music.computeIfAbsent(g.player, ignored -> new Sonata(now)).tick(g.player, now);
                }
                g.displayGuide();
                if (g.closing) leave(g);
            }
        }
        if (QA) {
            times[ticks++ % times.length] = System.nanoTime() - start;
            if (ticks % 100 == 0) {
                long[] recent = times.clone();
                Arrays.sort(recent);
                LOG.info(
                        "MOON_TICK {} n={} p50={} p95={} p99={} max={} ns over50={}",
                        System.currentTimeMillis(),
                        games.size(),
                        recent[49],
                        recent[94],
                        recent[98],
                        recent[99],
                        Arrays.stream(recent).filter(t -> t >= 50_000_000).count());
            }
        }
    }
}
