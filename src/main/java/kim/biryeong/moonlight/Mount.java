package kim.biryeong.moonlight;

import net.minecraft.world.phys.Vec3;

import qfx.OpticalObject.Pose;

/** Immutable, local to one room. Null angles keep the room's indexed settings. */
record Mount(double x, double z, Double yaw, Double pitch) {
    static final int GLASS = 7, RELAY = 19;
    static final int SIZE = 8;

    static Mount[] empty() {
        return new Mount[SIZE];
    }

    static boolean portable(int room, int slot) {
        return slot == GLASS && FloorPlan.hasPrism(room);
    }

    static int key(int room, int slot) {
        if (slot == GLASS) return FloorPlan.SOCKET;
        if (room == 4 && slot == 1 || room == 5 && slot == 0) return RELAY;
        return room == 5 ? slot - 1 : slot;
    }

    static int slot(int room, int key) {
        if (key == FloorPlan.SOCKET && FloorPlan.hasPrism(room)) return GLASS;
        if (key == RELAY) return room == 4 ? 1 : room == 5 ? 0 : -1;
        if (key < 0) return -1;
        return switch (room) {
            case 1, 4 -> key == 0 ? 0 : -1;
            case 3 -> key < 4 ? key : -1;
            case 5 -> key < 4 ? key + 1 : -1;
            case 6, 8 -> key < 3 ? key : -1;
            case 10 -> key < 7 ? key : -1;
            default -> -1;
        };
    }

    static boolean valid(int r, Mount[] all) {
        if (all == null || all.length != SIZE) return false;
        for (int i = 0; i < SIZE; i++) {
            var a = all[i];
            if (a == null) continue;
            if (slot(r, key(r, i)) != i
                    || !a.inside()
                    || (a.yaw == null) != (a.pitch == null)
                    || a.yaw != null && (!(Math.abs(a.yaw) <= 180) || !(Math.abs(a.pitch) <= 90)))
                return false;
        }
        return true;
    }

    boolean inside() {
        return Math.abs(x) <= 10.6 && z >= -9.25 && z <= 10.6 && !(Math.abs(x) < 2 && z < -8);
    }

    Mount move(double x, double z) {
        return new Mount(x, z, yaw, pitch);
    }

    Mount rotate(double a, double b) {
        return new Mount(x, z, Math.IEEEremainder(a, 360.), Math.clamp(b, -90., 90.));
    }

    Mount indexed() {
        return new Mount(x, z, null, null);
    }

    Pose orient(Pose fallback) {
        return yaw == null ? fallback : fallback.rotate(yaw, pitch, 0);
    }

    Vec3 at(Vec3 origin, double height) {
        return origin.add(x, height, z);
    }

    static int body(int i) {
        return i == GLASS ? 1 : i + 10;
    }
}
