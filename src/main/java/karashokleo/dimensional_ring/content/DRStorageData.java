package karashokleo.dimensional_ring.content;

import karashokleo.dimensional_ring.DimensionalRing;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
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

    public static DRStorageAccount getAccount(ServerPlayerEntity player)
    {
        return get(player.getServer()).getAccount(player.getUuid());
    }

    public DRStorageAccount getAccount(UUID id)
    {
        return accounts.computeIfAbsent(id, k -> new DRStorageAccount(this));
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
            data.accounts.put(uuid, DRStorageAccount.fromNbt(data, owners.getCompound(raw)));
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
