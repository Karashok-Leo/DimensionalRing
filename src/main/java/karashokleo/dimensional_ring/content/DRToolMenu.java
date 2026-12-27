package karashokleo.dimensional_ring.content;

import com.mojang.datafixers.util.Pair;
import karashokleo.dimensional_ring.content.DRStorageAccount.Destination;
import karashokleo.dimensional_ring.content.item.ToolRingItem;
import karashokleo.dimensional_ring.init.DRItems;
import karashokleo.dimensional_ring.init.DRNetwork;
import karashokleo.dimensional_ring.init.DRScreenHandlers;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.collection.DefaultedList;

import java.util.List;

public final class DRToolMenu extends ScreenHandler
{
    public static final int INVENTORY_SIZE = PlayerInventory.OFF_HAND_SLOT + 1;

    public enum Kind
    {
        MAGNET(DRStorageAccount.MagnetConfig.FILTER_LIMIT),
        FEEDER(DRStorageAccount.FeederConfig.FOOD_LIMIT),
        REFILLER(INVENTORY_SIZE);

        public final int slots;

        private Kind(int slots)
        {
            this.slots = slots;
        }
    }

    public enum Edit
    {
        TOGGLE, MODE, DESTINATION, RANGE, CLEAR, CAPTURE, SET, REMOVE, INCREASE, DECREASE
    }

    public final Kind kind;
    private final Hand hand;
    private final ItemStack held;
    private final DRStorageAccount account;
    private State state;

    public DRToolMenu(int syncId, PlayerInventory inventory, PacketByteBuf buf)
    {
        this(syncId, inventory, buf.readEnumConstant(Kind.class), buf.readEnumConstant(Hand.class), ItemStack.EMPTY, null);
        update(buf.readNbt());
    }

    public DRToolMenu(int syncId, PlayerInventory inventory, Kind kind, Hand hand, ItemStack held, DRStorageAccount account)
    {
        super(DRScreenHandlers.TOOL_MENU, syncId);
        this.kind = kind;
        this.hand = hand;
        this.held = held;
        this.account = account;
        for (int i = 0; i < PlayerInventory.MAIN_SIZE; i++)
        {
            addSlot(new Slot(inventory, i, 0, 0));
        }
        for (int i = PlayerInventory.MAIN_SIZE; i < INVENTORY_SIZE; i++)
        {
            int id = i == PlayerInventory.OFF_HAND_SLOT ? PlayerScreenHandler.OFFHAND_ID : PlayerScreenHandler.EQUIPMENT_END - 1 - (i - PlayerInventory.MAIN_SIZE);
            var equipment = inventory.player.playerScreenHandler.getSlot(id);
            addSlot(new Slot(inventory, i, 0, 0)
            {
                @Override
                public Pair<Identifier, Identifier> getBackgroundSprite()
                {
                    return equipment.getBackgroundSprite();
                }

                @Override
                public boolean canInsert(ItemStack stack)
                {
                    return equipment.canInsert(stack);
                }

                @Override
                public boolean canTakeItems(PlayerEntity player)
                {
                    return equipment.canTakeItems(player);
                }

                @Override
                public int getMaxItemCount()
                {
                    return equipment.getMaxItemCount();
                }

                @Override
                public void setStack(ItemStack stack)
                {
                    equipment.setStack(stack);
                }
            });
        }
    }

    @Override
    public boolean canUse(PlayerEntity player)
    {
        return account == null || (player.isAlive() && !player.isSpectator() && player.getStackInHand(hand) == held);
    }

    @Override
    public void onSlotClick(int id, int button, SlotActionType action, PlayerEntity player)
    {
        int locked = hand == Hand.MAIN_HAND ? player.getInventory().selectedSlot : PlayerInventory.OFF_HAND_SLOT;
        if (action == SlotActionType.PICKUP && id >= 0 && id < INVENTORY_SIZE && id != locked && canUse(player))
        {
            super.onSlotClick(id, button, action, player);
        }
    }

    @Override
    public ItemStack quickMove(PlayerEntity player, int slot)
    {
        return ItemStack.EMPTY;
    }

    public State state()
    {
        return state;
    }

    public void update(NbtCompound tag)
    {
        state = State.read(kind, tag == null ? new NbtCompound() : tag);
    }

    public void edit(ServerPlayerEntity p, Edit edit, int index)
    {
        if (!canUse(p))
        {
            return;
        }
        var cursor = getCursorStack();
        if (edit == Edit.SET && (cursor.isEmpty() || DRItems.isRing(cursor.getItem())))
        {
            return;
        }
        var ring = (ToolRingItem) held.getItem();
        if (edit == Edit.TOGGLE)
        {
            ring.toggle(held);
        } else if (kind == Kind.MAGNET)
        {
            var magnet = account.magnet();
            switch (edit)
            {
                case MODE -> magnet.toggleWhitelist();
                case RANGE -> magnet.cycleRange();
                case DESTINATION -> magnet.cycleDestination();
                case CLEAR -> magnet.filter().clear();
                case SET -> magnet.setFilter(ItemVariant.of(cursor), index);
                case REMOVE -> magnet.filter().remove(index);
            }
        } else if (kind == Kind.FEEDER)
        {
            var feeder = account.feeder();
            switch (edit)
            {
                case MODE -> feeder.cycleMode();
                case CLEAR -> feeder.foods().clear();
                case SET -> feeder.setFood(ItemVariant.of(cursor), index);
                case REMOVE -> feeder.foods().remove(index);
            }
        } else
        {
            var refill = account.refill();
            switch (edit)
            {
                case MODE -> refill.toggleRemoveExtras();
                case CLEAR -> refill.template().clear();
                case CAPTURE -> refill.capture(p.getInventory());
                case REMOVE -> refill.template().remove(index);
                case SET -> refill.setTarget(index, cursor);
                case INCREASE -> refill.adjustTarget(index, 1);
                case DECREASE -> refill.adjustTarget(index, -1);
            }
        }
        account.markDirty();
        DRNetwork.sendToolState(p, syncId, State.write(kind, account, ring.enabled(held)));
    }

    public record State(boolean enabled, int mode, int range, Destination destination, List<ItemStack> items)
    {
        private static State read(Kind kind, NbtCompound tag)
        {
            var entries = tag.getList("items", NbtElement.COMPOUND_TYPE);
            var items = DefaultedList.ofSize(kind.slots, ItemStack.EMPTY);
            for (int i = 0; i < entries.size(); i++)
            {
                var row = entries.getCompound(i);
                int slot = row.getInt("slot");
                if (slot >= 0 && slot < items.size())
                {
                    items.set(slot, ItemStack.fromNbt(row));
                }
            }
            return new State(tag.getBoolean("enabled"), tag.getInt("mode"), tag.getInt("range"), Destination.fromOrdinal(tag.getInt("destination")), items);
        }

        public static NbtCompound write(Kind kind, DRStorageAccount a, boolean enabled)
        {
            var nbt = new NbtCompound();
            var entries = new NbtList();
            nbt.putBoolean("enabled", enabled);
            switch (kind)
            {
                case MAGNET ->
                {
                    var magnet = a.magnet();
                    nbt.putInt("mode", magnet.isWhitelist() ? 1 : 0);
                    nbt.putInt("range", magnet.range());
                    nbt.putInt("destination", magnet.destination().ordinal());
                    magnet.filter().forEach((slot, key) -> addItem(entries, slot, key.toStack()));
                }
                case FEEDER ->
                {
                    nbt.putInt("mode", a.feeder().mode().ordinal());
                    a.feeder().foods().forEach((slot, key) -> addItem(entries, slot, key.toStack()));
                }
                case REFILLER ->
                {
                    nbt.putInt("mode", a.refill().isRemoveExtras() ? 1 : 0);
                    a.refill().template().forEach((slot, target) -> addItem(entries, slot, target.key().toStack(target.count())));
                }
            }
            nbt.put("items", entries);
            return nbt;
        }

        private static void addItem(NbtList entries, int slot, ItemStack stack)
        {
            var row = stack.writeNbt(new NbtCompound());
            row.putInt("slot", slot);
            entries.add(row);
        }
    }
}
