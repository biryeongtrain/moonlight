package kim.biryeong.moonlight;

import static net.minecraft.world.level.block.Blocks.*;

import eu.pb4.polymer.core.api.block.PolymerBlock;

import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Chunks, frame, permanent inlays and actual clickable blocks for one room. */
final class Vault {
    // Leave 0.3 structures intact below the new hall when opening an existing save.
    static final int Y = 112;
    static final int FLAGS =
            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    static final Block[] SIGIL = new Block[8];

    static final class Stone extends Block implements PolymerBlock {
        final Block skin;

        Stone(BlockBehaviour.Properties properties, Block skin) {
            super(properties);
            this.skin = skin;
        }

        @Override
        public BlockState getPolymerBlockState(BlockState state, PacketContext ctx) {
            return skin.defaultBlockState();
        }
    }

    static void prepare() {
        for (int i = 1; i <= 11; i++) layouts.computeIfAbsent(i, Vault::layout);
    }

    static void register() {
        Registry.register(BuiltInRegistries.TICKET_TYPE, Moonlight.id("build"), BUILD);
        var textures =
                new Block[] {
                    POLISHED_DEEPSLATE,
                    GLAZED_TERRACOTTA.red(),
                    GLAZED_TERRACOTTA.green(),
                    GILDED_BLACKSTONE,
                    GLAZED_TERRACOTTA.blue(),
                    GLAZED_TERRACOTTA.magenta(),
                    GLAZED_TERRACOTTA.cyan(),
                    CHISELED_QUARTZ_BLOCK
                };
        for (int i = 0; i < 8; i++) {
            var id = Moonlight.id("seal_" + i);
            var key = ResourceKey.create(Registries.BLOCK, id);
            SIGIL[i] =
                    Registry.register(
                            BuiltInRegistries.BLOCK,
                            id,
                            new Stone(
                                    BlockBehaviour.Properties.of()
                                            .setId(key)
                                            .strength(-1, 3600000)
                                            .noLootTable(),
                                    textures[i]));
        }
    }

    BlockPos control(int[] state, int key) {
        return base.offset(FloorPlan.base(room, state, key));
    }

    static BlockPos position(int slot, int r) {
        // 64 chunks per grid step. Alternate rows in the same 192 x 192 estate.
        int ring = (int) Math.ceil((Math.sqrt(slot + 1) - 1) / 2);
        int t = slot - (2 * ring - 1) * (2 * ring - 1), w = 2 * ring;
        int gx = ring, gz = ring - 1 - t;
        if (t >= w) {
            gx = ring - 1 - (t - w);
            gz = -ring;
        }
        if (t >= 2 * w) {
            gx = -ring;
            gz = -ring + 1 + t - 2 * w;
        }
        if (t >= 3 * w) {
            gx = -ring + 1 + t - 3 * w;
            gz = ring;
        }
        int col = (r - 1) % 4, row = (r - 1) / 4;
        if (row == 1) col = 3 - col;
        return new BlockPos(1024 * gx - 48 + 32 * col, Y, 1024 * gz + 32 - 32 * row);
    }

    static Vec3 origin(BlockPos base) {
        return Vec3.atBottomCenterOf(base);
    }

    static final TicketType BUILD =
            new TicketType(0, TicketType.FLAG_LOADING | TicketType.FLAG_KEEP_DIMENSION_ACTIVE);

    private record Part(int x, int y, int z, Block block) {}

    private static final Map<Integer, List<Part>> layouts = new HashMap<>();
    final ServerLevel level;
    final BlockPos base;
    final int room;
    final List<Part> parts;
    int index;
    boolean held;

    Vault(ServerLevel level, BlockPos base, int room) {
        this.level = level;
        this.base = base;
        this.room = room;
        this.parts = layouts.computeIfAbsent(room, Vault::layout);
        ticket(true);
    }

    private void ticket(boolean add) {
        var cache = level.getChunkSource();
        for (int x = -1; x <= 0; x++)
            for (int z = -1; z <= 0; z++) {
                ChunkPos pos = new ChunkPos((base.getX() >> 4) + x, (base.getZ() >> 4) + z);
                if (add) cache.addTicketWithRadius(BUILD, pos, 2);
                else cache.removeTicketWithRadius(BUILD, pos, 2);
            }
        held = add;
    }

    void release() {
        if (held) ticket(false);
    }

    boolean build(long deadline, int budget) {
        var cache = level.getChunkSource();
        for (int x = -1; x <= 0; x++)
            for (int z = -1; z <= 0; z++)
                if (cache.getChunkNow((base.getX() >> 4) + x, (base.getZ() >> 4) + z) == null)
                    return false;
        int limit = Math.min(index + budget, parts.size());
        while (index < limit) {
            var p = parts.get(index++);
            set(p.x, p.y, p.z, p.block);
            if (index % 32 == 0 && System.nanoTime() >= deadline) break;
        }
        return index == parts.size();
    }

    void set(int x, int y, int z, Block b) {
        BlockPos pos = base.offset(x, y, z);
        if (!level.getBlockState(pos).is(b)) {
            var state = b.defaultBlockState();
            if (b == POLISHED_DEEPSLATE_STAIRS)
                state = state.setValue(StairBlock.FACING, Direction.SOUTH);
            level.setBlock(pos, state, FLAGS);
        }
    }

    private static List<Part> layout(int r) {
        List<Part> p = new ArrayList<>();
        boolean ash = r == 2;
        Block metal = ash ? POLISHED_DEEPSLATE : COPPER_BLOCK.waxed().exposed();
        Block rim = ash ? POLISHED_ANDESITE : COPPER_BLOCK.waxed().weathered();
        Block tile =
                switch (r) {
                    case 1, 4, 8 -> POLISHED_BLACKSTONE_BRICKS;
                    case 2, 9, 10 -> DEEPSLATE_TILES;
                    case 5, 6, 11 -> DARK_PRISMARINE;
                    default -> TUFF_BRICKS;
                };
        // Rebuild every former luminaire position, including existing player estates.
        Block trim = ash ? POLISHED_DEEPSLATE : CHISELED_POLISHED_BLACKSTONE;
        int roof = 14 + (r % 3);
        for (int x = -13; x <= 13; x++)
            for (int z = -12; z <= 14; z++) {
                int a = Math.abs(x), b = Math.abs(z);
                double radius = Math.hypot(x, z);
                Block floor =
                        ash
                                ? POLISHED_ANDESITE
                                : ((x + z) & 1) == 0 ? POLISHED_ANDESITE : SMOOTH_STONE;
                if (a >= 9 || b >= 10) floor = tile;
                if ((r == 9 || r == 10) && a <= 7 && b <= 7)
                    floor = x % 3 == 0 || z % 3 == 0 ? POLISHED_TUFF : SMOOTH_STONE;
                else if (Math.abs(radius - 7.55) < .36 || a == 9 && b < 9 || z == 10) floor = metal;
                else if (Math.abs(radius - 8.45) < .4 || a == 2 && z >= 8) floor = tile;
                if (a == 10 && z % 4 == 0 || a == 3 && z == -9) floor = trim;
                if (FloorPlan.well(r, x, z)) {
                    p.add(new Part(x, -2, z, DARK_PRISMARINE));
                    floor = WATER;
                }
                p.add(new Part(x, -1, z, floor));
                p.add(new Part(x, roof, z, radius < 4 ? TINTED_GLASS : CONCRETE.black()));
                if (r == 1 && x == 0 && z == 1) p.add(new Part(0, 12, 1, TINTED_GLASS));
                for (int y = 0; y < roof; y++) {
                    Block wall = null;
                    if (a == 13 || z == -12 || z == 14) wall = tile;
                    if (a == 12 || z == -11 || z == 13) {
                        wall =
                                y == 0 || y == 10 || y == 12
                                        ? metal
                                        : y == 1 || y == 9
                                                ? rim
                                                : y <= 8 ? CHISELED_DEEPSLATE : tile;
                        if ((a == 12 ? Math.floorMod(z, 5) == 1 : a == 5 || a == 10)
                                && y >= 2
                                && y <= 8)
                            wall = y == 2 || y == 8 ? trim : ash ? CONCRETE.gray() : TINTED_GLASS;
                    }
                    boolean rib = Math.floorMod(z + 9, 6) == 0;
                    if (rib && a >= 10 && a <= 11) {
                        wall = y <= 1 || y >= 8 ? tile : POLISHED_BASALT;
                        if (y == 1 || y == 8 || y == 11) wall = metal;
                        if (y == 3 && a == 10) wall = trim;
                    }
                    if (rib && y >= 9 && a >= 9 - (y - 9) * (y - 8) / 2)
                        wall = y >= roof - 1 ? tile : metal;
                    if (rib && y >= 10 && a >= 10 - (y - 10) * (y - 9) / 2) wall = tile;
                    if ((z == -10 || z == 12) && a >= 9 && a < 12)
                        wall = y == 4 || y == 8 ? metal : tile;
                    if (z == -10 && a == 3 && y < 9)
                        wall = y == 0 || y == 7 ? metal : QUARTZ_PILLAR;
                    if (z == -10 && a <= 2 && y == 8) wall = metal;
                    if (z == -11 && a <= 1 && y < 4) wall = CHISELED_DEEPSLATE;
                    if (a == 11 && Math.floorMod(z, 6) == 0 && y == 1 && wall == null) wall = AIR;
                    if (wall != null) p.add(new Part(x, y, z, wall));
                }
            }
        // Descend into the optical volume. The raised landing is also a survey point.
        if (r != 2)
            for (int z = 9; z <= 12; z++)
                for (int x = -2; x <= 2; x++) {
                    int top = Math.min(2, z - 9);
                    for (int y = 0; y <= top; y++)
                        p.add(
                                new Part(
                                        x,
                                        y,
                                        z,
                                        y == top && z < 12
                                                ? POLISHED_DEEPSLATE_STAIRS
                                                : Math.abs(x) == 2 ? metal : tile));
                }
        // Each block is the actual foot of an instrument. Nothing is connected to the entrance.
        for (int key : FloorPlan.actions(r)) {
            if (r == 9 && key < 5) continue;
            // Remove legacy stone feet. Movable instruments have private display bases.
            if (Mount.slot(r, key) >= 0) {
                BlockPos old = FloorPlan.base(r, Puzzle.INITIAL[r], key);
                p.add(new Part(old.getX(), 0, old.getZ(), AIR));
                continue;
            }
            BlockPos b = FloorPlan.base(r, Puzzle.INITIAL[r], key);
            Block block =
                    Puzzle.touch(r, key)
                            ? SIGIL[0]
                            : key >= 20 ? CHISELED_QUARTZ_BLOCK : CHISELED_POLISHED_BLACKSTONE;
            p.add(new Part(b.getX(), 0, b.getZ(), block));
        }
        if (r == 9)
            for (int x = -6; x <= 6; x += 3)
                for (int z = -6; z <= 6; z += 3) p.add(new Part(x, 0, z, AIR));
        if (FloorPlan.hasPrism(r)) {
            // Clean only obsolete 0.4 blocks on an existing map.
            for (int k = 1; k < FloorPlan.SOCKETS.length; k++)
                p.add(new Part(FloorPlan.SOCKETS[k][0], 0, FloorPlan.SOCKETS[k][1], AIR));
        }
        if (r == 5) p.add(new Part(-8, 0, 3, AIR));
        if (r == 4) p.add(new Part(-4, 0, -6, AIR));
        if (r == 7)
            for (int[] pos : new int[][] {{0, -7}, {7, 0}, {0, 7}, {-7, 0}})
                p.add(new Part(pos[0], 0, pos[1], CHISELED_QUARTZ_BLOCK));
        if (r == 8) p.add(new Part(8, 0, -3, CHISELED_QUARTZ_BLOCK));
        if (r == 10)
            for (int z = -6; z <= 6; z += 6) p.add(new Part(-9, 0, z, CHISELED_QUARTZ_BLOCK));
        if (r == 11)
            for (int[] pos : new int[][] {{-7, 1}, {-3, 8}, {7, 1}})
                p.add(new Part(pos[0], 0, pos[1], CHISELED_QUARTZ_BLOCK));
        return List.copyOf(p);
    }

    static long emitters(int room) {
        return layouts.computeIfAbsent(room, Vault::layout).stream()
                .filter(p -> p.block.defaultBlockState().getLightEmission() > 0)
                .count();
    }

    // Same full-block shell used by GameTest, including beams, soffits and pedestals.
    static qfx.OpticalTerrain staticTerrain(int room, BlockPos base) {
        var cells = new HashSet<Long>();
        for (Part p : layouts.computeIfAbsent(room, Vault::layout)) {
            long key = base.offset(p.x, p.y, p.z).asLong();
            if (p.block == AIR || p.block == WATER) cells.remove(key);
            else cells.add(key);
        }
        return (x, y, z) -> cells.contains(BlockPos.asLong(x, y, z)) ? 3 : 0;
    }

    void gate(boolean open) {
        // The latch sinks flush so the walk through the doorway is unobstructed.
        if (open && (room == 9 || room == 11)) set(0, 0, -9, AIR);
        for (int x = -1; x <= 1; x++)
            for (int y = 0; y < 4; y++) set(x, y, -11, open ? AIR : CHISELED_DEEPSLATE);
    }

    private int[] previous;

    void change(LightLab l) {
        if (Puzzle.trigger(room)) {
            BlockPos t = FloorPlan.base(room, l.s, Puzzle.count(room) - 1);
            set(t.getX(), 0, t.getZ(), SIGIL[l.active ? (room == 2 ? l.s[1] : 7) : 0]);
        }
        if (room == 9) {
            for (int i = 0; i < 5; i++) {
                int x = (i - 2) * 3;
                if (previous != null && previous[i] != l.s[i])
                    set(x, 0, (previous[i] - 2) * 3, AIR);
                set(x, 0, (l.s[i] - 2) * 3, CHISELED_POLISHED_BLACKSTONE);
            }
            previous = l.s;
        }
        if (room == 3 || room == 4) {
            for (int i = 0; i < (room == 3 ? 3 : 1); i++) {
                Vec3 q = l.target[i].subtract(l.origin);
                Block mat =
                        room == 4 && !l.revealed
                                ? POLISHED_DEEPSLATE
                                : switch (l.goal[i]) {
                                    case 1 -> DYED_TERRACOTTA.red();
                                    case 2 -> DYED_TERRACOTTA.green();
                                    default -> DYED_TERRACOTTA.blue();
                                };
                set((int) q.x, (int) q.y, -11, mat);
            }
        }
        if (room == 2)
            for (int sign : new int[] {-1, 1})
                for (int j = 0; j < 5; j++) {
                    set(sign * 9, 3 + j, -10, (l.s[0] & 1) != 0 ? CONCRETE.red() : CONCRETE.gray());
                    set(
                            sign * 11,
                            1,
                            4 + j,
                            (l.s[0] & 2) != 0 ? CONCRETE.green() : CONCRETE.gray());
                    set(
                            sign * 4,
                            -1,
                            -2 + j,
                            (l.s[0] & 4) != 0 ? GLAZED_TERRACOTTA.blue() : CONCRETE.gray());
                }
    }
}
