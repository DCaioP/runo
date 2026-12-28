package telurica.compat;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.ArrayList;
import java.util.List;

/** Every place a player can carry a grimoire in: the inventory, the other hand, the mouse pointer, and Curios slots. */
public final class Carried {
    private static final boolean CURIOS = ModList.get().isLoaded("curios");

    private Carried() {}

    public static List<ItemStack> all(Player p) {
        var l = new ArrayList<ItemStack>(48);
        l.add(p.getOffhandItem());
        l.addAll(p.getInventory().items);
        if (!p.containerMenu.getCarried().isEmpty()) l.add(p.containerMenu.getCarried()); // held by the pointer is still held
        if (CURIOS) InCurios.add(p, l);
        return l;
    }

    private static final class InCurios {
        static void add(Player p, List<ItemStack> l) {
            CuriosApi.getCuriosInventory(p).ifPresent(c -> {
                var h = c.getEquippedCurios();
                for (int i = 0; i < h.getSlots(); i++) if (!h.getStackInSlot(i).isEmpty()) l.add(h.getStackInSlot(i));
            });
        }
    }
}
