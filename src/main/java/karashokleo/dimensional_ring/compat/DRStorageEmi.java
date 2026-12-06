package karashokleo.dimensional_ring.compat;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiPlayerInventory;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.recipe.handler.EmiCraftContext;
import dev.emi.emi.api.recipe.handler.EmiRecipeHandler;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.EmiStackInteraction;
import karashokleo.dimensional_ring.client.DRStorageScreen;
import karashokleo.dimensional_ring.content.DRStorageMenu;
import karashokleo.dimensional_ring.init.DRScreenHandlers;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.recipe.CraftingRecipe;

import java.util.ArrayList;

public final class DRStorageEmi implements EmiPlugin
{
    @Override
    public void register(EmiRegistry registry)
    {
        RecipeViewerSupport.registerSearch("emi", EmiApi::setSearchText);
        registry.addDragDropHandler(
            DRStorageScreen.class,
            (screen, ingredient, x, y) ->
            {
                if (!screen.isOverSearch(x, y))
                {
                    return false;
                }
                var choices = ingredient.getEmiStacks();
                if (choices.size() != 1 || choices.get(0).getItemStack().isEmpty())
                {
                    return false;
                }
                screen.filterFromViewer(choices.get(0).getItemStack());
                return true;
            }
        );
        registry.addRecipeHandler(DRScreenHandlers.MENU, new Handler());
        registry.addStackProvider(
            DRStorageScreen.class,
            (screen, x, y) ->
            {
                var stack = screen.ringIngredientAt(x, y);
                return stack.isEmpty() ? EmiStackInteraction.EMPTY : new EmiStackInteraction(EmiStack.of(stack), null, false);
            }
        );
    }

    private static final class Handler implements EmiRecipeHandler<DRStorageMenu>
    {
        @Override
        public EmiPlayerInventory getInventory(HandledScreen<DRStorageMenu> screen)
        {
            var items = new ArrayList<EmiStack>();
            for (var row : ((DRStorageScreen) screen).stock())
            {
                items.add(EmiStack.of(row.item(), row.count()));
            }
            for (var stack : screen.getScreenHandler().owner().getInventory().main)
            {
                if (!stack.isEmpty())
                {
                    items.add(EmiStack.of(stack));
                }
            }
            for (var stack : screen.getScreenHandler().matrix().getInputStacks())
            {
                if (!stack.isEmpty())
                {
                    items.add(EmiStack.of(stack));
                }
            }
            return new EmiPlayerInventory(items);
        }

        @Override
        public boolean supportsRecipe(EmiRecipe r)
        {
            var crafting = resolve(r);
            return r.getCategory() == VanillaEmiRecipeCategories.CRAFTING && crafting != null && !crafting.getIngredients().isEmpty();
        }

        @Override
        public boolean canCraft(EmiRecipe r, EmiCraftContext<DRStorageMenu> c)
        {
            return RecipeViewerSupport.ready((DRStorageScreen) c.getScreen(), resolve(r));
        }

        @Override
        public boolean craft(EmiRecipe r, EmiCraftContext<DRStorageMenu> c)
        {
            var screen = (DRStorageScreen) c.getScreen();
            var recipe = resolve(r);
            if (!RecipeViewerSupport.ready(screen, recipe))
            {
                return false;
            }
            RecipeViewerSupport.fill(screen, recipe);
            return true;
        }

        private CraftingRecipe resolve(EmiRecipe r)
        {
            return r.getBackingRecipe() instanceof CraftingRecipe c ? c : RecipeViewerSupport.lookup(r.getId());
        }
    }
}
