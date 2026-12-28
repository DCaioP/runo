package runo.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import runo.Config;
import runo.registry.ModRegistry;

/**
 * Once in a long while the heart of a geode is gold: one of its budding amethysts turns out to be a telurite nest, with what grew on it.
 * It looks at geodes that are already there, whoever made them, instead of making its own.
 */
public final class NestFeature extends Feature<NoneFeatureConfiguration> {
    private static final Block[] AMETHYST = {Blocks.SMALL_AMETHYST_BUD, Blocks.MEDIUM_AMETHYST_BUD, Blocks.LARGE_AMETHYST_BUD, Blocks.AMETHYST_CLUSTER};

    public NestFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> c) {
        double chance = Config.NEST_CHANCE.get();
        if (chance <= 0) return false;
        var level = c.level();
        int cx = SectionPos.blockToSectionCoord(c.origin().getX()), cz = SectionPos.blockToSectionCoord(c.origin().getZ());
        boolean any = false;
        // A geode spills over the chunks around the one it began in, so those are looked at too. The luck of a block comes from where it is: seeing it twice changes nothing.
        for (int x = cx - 1; x <= cx + 1; x++) for (int z = cz - 1; z <= cz + 1; z++) any |= chunk(level, x, z, chance);
        return any;
    }

    private static boolean chunk(WorldGenLevel level, int cx, int cz, double chance) {
        var chunk = level.getChunk(cx, cz);
        boolean any = false;
        for (int i = 0; i < chunk.getSectionsCount(); i++) {
            var s = chunk.getSection(i);
            if (s.hasOnlyAir() || !s.maybeHas(b -> b.is(Blocks.BUDDING_AMETHYST))) continue;
            var corner = SectionPos.of(cx, chunk.getSectionYFromSectionIndex(i), cz).origin();
            for (var at : BlockPos.betweenClosed(corner, corner.offset(15, 15, 15))) {
                if (!s.getBlockState(at.getX() & 15, at.getY() & 15, at.getZ() & 15).is(Blocks.BUDDING_AMETHYST)) continue;
                if (RandomSource.create(Mth.getSeed(at) ^ level.getSeed()).nextDouble() >= chance) continue;
                turn(level, at.immutable());
                any = true;
            }
        }
        return any;
    }

    private static void turn(WorldGenLevel level, BlockPos at) {
        level.setBlock(at, ModRegistry.NEST.get().defaultBlockState(), 2);
        for (var d : Direction.values()) {
            var there = level.getBlockState(at.relative(d));
            for (int i = 0; i < 4; i++) if (there.is(AMETHYST[i]) && there.getValue(AmethystClusterBlock.FACING) == d) level.setBlock(at.relative(d), ModRegistry.BUDS[i].get().withPropertiesOf(there), 2);
        }
    }
}
