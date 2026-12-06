package karashokleo.dimensional_ring.init;

import karashokleo.dimensional_ring.content.DRStorageMenu;
import karashokleo.dimensional_ring.content.DRToolMenu;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.screen.*;
import net.minecraft.screen.slot.Slot;

import static karashokleo.dimensional_ring.DimensionalRing.id;

public final class DRScreenHandlers
{
    public static final ScreenHandlerType<DRStorageMenu> MENU = new ScreenHandlerType<>(DRStorageMenu::new, FeatureFlags.VANILLA_FEATURES);

    public static final ScreenHandlerType<DRToolMenu> TOOL_MENU = new ExtendedScreenHandlerType<>(DRToolMenu::new);

    private DRScreenHandlers()
    {
    }

    public static void register()
    {
        Registry.register(Registries.SCREEN_HANDLER, id("ring"), MENU);
        Registry.register(Registries.SCREEN_HANDLER, id("tool"), TOOL_MENU);
    }

    public static boolean container(ScreenHandler m)
    {
        return m instanceof GenericContainerScreenHandler || m instanceof ShulkerBoxScreenHandler || m instanceof HopperScreenHandler || m instanceof Generic3x3ContainerScreenHandler || m instanceof HorseScreenHandler;
    }

    public static boolean storageSlot(ScreenHandler m, Slot slot)
    {
        return !(m instanceof HorseScreenHandler) || (slot.getIndex() >= 2 && slot.getClass() == Slot.class);
    }
}
