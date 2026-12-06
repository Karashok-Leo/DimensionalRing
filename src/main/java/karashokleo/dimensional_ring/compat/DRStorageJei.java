package karashokleo.dimensional_ring.compat;

import karashokleo.dimensional_ring.DimensionalRing;
import karashokleo.dimensional_ring.client.DRStorageScreen;
import karashokleo.dimensional_ring.content.DRStorageMenu;
import karashokleo.dimensional_ring.init.DRScreenHandlers;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.runtime.IClickableIngredient;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.util.math.Rect2i;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.CraftingRecipe;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.util.Identifier;

import java.util.List;
import java.util.Optional;

@JeiPlugin
public final class DRStorageJei implements IModPlugin
{
    private IJeiRuntime runtime;

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime)
    {
        this.runtime = runtime;
        RecipeViewerSupport.registerSearch("jei", runtime.getIngredientFilter()::setFilterText);
    }

    @Override
    public void onRuntimeUnavailable()
    {
        runtime = null;
        RecipeViewerSupport.removeSearch("jei");
    }

    @Override
    public Identifier getPluginUid()
    {
        return DimensionalRing.id("jei");
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration r)
    {
        r.addRecipeTransferHandler(new Handler(r.getTransferHelper()), RecipeTypes.CRAFTING);
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration r)
    {
        r.addGhostIngredientHandler(DRStorageScreen.class, new IGhostIngredientHandler<DRStorageScreen>()
        {
            @Override
            public <I> List<Target<I>> getTargetsTyped(DRStorageScreen s, ITypedIngredient<I> ingredient, boolean start)
            {
                if (s.searchArea() == null || !(ingredient.getIngredient() instanceof ItemStack))
                {
                    return List.of();
                }
                return List.of(new Target<I>()
                {
                    @Override
                    public Rect2i getArea()
                    {
                        var area = s.searchArea();
                        return new Rect2i(area.getLeft(), area.getTop(), area.width(), area.height());
                    }

                    @Override
                    public void accept(I stack)
                    {
                        if (stack instanceof ItemStack item)
                        {
                            s.filterFromViewer(item);
                        }
                    }
                });
            }

            @Override
            public void onComplete()
            {
            }
        });
        r.addGuiContainerHandler(DRStorageScreen.class, new IGuiContainerHandler<DRStorageScreen>()
        {
            @Override
            public Optional<IClickableIngredient<?>> getClickableIngredientUnderMouse(DRStorageScreen screen, double x, double y)
            {
                var stack = screen.ringIngredientAt((int) x, (int) y);
                if (stack.isEmpty() || runtime == null)
                {
                    return Optional.empty();
                }
                return runtime.getIngredientManager().createClickableIngredient(stack, screen.ringCellAt((int) x, (int) y), false).map(i -> i);
            }
        });
    }

    private record Handler(IRecipeTransferHandlerHelper helper) implements IRecipeTransferHandler<DRStorageMenu, CraftingRecipe>
    {
        @Override
        public Class<DRStorageMenu> getContainerClass()
        {
            return DRStorageMenu.class;
        }

        @Override
        public Optional<ScreenHandlerType<DRStorageMenu>> getMenuType()
        {
            return Optional.of(DRScreenHandlers.MENU);
        }

        @Override
        public mezz.jei.api.recipe.RecipeType<CraftingRecipe> getRecipeType()
        {
            return RecipeTypes.CRAFTING;
        }

        @SuppressWarnings("removal")
        @Override
        public IRecipeTransferError transferRecipe(DRStorageMenu menu, CraftingRecipe recipe, IRecipeSlotsView views, PlayerEntity p, boolean max, boolean execute)
        {
            var screen = DRStorageScreen.forMenu(menu);
            if (screen == null)
            {
                return helper.createInternalError();
            }
            if (!RecipeViewerSupport.ready(screen, recipe))
            {
                return helper.createUserErrorWithTooltip(DimensionalRing.text("missing"));
            }
            if (execute)
            {
                RecipeViewerSupport.fill(screen, recipe);
            }
            return null;
        }
    }
}
