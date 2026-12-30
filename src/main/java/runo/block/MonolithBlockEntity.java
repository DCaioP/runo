package runo.block;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.book.BookData;
import runo.book.BookStore;
import runo.book.Grimoire;
import runo.book.Page;
import runo.book.Works;
import runo.compat.Networks;
import runo.core.BlockMap;
import runo.core.Job;
import runo.core.Power;
import runo.core.Rack;
import runo.core.Stock;
import runo.core.Tempo;
import runo.core.Worker;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class MonolithBlockEntity extends BlockEntity implements MenuProvider {
    /** After the places for tools and hourglasses, the one of the heart. */
    public static final int HEART = Rack.SLOTS, SLOTS = HEART + 1;
    /** Where the heart and the hourglasses were in a stone that had three places for tools. */
    private static final int OLD_HEART = 3, OLD_GLASS = 4;
    /** Most dots of the little model floating over it. */
    private static final int DOTS = 700;
    public static final int SPAN = 24;

    /** The places of a stone, here and on the screen. */
    public static class Places extends Rack.Places {
        public Places() {
            super(SLOTS);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack s) {
            return slot == HEART ? s.is(ModRegistry.HEART.get()) : super.isItemValid(slot, s);
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot == HEART ? 1 : super.getSlotLimit(slot);
        }
    }

    public final ItemStackHandler items = new Places() {
        @Override
        protected void onContentsChanged(int slot) {
            changed();
        }
    };
    private int energy;
    @Nullable private GlobalPos link;

    // ---- what the client draws
    public boolean working, heart;
    public int glasses;
    public float progress, charge;
    /** Packed as x, y, z in 0..{@link #SPAN} and a bit saying if the block goes away. */
    public int[] dots = {};
    public int status;
    private int lastSent = -1;
    /** The work the model is of. */
    @Nullable private UUID drawn;

    private final IEnergyStorage battery = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int max, boolean simulate) {
            int in = Math.max(0, Math.min(max, getMaxEnergyStored() - energy));
            if (!simulate && in > 0) {
                energy += in;
                setChanged();
            }
            return in;
        }

        @Override
        public int extractEnergy(int max, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return energy;
        }

        @Override
        public int getMaxEnergyStored() {
            return Config.MONOLITH_CAPACITY.get();
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    };
    private final LazyOptional<IEnergyStorage> power = LazyOptional.of(() -> battery);

    public MonolithBlockEntity(BlockPos pos, BlockState s) {
        super(ModRegistry.MONOLITH_ENTITY.get(), pos, s);
    }

    public int energy() {
        return energy;
    }

    public void setEnergy(int e) {
        energy = Math.max(0, Math.min(e, battery.getMaxEnergyStored()));
        setChanged();
    }

    public boolean hasHeart() {
        return !items.getStackInSlot(HEART).isEmpty();
    }

    private Rack rack() {
        return new Rack(items, -1);
    }

    public Tempo tempo() {
        return hasHeart() ? Tempo.of(Config.HEART_CUTTING.get(), Config.HEART_PLACING.get(), rack().glasses()) : Tempo.of(Config.MONOLITH_CUTTING.get(), Config.MONOLITH_PLACING.get(), rack().glasses());
    }

    public int range() {
        return hasHeart() ? Config.HEART_RANGE.get() : Config.MONOLITH_RANGE.get();
    }

    public int side() {
        return hasHeart() ? Config.HEART_SIDE.get() : Config.MONOLITH_SIDE.get();
    }

    private void changed() {
        setChanged();
        lastSent = -1;
    }

    @Nullable
    public GlobalPos link() {
        return link;
    }

    public void tie(@Nullable GlobalPos to) {
        link = to;
        changed();
    }

    /** With no link of its own, or one that is gone, it takes over the owner's, and keeps working after they leave. */
    public void adopt(ServerPlayer p, BookData d) {
        if (d.link != null && d.has(Page.LINK) && (link == null || Networks.stock(p, worldPosition, p.level(), link) == null)) link = d.link;
        changed();
    }

    /** What it takes from and gives to: whatever touches the stone, at any of its three blocks, and what it is tied to. */
    private List<Stock> stocks(ServerPlayer actor, ServerLevel level) {
        var all = new ArrayList<Stock>();
        for (int up = 0; up < 3; up++) for (var d : Direction.values()) {
            var at = worldPosition.above(up).relative(d);
            var be = level.getBlockEntity(at);
            if (be == null || be instanceof MonolithBlockEntity || at.getX() == worldPosition.getX() && at.getZ() == worldPosition.getZ() && at.getY() >= worldPosition.getY()) continue;
            if (Networks.isNetwork(level, at)) add(all, Networks.beside(actor, level, at));
            else if (link == null || !link.pos().equals(at) || link.dimension() != level.dimension()) be.getCapability(ForgeCapabilities.ITEM_HANDLER, d.getOpposite()).ifPresent(h -> all.add(new Stock.OfHandler(h)));
        }
        if (link != null) add(all, Networks.stock(actor, worldPosition, level, link));
        return all;
    }

    /** A network counts once, however many of its blocks are in touch. */
    private static void add(List<Stock> all, @Nullable Stock s) {
        if (s != null && all.stream().noneMatch(x -> Networks.same(x, s))) all.add(s);
    }

    /** For its screen: 0 nothing, 1 a chest it is tied to, 2 a network, 3 a tie that reaches nothing from here, 4 a network that touches it. */
    public int supply(ServerPlayer p) {
        if (!(level instanceof ServerLevel here)) return 0;
        for (int up = 0; up < 3; up++) for (var d : Direction.values()) if (Networks.beside(p, here, worldPosition.above(up).relative(d)) != null) return 4;
        return Networks.reach(p, worldPosition, here, link).ordinal();
    }

    /** Drafts it holds after the one it is working on. */
    public int waiting() {
        return level instanceof ServerLevel here ? Math.max(0, Works.of(here.getServer()).waiting(here, worldPosition) - 1) : 0;
    }

    // ---- working

    public Worker worker(ServerLevel level, Job job) {
        var online = level.getServer().getPlayerList().getPlayer(job.owner);
        ServerPlayer actor = online != null && online.level() == level ? online : FakePlayerFactory.get(level, new GameProfile(job.owner, job.ownerName));
        if (actor != online) actor.setPos(worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5);
        var stocks = stocks(actor, level);
        var rack = rack();
        if (!rack.hasTools()) rack = BookStore.of(level.getServer()).get(job.owner).rack();
        boolean free = actor == online && Grimoire.free(online); // while its owner is there in creative; for anybody else, and once they are gone, it charges
        return new Worker(level, actor, new Stock.Of(stocks), free ? Power.FREE : new MonolithPower(stocks), rack, worldPosition.above(2), tempo(), free);
    }

    private final class MonolithPower implements Power {
        private final List<Stock> stocks;

        MonolithPower(List<Stock> stocks) {
            this.stocks = stocks;
        }

        @Override
        public long stored() {
            long all = energy;
            for (var s : stocks) all += Networks.energy(s);
            return all;
        }

        @Override
        public boolean pay(int amount) {
            int own = Math.min(amount, energy), rest = amount - own;
            if (rest > 0 && stocks.stream().noneMatch(s -> Networks.drain(s, rest))) return false;
            energy -= own;
            setChanged();
            return true;
        }
    }

    void serverTick() {
        if (level == null || level.getGameTime() % 10 != 0) return;
        var job = Works.of(level.getServer()).byMonolith((ServerLevel) level, worldPosition);
        boolean was = working;
        working = job != null;
        heart = hasHeart();
        glasses = rack().glasses();
        status = job == null ? 0 : job.status.ordinal();
        progress = job == null ? 0 : 1 - (float) job.remaining() / job.total;
        charge = (float) energy / battery.getMaxEnergyStored();
        if (working && (!was || dots.length == 0 || !job.id.equals(drawn))) {
            dots = model(job);
            drawn = job.id;
        }
        if (!working) dots = new int[0];
        int now = (working ? 1 : 0) | (heart ? 2 : 0) | status << 2 | (int) (progress * 200) << 6 | (int) (charge * 60) << 16 | glasses << 24;
        if (now != lastSent) {
            lastSent = now;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    /** The draft in miniature: evenly picked blocks, scaled to fit over the stone, bottom to top. */
    private static int[] model(Job job) {
        var b = job.todo.map.bounds();
        if (b == null) return new int[0];
        float scale = SPAN / (float) Math.max(b.getXSpan(), Math.max(b.getYSpan(), b.getZSpan()));
        var seen = new java.util.TreeMap<Integer, Integer>();
        for (var e : job.todo.map.cells.long2ObjectEntrySet()) {
            if (e.getValue() == BlockMap.HOLLOW) continue;
            var p = BlockPos.of(e.getLongKey());
            int x = Math.min(SPAN - 1, (int) ((p.getX() - b.minX() + (Math.max(b.getZSpan(), b.getXSpan()) - b.getXSpan()) / 2f) * scale));
            int y = Math.min(SPAN - 1, (int) ((p.getY() - b.minY()) * scale)), z = Math.min(SPAN - 1, (int) ((p.getZ() - b.minZ() + (Math.max(b.getZSpan(), b.getXSpan()) - b.getZSpan()) / 2f) * scale));
            seen.put(y << 12 | x << 6 | z, y << 13 | x << 7 | z << 1 | (e.getValue().isAir() ? 1 : 0));
        }
        var all = seen.values().stream().mapToInt(Integer::intValue).toArray();
        if (all.length <= DOTS) return all;
        var out = new int[DOTS];
        for (int i = 0; i < DOTS; i++) out[i] = all[(int) ((long) i * all.length / DOTS)];
        return out;
    }

    public void dropAll() {
        if (level == null) return;
        for (int i = 0; i < SLOTS; i++) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), items.getStackInSlot(i));
        if (level instanceof ServerLevel s) {
            var works = Works.of(s.getServer());
            for (var job = works.byMonolith(s, worldPosition); job != null; job = works.byMonolith(s, worldPosition)) works.stop(s.getServer(), job, true);
        }
    }

    // ---- the usual

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.runo.monolith");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player p) {
        return new MonolithMenu(id, inv, this);
    }

    @Override
    public <T> @NotNull LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        return cap == ForgeCapabilities.ENERGY ? power.cast() : super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        power.invalidate();
    }

    @Override
    protected void saveAdditional(CompoundTag t) {
        t.put("items", items.serializeNBT());
        t.putInt("energy", energy);
        if (link != null) GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, link).result().ifPresent(x -> t.put("link", x));
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        if (t.contains("items")) {
            var in = t.getCompound("items").copy();
            boolean old = in.getInt("Size") < SLOTS; // a stone from when it had less room for things
            in.putInt("Size", SLOTS);
            items.deserializeNBT(in);
            if (old) {
                var heart = items.getStackInSlot(OLD_HEART);
                var glass = items.getStackInSlot(OLD_GLASS);
                items.setStackInSlot(OLD_HEART, ItemStack.EMPTY);
                items.setStackInSlot(OLD_GLASS, ItemStack.EMPTY);
                items.setStackInSlot(HEART, heart);
                Rack.settle(items, glass.copy());
            }
        }
        if (t.contains("energy")) energy = t.getInt("energy");
        if (t.contains("link")) link = GlobalPos.CODEC.parse(NbtOps.INSTANCE, t.get("link")).result().orElse(null);
        if (t.contains("working")) {
            working = t.getBoolean("working");
            heart = t.getBoolean("heart");
            glasses = t.getInt("glasses");
            progress = t.getFloat("progress");
            charge = t.getFloat("charge");
            status = t.getInt("status");
            dots = t.getIntArray("dots");
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        var t = new CompoundTag();
        t.putBoolean("working", working);
        t.putBoolean("heart", heart);
        t.putInt("glasses", glasses);
        t.putFloat("progress", progress);
        t.putFloat("charge", charge);
        t.putInt("status", status);
        t.putIntArray("dots", dots);
        return t;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(2, 0, 2).expandTowards(0, 5, 0);
    }
}
