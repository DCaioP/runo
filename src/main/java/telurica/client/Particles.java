package telurica.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import org.jetbrains.annotations.NotNull;

/** Sparks of telurite, and letters nobody reads any more. */
final class Particles extends TextureSheetParticle {
    private final SpriteSet sprites;
    private final boolean spark;

    private Particles(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites, boolean spark) {
        super(level, x, y, z, vx, vy, vz);
        this.sprites = sprites;
        this.spark = spark;
        xd = vx + (random.nextFloat() - 0.5) * 0.01;
        yd = vy + (spark ? random.nextFloat() * 0.01 : 0);
        zd = vz + (random.nextFloat() - 0.5) * 0.01;
        hasPhysics = false;
        friction = spark ? 0.95f : 1;
        lifetime = spark ? 16 + random.nextInt(14) : 18 + random.nextInt(8);
        quadSize = spark ? 0.05f + random.nextFloat() * 0.05f : 0.09f + random.nextFloat() * 0.05f;
        roll = oRoll = spark ? 0 : (random.nextFloat() - 0.5f) * 0.8f;
        if (spark) setSpriteFromAge(sprites);
        else pickSprite(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (spark) setSpriteFromAge(sprites);
        else alpha = Math.min(1, (lifetime - age) / 8f);
    }

    @Override
    protected int getLightColor(float partial) {
        return 0xF000F0;
    }

    @Override
    public @NotNull ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    static ParticleProvider<SimpleParticleType> of(SpriteSet s, boolean spark) {
        return (type, level, x, y, z, vx, vy, vz) -> new Particles(level, x, y, z, vx, vy, vz, s, spark);
    }
}
