package telurica.block;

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
import telurica.Config;
import telurica.book.BookData;
import telurica.book.BookStore;
import telurica.book.Page;
import telurica.book.Works;
import telurica.compat.Networks;
import telurica.core.Job;
import telurica.core.Power;
import telurica.core.Rack;
import telurica.core.Stock;
import telurica.core.Worker;
import telurica.registry.ModRegistry;

import java.util.ArrayList;

public final class MonolithBlockEntity extends BlockEntity implements MenuProvider {
    public static final int HEART = Rack.SLOTS, SLOTS = Rack.SLOTS + 1;
    /** Most dots of the little model floating over it. */
    private static final int DOTS = 700;
    public static final int SPAN = 24;

    public final ItemStackHandler items = new ItemStackHandler(SLOTS) {
        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack s) {
            return slot == HEART ? s.is(ModRegistry.HEART.get()) : Rack.isTool(s);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            changed();
        }
    };
    private int energy;
    @Nullable private GlobalPos link;

    // ---- what the client draws
    public boolean working, heart;
    public float progress, charge;
    /** Packed as x, y, z in 0..{@link #SPAN} and a bit saying if the block goes away. */
    public int[] dots = {};
    public int status;
    private int lastSent = -1;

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

    public int side() {
        return hasHeart() ? Config.HEART_SIDE.get() : Config.MONOLITH_SIDE.get();
    }

    private void changed() {
        setChanged();
        lastSent = -1;
    }

    /** Takes over the owner's link, so it keeps working after they leave. */
    public void adopt(ServerPlayer p, BookData d) {
        if (d.link != null && d.has(Page.LINK)) link = d.link;
        changed();
    }

    // ---- working

    public Worker worker(ServerLevel level, Job job) {
        var online = level.getServer().getPlayerList().getPlayer(job.owner);
        ServerPlayer actor = online != null && online.level() == level ? online : FakePlayerFactory.get(level, new GameProfile(job.owner, job.ownerName));
        if (actor != online) actor.setPos(worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5);
        var stocks = new ArrayList<Stock>();
        for (var d : Direction.values()) {
            var be = level.getBlockEntity(worldPosition.relative(d));
            if (be != null && !(be instanceof MonolithBlockEntity)) be.getCapability(ForgeCapabilities.ITEM_HANDLER, d.getOpposite()).ifPresent(h -> stocks.add(new Stock.OfHandler(h)));
        }
        if (link != null) {
            var net = Networks.stock(actor, worldPosition, level, link);
            if (net != null) stocks.add(net);
        }
        boolean own = false;
        for (int i = 0; i < Rack.SLOTS; i++) own |= !items.getStackInSlot(i).isEmpty();
        var book = BookStore.of(level.getServer()).get(job.owner);
        var rack = own ? new Rack(new net.minecraftforge.items.wrapper.RangedWrapper(items, 0, Rack.SLOTS), -1) : book.rack();
        return new Worker(level, actor, new Stock.Of(stocks), new MonolithPower(actor), rack, worldPosition.above(2), hasHeart() ? Config.HEART_SPEED.get() : Config.MONOLITH_SPEED.get());
    }

    private final class MonolithPower implements Power {
        private final ServerPlayer actor;

        MonolithPower(ServerPlayer actor) {
            this.actor = actor;
        }

        @Override
        public long stored() {
            return energy + (link == null ? 0 : Networks.energy(actor, worldPosition, level, link));
        }

        @Override
        public boolean pay(int amount) {
            int own = Math.min(amount, energy), rest = amount - own;
            if (rest > 0 && (link == null || !Networks.drain(actor, worldPosition, level, link, rest))) return false;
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
        status = job == null ? 0 : job.status.ordinal();
        progress = job == null ? 0 : 1 - (float) job.remaining() / job.total;
        charge = (float) energy / battery.getMaxEnergyStored();
        if (working && !was || working && dots.length == 0) dots = model(job);
        if (!working) dots = new int[0];
        int now = (working ? 1 : 0) | (heart ? 2 : 0) | status << 2 | (int) (progress * 200) << 6 | (int) (charge * 60) << 16;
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
            var job = Works.of(s.getServer()).byMonolith(s, worldPosition);
            if (job != null) Works.of(s.getServer()).stop(s.getServer(), job, true);
        }
    }

    // ---- the usual

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.telurica.monolith");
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
        if (t.contains("items")) items.deserializeNBT(t.getCompound("items"));
        if (t.contains("energy")) energy = t.getInt("energy");
        if (t.contains("link")) link = GlobalPos.CODEC.parse(NbtOps.INSTANCE, t.get("link")).result().orElse(null);
        if (t.contains("working")) {
            working = t.getBoolean("working");
            heart = t.getBoolean("heart");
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
