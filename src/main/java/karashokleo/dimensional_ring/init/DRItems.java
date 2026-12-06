package karashokleo.dimensional_ring.init;

import karashokleo.dimensional_ring.content.DRToolMenu;
import karashokleo.dimensional_ring.content.item.RingItem;
import karashokleo.dimensional_ring.content.item.ToolRingItem;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;

import java.util.List;

import static karashokleo.dimensional_ring.DimensionalRing.ID;
import static karashokleo.dimensional_ring.DimensionalRing.id;

public final class DRItems
{
    public static final RingItem SPACE_RING = new RingItem();
    public static final ToolRingItem MAGNET_RING = new ToolRingItem(DRToolMenu.Kind.MAGNET);
    public static final ToolRingItem SATURATION_RING = new ToolRingItem(DRToolMenu.Kind.FEEDER);
    public static final ToolRingItem TRANSFER_RING = new ToolRingItem(DRToolMenu.Kind.REFILLER);

    public static final List<Item> ALL = List.of(SPACE_RING, MAGNET_RING, SATURATION_RING, TRANSFER_RING);

    public static final ItemGroup GROUP = FabricItemGroup.builder()
        .icon(() -> new ItemStack(SPACE_RING))
        .displayName(Text.translatable("itemGroup." + ID))
        .entries((context, entries) -> ALL.forEach(entries::add))
        .build();

    private DRItems()
    {
    }

    public static void register()
    {
        Registry.register(Registries.ITEM, id("space_ring"), SPACE_RING);
        Registry.register(Registries.ITEM, id("magnet_ring"), MAGNET_RING);
        Registry.register(Registries.ITEM, id("saturation_ring"), SATURATION_RING);
        Registry.register(Registries.ITEM, id("transfer_ring"), TRANSFER_RING);
        Registry.register(Registries.ITEM_GROUP, id("group"), GROUP);
    }

    public static boolean isRing(Item item)
    {
        return item instanceof RingItem;
    }
}
