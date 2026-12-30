package runo.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Which blocks are one material in several shapes: the planks, and the stairs, the slab, the fence, the door and the logs of them. Nobody wrote that down anywhere,
 * so it is read from what every mod has: what kind of block it is, how it is called, and what it is crafted from. It takes a moment, so it is done once.
 */
public final class Family {
    /** The shapes there are. What a material has not got, another of its shapes may stand in for. */
    public enum Kind {
        STAIRS, SLAB, WALL, FENCE, GATE, DOOR, TRAPDOOR, BUTTON, PLATE, PANE, LOG, WOOD, STRIPPED_LOG, STRIPPED_WOOD, /** One that only some mod has: a roof, a post. */ OTHER;

        /** What does for it, the best first. */
        private List<Kind> near() {
            return switch (this) {
                case WALL -> List.of(WALL, FENCE);
                case FENCE -> List.of(FENCE, WALL);
                case LOG -> List.of(LOG, WOOD);
                case WOOD -> List.of(WOOD, LOG);
                case STRIPPED_LOG -> List.of(STRIPPED_LOG, STRIPPED_WOOD, LOG, WOOD);
                case STRIPPED_WOOD -> List.of(STRIPPED_WOOD, STRIPPED_LOG, WOOD, LOG);
                case OTHER -> List.of(); // only its own twin does
                default -> List.of(this);
            };
        }
    }

    /** What a block is made of, and in which shape. */
    public record Place(Block of, Kind kind) {}

    /** A material for another. */
    public record Change(Block from, Block to) {}

    private static final Pattern SHAPE = Pattern.compile("_(stairs?|slabs?|walls?|fence_gate|fence|gate|trap_?door|door|button|pressure_plate|pane|bars)$"),
            TRUNK = Pattern.compile("_(log|wood|stem|hyphae|bark)(_\\d+)?$");
    private static final Set<String> WOODS = Set.of("wood", "hyphae", "bark");
    /** What a full block may have in its name that its pieces do not. */
    private static final List<String> ENDS = List.of("_planks", "", "s", "_block");

    private final Map<Block, Place> places = new LinkedHashMap<>();
    private final Map<Block, EnumMap<Kind, List<Block>>> pieces = new HashMap<>();
    private final Map<Block, Boolean> full = new HashMap<>();

    /** Nothing is known: every block is on its own. */
    public Family() {}

    public Family(RecipeManager recipes, RegistryAccess access) {
        var planks = new LinkedHashSet<Block>();
        var logs = new ArrayList<Block>();
        var lost = new LinkedHashMap<Block, Kind>(); // those whose name says nothing
        for (var b : BuiltInRegistries.BLOCK) {
            var s = b.defaultBlockState();
            if (!Choice.pays(s)) continue;
            var kind = shape(b, s);
            if (kind != null) {
                var of = named(b, SHAPE.matcher(path(b)).replaceFirst(""));
                if (of != null) places.put(b, new Place(of, kind));
                else lost.put(b, kind);
            } else if (s.is(BlockTags.PLANKS) || full(b) && path(b).endsWith("_planks")) planks.add(b);
            else if (s.is(BlockTags.LOGS)) logs.add(b);
            else if (s.blocksMotion() && !full(b)) lost.put(b, Kind.OTHER);
        }
        var made = new LinkedHashMap<Block, List<Recipe<?>>>();
        for (var r : recipes.getAllRecipesFor(RecipeType.CRAFTING)) {
            var of = result(r, access);
            if (of == null) continue;
            if (planks.contains(of)) {
                if (r.getIngredients().size() == 1) for (var b : blocks(r, 0)) if (b != of && b.defaultBlockState().hasProperty(BlockStateProperties.AXIS)) places.putIfAbsent(b, new Place(of, trunk(b)));
            } else if (lost.containsKey(of)) made.computeIfAbsent(of, x -> new ArrayList<>()).add(r);
        }
        for (var b : logs) if (!places.containsKey(b)) {
            var name = TRUNK.matcher(path(b).replaceFirst("^stripped_", "")).replaceFirst("");
            var of = find(name + "_planks", space(b));
            if (of != null) places.put(b, new Place(of, trunk(b)));
        }
        lost.forEach((b, kind) -> {
            var of = crafted(b, kind, made.getOrDefault(b, List.of()));
            if (of == null && kind != Kind.OTHER) of = wood(b);
            if (of != null) places.put(b, new Place(of, kind));
        });
        // Two that are each made of the other, as some mod may have it, would never come to an end.
        for (var b : new ArrayList<>(places.keySet())) {
            int far = 0;
            for (var p = places.get(b); p != null && far < 9; p = places.get(p.of)) far++;
            if (far == 9) places.remove(b);
        }
        places.forEach((b, p) -> pieces.computeIfAbsent(p.of, x -> new EnumMap<>(Kind.class)).computeIfAbsent(p.kind, x -> new ArrayList<>()).add(b));
        // The plain one of each comes first: a wood may have one door of the game, and twenty of a mod.
        pieces.forEach((of, all) -> all.values().forEach(l -> l.sort(Comparator.comparing((Block b) -> !space(b).equals(space(of))).thenComparing(b -> !stems(of).contains(SHAPE.matcher(path(b)).replaceFirst(""))).thenComparing(b -> path(b).length()))));
    }

    // ---- what is asked of it

    @Nullable
    public Place place(Block b) {
        return places.get(b);
    }

    /** Every piece there is of that kind, whatever it is made of. */
    public List<Block> all(Kind k) {
        return places.entrySet().stream().filter(e -> e.getValue().kind == k).map(Map.Entry::getKey).toList();
    }

    /** What it all comes from: for a stair made of a log, the planks. */
    private Block root(Block b) {
        for (var p = places.get(b); p != null; p = places.get(b)) b = p.of;
        return b;
    }

    public boolean same(Block a, Block b) {
        return a != b && root(a) == root(b);
    }

    /**
     * When one block becomes another, which material becomes which. The stairs of one for the stairs of the other is the whole of it; a block that is not of the same shape
     * says nothing about the rest, and then it is only about what is made of that very block. Null when it stays the same material.
     */
    @Nullable
    public Change change(Block from, Block to) {
        for (Place a = places.get(from), b = places.get(to); a != null && b != null && alike(from, a, to, b); a = places.get(from), b = places.get(to)) {
            from = a.of;
            to = b.of;
        }
        return from == to ? null : new Change(from, to);
    }

    private static boolean alike(Block from, Place a, Block to, Place b) {
        return a.kind == Kind.OTHER ? b.kind == Kind.OTHER && from.getClass() == to.getClass() : a.kind.near().contains(b.kind);
    }

    /** What a piece is in the other material, or null when there is nothing like it there, or it is of something else. */
    @Nullable
    public Block with(Block piece, Change c) {
        if (piece == c.from) return c.to;
        var p = places.get(piece);
        var of = p == null ? null : with(p.of, c);
        if (of == null) return null;
        var twin = twin(piece, p, of);
        if (twin != null) return twin;
        var there = pieces.get(of);
        if (there != null) for (var k : p.kind.near()) if (there.containsKey(k)) return there.get(k).get(0);
        return null;
    }

    /** Whether the other material has that shape, at a glance: thousands of blocks are put in order by it. */
    public boolean reaches(Block piece, Change c) {
        if (piece == c.from) return true;
        var p = places.get(piece);
        var there = p != null && root(piece) == root(c.from) && c.from == root(c.from) ? pieces.get(c.to) : null;
        return there != null && p.kind.near().stream().anyMatch(there::containsKey);
    }

    /** That piece, of what another block is of: the stairs of oak, for bricks, are those of bricks. Null where there are none, and for what is no piece at all. */
    @Nullable
    public Block shaped(Block piece, Block of) {
        Place p = places.get(piece), o = places.get(of);
        if (p == null) return null;
        return o != null && o.kind == p.kind ? of : with(piece, new Change(p.of, o == null ? of : root(of)));
    }

    /** The one that is called the same but for the material: a barn door of oak and one of spruce. */
    @Nullable
    private Block twin(Block piece, Place p, Block of) {
        var names = new ArrayList<String[]>();
        for (var a : stems(p.of)) for (var b : stems(of)) names.add(new String[]{a, b});
        var apart = apart(path(p.of), path(of)); // and those that only say what is different in them, as with colours
        if (apart != null) names.add(apart);
        for (var n : names) {
            var name = "_" + path(piece) + "_";
            int at = name.indexOf("_" + n[0] + "_");
            if (at < 0) continue;
            name = name.substring(1, at + 1) + n[1] + name.substring(at + 1 + n[0].length(), name.length() - 1);
            for (var ns : List.of(space(piece), space(of), "minecraft")) {
                var b = get(ns, name);
                if (b != null && b != piece && new Place(of, p.kind).equals(places.get(b))) return b;
            }
        }
        return null;
    }

    // ---- how it is found out

    @Nullable
    private static Kind shape(Block b, BlockState s) {
        if (b instanceof StairBlock || s.is(BlockTags.STAIRS)) return Kind.STAIRS;
        if (b instanceof SlabBlock || s.is(BlockTags.SLABS) && s.hasProperty(BlockStateProperties.SLAB_TYPE)) return Kind.SLAB;
        if (b instanceof WallBlock || s.is(BlockTags.WALLS)) return Kind.WALL;
        if (b instanceof FenceGateBlock || s.is(BlockTags.FENCE_GATES)) return Kind.GATE;
        if (b instanceof FenceBlock || s.is(BlockTags.FENCES)) return Kind.FENCE;
        if (b instanceof TrapDoorBlock || s.is(BlockTags.TRAPDOORS)) return Kind.TRAPDOOR;
        if (b instanceof DoorBlock || s.is(BlockTags.DOORS)) return Kind.DOOR;
        if (b instanceof ButtonBlock || s.is(BlockTags.BUTTONS)) return Kind.BUTTON;
        if (b instanceof BasePressurePlateBlock || s.is(BlockTags.PRESSURE_PLATES)) return Kind.PLATE;
        return b instanceof IronBarsBlock ? Kind.PANE : null;
    }

    private static Kind trunk(Block b) {
        var name = path(b);
        boolean bare = name.contains("stripped"), wood = Arrays.stream(name.split("_")).anyMatch(WOODS::contains);
        return bare ? wood ? Kind.STRIPPED_WOOD : Kind.STRIPPED_LOG : wood ? Kind.WOOD : Kind.LOG;
    }

    /** The full block that is called so, for a piece: of its own mod, or else of the game. */
    @Nullable
    private Block named(Block piece, String stem) {
        for (var ns : List.of(space(piece), "minecraft")) for (var end : ENDS) {
            var b = get(ns, stem + end);
            if (b != null && b != piece && full(b)) return b;
        }
        return null;
    }

    /** A wood that is named anywhere in it: the door of birch with bars. */
    @Nullable
    private static Block wood(Block piece) {
        var w = SHAPE.matcher(path(piece)).replaceFirst("").split("_");
        for (int n = w.length - 1; n > 0; n--) for (int i = 0; i + n <= w.length; i++) {
            var b = find(String.join("_", Arrays.copyOfRange(w, i, i + n)) + "_planks", space(piece));
            if (b != null) return b;
        }
        return null;
    }

    /** What it is crafted from: the only full block in it, or the one whose name is most like its own. A shape that nobody knows has to be called after it too. */
    @Nullable
    private Block crafted(Block piece, Kind kind, List<Recipe<?>> recipes) {
        var from = new LinkedHashSet<Block>();
        for (var r : recipes) for (int i = 0; i < r.getIngredients().size(); i++) for (var b : blocks(r, i)) {
            var p = places.get(b);
            if (p != null && p.kind != Kind.OTHER) from.add(root(b));
            else if (full(b)) from.add(b);
        }
        from.remove(piece);
        if (kind == Kind.OTHER) return from.stream().filter(b -> stems(b).stream().anyMatch(s -> ("_" + path(piece) + "_").contains("_" + s + "_"))).findFirst().orElse(null);
        if (from.size() < 2) return from.stream().findFirst().orElse(null);
        var words = Arrays.asList(SHAPE.matcher(path(piece)).replaceFirst("").split("_"));
        Block best = null;
        long most = 0;
        for (var b : from) {
            long n = Arrays.stream(path(b).split("_")).filter(words::contains).count();
            if (n <= most) continue;
            most = n;
            best = b;
        }
        return best;
    }

    /** The blocks that would do in one place of a recipe. Those of mods may be of any kind, and one that fails is only not known. */
    private static List<Block> blocks(Recipe<?> r, int place) {
        var all = new ArrayList<Block>();
        try {
            for (var i : r.getIngredients().get(place).getItems()) if (i.getItem() instanceof BlockItem b) all.add(b.getBlock());
        } catch (RuntimeException e) {
            all.clear();
        }
        return all;
    }

    @Nullable
    private static Block result(Recipe<?> r, RegistryAccess access) {
        try {
            return r.getResultItem(access).getItem() instanceof BlockItem b ? b.getBlock() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private boolean full(Block b) {
        return full.computeIfAbsent(b, x -> {
            try {
                return b.defaultBlockState().isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            } catch (RuntimeException e) {
                return false;
            }
        });
    }

    /** How a material is called in the names of its pieces, the longest first. */
    private static List<String> stems(Block b) {
        var name = path(b);
        for (var end : ENDS) if (!end.isEmpty() && name.endsWith(end) && !name.endsWith("ss") && name.length() > end.length()) return List.of(name, name.substring(0, name.length() - end.length()));
        return List.of(name);
    }

    /** The words that two names do not share, when they are the same around them. */
    @Nullable
    private static String[] apart(String one, String two) {
        String[] a = one.split("_"), b = two.split("_");
        int from = 0, to = 0, most = Math.min(a.length, b.length);
        while (from < most && a[from].equals(b[from])) from++;
        while (to < most - from && a[a.length - 1 - to].equals(b[b.length - 1 - to])) to++;
        if (from + to == 0 || from + to >= most) return null;
        return new String[]{String.join("_", Arrays.copyOfRange(a, from, a.length - to)), String.join("_", Arrays.copyOfRange(b, from, b.length - to))};
    }

    private static String path(Block b) {
        return BuiltInRegistries.BLOCK.getKey(b).getPath();
    }

    private static String space(Block b) {
        return BuiltInRegistries.BLOCK.getKey(b).getNamespace();
    }

    /** The block that is called so in that mod, or else in the game. */
    @Nullable
    private static Block find(String path, String space) {
        var b = get(space, path);
        return b != null ? b : get("minecraft", path);
    }

    @Nullable
    private static Block get(String space, String path) {
        return BuiltInRegistries.BLOCK.getOptional(new ResourceLocation(space, path)).orElse(null);
    }
}
