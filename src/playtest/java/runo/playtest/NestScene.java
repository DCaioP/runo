package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fml.ModList;
import runo.Config;
import runo.registry.ModRegistry;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** Where telurite comes from: a geode with a golden heart, amethyst that shows what it hides, Fortune, accelerators, and the world itself. */
final class NestScene {
    private NestScene() {}

    private static void set(BlockPos p, BlockState s) {
        level().setBlock(p, s, 2 | 16);
    }

    private static BlockState grown(Block b, Direction d) {
        return b.defaultBlockState().setValue(AmethystClusterBlock.FACING, d);
    }

    static void run() {
        fresh();
        tap(code("key.runo.book")); // closed, so that the hand holds the pickaxe
        var row = new BlockPos(-12, Land.height(-12, -20) + 3, -20);
        boolean machines = ModList.get().isLoaded("ae2");
        long since = System.nanoTime();
        if (machines) accelerate(row.offset(0, 5, 0)); // it grows while the rest goes on
        // A geode cut open, as somebody who digs would find it.
        var c = new BlockPos(0, Land.height(0, -20) + 9, 6);
        var clusters = new Block[]{Blocks.SMALL_AMETHYST_BUD, Blocks.MEDIUM_AMETHYST_BUD, Blocks.LARGE_AMETHYST_BUD, Blocks.AMETHYST_CLUSTER};
        server(() -> {
            var r = new java.util.Random(11);
            for (var p : BlockPos.betweenClosed(c.offset(-8, -8, -1), c.offset(8, 8, 8))) {
                double far = Math.sqrt(p.distSqr(c));
                set(p, (far > 8.2 || far < 5 ? Blocks.AIR : far > 7 ? Blocks.SMOOTH_BASALT : far > 6 ? Blocks.CALCITE : r.nextInt(7) == 0 ? Blocks.BUDDING_AMETHYST : Blocks.AMETHYST_BLOCK).defaultBlockState());
            }
            var gold = new BlockPos[]{c.offset(0, -1, 5), c.offset(-3, -2, 4), c.offset(3, 1, 4)};
            for (var g : gold) set(g, ModRegistry.NEST.get().defaultBlockState());
            for (var p : BlockPos.betweenClosed(c.offset(-5, -5, 0), c.offset(5, 5, 5))) {
                if (!level().getBlockState(p).isAir() || Math.sqrt(p.distSqr(c)) > 5) continue;
                for (var d : Direction.values()) {
                    var on = level().getBlockState(p.relative(d.getOpposite()));
                    if (on.is(ModRegistry.NEST.get()) && d != Direction.NORTH && r.nextInt(3) > 0) set(p, grown(ModRegistry.BUDS[1 + r.nextInt(3)].get(), d));
                    else if (on.is(Blocks.BUDDING_AMETHYST) || on.is(Blocks.AMETHYST_BLOCK) && r.nextInt(6) == 0) set(p, grown(clusters[r.nextInt(6) == 0 ? r.nextInt(3) : 3], d));
                    else continue;
                    break;
                }
            }
        });
        server(() -> {
            me().setGameMode(GameType.CREATIVE);
            me().getAbilities().flying = true;
            me().onUpdateAbilities();
            me().teleportTo(level(), c.getX() + 0.5, c.getY() - 1.6, c.getZ() - 3.5, 0, 0);
        });
        rest(10);
        look(c.getX() + 0.5, c.getY() - 0.5, c.getZ() + 5);
        rest(20);
        film("nest-0-geode", 4, 24);
        server(() -> level().setDayTime(18000));
        rest(30);
        shot("nest-1-night");
        server(() -> me().teleportTo(level(), c.getX() + 0.5, c.getY() - 2.1, c.getZ() + 1.8, 0, 0));
        rest(6);
        look(c.getX() + 0.5, c.getY() - 0.5, c.getZ() + 5);
        rest(6);
        shot("nest-2-near-night");
        server(() -> level().setDayTime(4000));
        rest(30);
        film("nest-3-near", 4, 24);

        // In the open, beside its neighbours, and in the hand.
        server(() -> {
            var line = new BlockState[]{Blocks.AMETHYST_BLOCK.defaultBlockState(), ModRegistry.NEST.get().defaultBlockState(), Blocks.BUDDING_AMETHYST.defaultBlockState(), ModRegistry.TELURITE_BLOCK.get().defaultBlockState()};
            for (int i = 0; i < 4; i++) set(row.offset(i * 2, 0, 0), line[i]);
            for (int i = 0; i < 4; i++) set(row.offset(i * 2, 1, 0), grown(i % 2 == 0 ? Blocks.AMETHYST_CLUSTER : ModRegistry.BUDS[3].get(), Direction.UP));
            me().getInventory().clearContent();
            me().getInventory().setItem(0, new ItemStack(ModRegistry.NEST.get()));
            me().getInventory().setItem(1, new ItemStack(Items.AMETHYST_CLUSTER));
            me().getInventory().setItem(2, new ItemStack(ModRegistry.SHARD.get()));
            me().getInventory().selected = 0;
            me().connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));
            me().teleportTo(level(), row.getX() + 3.5, row.getY() - 0.5, row.getZ() - 4, 0, 0);
        });
        rest(10);
        look(row.getX() + 3.5, row.getY() + 0.8, row.getZ());
        rest(20);
        shot("nest-4-row");

        // A pickaxe with Fortune, by hand, on amethyst that grew.
        int tries = 60;
        var at = row.offset(3, 0, -2);
        int plain = server(() -> mine(at, 0, tries)), lucky = server(() -> mine(at, 3, tries));
        System.out.println("[playtest] amethyst clusters broken by hand, " + tries + " each: " + plain + " shards, " + lucky + " with Fortune III");
        check("a pickaxe with Fortune III finds shards", lucky > 0, lucky);
        server(() -> {
            me().setGameMode(GameType.SURVIVAL);
            for (var e : level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, me().getBoundingBox().inflate(40))) e.discard();
        });
        if (!machines) return;
        rest((int) Math.max(0, 700 - (System.nanoTime() - since) / 50_000_000L));
        accelerated(row.offset(0, 5, 0));
    }

    /** Breaks the same crystal again and again, as a player does, and counts what falls. */
    private static int mine(BlockPos at, int fortune, int times) {
        var pick = new ItemStack(Items.NETHERITE_PICKAXE);
        if (fortune > 0) pick.enchant(Enchantments.BLOCK_FORTUNE, fortune);
        me().setGameMode(GameType.SURVIVAL);
        me().getInventory().setItem(0, pick);
        int found = 0;
        for (int i = 0; i < times; i++) {
            set(at.below(), Blocks.AMETHYST_BLOCK.defaultBlockState());
            set(at, grown(Blocks.AMETHYST_CLUSTER, Direction.UP));
            me().gameMode.destroyBlock(at);
            for (var e : level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at).inflate(3))) {
                if (e.getItem().is(ModRegistry.SHARD.get())) found += e.getItem().getCount();
                e.discard();
            }
        }
        level().removeBlock(at.below(), false);
        me().setGameMode(GameType.CREATIVE);
        return found;
    }

    /** Two nests in the air, one of them between two growth accelerators. The world's own random ticks are on for both. */
    private static void accelerate(BlockPos o) {
        server(() -> {
            level().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_RANDOMTICKING).set(3, level().getServer());
            var machine = BuiltInRegistries.BLOCK.get(ResourceLocation.tryParse("ae2:growth_accelerator")).defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.UP); // energy goes in by its two ends
            var energy = BuiltInRegistries.BLOCK.get(ResourceLocation.tryParse("ae2:creative_energy_cell")).defaultBlockState();
            level().setBlock(o.offset(-6, 0, 0), ModRegistry.NEST.get().defaultBlockState(), 3);
            level().setBlock(o, ModRegistry.NEST.get().defaultBlockState(), 3);
            for (var d : new Direction[]{Direction.UP, Direction.DOWN}) {
                level().setBlock(o.relative(d), machine, 3);
                level().setBlock(o.relative(d, 2), energy, 3);
            }
        });
    }

    private static void accelerated(BlockPos o) {
        int fast = server(() -> age(o)), slow = server(() -> age(o.offset(-6, 0, 0)));
        System.out.println("[playtest] steps grown in about half a minute: " + fast + " between two accelerators, " + slow + " without");
        look(o.getX() + 0.5, o.getY() + 0.5, o.getZ() + 0.5);
        rest(6);
        shot("nest-5-accelerator");
        check("growth accelerators hurry the nest", fast >= 5 && fast > slow + 3, fast + " and " + slow);
        server(() -> {
            level().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_RANDOMTICKING).set(0, level().getServer());
            for (int y = -2; y <= 2; y++) level().removeBlock(o.above(y), false);
        });
    }

    private static int age(BlockPos nest) {
        int n = 0;
        for (var d : Direction.values()) for (int i = 0; i < 4; i++) if (level().getBlockState(nest.relative(d)).is(ModRegistry.BUDS[i].get())) n += i + 1;
        return n;
    }

    /** Luck of the world of the scene below, so that a few hundred chunks say something. */
    static final double GOLDEN = 0.2;

    /** The land around where the game begins, made as the game makes it: how many geodes, and how many of their hearts are gold. It needs a world that is not flat. */
    static void wild() {
        double usual = Config.NEST_CHANCE.getDefault();
        int far = 9, hearts = 0, gold = 0, left = 0;
        var pieces = new java.util.HashSet<Long>();
        BlockPos seen = null;
        var spawn = server(() -> new ChunkPos(level().getSharedSpawnPos()));
        check("the settings are read before the land is made", Config.NEST_CHANCE.get() == GOLDEN, Config.NEST_CHANCE.get());
        for (int cx = spawn.x - far; cx <= spawn.x + far; cx++) for (int cz = spawn.z - far; cz <= spawn.z + far; cz++) {
            var here = new ChunkPos(cx, cz);
            var chunk = server(() -> level().getChunk(here.x, here.z));
            for (int i = 0; i < chunk.getSectionsCount(); i++) {
                var s = chunk.getSection(i);
                if (!s.maybeHas(b -> b.is(Blocks.BUDDING_AMETHYST) || b.is(ModRegistry.NEST.get()))) continue;
                for (int a = 0; a < 4096; a++) {
                    var b = s.getBlockState(a & 15, a >> 8, a >> 4 & 15);
                    boolean nest = b.is(ModRegistry.NEST.get());
                    if (!nest && !b.is(Blocks.BUDDING_AMETHYST)) continue;
                    hearts++;
                    pieces.add(here.toLong());
                    if (!nest) continue;
                    gold++;
                    var at = new BlockPos(cx * 16 + (a & 15), chunk.getSectionYFromSectionIndex(i) * 16 + (a >> 8), cz * 16 + (a >> 4 & 15));
                    if (seen == null) seen = at;
                    for (var d : Direction.values()) {
                        var there = server(() -> level().getBlockState(at.relative(d)));
                        if (!(there.getBlock() instanceof AmethystClusterBlock) || there.getValue(AmethystClusterBlock.FACING) != d) continue;
                        if (there.is(ModRegistry.BUDS[3].get())) seen = at;
                        if (!BuiltInRegistries.BLOCK.getKey(there.getBlock()).getNamespace().equals("runo")) left++;
                    }
                }
            }
        }
        // A geode is a group of chunks that touch.
        int geodes = 0;
        while (!pieces.isEmpty()) {
            geodes++;
            var next = new java.util.ArrayDeque<>(java.util.List.of(pieces.iterator().next()));
            while (!next.isEmpty()) {
                long p = next.pop();
                if (!pieces.remove(p)) continue;
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) next.add(ChunkPos.asLong(ChunkPos.getX(p) + dx, ChunkPos.getZ(p) + dz));
            }
        }
        System.out.printf("[playtest] %d chunks, %d geodes, %d hearts, %d of gold with a chance of %.3f; with the usual %.4f, one geode in %.0f%n", (2 * far + 1) * (2 * far + 1), geodes, hearts, gold, GOLDEN, usual, geodes / (hearts * usual));
        check("the world has geodes", geodes > 6, geodes);
        check("as many hearts are gold as the settings say", Math.abs(gold - hearts * GOLDEN) < 4 * Math.sqrt(hearts * GOLDEN) + 1, gold + " of " + hearts);
        check("nothing but telurite grows on them", left == 0, left);
        if (seen == null) return;
        var n = seen;
        var open = server(() -> {
            for (var d : Direction.values()) if (level().getBlockState(n.relative(d)).isAir() && level().getBlockState(n.relative(d, 2)).isAir()) return d;
            return Direction.UP;
        });
        server(() -> {
            me().setGameMode(GameType.SPECTATOR);
            me().addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.NIGHT_VISION, 100_000, 0, false, false));
            var p = n.relative(open, 3).getCenter();
            me().teleportTo(level(), p.x, p.y - 1.6, p.z, 0, 0);
        });
        rest(60);
        look(n.getX() + 0.5, n.getY() + 0.5, n.getZ() + 0.5);
        rest(20);
        shot("wild-0-found");
        server(() -> me().removeAllEffects());
        rest(20);
        shot("wild-1-dark");
    }
}
