package karashokleo.dimensional_ring.client;

import karashokleo.dimensional_ring.content.DRStorageMenu;
import net.minecraft.registry.Registries;

import java.util.Comparator;

public enum DRStorageSort
{
    NAME(1), COUNT(10), ID(11), FIRST_STORED(2), LAST_CHANGE(12);

    private static final DRStorageSort[] MODES = values();
    public final int icon;

    private DRStorageSort(int icon)
    {
        this.icon = icon;
    }

    public static DRStorageSort fromIndex(int index)
    {
        return MODES[Math.floorMod(index, MODES.length)];
    }

    public DRStorageSort next()
    {
        return fromIndex(ordinal() + 1);
    }

    public Comparator<DRStorageMenu.Stock> order(Comparator<DRStorageMenu.Stock> byName)
    {
        Comparator<DRStorageMenu.Stock> byId = Comparator.comparing(row -> Registries.ITEM.getId(row.item().getItem()));
        return switch (this)
        {
            case NAME -> byName.thenComparing(byId);
            case COUNT -> Comparator.comparingLong(DRStorageMenu.Stock::count).reversed().thenComparing(byName);
            case ID -> byId.thenComparing(byName);
            case FIRST_STORED -> Comparator.comparingLong(DRStorageMenu.Stock::addedAt).reversed().thenComparing(byName);
            case LAST_CHANGE -> Comparator.comparingLong(DRStorageMenu.Stock::updatedAt).reversed().thenComparing(byName);
        };
    }
}
