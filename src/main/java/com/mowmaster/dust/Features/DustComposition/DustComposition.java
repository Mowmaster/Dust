package com.mowmaster.dust.Features.DustComposition;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mowmaster.dust.Features.EffectScrolls.DustMagic.EnumElement;
import net.minecraft.network.chat.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// What something is made of: a list of elements (repeats count twice), e.g. rooted dirt = earth + trees.
// Everything comes down to the five primal dusts (get), which give the colour it burns with (color).
// Items get theirs from the dust:elements data map (DustDataMaps; see DustCompositions).
public record DustComposition(List<DustElement> elements)
{
    public static final DustComposition NONE = new DustComposition(List.of());

    // { "elements": ["dust:earth", "dust:trees"] }: the form used in the data map and saved in research
    public static final Codec<DustComposition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            DustElements.CODEC.listOf().fieldOf("elements").forGetter(DustComposition::elements)
    ).apply(instance, DustComposition::new));

    // Sent over the network compactly: each element once (its id) with how many, not a string per element (a block of
    // a block of ingots would be thousands of strings: big modpacks' compressed blocks went past the 2 MB a packet's
    // NBT may hold)
    public static final net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, DustComposition> STREAM_CODEC =
            net.minecraft.network.codec.StreamCodec.of(
                    (buf, composition) -> {
                        Map<DustElement, Integer> counts = composition.counted();
                        net.minecraft.network.VarInt.write(buf, counts.size());
                        counts.forEach((element, count) -> {
                            net.minecraft.resources.Identifier.STREAM_CODEC.encode(buf, element.id());
                            net.minecraft.network.VarInt.write(buf, count);
                        });
                    },
                    buf -> {
                        int kinds = net.minecraft.network.VarInt.read(buf);
                        List<DustElement> elements = new java.util.ArrayList<>();
                        for (int i = 0; i < kinds; i++) {
                            DustElement element = DustElements.get(net.minecraft.resources.Identifier.STREAM_CODEC.decode(buf));
                            int count = net.minecraft.network.VarInt.read(buf);
                            if (element != null) for (int j = 0; j < Math.min(count, DustComposition.MAX_SIZE); j++) elements.add(element);
                        }
                        return new DustComposition(elements);
                    });

    // The most elements one thing holds: anything bigger (compressed blocks of compressed blocks...) is scaled down to
    // this, each element keeping its share (and at least one)
    public static final int MAX_SIZE = 4096;

    // The most different elements one thing holds: the Still separates at most five, so anything more couldn't be got
    // back out. The biggest amounts are kept; between equal amounts, the rarer element (rarity).
    public static final int MAX_KINDS = 5;

    // A composition from counts: its MAX_KINDS biggest elements, scaled down to MAX_SIZE if it's bigger
    public static DustComposition ofCounts(Map<DustElement, Integer> given)
    {
        Map<DustElement, Integer> counts = new LinkedHashMap<>();
        given.forEach((element, count) -> { if (count > 0) counts.merge(element, count, Integer::sum); });
        if (counts.size() > MAX_KINDS) {
            List<DustElement> kept = counts.keySet().stream()
                    .sorted(java.util.Comparator.comparingInt((DustElement element) -> counts.get(element)).reversed()
                            .thenComparing(java.util.Comparator.<DustElement>comparingInt(DustComposition::rarity).reversed()))
                    .limit(MAX_KINDS).toList();
            counts.keySet().retainAll(kept);
        }
        long total = 0;
        for (int count : counts.values()) total += Math.max(0, count);
        double factor = total > MAX_SIZE ? MAX_SIZE / (double) total : 1.0;
        List<DustElement> elements = new java.util.ArrayList<>();
        counts.forEach((element, count) -> {
            if (count <= 0) return;
            int scaled = factor < 1.0 ? Math.max(1, (int) Math.floor(count * factor)) : count;
            for (int i = 0; i < scaled; i++) elements.add(element);
        });
        return new DustComposition(elements);
    }

    // This one kept to MAX_KINDS elements and scaled down to MAX_SIZE, if it's over either
    public DustComposition capped()
    {
        return elements.size() > MAX_SIZE || counted().size() > MAX_KINDS ? ofCounts(counted()) : this;
    }

    // How rare an element is: how many mixes it is from the primals (0 for a primal, 1 for energy, 2 for light...)
    public static int rarity(DustElement element)
    {
        int deepest = -1;
        for (DustElement part : element.parts()) deepest = Math.max(deepest, rarity(part));
        return deepest + 1;
    }

    public DustComposition
    {
        // A compact constructor: runs before the fields are set (here, making the list unchangeable)
        elements = List.copyOf(elements);
    }

    public static DustComposition of(DustElement... elements)
    {
        return new DustComposition(List.of(elements));
    }

    // How much of this primal dust, across all its elements
    public int get(EnumElement primal)
    {
        int total = 0;
        for (DustElement element : elements) total += element.primal(primal);
        return total;
    }

    public int total()
    {
        int total = 0;
        for (EnumElement primal : EnumElement.values()) total += get(primal);
        return total;
    }

    // This primal's share of all the primal dust, as a whole percent rounded down (1 of 9 is 11%)
    public int percent(EnumElement primal)
    {
        int total = total();
        return total == 0 ? 0 : get(primal) * 100 / total;
    }

    public boolean isEmpty()
    {
        return total() == 0;
    }

    // Exactly one kind of primal dust
    public boolean isPure()
    {
        int kinds = 0;
        for (EnumElement primal : EnumElement.values()) {
            if (get(primal) > 0) kinds++;
        }
        return kinds == 1;
    }

    // Each element once, with how many times it's listed, in order
    public Map<DustElement, Integer> counted()
    {
        Map<DustElement, Integer> counts = new LinkedHashMap<>();
        for (DustElement element : elements) counts.merge(element, 1, Integer::sum);
        return counts;
    }

    // The colour it burns with (see colorOf)
    public int color()
    {
        int[] primals = new int[EnumElement.values().length];
        for (EnumElement primal : EnumElement.values()) primals[primal.ordinal()] = get(primal);
        return colorOf(primals);
    }

    // A colour from amounts of primal dust (indexed by EnumElement#ordinal), 0xRRGGBB. HSV colour theory:
    //   fire, earth, water   the red, green and blue channels: the hue. C = the largest of the three.
    //   order                saturation = C / (C + order): more order, paler (towards white)
    //   chaos                value = C / (C + chaos): more chaos, darker (towards black)
    // So 1 fire + 1 order is red at 50% saturation, and 1 fire + 1 water + 2 chaos is magenta at 33% value. With no
    // fire, earth or water it's a grey: white for order, black for chaos, between for both. Nothing at all is white.
    public static int colorOf(int[] primals)
    {
        int fire = primals[EnumElement.FIRE.ordinal()];
        int water = primals[EnumElement.WATER.ordinal()];
        int earth = primals[EnumElement.EARTH.ordinal()];
        int order = primals[EnumElement.ORDER.ordinal()];
        int chaos = primals[EnumElement.CHAOS.ordinal()];
        int strongest = Math.max(fire, Math.max(water, earth));
        if (strongest == 0) {
            if (order + chaos == 0) return 0xFFFFFF;
            int grey = Math.round(255F * order / (order + chaos));
            return (grey << 16) | (grey << 8) | grey;
        }
        // The hue at full strength: the strongest channel at 1
        float red = (float) fire / strongest, green = (float) earth / strongest, blue = (float) water / strongest;
        // java.awt.Color converts between RGB and HSV ("HSB" there: hue, saturation, brightness)
        float[] hsv = java.awt.Color.RGBtoHSB(Math.round(red * 255), Math.round(green * 255), Math.round(blue * 255), null);
        float saturation = hsv[1] * strongest / (strongest + order);
        float value = (float) strongest / (strongest + chaos);
        return java.awt.Color.HSBtoRGB(hsv[0], saturation, value) & 0xFFFFFF;
    }

    // Each primal dust's own colour
    public static int pureColor(EnumElement primal)
    {
        return DustElements.of(primal).color();
    }

    // "Fire", "Water"...
    public static Component name(EnumElement primal)
    {
        return DustElements.of(primal).name();
    }
}
