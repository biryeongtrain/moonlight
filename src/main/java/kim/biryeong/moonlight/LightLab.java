package kim.biryeong.moonlight;

import static qfx.BeamTrace.Event.*;
import static qfx.OpticalObject.*;

import net.minecraft.world.phys.Vec3;

import qfx.*;

import java.util.*;

/**
 * A fresh, server-thread optical snapshot for one settled configuration. Units are blocks. The same
 * bench is projected by QFX. Every directional sensor checks actual terminations.
 */
final class LightLab {
    final Vec3 origin;
    final Optics bench;
    final int room;
    final int[] s;
    final int[] received = new int[24], goal = new int[24], row = new int[5];
    final Vec3[] target = new Vec3[24];
    final List<BeamTrace.Ray> sources = new ArrayList<>();
    final List<BeamTrace> traces = new ArrayList<>();
    final List<Vec3> mirrors = new ArrayList<>();
    final int[] masks = new int[3];
    boolean win, active, split, revealed, blocked;
    int score;
    static final int[][] SKY = {{0, 2}, {1, 4}, {0, 3}}, POOL = {{0, 3}, {1, 2}, {0, 3}};
    static final int[][] NODES = {{2, 0}, {2, 1}, {4, 1}, {2, 2}, {1, 3}, {2, 3}, {4, 4}};
    static final int[][] PORTS = {{4, -1}, {1, 5}, {5, 1}};
    static final int[] RGB = {
        0, 0xff0000, 0x00ff00, 0xffff00, 0x0000ff, 0xff00ff, 0x00ffff, 0xffffff
    };
    private static final Vec3[][] FOCI = calibrate();
    final int socket;
    final boolean carrying;
    final int lifted;
    final Mount[] mounts;
    final Vec3[] homes = new Vec3[Mount.SIZE];
    Vec3 glass;

    Vec3 center(int i) {
        return i == Mount.GLASS ? glass : mirrors.get(i);
    }

    Mount mount(int i) {
        if (mounts[i] != null) return mounts[i];
        Vec3 p = center(i).subtract(origin);
        return new Mount(p.x, p.z, null, null);
    }

    Vec3 locate(int i, Vec3 p) {
        homes[i] = p.subtract(origin);
        // Old saves may contain displaced mirrors. Preserve only their manual angles.
        if (!Mount.portable(room, i)) {
            Mount old = mounts[i];
            if (old != null)
                mounts[i] = old.yaw() == null ? null : old.move(homes[i].x, homes[i].z);
            return p;
        }
        return mounts[i] == null ? p : mounts[i].at(origin, homes[i].y);
    }

    LightLab(int room, int[] values, Vec3 origin, OpticalTerrain terrain) {
        this(room, values, origin, terrain, 1, false);
    }

    LightLab(
            int room,
            int[] values,
            Vec3 origin,
            OpticalTerrain terrain,
            int socket,
            boolean carrying) {
        this(room, values, origin, terrain, socket, Mount.empty(), carrying ? Mount.GLASS : -1);
    }

    LightLab(
            int room,
            int[] values,
            Vec3 origin,
            OpticalTerrain terrain,
            int socket,
            Mount[] mounts,
            int lifted) {
        this(room, values, origin, terrain, socket, mounts, lifted, false);
    }

    LightLab(
            int room,
            int[] values,
            Vec3 origin,
            OpticalTerrain terrain,
            int socket,
            Mount[] mounts,
            int lifted,
            boolean poolAwake) {
        this.mounts = mounts.clone();
        this.lifted = Mount.portable(room, lifted) ? lifted : -1;
        this.socket = socket;
        this.carrying = this.lifted >= 0;
        this.room = room;
        s = values.clone();
        this.origin = origin;
        this.terrain = terrain;
        bench = new Optics(terrain);
        switch (room) {
            case 1 -> altar();
            case 2 -> restore();
            case 3, 5 -> splitRoom(poolAwake);
            case 4 -> reveal();
            case 6 -> stars();
            case 7 -> windows();
            case 8 -> stroke();
            case 9 -> shadows();
            case 10 -> maze();
            case 11 -> eclipse();
            default -> throw new IllegalArgumentException("room");
        }
        if (carrying || bench.paths().truncated() || blocked) {
            win = false;
            active = false;
        }
    }

    Vec3 at(double x, double y, double z) {
        return origin.add(x, y, z);
    }

    static Vec3 normal(Vec3 in, Vec3 out) {
        return in.normalize().subtract(out.normalize()).normalize();
    }

    private void mirror(Vec3 p, Vec3 n, double width) {
        int i = mirrors.size();
        p = locate(i, p);
        mirrors.add(p);
        n = n.normalize();
        Pose pose =
                new Pose(
                        p,
                        new Vec3(width, width, .02),
                        Math.toDegrees(Math.atan2(-n.x, n.z)),
                        Math.toDegrees(-Math.asin(n.y)),
                        0);
        if (mounts[i] != null && mounts[i].yaw() != null) {
            pose = mounts[i].orient(pose);
            n = Vec3.directionFromRotation((float) pose.pitch(), (float) pose.yaw());
        }
        bench.put(10 + i, new OpticalObject(Kind.MIRROR, pose.move(p.add(n.scale(.01))), 0xc9e8fa));
    }

    private void aim(Vec3 start, Vec3 p, Vec3 end, double width) {
        mirror(p, normal(p.subtract(start), end.subtract(p)), width);
    }

    private void block(int id, Vec3 pos, double w, double h, double depth) {
        bench.put(
                30 + id,
                new OpticalObject(Kind.BLOCK, new Pose(pos, new Vec3(w, h, depth)), 0x987147));
    }

    private void sensor(int id, Vec3 p, int color) {
        target[id] = p;
        goal[id] = color;
        bench.put(
                50 + id,
                new OpticalObject(
                        Kind.PANEL,
                        new Pose(
                                p,
                                room == 8 ? new Vec3(.055, .055, .045) : new Vec3(.42, .42, .32)),
                        color == 0 ? 0x29283a : Puzzle.INK[color]));
    }

    private void ray(Vec3 from, Vec3 toward, int mask) {
        var r = new BeamTrace.Ray(from, toward.subtract(from), RGB[mask], 55, 1.08, 12);
        sources.add(r);
        bench.beam(sources.size(), r);
    }

    static int channel(int rgb) {
        return ((rgb & 0xff0000) != 0 ? 1 : 0)
                | ((rgb & 0xff00) != 0 ? 2 : 0)
                | ((rgb & 255) != 0 ? 4 : 0);
    }

    private void read() {
        while (traces.size() < sources.size()) {
            var tr = bench.traceBeam(sources.get(traces.size()));
            traces.add(tr);
            if (tr.truncated()) blocked = true;
            for (var seg : tr.segments()) {
                int n = seg.objectId() - 50;
                if (seg.event() == ABSORB && n >= 0 && n < target.length && seg.power() >= .70)
                    received[n] |= channel(seg.rgb());
            }
        }
    }

    private boolean exact(int count) {
        for (int i = 0; i < count; i++) if (received[i] == goal[i]) score++;
        return score == count;
    }

    private boolean route(int ray, int... ids) {
        var path = traces.get(ray).segments();
        if (path.size() != ids.length) return false;
        for (int i = 0; i < ids.length; i++)
            if (path.get(i).objectId() != ids[i]
                    || path.get(i).event() != (i == ids.length - 1 ? ABSORB : REFLECT))
                return false;
        return true;
    }

    Vec3 pivot(int k) {
        return origin.add(FloorPlan.pivot(room, s, k));
    }

    private void altar() {
        Vec3 a = at(0, 11.94, 1), p = pivot(0);
        sensor(0, at(0, 4.45, -9.9), 7);
        Vec3 end =
                switch (s[0]) {
                    case 0 -> at(-11, 2, -4);
                    case 1 -> at(-5, 6, -10);
                    case 2 -> target[0];
                    default -> at(7, .1, 4);
                };
        aim(a, p, end, 1.42);
        ray(a, p, 7);
        read();
        win = exact(1) && route(0, 10, 50);
    }

    Vec3 lamp(int k) {
        return pivot(k);
    }

    private void restore() {
        // Sensor is in front of the clickable stone, facing the inward lamps.
        if (s[1] != 0) {
            sensor(0, at(0, 1.26, 0), s[1]);
            ray(lamp(Integer.numberOfTrailingZeros(s[1])), target[0], s[1]);
            read();
            active = (s[0] & s[1]) == 0 && exact(1) && route(0, 50);
        }
        win = s[0] == 7 && s[1] == 0;
    }

    static OpticalObject prism(Vec3 center) {
        return new OpticalObject(
                Kind.PRISM, new Pose(center, new Vec3(1.6, 1.24, 1.39)), 0x6dcaff, 1.425, .096);
    }

    static Vec3 socketPoint(int k) {
        int[] a = FloorPlan.SOCKETS[k];
        return new Vec3(a[0], 1.89, a[1]);
    }

    // Derive actual exit directions from the same glass as the player's movable prism.
    private static Vec3[][] calibrate() {
        var ideal = new Optics();
        ideal.put(1, prism(socketPoint(1)));
        var trace =
                ideal.traceBeam(
                        new BeamTrace.Ray(
                                new Vec3(-8, 1.89, 2.93), new Vec3(1, 0, 0), 0xffffff, 15));
        Vec3[][] f = new Vec3[3][2];
        for (var seg : trace.segments())
            if (seg.event() == RANGE) {
                int k = Integer.numberOfTrailingZeros(channel(seg.rgb()));
                f[k][0] = seg.from();
                f[k][1] =
                        seg.to()
                                .add(
                                        seg.to()
                                                .subtract(seg.from())
                                                .normalize()
                                                .scale(new double[] {1, -2.6, .55}[k]));
            }
        for (var v : f) Objects.requireNonNull(v[1], "missing external ray");
        return f;
    }

    private void splitRoom(boolean poolAwake) {
        boolean mix = room == 5;
        if (mix) {
            sensor(0, at(0, 4.6, -9.8), 3);
            sensor(1, at(-7, 1.68, -9.8), 4);
            sensor(3, at(-7, 4.96, -9.8), 7);
        } else {
            sensor(0, at(-7, 3.85, -9.8), 4);
            sensor(1, at(0, 4.75, -9.8), 1);
            sensor(2, at(7, 3.85, -9.8), 2);
        }
        Vec3 a = at(-8, 8.96, 2.93), p = at(-8, 1.89, 2.93);
        aim(a, p, mix || s[0] == 1 ? at(-4, 1.89, 2.93) : at(-11, 1.38, 6), 1.25);
        glass = locate(Mount.GLASS, origin.add(socketPoint(socket)));
        if (lifted != Mount.GLASS) {
            var g = prism(glass);
            Mount m = mounts[Mount.GLASS];
            bench.put(1, m == null ? g : g.at(m.orient(g.pose())));
        }
        for (int k = 0; k < 3; k++)
            aim(origin.add(FOCI[k][0]), origin.add(FOCI[k][1]), target[s[k + (mix ? 0 : 1)]], .99);
        ray(a, p, 7);
        if (mix) {
            Vec3 fire = at(-9, 6, 0), silver = pivot(3);
            aim(fire, silver, s[3] == 1 ? target[3] : at(-11, 1.5, -4), 1.15);
            ray(fire, silver, 7);
        }
        read();
        var t = traces.getFirst().segments();
        split =
                lifted != Mount.GLASS
                        && t.size() >= 5
                        && t.getFirst().event() == REFLECT
                        && t.getFirst().objectId() == 10
                        && t.get(1).event() == ENTER
                        && t.stream()
                                        .filter(v -> v.event() == EXIT && v.objectId() == 1)
                                        .mapToInt(v -> channel(v.rgb()))
                                        .reduce(0, (x, y) -> x | y)
                                == 7;
        // Once the water has been illuminated, the engraving survives changes to the mirror.
        revealed = mix && (poolAwake || (!carrying && !blocked && route(1, 14, 53)));
        boolean routed = true;
        for (int k = 0; k < 3; k++) {
            int index = k;
            routed &=
                    t.stream()
                            .anyMatch(
                                    v ->
                                            v.objectId() >= 11
                                                    && v.objectId() <= 13
                                                    && channel(v.rgb()) == (1 << index)
                                                    && v.event() == REFLECT);
        }
        win = exact(mix ? 2 : 3) && split && routed && (!mix || revealed);
    }

    private void reveal() {
        Vec3 fire = at(-8, 6.2, -5), a = pivot(0), silver = at(-4, 3, -6);
        sensor(0, at(7, 2.65, -9.8), 4);
        aim(fire, a, s[0] == 1 ? silver : at(-11, s[0] == 0 ? 2.5 : 7, 0), 1.3);
        aim(a, silver, target[0], 1.55);
        ray(fire, a, 7);
        read();
        revealed = route(0, 10, 11, 50);
        if (!revealed) goal[0] = 0;
        if (s[1] != 0 && revealed) {
            ray(pivot(1), target[0], 1 << (s[1] - 1));
            read();
        }
        // The white reveal beam must never contaminate the separate coloured input.
        received[0] =
                revealed && sources.size() == 2 && route(1, 50)
                        ? channel(traces.get(1).segments().getLast().rgb())
                        : 0;
        win = revealed && exact(1);
    }

    static boolean has(int[] group, int i) {
        for (int v : group) if (v == i) return true;
        return false;
    }

    boolean starPair(int i) {
        return !has(SKY[i], s[i]) && !has(POOL[i], row[i]) && received[i] == goal[i];
    }

    // Use the physical beam when the relay has been moved or tilted by hand.
    boolean crossesPrismMark() {
        if (room != 3 && room != 5) return false;
        var path = traces.getFirst().segments();
        if (path.size() < 2 || path.getFirst().objectId() != 10) return false;
        var ray = path.get(1);
        Vec3 p = origin.add(socketPoint(1));
        Vec3 d = ray.to().subtract(ray.from());
        double t = p.subtract(ray.from()).dot(d) / Math.max(1.e-9, d.lengthSqr());
        return t >= 0 && t <= 1 && ray.from().add(d.scale(t)).distanceToSqr(p) <= .36;
    }

    private void stars() {
        for (int i = 0; i < 3; i++) {
            int j = s[i];
            double x = (i - 1) * 6;
            row[i] = 4 - j;
            sensor(i, at(x, 3.84 - row[i] * .76, -9.65), 1 << i);
            var a = at(x, 8.53 - j * .8, -8.85);
            var b = pivot(i);
            aim(a, b, target[i], 1.15);
            ray(a, b, 1 << i);
            if (has(SKY[i], j) || has(POOL[i], row[i])) blocked = true;
        }
        read();
        win = exact(3);
    }

    Vec3 corner(int i) {
        return pivot(i);
    }

    int color(int i) {
        return (i < 2 ? new int[] {1, 2, 4} : new int[] {3, 5, 6})[s[i]];
    }

    private void windows() {
        for (int i = 0; i < 4; i++) {
            int n = (i + 1) % 4;
            Vec3 a = corner(i), b = corner(n);
            sensor(i, a.lerp(b, .5).add(0, .66, 0), new int[] {3, 6, 7, 5}[i]);
            ray(a, target[i], color(i));
            ray(b, target[i], color(n));
        }
        read();
        win = exact(4);
        // A redundant shared bit can hide a missing incident ray in an OR mask.
        for (int i = 0; i < 4; i++) win &= windowLit(i);
    }

    boolean windowLit(int i) {
        return received[i] == goal[i] && route(i * 2, 50 + i) && route(i * 2 + 1, 50 + i);
    }

    static final double[] HEIGHTS = {6.42, 5.32, 4.46, 3.76, 1.92};

    private void stroke() {
        for (int i = 0; i < 5; i++) sensor(i, at(0, HEIGHTS[i], -9.34), i == 3 ? 7 : 0);
        for (int i = 0; i < 3; i++) {
            row[i] = (new int[] {1, 3, 4}[i] + s[i] + s[(i + 2) % 3]) % 5;
            Vec3 source = pivot(i).add(0, 7, 0);
            aim(source, pivot(i), target[row[i]], 1.1);
            ray(source, pivot(i), 1 << i);
        }
        read();
        // The centre collector spreads its actual incident spectrum along the ink.
        // A wall can interrupt just one tip, so test both ends independently.
        if (received[3] != 0) {
            for (int i = 0; i < 2; i++) {
                int sign = 2 * i - 1;
                sensor(5 + i, target[3].add(.61 * sign, 0, .15), 7);
                ray(target[3].add(0, 0, .15), target[5 + i], received[3]);
            }
            read();
        }
        win = exact(5) && received[5] == 7 && received[6] == 7 && route(3, 55) && route(4, 56);
    }

    Vec3 square(int i, int j) {
        return at((i - 2) * 3, 1.19, (j - 2) * 3);
    }

    static final int DIAGONAL_SEALS = 100;

    private void shadows() {
        for (int i = 0; i < 5; i++) block(i, square(i, s[i]), .94, 2.24, .94);
        // Parallel horizontal and diagonal projections. Verify the unobstructed
        // path as well so a terrain occluder cannot impersonate a shutter.
        for (int i = 0; i < 5; i++) if (shade(square(-1, i), square(5, i))) masks[0] |= 1 << i;
        for (int d = 0; d < 9; d++) {
            int lo = Math.max(0, d - 4), hi = Math.min(4, d);
            Vec3 dir = new Vec3(1.3, 0, -1.3);
            if (shade(square(lo, d - lo).subtract(dir), square(hi, d - hi).add(dir)))
                masks[1] |= 1 << d;
        }
        if (masks[0] == 31 && masks[1] == DIAGONAL_SEALS) latch();
    }

    private boolean shade(Vec3 a, Vec3 b) {
        if (!clearTerrain(a, b)) blocked = true;
        return !bench.visibility(a, b);
    }

    private void latch() {
        if (s[s.length - 1] == 1) win = true;
        else active = true;
    }

    Vec3 node(int x, int y) {
        return at((x - 2) * 3, 1.85, (y - 2) * 3);
    }

    BeamTrace reverse(int i) {
        int[] slot = PORTS[i];
        Vec3 dir = new Vec3(slot[0] == 5 ? -1 : 0, 0, slot[1] == -1 ? 1 : slot[1] == 5 ? -1 : 0);
        return bench.traceBeam(
                new BeamTrace.Ray(target[i].add(dir.scale(.3)), dir, 0xffffff, 55, 1.08, 12));
    }

    boolean exitLit(int k) {
        return received[k] == (1 << k)
                && traces.get(k).segments().getLast().objectId() == 50 + k
                && traces.get(k).segments().stream().anyMatch(s -> s.event() == REFLECT);
    }

    private void maze() {
        for (int k = 0; k < 7; k++) {
            Vec3 p = node(NODES[k][0], NODES[k][1]);
            Vec3 n = new Vec3(1, 0, s[k] == 1 ? -1 : 1).normalize();
            mirror(p, n, 1.34);
        }
        for (int k = 0; k < 3; k++) {
            sensor(k, node(PORTS[k][0], PORTS[k][1]), 1 << k);
            ray(node(-1, 2 * k), node(0, 2 * k), 1 << k);
        }
        read();
        win = exact(3) && exitLit(0) && exitLit(1) && exitLit(2);
    }

    Vec3 moon(int i) {
        return at((i % 3 - 1) * 1.6, 7.55 - i / 3 * 1.62, -9.83);
    }

    Vec3 sun(int k) {
        return at(k == 1 ? -3 : (k - 1) * 7, k == 1 ? 3.55 : 2.4, k == 1 ? 8 : 1);
    }

    private void eclipse() {
        for (int k = 0; k < 3; k++) {
            int offset = new int[] {0, 1, 3, 4}[s[2 * k]], piece = 0;
            for (int r = 0; r < 4; r++)
                if (r != s[k * 2 + 1]) {
                    int cell = offset + new int[] {0, 1, 4, 3}[r];
                    var p = sun(k).lerp(moon(cell), .27);
                    block(3 * k + piece++, p, .39, .39, .036);
                    masks[k] |= 1 << cell;
                }
        }
        for (int i = 0; i < 9; i++) {
            target[i] = moon(i);
            for (int k = 0; k < 3; k++) if (!shade(sun(k), target[i])) received[i] |= 1 << k;
        }
        Arrays.fill(goal, -1);
        // Indices here are the engraved water cells, not the sky image.
        goal[1] = 3;
        goal[2] = 7;
        goal[3] = 2;
        goal[4] = 0;
        goal[7] = 6;
        for (int i = 0; i < 9; i++) if (goal[i] >= 0 && goal[i] == received[reflect(i)]) score++;
        if (score == 5) latch();
    }

    static int reflect(int i) {
        return i % 3 + 3 * (2 - i / 3);
    }

    final OpticalTerrain terrain;

    private boolean clearTerrain(Vec3 a, Vec3 b) {
        Vec3 d = b.subtract(a);
        return terrain.distance(a, d.normalize(), d.length()) >= d.length();
    }
}
