package kim.biryeong.moonlight;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

import qfx.*;

import java.util.*;
import java.util.concurrent.CompletableFuture;

final class Round {
    final ServerPlayer player;
    final Records store;
    final Records.Save save;
    final ServerLevel level;
    final UUID owner;

    record Move(int[] devices, int socket, Mount[] mounts) {}

    int lifted = -1, tuning = -1;

    private final Guide guide = new Guide();
    private String focusLine = "";
    private final Observatory hud = new Observatory();
    final Deque<Move> undo = new ArrayDeque<>();
    boolean carrying;
    Vec3 lastGlass;
    Vault current, waiting, prefetch;
    int destination;
    boolean ready, prefetched, opened, closing;
    Gallery gallery;
    Stage stage;
    LightLab lab;
    OpticalTerrain terrain;
    long revision;
    int holdUntil, inkTicks;
    int enterAfter, nextBuild, loadingTicks;
    int now, stable, actionAfter, muteUntil, resetUntil, lantern, reading, backRay = -1;
    CompletableFuture<Void> barrier;

    Round(ServerPlayer player, Records store, Records.Save save, ServerLevel level) {
        this.player = player;
        this.store = store;
        this.save = save;
        this.level = level;
        owner = player.getUUID();
        if (!save.inside) {
            save.remember(player);
            barrier = persist();
        }
        if (save.reconcileGallery(Journey.now())) {
            // Old releases saved unfinished spectators at another player's coordinates.
            // Move them home before primer/loading ticks or any guest subscriptions.
            if (player.getCamera() != player) player.setCamera(player);
            player.setGameMode(GameType.ADVENTURE);
            var o = Vault.origin(Vault.position(save.slot, save.room));
            player.teleportTo(level, o.x, o.y + 3.04, o.z + 11.93, Set.of(), 180, 11, true);
            barrier = persist();
        }
        if (save.observing) {
            gallery = new Gallery(this);
            return;
        }
        travel(save.room);
        if (!save.paused && room() < 11)
            prefetch = new Vault(level, Vault.position(save.slot, room() + 1), room() + 1);
        if (!save.symbols && player.getPostEffects().isEmpty()) {
            // Build the entrance and neighbouring shell before the client starts tracking the
            // chunks.
            Stage.title(player);
            enterAfter = 20;
        }
    }

    CompletableFuture<Void> persist() {
        return store.save(owner, save);
    }

    int room() {
        return save.room;
    }

    void notice(String msg) {
        guide.notice(msg, now);
        muteUntil = now + 60;
    }

    void tone(SoundEvent sound, float pitch) {
        level.playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, .46f, pitch);
    }

    void travel(int n) {
        if (n < 1 || n > 11 || waiting != null) return;
        destination = n;
        if (prefetch != null && prefetch.room == n) {
            waiting = prefetch;
            ready = prefetched;
            prefetch = null;
            prefetched = false;
        } else {
            waiting = new Vault(level, Vault.position(save.slot, n), n);
            ready = false;
        }
        if (!ready) notice("월광   ·   달빛이 창가에 닿을 때까지 잠시만요.");
    }

    void build(long deadline, int budget) {
        if (waiting != null && !ready) ready = waiting.build(deadline, budget);
        else if (prefetch != null && !prefetched && now >= nextBuild)
            prefetched = prefetch.build(deadline, current == null ? budget : Math.min(budget, 192));
    }

    void arrive() {
        long t = System.nanoTime();
        dropStage();
        if (save.room != destination) {
            save.poolAwake = false;
            save.room = destination;
            save.devices = Puzzle.initial(destination);
            save.socket = 0;
            save.mounts = Mount.empty();
            save.hint = save.lantern = 0;
        }
        undo.clear();
        current = waiting;
        waiting = null;
        ready = false;
        cancelTool();
        lastGlass = null;
        opened = false;
        reading = inkTicks = 0;
        lantern = save.lantern;
        backRay = -1;
        resetUntil = 0;
        if (gallery == null) home();
        else gallery.center();
        long u = System.nanoTime();
        terrain = OpticalTerrain.loaded(level);
        current.gate(false);
        stable = now + 8;
        actionAfter = now + 4;
        stage = new Stage(this, current, save.symbols);
        long v = System.nanoTime();
        refresh();
        if (Boolean.getBoolean("moonlight.qa"))
            Moonlight.LOG.info(
                    "MOON_TIME room={} teleport={} stage={} refresh={} us utc={}",
                    room(),
                    (u - t) / 1000,
                    (v - u) / 1000,
                    (System.nanoTime() - v) / 1000,
                    System.currentTimeMillis());
        if (gallery != null) {
            if (save.completed >= room()) {
                current.gate(true);
                stage.complete(lab);
            }
            return;
        }
        if (!save.paused) save.journey.enter(room(), Journey.now());
        hud.update(player, save.journey);
        persist();
        guide.enter();
        focusLine = "";
        muteUntil = now;
        nextBuild = now + 24;
        if (prefetch != null && prefetch.room != room() + 1) {
            prefetch.release();
            prefetch = null;
            prefetched = false;
        }
        if (!save.paused && room() < 11 && prefetch == null)
            prefetch = new Vault(level, Vault.position(save.slot, room() + 1), room() + 1);
    }

    String prompt() {
        if (save.paused)
            return save.completed == 11 ? "나의 천문대   ·   /월광 새 도전" : "잠시 쉬어 가요   ·   /월광 이어하기";
        if (carrying) return "바닥에 F 놓기   ·   Shift 미세 배치";
        if (opened)
            return room() == 11
                    ? (save.canWatch() ? "답장을 품고   ·   관전하기" : "나의 천문대로")
                    : "다음 밤으로   ›";
        return focusLine.isEmpty() ? "/월광 도움    ·    /힌트    ·    /순위" : focusLine;
    }

    void displayGuide() {
        if (gallery == null && current != null && !closing) guide.update(this);
    }

    void updateClock(Journey run) {
        hud.update(player, run);
    }

    void pause() {
        Standings.dismiss(player);
        save.pause(Journey.now());
        closing = false;
        if (gallery != null) {
            gallery.close();
            gallery = null;
            if (current == null && waiting == null) travel(room());
        }
        if (prefetch != null) {
            prefetch.release();
            prefetch = null;
        }
        if (waiting != null && current != null) {
            waiting.release();
            waiting = null;
            ready = false;
        }
        boolean moving = carrying || tuning >= 0;
        cancelTool();
        guide.enter();
        if (current != null) {
            home();
            if (moving) refresh();
        }
        persist();
    }

    void watch(Round target, boolean stay) {
        if (!save.canWatch()) {
            pause();
            return;
        }
        Standings.dismiss(player);
        if (gallery == null) {
            guide.close(player);
            guide.fold();
            cancelTool();
            undo.clear();
            closing = false;
            barrier = null;
            gallery = new Gallery(this);
            if (waiting != null) {
                waiting.release();
                waiting = null;
                ready = false;
            }
            if (prefetch != null) {
                prefetch.release();
                prefetch = null;
            }
            if (current != null && target == null) {
                refresh();
                if (opened) stage.complete(lab);
            }
        }
        gallery.select(target, stay);
    }

    void home() {
        if (gallery != null) {
            gallery.center();
            return;
        }
        if (tuning >= 0) {
            cancelTool();
            refresh();
        }
        var o = Vault.origin(current.base);
        boolean keepFlight = player.level() == level && player.getAbilities().flying;
        player.setGameMode(GameType.ADVENTURE);
        player.teleportTo(
                level,
                o.x + (room() == 7 || room() == 8 ? 2.12 : 0),
                o.y + (room() == 2 ? .04 : 3.04) + (keepFlight ? .45 : 0),
                o.z + 11.93,
                Set.of(),
                room() == 7 || room() == 8 ? 171 : 180,
                room() == 2 ? 2 : 11,
                true);
        player.getAbilities().mayfly = true;
        player.getAbilities().flying = keepFlight;
        player.onUpdateAbilities();
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
    }

    void toggleFlight() {
        if (gallery != null
                || stage == null
                || waiting != null
                || player.level() != level
                || closing) return;
        var abilities = player.getAbilities();
        abilities.mayfly = true;
        // Vanilla cancels flight while touching the floor. Give the command the
        // same initial clearance as a jump, without moving through a low ceiling.
        if (!abilities.flying && player.onGround()) {
            if (!level.noCollision(player, player.getBoundingBox().expandTowards(0, .45, 0))) {
                notice("날아오르기엔 천장이 너무 가까워요.");
                return;
            }
            player.teleportTo(
                    level,
                    player.getX(),
                    player.getY() + .45,
                    player.getZ(),
                    Set.of(),
                    player.getYRot(),
                    player.getXRot(),
                    true);
            player.setDeltaMovement(Vec3.ZERO);
        }
        abilities.flying = !abilities.flying;
        player.fallDistance = 0;
        player.onUpdateAbilities();
        notice(abilities.flying ? "달 가까이   ·   점프 상승    웅크리기 하강" : "다시 땅으로   ·   점프 두 번으로 비행");
    }

    private void refresh() {
        lab =
                new LightLab(
                        room(),
                        save.devices,
                        Vault.origin(current.base),
                        terrain,
                        save.socket,
                        save.mounts,
                        lifted,
                        save.poolAwake);
        System.arraycopy(lab.mounts, 0, save.mounts, 0, Mount.GLASS);
        if (room() == 5 && lab.revealed && !save.poolAwake) {
            save.poolAwake = true;
            persist();
            stage.pulse(3.5);
            tone(SoundEvents.AMETHYST_BLOCK_CHIME, 1.65f);
            notice("물이 한 번 본 얼굴을 기억하네요.");
        }
        lastGlass = null;
        current.change(lab);
        revision = terrain.revision();
        stage.show(lab, backRay, lantern, reading);
        stable = now + 8;
    }

    boolean use(BlockHitResult request, boolean reverse) {
        if (!accepting() || player.level() != level) return false;
        if (tuning >= 0) return false;
        if (carrying) {
            if (now >= actionAfter) place();
            return true;
        }
        BlockPos pos = request.getBlockPos();
        Vec3 surface = request.getLocation();
        if (!new AABB(pos).inflate(.001).contains(surface)
                || player.getEyePosition().distanceToSqr(surface) > 3.2 * 3.2) return false;
        // Clip to the actual top or side contact. The centre ray can hit the adjacent dial.
        var hit =
                level.clip(
                        new ClipContext(
                                player.getEyePosition(),
                                surface.lerp(Vec3.atCenterOf(pos), .002),
                                ClipContext.Block.OUTLINE,
                                ClipContext.Fluid.NONE,
                                player));
        if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos)) return false;
        for (int key : FloorPlan.actions(room())) {
            if (Mount.slot(room(), key) >= 0) continue;
            if (!current.control(save.devices, key).equals(pos)) continue;
            if (Puzzle.touch(room(), key)
                    && !level.getBlockState(pos).is(Vault.SIGIL[room() == 2 ? save.devices[1] : 7]))
                return false;
            return operate(key, reverse);
        }
        return false;
    }

    // The glass / mirror is a private Polymer hitbox. A hand packet is only a
    // request. Recheck the owner's current ray and the first solid on this tick.
    void handle(Stage source, ServerPlayer actor, int key, Vec3 centre, double half) {
        if (source != stage || actor != player || !accepting() || actor.level() != level) return;
        Vec3 eye = actor.getEyePosition();
        var box = AABB.ofSize(centre, 2 * half, 1.52, 2 * half);
        Vec3 hit =
                box.contains(eye)
                        ? eye
                        : box.clip(eye, eye.add(actor.getLookAngle().scale(3.2))).orElse(null);
        if (hit == null) return;
        if (level.clip(
                                new ClipContext(
                                        eye,
                                        hit,
                                        ClipContext.Block.OUTLINE,
                                        ClipContext.Fluid.NONE,
                                        actor))
                        .getType()
                != HitResult.Type.MISS) return;
        operate(key, actor.isShiftKeyDown());
    }

    private void remember() {
        if (undo.size() == 128) undo.removeFirst();
        undo.addLast(new Move(save.devices, save.socket, save.mounts.clone()));
    }

    private boolean operate(int key, boolean reverse) {
        if (carrying || tuning >= 0) return false;
        if (!accepting() || now < actionAfter) return false;
        if (key >= FloorPlan.REVERSE && room() == 10) {
            int port = key - FloorPlan.REVERSE;
            backRay = backRay == port ? -1 : port;
            notice(
                    backRay < 0
                            ? "발자국이 달빛 속에 스며들었어요."
                            : Puzzle.MARK[1 << port] + " 문 앞에 발자국이 남았어요.");
            stage.show(lab, backRay, lantern, reading);
            actionAfter = now + 5;
            return true;
        }
        if (key == Mount.RELAY) {
            int slot = Mount.slot(room(), key);
            if (slot < 0) return false;
            if (save.mounts[slot] != null) {
                remember();
                save.mounts[slot] = null;
                refresh();
                persist();
                tone(SoundEvents.AMETHYST_BLOCK_CHIME, 1.18f);
                actionAfter = now + 4;
            }
            return true;
        }
        if (key == FloorPlan.SOCKET) return liftPrism();
        return turn(key, reverse ? -1 : 1);
    }

    private int focus() {
        Vec3 eye = player.getEyePosition(), end = eye.add(player.getLookAngle().scale(3.2));
        var hit =
                level.clip(
                        new ClipContext(
                                eye,
                                end,
                                ClipContext.Block.OUTLINE,
                                ClipContext.Fluid.NONE,
                                player));
        double nearest = eye.distanceToSqr(hit.getLocation());
        int id = -1;
        for (int i = 0; i < Mount.SIZE; i++) {
            if (lab.homes[i] == null) continue;
            Vec3 c = lab.center(i);
            var box = AABB.ofSize(c, i == 7 ? 1.36 : 1.21, 1.52, i == 7 ? 1.36 : 1.21);
            Vec3 p = box.contains(eye) ? eye : box.clip(eye, end).orElse(null);
            if (p != null && eye.distanceToSqr(p) < nearest) {
                id = i;
                nearest = eye.distanceToSqr(p);
            }
        }
        return id;
    }

    void hand() {
        if (!accepting() || now < actionAfter) return;
        if (tuning >= 0) {
            tune(true);
            return;
        }
        if (carrying) {
            place();
            return;
        }
        int i = focus();
        if (i < 0) {
            notice("손이 닿을 만큼 가까이에서 바라봐 주세요.");
            return;
        }
        if (!player.isShiftKeyDown()) {
            if (Mount.portable(room(), i)) liftPrism();
            return;
        }
        lab.bench.advance(Qfx.effects().now());
        tuning = i;
        lastYaw = player.getYRot();
        lastPitch = player.getXRot();
        var pose = lab.bench.get(Mount.body(i)).pose();
        pending = lab.mount(i).rotate(pose.yaw(), pose.pitch());
        actionAfter = now + 4;
        notice("시선 회전    Shift 미세 조절    F 확정");
    }

    private boolean liftPrism() {
        if (!Mount.portable(room(), Mount.GLASS)) return false;
        lifted = Mount.GLASS;
        carrying = true;
        actionAfter = now + 5;
        refresh();
        carry();
        notice("F 또는 우클릭 놓기   ·   Shift 미세 배치");
        tone(SoundEvents.AMETHYST_BLOCK_CHIME, 1.45f);
        return true;
    }

    // A dial preview never writes to disk or advances the puzzle.
    private float lastYaw, lastPitch;
    private Mount pending;

    private boolean near() {
        return player.getEyePosition().distanceToSqr(lab.center(tuning)) <= 16;
    }

    private void tune(boolean finish) {
        if (!near()) {
            cancelTool();
            refresh();
            notice("손이 닿지 않아 원래 각도로 돌아갔어요.");
            return;
        }
        float y = player.getYRot(), p = player.getXRot();
        double amount = player.isShiftKeyDown() ? .075 : 1;
        double da = Math.IEEEremainder(y - lastYaw, 360) * amount, db = (p - lastPitch) * amount;
        lastYaw = y;
        lastPitch = p;
        if (da != 0 || db != 0) {
            pending = pending.rotate(pending.yaw() + da, pending.pitch() + db);
            int body = Mount.body(tuning);
            var pose = lab.bench.get(body).pose();
            Vec3 offset =
                    tuning == Mount.GLASS
                            ? Vec3.ZERO
                            : Vec3.directionFromRotation(
                                            pending.pitch().floatValue(),
                                            pending.yaw().floatValue())
                                    .scale(.01);
            lab.bench.transform(body, pending.orient(pose).move(lab.center(tuning).add(offset)));
            stage.dial(tuning, pending.yaw());
        }
        if (finish) {
            setAngle(tuning, pending);
        } else if (now % 5 == 0) {
            notice(
                    String.format(
                            Locale.ROOT,
                            "%.2f° / %.2f°    Shift 미세    F 확정",
                            pending.yaw(),
                            pending.pitch()));
        }
    }

    void degrees(double yaw, double pitch) {
        if (!accepting() || carrying || !Double.isFinite(yaw) || !Double.isFinite(pitch)) return;
        int i = tuning >= 0 && near() ? tuning : focus();
        if (i < 0) {
            notice("장치가 조금 멀어요. 가까이서 바라봐 주세요.");
            return;
        }
        setAngle(i, lab.mount(i).rotate(yaw, pitch));
    }

    private void setAngle(int slot, Mount next) {
        remember();
        save.mounts[slot] = next;
        cancelTool();
        actionAfter = now + 4;
        refresh();
        persist();
        tone(SoundEvents.AMETHYST_BLOCK_CHIME, 1.18f);
        notice(String.format(Locale.ROOT, "회전 고정   %.2f°   /   %.2f°", next.yaw(), next.pitch()));
    }

    void cancelTool() {
        lifted = tuning = -1;
        carrying = false;
        pending = null;
        lastGlass = null;
    }

    private Mount candidate() {
        Vec3 eye = player.getEyePosition(), dir = player.getLookAngle();
        var h =
                level.clip(
                        new ClipContext(
                                eye,
                                eye.add(dir.scale(4.4)),
                                ClipContext.Block.OUTLINE,
                                ClipContext.Fluid.NONE,
                                player));
        if (h.getType() != HitResult.Type.BLOCK
                || h.getDirection() != net.minecraft.core.Direction.UP) return null;
        Vec3 v = h.getLocation().subtract(lab.origin);
        if (Math.abs(v.y) > .02) return null;
        double x = v.x, z = v.z;
        if (!player.isShiftKeyDown()) {
            if (FloorPlan.hasPrism(room()) && lifted == Mount.GLASS) {
                Vec3 mark = LightLab.socketPoint(1);
                if (Math.hypot(x - mark.x, z - mark.z) <= .7) {
                    x = mark.x;
                    z = mark.z;
                }
            }
            if (Math.abs(x - Math.rint(x)) < .19) x = Math.rint(x);
            if (Math.abs(z - Math.rint(z)) < .19) z = Math.rint(z);
        }
        Mount dest = lab.mount(lifted).move(x, z);
        if (!dest.inside()
                || Math.hypot(player.getX() - lab.origin.x - x, player.getZ() - lab.origin.z - z)
                        < 1.05) return null;
        for (int j = 0; j < Mount.SIZE; j++)
            if (j != lifted && lab.homes[j] != null) {
                var other = lab.mount(j);
                if (Math.hypot(x - other.x(), z - other.z()) < 1.57) return null;
            }
        for (double u : new double[] {-.45, .45})
            for (double w : new double[] {-.45, .45}) {
                BlockPos b = BlockPos.containing(lab.origin.add(x + u, 0, z + w));
                if (!level.getBlockState(b.below()).isSolidRender()) return null;
                for (int i = 0; i <= 2; i++)
                    if (!level.getBlockState(b.above(i)).isAir()) return null;
            }
        return dest;
    }

    private void place() {
        Mount dest = candidate();
        if (dest == null) {
            notice("자리가 좁아요. 평평하고 빈 바닥을 골라 주세요.");
            return;
        }
        remember();
        save.mounts[lifted] = dest;
        cancelTool();
        actionAfter = now + 5;
        refresh();
        persist();
        notice(lab.split ? "한 줄기였던 달빛에 저마다의 빛깔이 피었어요." : "자리를 잡았어요.   ·   Shift + F 각도 조절");
        tone(SoundEvents.AMETHYST_BLOCK_CHIME, .9f);
    }

    private void carry() {
        Vec3 eye = player.getEyePosition(), dir = player.getLookAngle();
        Vec3 end =
                eye.add(dir.scale(1.1))
                        .add(new Vec3(-dir.z, 0, dir.x).normalize().scale(.47))
                        .add(0, -.32, 0);
        if (lastGlass != null && lastGlass.distanceToSqr(end) < .00009 && now % 6 != 0) return;
        lastGlass = end;
        var dest = candidate();
        stage.hand(end, player.getYRot(), dest == null ? null : dest.at(lab.origin, .06));
        lab.bench.light(15, Stage.light(end, 0x7cdeff, 3.5, 1.35));
    }

    private boolean accepting() {
        return !save.paused
                && gallery == null
                && !Standings.visible(player)
                && !closing
                && !opened
                && waiting == null
                && stage != null
                && barrier == null;
    }

    boolean turn(int k, int dir) {
        if (!accepting() || tuning >= 0 || now < actionAfter || k < 0 || k >= Puzzle.count(room()))
            return false;
        if (terrain.revision() != revision) {
            refresh();
            return false;
        }
        if (carrying) {
            notice("들고 있는 장치부터 내려놓아 주세요.");
            return false;
        }
        if (Puzzle.touch(room(), k) && now < stable) return false;
        if (room() == 5 && k < 3 && !lab.split && save.mounts[k + 1] == null) {
            notice("아직 이 거울은 잠들어 있어요.");
            return false;
        }
        if (room() == 8 && k == 3) {
            lantern = save.lantern = lantern == 3 ? 6 : 3;
            notice(Puzzle.MARK[lantern] + " 등불을 손에 담았어요.");
            reading = inkTicks = 0;
            actionAfter = now + 5;
            persist();
            stage.show(lab, backRay, lantern, reading);
            tone(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f);
            return true;
        }
        int[] next = Puzzle.step(room(), save.devices, k, dir, lab);
        if (next == save.devices) {
            notice("아직 빛이 머물지 않네요.");
            return false;
        }
        if (room() == 9
                && k < 5
                && player.getBoundingBox().intersects(new AABB(current.control(next, k)))) {
            notice("차양이 지나가게 한 걸음 비켜 주세요.");
            return false;
        }
        remember();
        int i = Mount.slot(room(), k);
        if (i >= 0 && save.mounts[i] != null) save.mounts[i] = save.mounts[i].indexed();
        LightLab before = lab;
        save.devices = next;
        resetUntil = 0;
        actionAfter = now + 5;
        refresh();
        if (!lab.win) {
            if (room() == 8) notice(Clues.rowMotion(before, lab, k));
            else if (room() == 6) notice(Clues.pair(lab, k));
            else if (room() == 7)
                notice(
                        Clues.corners((k + 3) % 4)
                                + "    /    "
                                + Clues.corners(k)
                                + "     ·     "
                                + Clues.progress(lab));
            else if (room() != 5) {
                String feedback = Clues.progress(lab);
                if (!feedback.isEmpty()) notice(feedback);
            }
        }
        persist();
        tone(
                Puzzle.touch(room(), k)
                        ? SoundEvents.AMETHYST_BLOCK_CHIME
                        : SoundEvents.COPPER_BULB_TURN_ON,
                .83f + k * .105f);
        if (room() == 2 && k == 3) stage.pulse(2.7);
        return true;
    }

    void symbols() {
        if (!accepting()) return;
        if (tuning >= 0 || carrying) {
            cancelTool();
            refresh();
        }
        save.symbols = !save.symbols;
        stage.close();
        stage = new Stage(this, current, save.symbols);
        stage.show(lab, backRay, lantern, reading);
        notice(save.symbols ? "빛을 무늬로 읽어요.   ·   /월광 도형으로 돌아가기" : "무늬가 다시 빛으로 번져요.");
        persist();
    }

    boolean hint() {
        if (!accepting()
                || lab == null
                || lab.win
                || save.journey.finish != null
                || player.level() != level) return false;
        int index = save.nextHint();
        hud.update(player, save.journey);
        guide.letter(room(), index, now);
        persist();
        return true;
    }

    void undo() {
        if (!accepting()) return;
        if (carrying || tuning >= 0) {
            cancelTool();
            refresh();
            notice("장치가 제자리로 돌아갔어요.");
            return;
        }
        if (undo.isEmpty()) return;
        var move = undo.removeLast();
        save.devices = move.devices();
        save.socket = move.socket();
        save.mounts = move.mounts();
        refresh();
        persist();
        notice("방금 전의 빛을 되찾았어요.");
    }

    void reset() {
        if (!accepting()) return;
        if (resetUntil <= now) {
            resetUntil = now + 80;
            notice("4초 안에 한 번 더 입력하면 이 방만 처음으로 돌아가요.");
            return;
        }
        save.poolAwake = false;
        save.devices = Puzzle.initial(room());
        save.socket = 0;
        save.mounts = Mount.empty();
        cancelTool();
        undo.clear();
        save.lantern = lantern = reading = inkTicks = 0;
        backRay = -1;
        guide.fold();
        save.hint = save.readMask = 0;
        resetUntil = 0;
        refresh();
        persist();
        notice("처음 이 방에 들던 달빛이에요.");
    }

    private void ink() {
        if (lantern == 0) return;
        Vec3 eye = player.getEyePosition(), paper = lab.at(8, 1.86, -3);
        Vec3 light = eye.add(player.getLookAngle().scale(.45)).add(0, -.27, 0);
        boolean near =
                light.distanceToSqr(paper) < (reading == 0 ? 6.25 : 8.41)
                        && light.z > paper.z
                        && lab.bench.visibility(eye, light)
                        && lab.bench.visibility(light, paper)
                        && lab.bench.visibility(light, paper.add(.48, 0, 0))
                        && lab.bench.visibility(light, paper.add(-.48, 0, 0));
        inkTicks = near ? Math.min(6, inkTicks + 1) : 0;
        int next = inkTicks == 6 ? lantern : 0;
        stage.lantern(light, lantern);
        if (next != reading) {
            reading = next;
            if (next != 0) {
                int bit = next == 3 ? 1 : 2;
                if ((save.readMask & bit) == 0) {
                    save.readMask |= bit;
                    persist();
                    tone(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f);
                }
                notice(Clues.ink(next));
            }
            stage.show(lab, backRay, lantern, reading);
        }
    }

    private void clear() {
        guide.fold();
        save.cleared(player.getPlainTextName(), Journey.now());
        hud.update(player, save.journey);
        barrier = persist();
        opened = true;
        current.gate(true);
        holdUntil = now + 32;
        stage.pulse(5.75);
        tone(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.37f);
        notice(room() == 11 ? "답장이 도착했어요. 마지막 문이 열렸어요." : "다음 밤으로 가는 문이 열렸어요.");
        Moonlight.LOG.info(
                "Solved {} room={} state={} received={} segments={}",
                owner,
                room(),
                Arrays.toString(save.devices),
                Arrays.toString(lab.received),
                lab.bench.paths().segments().size());
    }

    void tick(Map<UUID, Round> games) {
        now++;
        if (gallery != null) {
            gallery.tick(games);
            return;
        }
        if (current != null) hud.update(player, save.journey);
        if (stage != null && !opened && barrier == null && now % 600 == 0) persist();
        if (barrier != null) {
            if (!barrier.isDone()) return;
            if (barrier.isCompletedExceptionally()) {
                if (now % 100 == 0) {
                    notice("기록을 다시 저장하고 있어요.");
                    barrier = persist();
                }
                return;
            }
            barrier = null;
            if (opened && room() == 11 && save.journey.finish != null) {
                Standings.show(player, store.players(), false, save.journey);
                return;
            }
            if (!save.paused && stage != null && !opened && lab.win) {
                if (terrain.revision() != revision) refresh();
                else clear();
            }
        }
        if (waiting != null) {
            // The title is sent on join. Its animation already runs during shader preload.
            int elapsed = now + loadingTicks;
            if (ready
                    && elapsed >= enterAfter
                    && (current != null
                            || prefetch == null
                            || prefetched
                            || elapsed >= enterAfter + 12)) arrive();
            return;
        }
        if (stage == null) return;
        var o = Vault.origin(current.base);
        Vec3 at = player.position().subtract(o);
        if (player.level() != level
                || at.y < -1.4
                || Math.abs(at.x) > 14
                || at.z > 14
                || at.z < -12
                || at.y > 16) {
            home();
            return;
        }
        if (player.getFoodData().getFoodLevel() != 20) player.getFoodData().setFoodLevel(20);
        if (save.paused) return;
        if (Standings.visible(player)) {
            if (tuning >= 0) {
                lastYaw = player.getYRot();
                lastPitch = player.getXRot();
            }
            return;
        }
        if (opened) {
            if (holdUntil > 0 && now >= holdUntil) {
                stage.complete(lab);
                holdUntil = 0;
            }
            if (at.z < -10.04 && Math.abs(at.x) < 1.6) {
                if (room() == 11) {
                    closing = true;
                    return;
                }
                travel(room() + 1);
            }
            if (now >= muteUntil && now % 32 == 0) notice("✧   문 너머로 달빛이 이어져요.");
            return;
        }
        if (terrain.revision() != revision) {
            if (tuning >= 0) cancelTool();
            refresh();
        }
        if (tuning >= 0) {
            tune(false);
            return;
        }
        // Keep the optical clock alive even when the viewer uses the text-only display.
        if (lab.bench.moving()) lab.bench.advance(Qfx.effects().now());
        if (!lab.mirrors.isEmpty() && !carrying) stage.traceLights();
        if (carrying) carry();
        if (room() == 8) ink();
        if (!carrying && now >= muteUntil && now % 5 == 0) {
            int seen = focus();
            if (room() == 5 && seen == 4 && !lab.revealed) focusLine = "은거울   ·   우클릭 회전";
            else if (room() == 5 && seen >= 1 && seen <= 3 && lab.split)
                focusLine = "별 거울   ·   우클릭으로 빛의 방향 전환";
            else if (seen == Mount.GLASS) focusLine = "삼각 유리   ·   F 이동    ·    Shift + F 각도 조절";
            else if (seen >= 0 && Mount.key(room(), seen) == Mount.RELAY)
                focusLine = "보조 거울   ·   우클릭 각도 복원    Shift + F 각도";
            else if (seen >= 0) focusLine = "거울   ·   우클릭 회전    Shift + F 각도";
            else focusLine = "";
        }
        if (!carrying && lab.win && now >= stable && !lab.bench.moving()) {
            barrier = persist();
            return;
        }
    }

    void dropStage() {

        if (stage != null) {
            stage.close();
            stage = null;
        }
        if (current != null) {
            current.release();
            current = null;
        }
    }

    void releaseRooms() {
        dropStage();
        if (waiting != null) waiting.release();
        if (prefetch != null) prefetch.release();
        waiting = prefetch = null;
        ready = prefetched = false;
        lab = null;
    }

    void close() {
        if (gallery != null) gallery.close();
        guide.close(player);
        hud.remove();
        save.journey.pause(Journey.now());
        releaseRooms();
        if (player.level() == level && player.gameMode() == GameType.ADVENTURE) {
            player.getAbilities().flying = false;
            player.getAbilities().mayfly = false;
        }
        persist();
    }
}
