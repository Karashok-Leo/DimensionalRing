package karashokleo.dimensional_ring.compat;

import com.illusivesoulworks.polymorph.api.PolymorphApi;
import com.illusivesoulworks.polymorph.client.recipe.widget.PlayerRecipesWidget;
import com.illusivesoulworks.polymorph.common.crafting.RecipeSelection;
import karashokleo.dimensional_ring.DimensionalRing;
import karashokleo.dimensional_ring.client.DRStorageScreen;
import karashokleo.dimensional_ring.content.DRStorageMenu;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.RecipeInputInventory;
import net.minecraft.recipe.CraftingRecipe;
import net.minecraft.recipe.RecipeType;

import java.util.Optional;

public final class PolymorphSupport
{
    private static final boolean LOADED = DimensionalRing.loaded("polymorph");

    private PolymorphSupport()
    {
    }

    public static Optional<CraftingRecipe> findRecipe(RecipeInputInventory matrix, PlayerEntity player)
    {
        if (LOADED)
        {
            return Integration.findRecipe(matrix, player);
        }
        var world = player.getWorld();
        return world.getRecipeManager().getFirstMatch(RecipeType.CRAFTING, matrix, world);
    }

    public static void selectRecipe(PlayerEntity player, CraftingRecipe recipe)
    {
        if (LOADED)
        {
            Integration.selectRecipe(player, recipe);
        }
    }

    @Environment(EnvType.CLIENT)
    public static void initClient()
    {
        if (LOADED)
        {
            Client.init();
        }
    }

    private static final class Integration
    {
        private static Optional<CraftingRecipe> findRecipe(RecipeInputInventory matrix, PlayerEntity player)
        {
            return RecipeSelection.getPlayerRecipe(player.currentScreenHandler, RecipeType.CRAFTING, matrix, player.getWorld(), player);
        }

        private static void selectRecipe(PlayerEntity player, CraftingRecipe recipe)
        {
            PolymorphApi.common().getRecipeData(player).ifPresent(data ->
            {
                data.setContainerMenu(player.currentScreenHandler);
                data.selectRecipe(recipe);
            });
        }
    }

    @Environment(EnvType.CLIENT)
    private static final class Client
    {
        private static void init()
        {
            PolymorphApi.client().registerWidget(screen -> screen instanceof DRStorageScreen storage ? new PlayerRecipesWidget(storage, storage.getScreenHandler().getSlot(DRStorageMenu.RESULT)) : null);
        }
    }
}
