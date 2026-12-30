package runo.client;

import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import runo.core.Mold;
import runo.core.Op;
import runo.net.ToClient;

import java.util.ArrayList;
import java.util.List;

/**
 * The ways there are for the trail, and which one it takes. It is the same on every leaf where they stand: what is chosen when the leaf closes is what the trail makes from then on,
 * and one that is ready made takes no place in the book until then.
 */
final class Molds {
    /** Nothing but a path, a mold of the book, one that is ready made and in no book yet, a new one, or one that stands in the world. */
    enum Sort {PLAIN, OWN, EXAMPLE, NEW, WORLD}

    record Card(Sort sort, int at, @Nullable Mold mold, Component name) {}

    static final List<Mold> EXAMPLES = Mold.examples();

    /** A ready made one that is only looked at: it takes no place in the book until it is painted over or used. */
    @Nullable private Mold tried;
    /** Whether another one was chosen since the leaf opened. */
    private boolean chosen;

    static Component called(Mold m) {
        return m.name.startsWith(Mold.READY) ? Component.translatable(m.name) : Component.literal(m.name);
    }

    static Component plain() {
        return Component.translatable("runo.screen.molds.without");
    }

    /** The one that is chosen, or null for a plain path. */
    @Nullable
    Mold mold() {
        int i = ClientBook.molded;
        return tried != null ? tried : i < 0 || i >= ClientBook.molds.size() ? null : ClientBook.molds.get(i);
    }

    /** Whether it is one of the book's by now. */
    boolean kept() {
        return tried == null;
    }

    /** All there are: a plain path first, then those of the book, and then what is ready made besides. */
    List<Card> cards() {
        var l = new ArrayList<Card>();
        l.add(new Card(Sort.PLAIN, -1, null, plain()));
        for (int i = 0; i < ClientBook.molds.size(); i++) l.add(new Card(Sort.OWN, i, ClientBook.molds.get(i), called(ClientBook.molds.get(i))));
        for (var m : EXAMPLES) if (!ClientBook.molds.contains(m)) l.add(new Card(Sort.EXAMPLE, 0, m, called(m)));
        return l;
    }

    boolean is(Card c) {
        return c.sort == Sort.EXAMPLE ? c.mold == tried : tried == null && c.at == ClientBook.molded && (c.sort == Sort.OWN || c.sort == Sort.PLAIN);
    }

    void take(Card c) {
        if (c.sort == Sort.EXAMPLE) tried = c.mold;
        else take(c.at);
        chosen = true;
    }

    /** One of the book's, by its number, or none. */
    void take(int i) {
        tried = null;
        chosen = true;
        ClientBook.mold(i);
    }

    /** The one that was chosen is thrown away, and with it goes the choice. */
    void drop() {
        chosen = true;
        ClientBook.keep(ClientBook.molded, null);
    }

    /** What was only looked at becomes one of the book's. False when there is no place left for it. */
    boolean adopt() {
        if (tried == null) return true;
        if (ClientBook.molds.size() >= Mold.MOST) return false;
        var m = tried;
        tried = null;
        ClientBook.keep(ClientBook.molds.size(), m);
        ClientBook.mold(ClientBook.molds.size() - 1);
        return true;
    }

    /** The leaf closes, or gives way to another one: from here on the trail goes as what was chosen wants it to, and that is told. */
    void done() {
        boolean kept = adopt();
        if (!chosen || !ClientBook.open()) return;
        chosen = false;
        if (!kept) { // it was only looked at, and the book is full: the trail goes on as it was
            tried = null;
            ClientBook.say(Component.translatable("runo.screen.molds.full", Mold.MOST), ToClient.Tone.BAD);
            return;
        }
        var m = mold();
        int way = meant(m);
        Gesture.led = m != null && m.wants() != Op.GROUND && (Gesture.led || way != Gesture.way);
        Gesture.way = way;
        ClientBook.say(m == null ? Component.translatable("runo.said.mold.plain") : Component.translatable("runo.said.mold", called(m)), ToClient.Tone.GOOD);
    }

    /** How the trail would go if it closed now. */
    int way() {
        return chosen ? meant(mold()) : Gesture.way;
    }

    /** How the trail goes with it: a bridge does not follow the ground down to the river. What somebody set themselves stays. */
    private static int meant(@Nullable Mold m) {
        boolean stepped = Gesture.way == Op.STEPPED_GROUND || Gesture.way == Op.STEPPED_BRIDGE;
        int was = !Gesture.led ? Gesture.way : stepped ? Op.STEPPED_GROUND : Op.GROUND;
        if (m == null || m.wants() == Op.GROUND || Op.span(was) != Op.GROUND) return was;
        return stepped && m.wants() == Op.BRIDGE ? Op.STEPPED_BRIDGE : m.wants();
    }
}
