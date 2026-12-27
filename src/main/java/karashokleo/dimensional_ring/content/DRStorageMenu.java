package karashokleo.dimensional_ring.content;

import com.google.common.collect.BiMap;
import com.google.common.collect.HashBiMap;
import karashokleo.dimensional_ring.DimensionalRing;
import karashokleo.dimensional_ring.compat.PolymorphSupport;
import karashokleo.dimensional_ring.init.DRNetwork;
import karashokleo.dimensional_ring.init.DRScreenHandlers;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.CraftingInventory;
import net.minecraft.inventory.CraftingResultInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.RecipeInputInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.CraftingRecipe;
import net.minecraft.recipe.RecipeType;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.CraftingResultSlot;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.ArrayList;

public final class DRStorageMenu extends ScreenHandler
{
    public static final int CRAFTING_WIDTH = 3;
    public static final int CRAFTING_SLOTS = CRAFTING_WIDTH * CRAFTING_WIDTH;
    public static final int RESULT = 0;
    public static final int CRAFTING = RESULT + 1;
    public static final int BACKPACK = CRAFTING + CRAFTING_SLOTS;
    public static final int END = BACKPACK + PlayerInventory.MAIN_SIZE;
    public static final int HOTBAR = END - PlayerInventory.getHotbarSize();

    public enum Action
    {
        TAKE, DEPOSIT, QUICK_TAKE, HOTBAR_TAKE, CLONE, DROP
    }

    private final PlayerEntity owner;
    private final DRStorageData data;
    private final DRStorageAccount account;
    private final RecipeInputInventory matrix = new CraftingInventory(this, CRAFTING_WIDTH, CRAFTING_WIDTH);
    private final CraftingResultInventory output = new CraftingResultInventory();
    private final BiMap<ItemVariant, Integer> ids = HashBiMap.create();
    private int nextId = 1;
    private long sentRevision = Long.MIN_VALUE;
    private boolean changing;
    private boolean closed;
    private CraftingRecipe currentRecipe;

    public record Stock(int id, ItemStack item, long count, long addedAt, long updatedAt)
    {
    }

    public DRStorageMenu(int syncId, PlayerInventory inv)
    {
        super(DRScreenHandlers.MENU, syncId);
        owner = inv.player;
        data = owner instanceof ServerPlayerEntity s ? DRStorageData.get(s.getServer()) : null;
        account = data == null ? null : data.account(owner.getUuid());
        addSlot(new CraftingResultSlot(owner, matrix, output, RESULT, 0, 0)
        {
            @Override
            public void onTakeItem(PlayerEntity player, ItemStack stack)
            {
                if (data == null || currentRecipe == null)
                {
                    super.onTakeItem(player, stack);
                    return;
                }
                onCrafted(stack);
                var remaining = currentRecipe.getRemainder(matrix);
                changing = true;
                try
                {
                    for (int i = 0; i < matrix.size(); i++)
                    {
                        if (!matrix.getStack(i).isEmpty())
                        {
                            matrix.removeStack(i, 1);
                        }
                        var rest = remaining.get(i);
                        if (rest.isEmpty())
                        {
                            continue;
                        }
                        var input = matrix.getStack(i);
                        if (input.isEmpty())
                        {
                            matrix.setStack(i, rest);
                        } else if (ItemStack.canCombine(input, rest) && input.getCount() + rest.getCount() <= input.getMaxCount())
                        {
                            input.increment(rest.getCount());
                        } else
                        {
                            player.getInventory().offerOrDrop(rest);
                        }
                    }
                } finally
                {
                    changing = false;
                }
                onContentChanged(matrix);
            }
        });
        for (int i = 0; i < matrix.size(); i++)
        {
            addSlot(new Slot(matrix, i, 0, 0));
        }
        for (int i = PlayerInventory.getHotbarSize(); i < PlayerInventory.MAIN_SIZE; i++)
        {
            addSlot(new Slot(inv, i, 0, 0));
        }
        for (int i = 0; i < PlayerInventory.getHotbarSize(); i++)
        {
            addSlot(new Slot(inv, i, 0, 0));
        }
    }

    public RecipeInputInventory matrix()
    {
        return matrix;
    }

    public PlayerEntity owner()
    {
        return owner;
    }

    @Override
    public boolean canUse(PlayerEntity p)
    {
        return !closed && p == owner && (!(p instanceof ServerPlayerEntity s) || DimensionalRing.canAccessStorage(s));
    }

    @Override
    public void onContentChanged(Inventory inventory)
    {
        if (changing || closed || !(owner instanceof ServerPlayerEntity player))
        {
            return;
        }
        var world = owner.getWorld();
        var selection = PolymorphSupport.findRecipe(matrix, player);
        ItemStack result = ItemStack.EMPTY;
        currentRecipe = null;
        if (selection.isPresent())
        {
            var recipe = selection.get();
            if (output.shouldCraftRecipe(world, player, recipe) && recipe.getType() == RecipeType.CRAFTING)
            {
                result = recipe.craft(matrix, world.getRegistryManager());
            }
            if (!result.isItemEnabled(world.getEnabledFeatures()))
            {
                result = ItemStack.EMPTY;
            }
            if (!result.isEmpty())
            {
                currentRecipe = recipe;
            }
        }
        output.setStack(0, result);
        sendContentUpdates();
    }

    @Override
    public void onSlotClick(int slot, int b, SlotActionType type, PlayerEntity p)
    {
        if (!canUse(p))
        {
            return;
        }
        super.onSlotClick(slot, b, type, p);
    }

    @Override
    public ItemStack quickMove(PlayerEntity player, int index)
    {
        if (data == null || !canUse(player))
        {
            return ItemStack.EMPTY;
        }
        Slot slot = slots.get(index);
        if (!slot.hasStack() || !slot.canTakeItems(player))
        {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getStack();
        ItemStack old = stack.copy();
        if (index == RESULT)
        {
            if (!insertItem(stack, BACKPACK, END, true))
            {
                return ItemStack.EMPTY;
            }
            slot.onQuickTransfer(stack, old);
        } else
        {
            long n = data.store(account, stack, stack.getCount());
            if (n == 0)
            {
                return ItemStack.EMPTY;
            }
            stack.decrement((int) n);
        }
        if (stack.isEmpty())
        {
            slot.setStack(ItemStack.EMPTY);
        } else
        {
            slot.markDirty();
        }
        slot.onTakeItem(player, stack);
        if (index == RESULT && !stack.isEmpty())
        {
            player.dropItem(stack, false);
        }
        return old;
    }

    @Override
    public void onClosed(PlayerEntity player)
    {
        if (closed)
        {
            return;
        }
        closed = true;
        super.onClosed(player);
        if (data != null)
        {
            for (int i = 0; i < matrix.size(); i++)
            {
                ItemStack stack = matrix.removeStack(i);
                stack.decrement((int) data.store(account, stack, stack.getCount()));
                if (!stack.isEmpty())
                {
                    player.getInventory().offerOrDrop(stack);
                }
            }
        }
    }

    @Override
    public void sendContentUpdates()
    {
        // 客户端额外的展示槽没有对应的原版同步记录。
        if (!(owner instanceof ServerPlayerEntity p))
        {
            return;
        }
        super.sendContentUpdates();
        if (!closed && p.currentScreenHandler == this && account.revision() != sentRevision)
        {
            sentRevision = account.revision();
            var items = account.items();
            ids.keySet().retainAll(items.keySet());
            var rows = new ArrayList<Stock>(items.size());
            items.forEach((key, item) ->
            {
                int id = ids.computeIfAbsent(key, k -> nextId++);
                rows.add(new Stock(id, key.toStack(), item.count(), item.addedAt(), item.updatedAt()));
            });
            DRNetwork.sendStock(p, this, rows, account);
        }
    }

    public void interact(int id, Action action, int button, ServerPlayerEntity player)
    {
        if (!canUse(player))
        {
            return;
        }
        var cursor = getCursorStack();
        if (action == Action.DEPOSIT)
        {
            if (cursor.isEmpty() || (button != 0 && button != 1))
            {
                return;
            }
            cursor.decrement((int) data.store(account, cursor, button == 0 ? cursor.getCount() : 1));
            if (cursor.isEmpty())
            {
                setCursorStack(ItemStack.EMPTY);
            }
        } else
        {
            var key = ids.inverse().get(id);
            long count = key == null ? 0 : account.count(key);
            if (!cursor.isEmpty() || count == 0)
            {
                return;
            }
            int max = key.getItem().getMaxCount();
            int available = (int) Math.min(max, count);
            switch (action)
            {
                case TAKE ->
                {
                    int amount = switch (button)
                    {
                        case 0 -> available;
                        case 1 -> (available + 1) / 2;
                        case 2 -> 1;
                        default -> 0;
                    };
                    if (amount == 0)
                    {
                        return;
                    }
                    int moved = (int) data.take(account, key, amount);
                    setCursorStack(key.toStack(moved));
                }
                case QUICK_TAKE ->
                {
                    var stack = key.toStack(available);
                    DRStorageTools.insert(player.getInventory(), stack);
                    data.take(account, key, available - stack.getCount());
                }
                case HOTBAR_TAKE ->
                {
                    if (!PlayerInventory.isValidHotbarIndex(button) && button != PlayerInventory.OFF_HAND_SLOT)
                    {
                        return;
                    }
                    var inventory = player.getInventory();
                    var held = inventory.getStack(button);
                    if (!held.isEmpty() && !key.matches(held))
                    {
                        return;
                    }
                    int moved = (int) data.take(account, key, max - held.getCount());
                    if (moved == 0)
                    {
                        return;
                    }
                    if (held.isEmpty())
                    {
                        inventory.setStack(button, key.toStack(moved));
                    } else
                    {
                        held.increment(moved);
                    }
                }
                case CLONE ->
                {
                    if (!player.isCreative())
                    {
                        return;
                    }
                    setCursorStack(key.toStack(max));
                }
                case DROP ->
                {
                    if (button != 0 && button != 1)
                    {
                        return;
                    }
                    int moved = (int) data.take(account, key, button == 0 ? 1 : available);
                    if (moved != 0)
                    {
                        player.dropItem(key.toStack(moved), true);
                    }
                }
            }
        }
        sendContentUpdates();
        updateToClient();
    }

    public void fill(Identifier id, ServerPlayerEntity p)
    {
        if (!canUse(p))
        {
            return;
        }
        var recipe = p.getWorld().getRecipeManager().get(id).orElse(null);
        if (!(recipe instanceof CraftingRecipe crafting))
        {
            return;
        }
        FillPlan plan = FillPlan.create(crafting, p.getInventory(), matrix, account.items());
        if (plan == null || !plan.validate(crafting, p.getWorld()))
        {
            p.sendMessage(DimensionalRing.text("missing"), true);
            return;
        }
        changing = true;
        try
        {
            plan.apply(data, account, p.getInventory(), matrix);
        } finally
        {
            changing = false;
        }
        PolymorphSupport.selectRecipe(p, crafting);
        onContentChanged(matrix);
        updateToClient();
    }
}
