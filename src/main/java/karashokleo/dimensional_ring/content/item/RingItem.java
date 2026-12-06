package karashokleo.dimensional_ring.content.item;

import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.TrinketItem;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.world.World;

import java.util.List;

public class RingItem extends TrinketItem
{
    public RingItem()
    {
        super(new Settings().maxCount(1));
    }

    @Override
    public boolean canEquip(ItemStack stack, SlotReference slot, LivingEntity entity)
    {
        return slot.inventory().getStack(slot.index()).isOf(this) || TrinketsApi.getTrinketComponent(entity).map(c -> !c.isEquipped(this)).orElse(true);
    }

    @Override
    public void appendTooltip(ItemStack stack, World world, List<Text> tooltip, TooltipContext context)
    {
        tooltip.add(Text.translatable(stack.getTranslationKey() + ".description"));
    }
}
