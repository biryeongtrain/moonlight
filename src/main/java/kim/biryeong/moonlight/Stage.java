package kim.biryeong.moonlight;

import static kim.biryeong.moonlight.Puzzle.*;

import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.elements.*;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import qfx.*;
import qfx.VisualApi.*;

import java.util.*;

/**
 * Private world-space set. No server entities, no per-frame particle spam. Render a diff only after
 * an input, a change in occlusion, or changing rooms.
 */
final class Stage implements AutoCloseable {
    private static final int GOLD = 0xffdd9a, SILVER = 0xc9dbec;
    private final ServerPlayer player;
    private final Vec3 o;
    private final Tracks scene;
    private final List<Viewer> viewers = new ArrayList<>();
    private final Map<ServerPlayer, Guest> guests = new HashMap<>();

    private final class Guest {
        final Viewer viewer;
        Handle caster, water, optics;

        Guest(ServerPlayer p) {
            viewer = Qfx.effects(round.level.getServer()).viewer(p, Role.OBSERVER);
            if (symbols) return;
            caster = scene.caster(only(), player.getUUID());
            if (round.room() == 5 || round.room() == 6 || round.room() == 11)
                water = scene.play(only(), new Tracks.Surface(point(o.add(0, .045, 0)), 16, true));
            optics = scene.optics(only(), lab.bench);
        }

        Tracks.Scope only() {
            return new Tracks.Scope(
                    serial++, Qfx.effects().now(), Integer.MAX_VALUE, List.of(viewer));
        }

        void release() {
            scene.detach(viewer.id(), viewer.connectionEpoch());
            if (caster != null) caster.close();
            if (water != null) water.close();
            if (optics != null) optics.close();
        }
    }

    void watch(ServerPlayer p) {
        if (p == player || guests.containsKey(p)) return;
        Guest guest = new Guest(p);
        guests.put(p, guest);
        viewers.add(guest.viewer);
        holder.startWatching(p.connection);
    }

    void unwatch(ServerPlayer p) {
        Guest guest = guests.remove(p);
        if (guest == null) return;
        viewers.remove(guest.viewer);
        holder.stopWatching(p.connection);
        guest.release();
    }

    private final ElementHolder holder = new ElementHolder();
    private final Map<String, DisplayElement> nodes = new HashMap<>();
    private final Set<String> touched = new HashSet<>();
    private final Map<String, ItemStack> materials = new HashMap<>();
    private Handle projection;
    private long serial = 1;
    private LightLab lab;
    private boolean watching;
    private Vec3 lastLamp;
    private int lampColor;
    private int labels;

    // Materialize Polymer data trackers during server start, before the first dimension change.
    static void prepare() {
        long start = System.nanoTime();
        var holder = new ElementHolder();
        var icon = new ItemStack(Items.PAPER);
        icon.set(DataComponents.ITEM_MODEL, Moonlight.id("ring"));
        var item = new ItemDisplayElement();
        item.setItem(icon);
        item.setItemDisplayContext(ItemDisplayContext.NONE);
        var text = new TextDisplayElement();
        text.setText(Component.literal("월광"));
        text.setShadow(true);
        for (var e : List.<DisplayElement>of(item, text)) {
            e.setOverridePos(Vec3.ZERO);
            e.setBrightness(Brightness.FULL_BRIGHT);
            e.setScale(new Vector3f(1));
            holder.addElement(e);
        }
        holder.destroy();
        if (Boolean.getBoolean("moonlight.qa"))
            Moonlight.LOG.info("MOON_PREPARE {} us", (System.nanoTime() - start) / 1000);
    }

    private final boolean symbols;

    static void title(ServerPlayer p) {
        p.connection.send(
                new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(
                        4, 10, 6));
        p.connection.send(
                new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(
                        Component.literal("月   光").withColor(GOLD)));
    }

    Stage(Round round, Vault room, boolean symbols) {
        this.round = round;
        var player = round.player;
        this.symbols = symbols;
        this.player = player;
        o = Vault.origin(room.base);
        new eu.pb4.polymer.virtualentity.api.attachment.ManualAttachment(
                holder, player.level(), () -> o);
        var fx = Qfx.effects(player.level().getServer());
        scene =
                fx.open(
                        new Key(
                                UUID.randomUUID(),
                                1,
                                player.level().dimension().identifier().toString()),
                        point(o.add(.237, 4.145, 2.281)));
        viewers.add(fx.viewer(player, Role.TARGET));
        if (!symbols) scene.caster(scope(), player.getUUID());
        if (!symbols && (room.room == 5 || room.room == 6 || room.room == 11))
            scene.play(scope(), new Tracks.Surface(point(o.add(0, .045, 0)), 16, true));
    }

    private Tracks.Scope scope() {
        return new Tracks.Scope(serial++, Qfx.effects().now(), Integer.MAX_VALUE, viewers);
    }

    static Point point(Vec3 v) {
        return new Point(v.x, v.y, v.z);
    }

    static Tracks.Light light(Vec3 v, int color, double radius, double intensity) {
        // Unused direction in a point source, encoded by QFX as bytes (94,77).
        return new Tracks.Light(
                point(v),
                color,
                radius,
                intensity,
                Tracks.Shape.POINT,
                -94 * 360. / 256.,
                77 * 180. / 255. - 90);
    }

    void lantern(Vec3 v, int color) {
        if (color != lampColor || lastLamp == null || lastLamp.distanceToSqr(v) > .016) {
            lastLamp = v;
            lampColor = color;
            lab.bench.light(13, light(v, INK[color], 3.3, 1.35));
        }
    }

    private void render(
            String key,
            DisplayElement e,
            Vec3 pos,
            double w,
            double h,
            double pitch,
            double yaw,
            double roll) {
        touched.add(key);
        boolean fresh = !nodes.containsKey(key);
        e.setOverridePos(pos);
        e.setScale(new Vector3f((float) w, (float) h, 1));
        e.setLeftRotation(
                new Quaternionf()
                        .rotateY((float) yaw)
                        .rotateX((float) pitch)
                        .rotateZ((float) roll));
        if (fresh) {
            e.setBrightness(Brightness.FULL_BRIGHT);
            e.setViewRange(1.3f);
            e.setInterpolationDuration(4);
            e.setTeleportDuration(4);
            nodes.put(key, e);
            holder.addElement(e);
        } else e.startInterpolationIfDirty();
    }

    private void sprite(
            String key,
            String asset,
            Vec3 p,
            double w,
            double h,
            double pitch,
            double yaw,
            double roll) {
        if (symbols) return;
        var e = (ItemDisplayElement) nodes.get(key);
        if (e == null) e = new ItemDisplayElement();
        var item =
                materials.computeIfAbsent(
                        asset,
                        n -> {
                            var stack = new ItemStack(Items.PAPER);
                            stack.set(DataComponents.ITEM_MODEL, Moonlight.id(n));
                            return stack;
                        });
        e.setItem(item);
        e.setItemDisplayContext(ItemDisplayContext.NONE);
        render(key, e, p, w, h, pitch, yaw, roll);
        // Keep optical cues legible. Let stone, gilt and painted scenery fall into shade.
        int brightness =
                switch (asset) {
                    case "brass", "marble", "pillar", "cradle", "rail" -> 10;
                    case "banner", "arch", "asharch", "lancet", "astrolabe", "ashring", "ring" ->
                            11;
                    default ->
                            asset.startsWith("vista")
                                            || asset.startsWith("sky")
                                            || asset.startsWith("garden")
                                    ? 12
                                    : 15;
                };
        if (brightness != 15) e.setBrightness(new Brightness(brightness, 0));
    }

    private void art(String key, String asset, Vec3 p, double w, double h) {
        sprite(key, asset, p, w, h, 0, 0, 0);
    }

    private void disc(String key, Vec3 p, int color, double diameter) {
        art(key, "disc" + color, p, diameter, diameter);
    }

    private void ring(String key, Vec3 p, double diameter) {
        art(key, "ring", p, diameter, diameter);
    }

    private void text(Vec3 p, String str, int color, double size) {
        String key = "txt" + labels++;
        var e = (TextDisplayElement) nodes.get(key);
        if (e == null) e = new TextDisplayElement();
        e.setText(Component.literal(str).withColor(color));
        e.setLineWidth(400);
        e.setBackground(0x55050910);
        e.setShadow(true);
        e.setBillboardMode(net.minecraft.world.entity.Display.BillboardConstraints.VERTICAL);
        render(key, e, p, size, size, 0, 0, 0);
    }

    private void finish() {
        for (var it = nodes.entrySet().iterator(); it.hasNext(); ) {
            var item = it.next();
            if (!touched.contains(item.getKey())) {
                holder.removeElement(item.getValue());
                it.remove();
            }
        }
        if (!watching) {
            holder.startWatching(player.connection);
            watching = true;
        }
        holder.tick();
        touched.clear();
        labels = 0;
    }

    private final Round round;
    private static final double FLAT = -Math.PI / 2;

    private record Bound(Vec3 center, InteractionElement element) {}

    private final Map<Integer, Bound> bounds = new HashMap<>();

    private void removeHitbox(int key) {
        var old = bounds.remove(key);
        if (old != null) holder.removeElement(old.element);
    }

    void dial(int slot, double yaw) {
        traceLights();
        if (slot == Mount.GLASS || symbols) return;
        var cradle = nodes.get("mount" + slot);
        if (cradle != null) {
            cradle.setLeftRotation(new Quaternionf().rotateY((float) Math.toRadians(-yaw)));
            cradle.startInterpolationIfDirty();
            holder.tick();
        }
    }

    void hand(Vec3 end, double yaw, Vec3 foot) {
        if (symbols) return;
        double a = Math.toRadians(-yaw);
        sprite("held", "handglass", end, .49, .44, .18, a + .35, 0);
        var item = nodes.get("held");
        item.setScale(new Vector3f(.49f, .44f, .49f));
        item.setTeleportDuration(1);
        if (foot != null) {
            floor("preview", "astrolabe", foot, 1.46);
            nodes.get("preview").setTeleportDuration(1);
        } else {
            var prev = nodes.remove("preview");
            if (prev != null) holder.removeElement(prev);
        }
        holder.tick();
        touched.clear();
    }

    private void hitbox(int key, Vec3 at) {
        var last = bounds.get(key);
        if (last != null && last.center.equals(at)) return;
        if (last != null) holder.removeElement(last.element);
        double half = key >= 20 ? .68 : .605;
        var item =
                new InteractionElement(
                        new VirtualElement.InteractionHandler() {
                            @Override
                            public void interact(
                                    ServerPlayer p,
                                    net.minecraft.world.InteractionHand hand,
                                    Vec3 hit,
                                    boolean sneak) {
                                if (hand == net.minecraft.world.InteractionHand.MAIN_HAND)
                                    round.handle(Stage.this, p, key, at, half);
                            }
                        });
        item.setSize((float) (2 * half), 1.52f);
        item.setOverridePos(at.add(0, -.76, 0));
        bounds.put(key, new Bound(at, item));
        holder.addElement(item);
    }

    private void floor(String key, String asset, Vec3 pos, double size) {
        sprite(key, asset, pos, size, size, FLAT, 0, 0);
    }

    private void upright(String key, String asset, Vec3 pos, double size) {
        double yaw = Math.atan2(o.x - pos.x, o.z - pos.z);
        sprite(key, asset, pos, size, size, 0, yaw, 0);
    }

    private void plinth(String key, Vec3 pos) {
        art("foot" + key, lab.room == 2 ? "marble" : "brass", pos.add(0, .5, 0), 1, 1);
    }

    private void floorLine(String key, Vec3 start, Vec3 end, String type, double width) {
        Vec3 d = end.subtract(start);
        sprite(
                key,
                type,
                start.lerp(end, .5),
                d.horizontalDistance(),
                width,
                FLAT,
                Math.atan2(-d.z, d.x),
                0);
    }

    private void set() {
        int r = lab.room;
        boolean ash = r == 2;
        // Separate openings set behind stone piers. The playable volume extends to the lintel.
        for (int side : new int[] {-1, 1}) {
            for (int bay = -1; bay <= 2; bay++) {
                double z = bay * 6;
                sprite(
                        "glass" + side + "_" + bay,
                        ash ? "garden" + lab.s[0] : "vista" + Math.floorMod(bay + side + r, 4),
                        o.add(11.42 * side, 5.46, z),
                        4.84,
                        8.97,
                        0,
                        -side * Math.PI / 2,
                        0);
            }
            art(
                    "flag" + side,
                    ash ? "asharch" : "banner",
                    o.add(side * 3, 4.98, -9.36),
                    1.65,
                    8.17);
            art(
                    "frame" + side,
                    ash ? "asharch" : "arch",
                    o.add(side * 9.46, 6, -9.12),
                    side * 3.55,
                    11.8);
            sprite(
                    "rear" + side,
                    ash ? "garden" + lab.s[0] : "vista" + Math.floorMod(r - side, 4),
                    o.add(side * 6.5, 5.6, 12.37),
                    6,
                    10.4,
                    0,
                    Math.PI,
                    0);
            if (ash)
                for (int j = 0; j < 3; j++)
                    sprite(
                            "bough" + side + "_" + j,
                            "sprig" + (lab.s[0] & 3),
                            o.add(side * (j == 0 ? 8.4 : 8.9), 3.34, -7 + 6.9 * j),
                            4.6 * side,
                            6.75,
                            0,
                            -side * .86,
                            0);
        }
        if (ash) {
            art("garden", "garden" + lab.s[0], o.add(0, 6.1, -10.3), 18.8, 10.9);
        } else {
            int sky =
                    switch (r) {
                        case 1 -> 0;
                        case 4, 8, 11 -> 3;
                        case 5, 7, 9 -> 2;
                        default -> 1;
                    };
            floor("zenith", "sky" + sky, o.add(0, 12.58, 0), 16.6);
            // Keep the far edge of each orbit above both lines of verse at the landing.
            sprite("orbit", "astrolabe", o.add(0, 11.76, 1.48), 12.9, 12.9, 1.46, 0, .17);
            sprite("orbit2", "ring", o.add(0, 11.55, 1.48), 11.36, 11.36, 1.69, .61, 0);
            for (int side : new int[] {-1, 1}) {
                art("gilt" + side, "rail", o.add(side * 3, 4.43, -9.29), .62, 8.2);
                art(
                        "vault" + side,
                        side == -1 ? "lancet" : "vista" + (r % 4),
                        o.add(side * 6.35, 5.7, -10.31),
                        5.6,
                        9.92);
            }
        }
        double plaqueY =
                switch (r) {
                    case 6 -> 10.67;
                    case 11 -> 10.04;
                    default -> 9.51;
                };
        art("poem", "poem" + r, o.add(r == 8 ? 1.10 : 0, plaqueY, -9.04), 16.8, 3.15);
        if (r != 9 && r != 10)
            floor("rose", ash ? "ashring" : "astrolabe", o.add(0, .023, 0), r == 7 ? 11.45 : 7.45);
        for (int z : new int[] {8, 9, 10})
            floor("path" + z, ash ? "ashring" : "star", o.add(0, .036, z), .41);
    }

    private int mark(int k) {
        int r = lab.room;
        if (k == Mount.RELAY) return 0;
        if (k >= 30) return 1 << (k - 30);
        if (k >= 20) return 0;
        if (touch(r, k)) return lab.active ? r == 2 ? lab.s[1] : 7 : 0;
        return switch (r) {
            case 2 -> ((lab.s[0] | lab.s[1]) & (1 << k)) == 0 ? 0 : 1 << k;
            case 3 -> k == 0 ? 0 : 1 << (k - 1);
            case 4 -> k == 0 ? 0 : new int[] {0, 1, 2, 4}[lab.s[1]];
            case 5, 6 -> k == 3 ? 0 : 1 << k;
            case 7 -> lab.color(k);
            case 8 -> k == 3 ? round.lantern : new int[] {3, 6, 5}[k];
            case 11 -> 1 << (k / 2);
            default -> 0;
        };
    }

    private void controls() {
        int r = lab.room;
        for (int k : FloorPlan.actions(r)) {

            int slot = Mount.slot(r, k);
            if (slot >= 0 && slot == lab.lifted) {
                removeHitbox(k);
                continue;
            }
            Vec3 center = slot >= 0 ? lab.center(slot) : lab.pivot(k);
            Vec3 base = new Vec3(center.x, o.y, center.z);
            boolean trigger = touch(r, k);
            int c = mark(k);
            boolean active = slot == Mount.GLASS || k >= 30 || enabled(r, lab.s, k, lab);
            if (!trigger) {
                plinth("c" + k, base);
                hitbox(k, center);
            }
            if (trigger && !lab.active) continue;
            if (slot == Mount.GLASS) {
                floor("nest", "astrolabe", base.add(0, 1.119, 0), 1.28);
                floor("track", "ring", base.add(0, .045, 0), 2.17);
                text(base.add(0, 2.96, 0), "삼각 유리", SILVER, .62);
                continue;
            }
            String name = trigger ? "✧ 각인   ·   우클릭" : k >= 30 ? MARK[c] + " 출구" : LABEL[r][k];
            if (r == 9 && k < 5) name += "  " + (lab.s[k] + 1) + "행   ·   사선 " + (k + lab.s[k] + 1);
            if (r == 7) name += "    " + MARK[c];
            if (r == 4 && k == 1 && active) name += "    " + MARK[c];
            if (r == 6 && lab.starPair(k)) name += "  ✓";
            if (r == 10 && k >= 30 && round.backRay == k - 30) name += "   ·   역추적";
            if (r == 11 && k < 6) name += "  " + (lab.s[k] + 1);
            if (slot >= 0 && lab.mount(slot).yaw() != null) name += "  ✧";
            else if (r == 10 && k < 7) name += "  " + (lab.s[k] == 0 ? "／" : "＼");
            if (r == 5 && k == 3 && lab.revealed) name += "  ✓";
            if (r == 8 && k == 3) name = round.lantern == 0 ? "유리등" : MARK[c] + "  등불";
            if (r == 2 && k < 3 && (lab.s[0] & (1 << k)) != 0) name += "  ✓";
            if (!active && !trigger && r == 4 && k == 1) name = "색등   ·   잠김";
            text(
                    base.add(0, trigger ? 1.56 : r == 9 ? 2.64 : 2.68, 0),
                    name,
                    !active ? 0x97a4ae : c == 0 || trigger ? (r == 2 ? 0xeeeeee : GOLD) : INK[c],
                    .65);
            if (trigger) {
                floor("seal", "ring", base.add(0, 1.015, 0), 1.34);
                floor("seal2", "ring", base.add(0, 1.025, 0), .97);
            } else {
                String rim = r == 2 && c == 0 ? "ashring" : c == 0 ? "ring" : "disc" + c;
                floor("shoe" + k, rim, base.add(0, 1.11, 0), .81);
                floor("guide" + k, r == 2 ? "ashring" : "ring", base.add(0, .03, 0), 2.02);
            }
            if (!trigger
                    && (r == 2
                            || r == 7
                            || r == 4 && k == 1
                            || r == 8 && k == 3
                            || r == 11 && k < 6 && k % 2 == 0)) {
                art("torch" + k, "lamp" + c, base.add(0, 1.77, 0), .97, 1.14);
            }
            if (r == 11 && k < 6 && k % 2 == 1) {
                int step = lab.s[k];
                art("gearbase" + k, "pillar", base.add(0, 1.48, 0), 1, .8);
                sprite(
                        "brake" + k,
                        "astrolabe",
                        base.add(0, 1.93, .01),
                        1.23,
                        1.23,
                        0,
                        0,
                        step * Math.PI / 2);
                sprite(
                        "turn" + k,
                        "cuecorner",
                        base.add(0, 1.93, .05),
                        .94,
                        .94,
                        0,
                        0,
                        -step * Math.PI / 2);
            }
            if (k >= 30) upright("port" + k, "disc" + c, lab.target[k - 30], 1.19);
        }
    }

    private void illuminate() {
        if (lab.room != 9 && lab.room != 11) {
            traceLights();
            return;
        }
        for (int i = 0; i < (lab.room == 9 ? 5 : 3); i++) {
            if (lab.room == 9) {
                var p = lab.square(0, i).add(-3.4, .24, 0);
                lab.bench.light(
                        3 + i,
                        new Tracks.Light(
                                point(p), 0xffd097, 18, 3.45, Tracks.Shape.SPOT_NARROW, -90, 7));
            } else lab.bench.light(3 + i, light(lab.sun(i), LightLab.RGB[1 << i], 9.8, 3.05));
        }
    }

    private int activeLights;
    private long tracedRevision = Long.MIN_VALUE;

    // Chroma uses the midpoint sphere for culling; the shader retrieves exact endpoints.
    static Tracks.Light segmentLight(BeamTrace.Segment s, int index, int r) {
        int rgb = s.rgb() == 0xffffff ? (r == 4 ? 0xff9a46 : 0xbadfff) : s.rgb();
        return new Tracks.Light(
                point(s.from().lerp(s.to(), .5)),
                rgb,
                Math.ceil((3.6 + .5 * s.length()) * 4) / 4.,
                Math.clamp(2.22 * s.power(), .05, 4.),
                Tracks.Shape.POINT,
                -(96 + index) * 360. / 256.,
                77 * 180. / 255. - 90.);
    }

    void traceLights() {
        var b = lab.bench;
        if (symbols || tracedRevision == b.revision()) return;
        int r = lab.room;
        // Reserve slot 15 for the hand and slot 13 in the ink room.
        int limit = r == 8 ? 13 : lab.carrying ? 15 : 16, slot = 0;
        var segments = b.paths().segments();
        for (int i = 0; i < segments.size() && slot < limit; i++) {
            var s = segments.get(i);
            if (s.length() < .02
                    || s.event() == BeamTrace.Event.EXIT
                    || s.event() == BeamTrace.Event.TOTAL_INTERNAL_REFLECTION) continue;
            b.light(slot++, segmentLight(s, i, r));
        }
        if (r == 2 || r == 7) {
            for (int k = 0; k < (r == 2 ? 3 : 4) && slot < limit; k++) {
                if (r == 2 && ((lab.s[0] | lab.s[1]) & (1 << k)) == 0) continue;
                b.light(
                        slot++,
                        light(
                                lab.pivot(k),
                                LightLab.RGB[r == 2 ? 1 << k : lab.color(k)],
                                r == 2 ? 8 : 9.5,
                                2.35));
            }
        }
        for (var s : segments) {
            if (slot >= limit) break;
            boolean white = s.rgb() == 0xffffff;
            boolean inlet = white && (r == 1 || r == 3 || r == 5) && s.from().y > o.y + 6;
            boolean wall = s.event() == BeamTrace.Event.TERRAIN;
            boolean panel = s.event() == BeamTrace.Event.ABSORB && s.objectId() >= 50;
            // The crowded relay rooms already have line light on both sides of a bounce.
            if (r == 7 || r == 10) {
                if (!wall && !(r == 10 && panel)) continue;
            } else if (!(inlet || panel || wall || s.event() == BeamTrace.Event.REFLECT)) continue;
            int rgb = white ? (r == 4 ? 0xff9a46 : 0xa9d5ff) : s.rgb();
            var v =
                    s.to().lerp(
                                    s.from(),
                                    Math.min(
                                            .66,
                                            (inlet ? 2.55 : wall || panel ? .55 : 1.4)
                                                    / Math.max(.01, s.length())));
            b.light(
                    slot++,
                    light(
                            v,
                            rgb,
                            inlet ? 12.8 : wall || panel ? 5.3 : 6.1,
                            inlet ? 2.1 : wall || panel ? 1.45 : 1.8));
        }
        while (activeLights > slot) b.removeLight(--activeLights);
        activeLights = slot;
        if (r == 8 && lastLamp != null) b.light(13, light(lastLamp, INK[lampColor], 3.3, 1.35));
        tracedRevision = b.revision();
    }

    private final double[] angles = new double[8];

    private void mounts() {
        for (int i = 0; i < lab.mirrors.size(); i++) {
            boolean relay = Mount.key(lab.room, i) == Mount.RELAY;
            Vec3 p = lab.mirrors.get(i);
            if (relay) {
                plinth("secondary", new Vec3(p.x, o.y, p.z));
                hitbox(Mount.RELAY, p);
            }
            if (lab.room == 4 && i == 1) {
                text(p.add(0, 1.37, 0), "은거울", SILVER, .86);
                art("silverColumn", "pillar", p.add(0, -1.14, 0), 1, 1.72);
            }
            var obj = lab.bench.get(i + 10);
            double width = obj.pose().size().x / 1.07;
            sprite("mount" + i, "cradle", p, width, (p.y - o.y - 1.03) / .78, 0, angles[i], 0);
        }
    }

    private void optics(LightLab next) {
        for (int i = 0; i < next.mirrors.size(); i++) {
            angles[i] = Math.toRadians(-next.bench.get(10 + i).pose().yaw());
        }
        if (this.lab != null) {
            int blocks = next.room == 11 ? 9 : next.room == 9 ? 5 : 0;
            int mirrors = next.mirrors.size();
            for (int j = 0; j < mirrors + blocks; j++) {
                int id = j < mirrors ? 10 + j : 30 + j - mirrors;
                var old = lab.bench.get(id);
                var end = next.bench.get(id);
                if (old.pose().equals(end.pose())) continue;
                next.bench.transform(id, old.pose());
                next.bench.animate(id, end.pose(), Qfx.effects().now(), 4);
            }
        }
        lab = next;
        tracedRevision = Long.MIN_VALUE;
        if (round.lantern == 0) {
            lastLamp = null;
            lampColor = 0;
        }
        illuminate();
        if (projection != null) projection.close();
        // Late arrivals have their own first projection. The next bench belongs to everyone.
        for (Guest guest : guests.values())
            if (guest.optics != null) {
                guest.optics.close();
                guest.optics = null;
            }
        projection = scene.optics(scope(), lab.bench);
    }

    private void receptor(int k, Vec3 at, int expected, int received) {
        disc("inlay" + k, at, expected, 1.5);
        if (received != 0) disc("hit" + k, at.add(.64, -.6, .05), received, .7);
        if (received != 0)
            art(
                    "rim" + k,
                    received == expected ? "cueclear" : "cuecross",
                    at.add(0, 0, .08),
                    2.05,
                    2.05);
    }

    private void scatter() {
        for (int k = 0; k < 3; k++) {
            var v = lab.mirrors.get(k + 1);
            if (lab.split) floor("feet" + k, "disc" + (1 << k), v.add(0, -1.797, 0), 1.15);
            if (lab.room == 5 && k == 2) continue;
            int lit = lab.received[k];
            Vec3 at = lab.target[k].add(0, 0, .27);
            if (lab.room == 3) receptor(k, at, lab.goal[k], lit);
            else {
                double size = k == 0 ? 2.23 : 1.7;
                disc("mix" + k, at, lit, size);
                int count = Math.min(3, Integer.bitCount(lit));
                art("stars" + k, "twins" + (2 - k) + count, at.add(0, size * .62, .04), 2.25, .56);
                text(at.add(0, size * .62 + .58, 0), k == 0 ? "하늘" : "수면", GOLD, 1.12);
            }
        }
        art("skylight", "lamp7", o.add(-8, 9.39, 2.93), 1.21, .85);

        if (!lab.split) {
            Vec3 mark = o.add(LightLab.socketPoint(1));
            floor("prismMark", "twinsprism", new Vec3(mark.x, o.y + .045, mark.z), 1.92);
            if (lab.crossesPrismMark())
                floor("lightMark", "cueclear", new Vec3(mark.x, o.y + .053, mark.z), 2.28);
            else if (lab.room == 3) ring("redirect", lab.center(0).add(0, 0, -.21), 2.5);
        }
        if (lab.room == 5) {
            Vec3 engraving = lab.target[3].add(0, 0, .31);
            art("ink", lab.revealed ? "twinswater" : "twinsquiet", engraving, 2.06, 2.06);
            if (!lab.revealed) ring("silverHalo", lab.center(4).add(0, 0, -.2), 2.55);
        }
    }

    private void stars() {
        for (int k = 0; k < 3; k++) {
            double x = (k - 1) * 6;
            for (int j = 0; j < 5; j++) {
                boolean sky = LightLab.has(LightLab.SKY[k], j),
                        water = LightLab.has(LightLab.POOL[k], j);
                art(
                        "star" + k + j,
                        sky ? "star" : "ring",
                        o.add(x, 8.53 - j * .8, -8.78),
                        sky ? .67 : .26,
                        sky ? .67 : .26);
                art(
                        "pool" + k + j,
                        water ? "star" : "ring",
                        o.add(x, 3.84 - j * .76, -9.44),
                        water ? .65 : .25,
                        water ? .65 : .25);
                floor(
                        "poolFloor" + k + j,
                        water ? "star" : "ring",
                        o.add(x, .038, -7.4 + j * 1.17),
                        water ? .87 : .36);
            }
            boolean skyBlocked = LightLab.has(LightLab.SKY[k], lab.s[k]);
            boolean waterBlocked = LightLab.has(LightLab.POOL[k], lab.row[k]);
            String rim = lab.starPair(k) ? "cueclear" : "cuehalo";
            art(
                    "up" + k,
                    skyBlocked ? "cuecross" : rim,
                    o.add(x, 8.53 - lab.s[k] * .8, -8.71),
                    .93,
                    .93);
            art(
                    "down" + k,
                    waterBlocked ? "cuecross" : rim,
                    lab.target[k].add(0, 0, .33),
                    .91,
                    .91);
            floor(
                    "reflection" + k,
                    waterBlocked ? "cuecross" : rim,
                    o.add(x, .046, -7.4 + lab.row[k] * 1.17),
                    1.11);
            text(
                    lab.center(k).add(0, 1.39, 0),
                    Clues.pair(lab, k),
                    lab.starPair(k) ? GOLD : SILVER,
                    .73);
        }
    }

    private void sideWindows() {
        for (int i = 0; i < 4; i++) {
            Vec3 v = lab.target[i];
            plinth("window" + i, new Vec3(v.x, o.y, v.z));
            upright("frame" + i, "ring", v, 2.68);
            upright("goal" + i, "disc" + lab.goal[i], v.add(0, .64, 0), 1.2);
            upright("actual" + i, "disc" + lab.received[i], v.add(0, -.67, 0), 1.2);
            text(v.add(0, 1.7, 0), Clues.corners(i), GOLD, .9);
            if (lab.windowLit(i)) upright("glint" + i, "cueclear", v, 3.15);
        }
    }

    private void grids() {
        for (int i = 0; i < 5; i++) {
            floorLine(
                    "row" + i,
                    o.add(-7.55, .031, (i - 2) * 3),
                    o.add(7.55, .031, (i - 2) * 3),
                    "line",
                    .024);
            floorLine(
                    "column" + i,
                    o.add((i - 2) * 3, .032, -7.55),
                    o.add((i - 2) * 3, .032, 7.55),
                    "line",
                    .024);
        }
    }

    private void shadows() {
        grids();
        for (int k = 0; k < 5; k++) {
            for (int j = 0; j < 5; j++) {
                var v = lab.square(k, j).add(0, -1.15, 0);
                floor("pad" + k + j, "ring", v, 1.33);
                if (lab.s[k] != j)
                    sprite(
                            "n" + k + j,
                            "number" + (k + j + 1),
                            v.add(0, .02, 0),
                            1.02,
                            1.02,
                            FLAT,
                            0,
                            0);
            }
            var east = lab.square(4, k).add(3.56, .65, 0);
            upright(
                    "east" + k,
                    ((lab.masks[0] & (1 << k)) != 0 ? "cuemoon" : "cuenight"),
                    east,
                    1.15);
            upright("rim" + k, "ring", east, 1.55);
            var source = lab.square(0, k).add(-3.4, .24, 0);
            art("beam" + k, "lamp7", source, 1.32, 1.42);
            art("beamstand" + k, "pillar", source.add(0, -1.02, 0), 1, .85);
            int first = 0;
            while (first < 5 && lab.s[first] != k) first++;
            floorLine(
                    "lit" + k,
                    new Vec3(source.x, o.y + .052, source.z),
                    lab.square(first, k).add(0, -1.138, 0),
                    "stroke7",
                    .21);
            if (first < 5)
                floorLine(
                        "unlit" + k,
                        lab.square(first, k).add(0, -1.137, 0),
                        new Vec3(east.x, o.y + .053, east.z),
                        "shade",
                        .88);
            var from = lab.square(k, lab.s[k]).add(0, -1.132, 0);
            floorLine("oblique" + k, from, from.add(2, 0, -2), "shade", .81);
        }
        for (int j = 0; j < 9; j++) {
            int k = Math.min(4, j);
            var p = lab.square(k, j - k).add(1.45, -1.125, -1.45);
            boolean engraved = (LightLab.DIAGONAL_SEALS & (1 << j)) != 0;
            boolean cast = (lab.masks[1] & (1 << j)) != 0;
            if (engraved) floor("goal" + j, cast ? "cueclear" : "cuehalo", p, 2.28);
            else if (cast) floor("spill" + j, "cuecross", p, 2.08);
            floor("mark" + j, cast ? "cuemoon" : "cuenight", p.add(0, .01, 0), 1.32);
            text(p.add(0, .48, 0), "" + (j + 1), GOLD, .84);
        }
    }

    private void maze(int back) {
        grids();
        for (int k = 0; k < 3; k++) {
            var source = lab.node(-1, 2 * k);
            plinth("in" + k, source.add(0, -1.85, 0));
            art("in" + k, "lamp" + (1 << k), source, 1.16, 1.25);
            text(source.add(0, 1.09, 0), MARK[1 << k] + " 광원", INK[1 << k], .76);
            if (lab.exitLit(k)) upright("lit" + k, "cueclear", lab.target[k], 1.81);
            if (k == back) {
                int n = 0;
                upright("tracing", "cuehalo", lab.target[k], 2.18);
                for (var s : lab.reverse(k).segments()) {
                    Vec3 d = s.to().subtract(s.from());
                    double length = d.horizontalDistance();
                    if (length < .25) continue;
                    int steps = Math.max(1, (int) Math.ceil(length / 1.25));
                    for (int j = 0; j < steps && n < 48; j++) {
                        var p = s.from().lerp(s.to(), (j + .5) / steps);
                        if (Math.abs(p.x - o.x) > 11 || Math.abs(p.z - o.z) > 11) break;
                        sprite(
                                "step" + n++,
                                "cuetrack",
                                new Vec3(p.x, o.y + .065, p.z),
                                .61,
                                .61,
                                FLAT,
                                Math.atan2(-d.z, d.x),
                                0);
                    }
                }
            }
        }
    }

    private void eclipse() {
        for (int i = 0; i < 9; i++) {
            Vec3 v = lab.moon(i);
            disc("lit" + i, v, lab.received[i], 1.53);
            if (lab.goal[i] < 0) continue;
            Vec3 p = o.add((i % 3 - 1) * 2.5, .065, -7 + i / 3 * 2.1);
            boolean aligned = lab.goal[i] == lab.received[LightLab.reflect(i)];
            floor("engraving" + i, aligned ? "cueclear" : "ring", p, 2.14);
            if (aligned)
                art(
                        "echo" + i,
                        "cueclear",
                        lab.moon(LightLab.reflect(i)).add(0, 0, .04),
                        1.65,
                        1.65);
            floor("expected" + i, "disc" + lab.goal[i], p.add(0, .011, -.49), 1.03);
            floor(
                    "reality" + i,
                    "disc" + lab.received[LightLab.reflect(i)],
                    p.add(0, .012, .49),
                    1.03);
        }
        for (int i = 0; i < 3; i++) {
            var pos = lab.sun(i);
            plinth("sun" + i, new Vec3(pos.x, o.y, pos.z));
            art("sun" + i, "lamp" + (1 << i), pos, 1.15, 1.36);
            double h = pos.y - o.y - 1;
            art("support" + i, "pillar", new Vec3(pos.x, o.y + 1 + h / 2, pos.z), 1, h);
            for (int j = 0; j < 9; j++)
                floor(
                        "shadow" + i + j,
                        "disc" + ((lab.masks[i] & (1 << j)) == 0 ? 0 : 1 << i),
                        lab.pivot(i * 2).add((j % 3 - 1) * .51, -1.79, -2 + j / 3 * .51),
                        .48);
        }
    }

    void show(LightLab next, int backRay, int lantern, int reading) {
        if (symbols) {
            lab = next;
            controls();
            text(
                    o.add(0, 7, -9.6),
                    NAMES[lab.room] + "\n" + VERSE[lab.room].replaceFirst("(?<=[.?!]) +", "\n"),
                    GOLD,
                    1.62);
            text(
                    o.add(0, 2.45, -9.6),
                    Diagram.read(lab, backRay, lantern, reading),
                    0xf9f9f9,
                    1.62);
            finish();
            return;
        }
        if (lab != next) optics(next);
        set();
        controls();
        mounts();
        switch (lab.room) {
            case 1 -> {
                art("dial", "astrolabe", lab.target[0].add(0, 0, -.25), 5, 5);
                art("target", "cuehalo", lab.target[0].add(0, 0, .15), 3.48, 3.48);
                text(lab.center(0).add(0, 1.46, 0), "우클릭   ·   회전", SILVER, .78);
                floor("sun", "ring", o.add(0, 11.95, 1), 5.7);
                floor("altar", "astrolabe", o.add(0, .042, 1), 4.5);
            }
            case 2 -> {
                for (int i = 0; i < 3; i++)
                    if ((lab.s[0] & (1 << i)) != 0)
                        floor("hue" + i, "disc" + (1 << i), lab.pivot(i).add(0, -1.8, -1.23), .76);
                floor("shadow", "ashring", o.add(0, .041, 0), 3.4);
                for (int i = 0; i < 3; i++) {
                    int color = (lab.s[0] & (1 << i));
                    Vec3 spot = o.add((i - 1) * 1.64, 5.35, -9.07);
                    if (color != 0) disc("seed" + i, spot, color, 1.24);
                    else art("seed" + i, "ashring", spot, 1.24, 1.24);
                }
                if (lab.active) floor("touch", "cueclear", o.add(0, 1.036, 0), 1.86);
            }
            case 3, 5 -> scatter();
            case 4 -> {
                art("fire", "lamp3", o.add(-8, 6.2, -5), 1, 1);
                art("arch", "astrolabe", lab.center(1).add(0, -.2, -.6), 3.95, 3.95);
                if (lab.revealed) {
                    receptor(0, lab.target[0].add(0, 0, .27), lab.goal[0], lab.received[0]);
                    ring("litDial", lab.pivot(1).add(0, 0, -.22), 2.28);
                } else ring("fireDial", lab.center(0).add(0, 0, -.22), 2.28);
            }
            case 6 -> stars();
            case 7 -> sideWindows();
            case 8 -> {
                art("paper", "debt", o.add(0, 4.25, -9.8), 4.5, 6.44);
                for (int i = 0; i < 5; i++) {
                    text(o.add(2.9, LightLab.HEIGHTS[i] - .1, -9.5), "" + (i + 1), GOLD, 1.1);
                    if (lab.received[i] != 0)
                        art(
                                "stroke" + i,
                                "stroke" + lab.received[i],
                                o.add(0, LightLab.HEIGHTS[i], -9.21),
                                1.42,
                                .41);
                }
                art("lampSign", "cuelamp", o.add(8, 2.79, -3), 1.47, 1.47);
                art("lampTwin", "cuelamp", lab.pivot(3).add(0, 1.82, 0), 1.24, 1.24);
                text(
                        o.add(8, 1.61, -3),
                        reading == 0 ? "────────" : Clues.ink(reading),
                        SILVER,
                        .87);
                for (int i = 0; i < 2; i++) {
                    if ((round.save.readMask & (1 << i)) != 0)
                        text(
                                o.add(0, 1.64 - .49 * i, -9.04),
                                Clues.ink(i == 0 ? 3 : 6),
                                SILVER,
                                .88);
                }
            }
            case 9 -> shadows();
            case 10 -> maze(backRay);
            case 11 -> eclipse();
        }
        finish();
    }

    void pulse(double radius) {
        if (!symbols)
            scene.wave(serial++, Qfx.effects().now(), point(o.add(0, .15, 0)), radius, viewers);
    }

    void complete(LightLab l) {
        // Leave the solved optical path present as the owner walks through it.
        for (var v : bounds.values()) holder.removeElement(v.element());
        bounds.clear();
        art("door", "portal", o.add(0, 2.1, -11.32), 3.83, 4.22);
        art("lightdoor", "glow", o.add(0, 2, -10.95), 4, 5);
        text(
                o.add(0, 1.83, -10.6),
                l.room == 11
                        ? (round.save.canWatch() ? "답장을 품고   ·   관전하기" : "나의 천문대로")
                        : "다음 밤으로   ›",
                0xffffff,
                1.08);
        holder.tick();
    }

    @Override
    public void close() {
        guests.clear();
        holder.destroy();
        scene.close();
        nodes.clear();
        bounds.clear();
    }
}
