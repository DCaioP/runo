package runo.book;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.common.world.ForgeChunkManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.Runo;
import runo.block.MonolithBlockEntity;
import runo.core.BlockMap;
import runo.core.Job;
import runo.core.Worker;
import runo.net.Net;
import runo.net.ToClient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Every job going on in the world. They survive a restart: {@code data/runo_works.dat}. */
public final class Works extends SavedData {
    private static final double SEEN_FROM = 160;
    private final List<Job> jobs = new ArrayList<>();
    /** Chunks kept loaded for each monolith's job. */
    private final Map<UUID, ChunkPos> held = new HashMap<>();

    public static Works of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(t -> load(server.overworld(), t), Works::new, "runo_works");
    }

    public void start(Job job) {
        jobs.add(job);
        setDirty();
    }

    /** The job a player's book is doing by itself. */
    @Nullable
    public Job byBook(UUID owner) {
        for (var j : jobs) if (j.monolith == null && j.owner.equals(owner)) return j;
        return null;
    }

    @Nullable
    public Job byMonolith(ServerLevel level, BlockPos pos) {
        for (var j : jobs) if (pos.equals(j.monolith) && j.todo.dim == level.dimension()) return j;
        return null;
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
        int most = Config.TICK_TIME.get(), left = jobs.size();
        long end = most == 0 ? Long.MAX_VALUE : System.nanoTime() + most * 1_000_000L;
        for (var job : List.copyOf(jobs)) {
            long now = System.nanoTime(), until = most == 0 ? end : now + Math.max(0, end - now) / left--; // what one does not use is for those that come after it
            var level = server.getLevel(job.todo.dim);
            if (level == null) {
                jobs.remove(job);
                continue;
            }
            if (job.monolith != null && byMonolith(level, job.monolith) != job) continue; // one at a time, in the order they came
            var w = worker(server, level, job);
            if (w == null) {
                job.status = Job.Status.AWAY;
                continue;
            }
            Job.Tick t;
            try {
                t = job.tick(w, until);
            } catch (RuntimeException e) { // a broken block from some mod must not take the world down with it
                Runo.LOG.error("A work of {} was stopped near {}", job.ownerName, job.next(), e);
                stop(server, job, true);
                continue;
            }
            show(level, job, w, t);
            if (job.isDone()) finish(server, job, w);
            else if (job.monolith == null && job.waited > 40) stop(server, job, true);
        }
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

    private void keepLoaded(ServerLevel level, Job job) {
        if (!Config.MONOLITH_LOADS_CHUNKS.get()) return;
        var next = job.next();
        var want = next == null ? null : new ChunkPos(next);
        var have = held.get(job.id);
        if (java.util.Objects.equals(want, have)) return;
        if (have != null) ForgeChunkManager.forceChunk(level, Runo.ID, job.id, have.x, have.z, false, true);
        else ForgeChunkManager.forceChunk(level, Runo.ID, job.monolith, job.monolith.getX() >> 4, job.monolith.getZ() >> 4, true, true);
        if (want != null) {
            ForgeChunkManager.forceChunk(level, Runo.ID, job.id, want.x, want.z, true, true);
            held.put(job.id, want);
        } else held.remove(job.id);
    }

    private void letGo(ServerLevel level, Job job) {
        if (job.monolith == null) return;
        var have = held.remove(job.id);
        if (have != null) ForgeChunkManager.forceChunk(level, Runo.ID, job.id, have.x, have.z, false, true);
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
                Net.near(level, src, SEEN_FROM * 2, new ToClient.Lift(i == 0, i == parts.size() - 1, parts.get(i), src, dst, job.liftTurn(back), back.mirror(), Job.LIFT));
        }
    }

    private void finish(MinecraftServer server, Job job, Worker w) {
        jobs.remove(job);
        letGo(w.level(), job);
        setDirty();
        Grimoire.finished(server, job, w, true);
    }

    /** Ends a job early; what was left to do goes back to the book as a draft. */
    public void stop(MinecraftServer server, Job job, boolean tell) {
        jobs.remove(job);
        setDirty();
        var level = server.getLevel(job.todo.dim);
        if (level == null) return;
        letGo(level, job);
        var w = worker(server, level, job);
        letGo(level, job);
        if (w != null) job.stopAndReturn(w);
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

    /** Jobs run by a player's book stop where they are when that player leaves; they go on at the next login. */
    public static boolean busy(ServerPlayer p) {
        return of(p.server).byBook(p.getUUID()) != null;
    }
}
