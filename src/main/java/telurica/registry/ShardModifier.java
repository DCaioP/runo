package telurica.registry;

import com.google.common.base.Suppliers;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import org.jetbrains.annotations.NotNull;
import telurica.Config;

import java.util.function.Supplier;

/** One full amethyst cluster in eight hides a telurite shard, by hand or by machine. */
public final class ShardModifier extends LootModifier {
    public static final Supplier<Codec<ShardModifier>> CODEC = Suppliers.memoize(() -> RecordCodecBuilder.create(i -> codecStart(i).apply(i, ShardModifier::new)));

    public ShardModifier(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected @NotNull ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        boolean broken = loot.stream().anyMatch(s -> s.is(Items.AMETHYST_SHARD)); // silk touch takes the cluster whole
        if (broken && context.getRandom().nextDouble() < Config.SHARD_CHANCE.get()) loot.add(new ItemStack(ModRegistry.SHARD.get()));
        return loot;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC.get();
    }
}
