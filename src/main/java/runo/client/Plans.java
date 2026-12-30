package runo.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import runo.Runo;
import runo.core.BlockMap;
import runo.net.Net;
import runo.net.ToServer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Buildings kept as files, in the game's own structure format, and the small model shown in the book. */
final class Plans {
    /** A file bigger than this is not a building somebody means to paste. */
    private static final long BIGGEST = 32L << 20;

    private Plans() {}

    private static Path folder() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("schematics");
    }

    static List<Path> files() {
        if (!Files.isDirectory(folder())) return List.of();
        try (var s = Files.walk(folder(), 3)) {
            return s.filter(f -> f.toString().toLowerCase(Locale.ROOT).endsWith(".nbt")).sorted(Comparator.comparing(Plans::title, String.CASE_INSENSITIVE_ORDER)).limit(500).toList();
        } catch (IOException e) {
            Runo.LOG.warn("Could not list {}", folder(), e);
            return List.of();
        }
    }

    static String title(Path f) {
        var n = folder().relativize(f).toString();
        return n.substring(0, n.length() - 4);
    }

    /** Saves the remembered building. Gives the file name, or null when it could not be written. */
    @Nullable
    static String save(String wanted) {
        var clean = wanted.trim().replaceAll("[^\\p{L}\\p{N} _.-]", "_").replaceAll("^\\.+", "");
        if (clean.isEmpty()) clean = "runo-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
        var t = new CompoundTag();
        var palette = new ArrayList<BlockState>();
        var blocks = new ListTag();
        for (var e : ClientBook.plan.cells.long2ObjectEntrySet()) {
            int i = palette.indexOf(e.getValue());
            if (i < 0) {
                i = palette.size();
                palette.add(e.getValue());
            }
            var b = new CompoundTag();
            var p = BlockPos.of(e.getLongKey());
            b.put("pos", ints(p.getX(), p.getY(), p.getZ()));
            b.putInt("state", i);
            blocks.add(b);
        }
        var states = new ListTag();
        for (var s : palette) states.add(NbtUtils.writeBlockState(s));
        var size = ClientBook.planSize;
        t.put("size", ints(size.getX(), size.getY(), size.getZ()));
        t.put("palette", states);
        t.put("blocks", blocks);
        t.put("entities", new ListTag());
        t.putInt("DataVersion", SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        try {
            Files.createDirectories(folder());
            var file = folder().resolve(clean + ".nbt");
            for (int i = 2; Files.exists(file); i++) file = folder().resolve(clean + " " + i + ".nbt"); // never over another one
            NbtIo.writeCompressed(t, file.toFile());
            return file.getFileName().toString();
        } catch (IOException e) {
            Runo.LOG.warn("Could not save the plan", e);
            return null;
        }
    }

    private static ListTag ints(int... v) {
        var l = new ListTag();
        for (int i : v) l.add(IntTag.valueOf(i));
        return l;
    }

    /** Reads a file and gives it to the book. */
    static boolean send(Path f) {
        try {
            if (Files.size(f) > BIGGEST) return false;
            var t = NbtIo.readCompressed(f.toFile());
            var palette = new ArrayList<BlockState>();
            var states = t.contains("palettes", Tag.TAG_LIST) ? t.getList("palettes", Tag.TAG_LIST).getList(0) : t.getList("palette", Tag.TAG_COMPOUND);
            for (int i = 0; i < states.size(); i++) palette.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), states.getCompound(i)));
            var s = t.getList("size", Tag.TAG_INT);
            var blocks = t.getList("blocks", Tag.TAG_COMPOUND);
            if (blocks.isEmpty() || palette.isEmpty() || s.size() != 3) return false;
            var size = new BlockPos(s.getInt(0), s.getInt(1), s.getInt(2));
            var part = new BlockMap();
            boolean first = true;
            for (int i = 0; i < blocks.size(); i++) {
                var b = blocks.getCompound(i);
                var p = b.getList("pos", Tag.TAG_INT);
                int state = b.getInt("state");
                if (state < 0 || state >= palette.size()) return false;
                part.put(p.getInt(0), p.getInt(1), p.getInt(2), palette.get(state), false);
                if (part.size() < ToServer.Import.PART && i < blocks.size() - 1) continue;
                Net.toServer(new ToServer.Import(first, i == blocks.size() - 1, size, part));
                part = new BlockMap();
                first = false;
            }
            return true;
        } catch (Exception e) {
            Runo.LOG.warn("Could not read {}", f, e);
            return false;
        }
    }

    // ---- the model in the book

    private static final int MOST = 6_000;

    static void draw(GuiGraphics g, int x, int y, int room) {
        draw(g, x, y, room, ClientBook.plan, ClientBook.planSize, (float) (ClientBook.seconds * 18 % 360), at -> OverlayTexture.NO_OVERLAY);
    }

    /** @param lit how each place is tinted, as an entity that was hit is */
    static void draw(GuiGraphics g, int x, int y, int room, BlockMap plan, BlockPos size, float turn, java.util.function.LongToIntFunction lit) {
        double wide = Math.sqrt((double) size.getX() * size.getX() + (double) size.getZ() * size.getZ());
        float k = (float) (room / Math.max(wide, size.getY() * 0.9 + wide * 0.45));
        var mc = Minecraft.getInstance();
        var ps = g.pose();
        ps.pushPose();
        ps.translate(x, y, 250);
        ps.mulPoseMatrix(new Matrix4f().scaling(1, -1, 1)); // turned over as the game does with its items: the light still comes from above
        ps.scale(k, k, k);
        ps.mulPose(Axis.XP.rotationDegrees(28));
        ps.mulPose(Axis.YP.rotationDegrees(turn));
        ps.translate(-size.getX() / 2f, -size.getY() / 2f, -size.getZ() / 2f);
        Lighting.setupFor3DItems();
        var buffers = g.bufferSource();
        int skip = Math.max(1, plan.size() / MOST), i = 0;
        for (var e : plan.cells.long2ObjectEntrySet()) {
            var s = e.getValue();
            if (s.getRenderShape() != RenderShape.MODEL) continue;
            long at = e.getLongKey();
            if (buried(plan, at) || skip > 1 && i++ % skip != 0 && plan.size() > MOST * 4) continue;
            ps.pushPose();
            ps.translate(BlockPos.getX(at), BlockPos.getY(at), BlockPos.getZ(at));
            mc.getBlockRenderer().renderSingleBlock(s, ps, buffers, LightTexture.FULL_BRIGHT, lit.applyAsInt(at), ModelData.EMPTY, null);
            ps.popPose();
        }
        g.flush();
        ps.popPose();
    }

    private static boolean buried(BlockMap m, long at) {
        for (var d : net.minecraft.core.Direction.values()) {
            var s = m.get(BlockPos.offset(at, d));
            if (s == null || !s.canOcclude()) return false;
        }
        return true;
    }
}
