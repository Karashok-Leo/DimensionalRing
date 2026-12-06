package karashokleo.dimensional_ring.content;

import karashokleo.dimensional_ring.DimensionalRing;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class DRStorageData extends PersistentState
{
    private final Map<UUID, DRStorageAccount> accounts = new HashMap<>();

    public static DRStorageData get(MinecraftServer server)
    {
        return server.getOverworld().getPersistentStateManager().getOrCreate(DRStorageData::read, DRStorageData::new, DimensionalRing.ID);
    }

    public DRStorageAccount account(UUID id)
    {
        return accounts.computeIfAbsent(id, k -> new DRStorageAccount());
    }

    public long store(DRStorageAccount a, ItemStack stack, long count)
    {
        return stack.isEmpty() ? 0 : store(a, ItemVariant.of(stack), count);
    }

    public long store(DRStorageAccount a, ItemVariant key, long count)
    {
        if (key.isBlank() || count <= 0)
        {
            return 0;
        }
        long old = a.count(key);
        long moved = Math.min(count, Long.MAX_VALUE - old);
        if (moved > 0)
        {
            a.setCount(key, old + moved);
            markDirty();
        }
        return moved;
    }

    public long take(DRStorageAccount a, ItemVariant key, long count)
    {
        long old = a.count(key);
        long moved = Math.min(old, count);
        if (moved > 0)
        {
            a.setCount(key, old - moved);
            markDirty();
        }
        return moved;
    }

    private static DRStorageData read(NbtCompound root)
    {
        var data = new DRStorageData();
        var owners = root.getCompound("owners");
        for (String raw : owners.getKeys())
        {
            UUID uuid;
            try
            {
                uuid = UUID.fromString(raw);
            } catch (IllegalArgumentException ex)
            {
                continue;
            }
            data.accounts.put(uuid, DRStorageAccount.fromNbt(owners.getCompound(raw)));
        }
        return data;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound root)
    {
        var owners = new NbtCompound();
        accounts.forEach((uuid, a) -> owners.put(uuid.toString(), a.writeNbt()));
        root.put("owners", owners);
        return root;
    }
}
