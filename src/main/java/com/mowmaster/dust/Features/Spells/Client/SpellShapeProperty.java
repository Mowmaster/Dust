package com.mowmaster.dust.Features.Spells.Client;

import com.mojang.serialization.MapCodec;
import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.Features.Spells.api.Spell;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.List;

// "dust:spell_shape": which shape a Spell Scroll's spell is cast in, as a number, so the scroll's item definition can
// show its glyph (DustProviderModel.createSpellScroll: a range_dispatch on it). A shape modifier the spell has is shown
// over its base shape (a Beam spell is a beam, whatever it's shot from), the first of SHAPE_MODIFIERS it has.
//   0 none (a blank scroll), then SHAPES in order
public record SpellShapeProperty() implements RangeSelectItemModelProperty
{
    public static final MapCodec<SpellShapeProperty> MAP_CODEC = MapCodec.unit(new SpellShapeProperty());

    // The glyphs, in order (index + 1 is the number): the base shapes, then the shape modifiers
    public static final List<String> SHAPES = List.of("self", "touch", "projectile", "beam", "rune", "wall", "aoe", "chaining", "piercing");
    // Shape modifiers, the first one a spell has winning
    private static final List<String> SHAPE_MODIFIERS = List.of("beam", "wall", "rune", "aoe", "chaining", "piercing");

    @Override
    public float get(ItemStack stack, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed)
    {
        return index(stack.get(DustComponentDataRegistry.SPELL.get()));
    }

    public static int index(@Nullable Spell spell)
    {
        if (spell == null) return 0;
        for (String modifier : SHAPE_MODIFIERS) {
            for (Identifier id : spell.modifiers()) {
                if (id.getPath().equals(modifier)) return SHAPES.indexOf(modifier) + 1;
            }
        }
        return SHAPES.indexOf(spell.shape().getPath()) + 1;
    }

    @Override
    public MapCodec<SpellShapeProperty> type()
    {
        return MAP_CODEC;
    }
}
