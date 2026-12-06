package karashokleo.dimensional_ring.content;

import dev.emi.trinkets.api.TrinketsApi;
import karashokleo.dimensional_ring.content.DRStorageAccount.Destination;
import karashokleo.dimensional_ring.init.DRItems;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

public final class DRStorageTools
{
    private DRStorageTools()
    {
    }

    public static void attract(DRStorageData d, DRStorageAccount a, ServerPlayerEntity p)
    {
        var magnet = a.magnet();
        int range = magnet.range();
        if (range == 0)
        {
            return;
        }
        var scan = p.getBoundingBox().expand(range);
        for (var drop : p.getWorld().getEntitiesByClass(ItemEntity.class, scan, e -> e.isAlive() && !e.cannotPickup() && (e.getOwner() == null || e.getOwner() == p)))
        {
            var stack = drop.getStack();
            if (stack.isEmpty() || drop.squaredDistanceTo(p) > range * range)
            {
                continue;
            }
            var destination = magnet.destinationFor(ItemVariant.of(stack));
            if (destination == null || !movePickup(d, a, p, stack, destination))
            {
                continue;
            }
            if (stack.isEmpty())
            {
                drop.discard();
            } else
            {
                drop.setStack(stack.copy());
            }
        }
    }

    public static boolean routeContactPickup(ServerPlayerEntity p, ItemStack stack)
    {
        if (!p.isAlive() || stack.isEmpty() || p.isSpectator() || !TrinketsApi.getTrinketComponent(p).map(c -> c.isEquipped(DRItems.MAGNET_RING::enabled)).orElse(false))
        {
            return false;
        }
        var d = DRStorageData.get(p.getServer());
        var a = d.account(p.getUuid());
        var magnet = a.magnet();
        if (magnet.range() != 0)
        {
            return false;
        }
        var destination = magnet.destinationFor(ItemVariant.of(stack));
        return destination != null && destination != Destination.INVENTORY_ONLY && movePickup(d, a, p, stack, destination);
    }

    private static boolean movePickup(DRStorageData d, DRStorageAccount a, ServerPlayerEntity p, ItemStack stack, Destination destination)
    {
        int before = stack.getCount();
        if (destination == Destination.INVENTORY_ONLY || destination == Destination.INVENTORY_FIRST)
        {
            insert(p.getInventory(), stack);
        }
        if (destination != Destination.INVENTORY_ONLY)
        {
            stack.decrement((int) d.store(a, stack, stack.getCount()));
        }
        if (destination == Destination.STORAGE_FIRST && !stack.isEmpty())
        {
            insert(p.getInventory(), stack);
        }
        return before != stack.getCount();
    }

    public static void feed(DRStorageData d, DRStorageAccount a, ServerPlayerEntity p)
    {
        if (p.isCreative() || p.isUsingItem())
        {
            return;
        }
        var feeder = a.feeder();
        var hunger = p.getHungerManager();
        int missing = 20 - hunger.getFoodLevel();
        for (var key : feeder.foods().values())
        {
            var food = key.getItem().getFoodComponent();
            if (food == null)
            {
                continue;
            }
            boolean ready = switch (feeder.mode())
            {
                case EXACT -> missing > 0 && missing >= food.getHunger();
                case ANY_MISSING -> missing > 0;
                case LOW_HUNGER -> hunger.getFoodLevel() <= 12;
                case SATURATION -> hunger.getSaturationLevel() < 2 || missing > 0;
            };
            if (ready && d.take(a, key, 1) == 1)
            {
                ItemStack remains = key.toStack().finishUsing(p.getWorld(), p);
                if (!remains.isEmpty())
                {
                    p.getInventory().offerOrDrop(remains);
                }
                return;
            }
        }
    }

    public static void refill(DRStorageData d, DRStorageAccount a, ServerPlayerEntity p)
    {
        var inv = p.getInventory();
        var refill = a.refill();
        for (var entry : refill.template().int2ObjectEntrySet())
        {
            int i = entry.getIntKey();
            var t = entry.getValue();
            if (DRItems.isRing(t.key().getItem()))
            {
                continue;
            }
            boolean armor = i >= PlayerInventory.MAIN_SIZE && i < PlayerInventory.OFF_HAND_SLOT;
            var stack = inv.getStack(i);
            boolean matches = t.key().matches(stack);
            if (p.isUsingItem() && (i == inv.selectedSlot || i == PlayerInventory.OFF_HAND_SLOT))
            {
                continue;
            }
            if (!stack.isEmpty() && !matches)
            {
                if (!refill.isRemoveExtras() || a.count(t.key()) == 0 || DRItems.isRing(stack.getItem()) || armor)
                {
                    continue;
                }
                stack.decrement((int) d.store(a, stack, stack.getCount()));
                if (!stack.isEmpty())
                {
                    continue;
                }
            }
            if (armor && !fitsArmor(t.key().toStack(), i))
            {
                continue;
            }
            int present = matches ? stack.getCount() : 0;
            if (present > t.count() && refill.isRemoveExtras())
            {
                stack.decrement((int) d.store(a, stack, present - t.count()));
            }
            if (present < t.count())
            {
                int n = (int) d.take(a, t.key(), t.count() - present);
                if (n > 0)
                {
                    inv.setStack(i, t.key().toStack(present + n));
                }
            }
        }
    }

    public static boolean fitsArmor(ItemStack stack, int index)
    {
        var slot = LivingEntity.getPreferredEquipmentSlot(stack);
        return slot.getType() == EquipmentSlot.Type.ARMOR && slot.getEntitySlotId() == index - PlayerInventory.MAIN_SIZE;
    }

    // Creative inventory insertion discards overflow.
    public static void insert(PlayerInventory inv, ItemStack stack)
    {
        for (int i = 0; i < inv.main.size() && !stack.isEmpty(); i++)
        {
            var old = inv.getStack(i);
            if (old.isEmpty() || !ItemStack.canCombine(old, stack))
            {
                continue;
            }
            int n = Math.min(old.getMaxCount() - old.getCount(), stack.getCount());
            if (n > 0)
            {
                old.increment(n);
                stack.decrement(n);
            }
        }
        for (int i = 0; i < inv.main.size() && !stack.isEmpty(); i++)
        {
            if (inv.getStack(i).isEmpty())
            {
                inv.setStack(i, stack.split(stack.getMaxCount()));
            }
        }
        inv.markDirty();
    }
}
