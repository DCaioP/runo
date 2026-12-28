package telurica;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;
import telurica.net.Net;
import telurica.registry.ModRegistry;

/** Telúrica: a grimoire that reshapes the land and pays for every block it moves. */
@Mod(Telurica.ID)
public final class Telurica {
    public static final String ID = "telurica";
    public static final Logger LOG = LogUtils.getLogger();

    @SuppressWarnings("removal")
    public Telurica() {
        ModRegistry.register(FMLJavaModLoadingContext.get().getModEventBus());
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, Config.SERVER_SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, Config.CLIENT_SPEC);
        Net.register();
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(ID, path);
    }
}
