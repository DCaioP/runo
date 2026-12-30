package runo.playtest;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import runo.Config;
import runo.book.BookData;
import runo.book.BookItem;
import runo.book.BookMenu;
import runo.book.BookStore;
import runo.book.Grimoire;
import runo.book.Wings;
import runo.core.Rack;
import runo.net.ToServer;
import runo.registry.ModRegistry;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** The Telurite Plume: who flies, who pays, and that nobody is ever dropped. */
@GameTestHolder("runo")
@PrefixGameTestTemplate(false)
public final class WingTests {
    private static final String T = "bench";
    /** Those who wear a ring of some other mod, that lets them fly at each tick. */
    private static final Set<UUID> RINGS = new HashSet<>();

    static {
        MinecraftForge.EVENT_BUS.addListener((TickEvent.PlayerTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END && RINGS.contains(e.player.getUUID())) e.player.getAbilities().mayfly = true;
        });
    }

    /** What the game does with somebody who is really there. */
    private static void live(ServerPlayer p, int ticks) {
        for (int i = 0; i < ticks; i++) {
            ForgeEventFactory.onPlayerPreTick(p);
            ForgeEventFactory.onPlayerPostTick(p);
        }
    }

    private static Bench bench(GameTestHelper t, int cover) {
        var b = new Bench(t, cover);
        b.goodTools();
        b.player.getAbilities().flying = b.player.getAbilities().invulnerable = false;
        ground(b, true);
        return b;
    }

    /** Something to stand on, or nothing. */
    private static void ground(Bench b, boolean there) {
        b.set(Bench.SIZE / 2, Bench.HIGH - 5, Bench.SIZE / 2, there ? Blocks.STONE : Blocks.AIR);
    }

    private static void plume(Bench b) {
        b.data.tools.setStackInSlot(2, new ItemStack(ModRegistry.PLUME.get()));
    }

    private static void rise(Bench b) {
        live(b.player, 1);
        b.check(b.player.getAbilities().mayfly, "it may rise");
        b.player.getAbilities().flying = true;
        ground(b, false);
    }

    private static boolean may(Bench b) {
        return b.player.getAbilities().mayfly;
    }

    private static boolean hurts(ServerPlayer p) {
        return ForgeHooks.onLivingFall(p, 40, 1) != null;
    }

    @GameTest(template = T, timeoutTicks = 100)
    public static void the_plume_lifts_whoever_has_the_book_open(GameTestHelper t) {
        var b = bench(t, 2);
        live(b.player, 12);
        b.check(!may(b), "not without a plume");
        plume(b);
        live(b.player, 1);
        b.check(may(b) && !b.player.getAbilities().flying, "with one, and it does not push");
        b.act(ToServer.Action.TOGGLE);
        live(b.player, 1);
        b.check(!b.data.open && !may(b), "not with the book closed");
        b.act(ToServer.Action.TOGGLE);
        live(b.player, 1);
        b.check(may(b), "open again");
        BookItem.setEnergy(b.book, 0);
        live(b.player, 12);
        b.check(!may(b), "not without energy");
        BookItem.setEnergy(b.book, 100_000);
        live(b.player, 12);
        b.check(may(b), "energy again");
        b.data.tools.setStackInSlot(2, ItemStack.EMPTY);
        live(b.player, 1);
        b.check(!may(b), "not once it is taken out");
        b.done();
    }

    /** The game makes it five times slower to break something with nothing under the feet. Whom the plume holds is spared that, and nobody else is. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void aloft_a_block_breaks_as_on_the_ground(GameTestHelper t) {
        var b = bench(t, 2);
        plume(b);
        live(b.player, 1);
        var p = b.player;
        var at = b.abs(5, Bench.HIGH - 5, 5);
        var stone = Blocks.STONE.defaultBlockState();
        b.set(5, Bench.HIGH - 5, 5, Blocks.STONE);
        p.getInventory().selected = 1;
        java.util.function.Supplier<Float> speed = () -> stone.getDestroyProgress(p, b.level, at);
        var own = new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE);
        for (int way = 0; way < 2; way++) { // with a pick of one's own, and with the one in the book
            String what = way == 0 ? "in the hand: " : "from the book: ";
            p.getInventory().setItem(1, way == 0 ? own : ItemStack.EMPTY);
            b.data.wield(way == 0 ? Rack.HAND : 0);
            p.getAbilities().flying = false;
            p.setOnGround(true);
            float ground = speed.get();
            b.check(ground > 0.01f, what + ground);
            p.setOnGround(false);
            near(b, speed.get(), ground / 5, what + "a jump is a jump");
            rise(b);
            live(p, 1);
            p.setOnGround(false);
            near(b, speed.get(), ground, what + "held by the plume");
            p.setOnGround(true); // the game takes them for landed before they are, and then takes nothing away
            near(b, speed.get(), ground, what + "and never more than that");
            p.setOnGround(false);
            PlayerEvents.with(e -> e.setNewSpeed(e.getNewSpeed() * 5), () -> near(b, speed.get(), ground, what + "somebody else had made up for it"));
            RINGS.add(p.getUUID());
            live(p, 1);
            p.getAbilities().flying = true;
            near(b, speed.get(), ground / 5, what + "a ring is not a plume");
            RINGS.remove(p.getUUID());
            p.getAbilities().mayfly = p.getAbilities().flying = false; // and whoever takes a ring off takes back what it gave
            ground(b, true);
            live(p, 2);
        }
        b.data.wield(Rack.HAND);
        b.done();
    }

    private static void near(Bench b, float is, float want, String what) {
        b.check(Math.abs(is - want) < want * 0.01f, what + ": " + is + ", not " + want);
    }

    /** Another mod that has its say on how fast a block breaks, for as long as something is tried. */
    private static final class PlayerEvents {
        static void with(java.util.function.Consumer<net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed> says, Runnable what) {
            java.util.function.Consumer<net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed> all = says::accept;
            MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed.class, all);
            try {
                what.run();
            } finally {
                MinecraftForge.EVENT_BUS.unregister(all);
            }
        }
    }

    @GameTest(template = T, timeoutTicks = 100)
    public static void only_the_air_is_paid(GameTestHelper t) {
        var b = bench(t, 2);
        plume(b);
        int cost = Config.FLIGHT.get(), had = b.energy();
        live(b.player, 200);
        b.same(b.energy(), had, "standing on the ground");
        rise(b);
        live(b.player, 100);
        b.same(had - b.energy(), 5 * cost, "five seconds in the air");
        // Short hops are not free, and none is paid twice.
        had = b.energy();
        for (int i = 0; i < 20; i++) {
            b.player.getAbilities().flying = true;
            ground(b, false);
            live(b.player, 5);
            b.player.getAbilities().flying = false;
            ground(b, true);
            live(b.player, 5);
        }
        b.same(had - b.energy(), 5 * cost, "twenty hops of a quarter of a second");
        b.player.setGameMode(GameType.CREATIVE);
        b.player.getAbilities().flying = true;
        ground(b, false);
        had = b.energy();
        live(b.player, 100);
        b.same(b.energy(), had, "in creative");
        b.done();
    }

    /** A ring, an armour, the mode: whoever flies by other means is not charged, and goes on flying when the book closes. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void the_flight_of_others_is_not_touched(GameTestHelper t) {
        var b = bench(t, 2);
        plume(b);
        var a = b.player.getAbilities();
        RINGS.add(b.player.getUUID());
        a.flying = true;
        ground(b, false);
        live(b.player, 1);
        int had = b.energy();
        live(b.player, 100);
        b.same(b.energy(), had, "with a ring from before");
        b.act(ToServer.Action.TOGGLE);
        live(b.player, 5);
        b.check(a.mayfly && a.flying, "the ring goes on when the book closes");
        // The ring goes away in the air, and the plume takes over.
        b.act(ToServer.Action.TOGGLE);
        live(b.player, 1);
        RINGS.remove(b.player.getUUID());
        a.mayfly = a.flying = false;
        live(b.player, 1);
        b.check(a.mayfly && a.flying, "from the ring to the plume without a fall");
        live(b.player, 40);
        b.check(b.energy() < had, "and now it is paid");
        // And the ring comes back while the plume lifts.
        RINGS.add(b.player.getUUID());
        live(b.player, 1);
        had = b.energy();
        live(b.player, 60);
        b.same(b.energy(), had, "with a ring put on later");
        b.act(ToServer.Action.TOGGLE);
        live(b.player, 5);
        b.check(a.mayfly && a.flying, "it is not taken away with the book");
        RINGS.remove(b.player.getUUID());
        // The mode of the game, both ways.
        a.mayfly = a.flying = false;
        b.act(ToServer.Action.TOGGLE);
        live(b.player, 1);
        b.player.setGameMode(GameType.CREATIVE);
        a.flying = true;
        live(b.player, 5);
        b.act(ToServer.Action.TOGGLE);
        live(b.player, 5);
        b.check(a.mayfly && a.flying && a.instabuild && a.invulnerable, "creative stays creative");
        b.act(ToServer.Action.TOGGLE);
        live(b.player, 1);
        b.player.setGameMode(GameType.SURVIVAL);
        live(b.player, 1);
        b.check(a.mayfly && a.flying && !a.instabuild, "and back in survival the plume holds");
        b.done();
    }

    @GameTest(template = T, timeoutTicks = 100)
    public static void nobody_is_dropped(GameTestHelper t) {
        var b = bench(t, 0);
        plume(b);
        rise(b);
        BookItem.setEnergy(b.book, Config.FLIGHT.get() * 2 + 1);
        live(b.player, 40);
        b.check(may(b), "two seconds are paid");
        live(b.player, 1);
        b.check(!may(b) && !b.player.getAbilities().flying, "and no more");
        b.check((b.data.wings.shown() & Wings.SOFT) != 0, "it is a soft way down");
        b.same(b.energy(), 1, "what is not enough is not taken");
        live(b.player, 100);
        b.check(!hurts(b.player), "however long it takes");
        b.player.setOnGround(true); // the server believes so from four blocks up
        live(b.player, 5);
        b.check(!hurts(b.player), "to the ground itself, and not to where the server guesses it");
        // On the ground it is over: the next fall is an ordinary one.
        ground(b, true);
        live(b.player, 1);
        b.check(hurts(b.player) && b.data.wings.shown() == 0, "and only until the ground");
        // By closing the book, by taking the plume out, by losing the book.
        for (int i = 0; i < 3; i++) {
            BookItem.setEnergy(b.book, 50_000);
            ground(b, true);
            live(b.player, 12);
            rise(b);
            live(b.player, 5);
            int way = i;
            if (way == 0) b.act(ToServer.Action.TOGGLE);
            else if (way == 1) b.data.tools.setStackInSlot(2, ItemStack.EMPTY);
            else b.player.getInventory().setItem(0, ItemStack.EMPTY);
            live(b.player, 25);
            b.check(!may(b) && !hurts(b.player), "a soft way down, " + way);
            if (way == 0) b.act(ToServer.Action.TOGGLE);
            else if (way == 1) plume(b);
        }
        b.done();
    }

    /** What the disk remembers of somebody in the air is not a flight for ever, and not a fall either. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void who_left_in_the_air_comes_back_softly(GameTestHelper t) {
        var b = bench(t, 2);
        plume(b);
        rise(b);
        live(b.player, 30);
        var players = b.level.getServer().getPlayerList();
        players.remove(b.player);
        var again = new ServerPlayer(b.level.getServer(), b.level, b.player.getGameProfile());
        var c = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(c);
        players.placeNewPlayer(c, again);
        b.check(!again.getAbilities().mayfly && !BookStore.of(again).open, "nobody flies with a closed book");
        live(again, 20);
        b.check(!again.getAbilities().mayfly && !hurts(again), "and nobody falls");
        ground(b, true);
        live(again, 1);
        b.check(hurts(again) && !again.getPersistentData().contains("runo_in_the_air"), "until the ground");
        Grimoire.act(again, ToServer.Action.FLOAT, 0);
        live(again, 2);
        b.check(again.getAbilities().mayfly, "the plume is still in the book");
        again.discard();
        players.remove(again);
        b.done();
    }

    @GameTest(template = T, timeoutTicks = 200)
    public static void the_dead_do_not_fly(GameTestHelper t) {
        var b = bench(t, 2);
        plume(b);
        rise(b);
        live(b.player, 5);
        b.player.setHealth(0);
        live(b.player, 1);
        b.check(!may(b) && b.data.wings.shown() == 0, "not while dead");
        var players = b.level.getServer().getPlayerList();
        var next = players.respawn(b.player, false);
        live(next, 5);
        b.check(!next.getAbilities().mayfly && hurts(next), "nor right after");
        players.remove(next);
        b.done();
    }

    /** The plume belongs to whom the book belongs. Whoever picks the book up has a closed book in the hand. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void the_book_of_somebody_else_lifts_nobody(GameTestHelper t) {
        var b = bench(t, 2);
        plume(b);
        rise(b);
        var other = bench(t, 2);
        other.player.getInventory().setItem(0, b.book.copy());
        b.player.getInventory().setItem(0, ItemStack.EMPTY);
        live(b.player, 25);
        live(other.player, 25);
        b.check(!may(b) && !may(other), "neither of them");
        other.player.discard();
        b.level.getServer().getPlayerList().remove(other.player);
        b.done();
    }

    /** One place among the tools, one plume for each book, and none that comes from nowhere. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void a_plume_is_one_of_the_tools_and_only_one(GameTestHelper t) {
        var b = bench(t, 2);
        var item = ModRegistry.PLUME.get();
        for (int i = 0; i < Rack.SLOTS; i++) b.data.tools.setStackInSlot(i, ItemStack.EMPTY);
        b.player.getInventory().setItem(20, new ItemStack(item));
        b.player.getInventory().setItem(21, new ItemStack(item));
        var menu = new BookMenu(1, b.player.getInventory(), b.data);
        for (int n = 0; n < 3; n++) for (int i = BookMenu.OWN; i < menu.slots.size(); i++) if (menu.slots.get(i).getItem().is(item)) menu.quickMoveStack(b.player, i);
        b.same(b.has(item), 1, "the second stays in the bag");
        int in = 0;
        for (int i = 0; i < Rack.SLOTS; i++) in += b.data.tools.getStackInSlot(i).getCount();
        b.same(in, 1, "in the book");
        b.check(b.data.holds(item), "it is found");
        int at = b.data.tools.getStackInSlot(0).is(item) ? 0 : b.data.tools.getStackInSlot(1).is(item) ? 1 : 2;
        // It breaks nothing, and is not locked.
        b.check(b.data.rack().pick(Blocks.OBSIDIAN.defaultBlockState()) == null, "it is no pickaxe");
        b.act(ToServer.Action.LOCK, at);
        b.same(b.data.lock, -1, "locked");
        b.data.lock = at;
        b.data.tools.setStackInSlot(at == 0 ? 1 : 0, new ItemStack(Items.DIAMOND_PICKAXE));
        b.check(b.data.rack().pick(Blocks.OBSIDIAN.defaultBlockState()) != null, "a lock from before it came is worth nothing");
        b.check(!Rack.isTool(new ItemStack(item)), "a Monolith does not take it");
        // To the disk and back.
        var blocks = b.level.holderLookup(net.minecraft.core.registries.Registries.BLOCK);
        var saved = b.data.save();
        b.check(BookData.load(blocks, saved, () -> {}).holds(item), "kept on the disk");
        // And out again.
        b.check(!menu.quickMoveStack(b.player, BookData.PAGES + at).isEmpty(), "it comes out");
        b.same(b.has(item), 2, "both in the bag");
        b.check(!b.data.holds(item), "none in the book");
        b.done();
    }
}
