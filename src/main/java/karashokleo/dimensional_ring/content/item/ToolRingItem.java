package karashokleo.dimensional_ring.content.item;

import dev.emi.trinkets.api.SlotReference;
import karashokleo.dimensional_ring.content.DRStorageData;
import karashokleo.dimensional_ring.content.DRStorageTools;
import karashokleo.dimensional_ring.content.DRToolMenu;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

import static karashokleo.dimensional_ring.DimensionalRing.text;

public final class ToolRingItem extends RingItem
{
    private static final String ENABLED = "Enabled";
    private final DRToolMenu.Kind kind;

    public ToolRingItem(DRToolMenu.Kind kind)
    {
        this.kind = kind;
    }

    public boolean enabled(ItemStack stack)
    {
        return stack.isOf(this) && stack.hasNbt() && stack.getNbt().getBoolean(ENABLED);
    }

    public void toggle(ItemStack stack)
    {
        stack.getOrCreateNbt().putBoolean(ENABLED, !enabled(stack));
    }

    @Override
    public boolean hasGlint(ItemStack stack)
    {
        return enabled(stack) || super.hasGlint(stack);
    }

    @Override
    public void tick(ItemStack stack, SlotReference slot, LivingEntity entity)
    {
        if (!(entity instanceof ServerPlayerEntity player) || !player.isAlive() || player.isSpectator() || !enabled(stack))
        {
            return;
        }
        int interval = kind == DRToolMenu.Kind.MAGNET ? 5 : 20;
        if (player.getServer().getTicks() % interval != 0)
        {
            return;
        }
        var data = DRStorageData.get(player.getServer());
        var account = data.account(player.getUuid());
        switch (kind)
        {
            case MAGNET -> DRStorageTools.attract(data, account, player);
            case FEEDER -> DRStorageTools.feed(data, account, player);
            case REFILLER -> DRStorageTools.refill(data, account, player);
        }
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand)
    {
        var stack = player.getStackInHand(hand);
        if (player instanceof ServerPlayerEntity serverPlayer && !player.isSpectator())
        {
            var account = DRStorageData.get(serverPlayer.getServer()).account(player.getUuid());
            serverPlayer.openHandledScreen(new ExtendedScreenHandlerFactory()
            {
                @Override
                public Text getDisplayName()
                {
                    return stack.getName();
                }

                @Override
                public ScreenHandler createMenu(int syncId, PlayerInventory inventory, PlayerEntity owner)
                {
                    return new DRToolMenu(syncId, inventory, kind, hand, stack, account);
                }

                @Override
                public void writeScreenOpeningData(ServerPlayerEntity owner, PacketByteBuf buf)
                {
                    buf.writeEnumConstant(kind);
                    buf.writeEnumConstant(hand);
                    buf.writeNbt(DRToolMenu.State.write(kind, account, enabled(stack)));
                }
            });
        }
        return TypedActionResult.success(stack, world.isClient);
    }

    @Override
    public void appendTooltip(ItemStack stack, World world, List<Text> tooltip, TooltipContext context)
    {
        super.appendTooltip(stack, world, tooltip, context);
        boolean active = enabled(stack);
        tooltip.add(text(active ? "device_state_on" : "device_state_off").formatted(active ? Formatting.AQUA : Formatting.GRAY));
        tooltip.add(text("device_configure").formatted(Formatting.DARK_GRAY));
    }
}
