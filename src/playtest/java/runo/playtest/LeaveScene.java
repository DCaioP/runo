package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import org.lwjgl.glfw.GLFW;
import runo.book.Grimoire;
import runo.book.Page;
import runo.book.Works;
import runo.client.BookScreen;
import runo.client.ClientBook;
import runo.client.Words;
import runo.core.BlockMap;
import runo.core.Job;
import runo.core.Plan;
import runo.net.ToClient;
import runo.net.ToServer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** A work stands still for want of moss, and nobody cares for the moss: on the list it is left out with one click, the work goes on, and where it was to be the land is as it was. */
final class LeaveScene {
    /** On the leaf: the way to leave it out, with no family over it and with one, and a line of the bill. */
    private static final int FIRST = 14 + 2, LEAVE = 67, HIGH = 21, LINE = 157 + 40;
    private static final BlockPos AT = new BlockPos(16, -55, 11);
    private static final int WIDE = 11, DEEP = 9;

    private LeaveScene() {}

    private static Object field(Object of, String name) {
        return game(() -> {
            var f = (of instanceof Class<?> c ? c : of.getClass()).getDeclaredField(name);
            f.setAccessible(true);
            return f.get(of instanceof Class<?> ? null : of);
        });
    }

    // ---- a court of moss, and a roof of beams with moss between them and lanterns under it

    private static Map<BlockPos, BlockState> garden() {
        var m = new HashMap<BlockPos, BlockState>();
        for (int x = 0; x < WIDE; x++) for (int z = 0; z < DEEP; z++) m.put(new BlockPos(x, 0, z), (x == 5 || z == 4 ? Blocks.STONE_BRICKS : Blocks.MOSS_BLOCK).defaultBlockState());
        for (int[] p : new int[][]{{1, 1}, {9, 2}, {3, 7}}) m.put(new BlockPos(p[0], 1, p[1]), Blocks.WHITE_CARPET.defaultBlockState());
        for (int[] p : new int[][]{{0, 3}, {3, 2}, {7, 6}, {10, 5}, {4, 8}}) m.put(new BlockPos(p[0], 1, p[1]), Blocks.GRASS.defaultBlockState());
        for (int[] p : new int[][]{{2, 0}, {8, 8}}) m.put(new BlockPos(p[0], 1, p[1]), Blocks.FLOWERING_AZALEA.defaultBlockState());
        var log = Blocks.SPRUCE_LOG.defaultBlockState();
        for (int x : new int[]{2, 8}) for (int z : new int[]{1, 7}) for (int y = 1; y < 5; y++) m.put(new BlockPos(x, y, z), log);
        for (int x = 1; x < 10; x++) for (int z = 0; z < DEEP; z++) {
            boolean beam = z == 1 || z == 7;
            if (beam) m.put(new BlockPos(x, 5, z), log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
            else if (x % 2 == 1) m.put(new BlockPos(x, 5, z), (z == 0 || z == 8 || x == 1 || x == 9 ? Blocks.SPRUCE_PLANKS : Blocks.MOSS_BLOCK).defaultBlockState());
        }
        for (int x : new int[]{3, 5, 7}) for (int z : new int[]{3, 5}) m.put(new BlockPos(x, 4, z), Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
        for (int x = 3; x < 8; x++) if (x != 5) m.put(new BlockPos(x, 1, 7), Blocks.OAK_FENCE.defaultBlockState().setValue(BlockStateProperties.WEST, x != 6).setValue(BlockStateProperties.EAST, x != 4));
        m.put(new BlockPos(3, 1, 7), Blocks.WHITE_CARPET.defaultBlockState());
        m.put(new BlockPos(4, 1, 7), Blocks.OAK_FENCE.defaultBlockState());
        m.put(new BlockPos(6, 1, 7), Blocks.OAK_FENCE.defaultBlockState().setValue(BlockStateProperties.EAST, true));
        m.put(new BlockPos(7, 1, 7), Blocks.OAK_FENCE.defaultBlockState().setValue(BlockStateProperties.WEST, true).setValue(BlockStateProperties.EAST, true));
        return m;
    }

    private static final Block[] KINDS = {Blocks.STONE_BRICKS, Blocks.WHITE_CARPET, Blocks.FLOWERING_AZALEA, Blocks.SPRUCE_LOG, Blocks.SPRUCE_PLANKS, Blocks.LANTERN, Blocks.OAK_FENCE};

    /** The land is made level, the court drawn on it, and the bag has all that it takes but for {@code none}. */
    private static void draw(boolean bag) {
        fresh(Page.PLATE, Page.STAKE, Page.PLUMB, Page.PLAIN, Page.TRAIL, Page.MOSS);
        page(Page.PLATE);
        hover(27.5, -47, 4.5, 21, -52.5, 15);
        server(() -> {
            for (var p : BlockPos.betweenClosed(10, -57, 5, 32, -36, 28)) level().setBlock(p, p.getY() == -55 ? Blocks.GRASS_BLOCK.defaultBlockState() : p.getY() < -55 ? Blocks.DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2 | 16);
            level().getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(30)).forEach(ItemEntity::discard);
            var m = new BlockMap();
            garden().forEach((p, s) -> m.put(p.asLong(), s, false));
            data().plan = new Plan(m, new Vec3i(WIDE, 6, DEEP), BlockPos.ZERO, false, 0);
            Grimoire.point(me(), ToServer.Use.PASTE, AT.offset(WIDE / 2, 0, DEEP / 2), Direction.UP, 0);
            data().selection = null;
            data().changed();
            for (int i = 1; i < 36; i++) me().getInventory().setItem(i, ItemStack.EMPTY);
            int slot = 1;
            if (bag) for (var b : KINDS) for (int n = b == Blocks.STONE_BRICKS || b == Blocks.SPRUCE_LOG ? 2 : 1; n > 0; n--) me().getInventory().setItem(slot++, new ItemStack(b, 32));
            if (bag) me().getInventory().setItem(slot, new ItemStack(Items.BONE_MEAL, 16));
        });
        page(Page.STAKE);
        rest(24);
        game(() -> {
            MC.getToasts().clear();
            ((List<?>) field0(ClientBook.class, "said")).clear();
        });
        check("the court is drawn", drawn() == garden().size(), drawn() + " of " + garden().size());
    }

    private static Object field0(Class<?> of, String name) {
        try {
            var f = of.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(null);
        } catch (ReflectiveOperationException x) {
            throw new IllegalStateException(x);
        }
    }

    // ---- what there is

    /** All that is drawn or handed over on the server, block by block. */
    private static Map<BlockPos, BlockState> all() {
        return server(() -> {
            var m = new TreeMap<BlockPos, BlockState>();
            for (var d : data().drafts) if (d != null) d.map.cells.forEach((k, s) -> m.put(BlockPos.of(k), s));
            for (var j : Works.of(level().getServer()).queue(me().getUUID())) if (!j.undo) j.todo.map.cells.forEach((k, s) -> m.put(BlockPos.of(k), s));
            return m;
        });
    }

    private static int count(Map<?, BlockState> of, Block b) {
        return (int) of.values().stream().filter(s -> s.is(b)).count();
    }

    private static Job job() {
        var q = queue();
        return q.isEmpty() ? null : q.get(0);
    }

    /** What the client was told is out of what it looks at. */
    private static List<ToClient.Out> out() {
        return game(() -> {
            var a = Class.forName("runo.client.Agenda").getDeclaredMethod("sheet");
            a.setAccessible(true);
            var s = a.invoke(null);
            if (s == null) return List.of();
            var o = s.getClass().getDeclaredMethod("out");
            o.setAccessible(true);
            return (List<ToClient.Out>) o.invoke(s);
        });
    }

    private static Object choosing() {
        return MC.screen instanceof BookScreen s ? field(s, "choosing") : null;
    }

    private static Block from() {
        var c = choosing();
        return c == null ? null : (Block) field(c, "from");
    }

    private static Map<?, ?> along() {
        return (Map<?, ?>) field(field(choosing(), "without"), "along");
    }

    private static List<String> said() {
        return game(() -> ((List<?>) field0(ClientBook.class, "said")).stream().map(Object::toString).toList());
    }

    // ---- what is done

    private static void list() {
        tap(code("key.runo.blocks"));
        check("the key opens the list", until(30, () -> MC.screen instanceof BookScreen), MC.screen);
        rest(12);
    }

    private static void line(Item of) {
        var s = (BookScreen) MC.screen;
        for (int i = 0; i < 12; i++) {
            int y = game(() -> {
                for (var l : (List<?>) field(s, "bill")) if (((ItemStack) field(l, "item")).is(of)) return (int) field(l, "y");
                return -1;
            });
            if (y >= 0) {
                press(LINE, y + 6);
                rest(6);
                return;
            }
            aim(s.getGuiLeft() + LINE, s.getGuiTop() + 110);
            wheel(-1);
            rest(2);
        }
        check("the bill has a line for " + of, false, "none");
    }

    /** The pointer goes over the way to leave it out. */
    private static void over() {
        var s = (BookScreen) MC.screen;
        boolean family = (boolean) game(() -> {
            var kin = field(choosing(), "kin");
            var any = kin.getClass().getDeclaredMethod("any");
            any.setAccessible(true);
            return any.invoke(kin);
        });
        aim(s.getGuiLeft() + FIRST + 50, s.getGuiTop() + LEAVE + (family ? HIGH : 0) + 8);
        rest(10);
    }

    /** The pointer goes over one of those that are out. */
    private static boolean overOut(Block b) {
        var l = out();
        int i = -1;
        for (int n = 0; n < l.size(); n++) if (l.get(n).of() == b) i = n;
        if (i < 0) return false;
        var s = (BookScreen) MC.screen;
        boolean named = l.size() <= 3;
        int high = 11 + (named ? l.size() * 13 : 18), y = 226 - 14 - high + 3 + 11;
        aim(s.getGuiLeft() + 157 + (named ? 40 : i * 14 + 6), s.getGuiTop() + y + (named ? i * 13 + 4 : 6));
        rest(6);
        return true;
    }

    private static void away() {
        point(4, 4);
        rest(6);
    }

    private static void close() {
        for (int i = 0; i < 4 && MC.screen != null; i++) {
            tap(GLFW.GLFW_KEY_ESCAPE);
            rest(4);
        }
    }

    /** What is not in the world as it should be: all of {@code want} is there, and where nothing of it is, the land is as it was before. */
    private static List<String> wrong(Map<BlockPos, BlockState> want) {
        return server(() -> {
            var l = new java.util.ArrayList<String>();
            for (var e : garden().entrySet()) {
                var p = AT.offset(e.getKey());
                var is = level().getBlockState(p);
                var s = want.get(p);
                if (s != null ? is.getBlock() != s.getBlock() : e.getKey().getY() == 0 ? !is.is(Blocks.GRASS_BLOCK) && !is.is(Blocks.DIRT) : !is.isAir()) l.add(e.getKey().toShortString() + " is " + is.getBlock() + ", not " + s);
            }
            return l;
        });
    }

    private static void litter() {
        int n = server(() -> level().getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(24)).size() + level().getEntitiesOfClass(FallingBlockEntity.class, new AABB(AT).inflate(24)).size());
        check("nothing lies on the ground, and nothing falls", n == 0, n);
    }

    static void run() {
        game(() -> Words.choose("pt_br"));

        // The work stands still.
        draw(true);
        var whole = all();
        shot("leave-0-drawn");
        tap(code("key.runo.execute"));
        check("it stands still for moss", quiet(900) && job() != null && job().aside && job().missing == Items.MOSS_BLOCK, job() == null ? null : job().status + ", " + job().missing);
        rest(20);
        game(() -> MC.getToasts().clear());
        shot("leave-1-waits");
        list();
        away();
        check("the list is on the moss", from() == Blocks.MOSS_BLOCK, from());
        shot("leave-2-list");
        over();
        check("it tells who goes along", along().equals(Map.of(Blocks.LANTERN, 6)), along());
        check("and nothing is done yet", job().aside && count(all(), Blocks.MOSS_BLOCK) > 20, all().size());
        shot("leave-3-before-the-click");
        click(HIT);
        check("the moss is out, and the work goes on", until(20, () -> job() == null || !job().aside && count(all(), Blocks.MOSS_BLOCK) == 0), job());
        check("it was told", until(10, () -> said().stream().anyMatch(s -> s.contains("left_out"))), said());
        shot("leave-4-goes-on");
        check("the book goes out of the way by itself", until(120, () -> MC.screen == null), MC.screen);
        film("leave-5-light", 8, 3);
        check("and it is done", finish(900) && drawn() == 0, "still working, " + drawn());
        rest(20);
        var want = new TreeMap<BlockPos, BlockState>();
        whole.forEach((p, s) -> {
            if (!s.is(Blocks.MOSS_BLOCK) && !s.is(Blocks.LANTERN)) want.put(p, s);
        });
        check("all but the moss and the lanterns is there, and the grass is where it was", wrong(want).isEmpty(), wrong(want));
        litter();
        shot("leave-6-done");
        tap(code("key.runo.undo"));
        check("one step takes all of it back", finish(900) && wrong(Map.of()).isEmpty(), wrong(Map.of()));
        litter();

        // In the drawing: out, back, out again, and a step back.
        draw(true);
        whole = all();
        list();
        away();
        over();
        click(HIT);
        check("out of the drawing", until(20, () -> count(all(), Blocks.MOSS_BLOCK) == 0), all().size());
        check("and it is told of on the other leaf", until(20, () -> !out().isEmpty() && out().get(0).of() == Blocks.MOSS_BLOCK && out().get(0).along() == 6), out());
        rest(16);
        away();
        shot("leave-7-out");
        tap(GLFW.GLFW_KEY_ESCAPE);
        film("leave-7-light", 14, 1);
        list();
        away();
        check("one is there to be clicked", overOut(Blocks.MOSS_BLOCK), out());
        shot("leave-8-back-before");
        click(HIT);
        check("one click brings it back", until(20, () -> all().size() == garden().size()) && all().equals(whole), all().size());
        rest(10);
        check("and nothing is out", out().isEmpty(), out());
        shot("leave-9-back");
        close();

        // One after the other. What only grows can be left out as well, and with four of them there are no names.
        for (var i : List.of(Items.MOSS_BLOCK, Items.BONE_MEAL, Items.WHITE_CARPET, Items.OAK_FENCE)) {
            list();
            line(i);
            over();
            if (i == Items.BONE_MEAL) shot("leave-10-grass");
            int was = all().size();
            click(HIT);
            check(i + " is out", until(20, () -> all().size() < was), all().size());
            rest(8);
            if (i == Items.WHITE_CARPET) {
                away();
                shot("leave-11-three");
            }
            close();
        }
        list();
        away();
        check("four are out", out().size() == 4, out());
        shot("leave-12-four");
        overOut(Blocks.WHITE_CARPET);
        shot("leave-12-four-pointer");
        close();
        page(Page.TRAIL); // the molds are at the foot of the same leaf
        list();
        away();
        shot("leave-12-four-and-molds");
        close();
        page(Page.STAKE);
        for (int i = 0; i < 4; i++) {
            tap(code("key.runo.undo"));
            rest(6);
        }
        check("a step back for each", all().equals(whole), all().size());

        // The family stays, whatever the strip says.
        list();
        line(Items.SPRUCE_LOG);
        over();
        shot("leave-13-family");
        close();

        // Nothing but that block.
        tap(code("key.runo.clear"));
        rest(6);
        server(() -> {
            var m = new BlockMap();
            for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) m.put(new BlockPos(x, 0, z).asLong(), Blocks.MOSS_BLOCK.defaultBlockState(), false);
            data().plan = new Plan(m, new Vec3i(5, 1, 5), BlockPos.ZERO, false, 0);
            data().page = 0;
            Grimoire.point(me(), ToServer.Use.PASTE, AT.offset(5, 1, 4), Direction.UP, 0);
        });
        rest(8);
        int only = drawn();
        list();
        over();
        click(HIT);
        check("there was nothing else, so the drawing is gone", only == 25 && until(20, () -> drawn() == 0), only + ", " + drawn());
        check("which is said", said().stream().anyMatch(s -> s.contains("left_out_all")), said());
        rest(8);
        shot("leave-14-only");
        close();
        shot("leave-14-only-said");
        tap(code("key.runo.undo"));
        check("and one step brings it back", until(20, () -> drawn() == 25), drawn());
        tap(code("key.runo.clear"));
        rest(6);

        // In creative.
        draw(false);
        server(() -> me().setGameMode(GameType.CREATIVE));
        rest(10);
        list();
        line(Items.MOSS_BLOCK);
        over();
        shot("leave-15-creative");
        click(HIT);
        check("in creative too", until(20, () -> count(all(), Blocks.MOSS_BLOCK) == 0), all().size());
        close();
        tap(code("key.runo.execute"));
        check("it is made", finish(900) && drawn() == 0, "still working, " + drawn());
        rest(10);
        check("without it", wrong(want).isEmpty(), wrong(want));
        litter();
        server(() -> me().setGameMode(GameType.SURVIVAL));
        rest(6);
        game(() -> Words.choose("game"));
    }

    /** The leaf in every language, at the size that asks the most: before the click, after it, and what the corner says. */
    static void words() {
        draw(true);
        int was = game(() -> MC.options.guiScale().get());
        game(() -> {
            MC.options.guiScale().set(4);
            MC.resizeDisplay();
        });
        rest(6);
        for (var code : Words.all()) {
            game(() -> Words.choose(code));
            rest(2);
            shot("out-0-" + code);
            list();
            line(Items.MOSS_BLOCK);
            over();
            shot("out-1-" + code);
            click(HIT);
            until(20, () -> count(all(), Blocks.MOSS_BLOCK) == 0);
            rest(16);
            overOut(Blocks.MOSS_BLOCK);
            shot("out-2-" + code);
            close();
            rest(2);
            shot("out-3-" + code);
            tap(code("key.runo.undo"));
            check("back again in " + code, until(20, () -> all().size() == garden().size()), all().size());
            rest(4);
            var tight = tight(code);
            check("there is room for the words of " + code, tight.isEmpty(), tight);
        }
        game(() -> Words.choose("game"));
        game(() -> {
            MC.options.guiScale().set(was);
            MC.resizeDisplay();
        });
        rest(6);
        tap(code("key.runo.clear"));
        rest(4);
    }

    /** What is written in a room of its own is not cut short: it is never less than 0.6 of its size. */
    private static List<String> tight(String code) {
        return game(() -> {
            var l = new java.util.ArrayList<String>();
            for (var e : Map.of("screen.leave", 92, "screen.leave.same", 92, "screen.leave.more", 92, "screen.out", 117, "screen.leave.family", 101, "screen.leave.only", 113, "screen.bill.change", 117, "hud.blocks.lacks", 156).entrySet()) {
                var text = net.minecraft.network.chat.Component.translatable("runo." + e.getKey(), "128");
                float k = e.getValue() / (float) MC.font.width(text);
                if (k < 0.6f) l.add(e.getKey() + " would be " + k + " of its size: " + text.getString());
            }
            return l;
        });
    }
}
