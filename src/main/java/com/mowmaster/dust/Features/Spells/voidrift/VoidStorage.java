package com.mowmaster.dust.Features.Spells.voidrift;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.mowlib.transport.TransportType;
import com.mowmaster.mowlib.transport.TransportTypes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.ExtraCodecs;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.resource.Resource;
import org.jspecify.annotations.Nullable;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Everything the void has swallowed, saved with the world (data/dust_void.dat): the items (merged, with counts that
// can go past a stack), how much experience, how many of each kind of creature, and anything else MowLib's transport
// types carry (fluids, energy, other mods' types: "other", by type id, each resource saved with its type's codec).
// Void rifts, the Void Pot and the Still's firebox put things in; the Abyssal Pot takes them back out (VoidPots:
// MowLib's transport types reach it all through add / remove / first).
public class VoidStorage extends SavedData
{
    // One kind of item and how many. The stack is kept at count 1 (its components say what kind it is); the count is
    // a long, so it can hold more than a stack ever could.
    public record Entry(ItemStack item, long count)
    {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                ItemStack.CODEC.fieldOf("item").forGetter(Entry::item),
                Codec.LONG.fieldOf("count").forGetter(Entry::count)
        ).apply(i, Entry::new));
    }

    // One kind of something else (a fluid, energy...): the resource as its transport type's codec writes it, and how much
    public record Stored(Tag resource, long count)
    {
        public static final Codec<Stored> CODEC = RecordCodecBuilder.create(i -> i.group(
                ExtraCodecs.NBT.fieldOf("resource").forGetter(Stored::resource),
                Codec.LONG.fieldOf("count").forGetter(Stored::count)
        ).apply(i, Stored::new));
    }

    private static final Codec<VoidStorage> CODEC = RecordCodecBuilder.create(i -> i.group(
            Entry.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(data -> data.items),
            Codec.LONG.optionalFieldOf("experience", 0L).forGetter(data -> data.experience),
            Codec.unboundedMap(Identifier.CODEC, Codec.INT).optionalFieldOf("creatures", Map.of()).forGetter(data -> data.creatures),
            Codec.unboundedMap(Identifier.CODEC, Stored.CODEC.listOf()).optionalFieldOf("other", Map.of()).forGetter(data -> data.other)
    ).apply(i, VoidStorage::new));

    private static final SavedDataType<VoidStorage> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(DustReferences.MODID, "void"), VoidStorage::new, CODEC);

    private final List<Entry> items;
    private long experience;
    private final Map<Identifier, Integer> creatures;
    // LinkedHashMap / ArrayList: kept in the order things went in, so "the first" is the oldest
    private final Map<Identifier, List<Stored>> other;
    // For writing and reading the other types' resources (set by get)
    private HolderLookup.@Nullable Provider registries;

    public VoidStorage()
    {
        this(List.of(), 0L, Map.of(), Map.of());
    }

    private VoidStorage(List<Entry> items, long experience, Map<Identifier, Integer> creatures, Map<Identifier, List<Stored>> other)
    {
        // Copies: the codec hands over lists and maps that can't be changed
        this.items = new ArrayList<>(items);
        this.experience = experience;
        this.creatures = new HashMap<>(creatures);
        this.other = new LinkedHashMap<>();
        other.forEach((type, list) -> this.other.put(type, new ArrayList<>(list)));
    }

    public static VoidStorage get(MinecraftServer server)
    {
        VoidStorage storage = server.getDataStorage().computeIfAbsent(TYPE);
        storage.registries = server.registryAccess();
        return storage;
    }

    // Adds a stack, merged with the same kind of item (same item, same components) if it's already here
    public void add(ItemStack stack)
    {
        if (stack.isEmpty()) return;
        for (int i = 0; i < items.size(); i++) {
            Entry entry = items.get(i);
            if (ItemStack.isSameItemSameComponents(entry.item(), stack)) {
                // Records can't be changed, so the entry is replaced with a new one
                items.set(i, new Entry(entry.item(), entry.count() + stack.getCount()));
                setDirty();
                return;
            }
        }
        items.add(new Entry(stack.copyWithCount(1), stack.getCount()));
        setDirty();
    }

    public void addExperience(int amount)
    {
        if (amount <= 0) return;
        experience += amount;
        setDirty();
    }

    public void addCreature(EntityType<?> type)
    {
        // Map.merge: put 1 if it's not there, otherwise add 1 to what's there
        creatures.merge(BuiltInRegistries.ENTITY_TYPE.getKey(type), 1, Integer::sum);
        setDirty();
    }

    // Takes up to count of this kind of item out; returns how many came out
    public long remove(ItemStack kind, long count)
    {
        for (int i = 0; i < items.size(); i++) {
            Entry entry = items.get(i);
            if (!ItemStack.isSameItemSameComponents(entry.item(), kind)) continue;
            long taken = Math.min(count, entry.count());
            if (taken >= entry.count()) items.remove(i);
            else items.set(i, new Entry(entry.item(), entry.count() - taken));
            setDirty();
            return taken;
        }
        return 0;
    }

    public long removeExperience(long amount)
    {
        long taken = Math.min(amount, experience);
        if (taken <= 0) return 0;
        experience -= taken;
        setDirty();
        return taken;
    }

    // ---- any MowLib transport type (the Void and Abyssal Pots) ----

    // Puts count of a resource of this type in: items and experience into their own lists, anything else by its type's
    // codec. False if it can't be kept (a type with no codec): it's simply gone.
    public <R extends Resource> boolean add(TransportType<R> type, R resource, long count)
    {
        if (resource.isEmpty() || count <= 0) return false;
        if (resource instanceof ItemResource item) {
            long left = count;
            while (left > 0) {
                int part = (int) Math.min(Integer.MAX_VALUE, left);
                add(item.toStack(part));
                left -= part;
            }
            return true;
        }
        if (type == TransportTypes.EXPERIENCE.get()) {
            experience += count;
            setDirty();
            return true;
        }
        Tag tag = encode(type, resource);
        if (tag == null) return false;
        List<Stored> list = other.computeIfAbsent(type.getId(), id -> new ArrayList<>());
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).resource().equals(tag)) {
                list.set(i, new Stored(tag, list.get(i).count() + count));
                setDirty();
                return true;
            }
        }
        list.add(new Stored(tag, count));
        setDirty();
        return true;
    }

    // Puts back what was taken out (a rolled-back withdrawal): first in its list again, where it was taken from, so the
    // order stays as it was
    public <R extends Resource> void putBack(TransportType<R> type, R resource, long count)
    {
        if (resource.isEmpty() || count <= 0) return;
        if (resource instanceof ItemResource item) {
            ItemStack kind = item.toStack(1);
            for (int i = 0; i < items.size(); i++) {
                if (ItemStack.isSameItemSameComponents(items.get(i).item(), kind)) {
                    items.set(i, new Entry(items.get(i).item(), items.get(i).count() + count));
                    setDirty();
                    return;
                }
            }
            items.addFirst(new Entry(kind, count));
            setDirty();
            return;
        }
        if (type == TransportTypes.EXPERIENCE.get()) {
            experience += count;
            setDirty();
            return;
        }
        Tag tag = encode(type, resource);
        if (tag == null) return;
        List<Stored> list = other.computeIfAbsent(type.getId(), id -> new ArrayList<>());
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).resource().equals(tag)) {
                list.set(i, new Stored(tag, list.get(i).count() + count));
                setDirty();
                return;
            }
        }
        list.addFirst(new Stored(tag, count));
        setDirty();
    }

    // Takes up to count of a resource of this type out; returns how much came out
    public <R extends Resource> long remove(TransportType<R> type, R resource, long count)
    {
        if (resource.isEmpty() || count <= 0) return 0;
        if (resource instanceof ItemResource item) return remove(item.toStack(1), count);
        if (type == TransportTypes.EXPERIENCE.get()) return removeExperience(count);
        Tag tag = encode(type, resource);
        List<Stored> list = other.get(type.getId());
        if (tag == null || list == null) return 0;
        for (int i = 0; i < list.size(); i++) {
            Stored stored = list.get(i);
            if (!stored.resource().equals(tag)) continue;
            long taken = Math.min(count, stored.count());
            if (taken >= stored.count()) list.remove(i);
            else list.set(i, new Stored(tag, stored.count() - taken));
            if (list.isEmpty()) other.remove(type.getId());
            setDirty();
            return taken;
        }
        return 0;
    }

    // The first (oldest) thing of this type the void holds, and how much of it; null if none
    public <R extends Resource> @Nullable Held<R> first(TransportType<R> type)
    {
        if (type == TransportTypes.ITEMS.get()) {
            for (Entry entry : items) {
                if (entry.count() > 0) return held(type, ItemResource.of(entry.item()), entry.count());
            }
            return null;
        }
        if (type == TransportTypes.EXPERIENCE.get()) {
            return experience > 0 ? held(type, com.mowmaster.mowlib.transport.ExperienceTransportType.EXPERIENCE, experience) : null;
        }
        List<Stored> list = other.get(type.getId());
        if (list == null || type.getResourceCodec() == null || registries == null) return null;
        for (Stored stored : list) {
            R resource = type.getResourceCodec().parse(registries.createSerializationContext(NbtOps.INSTANCE), stored.resource()).result().orElse(null);
            if (resource != null && !resource.isEmpty()) return new Held<>(resource, stored.count());
        }
        return null;
    }

    // A resource and how much of it
    public record Held<R extends Resource>(R resource, long count) {}

    // The item / experience resource is its type's own resource class, so this cast is safe
    @SuppressWarnings("unchecked")
    private static <R extends Resource> Held<R> held(TransportType<R> type, Resource resource, long count)
    {
        return new Held<>((R) resource, count);
    }

    private <R extends Resource> @Nullable Tag encode(TransportType<R> type, R resource)
    {
        Codec<R> codec = type.getResourceCodec();
        if (codec == null || registries == null) return null;
        return codec.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), resource).result().orElse(null);
    }

    public List<Entry> items() { return Collections.unmodifiableList(items); }
    public Map<Identifier, List<Stored>> other() { return Collections.unmodifiableMap(other); }
    public long experience() { return experience; }
    public Map<Identifier, Integer> creatures() { return Collections.unmodifiableMap(creatures); }

    public long totalItems()
    {
        return items.stream().mapToLong(Entry::count).sum();
    }
}
