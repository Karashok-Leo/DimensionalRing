package karashokleo.dimensional_ring.api;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * 磁力戒接触拾取或范围吸取时，服务端在物品通过过滤后、分配前触发此事件。
 */
@FunctionalInterface
public interface MagnetPickupCallback
{
    Event<MagnetPickupCallback> EVENT = EventFactory.createArrayBacked(
        MagnetPickupCallback.class,
        listeners -> (player, stack) ->
        {
            ItemStack output = listeners.length == 0 ? stack : stack.copy();
            for (MagnetPickupCallback listener : listeners)
            {
                output = listener.onPickup(player, output);
                if (output.isEmpty())
                {
                    return ItemStack.EMPTY;
                }
            }
            return output;
        }
    );

    /**
     * 首个监听器收到掉落物的副本，后续监听器依次收到前一个监听器的返回值。
     * 空间不足时取消整组转换，监听器对饰品 NBT 等外部状态的修改仍然生效。
     *
     * @return 原样返回表示放行，返回转换产物表示整组替换，返回 {@link ItemStack#EMPTY} 表示消耗整组物品并停止传递。
     */
    ItemStack onPickup(ServerPlayerEntity player, ItemStack stack);
}
