package runo;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.DoubleValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/** Prices, sizes and speeds live in the server config; how loud the effects are is each player's choice. */
public final class Config {
    /** Index of a cover, used by every "per cover" value below. */
    public static final int COPPER = 0, DIAMOND = 1, NETHERITE = 2;
    private static final String[] COVER = {"copper", "diamond", "netherite"};

    public static final IntValue CUT, PLACE, PAINT, MOVE, SHARD_ENERGY, FLIGHT, DRAFT_DISTANCE, REACH, HAND_REACH, UNDO_STEPS, BOOK_QUEUE;
    public static final IntValue[] CAPACITY = new IntValue[3], SIDE = new IntValue[3], BLOCKS = new IntValue[3], CUTTING = new IntValue[3], PLACING = new IntValue[3];
    public static final IntValue MONOLITH_CAPACITY, MONOLITH_SIDE, MONOLITH_CUTTING, MONOLITH_PLACING, MONOLITH_RANGE, MONOLITH_QUEUE, HEART_SIDE, HEART_RANGE, HEART_CUTTING, HEART_PLACING, DEBT, GLASS_HASTE, TICK_TIME, CREATIVE_PACE;
    public static final BooleanValue TOOL_WEAR, TOOL_SPEED, MONOLITH_LOADS_CHUNKS, CREATIVE;
    public static final DoubleValue SHARD_CHANCE, SHARD_FORTUNE, NEST_CHANCE;
    public static final ForgeConfigSpec SERVER_SPEC;

    public static final IntValue EFFECTS, HAND_MOTION;
    public static final BooleanValue HINTS, SOUNDS, MUSIC, STEADY_LIGHT;
    /** Out of a hundred, which is as loud as they were recorded to be. */
    public static final IntValue SOUND_VOLUME, MUSIC_VOLUME;
    /** A language code; "game" to follow the game; empty while nobody chose, which is what makes the first book ask. */
    public static final ForgeConfigSpec.ConfigValue<String> LANGUAGE, LESSONS;
    public static final ForgeConfigSpec CLIENT_SPEC;

    static {
        var b = new ForgeConfigSpec.Builder();
        b.comment("Forge Energy spent per block.").push("energy");
        CUT = b.comment("Cutting a block. The block goes to your stock.").defineInRange("cut", 100, 0, 1_000_000);
        PLACE = b.comment("Placing a block taken from your stock.").defineInRange("place", 50, 0, 1_000_000);
        PAINT = b.comment("Swapping a block for another one.").defineInRange("paint", 100, 0, 1_000_000);
        MOVE = b.comment("Moving a block of a building, without spending the block.").defineInRange("move", 200, 0, 1_000_000);
        SHARD_ENERGY = b.comment("Energy a telurite shard gives to the grimoire.").defineInRange("shard", 20_000, 0, 1_000_000_000);
        FLIGHT = b.comment("Each second in the air with a Telurite Plume in the open book. On the ground it costs nothing.").defineInRange("flight", 1_000, 0, 1_000_000);
        b.pop().push("grimoire");
        int[] cap = {100_000, 500_000, 2_000_000}, side = {32, 64, 128}, blocks = {8_192, 65_536, 262_144}, cutting = {60, 180, 450}, placing = {16, 48, 120};
        for (int i = 0; i < 3; i++) {
            b.push(COVER[i]);
            CAPACITY[i] = b.comment("Energy the book holds.").defineInRange("capacity", cap[i], 1, Integer.MAX_VALUE);
            SIDE[i] = b.comment("Longest side of a draft, in blocks.").defineInRange("draftSide", side[i], 4, 512);
            BLOCKS[i] = b.comment("Most blocks a draft may change.").defineInRange("draftBlocks", blocks[i], 16, 1_000_000);
            // Not blocksPerSecond any more, which was one pace for all there is to do: what is written in an old file would win over these two, and leave the book as slow as it was.
            CUTTING[i] = b.comment("Blocks cut per second with an iron tool. Any other tool is worth here what it is worth in the hand, with its Efficiency, and hourglasses do not count.").defineInRange("cutsPerSecond", cutting[i], 1, 100_000);
            PLACING[i] = b.comment("Blocks placed or painted per second, without hourglasses. Tools do not count.").defineInRange("placesPerSecond", placing[i], 1, 100_000);
            b.pop();
        }
        DRAFT_DISTANCE = b.comment("Drawing closer than this to an existing draft continues it; farther starts another one.").defineInRange("draftDistance", 128, 16, 100_000);
        REACH = b.comment("How far the book reaches, in blocks.").defineInRange("reach", 96, 8, 256);
        HAND_REACH = b.comment("How far a block can be put by hand, in blocks, with the Telurite Spyglass in the book. Past the reach of the player each one costs energy, as one that is placed by a work.").defineInRange("handReach", 64, 8, 256);
        UNDO_STEPS = b.comment("How many steps can be undone.").defineInRange("undoSteps", 20, 1, 200);
        BOOK_QUEUE = b.comment("How many works the book holds: the one it is doing, and those that wait for their turn. It never does two at a time.").defineInRange("works", 8, 1, 64);
        // It was hourglassBonus (50, for four of them), and then hourglassSpeed (25, and it hurried the cutting too): what is written in an old file would win over what is reckoned here.
        GLASS_HASTE = b.comment("How much faster each Telurite Hourglass makes placing, painting and moving, in percent of the pace without any. Cutting goes by the tools. It counts in the Monolith too.").defineInRange("hourglassHaste", 70, 0, 1_000);
        TOOL_SPEED = b.comment("A better tool cuts faster, and a worse one slower: iron is the measure, and Efficiency counts. Without it all of them cut as iron does.").define("toolSpeed", true);
        TOOL_WEAR = b.comment("The tools in the book lose durability for every block they break.").define("toolWear", true);
        b.pop().push("monolith");
        MONOLITH_CAPACITY = b.defineInRange("capacity", 4_000_000, 1, Integer.MAX_VALUE);
        MONOLITH_SIDE = b.comment("Longest side of a draft it accepts.").defineInRange("draftSide", 64, 4, 512);
        MONOLITH_CUTTING = b.comment("Blocks cut per second with an iron tool, as in the grimoire.").defineInRange("cutsPerSecond", 750, 1, 100_000);
        MONOLITH_PLACING = b.comment("Blocks placed or painted per second, without hourglasses.").defineInRange("placesPerSecond", 200, 1, 100_000);
        MONOLITH_RANGE = b.comment("How far from it the work may be.").defineInRange("range", 256, 16, 4096);
        HEART_SIDE = b.comment("The same, with a Heart of the Mountain.").defineInRange("heartDraftSide", 128, 4, 512);
        HEART_RANGE = b.comment("How far the work may be with a Heart of the Mountain.").defineInRange("heartRange", 512, 16, 4096);
        HEART_CUTTING = b.defineInRange("heartCutsPerSecond", 2_250, 1, 100_000);
        HEART_PLACING = b.defineInRange("heartPlacesPerSecond", 600, 1, 100_000);
        MONOLITH_QUEUE = b.comment("How many drafts it holds: the one it is working on, and those that wait for their turn.").defineInRange("drafts", 8, 1, 64);
        MONOLITH_LOADS_CHUNKS = b.comment("Keep the area it is working on loaded while it works.").define("loadsChunks", true);
        b.pop().push("creative");
        CREATIVE = b.comment("Whoever is in creative finds every rune in the book, and a work asks for no block, no tool and no energy, and gives nothing. Without it the book is the same in every mode.").define("free", true);
        CREATIVE_PACE = b.comment("Blocks cut, placed or painted per second by a book in creative, whatever its cover and what is in it. It takes no more of a tick than workMilliseconds allows.").defineInRange("creativeBlocksPerSecond", 8_000, 1, 100_000);
        b.pop().push("server");
        // The best tools in a Monolith with its heart ask for more than any tick has: measured, that alone took some 60 ms of the 50 that there are. With this it stops at about 4500 blocks a second, and a book, at 2600, does not get there.
        TICK_TIME = b.comment("Most milliseconds of each tick (there are 50) that all the works together may take. What does not fit waits for the next tick: a work that asks for too much goes slower, and the game does not. 0 for no limit.").defineInRange("workMilliseconds", 15, 0, 1_000);
        b.pop().push("story");
        SHARD_CHANCE = b.comment("Chance of a telurite shard when a full amethyst cluster breaks.").defineInRange("shardChance", 0.125, 0, 1);
        SHARD_FORTUNE = b.comment("How much each level of Fortune adds to that chance, as a part of it: with 0.5, Fortune II doubles it. Past 1, the rest is the chance of one more shard.").defineInRange("shardFortune", 0.5, 0, 10);
        NEST_CHANCE = b.comment("Chance of each budding amethyst of a new geode being a telurite nest instead: with 0.001, about one geode in twenty has one. 0 for never. Land that was already explored does not change.").defineInRange("nestChance", 0.001, 0, 1);
        DEBT = b.comment("Blocks a single Mountain rune draft must place to pay off Ilara's debt.").defineInRange("mountainBlocks", 4_096, 1, 1_000_000);
        b.pop();
        SERVER_SPEC = b.build();

        var c = new ForgeConfigSpec.Builder();
        EFFECTS = c.comment("Amount of flying blocks, sparks and dust, in percent.").defineInRange("effects", 100, 0, 200);
        HAND_MOTION = c.comment("How much the hands breathe, sway and lag behind the head in first person, in percent. 0 keeps them steady.").defineInRange("handMotion", 100, 0, 200);
        HINTS = c.comment("Show the key hints beside the page bar.").define("hints", true);
        SOUNDS = c.comment("Play the sounds of the grimoire and of the land.").define("sounds", true);
        MUSIC = c.comment("Play music while a work of yours goes on. It is another one each time, and grows with the work.").define("music", true);
        SOUND_VOLUME = c.comment("How loud those sounds are, out of 100. It is chosen in the book, beside the language.").defineInRange("soundVolume", 60, 0, 100);
        MUSIC_VOLUME = c.comment("The same for the music.").defineInRange("musicVolume", 70, 0, 100);
        STEADY_LIGHT = c.comment("Replace pulsing and flashing light with a steady glow.").define("steadyLight", false);
        LANGUAGE = c.comment("Language of the mod, such as en_us or pt_br, whatever the one of the game is. \"game\" follows the game. It is chosen in the book.").define("language", "");
        LESSONS = c.comment("The lessons of the guide that were already done, so that the book knows where to go on. Empty it to begin again.").define("lessons", "");
        CLIENT_SPEC = c.build();
    }

    /** How many times as fast one places, paints and moves with that many hourglasses. */
    public static double haste(int glasses) {
        return 1 + glasses * GLASS_HASTE.get() / 100.0;
    }

    private Config() {}
}
