package karashokleo.dimensional_ring.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import karashokleo.dimensional_ring.content.DRStorageTools;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemEntity.class)
public abstract class MagnetContactPickup
{
    @WrapOperation(method = "onPlayerCollision", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerInventory;insertStack(Lnet/minecraft/item/ItemStack;)Z"))
    private boolean dimensional_ring$pickup(PlayerInventory inventory, ItemStack stack, Operation<Boolean> original)
    {
        if (inventory.player instanceof ServerPlayerEntity player && DRStorageTools.routeContactPickup(player, stack))
        {
            return true;
        }
        return original.call(inventory, stack);
    }
}
