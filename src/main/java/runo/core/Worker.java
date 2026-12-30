package runo.core;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Everything a job needs to go on for one tick.
 *
 * @param actor who other mods see breaking and placing, so claims work as if it were done by hand
 * @param home  where blocks fly to and from: the book or the monolith
 * @param tempo how fast it goes
 */
public record Worker(ServerLevel level, ServerPlayer actor, Stock stock, Power power, Rack rack, BlockPos home, Tempo tempo) {}
