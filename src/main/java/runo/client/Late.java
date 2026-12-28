package runo.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

/** Builders that are used again: a builder never gives its memory back. */
final class Late {
    private static final int PER = 9;

    /** One for everybody: a builder never gives its memory back, so a new one for each picture would eat the computer's. */
    private static final BufferBuilder BUILDER = new BufferBuilder(16 * 1024);

    private Late() {}

    /** Draws quads of {@code x y z u v r g b a} with whatever shader and texture are set. */
    static void upload(float[] v, int n, float alpha) {
        begin(BUILDER);
        for (int i = 0; i < n; i += PER) BUILDER.vertex(v[i], v[i + 1], v[i + 2]).uv(v[i + 3], v[i + 4]).color(v[i + 5], v[i + 6], v[i + 7], v[i + 8] * alpha).endVertex();
        BufferUploader.drawWithShader(BUILDER.end());
    }

    /** Also when something went wrong half way through the last time. */
    static void begin(BufferBuilder b) {
        if (b.building()) {
            var left = b.endOrDiscardIfEmpty();
            if (left != null) left.release();
        }
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }
}
