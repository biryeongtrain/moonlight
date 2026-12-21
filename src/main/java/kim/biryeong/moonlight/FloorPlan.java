package kim.biryeong.moonlight;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * All coordinates are local to the floor. A socket, its model, its input and its rays share a
 * centre.
 */
final class FloorPlan {
    static final int SOCKET = 20, REVERSE = 30;
    static final int[][][] POINTS = {
        {},
        {{0, 1}},
        {{-7, 4}, {0, -6}, {7, 4}, {0, 0}},
        {{-8, 3}, {7, -2}, {3, -2}, {3, -6}},
        {{-6, 4}, {6, 4}},
        {{7, -2}, {3, -2}, {3, -6}, {-8, -4}},
        {{-6, -1}, {0, 4}, {6, -1}},
        {{-7, -7}, {7, -7}, {7, 7}, {-7, 7}},
        {{-6, 3}, {0, 7}, {6, 3}, {-8, -3}},
        {{-6, 0}, {-3, 0}, {0, 0}, {3, 0}, {6, 0}, {0, -9}},
        {{0, -6}, {0, -3}, {6, -3}, {0, 0}, {-3, 3}, {0, 3}, {6, 6}},
        {{-5, -2}, {-6, -1}, {-2, 3}, {-1, 4}, {5, -2}, {6, -1}, {0, -9}}
    };
    static final int[][] SOCKETS = {{4, 8}, {-4, 3}, {-4, -3}};
    static final int[][] OUTLETS = {{6, -9}, {-3, 9}, {9, -3}};

    static boolean hasPrism(int room) {
        return room == 3 || room == 5;
    }

    static int[] actions(int r) {
        int n = Puzzle.count(r), extra = hasPrism(r) ? 1 : r == 10 ? 3 : 0;
        int[] ids = new int[n + extra];
        for (int k = 0; k < ids.length; k++)
            ids[k] = k < n ? k : (r == 10 ? REVERSE : SOCKET) + k - n;
        return ids;
    }

    static BlockPos base(int r, int[] s, int k) {
        int[] point =
                k >= REVERSE
                        ? OUTLETS[k - REVERSE]
                        : k >= SOCKET ? SOCKETS[k - SOCKET] : POINTS[r][k];
        return new BlockPos(point[0], 0, r == 9 && k < 5 ? (s[k] - 2) * 3 : point[1]);
    }

    static Vec3 pivot(int r, int[] s, int k) {
        BlockPos p = base(r, s, k);
        return new Vec3(p.getX(), 1.85, p.getZ());
    }

    static boolean well(int r, int x, int z) {
        int a = Math.abs(x);
        if (r == 5)
            return (z >= -6
                    && z <= 6
                    && a <= 7
                    && Math.abs(z) != 4
                    && x != -4
                    && x != 3
                    && z != 0
                    && a >= 1
                    && z != -2);
        if (r == 6)
            return a >= 1 && a <= 7 && z >= -7 && z <= 5 && a != 6 && z != -1 && z != 4 && z != -5;
        if (r == 11)
            return a >= 1
                    && !(x == -2 && z == 3)
                    && a <= 7
                    && z >= -7
                    && z <= 5
                    && a != 5
                    && a != 6
                    && z != -2
                    && z != 4
                    && z != 0;
        return false;
    }

    private FloorPlan() {}
}
