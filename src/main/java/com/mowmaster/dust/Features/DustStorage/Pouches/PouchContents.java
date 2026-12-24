package com.mowmaster.dust.Features.DustStorage.Pouches;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustComposition.DustElements;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// The dust in a dust container (DustPouchItem), by element, in the order each first went in. The dust:pouch component;
// immutable, as components must be.
public record PouchContents(Map<DustElement, Integer> dust)
{
    public static final PouchContents EMPTY = new PouchContents(Map.of());
    // Saved as a list, not a map: maps don't keep their order when saved or sent
    private static final Codec<Map.Entry<DustElement, Integer>> ENTRY = RecordCodecBuilder.create(instance -> instance.group(
            DustElements.CODEC.fieldOf("element").forGetter(Map.Entry::getKey),
            Codec.INT.fieldOf("amount").forGetter(Map.Entry::getValue)).apply(instance, Map::entry));
    public static final Codec<PouchContents> CODEC = ENTRY.listOf().xmap(PouchContents::ofEntries, contents -> List.copyOf(contents.dust().entrySet()));
    public static final StreamCodec<ByteBuf, PouchContents> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

    public PouchContents
    {
        Map<DustElement, Integer> kept = new LinkedHashMap<>();
        dust.forEach((element, amount) -> {
            if (amount > 0) kept.put(element, amount);
        });
        dust = Collections.unmodifiableMap(kept);
    }

    private static PouchContents ofEntries(List<Map.Entry<DustElement, Integer>> entries)
    {
        Map<DustElement, Integer> dust = new LinkedHashMap<>();
        entries.forEach(entry -> dust.merge(entry.getKey(), entry.getValue(), Integer::sum));
        return new PouchContents(dust);
    }

    public int of(DustElement element)
    {
        return dust.getOrDefault(element, 0);
    }

    public int total()
    {
        return dust.values().stream().mapToInt(Integer::intValue).sum();
    }

    // With this much more (or less) of an element
    public PouchContents plus(DustElement element, int amount)
    {
        Map<DustElement, Integer> changed = new LinkedHashMap<>(dust);
        changed.merge(element, amount, Integer::sum);
        return new PouchContents(changed);
    }
}
