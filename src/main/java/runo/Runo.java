package runo;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;
import runo.net.Net;
import runo.registry.ModRegistry;

/** Runo: a grimoire that reshapes the land and pays for every block it moves. */
@Mod(Runo.ID)
public final class Runo {
    public static final String ID = "runo";
    public static final Logger LOG = LogUtils.getLogger();

    @SuppressWarnings("removal")
    public Runo() {
        ModRegistry.register(FMLJavaModLoadingContext.get().getModEventBus());
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, Config.SERVER_SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, Config.CLIENT_SPEC);
        Net.register();
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(ID, path);
    }
}
