package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import runo.book.BookItem;
import runo.book.Grimoire;
import runo.book.Page;
import runo.core.Rack;
import runo.net.ToServer.Action;
import runo.registry.ModRegistry;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Breaking by hand with a tool of the book: the same as with it in the hand, and it never leaves the book. */
@GameTestHolder("runo_wield")
@PrefixGameTestTemplate(false)
public final class WieldTests {
    private static final String T = "bench";
    private static final int UP = 9;
    private static final Item[] TOOLS = {Items.DIAMOND_PICKAXE, Items.DIAMOND_SHOVEL, Items.DIAMOND_AXE};

    /** Somebody who stands on a flat land, with a rune in use, those tools in the book and nothing in the hands. */
    private static Bench by(GameTestHelper t, ItemStack... tools) {
        var b = new Bench(t);
        b.flat(8);
        b.tools(tools);
        b.page(Page.PLAIN);
        b.player.getInventory().selected = 1;
        b.player.getAbilities().flying = false;
        stand(b, 20, 20);
        return b;
    }

    private static void stand(Bench b, int x, int z) {
        var at = b.abs(x, UP, z);
        b.player.teleportTo(b.level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        b.player.setOnGround(true);
    }

    private static ItemStack of(Item i, Object... enchantments) {
        var s = new ItemStack(i);
        for (int k = 0; k < enchantments.length; k += 2) s.enchant((Enchantment) enchantments[k], (Integer) enchantments[k + 1]);
        return s;
    }

    private static void hit(Bench b, BlockPos at, ServerboundPlayerActionPacket.Action what) {
        b.player.gameMode.handleBlockBreakAction(at, what, Direction.UP, b.level.getMaxBuildHeight(), 0);
    }

    private static void start(Bench b, BlockPos at) {
        hit(b, at, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
    }

    private static void stop(Bench b, BlockPos at) {
        hit(b, at, ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK);
    }

    /** Puts it there and says in how many ticks the game would have it broken, as whoever breaks it is now. */
    private static int ticks(Bench b, BlockPos at) {
        float k = b.level.getBlockState(at).getDestroyProgress(b.player, b.level, at);
        return k <= 0 ? 9999 : (int) Math.ceil(1 / k);
    }

    private static BlockPos put(Bench b, int x, int z, Block what) {
        b.set(x, UP, z, what);
        return b.abs(x, UP, z);
    }

    /** Of that, on the floor and in the bag. */
    private static int items(Bench b, Item i) {
        return b.has(i) + b.level.getEntitiesOfClass(ItemEntity.class, b.player.getBoundingBox().inflate(40), e -> e.getItem().is(i)).stream().mapToInt(e -> e.getItem().getCount()).sum();
    }

    /** All of that kind that there is: in the book, in the hands, on the floor. */
    private static int all(Bench b, Item i) {
        int n = items(b, i);
        for (int k = 0; k < Rack.SLOTS; k++) if (b.data.tools.getStackInSlot(k).is(i)) n += b.data.tools.getStackInSlot(k).getCount();
        return n;
    }

    private static int wear(Bench b, int slot) {
        return b.data.tools.getStackInSlot(slot).getDamageValue();
    }

    /** Something of another mod that listens for as long as that takes. */
    private static <E extends Event> void meanwhile(Consumer<E> other, Runnable what) {
        MinecraftForge.EVENT_BUS.addListener(other);
        try {
            what.run();
        } finally {
            MinecraftForge.EVENT_BUS.unregister(other);
        }
    }

    /** Speed and what the game thinks of the drops, for each kind of tool on each kind of block: the very same number, in the book and in the hand. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void a_tool_is_as_fast_as_in_the_hand(GameTestHelper t) {
        var b = by(t);
        var kinds = new ItemStack[]{of(Items.WOODEN_PICKAXE), of(Items.IRON_PICKAXE), of(Items.DIAMOND_PICKAXE, Enchantments.BLOCK_EFFICIENCY, 5), of(Items.GOLDEN_PICKAXE), of(Items.IRON_SHOVEL), of(Items.NETHERITE_SHOVEL, Enchantments.BLOCK_EFFICIENCY, 3),
                of(Items.STONE_AXE), of(Items.DIAMOND_AXE, Enchantments.BLOCK_EFFICIENCY, 1), of(Items.IRON_HOE), of(Items.SHEARS), of(Items.IRON_SWORD)};
        var blocks = new Block[]{Blocks.STONE, Blocks.DEEPSLATE, Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.SAND, Blocks.OAK_LOG, Blocks.OAK_LEAVES, Blocks.OBSIDIAN, Blocks.DIAMOND_ORE, Blocks.COBWEB, Blocks.WHITE_WOOL, Blocks.GLASS, Blocks.BEDROCK};
        AtomicInteger seen = new AtomicInteger();
        Runnable each = () -> {
            for (var s : kinds) for (var k : blocks) {
                var at = put(b, 21, 21, k);
                var state = k.defaultBlockState();
                b.data.wield(Rack.HAND);
                b.player.getInventory().setItem(1, s.copy());
                float hand = state.getDestroyProgress(b.player, b.level, at);
                boolean drops = b.player.hasCorrectToolForDrops(state);
                b.player.getInventory().setItem(1, ItemStack.EMPTY);
                float bare = state.getDestroyProgress(b.player, b.level, at);
                b.data.tools.setStackInSlot(2, s.copy());
                b.act(Action.WIELD, 2);
                b.same(b.data.wield, 2, "it is taken up");
                b.same(state.getDestroyProgress(b.player, b.level, at), hand, s + " on " + k);
                b.same(b.player.hasCorrectToolForDrops(state), drops, s + " on " + k + ", drops");
                b.check(b.player.getMainHandItem().isEmpty(), "nothing is left in the hand");
                if (hand != bare) seen.incrementAndGet();
            }
        };
        each.run();
        b.check(seen.get() > 25, "it makes a difference: " + seen);
        b.player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 200, 1));
        each.run();
        b.player.removeAllEffects();
        b.player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 200, 0));
        each.run();
        b.player.setOnGround(false);
        each.run();
        // Another mod that looks at what is in the hand is heard with the tool in it.
        b.player.removeAllEffects();
        b.player.setOnGround(true);
        WieldTests.<PlayerEvent.BreakSpeed>meanwhile(e -> {
            if (e.getEntity() == b.player) e.setNewSpeed(e.getEntity().getMainHandItem().is(Items.IRON_PICKAXE) ? e.getNewSpeed() * 3 : 0.5f);
        }, each);
        b.done();
    }

    /** From the first blow to the block on the floor, in as many ticks as with the same tool in the hand; it wears by one, and nothing else changes. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void it_breaks_and_wears_and_asks_for_no_energy(GameTestHelper t) {
        var b = by(t, of(TOOLS[0]), of(TOOLS[1]), of(TOOLS[2]));
        b.player.getInventory().setItem(1, new ItemStack(Items.TORCH, 7));
        int full = b.energy();
        var stone = put(b, 21, 21, Blocks.STONE);
        b.act(Action.WIELD, 0);
        int n = ticks(b, stone);
        b.check(n < 20, "faster than by hand: " + n);
        var s = t.startSequence().thenExecute(() -> start(b, stone)).thenIdle(n).thenExecute(() -> {
            stop(b, stone);
            b.check(b.level.getBlockState(stone).isAir(), "broken");
            b.same(items(b, Items.COBBLESTONE), 1, "cobblestone");
            b.same(wear(b, 0), 1, "wear");
            b.same(b.player.getInventory().getItem(1).toString(), "7 torch", "what was in the hand");
            b.same(b.energy(), full, "energy");
            BookItem.setEnergy(b.book, 0); // and a book that has none is the same
        });
        for (int i = 0; i < 3; i++) {
            int k = i;
            var at = b.abs(22, UP, 19 + i);
            s = s.thenExecute(() -> {
                put(b, 22, 19 + k, new Block[]{Blocks.STONE, Blocks.DIRT, Blocks.OAK_LOG}[k]);
                b.act(Action.WIELD, Rack.ANY);
                start(b, at);
            }).thenIdle(12).thenExecute(() -> {
                stop(b, at);
                b.check(b.level.getBlockState(at).isAir(), "broken by the best one: " + k);
                b.same(wear(b, 0) + ", " + wear(b, 1) + ", " + wear(b, 2), "2, " + (k > 0 ? 1 : 0) + ", " + (k > 1 ? 1 : 0), "only the right one wears");
                b.same(b.data.wielded, k, "and it is what the others see");
            });
        }
        s.thenExecute(() -> {
            b.same(items(b, Items.DIRT) + items(b, Items.OAK_LOG), 2, "dirt and a log");
            for (var i : TOOLS) b.same(all(b, i), 1, "tools " + i);
            b.done();
        });
    }

    /** What a tool cannot take gives nothing, and Fortune, Silk Touch and the experience are of the tool that is in the book. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void what_drops_is_up_to_the_tool(GameTestHelper t) {
        int now = 100; // so much Efficiency that the first blow is enough
        var b = by(t, of(Items.STONE_PICKAXE, Enchantments.BLOCK_EFFICIENCY, now), of(Items.IRON_PICKAXE, Enchantments.BLOCK_EFFICIENCY, now), of(Items.DIAMOND_PICKAXE, Enchantments.BLOCK_EFFICIENCY, now, Enchantments.SILK_TOUCH, 1),
                of(Items.NETHERITE_PICKAXE, Enchantments.BLOCK_EFFICIENCY, now, Enchantments.BLOCK_FORTUNE, 3));
        class One {
            void with(int slot, Block k, int times) {
                b.act(Action.WIELD, slot);
                for (int i = 0; i < times; i++) {
                    var at = put(b, 21, 21, k);
                    start(b, at);
                    b.check(b.level.getBlockState(at).isAir(), "broken at once: " + k);
                }
            }
        }
        var one = new One();
        one.with(0, Blocks.DIAMOND_ORE, 5);
        b.same(items(b, Items.DIAMOND) + items(b, Items.DIAMOND_ORE), 0, "from stone, nothing");
        one.with(1, Blocks.DIAMOND_ORE, 5);
        b.same(items(b, Items.DIAMOND), 5, "from iron, one each");
        one.with(2, Blocks.DIAMOND_ORE, 5);
        b.same(items(b, Items.DIAMOND_ORE), 5, "with Silk Touch, the ore");
        one.with(2, Blocks.STONE, 3);
        b.same(items(b, Items.STONE) + ", " + items(b, Items.COBBLESTONE), "3, 0", "and the stone as it is");
        int had = items(b, Items.DIAMOND);
        one.with(3, Blocks.DIAMOND_ORE, 40);
        b.check(items(b, Items.DIAMOND) - had > 55, "with Fortune, more: " + (items(b, Items.DIAMOND) - had));
        b.same(wear(b, 0) + ", " + wear(b, 1) + ", " + wear(b, 2) + ", " + wear(b, 3), "5, 5, 8, 40", "wear");
        b.check(!b.level.getEntitiesOfClass(net.minecraft.world.entity.ExperienceOrb.class, b.player.getBoundingBox().inflate(8)).isEmpty(), "experience, from the ones without Silk Touch");
        b.done();
    }

    /** With one use left it stops, and says so; whatever is best goes to another one that can. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void the_last_use_is_never_spent(GameTestHelper t) {
        var pick = of(Items.IRON_PICKAXE, Enchantments.BLOCK_EFFICIENCY, 100);
        pick.setDamageValue(pick.getMaxDamage() - 2);
        var b = by(t, pick, of(Items.IRON_SHOVEL, Enchantments.BLOCK_EFFICIENCY, 100));
        b.act(Action.WIELD, 0);
        var at = put(b, 21, 21, Blocks.STONE);
        start(b, at);
        b.check(b.level.getBlockState(at).isAir(), "the one before the last is spent");
        for (int which : new int[]{0, Rack.ANY}) {
            b.act(Action.WIELD, which);
            put(b, 21, 21, Blocks.STONE);
            start(b, at);
            stop(b, at);
            b.check(b.level.getBlockState(at).is(Blocks.STONE), "the last is not");
            b.same(b.data.tools.getStackInSlot(0).getMaxDamage() - wear(b, 0), 1, "uses left");
        }
        b.data.tools.setStackInSlot(2, of(Items.STONE_PICKAXE, Enchantments.BLOCK_EFFICIENCY, 100));
        start(b, at);
        b.check(b.level.getBlockState(at).isAir(), "with another one there, it goes on");
        b.same(wear(b, 2), 1, "with that one");
        // A blade pays two for each block, so it stops at two: in the hand and in a work.
        var sword = of(Items.IRON_SWORD);
        sword.setDamageValue(sword.getMaxDamage() - 2);
        b.check(Rack.isWorn(sword), "a blade is worn one use before");
        b.data.tools.setStackInSlot(3, sword);
        b.act(Action.WIELD, 3);
        put(b, 21, 21, Blocks.COBWEB);
        start(b, at);
        stop(b, at);
        b.check(b.level.getBlockState(at).is(Blocks.COBWEB) && b.data.tools.getStackInSlot(3).is(Items.IRON_SWORD), "the sword is still there");
        b.done();
    }

    /** What the best one cannot do is done by hand, as slowly as by hand; and a tool that was chosen does what it can. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void with_no_tool_for_it_it_is_the_hand(GameTestHelper t) {
        var b = by(t, of(Items.IRON_SHOVEL));
        for (var k : new Block[]{Blocks.STONE, Blocks.OAK_PLANKS, Blocks.DIRT}) {
            var at = put(b, 21, 21, k);
            b.act(Action.WIELD, Rack.HAND);
            int bare = ticks(b, at);
            b.act(Action.WIELD, Rack.ANY);
            b.check(k == Blocks.DIRT ? ticks(b, at) < bare : ticks(b, at) == bare, k + ": " + ticks(b, at) + " for " + bare);
        }
        b.data.lock = 0; // the lock is for the works: by hand each one is chosen by hand
        b.data.tools.setStackInSlot(1, of(Items.IRON_PICKAXE));
        var at = put(b, 21, 21, Blocks.STONE);
        b.check(ticks(b, at) < 20, "the locked shovel is not in the way");
        b.done();
    }

    /** Only what is there and is a tool, and only with the book open. A page, the block of the middle button and the closed book put it down. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void only_a_tool_can_be_taken_up(GameTestHelper t) {
        var b = by(t, of(TOOLS[0]), new ItemStack(ModRegistry.HOURGLASS.get(), 5), new ItemStack(ModRegistry.SPYGLASS.get()), ItemStack.EMPTY, of(TOOLS[1]));
        for (int bad : new int[]{1, 2, 3, -2, 6, 99, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            b.act(Action.WIELD, bad);
            b.same(b.data.wield, Rack.HAND, "place " + bad);
        }
        b.same(b.data.current(), Page.PLAIN, "the rune is in the hand");
        for (int good : new int[]{0, 4, Rack.ANY}) {
            b.act(Action.WIELD, good);
            b.same(b.data.wield, good, "place " + good);
            b.same(b.data.current(), null, "and no rune");
        }
        b.act(Action.WIELD, Rack.HAND);
        b.same(b.data.current(), Page.PLAIN, "down again, and the rune is back");
        b.act(Action.WIELD, 0);
        b.act(Action.PAGE, b.data.page);
        b.same(b.data.wield, Rack.HAND, "a page puts it down");
        b.act(Action.WIELD, 0);
        b.act(Action.TOGGLE);
        b.check(!b.data.open && b.data.wield == Rack.HAND, "so does closing the book");
        b.act(Action.WIELD, 0);
        b.same(b.data.wield, Rack.HAND, "and closed it has none");
        b.act(Action.TOGGLE);
        b.same(b.data.wield, Rack.HAND, "open again, it is the rune");
        b.tools(ItemStack.EMPTY, new ItemStack(ModRegistry.HOURGLASS.get()), ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        b.act(Action.WIELD, Rack.ANY);
        b.same(b.data.wield, Rack.HAND, "without tools there is no best one");
        b.done();
    }

    /** Closed, put down or taken out with a block half broken: the block falls back to the hand, and the tool is where it is. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void put_down_halfway(GameTestHelper t) {
        var b = by(t, of(TOOLS[0]), of(TOOLS[1]));
        var at = b.abs(21, UP, 21);
        var s = t.startSequence();
        Runnable[] ways = {() -> b.act(Action.TOGGLE), () -> b.act(Action.WIELD, Rack.HAND), () -> b.act(Action.PAGE, b.data.page), () -> {
            b.player.getInventory().setItem(5, b.data.tools.getStackInSlot(0));
            b.data.tools.setStackInSlot(0, ItemStack.EMPTY);
            Grimoire.tick(b.player);
            b.same(b.data.wield, Rack.ANY, "what is left in the book is taken up instead");
        }};
        for (int i = 0; i < ways.length; i++) {
            int k = i;
            s = s.thenExecute(() -> {
                if (!b.data.open) b.act(Action.TOGGLE);
                put(b, 21, 21, Blocks.STONE);
                b.act(Action.WIELD, 0);
                start(b, at);
            }).thenIdle(8).thenExecute(() -> {
                ways[k].run();
                stop(b, at);
                b.check(b.level.getBlockState(at).is(Blocks.STONE), "by hand it takes longer: " + k);
                hit(b, at, ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK);
                b.set(21, UP, 21, Blocks.AIR);
                b.same(all(b, TOOLS[0]), 1, "pickaxes, way " + k);
            }).thenIdle(3);
        }
        s.thenExecute(() -> {
            b.same(b.player.getInventory().getItem(5).getDamageValue(), 0, "and it did not wear");
            b.same(items(b, Items.COBBLESTONE), 0, "nothing came of it");
            b.done();
        });
    }

    /** Done before the server is: the game goes on by itself, and it is still the tool that breaks it. Not so if it was put down meanwhile. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void too_soon_for_the_server(GameTestHelper t) {
        var b = by(t, of(Items.IRON_PICKAXE, Enchantments.SILK_TOUCH, 1));
        var at = b.abs(21, UP, 21);
        t.startSequence().thenExecute(() -> {
            put(b, 21, 21, Blocks.STONE);
            b.act(Action.WIELD, 0);
            start(b, at);
            stop(b, at);
            b.check(b.level.getBlockState(at).is(Blocks.STONE), "not yet");
        }).thenIdle(20).thenExecute(() -> {
            b.check(b.level.getBlockState(at).isAir(), "broken by itself");
            b.same(items(b, Items.STONE), 1, "with Silk Touch");
            b.same(wear(b, 0), 1, "and it wears");
            // The other way round: begun by hand, and the tool taken up before the end. It is the tool that breaks it, and it is the tool that pays.
            put(b, 21, 21, Blocks.STONE);
            b.act(Action.WIELD, Rack.HAND);
            start(b, at);
            stop(b, at);
            b.act(Action.WIELD, 0);
        }).thenIdle(20).thenExecute(() -> {
            b.check(b.level.getBlockState(at).isAir(), "broken by itself again");
            b.same(wear(b, 0), 2, "no block for free");
            put(b, 21, 21, Blocks.DIRT);
            start(b, at);
            stop(b, at);
            b.act(Action.WIELD, Rack.HAND);
        }).thenIdle(30).thenExecute(() -> {
            b.check(b.level.getBlockState(at).isAir(), "and by hand");
            b.same(wear(b, 0), 2, "which wears nothing");
            b.done();
        });
    }

    /** Land that is somebody else's, or a block that another mod keeps: they are asked as for any tool, with it in the hand, and nothing wears. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void protected_land_stays(GameTestHelper t) {
        var b = by(t, of(TOOLS[0], Enchantments.BLOCK_EFFICIENCY, 100));
        b.player.getInventory().setItem(1, new ItemStack(Items.TORCH, 7));
        b.act(Action.WIELD, 0);
        var at = put(b, 21, 21, Blocks.STONE);
        var hits = new AtomicInteger();
        var breaks = new AtomicInteger();
        Runnable no = () -> {
            start(b, at);
            stop(b, at);
            b.check(b.level.getBlockState(at).is(Blocks.STONE), "it stays");
            b.same(wear(b, 0), 0, "no wear");
            b.same(all(b, TOOLS[0]), 1, "the pickaxe");
            b.same(b.player.getInventory().getItem(1).toString(), "7 torch", "what was in the hand");
        };
        WieldTests.<PlayerInteractEvent.LeftClickBlock>meanwhile(e -> {
            if (e.getEntity() != b.player) return;
            hits.incrementAndGet();
            b.check(e.getItemStack().is(TOOLS[0]), "with the tool in the hand");
            e.setCanceled(true);
        }, no);
        b.same(hits.get(), 2, "asked once for each blow");
        WieldTests.<BlockEvent.BreakEvent>meanwhile(e -> {
            if (e.getPlayer() != b.player) return;
            breaks.incrementAndGet();
            b.check(b.player.getMainHandItem().is(TOOLS[0]) && b.data.tools.getStackInSlot(0).isEmpty(), "in one place at a time");
            e.setCanceled(true);
        }, no);
        b.check(breaks.get() >= 1, "asked");
        t.startSequence().thenIdle(20).thenExecute(() -> {
            b.check(b.level.getBlockState(at).is(Blocks.STONE), "and it is not broken later either");
            start(b, at);
            b.check(b.level.getBlockState(at).isAir(), "without them it breaks");
            b.done();
        });
    }

    /** Killed by the very block that is being broken: what was in the hand falls, and the tool is in the book. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void dying_with_it_in_the_hand(GameTestHelper t) {
        var b = by(t, of(TOOLS[0], Enchantments.BLOCK_EFFICIENCY, 100));
        b.player.getInventory().setItem(1, new ItemStack(Items.TORCH, 7));
        b.player.getAbilities().invulnerable = false;
        b.act(Action.WIELD, 0);
        var at = put(b, 21, 21, Blocks.STONE);
        t.startSequence().thenIdle(70).thenExecute(() -> { // whoever has just come cannot be hurt
            WieldTests.<BlockEvent.BreakEvent>meanwhile(e -> {
                if (e.getPlayer() == b.player) b.player.kill();
            }, () -> start(b, at));
            b.check(b.player.isDeadOrDying(), "dead");
            b.same(all(b, TOOLS[0]), 1, "pickaxes");
            b.check(b.data.tools.getStackInSlot(0).is(TOOLS[0]), "in the book");
            b.same(items(b, Items.TORCH), 7, "torches");
            b.done();
        });
    }

    /** Gone from the server, or to another dimension, from inside of the breaking. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void leaving_with_it_in_the_hand(GameTestHelper t) {
        var b = by(t, of(TOOLS[0], Enchantments.BLOCK_EFFICIENCY, 100));
        b.player.getInventory().setItem(1, new ItemStack(Items.TORCH, 7));
        b.act(Action.WIELD, 0);
        var at = put(b, 21, 21, Blocks.STONE);
        var saved = new net.minecraft.nbt.ListTag[1];
        Runnable whole = () -> {
            b.same(all(b, TOOLS[0]), 1, "pickaxes");
            b.check(b.data.tools.getStackInSlot(0).is(TOOLS[0]), "in the book");
            b.same(b.player.getInventory().getItem(1).toString(), "7 torch", "what was in the hand");
        };
        var other = b.level.getServer().getLevel(Level.NETHER);
        if (other != null) {
            WieldTests.<BlockEvent.BreakEvent>meanwhile(e -> {
                if (e.getPlayer() == b.player) b.player.teleportTo(other, 0.5, 100, 0.5, 0, 0);
            }, () -> start(b, at));
            whole.run();
            b.check(b.player.level() == other, "elsewhere");
            stand(b, 20, 20);
            put(b, 21, 21, Blocks.STONE);
            if (!b.data.open) b.act(Action.TOGGLE);
            b.act(Action.WIELD, 0);
        } else runo.Runo.LOG.info("[wield] no other dimension here");
        WieldTests.<BlockEvent.BreakEvent>meanwhile(e -> {
            if (e.getPlayer() != b.player) return;
            b.leave();
            saved[0] = b.player.getInventory().save(new net.minecraft.nbt.ListTag());
        }, () -> start(b, at));
        whole.run();
        b.check(!saved[0].toString().contains("pickaxe"), "and it was not saved in the hand: " + saved[0]);
        t.succeed();
    }

    /** Tools that take more than one block, and mods that go on by themselves, each with the tool; and one that leaves something else in the hand loses nothing. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void more_than_one_block(GameTestHelper t) {
        var b = by(t, of(TOOLS[0], Enchantments.BLOCK_EFFICIENCY, 100));
        b.act(Action.WIELD, 0);
        for (int x = 20; x < 23; x++) for (int z = 21; z < 24; z++) put(b, x, z, Blocks.STONE);
        var busy = new boolean[1];
        WieldTests.<BlockEvent.BreakEvent>meanwhile(e -> {
            if (e.getPlayer() != b.player || busy[0]) return;
            busy[0] = true;
            for (int x = -1; x < 2; x++) for (int z = -1; z < 2; z++) if (x != 0 || z != 0) b.player.gameMode.destroyBlock(e.getPos().offset(x, 0, z));
        }, () -> start(b, b.abs(21, UP, 22)));
        for (int x = 20; x < 23; x++) for (int z = 21; z < 24; z++) b.check(b.at(x, UP, z).isAir(), "all nine");
        b.same(items(b, Items.COBBLESTONE), 9, "cobblestone");
        b.same(wear(b, 0), 9, "wear");
        put(b, 21, 22, Blocks.STONE);
        WieldTests.<BlockEvent.BreakEvent>meanwhile(e -> {
            if (e.getPlayer() == b.player) b.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK, 3));
        }, () -> start(b, b.abs(21, UP, 22)));
        b.same(items(b, Items.STICK), 3, "what was put in the hand is not lost");
        b.check(b.data.tools.getStackInSlot(0).isEmpty(), "and does not become a tool");
        b.done();
    }

    /** The other button does not use what nobody sees: the block of the bar stays, a chest opens, and the other hand puts its torch. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void the_other_button(GameTestHelper t) {
        var b = by(t, of(TOOLS[0]));
        b.player.getInventory().setItem(1, new ItemStack(Items.STONE, 5));
        b.player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH, 5));
        var floor = b.abs(21, UP - 1, 21);
        var on = new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false);
        class Use {
            void with(InteractionHand h, BlockHitResult at) {
                b.player.gameMode.useItemOn(b.player, b.level, b.player.getItemInHand(h), h, at);
            }
        }
        var use = new Use();
        b.act(Action.WIELD, 0);
        use.with(InteractionHand.MAIN_HAND, on);
        b.check(b.at(21, UP, 21).isAir() && b.player.getInventory().getItem(1).getCount() == 5, "the stone stays in the bar");
        use.with(InteractionHand.OFF_HAND, on);
        b.check(b.at(21, UP, 21).is(Blocks.TORCH), "the torch of the other hand");
        var chest = put(b, 22, 21, Blocks.CHEST);
        use.with(InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(chest).add(0, 0.5, 0), Direction.UP, chest, false));
        b.check(b.player.containerMenu != b.player.inventoryMenu, "the chest opens");
        b.player.closeContainer();
        b.set(21, UP, 21, Blocks.AIR);
        b.act(Action.WIELD, Rack.HAND);
        b.data.bare = true;
        use.with(InteractionHand.MAIN_HAND, on);
        b.check(b.at(21, UP, 21).is(Blocks.STONE), "and with it put down, the stone is put");
        b.done();
    }

    /** A drawing, the works and the locked tool know nothing of it: the same work, with a tool taken up while it goes on. */
    @GameTest(template = T, timeoutTicks = 600)
    public static void the_work_goes_on(GameTestHelper t) {
        var b = by(t, of(TOOLS[0]), of(TOOLS[1]), of(TOOLS[2]));
        for (int x = 24; x < 29; x++) for (int z = 24; z < 29; z++) b.column(x, z, 10);
        int before = b.matter();
        b.op(Page.PLAIN, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 0, 12);
        b.check(b.draftSize() > 30, "something is drawn");
        b.act(Action.EXECUTE);
        b.act(Action.WIELD, 0);
        b.check(b.data.wield == 0, "a tool in the hand");
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left");
            b.same(b.matter(), before, "earth and rock");
            b.same(b.data.wield, 0, "and the tool is still in the hand");
            for (var i : TOOLS) b.same(all(b, i), 1, "tools " + i);
            b.done();
        });
    }
}
