package runo.book;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.common.world.ForgeChunkManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.Runo;
import runo.block.MonolithBlockEntity;
import runo.core.BlockMap;
import runo.core.Job;
import runo.core.Layers;
import runo.core.Worker;
import runo.net.Net;
import runo.net.ToClient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Every job going on in the world. They survive a restart: {@code data/runo_works.dat}. */
public final class Works extends SavedData {
    private static final double SEEN_FROM = 160;
    private final List<Job> jobs = new ArrayList<>();
    /** Chunks kept loaded for each monolith's job. */
    private final Map<UUID, Land> held = new HashMap<>();
    /** How many of them are asked for in one tick: each is read from disk then and there. */
    private static final int CHUNKS = 4;

    /** What one job has loaded, what it still has to ask for, and whether it stands still, and then one is enough. */
    private record Land(LongOpenHashSet have, LongArrayList want, boolean still) {}

    /** What each book is at. */
    private final Map<UUID, Job> now = new HashMap<>();
    /** How often what stands still is looked at again, and after how long without a step it stands still. */
    private static final int LOOK = 10, PATIENCE = 40;

    public static Works of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(t -> load(server.overworld(), t), Works::new, "runo_works");
    }

    public void start(Job job) {
        jobs.add(job);
        setDirty();
    }

    /** The same, before everything else that book has to do. */
    public void startFirst(Job job) {
        int at = 0;
        while (at < jobs.size() && (jobs.get(at).monolith != null || !jobs.get(at).owner.equals(job.owner))) at++;
        jobs.add(at, job);
        setDirty();
    }

    /** All that a player's book has to do by itself, in the order in which it will. */
    public List<Job> queue(UUID owner) {
        var mine = new ArrayList<Job>();
        for (var j : jobs) if (j.monolith == null && j.owner.equals(owner)) mine.add(j);
        return mine;
    }

    /** The same, and what Monoliths do for that player. */
    public List<Job> of(UUID owner) {
        return jobs.stream().filter(j -> j.owner.equals(owner)).toList();
    }

    /** The one of them that it is at, or else the one that is next. */
    @Nullable
    public Job byBook(UUID owner) {
        var at = now.get(owner);
        if (at != null && jobs.contains(at)) return at;
        Job first = null;
        for (var j : jobs) if (j.monolith == null && j.owner.equals(owner)) {
            if (!j.aside && !j.kept) return j;
            if (first == null) first = j;
        }
        return first;
    }

    @Nullable
    public Job find(UUID owner, UUID id) {
        for (var j : jobs) if (j.monolith == null && j.owner.equals(owner) && j.id.equals(id)) return j;
        return null;
    }

    /** What the works of a book will leave there, those before {@code until} or all of them. */
    public Layers layers(UUID owner, ResourceKey<Level> dim, @Nullable Job until) {
        List<BlockMap> maps = null;
        for (var j : jobs) {
            if (j == until) break;
            if (j.monolith != null || !j.owner.equals(owner) || j.todo.dim != dim) continue;
            if (maps == null) maps = new ArrayList<>();
            maps.addAll(j.leaves());
        }
        return maps == null ? Layers.NONE : new Layers(maps);
    }

    /** The one beside it in the queue, if the two may change places: not when the later one was drawn over the other. */
    @Nullable
    public Job beside(Job job, boolean up) {
        var mine = queue(job.owner);
        int i = mine.indexOf(job), k = up ? i - 1 : i + 1;
        if (i < 0 || k < 0 || k >= mine.size()) return null;
        var other = mine.get(k);
        return (up ? job.over(other) : other.over(job)) ? null : other;
    }

    /** One place up or down. */
    public boolean move(Job job, boolean up) {
        var other = beside(job, up);
        if (other == null) return false;
        java.util.Collections.swap(jobs, jobs.indexOf(job), jobs.indexOf(other));
        setDirty();
        return true;
    }

    @Nullable
    public Job byMonolith(ServerLevel level, BlockPos pos) {
        for (var j : jobs) if (pos.equals(j.monolith) && j.todo.dim == level.dimension()) return j;
        return null;
    }

    /** All that a monolith has to do, in order. */
    public List<Job> atStone(ServerLevel level, BlockPos pos) {
        var all = new ArrayList<Job>();
        for (var j : jobs) if (pos.equals(j.monolith) && j.todo.dim == level.dimension()) all.add(j);
        return all;
    }

    /** How many drafts a monolith has, with the one it is working on. */
    public int waiting(ServerLevel level, BlockPos pos) {
        int n = 0;
        for (var j : jobs) if (pos.equals(j.monolith) && j.todo.dim == level.dimension()) n++;
        return n;
    }

    /** Whether a work under way is drying that place. */
    public boolean keepsDry(ServerLevel level, BlockPos pos) {
        for (var j : jobs) if (j.todo.dim == level.dimension() && j.keepsDry(pos)) return true;
        return false;
    }

    public void tick(MinecraftServer server) {
        if (jobs.isEmpty()) return;
        setDirty();
        int most = Config.TICK_TIME.get(), left = (int) jobs.stream().map(j -> j.monolith == null ? j.owner : GlobalPos.of(j.todo.dim, j.monolith)).distinct().count(); // those that wait in a queue take none of it
        long end = most == 0 ? Long.MAX_VALUE : System.nanoTime() + most * 1_000_000L;
        var books = new HashSet<UUID>();
        for (var job : List.copyOf(jobs)) {
            var level = server.getLevel(job.todo.dim);
            if (level == null) {
                jobs.remove(job);
                continue;
            }
            if (job.monolith == null) {
                if (books.add(job.owner)) turn(server, job.owner, share(end, left--));
                continue;
            }
            if (byMonolith(level, job.monolith) != job) continue; // one at a time, in the order they came
            var w = worker(server, level, job);
            if (w == null) {
                job.status = Job.Status.AWAY;
                continue;
            }
            step(server, level, job, w, share(end, left--));
        }
    }

    /** Until when one may work, of so many that still have to: what one does not use is for those that come after it. */
    private static long share(long end, int left) {
        long at = System.nanoTime();
        return end == Long.MAX_VALUE ? end : at + Math.max(0, end - at) / Math.max(1, left);
    }

    private void step(MinecraftServer server, ServerLevel level, Job job, Worker w, long until) {
        Job.Tick t;
        try {
            t = job.tick(w, until);
        } catch (RuntimeException e) { // a broken block from some mod must not take the world down with it
            Runo.LOG.error("A work of {} was stopped near {}", job.ownerName, job.next(), e);
            stop(server, job, true);
            return;
        }
        show(level, job, w, t);
        if (job.isDone()) finish(server, job, w);
    }

    /**
     * A book does one work at a time: the first of its queue that can go on. One that stands still is put aside, and keeps back only what was drawn over it.
     * It is looked at again now and then, and takes its turn once what it stood still for is there.
     */
    private void turn(MinecraftServer server, UUID owner, long until) {
        var p = server.getPlayerList().getPlayer(owner);
        var mine = queue(owner);
        Worker plain = null, back = null;
        if (p != null && p.isAlive()) {
            plain = Grimoire.worker(p, false);
            if (mine.stream().anyMatch(j -> j.undo)) back = Grimoire.worker(p, true);
        }
        Job next = null;
        var still = new ArrayList<Job>();
        for (var j : mine) {
            j.kept = false;
            boolean here = plain != null && p.level().dimension() == j.todo.dim;
            if (!here && !j.aside) j.status = Job.Status.AWAY;
            else if (here && j.aside && server.getTickCount() % (LOOK << Math.min(j.vain, 7)) == 0 && Grimoire.able(p, j, j.undo ? back : plain)) Grimoire.goesOn(p, j);
            if (!here || j.aside) still.add(j);
            else if (still.stream().anyMatch(j::over)) {
                j.kept = true;
                still.add(j);
            } else {
                if (j.status == Job.Status.AWAY) j.status = Job.Status.WORKING;
                if (next == null) next = j;
            }
        }
        var was = now.get(owner);
        if (was != null && !mine.contains(was)) was = null;
        // A building that is up in the air comes down before anything else is begun.
        if (was != null && was != next && was.lifted() && plain != null && p.level().dimension() == was.todo.dim) next = was;
        else if (next != null && next != mine.get(0)) { // the first is the one that is being done, for whoever looks at the list
            jobs.remove(next);
            jobs.add(jobs.indexOf(mine.get(0)), next);
        }
        if (was != next) {
            if (was != null && plain != null && p.level().dimension() == was.todo.dim) was.stopAndReturn(was.undo ? back : plain);
            if (next == null) now.remove(owner);
            else now.put(owner, next);
            Grimoire.turned(server, owner);
        }
        if (next == null) return;
        var w = next.undo ? back : plain;
        step(server, w.level(), next, w, until);
        if (next.waited <= PATIENCE || !jobs.contains(next)) return;
        next.putAside(w);
        now.remove(owner);
        var held = next;
        Grimoire.putAside(p, held, mine.stream().anyMatch(j -> j != held && !still.contains(j) && !j.over(held)));
    }

    @Nullable
    private Worker worker(MinecraftServer server, ServerLevel level, Job job) {
        if (job.monolith != null) {
            keepLoaded(level, job);
            return level.isLoaded(job.monolith) && level.getBlockEntity(job.monolith) instanceof MonolithBlockEntity m ? m.worker(level, job) : null;
        }
        var p = server.getPlayerList().getPlayer(job.owner);
        return p != null && p.isAlive() && p.level() == level ? Grimoire.worker(p, job.undo) : null;
    }

    /** All the land of a work, for as long as it goes on: it is done on the slant, from border to border, and would stop at each. One that waits for something keeps only the place where it stands. */
    private void keepLoaded(ServerLevel level, Job job) {
        if (!Config.MONOLITH_LOADS_CHUNKS.get()) return;
        boolean still = job.waited > PATIENCE && job.status != Job.Status.AWAY;
        var land = held.get(job.id);
        if (land == null) ForgeChunkManager.forceChunk(level, Runo.ID, job.monolith, job.monolith.getX() >> 4, job.monolith.getZ() >> 4, true, true);
        if (land == null || land.still != still) {
            var want = job.land();
            if (still && want.size() > 1) want.removeElements(1, want.size());
            var have = land == null ? new LongOpenHashSet() : land.have;
            for (long c : have.toLongArray()) if (still && !want.contains(c)) {
                have.remove(c);
                force(level, job, c, false);
            }
            want.removeIf(have::contains);
            held.put(job.id, land = new Land(have, want, still));
        }
        int n = Math.min(CHUNKS, land.want.size());
        for (int i = 0; i < n; i++) if (land.have.add(land.want.getLong(i))) force(level, job, land.want.getLong(i), true);
        land.want.removeElements(0, n);
    }

    private static void force(ServerLevel level, Job job, long chunk, boolean on) {
        ForgeChunkManager.forceChunk(level, Runo.ID, job.id, ChunkPos.getX(chunk), ChunkPos.getZ(chunk), on, true);
    }

    private void letGo(ServerLevel level, Job job) {
        if (job.monolith == null) return;
        var land = held.remove(job.id);
        if (land != null) for (long c : land.have) force(level, job, c, false);
        ForgeChunkManager.forceChunk(level, Runo.ID, job.monolith, job.monolith.getX() >> 4, job.monolith.getZ() >> 4, false, true);
    }

    private static void show(ServerLevel level, Job job, Worker w, Job.Tick t) {
        int entity = job.monolith == null ? w.actor().getId() : -1;
        if (!t.cutAt.isEmpty() || !t.fillAt.isEmpty()) {
            long any = t.cutAt.isEmpty() ? t.fillAt.get(0) : t.cutAt.get(0);
            Net.near(level, BlockPos.of(any), SEEN_FROM, new ToClient.Work(entity, w.home(), t.cutState, t.cutAt.stream().mapToLong(Long::longValue).toArray(),
                    t.fillState, t.fillAt.stream().mapToLong(Long::longValue).toArray(), t.soon.toLongArray()));
        }
        if (t.lifted) {
            var blocks = job.heldBlocks();
            if (blocks.isEmpty()) return;
            var src = BlockPos.of(job.anyHeldSource());
            var dst = BlockPos.of(job.anyHeldDestination());
            var back = job.journal.movedBack.moves.get(src.asLong());
            var parts = blocks.split(BlockMap.PART);
            for (int i = 0; i < parts.size(); i++)
                Net.near(level, src, SEEN_FROM * 2, new ToClient.Lift(i == 0, i == parts.size() - 1, parts.get(i), src, dst, job.liftTurn(back), back.mirror(), job.lift()));
        }
    }

    private void finish(MinecraftServer server, Job job, Worker w) {
        jobs.remove(job);
        letGo(w.level(), job);
        setDirty();
        now.remove(job.owner, job);
        Grimoire.finished(server, job, w, job.monolith != null ? !atStone(w.level(), job.monolith).isEmpty() : queue(job.owner).stream().anyMatch(j -> !j.aside && !j.kept && j.todo.dim == job.todo.dim));
    }

    /** Takes one out of the queue that has nothing left to do and did nothing yet. */
    void drop(Job job) {
        jobs.remove(job);
        now.remove(job.owner, job);
        setDirty();
    }

    /** Ends a job early; what was left to do goes back to the book as a draft. */
    public void stop(MinecraftServer server, Job job, boolean tell) {
        stop(server, job, tell, false);
    }

    /** The same of all that a book has to do. What is close together comes back as one drawing. */
    public void stopAll(MinecraftServer server, UUID owner) {
        for (var mine = queue(owner); !mine.isEmpty(); mine = queue(owner)) stop(server, mine.get(0), true, true);
    }

    private void stop(MinecraftServer server, Job job, boolean tell, boolean all) {
        var after = job.monolith == null ? queue(job.owner) : List.<Job>of();
        if (!jobs.remove(job)) return;
        now.remove(job.owner, job);
        setDirty();
        var level = server.getLevel(job.todo.dim);
        if (level == null) return;
        letGo(level, job);
        var p = server.getPlayerList().getPlayer(job.owner);
        var w = job.monolith != null ? worker(server, level, job) : p == null ? null : Grimoire.worker(p, level, job.undo); // also from another world: what was paid for is not lost
        letGo(level, job);
        if (w != null) job.stopAndReturn(w);
        // What was drawn over it makes no sense without it: they come back together, as one drawing.
        var gone = new ArrayList<Job>(List.of(job));
        var alone = new ArrayList<Job>();
        for (var j : after.subList(Math.min(after.size(), after.indexOf(job) + 1), after.size())) {
            boolean over = gone.stream().anyMatch(j::over);
            if (!over && !(all && job.todo.dim == j.todo.dim && job.todo.distance(j.todo.center()) < Config.DRAFT_DISTANCE.get())) continue;
            boolean fits = !job.undo && !j.undo && job.todo.takes(j.todo);
            if (!fits && !over) continue;
            jobs.remove(j);
            now.remove(j.owner, j);
            gone.add(j);
            if (w != null) j.stopAndReturn(w);
            if (!fits) {
                alone.add(j);
                continue;
            }
            job.join(j);
            Grimoire.joined(server, j);
        }
        for (var j : alone) Grimoire.stopped(server, j, w, false);
        Grimoire.stopped(server, job, w, tell);
    }

    private static Works load(ServerLevel level, CompoundTag t) {
        var s = new Works();
        for (Tag x : t.getList("jobs", Tag.TAG_COMPOUND)) {
            var j = Job.load(level.holderLookup(Registries.BLOCK), (CompoundTag) x);
            if (j != null) s.jobs.add(j);
        }
        return s;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag t) {
        var l = new ListTag();
        jobs.forEach(j -> l.add(j.save()));
        t.put("jobs", l);
        return t;
    }

    /** Whether a player's book is at work, and not only waiting. Its works stop where they are when that player leaves, and go on at the next login. */
    public static boolean busy(ServerPlayer p) {
        for (var j : of(p.server).jobs) if (j.monolith == null && j.owner.equals(p.getUUID()) && !j.aside && !j.kept && j.status != Job.Status.AWAY) return true;
        return false;
    }
}
