package karashokleo.dimensional_ring.client;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;

import java.util.function.IntFunction;

public final class DRStorageSlot extends Slot
{
    private static final SimpleInventory EMPTY = new SimpleInventory(0);
    private final IntFunction<ItemStack> stackAt;

    public DRStorageSlot(DRStorageLayout layout, int cell, IntFunction<ItemStack> stackAt)
    {
        super(EMPTY, cell, layout.cellX(cell) + 1, layout.cellY(cell) + 1);
        this.stackAt = stackAt;
    }

    @Override
    public ItemStack getStack()
    {
        return stackAt.apply(getIndex());
    }

    @Override
    public boolean canInsert(ItemStack stack)
    {
        return false;
    }

    @Override
    public boolean canTakeItems(PlayerEntity player)
    {
        return false;
    }

    @Override
    public void setStackNoCallbacks(ItemStack stack)
    {
    }

    @Override
    public boolean canBeHighlighted()
    {
        return false;
    }
}
