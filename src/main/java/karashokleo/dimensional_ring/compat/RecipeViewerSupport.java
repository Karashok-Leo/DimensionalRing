package karashokleo.dimensional_ring.compat;

import karashokleo.dimensional_ring.client.DRStorageClient;
import karashokleo.dimensional_ring.client.DRStorageScreen;
import karashokleo.dimensional_ring.content.FillPlan;
import karashokleo.dimensional_ring.init.DRNetwork;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.recipe.CraftingRecipe;
import net.minecraft.util.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

public final class RecipeViewerSupport
{
    private static final Map<String, Consumer<String>> searchSetters = new LinkedHashMap<>();

    private RecipeViewerSupport()
    {
    }

    public static void registerSearch(String id, Consumer<String> setter)
    {
        searchSetters.put(id, setter);
    }

    public static void removeSearch(String id)
    {
        searchSetters.remove(id);
    }

    public static boolean hasSearch()
    {
        return !searchSetters.isEmpty();
    }

    public static void syncSearch(String text)
    {
        searchSetters.values().forEach(setter -> setter.accept(text));
    }

    public static CraftingRecipe lookup(Identifier id)
    {
        var world = MinecraftClient.getInstance().world;
        if (world == null || id == null)
        {
            return null;
        }
        return world.getRecipeManager().get(id).filter(CraftingRecipe.class::isInstance).map(CraftingRecipe.class::cast).orElse(null);
    }

    public static boolean ready(DRStorageScreen s, CraftingRecipe recipe)
    {
        return recipe != null && !recipe.getIngredients().isEmpty() && FillPlan.preview(recipe, s.getScreenHandler(), s.stock());
    }

    public static void fill(DRStorageScreen s, CraftingRecipe recipe)
    {
        var b = PacketByteBufs.create();
        b.writeVarInt(s.getScreenHandler().syncId);
        b.writeIdentifier(recipe.getId());
        DRStorageClient.send(DRNetwork.FILL, b);
    }
}
