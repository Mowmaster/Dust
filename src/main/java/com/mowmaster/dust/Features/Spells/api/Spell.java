package com.mowmaster.dust.Features.Spells.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustComposition.DustElements;
import com.mowmaster.dust.Features.Spells.SpellRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// One spell as it's cast: its element, shape, attribute levels and modifiers (the active branch of a spell tree,
// worked out by the pylons in step 2; for now set by command). Saved on a Spell Scroll as the dust:spell data
// component. Shapes, attributes and modifiers are registry ids, so other mods' entries save the same way; an id whose
// mod was removed is skipped when the spell is cast.
// levels: for each modifier (same order), how many levels of it the spell has (its pylon's levels, doubled on a
// Legendary pylon). Missing entries count as 1.
// stack: spells cast straight after this one, in order (a Spell Stack link: pylons/SpellLinks; SpellCasting casts
// each a moment after the one before, and the dust and mana are all of them added together)
// alternates: the same spell with its other shapes (a Shape Pylon placed against a Spell Branch pylon: each is the
// modifiers on the way to that Shape Pylon and those after it). The activation key swaps to the next (cycled): the
// spell at the top is the one cast, the rest wait in order (each alternate has none of its own).
public record Spell(DustElement element, Identifier shape, Map<Identifier, Integer> attributes, List<Identifier> modifiers, List<Integer> levels,
                    List<Spell> stack, List<Spell> alternates)
{
    public Spell
    {
        attributes = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
        modifiers = List.copyOf(modifiers);
        levels = List.copyOf(levels);
        stack = List.copyOf(stack);
        alternates = List.copyOf(alternates);
    }

    // A spell with no other shapes
    public Spell(DustElement element, Identifier shape, Map<Identifier, Integer> attributes, List<Identifier> modifiers, List<Integer> levels,
                 List<Spell> stack)
    {
        this(element, shape, attributes, modifiers, levels, stack, List.of());
    }

    // A spell with nothing stacked after it
    public Spell(DustElement element, Identifier shape, Map<Identifier, Integer> attributes, List<Identifier> modifiers, List<Integer> levels)
    {
        this(element, shape, attributes, modifiers, levels, List.of());
    }

    // The same spell with these spells stacked after it
    public Spell withStack(List<Spell> stacked)
    {
        return new Spell(element, shape, attributes, modifiers, levels, stacked, alternates);
    }

    // The same spell with these other shapes to swap to
    public Spell withAlternates(List<Spell> others)
    {
        return new Spell(element, shape, attributes, modifiers, levels, stack, others);
    }

    public boolean hasAlternates()
    {
        return !alternates.isEmpty();
    }

    // Swapped to its next shape: the first alternate comes to the top, and this one goes to the back of the line
    public Spell next()
    {
        if (alternates.isEmpty()) return this;
        List<Spell> rest = new java.util.ArrayList<>(alternates.subList(1, alternates.size()));
        rest.add(withAlternates(List.of()));
        return alternates.getFirst().withAlternates(rest);
    }

    // Swapped round until the one at the top has this shape (as it was before), or as it is if none has
    public Spell choose(@org.jspecify.annotations.Nullable Identifier wanted)
    {
        Spell at = this;
        for (int i = 0; wanted != null && i <= alternates.size(); i++) {
            if (at.shape.equals(wanted)) return at;
            at = at.next();
        }
        return this;
    }

    // A spell with one level of each modifier (by command, an awakening...). A record can have more constructors as
    // long as they hand over to the main one with this(...).
    public Spell(DustElement element, Identifier shape, Map<Identifier, Integer> attributes, List<Identifier> modifiers)
    {
        this(element, shape, attributes, modifiers, List.of());
    }

    // The levels of the modifier at this place in the list
    public int level(int index)
    {
        return index < levels.size() ? levels.get(index) : 1;
    }

    // Dust Reduction's saving: 1 dust for every 4 of its upgrade nodes (its levels past the one each pylon starts with)
    public int dustReduction()
    {
        Identifier id = SpellRegistries.DUST_REDUCTION.getId();
        long pylons = modifiers.stream().filter(id::equals).count();
        return (int) Math.max(0, (levelsOf(id) - pylons) / 4);
    }

    // Mana Reduction's saving: 1 mana for every 10 of its levels (one when placed, one a node)
    public int manaReduction()
    {
        return levelsOf(SpellRegistries.MANA_REDUCTION.getId()) / 10;
    }

    // All the levels of one modifier the spell has (it can be on several pylons)
    public int levelsOf(Identifier modifier)
    {
        int total = 0;
        for (int i = 0; i < modifiers.size(); i++) if (modifiers.get(i).equals(modifier)) total += level(i);
        return total;
    }

    // Codec.recursive: a codec that can refer to itself (a spell holds a list of spells: its stack). Spells saved
    // before stacks existed have no "stack" field, so it's optional.
    public static final Codec<Spell> CODEC = Codec.recursive("spell", self -> RecordCodecBuilder.create(instance -> instance.group(
            DustElements.CODEC.fieldOf("element").forGetter(Spell::element),
            Identifier.CODEC.fieldOf("shape").forGetter(Spell::shape),
            Codec.unboundedMap(Identifier.CODEC, Codec.INT).optionalFieldOf("attributes", Map.of()).forGetter(Spell::attributes),
            Identifier.CODEC.listOf().optionalFieldOf("modifiers", List.of()).forGetter(Spell::modifiers),
            Codec.INT.listOf().optionalFieldOf("levels", List.of()).forGetter(Spell::levels),
            self.listOf().optionalFieldOf("stack", List.of()).forGetter(Spell::stack),
            self.listOf().optionalFieldOf("alternates", List.of()).forGetter(Spell::alternates)
    ).apply(instance, Spell::new)));

    public static final StreamCodec<RegistryFriendlyByteBuf, Spell> STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(CODEC);

    // Its stats: the defaults, then each attribute's levels, then each modifier, then the caster's power (attunement)
    public SpellStats stats(float power)
    {
        SpellStats stats = SpellStats.defaults();
        for (Map.Entry<Identifier, Integer> attribute : attributes.entrySet()) {
            SpellAttribute type = SpellRegistries.ATTRIBUTE_REGISTRY.getValue(attribute.getKey());
            if (type != null) stats = type.apply(stats, attribute.getValue());
        }
        for (int i = 0; i < modifiers.size(); i++) {
            SpellModifier modifier = SpellRegistries.MODIFIER_REGISTRY.getValue(modifiers.get(i));
            if (modifier != null) stats = modifier.modifyStats(this, stats, level(i));
        }
        return stats.withPotency(stats.potency() * power);
    }

    // What it costs to cast, by element, before attunement: the base cost of its element, 1 per attribute level, and
    // each modifier's own cost
    public Map<DustElement, Integer> dustCost()
    {
        Map<DustElement, Integer> cost = new LinkedHashMap<>();
        cost.merge(element, SpellConfig.BASE_DUST_COST, Integer::sum);
        int levels = attributes.values().stream().mapToInt(Integer::intValue).sum();
        if (levels > 0) cost.merge(element, levels, Integer::sum);
        // A fused spell: what each pylon costs of the spell's own element is split between the fusion's two elements,
        // each half rounded up so they stay even ((amount + 1) / 2: whole-number division rounds down, so adding 1
        // first rounds up; a cost of 1 is 1 of each). The fusion's own cost (2 of each) is left as it is.
        com.mowmaster.dust.Features.Spells.modifiers.FusionModifier fusion = fusion();
        int percent = 0;
        for (int i = 0; i < modifiers.size(); i++) {
            SpellModifier modifier = SpellRegistries.MODIFIER_REGISTRY.getValue(modifiers.get(i));
            if (modifier == null) continue;
            modifier.cost(element).forEach((type, amount) -> {
                if (fusion != null && modifier != fusion && type.equals(element)) {
                    int half = (amount + 1) / 2;
                    cost.merge(fusion.first(), half, Integer::sum);
                    cost.merge(fusion.second(), half, Integer::sum);
                } else {
                    cost.merge(type, amount, Integer::sum);
                }
            });
            percent += modifier.costPercent(level(i));
        }
        // The percentages together, then Dust Reduction's flat saving off the spell's own element, then nothing below 1 of
        // the spell's own element (other elements can drop to 0)
        int finalPercent = percent;
        cost.replaceAll((type, amount) -> Math.round(amount * Math.max(0, 100 + finalPercent) / 100F));
        int saved = dustReduction();
        if (saved > 0) cost.computeIfPresent(element, (type, amount) -> amount - saved);
        cost.replaceAll((type, amount) -> type == element ? Math.max(1, amount) : Math.max(0, amount));
        cost.values().removeIf(amount -> amount <= 0);
        return cost;
    }

    // The fusion this spell is (the first fusion among its modifiers), or null
    private com.mowmaster.dust.Features.Spells.modifiers.@org.jspecify.annotations.Nullable FusionModifier fusion()
    {
        for (SpellModifier modifier : modifierList()) {
            if (modifier instanceof com.mowmaster.dust.Features.Spells.modifiers.FusionModifier found) return found;
        }
        return null;
    }

    // What casting it costs with its whole stack: every stacked spell's dust added to its own
    public Map<DustElement, Integer> totalDustCost()
    {
        Map<DustElement, Integer> cost = new LinkedHashMap<>(dustCost());
        for (Spell stacked : stack) stacked.totalDustCost().forEach((type, amount) -> cost.merge(type, amount, Integer::sum));
        return cost;
    }

    public List<SpellModifier> modifierList()
    {
        return modifiers.stream().map(SpellRegistries.MODIFIER_REGISTRY::getValue).filter(java.util.Objects::nonNull).toList();
    }

    public SpellShape shapeType()
    {
        return SpellRegistries.SHAPE_REGISTRY.getValue(shape);
    }
}
