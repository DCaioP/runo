package runo.book;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import runo.Config;
import runo.Runo;
import runo.net.ToClient.Tone;
import runo.registry.ModRegistry;

/**
 * The flight a Telurite Plume lends to whoever has the book open. It is only ever lent: whoever can fly by some other means, be it the mode of the
 * game, a ring or an armour, is neither charged nor touched, and keeps it when the book closes. And whatever ends it in the air, the ground is
 * reached softly.
 */
@Mod.EventBusSubscriber(modid = Runo.ID)
public final class Wings {
    /** What the clients are told: the plume in the book could lift now, it is lifting, and it is setting somebody down. */
    public static final int LENT = 1, ALOFT = 2, SOFT = 4;
    /** In the player's own file, beside the place where they are: whoever left in the air, or whose server went down, comes back to a soft fall. */
    private static final String IN_THE_AIR = "runo_in_the_air";
    /** How much slower the game breaks blocks for whoever has nothing under their feet. */
    private static final float ADRIFT = 5;
    private static final int SECOND = 20, LOOK = 10, LOW = 15;

    private boolean lent, soft, warned, idle;
    /** The client may have been told something else since. */
    private boolean again;
    /** Whether they were flying when the last tick ended, and when this one began, by whatever means. */
    private boolean flew, flies;
    /** Whether there is something under their feet. It is looked for: within a tick the game lets the player of the server fall by itself, and takes it for landed long before. */
    private boolean ground;
    /** Ticks of flight that are paid for. What is left of a second when somebody lands is still there when they rise again. */
    private int paid;
    private int look;
    private long power;
    private int shown;

    public int shown() {
        return shown;
    }

    /** Somebody who comes back, from outside or from the dead: nothing is lent to them yet. */
    public void begin(ServerPlayer p) {
        lent = flew = false;
        look = 0;
        soft = p.isAlive() && p.getPersistentData().getBoolean(IN_THE_AIR);
    }

    /** What they had in another dimension has to be told again. */
    public void tellAgain() {
        again = true;
    }

    /** Whether no fall may hurt them. */
    public boolean safe() {
        return lent || soft;
    }

    /**
     * Before anything else in the tick what was lent is taken back, without a word to anybody. If at the end of it they may fly all the same, then it is
     * somebody else who lets them.
     */
    public void before(ServerPlayer p) {
        var a = p.getAbilities();
        flies = a.flying;
        ground = !p.level().noCollision(p, p.getBoundingBox().deflate(0.001, 0, 0.001).move(0, -0.06, 0));
        if (!lent) return;
        // The mode is asked, and not only set to no: there are mods that add to what a mode gives.
        boolean build = a.mayBuild, instant = a.instabuild, safe = a.invulnerable;
        p.gameMode.getGameModeForPlayer().updatePlayerAbilities(a);
        a.mayBuild = build;
        a.instabuild = instant;
        a.invulnerable = safe;
        a.flying = flies;
    }

    /** After everybody else in the tick. */
    public void after(ServerPlayer p, BookData d) {
        var a = p.getAbilities();
        boolean others = a.mayfly, plume = d.open && d.holds(ModRegistry.PLUME.get());
        if (others || !plume || !p.isAlive()) end(p, others);
        else if (!lifts(p, d)) {
            if (!idle) Grimoire.say(p, Tone.BAD, lent && !ground ? "plume_out" : "plume_idle");
            idle = true;
            end(p, false);
        } else {
            idle = false;
            boolean falls = !a.flying && !ground && (lent ? flies : flew); // what held them up until now let go of them
            if (!lent || again || falls) {
                a.flying |= falls;
                a.mayfly = true;
                p.onUpdateAbilities();
            }
            a.mayfly = lent = true;
        }
        if (!plume) idle = false;
        again = false;
        flew = a.flying;
        if (soft) {
            p.fallDistance = 0;
            soft = p.isAlive() && !ground && !p.isInWater() && !p.isInLava() && !p.isPassenger() && !p.isFallFlying() && !a.flying;
        }
        boolean aloft = lent && a.flying && !ground;
        keep(p, soft || lent && !ground);
        int now = (lent ? LENT : 0) | (aloft ? ALOFT : 0) | (soft ? SOFT : 0);
        if (now != shown) {
            shown = now;
            d.stamp++;
        }
    }

    /** Breaking by hand up there is as fast as on the ground, with whatever is in the hand, for as long as it is the plume that holds them up. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onSpeed(PlayerEvent.BreakSpeed e) {
        if (e.getEntity() instanceof ServerPlayer p && !(p instanceof FakePlayer) && p.getAbilities().flying && BookStore.of(p).wings.lent) steady(e);
    }

    /** The client reckons the same for itself. What another mod has made up for already is not made up for twice. */
    public static void steady(PlayerEvent.BreakSpeed e) {
        if (!e.getEntity().onGround() && e.getEntity().getAbilities().flying && e.getNewSpeed() < e.getOriginalSpeed() * ADRIFT) e.setNewSpeed(e.getNewSpeed() * ADRIFT);
    }

    private void end(ServerPlayer p, boolean others) {
        if (!lent) return;
        lent = false;
        if (others) return;
        p.getAbilities().mayfly = p.getAbilities().flying = false;
        p.onUpdateAbilities();
        soft = !ground;
    }

    /** Whether there is power to go on. It is paid by the second, and only while they really fly. */
    private boolean lifts(ServerPlayer p, BookData d) {
        int cost = Config.FLIGHT.get();
        if (cost == 0) return true;
        var from = Grimoire.power(p, d);
        if (from == null) return false;
        if (--look <= 0) {
            look = LOOK;
            power = from.stored();
        }
        boolean flying = lent && p.getAbilities().flying && !ground;
        if (power / cost >= LOW * 2) warned = false;
        else if (flying && !warned && power / cost < LOW) {
            warned = true;
            Grimoire.say(p, Tone.BAD, "plume_low");
        }
        if (!flying) return paid > 0 || power >= cost;
        if (paid <= 0) {
            boolean had = from.pay(cost);
            look = had ? 0 : LOOK;
            if (!had) {
                power = 0;
                return false;
            }
            paid = SECOND;
        }
        paid--;
        return true;
    }

    private static void keep(ServerPlayer p, boolean air) {
        var t = p.getPersistentData();
        if (air == t.contains(IN_THE_AIR)) return;
        if (air) t.putBoolean(IN_THE_AIR, true);
        else t.remove(IN_THE_AIR);
    }
}
