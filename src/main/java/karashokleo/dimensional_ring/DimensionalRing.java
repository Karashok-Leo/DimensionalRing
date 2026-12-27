package karashokleo.dimensional_ring;

import dev.emi.trinkets.api.TrinketsApi;
import karashokleo.dimensional_ring.content.DRStorageData;
import karashokleo.dimensional_ring.init.DRItems;
import karashokleo.dimensional_ring.init.DRNetwork;
import karashokleo.dimensional_ring.init.DRScreenHandlers;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public final class DimensionalRing implements ModInitializer
{
    public static final String ID = "dimensional_ring";

    public static Identifier id(String name)
    {
        return new Identifier(ID, name);
    }

    public static MutableText text(String label, Object... args)
    {
        return Text.translatable(ID + "." + label, args);
    }

    public static boolean loaded(String mod)
    {
        return FabricLoader.getInstance().isModLoaded(mod);
    }

    public static boolean canAccessStorage(PlayerEntity player)
    {
        return player.isAlive() && !player.isSpectator() && TrinketsApi.getTrinketComponent(player).map(c -> c.isEquipped(DRItems.SPACE_RING)).orElse(false);
    }

    public static Storage<ItemVariant> getStorage(ServerPlayerEntity player)
    {
        return DRStorageData.getAccount(player);
    }

    @Override
    public void onInitialize()
    {
        DRItems.register();
        DRScreenHandlers.register();
        DRNetwork.register();
    }
}
