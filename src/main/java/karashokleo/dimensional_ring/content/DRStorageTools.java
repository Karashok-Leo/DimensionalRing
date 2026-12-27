package karashokleo.dimensional_ring.content;

import dev.emi.trinkets.api.TrinketsApi;
import karashokleo.dimensional_ring.api.MagnetPickupCallback;
import karashokleo.dimensional_ring.init.DRItems;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.item.PlayerInventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

import static karashokleo.dimensional_ring.content.DRStorageAccount.Destination.*;

public final class DRStorageTools
{
    private DRStorageTools()
    {
    }

    public static void attract(DRStorageAccount account, ServerPlayerEntity p)
    {
        int range = account.magnet().range();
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
            if (!movePickup(account, p, stack, false))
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
        var account = DRStorageData.getAccount(p);
        return account.magnet().range() == 0 && movePickup(account, p, stack, true);
    }

    private static boolean movePickup(DRStorageAccount account, ServerPlayerEntity player, ItemStack stack, boolean contact)
    {
        ItemVariant originalKey = ItemVariant.of(stack);
        var destination = account.magnet().destinationFor(originalKey);
        if (destination == null)
        {
            return false;
        }

        ItemStack output = MagnetPickupCallback.EVENT.invoker().onPickup(player, stack);
        if (output.isEmpty())
        {
            stack.setCount(0);
            return true;
        }
        boolean converted = !ItemStack.areEqual(stack, output);
        if (!converted && contact && destination == INVENTORY_ONLY)
        {
            return false;
        }

        ItemVariant key = converted ? ItemVariant.of(output) : originalKey;
        int before = stack.getCount();
        long remaining = output.getCount();
        try (var tx = Transaction.openOuter())
        {
            if (destination == INVENTORY_ONLY || destination == INVENTORY_FIRST)
            {
                remaining -= insertMain(player.getInventory(), key, remaining, tx);
            }
            if (destination != INVENTORY_ONLY && remaining > 0)
            {
                remaining -= account.insert(key, remaining, tx);
            }
            if (destination == STORAGE_FIRST && remaining > 0)
            {
                remaining -= insertMain(player.getInventory(), key, remaining, tx);
            }
            // 转换可能改变物品种类或数量，产物必须整组存入。
            if (converted && remaining > 0)
            {
                return false;
            }
            tx.commit();
        }
        stack.setCount((int) remaining);
        return before != remaining;
    }

    public static void feed(DRStorageAccount a, ServerPlayerEntity p)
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
            if (!ready)
            {
                continue;
            }
            try (var tx = Transaction.openOuter())
            {
                if (a.extract(key, 1, tx) != 1)
                {
                    continue;
                }
                tx.commit();
            }
            ItemStack remains = key.toStack().finishUsing(p.getWorld(), p);
            if (!remains.isEmpty())
            {
                p.getInventory().offerOrDrop(remains);
            }
            return;
        }
    }

    public static void refill(DRStorageAccount a, ServerPlayerEntity p)
    {
        var inv = p.getInventory();
        var inventory = PlayerInventoryStorage.of(inv);
        var refill = a.refill();
        try (var tx = Transaction.openOuter())
        {
            for (var entry : refill.template().int2ObjectEntrySet())
            {
                int i = entry.getIntKey();
                var target = entry.getValue();
                if (DRItems.isRing(target.key().getItem()) || p.isUsingItem() && (i == inv.selectedSlot || i == PlayerInventory.OFF_HAND_SLOT))
                {
                    continue;
                }
                boolean armor = i >= PlayerInventory.MAIN_SIZE && i < PlayerInventory.OFF_HAND_SLOT;
                if (armor && !fitsArmor(target.key().toStack(), i))
                {
                    continue;
                }
                var slot = inventory.getSlot(i);
                var current = slot.getResource();
                if (!current.isBlank() && !target.key().equals(current))
                {
                    if (!refill.isRemoveExtras() || a.count(target.key()) == 0 || DRItems.isRing(current.getItem()) || armor)
                    {
                        continue;
                    }
                    StorageUtil.move(slot, a, key -> true, slot.getAmount(), tx);
                    if (!slot.isResourceBlank())
                    {
                        continue;
                    }
                }
                long present = slot.getAmount();
                if (present > target.count() && refill.isRemoveExtras())
                {
                    StorageUtil.move(slot, a, key -> true, present - target.count(), tx);
                } else if (present < target.count())
                {
                    long moved = a.extract(target.key(), target.count() - present, tx);
                    if (moved > 0 && slot.insert(target.key(), moved, tx) != moved)
                    {
                        return;
                    }
                }
            }
            tx.commit();
        }
    }

    public static boolean fitsArmor(ItemStack stack, int index)
    {
        var slot = LivingEntity.getPreferredEquipmentSlot(stack);
        return slot.getType() == EquipmentSlot.Type.ARMOR && slot.getEntitySlotId() == index - PlayerInventory.MAIN_SIZE;
    }

    // 创造模式下也要保留主背包装不下的物品。
    protected static long insertMain(PlayerInventory inv, ItemVariant key, long amount, TransactionContext tx)
    {
        var slots = PlayerInventoryStorage.of(inv).getSlots().subList(0, PlayerInventory.MAIN_SIZE);
        return StorageUtil.insertStacking(slots, key, amount, tx);
    }
}
