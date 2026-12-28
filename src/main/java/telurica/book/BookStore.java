package telurica.book;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** All the grimoires of a world, kept in {@code data/telurica_books.dat}. */
public final class BookStore extends SavedData {
    private final Map<UUID, BookData> books = new HashMap<>();

    public static BookStore of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(t -> load(server.overworld(), t), BookStore::new, "telurica_books");
    }

    public static BookData of(Player player) {
        return of(player.getServer()).get(player.getUUID());
    }

    public BookData get(UUID id) {
        return books.computeIfAbsent(id, k -> new BookData(k, this::setDirty));
    }

    private static BookStore load(ServerLevel level, CompoundTag t) {
        var s = new BookStore();
        for (Tag x : t.getList("books", Tag.TAG_COMPOUND)) {
            var d = BookData.load(level.holderLookup(Registries.BLOCK), (CompoundTag) x, s::setDirty);
            s.books.put(d.owner, d);
        }
        return s;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag t) {
        var l = new ListTag();
        books.values().forEach(b -> l.add(b.save()));
        t.put("books", l);
        return t;
    }
}
