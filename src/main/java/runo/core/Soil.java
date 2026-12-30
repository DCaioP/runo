package runo.core;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a block belongs to: the land, or what somebody made on it. What it is of does not tell. The houses of a village have walls of cobblestone, of sandstone, of snow, and in the desert the streets are of the
 * very blocks of the walls. So it goes by how a block lies: with as much beside it and under it as there is in a hill it is of the land, and what stands thin in the air, or hangs over nothing, is a wall or a roof.
 * It is all looked for in the land as it was before the drawing, so what is painted once does not become something else for the next stroke.
 */
public final class Soil {
    /** The land; what was laid in it and is walked on, such as a street of planks; what stands over it; and the floor inside of that. */
    public enum Of {
        LAND, LAID, BUILT, INSIDE;

        /** Whether one of them goes on in the other: there is the land, and there is all that was made on it. */
        boolean with(Of o) {
            return (this == LAND) == (o == LAND);
        }

        /** Whether it is of a house, and not only laid in the land. */
        boolean house() {
            return this == BUILT || this == INSIDE;
        }
    }

    /** What is of the land wherever it is; and what nobody finds there, unless somebody put it. */
    public static final TagKey<Block> EARTH = Terrain.tag("earth"), WORKED = Terrain.tag("worked");
    /** How far to one side and to the other it is looked for what is behind a block, and how many of those there are in a hill. */
    private static final int SIDE = 4, MUCH = 13;
    private static final int ROOF = 12, WALL = 12, NEAR = 6, OVER = 5, MOST = 800, FEW = 4, RIM = 8;
    private static final Direction[] AROUND = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    private final View v;
    private final Long2ByteOpenHashMap known = new Long2ByteOpenHashMap(), behind = new Long2ByteOpenHashMap(), rock = new Long2ByteOpenHashMap(), heaps = new Long2ByteOpenHashMap(), stands = new Long2ByteOpenHashMap();

    public Soil(View v) {
        this.v = v;
    }

    public View land() {
        return v;
    }

    /** What is there without the drawing. Only where that is nothing does what is drawn count, for then it is all there is. */
    public BlockState at(int x, int y, int z) {
        var s = v.get(x, y, z);
        if (!Terrain.isGround(s)) return s;
        var was = v.real(x, y, z);
        return Terrain.isGround(was) ? was : s;
    }

    private static boolean full(BlockState s) {
        return s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    private boolean ground(int x, int y, int z) {
        return Terrain.isGround(at(x, y, z));
    }

    /** What something is of that is not ground itself: a tree is of the land, and a post of the house. */
    public Of of(BlockPos p) {
        var s = at(p.getX(), p.getY(), p.getZ());
        if (Terrain.isGround(s)) return of(p.getX(), p.getY(), p.getZ());
        if (s.isAir() || Terrain.isGrowth(s) && !s.is(BlockTags.LOGS)) return Of.LAND;
        for (var d : Direction.values()) {
            var q = p.relative(d);
            if (ground(q.getX(), q.getY(), q.getZ()) && of(q.getX(), q.getY(), q.getZ()).house()) return Of.BUILT;
        }
        return Of.LAND;
    }

    public Of of(int x, int y, int z) {
        long k = BlockPos.asLong(x, y, z);
        byte was = known.get(k);
        if (was == 0) known.put(k, was = (byte) (1 + find(x, y, z).ordinal()));
        return Of.values()[was - 1];
    }

    private Of find(int x, int y, int z) {
        var s = at(x, y, z);
        boolean top = !ground(x, y + 1, z);
        if (top && inside(x, y, z)) return Of.INSIDE;
        if (s.is(EARTH)) return Of.LAND;
        if (s.is(Terrain.NATURAL)) return stands(x, y, z) || holds(x, y, z, s) || top && covered(x, y, z) ? Of.BUILT : Of.LAND;
        if (!full(s)) return Of.BUILT;
        if (top) return bedded(x, y, z) && !covered(x, y, z) ? Of.LAID : Of.BUILT;
        for (int i = 0; i <= OVER; i++) { // a cliff that is faced with bricks, and not the foot of a wall
            if (i > 0 && !ground(x, y + i, z)) break;
            if (behind(x, y + i, z, true) < MUCH) return Of.BUILT;
        }
        return Of.LAID;
    }

    /** A floor that lies in the land: there is earth under it, and it does not stick out. */
    private boolean bedded(int x, int y, int z) {
        if (!at(x, y - 1, z).is(Terrain.NATURAL) || !ground(x, y - 2, z)) return false;
        int n = 0;
        for (var d : AROUND) if (ground(x + d.getStepX(), y, z + d.getStepZ())) n++;
        return n >= 3;
    }

    /** Whether there is a wall right over it, and it is what that one is founded on. */
    private boolean holds(int x, int y, int z, BlockState s) {
        boolean worked = s.is(WORKED);
        for (int i = 1; i <= (worked ? OVER : 1); i++) {
            var t = at(x, y + i, z);
            if (!Terrain.isGround(t)) return worked && t.is(BlockTags.LOGS);
            if (t.is(EARTH)) return false;
            if (!t.is(Terrain.NATURAL) || stands(x, y + i, z)) return true;
        }
        return false;
    }

    /** How far up there is a roof that somebody made, and not that of a cave; or 0. */
    private int roof(int x, int y, int z) {
        for (int i = 2; i <= ROOF; i++) {
            var s = at(x, y + i, z);
            if (!s.isAir() && wall(s)) return s.is(Terrain.NATURAL) && (s.is(EARTH) || !stands(x, y + i, z)) ? 0 : i;
        }
        return 0;
    }

    /** The floor of a porch or of a forge: what was put there is of the house, and earth is still earth. */
    private boolean covered(int x, int y, int z) {
        int i = roof(x, y, z);
        return i > 0 && ground(x, y + i, z);
    }

    /** Under a roof, with walls as high as a head to three sides at least: a porch is still outside, and so are a yard with its fence and what lies under the eaves. */
    private boolean inside(int x, int y, int z) {
        int i = roof(x, y, z), n = 0;
        if (i == 0) return false;
        int head = y + Math.min(2, i - 1), far = ground(x, y + i, z) ? WALL : NEAR; // a trunk overhead may be only that of a tree
        for (var d : AROUND)
            for (int k = 1; k <= far; k++) if (wall(at(x + d.getStepX() * k, head, z + d.getStepZ() * k))) {
                n++;
                break;
            }
        return n >= 3;
    }

    @SuppressWarnings("deprecation")
    private static boolean wall(BlockState s) {
        return s.blocksMotion() && (s.is(BlockTags.LOGS) || !Terrain.isGrowth(s));
    }

    // ---- hill or wall

    /** Of the sixteen places to one side and to the other, on whichever hand there are the most, how many are full, also two below: all of them in a hill, and in a wall no more than it is thick. */
    private int behind(int x, int y, int z, boolean any) {
        long k = BlockPos.asLong(x, y, z);
        if (!any) {
            byte was = behind.get(k);
            if (was > 0) return was;
        }
        int best = 0;
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2) {
                int n = 0;
                for (int i = 0; i < SIDE; i++) for (int j = 0; j < SIDE; j++) if (any ? heaped(x + i * sx, y, z + j * sz) : rock(x + i * sx, y, z + j * sz)) n++;
                best = Math.max(best, n);
                if (any && best >= MUCH) return best;
            }
        if (!any) behind.put(k, (byte) Math.max(1, best));
        return best;
    }

    private boolean heaped(int x, int y, int z) {
        return heap(x, y, z) && heap(x, y - 1, z) && heap(x, y - 2, z);
    }

    private boolean heap(int x, int y, int z) {
        long k = BlockPos.asLong(x, y, z);
        byte was = heaps.get(k);
        if (was != 0) return was == 1;
        var s = at(x, y, z);
        boolean is = !s.isAir() && (s.is(Terrain.NATURAL) || full(s));
        heaps.put(k, (byte) (is ? 1 : 2));
        return is;
    }

    private boolean rock(int x, int y, int z) {
        long k = BlockPos.asLong(x, y, z);
        byte was = rock.get(k);
        if (was == 0) rock.put(k, was = (byte) (natural(x, y, z) && natural(x, y - 1, z) && natural(x, y - 2, z) ? 1 : 2));
        return was == 1;
    }

    private boolean natural(int x, int y, int z) {
        var s = at(x, y, z);
        return s.is(Terrain.NATURAL) && Terrain.isGround(s);
    }

    /** Rock, or what looks like it, with little behind it. */
    private boolean thin(int x, int y, int z) {
        var s = at(x, y, z);
        return s.is(Terrain.NATURAL) && !s.is(EARTH) && Terrain.isGround(s) && behind(x, y, z, false) < MUCH;
    }

    /** The edge of something that was raised a little, as around a field: it is of worked stone, there is nothing before it and something else behind. */
    private boolean rim(int x, int y, int z) {
        if (!at(x, y, z).is(WORKED)) return false;
        for (var d : AROUND) if (!ground(x + d.getStepX(), y, z + d.getStepZ())) {
            if (!at(x - d.getStepX(), y, z - d.getStepZ()).is(WORKED)) return true;
            var e = d.getClockWise(); // a corner of it goes on to both sides, and has the field across
            if (!ground(x + e.getStepX(), y, z + e.getStepZ()) && !at(x - d.getStepX() - e.getStepX(), y, z - d.getStepZ() - e.getStepZ()).is(WORKED)) return true;
        }
        return false;
    }

    /** By itself, with nothing at any side of it and of the one over it or under it: a peak is never that thin. */
    private boolean post(int x, int y, int z) {
        return alone(x, y, z) && (alone(x, y + 1, z) || alone(x, y - 1, z));
    }

    private boolean alone(int x, int y, int z) {
        if (!ground(x, y, z)) return false;
        for (var d : AROUND) if (ground(x + d.getStepX(), y, z + d.getStepZ())) return false;
        return true;
    }

    private boolean loose(int x, int y, int z) {
        return thin(x, y, z) || rim(x, y, z);
    }

    /** One of a wall goes on as thin over it or under it, and one of a roof has nothing under it, while a peak grows wide. */
    private boolean upright(int x, int y, int z) {
        if (!ground(x, y - 1, z) || !ground(x, y - 2, z)) return true;
        int n = behind(x, y, z, false);
        if (thin(x, y - 1, z) && Math.abs(behind(x, y - 1, z, false) - n) <= 1 || thin(x, y + 1, z) && Math.abs(behind(x, y + 1, z, false) - n) <= 1) return true;
        return n <= 8 && behind(x, y - 1, z, false) == SIDE * SIDE; // a low one, on level land
    }

    /** Whether it is of something that was put up: all that is thin and hangs together with it is looked at once, and it is enough that some of it touches what only a hand can have made. */
    private boolean stands(int x, int y, int z) {
        long k = BlockPos.asLong(x, y, z);
        byte was = stands.get(k);
        if (was != 0) return was == 1;
        if (!loose(x, y, z)) {
            stands.put(k, (byte) 2);
            return false;
        }
        if (post(x, y, z)) {
            stands.put(k, (byte) 1);
            return true;
        }
        var all = new LongOpenHashSet();
        var next = new LongArrayList();
        all.add(k);
        next.add(k);
        boolean made = false;
        int worked = 0, rims = 0;
        for (int i = 0; i < next.size() && all.size() < MOST; i++) {
            long p = next.getLong(i);
            int px = BlockPos.getX(p), py = BlockPos.getY(p), pz = BlockPos.getZ(p);
            if (rim(px, py, pz)) rims++;
            if (at(px, py, pz).is(WORKED) && thin(px, py, pz) && upright(px, py, pz)) worked++;
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                long q = BlockPos.asLong(px + dx, py + dy, pz + dz);
                if (all.contains(q)) continue;
                var s = at(px + dx, py + dy, pz + dz);
                if (wall(s) && !s.is(Terrain.NATURAL) && !s.is(BlockTags.LOGS)) made = true;
                else if (loose(px + dx, py + dy, pz + dz)) {
                    all.add(q);
                    next.add(q);
                }
            }
        }
        boolean is = made || worked >= Math.min(FEW, all.size()) || rims >= RIM;
        for (long p : all) stands.put(p, (byte) (is ? 1 : 2));
        return is;
    }

    // ---- what is walked on

    /** Whether one walks there: nothing lies on it, and the land does not climb by a block for every one it goes ahead. */
    public boolean walked(int x, int y, int z) {
        if (ground(x, y + 1, z)) return false;
        for (int i = 0; i < 4; i++) {
            var d = AROUND[i];
            int up = x + d.getStepX(), on = z + d.getStepZ(), down = x - d.getStepX(), off = z - d.getStepZ();
            if (ground(up, y + 1, on) && !ground(down, y, off) && !of(up, y + 1, on).house()) return false;
        }
        return true;
    }
}
