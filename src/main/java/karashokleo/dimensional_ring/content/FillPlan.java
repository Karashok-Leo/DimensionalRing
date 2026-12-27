package karashokleo.dimensional_ring.content;

import net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.item.PlayerInventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.CombinedStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.CraftingInventory;
import net.minecraft.inventory.RecipeInputInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.CraftingRecipe;
import net.minecraft.recipe.Ingredient;
import net.minecraft.recipe.ShapedRecipe;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.world.World;

import java.util.*;

import static karashokleo.dimensional_ring.content.DRStorageMenu.CRAFTING_SLOTS;
import static karashokleo.dimensional_ring.content.DRStorageMenu.CRAFTING_WIDTH;

public record FillPlan(ItemVariant[] assigned)
{
    private static final int MAX_MATRIX_ITEMS = CRAFTING_SLOTS * Item.DEFAULT_MAX_COUNT;

    public static boolean preview(CraftingRecipe recipe, DRStorageMenu menu, List<DRStorageMenu.Stock> stock)
    {
        var items = new LinkedHashMap<ItemVariant, DRStorageAccount.StoredItem>();
        for (var row : stock)
        {
            items.put(ItemVariant.of(row.item()), new DRStorageAccount.StoredItem(row.count(), row.addedAt(), row.updatedAt()));
        }
        var plan = create(recipe, menu.owner().getInventory(), menu.matrix(), items);
        return plan != null && plan.validate(recipe, menu.owner().getWorld());
    }

    public static FillPlan create(CraftingRecipe recipe, PlayerInventory inv, RecipeInputInventory matrix, Map<ItemVariant, DRStorageAccount.StoredItem> items)
    {
        List<Ingredient> ingredients = recipe.getIngredients();
        int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : CRAFTING_WIDTH;
        if (ingredients.isEmpty() || ingredients.size() > CRAFTING_SLOTS || width < 1 || width > CRAFTING_WIDTH || !recipe.fits(CRAFTING_WIDTH, CRAFTING_WIDTH))
        {
            return null;
        }
        var needs = new Ingredient[CRAFTING_SLOTS];
        for (int i = 0; i < ingredients.size(); i++)
        {
            if (!ingredients.get(i).isEmpty())
            {
                needs[i / width * CRAFTING_WIDTH + i % width] = ingredients.get(i);
            }
        }
        Map<ItemVariant, Integer> quantities = new LinkedHashMap<>();
        for (var stack : matrix.getInputStacks())
        {
            var stored = items.get(ItemVariant.of(stack));
            if (stored != null && stored.count() > Long.MAX_VALUE - MAX_MATRIX_ITEMS)
            {
                return null;
            }
            include(quantities, stack);
        }
        for (var stack : inv.main)
        {
            include(quantities, stack);
        }
        items.forEach((key, item) -> quantities.merge(key, (int) Math.min(item.count(), CRAFTING_SLOTS), Integer::sum));
        var units = new ArrayList<ItemStack>();
        var keys = new ArrayList<ItemVariant>();
        quantities.forEach((key, n) ->
        {
            ItemStack sample = key.toStack();
            if (Arrays.stream(needs).anyMatch(need -> need != null && need.test(sample)))
            {
                for (int i = 0; i < Math.min(n, CRAFTING_SLOTS); i++)
                {
                    units.add(sample);
                    keys.add(key);
                }
            }
        });
        int[] uses = new int[units.size()];
        Arrays.fill(uses, -1);
        for (int i = 0; i < needs.length; i++)
        {
            if (needs[i] != null && !assign(i, needs, units, uses, new BitSet()))
            {
                return null;
            }
        }
        var assigned = new ItemVariant[CRAFTING_SLOTS];
        for (int i = 0; i < uses.length; i++)
        {
            if (uses[i] >= 0)
            {
                assigned[uses[i]] = keys.get(i);
            }
        }
        return new FillPlan(assigned);
    }

    private static void include(Map<ItemVariant, Integer> supplies, ItemStack stack)
    {
        if (!stack.isEmpty())
        {
            supplies.merge(ItemVariant.of(stack), stack.getCount(), Integer::sum);
        }
    }

    private static boolean assign(int slot, Ingredient[] needs, List<ItemStack> units, int[] uses, BitSet visited)
    {
        for (int i = 0; i < uses.length; i++)
        {
            if (visited.get(i) || !needs[slot].test(units.get(i)))
            {
                continue;
            }
            visited.set(i);
            if (uses[i] < 0 || assign(uses[i], needs, units, uses, visited))
            {
                uses[i] = slot;
                return true;
            }
        }
        return false;
    }

    public boolean validate(CraftingRecipe recipe, World world)
    {
        var ghostMenu = new ScreenHandler(null, 0)
        {
            @Override
            public boolean canUse(PlayerEntity p)
            {
                return false;
            }

            @Override
            public ItemStack quickMove(PlayerEntity p, int i)
            {
                return ItemStack.EMPTY;
            }
        };
        var ghost = new CraftingInventory(ghostMenu, CRAFTING_WIDTH, CRAFTING_WIDTH);
        for (int i = 0; i < assigned.length; i++)
        {
            if (assigned[i] != null)
            {
                ghost.setStack(i, assigned[i].toStack());
            }
        }
        return recipe.matches(ghost, world);
    }

    public boolean apply(Storage<ItemVariant> storage, PlayerInventory inv, RecipeInputInventory matrix)
    {
        var grid = InventoryStorage.of(matrix, null);
        var main = new CombinedStorage<>(PlayerInventoryStorage.of(inv).getSlots().subList(0, PlayerInventory.MAIN_SIZE));
        try (var tx = Transaction.openOuter())
        {
            for (var slot : grid.nonEmptyViews())
            {
                var key = slot.getResource();
                long amount = slot.getAmount();
                if (storage.insert(key, amount, tx) != amount || slot.extract(key, amount, tx) != amount)
                {
                    return false;
                }
            }
            for (int i = 0; i < assigned.length; i++)
            {
                var key = assigned[i];
                if (key == null)
                {
                    continue;
                }
                if (main.extract(key, 1, tx) != 1 && storage.extract(key, 1, tx) != 1)
                {
                    return false;
                }
                if (grid.getSlot(i).insert(key, 1, tx) != 1)
                {
                    return false;
                }
            }
            tx.commit();
            return true;
        }
    }
}
