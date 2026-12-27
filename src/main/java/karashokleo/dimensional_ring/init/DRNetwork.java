package karashokleo.dimensional_ring.init;

import karashokleo.dimensional_ring.DimensionalRing;
import karashokleo.dimensional_ring.content.DRStorageAccount;
import karashokleo.dimensional_ring.content.DRStorageMenu;
import karashokleo.dimensional_ring.content.DRToolMenu;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.List;

import static karashokleo.dimensional_ring.DimensionalRing.id;
import static karashokleo.dimensional_ring.DimensionalRing.text;

public final class DRNetwork
{
    public static final Identifier OPEN = id("open");
    public static final Identifier CLICK = id("click");
    public static final Identifier STOCK = id("stock");
    public static final Identifier DEPOSIT = id("deposit");
    public static final Identifier FILL = id("fill");
    public static final Identifier TOOL_EDIT = id("tool_edit");
    public static final Identifier TOOL_STATE = id("tool_state");

    private DRNetwork()
    {
    }

    public static void register()
    {
        ServerPlayNetworking.registerGlobalReceiver(
            OPEN,
            (server, p, h, buf, response) -> server.execute(() ->
            {
                if (DimensionalRing.canAccessStorage(p))
                {
                    p.openHandledScreen(new SimpleNamedScreenHandlerFactory((i, inv, owner) -> new DRStorageMenu(i, inv), text("title")));
                } else
                {
                    p.sendMessage(text("locked"), true);
                }
            })
        );
        ServerPlayNetworking.registerGlobalReceiver(
            CLICK,
            (server, p, h, buf, response) ->
            {
                int sync = buf.readVarInt();
                int id = buf.readVarInt();
                int type = buf.readUnsignedByte();
                var actions = DRStorageMenu.Action.values();
                if (type >= actions.length)
                {
                    return;
                }
                int button = buf.readUnsignedByte();
                server.execute(() ->
                {
                    if (p.currentScreenHandler instanceof DRStorageMenu m && m.syncId == sync)
                    {
                        m.interact(id, actions[type], button, p);
                    }
                });
            }
        );
        ServerPlayNetworking.registerGlobalReceiver(
            DEPOSIT,
            (server, p, h, buf, response) ->
            {
                int sync = buf.readVarInt();
                server.execute(() -> deposit(p, sync));
            }
        );
        ServerPlayNetworking.registerGlobalReceiver(
            FILL,
            (server, p, h, buf, response) ->
            {
                int sync = buf.readVarInt();
                Identifier recipe = buf.readIdentifier();
                server.execute(() ->
                {
                    if (p.currentScreenHandler instanceof DRStorageMenu m && m.syncId == sync)
                    {
                        m.fill(recipe, p);
                    }
                });
            }
        );
        ServerPlayNetworking.registerGlobalReceiver(
            TOOL_EDIT,
            (server, p, h, buf, response) ->
            {
                int sync = buf.readVarInt();
                int action = buf.readUnsignedByte();
                var edits = DRToolMenu.Edit.values();
                if (action >= edits.length)
                {
                    return;
                }
                int index = buf.readVarInt();
                server.execute(() ->
                {
                    if (p.currentScreenHandler instanceof DRToolMenu menu && menu.syncId == sync)
                    {
                        menu.edit(p, edits[action], index);
                    }
                });
            }
        );
    }

    public static void sendToolState(ServerPlayerEntity player, int syncId, NbtCompound state)
    {
        var buf = PacketByteBufs.create();
        buf.writeVarInt(syncId);
        buf.writeNbt(state);
        ServerPlayNetworking.send(player, TOOL_STATE, buf);
    }

    public static void sendStock(ServerPlayerEntity p, DRStorageMenu menu, List<DRStorageMenu.Stock> rows, DRStorageAccount a)
    {
        for (int pos = 0; ; )
        {
            var buf = PacketByteBufs.create();
            buf.writeVarInt(menu.syncId);
            buf.writeBoolean(pos == 0);
            buf.writeVarInt(a.unresolved());
            int endPos = buf.writerIndex();
            buf.writeBoolean(false);
            while (pos < rows.size() && buf.writerIndex() < 256_000)
            {
                var row = rows.get(pos++);
                buf.writeBoolean(true);
                buf.writeVarInt(row.id());
                buf.writeRegistryValue(Registries.ITEM, row.item().getItem());
                buf.writeNbt(row.item().getNbt());
                buf.writeVarLong(row.count());
                buf.writeVarLong(row.addedAt());
                buf.writeVarLong(row.updatedAt());
            }
            buf.writeBoolean(false);
            boolean finished = pos == rows.size();
            buf.setBoolean(endPos, finished);
            ServerPlayNetworking.send(p, STOCK, buf);
            if (finished)
            {
                break;
            }
        }
    }

    private static void deposit(ServerPlayerEntity p, int sync)
    {
        var m = p.currentScreenHandler;
        if (!DimensionalRing.canAccessStorage(p) || m.syncId != sync || !DRScreenHandlers.container(m) || !m.canUse(p))
        {
            return;
        }
        var storage = DimensionalRing.getStorage(p);
        long count = 0;
        try (var tx = Transaction.openOuter())
        {
            for (var slot : m.slots)
            {
                if (slot.inventory == p.getInventory() || !DRScreenHandlers.storageSlot(m, slot) || !slot.hasStack() || !slot.canTakeItems(p))
                {
                    continue;
                }
                var stack = slot.getStack();
                var key = ItemVariant.of(stack);
                int n = (int) storage.insert(key, stack.getCount(), tx);
                if (n == 0)
                {
                    continue;
                }
                var source = InventoryStorage.of(slot.inventory, null).getSlot(slot.getIndex());
                if (source.extract(key, n, tx) != n)
                {
                    return;
                }
                tx.addOuterCloseCallback(result ->
                {
                    if (result.wasCommitted())
                    {
                        slot.onTakeItem(p, key.toStack(n));
                    }
                });
                count += n;
            }
            tx.commit();
        }
        m.sendContentUpdates();
        p.sendMessage(text("deposited", count), true);
    }
}
