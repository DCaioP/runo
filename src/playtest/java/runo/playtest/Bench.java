package runo.playtest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import runo.book.BookData;
import runo.book.BookItem;
import runo.book.BookStore;
import runo.book.Grimoire;
import runo.book.Page;
import runo.book.Works;
import runo.core.Op;
import runo.net.ToServer;
import runo.registry.ModRegistry;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** A patch of land and somebody with a full grimoire, for one test. */
final class Bench {
    static final int SIZE = 40, HIGH = 28;
    final GameTestHelper t;
    final ServerLevel level;
    final ServerPlayer player;
    final ItemStack book;
    final BookData data;

    Bench(GameTestHelper t) {
        this(t, 2);
    }

    Bench(GameTestHelper t, int cover) {
        this.t = t;
        level = t.getLevel();
        level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_RANDOMTICKING).set(0, level.getServer()); // grass that spreads by itself would change the bill
        player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "runo" + Math.abs(t.absolutePos(BlockPos.ZERO).hashCode() % 100000)));
        var c = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(c);
        level.getServer().getPlayerList().placeNewPlayer(c, player);
        player.setGameMode(GameType.SURVIVAL);
        var at = t.absolutePos(new BlockPos(SIZE / 2, HIGH - 4, SIZE / 2));
        player.setNoGravity(true);
        player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.getAbilities().invulnerable = true;
        player.getAbilities().flying = true;
        book = new ItemStack(List.of(ModRegistry.GRIMOIRE, ModRegistry.GRIMOIRE_DIAMOND, ModRegistry.GRIMOIRE_NETHERITE).get(cover).get());
        BookItem.setEnergy(book, Integer.MAX_VALUE);
        player.getInventory().setItem(0, book);
        data = BookStore.of(player);
        Grimoire.find(player);
        int i = 0;
        for (var p : Page.values()) data.pages.setStackInSlot(i++, new ItemStack(ModRegistry.PAGES.get(p).get()));
        Grimoire.act(player, ToServer.Action.FLOAT, 0);
    }

    /** How wide a drawing of this book can be. */
    int side() {
        return runo.Config.SIDE[book.is(ModRegistry.GRIMOIRE.get()) ? 0 : book.is(ModRegistry.GRIMOIRE_DIAMOND.get()) ? 1 : 2].get();
    }

    BlockPos abs(int x, int y, int z) {
        return t.absolutePos(new BlockPos(x, y, z));
    }

    BlockState at(int x, int y, int z) {
        return level.getBlockState(abs(x, y, z));
    }

    void set(int x, int y, int z, Block b) {
        level.setBlock(abs(x, y, z), b.defaultBlockState(), 2);
    }

    void set(int x, int y, int z, BlockState s) {
        level.setBlock(abs(x, y, z), s, 2);
    }

    /** Stone, three of dirt, grass on top. */
    void column(int x, int z, int top) {
        for (int y = 0; y < HIGH; y++) set(x, y, z, y > top ? Blocks.AIR : y == top ? Blocks.GRASS_BLOCK : y > top - 4 ? Blocks.DIRT : Blocks.STONE);
    }

    interface Height { double at(int x, int z); }

    void land(Height h) {
        for (int x = 0; x < SIZE; x++) for (int z = 0; z < SIZE; z++) column(x, z, (int) Math.round(h.at(x, z)));
    }

    void flat(int y) {
        land((x, z) -> y);
    }

    static double bump(int x, int z, double cx, double cz, double spread, double high) {
        return high * Math.exp(-((x - cx) * (x - cx) + (z - cz) * (z - cz)) / spread);
    }

    int top(int x, int z) {
        for (int y = HIGH - 1; y >= 0; y--) if (!at(x, y, z).isAir()) return y;
        return -1;
    }

    void tools(ItemStack... s) {
        for (int i = 0; i < s.length; i++) data.tools.setStackInSlot(i, s[i]);
    }

    void goodTools() {
        tools(new ItemStack(Items.DIAMOND_PICKAXE), new ItemStack(Items.DIAMOND_SHOVEL), new ItemStack(Items.DIAMOND_AXE));
    }

    void give(Item i, int n) {
        while (n > 0) {
            int k = Math.min(n, i.getMaxStackSize());
            if (!player.getInventory().add(new ItemStack(i, k))) throw new IllegalStateException("inventory full");
            n -= k;
        }
    }

    int has(Item i) {
        int n = 0;
        for (var s : player.getInventory().items) if (s.is(i)) n += s.getCount();
        return n;
    }

    void page(Page p) {
        for (int i = 0; i < BookData.PAGES; i++)
            if (Page.of(data.rune(i)) == p) {
                data.page = i;
                return;
            }
        throw new IllegalStateException("no page " + p);
    }

    void op(Page p, BlockPos a, BlockPos b, Direction face, int amount, int radius) {
        page(p);
        Grimoire.stroke(player, new Op(p.op, a, b, face, amount, radius, false, data.selection, List.of()), 0);
    }

    /** A shape of the compass. */
    void shape(runo.core.Shape.Kind k, BlockPos a, BlockPos b, Direction face, int high, int thick, boolean hangs) {
        page(Page.COMPASS);
        Grimoire.stroke(player, new Op(Op.Type.COMPASS, a, b, face, high, thick, k.ordinal(), hangs, data.selection, List.of(), false), 0);
    }

    /** A trail through those points. */
    void trail(int radius, BlockPos... points) {
        trail(Op.GROUND, 0, radius, points);
    }

    /** On the ground, over it or through it; {@code bend} below zero hangs. */
    void trail(int way, int bend, int radius, BlockPos... points) {
        page(Page.TRAIL);
        Grimoire.stroke(player, new Op(Op.Type.TRAIL, points[0], points[points.length - 1], Direction.UP, Math.abs(bend), radius, way, bend < 0, data.selection, List.of(), false, List.of(points)), 0);
    }

    /** The same, made by a mold. */
    void trail(runo.core.Mold m, int way, int bend, int wider, BlockPos... points) {
        page(Page.TRAIL);
        Grimoire.stroke(player, new Op(Op.Type.TRAIL, points[0], points[points.length - 1], Direction.UP, Math.abs(bend), wider, way, bend < 0, data.selection, List.of(), false, List.of(points), null, m), 0);
    }

    /** A rune that has several ways to work, around one place. */
    void way(Page p, int mode, BlockPos at, int radius) {
        page(p);
        Grimoire.stroke(player, new Op(p.op, at, at, Direction.UP, 0, radius, mode, false, data.selection, List.of(), false), 0);
    }

    /** Leaves that the game would have grown. */
    void tree(int x, int ground, int z) {
        for (int y = 1; y < 6; y++) set(x, ground + y, z, Blocks.OAK_LOG);
        for (int i = -2; i <= 2; i++) for (int k = -2; k <= 2; k++) for (int y = 4; y < 7; y++) if (at(x + i, ground + y, z + k).isAir())
            set(x + i, ground + y, z + k, Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, Math.max(1, Math.abs(i) + Math.abs(k) + Math.max(0, y - 5))));
    }

    /** Sprout or well on everything flush with a block. The size sent says nothing: the server knows how wide the cover lets it be. */
    void whole(Page p, BlockPos at, Direction face, int amount) {
        page(p);
        Grimoire.stroke(player, new Op(p.op, at, at, face, amount, Op.MAX_RADIUS, true, data.selection, List.of()), 0);
    }

    /** The other button of the rune, over what is drawn. */
    void rub(Page p, BlockPos at, Direction face, int radius) {
        page(p);
        Grimoire.stroke(player, Op.eraser(p.op, at, face, radius), 0);
    }

    /** What is drawn, block by block. */
    Map<Long, BlockState> drawing() {
        var m = new TreeMap<Long, BlockState>();
        for (var d : data.drafts) if (d != null) m.putAll(d.map.cells);
        return m;
    }

    void select(int x0, int y0, int z0, int x1, int y1, int z1) {
        Grimoire.select(player, BoundingBox.fromCorners(abs(x0, y0, z0), abs(x1, y1, z1)));
    }

    void act(ToServer.Action a) {
        Grimoire.act(player, a, 0);
    }

    void act(ToServer.Action a, int arg) {
        Grimoire.act(player, a, arg);
    }

    /** How the work was when it was last looked at. */
    private String last = "";

    boolean busy() {
        var job = Works.of(level.getServer()).byBook(player.getUUID());
        if (job != null) last = job.status + " " + job.missing + ", skipped " + job.skipped;
        return Works.busy(player);
    }

    int energy() {
        return BookItem.energy(book);
    }

    /** What is drawn and not done: also what still waits in the queue. */
    int draftSize() {
        int n = 0;
        for (var d : data.drafts) if (d != null) n += d.map.size();
        for (var j : queue()) n += j.todo.map.size();
        return n;
    }

    /** All that the book has to do. */
    List<runo.core.Job> queue() {
        return Works.of(level.getServer()).queue(player.getUUID());
    }

    /** What a cancelled drawing remembers of its work. */
    @org.jetbrains.annotations.Nullable
    BookData.Halt halt() {
        for (var d : data.drafts) if (d != null && data.halts.containsKey(d)) return data.halts.get(d);
        return null;
    }

    /** What a finished work left undone, for the messages of a failed test. */
    String leftovers() {
        var n = new java.util.TreeMap<String, Integer>();
        var all = new java.util.ArrayList<runo.core.Draft>();
        for (var d : data.drafts) if (d != null) all.add(d);
        for (var j : queue()) all.add(j.todo);
        for (var d : all) d.map.cells.forEach((p, st) -> {
            var at = BlockPos.of(p);
            n.merge(t.getLevel().getBlockState(at).getBlock() + " to " + st.getBlock(), 1, Integer::sum);
        });
        return n + ", dirt " + has(Items.DIRT) + ", buckets " + has(Items.WATER_BUCKET) + ", last " + last;
    }

    /** Runs {@code then} once the book has nothing left to do. */
    void whenDone(Runnable then) {
        t.startSequence().thenIdle(2).thenWaitUntil(() -> {
            if (busy()) throw new net.minecraft.gametest.framework.GameTestAssertException("still working");
        }).thenIdle(2).thenExecute(then);
    }

    void check(boolean ok, String what) {
        if (!ok) throw new net.minecraft.gametest.framework.GameTestAssertException(what);
    }

    void same(Object got, Object want, String what) {
        check(java.util.Objects.equals(got, want), what + ": got " + got + ", want " + want);
    }

    int litter() {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(abs(0, 0, 0), abs(SIZE, HIGH, SIZE)).inflate(1)).stream().peek(e -> runo.Runo.LOG.info("on the floor: {} at {}", e.getItem(), e.blockPosition().subtract(abs(0, 0, 0)))).mapToInt(e -> e.getItem().getCount()).sum();
    }

    void done() {
        leave();
        t.succeed();
    }

    void leave() {
        level.getServer().getPlayerList().remove(player);
    }

    Map<BlockPos, BlockState> snapshot() {
        var m = new TreeMap<BlockPos, BlockState>();
        for (int x = 0; x < SIZE; x++) for (int y = 0; y < HIGH; y++) for (int z = 0; z < SIZE; z++) {
            var s = at(x, y, z);
            if (!s.isAir()) m.put(new BlockPos(x, y, z), s);
        }
        return m;
    }

    /** All the earth and rock there is: in the ground, in the bag, on the floor. The first law says it never changes. */
    int matter() {
        int n = 0;
        for (var s : snapshot().values()) if (isMatter(s.getBlock())) n++;
        for (int x = 0; x < SIZE; x++) for (int y = HIGH; y < HIGH + 24; y++) for (int z = 0; z < SIZE; z++) if (isMatter(at(x, y, z).getBlock())) n++; // what was piled up over the plot
        for (var s : player.getInventory().items) if (isMatter(Block.byItem(s.getItem()))) n += s.getCount();
        return n + litter();
    }

    private static boolean isMatter(Block b) {
        var k = BuiltInRegistries.BLOCK.getKey(b).getPath();
        return k.equals("grass_block") || k.equals("dirt") || k.equals("dirt_path") || k.equals("stone") || k.equals("cobblestone");
    }
}
