package karashokleo.dimensional_ring.content;

import it.unimi.dsi.fastutil.ints.Int2ObjectAVLTreeMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import karashokleo.dimensional_ring.init.DRItems;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.util.*;
import java.util.function.ObjIntConsumer;

public final class DRStorageAccount extends SnapshotParticipant<Map<ItemVariant, Long>> implements Storage<ItemVariant>
{
    private final DRStorageData data;
    private final MagnetConfig magnet = new MagnetConfig();
    private final FeederConfig feeder = new FeederConfig();
    private final RefillConfig refill = new RefillConfig();

    private final Map<ItemVariant, StoredItem> items = new LinkedHashMap<>();
    private Map<ItemVariant, Long> pending = new LinkedHashMap<>();
    private final NbtList unknownItems = new NbtList();
    private long version;
    private long lastChange;

    public DRStorageAccount(DRStorageData data)
    {
        this.data = data;
    }

    public void markDirty()
    {
        data.markDirty();
    }

    public MagnetConfig magnet()
    {
        return magnet;
    }

    public FeederConfig feeder()
    {
        return feeder;
    }

    public RefillConfig refill()
    {
        return refill;
    }

    public Map<ItemVariant, StoredItem> items()
    {
        return Collections.unmodifiableMap(items);
    }

    @Override
    public long getVersion()
    {
        return version;
    }

    public long count(ItemVariant key)
    {
        Long amount = pending.get(key);
        return amount == null ? storedCount(key) : amount;
    }

    private long storedCount(ItemVariant key)
    {
        var item = items.get(key);
        return item == null ? 0 : item.count();
    }

    @Override
    public long insert(ItemVariant resource, long maxAmount, TransactionContext transaction)
    {
        StoragePreconditions.notBlankNotNegative(resource, maxAmount);
        long old = count(resource);
        long moved = Math.min(maxAmount, Long.MAX_VALUE - old);
        if (moved > 0)
        {
            updateSnapshots(transaction);
            pending.put(resource, old + moved);
        }
        return moved;
    }

    @Override
    public long extract(ItemVariant resource, long maxAmount, TransactionContext transaction)
    {
        StoragePreconditions.notBlankNotNegative(resource, maxAmount);
        long old = count(resource);
        long moved = Math.min(maxAmount, old);
        if (moved > 0)
        {
            updateSnapshots(transaction);
            pending.put(resource, old - moved);
        }
        return moved;
    }

    @Override
    protected Map<ItemVariant, Long> createSnapshot()
    {
        return new LinkedHashMap<>(pending);
    }

    @Override
    protected void readSnapshot(Map<ItemVariant, Long> snapshot)
    {
        pending = snapshot;
    }

    @Override
    protected void onFinalCommit()
    {
        boolean changed = false;
        for (var entry : pending.entrySet())
        {
            if (entry.getValue() != storedCount(entry.getKey()))
            {
                setCount(entry.getKey(), entry.getValue());
                changed = true;
            }
        }
        pending.clear();
        if (changed)
        {
            version++;
            markDirty();
        }
    }

    private void setCount(ItemVariant key, long count)
    {
        if (count == 0)
        {
            items.remove(key);
        } else
        {
            lastChange = Math.max(System.currentTimeMillis(), lastChange + 1);
            items.compute(key, (k, previous) -> new StoredItem(count, previous == null ? lastChange : previous.addedAt(), lastChange));
        }
    }

    @Override
    public Iterator<StorageView<ItemVariant>> iterator()
    {
        // 遍历期间可存取物品，因此只对物品种类取快照，数量由视图实时读取。
        var keys = new LinkedHashSet<>(items.keySet());
        keys.addAll(pending.keySet());
        return keys.stream().filter(key -> count(key) > 0).<StorageView<ItemVariant>>map(View::new).iterator();
    }

    private final class View implements StorageView<ItemVariant>
    {
        private final ItemVariant key;

        private View(ItemVariant key)
        {
            this.key = key;
        }

        @Override
        public long extract(ItemVariant resource, long maxAmount, TransactionContext transaction)
        {
            return key.equals(resource) ? DRStorageAccount.this.extract(resource, maxAmount, transaction) : 0;
        }

        @Override
        public boolean isResourceBlank()
        {
            return getAmount() == 0;
        }

        @Override
        public ItemVariant getResource()
        {
            return isResourceBlank() ? ItemVariant.blank() : key;
        }

        @Override
        public long getAmount()
        {
            return count(key);
        }

        @Override
        public long getCapacity()
        {
            return Long.MAX_VALUE;
        }
    }

    public int unresolved()
    {
        return unknownItems.size();
    }

    public static DRStorageAccount fromNbt(DRStorageData data, NbtCompound saved)
    {
        var a = new DRStorageAccount(data);
        a.magnet.readNbt(saved);
        a.feeder.readNbt(saved);
        a.refill.readNbt(saved);
        for (var entry : saved.getList("items", NbtElement.COMPOUND_TYPE))
        {
            var row = (NbtCompound) entry;
            var key = decodeItem(row);
            long count = row.getLong("count");
            if (key.isBlank() || count <= 0 || Long.MAX_VALUE - a.count(key) < count)
            {
                a.unknownItems.add(row.copy());
                continue;
            }
            long added = row.getLong("addedAt");
            long updated = row.getLong("updatedAt");
            a.lastChange = Math.max(a.lastChange, updated);
            a.items.merge(key, new StoredItem(count, added, updated), StoredItem::merge);
        }
        return a;
    }

    public NbtCompound writeNbt()
    {
        var saved = new NbtCompound();
        magnet.writeNbt(saved);
        feeder.writeNbt(saved);
        refill.writeNbt(saved);
        var rows = unknownItems.copy();
        items.forEach((key, item) ->
        {
            var row = encodeItem(key);
            row.putLong("count", item.count());
            row.putLong("addedAt", item.addedAt());
            row.putLong("updatedAt", item.updatedAt());
            rows.add(row);
        });
        saved.put("items", rows);
        return saved;
    }

    private static ItemVariant decodeItem(NbtCompound row)
    {
        Identifier id = Identifier.tryParse(row.getString("item"));
        if (id == null || !Registries.ITEM.containsId(id))
        {
            return ItemVariant.blank();
        }
        return ItemVariant.of(Registries.ITEM.get(id), row.contains("tag", NbtElement.COMPOUND_TYPE) ? row.getCompound("tag") : null);
    }

    private static NbtCompound encodeItem(ItemVariant key)
    {
        NbtCompound row = new NbtCompound();
        row.putString("item", Registries.ITEM.getId(key.getItem()).toString());
        if (key.hasNbt())
        {
            row.put("tag", key.copyNbt());
        }
        return row;
    }

    private static void readSlots(NbtList list, ObjIntConsumer<ItemVariant> setter)
    {
        for (int i = 0; i < list.size(); i++)
        {
            var row = list.getCompound(i);
            setter.accept(decodeItem(row), row.contains("slot") ? row.getInt("slot") : i);
        }
    }

    private static NbtList writeSlots(Int2ObjectMap<ItemVariant> slots)
    {
        var list = new NbtList();
        for (var entry : slots.int2ObjectEntrySet())
        {
            var row = encodeItem(entry.getValue());
            row.putInt("slot", entry.getIntKey());
            list.add(row);
        }
        return list;
    }

    public record StoredItem(long count, long addedAt, long updatedAt)
    {
        private StoredItem merge(StoredItem other)
        {
            return new StoredItem(count + other.count, Math.min(addedAt, other.addedAt), Math.max(updatedAt, other.updatedAt));
        }
    }

    public static final class MagnetConfig
    {
        public static final int DEFAULT_RANGE = 8;
        public static final int MIN_RANGE = 0;
        public static final int MAX_RANGE = 16;
        public static final int FILTER_LIMIT = 36;

        private int range = DEFAULT_RANGE;
        private Destination destination = Destination.STORAGE_ONLY;
        private boolean whitelist;
        private final Int2ObjectMap<ItemVariant> filter = new Int2ObjectAVLTreeMap<>();

        public int range()
        {
            return range;
        }

        public void cycleRange()
        {
            range = range == MAX_RANGE ? MIN_RANGE : range + 1;
        }

        public Destination destination()
        {
            return destination;
        }

        public void cycleDestination()
        {
            destination = destination.next();
        }

        public boolean isWhitelist()
        {
            return whitelist;
        }

        public void toggleWhitelist()
        {
            whitelist = !whitelist;
        }

        public Int2ObjectMap<ItemVariant> filter()
        {
            return filter;
        }

        public void setFilter(ItemVariant key, int slot)
        {
            if (slot >= 0 && slot < FILTER_LIMIT && !key.isBlank() && !filter.containsValue(key))
            {
                filter.put(slot, key);
            }
        }

        public Destination destinationFor(ItemVariant key)
        {
            boolean listed = filter.containsValue(key);
            if (whitelist)
            {
                return listed ? destination : null;
            }
            return listed ? Destination.INVENTORY_ONLY : destination;
        }

        private void readNbt(NbtCompound tag)
        {
            range = tag.contains("range") ? MathHelper.clamp(tag.getInt("range"), MIN_RANGE, MAX_RANGE) : DEFAULT_RANGE;
            destination = Destination.fromOrdinal(tag.getInt("destination"));
            whitelist = tag.getBoolean("whitelist");
            readSlots(tag.getList("filter", NbtElement.COMPOUND_TYPE), this::setFilter);
        }

        private void writeNbt(NbtCompound tag)
        {
            tag.putInt("range", range);
            tag.putInt("destination", destination.ordinal());
            tag.putBoolean("whitelist", whitelist);
            tag.put("filter", writeSlots(filter));
        }
    }

    public static final class FeederConfig
    {
        public static final int FOOD_LIMIT = 9;

        private FeedMode mode = FeedMode.EXACT;
        private final Int2ObjectMap<ItemVariant> foods = new Int2ObjectAVLTreeMap<>();

        public FeedMode mode()
        {
            return mode;
        }

        public void cycleMode()
        {
            mode = mode.next();
        }

        public Int2ObjectMap<ItemVariant> foods()
        {
            return foods;
        }

        public void setFood(ItemVariant key, int slot)
        {
            if (slot >= 0 && slot < FOOD_LIMIT && key.getItem().isFood() && !foods.containsValue(key))
            {
                foods.put(slot, key);
            }
        }

        private void readNbt(NbtCompound tag)
        {
            mode = FeedMode.fromOrdinal(tag.getInt("feedMode"));
            readSlots(tag.getList("foods", NbtElement.COMPOUND_TYPE), this::setFood);
        }

        private void writeNbt(NbtCompound tag)
        {
            tag.putInt("feedMode", mode.ordinal());
            tag.put("foods", writeSlots(foods));
        }
    }

    public static final class RefillConfig
    {
        private boolean removeExtras;
        private final Int2ObjectMap<Target> template = new Int2ObjectLinkedOpenHashMap<>();

        public boolean isRemoveExtras()
        {
            return removeExtras;
        }

        public void toggleRemoveExtras()
        {
            removeExtras = !removeExtras;
        }

        public Int2ObjectMap<Target> template()
        {
            return template;
        }

        public void capture(PlayerInventory inventory)
        {
            template.clear();
            for (int slot = 0; slot <= PlayerInventory.OFF_HAND_SLOT; slot++)
            {
                var stack = inventory.getStack(slot);
                if (!stack.isEmpty() && !DRItems.isRing(stack.getItem()))
                {
                    template.put(slot, new Target(ItemVariant.of(stack), stack.getCount()));
                }
            }
        }

        public void setTarget(int slot, ItemStack stack)
        {
            if (slot < 0 || slot > PlayerInventory.OFF_HAND_SLOT || stack.isEmpty())
            {
                return;
            }
            if (slot >= PlayerInventory.MAIN_SIZE && slot < PlayerInventory.OFF_HAND_SLOT && !DRStorageTools.fitsArmor(stack, slot))
            {
                return;
            }
            template.put(slot, new Target(ItemVariant.of(stack), Math.min(stack.getCount(), stack.getMaxCount())));
        }

        public void adjustTarget(int slot, int delta)
        {
            var target = template.get(slot);
            if (target != null)
            {
                int count = MathHelper.clamp(target.count() + delta, 1, target.key().getItem().getMaxCount());
                template.put(slot, new Target(target.key(), count));
            }
        }

        private void readNbt(NbtCompound tag)
        {
            removeExtras = tag.getBoolean("removeExtras");
            for (NbtElement entry : tag.getList("targets", NbtElement.COMPOUND_TYPE))
            {
                var row = (NbtCompound) entry;
                var key = decodeItem(row);
                int slot = row.getInt("slot");
                if (slot >= 0 && slot <= PlayerInventory.OFF_HAND_SLOT && !key.isBlank())
                {
                    template.put(slot, new Target(key, MathHelper.clamp(row.getInt("count"), 1, key.getItem().getMaxCount())));
                }
            }
        }

        private void writeNbt(NbtCompound tag)
        {
            tag.putBoolean("removeExtras", removeExtras);
            var targets = new NbtList();
            for (var entry : template.int2ObjectEntrySet())
            {
                var target = entry.getValue();
                var row = encodeItem(target.key());
                row.putInt("slot", entry.getIntKey());
                row.putInt("count", target.count());
                targets.add(row);
            }
            tag.put("targets", targets);
        }

        public record Target(ItemVariant key, int count)
        {
        }
    }

    public enum Destination
    {
        STORAGE_ONLY,
        INVENTORY_ONLY,
        INVENTORY_FIRST,
        STORAGE_FIRST;

        public Destination next()
        {
            return fromOrdinal(ordinal() + 1);
        }

        public static Destination fromOrdinal(int ordinal)
        {
            Destination[] values = values();
            return values[Math.floorMod(ordinal, values.length)];
        }
    }

    public enum FeedMode
    {
        /**
         * 缺口不小于食物回复量时喂食（不浪费饥饿值）
         */
        EXACT,
        /**
         * 只要未满饥饿值就喂食
         */
        ANY_MISSING,
        /**
         * 饥饿值不高于 12 时喂食
         */
        LOW_HUNGER,
        /**
         * 饱和度低于 2 或未满饥饿值时喂食
         */
        SATURATION;

        public FeedMode next()
        {
            return fromOrdinal(ordinal() + 1);
        }

        public static FeedMode fromOrdinal(int ordinal)
        {
            FeedMode[] values = values();
            return values[Math.floorMod(ordinal, values.length)];
        }
    }
}
