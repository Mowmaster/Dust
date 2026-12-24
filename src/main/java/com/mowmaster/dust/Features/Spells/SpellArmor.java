package com.mowmaster.dust.Features.Spells;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.Magic.PlayerMagicHelper;
import com.mowmaster.dust.Features.Spells.api.Spell;
import com.mowmaster.dust.Features.Spells.effects.Beastification;
import com.mowmaster.dust.Features.Spells.mobeffects.SpellMobEffects;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

// Crystal armor with a Self spell on it (SpellGear.bind): always on while it's worn, like a Crystal Display's effect.
// The spell is cast on the wearer, and again when what it gave them is about to run out: with EARLY_LONG (5 seconds) left
// if it lasted over LONG (10 seconds), otherwise with EARLY_SHORT (1 second) left. A spell that leaves no effect behind
// (healing) goes by the spell's own duration.
//   It costs the armor's own dust only: no mana, and no wear. Out of dust, it stops (and says so once).
//   Each cast gives the spell's tree experience, as a scroll's does.
//   Silenced, or turned into a creature, the wearer's armor waits.
@EventBusSubscriber(modid = DustReferences.MODID)
public final class SpellArmor
{
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final int CHECK_TICKS = 5, FOLLOW_TICKS = 20;
    private static final int LONG = 20 * 10, EARLY_LONG = 20 * 5, EARLY_SHORT = 20;

    // The spell a slot last cast (its element), when that was, when it's next due, the effects it gave, and whether it was
    // out of dust
    private record Working(DustElement element, long cast, long due, java.util.Set<Holder<MobEffect>> gave, boolean dry)
    {
        // Not yet time again: unless something it gave is gone early (milk, a cure)
        boolean waiting(ServerPlayer player, long now)
        {
            return now < due && (now < cast + EARLY_SHORT || gave.stream().allMatch(player::hasEffect));
        }
    }

    // By player (kept only while they're about: they start afresh after a relog or a death, when the effects are gone too)
    private static final Map<ServerPlayer, Map<EquipmentSlot, Working>> WORKING = new WeakHashMap<>();

    private SpellArmor() {}

    // When to cast again something that lasts this long (ticks from now)
    public static int again(int duration)
    {
        return Math.max(EARLY_SHORT, duration - (duration > LONG ? EARLY_LONG : EARLY_SHORT));
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event)
    {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % CHECK_TICKS != 0 || !player.isAlive() || player.isSpectator()) return;
        // What's held or worn follows its tree as it levels up, or locks if that's gone
        if (player.tickCount % FOLLOW_TICKS == 0) {
            follow(player, player.getMainHandItem());
            for (EquipmentSlot slot : SLOTS) follow(player, player.getItemBySlot(slot));
        }
        for (EquipmentSlot slot : SLOTS) work(player, slot);
    }

    private static void follow(ServerPlayer player, ItemStack stack)
    {
        if (!SpellGear.is(stack) || !stack.has(DustComponentDataRegistry.SPELL.get())) return;
        SpellSync.refresh(stack, player.level().getServer());
        SpellGear.dress(stack);
    }

    private static void work(ServerPlayer player, EquipmentSlot slot)
    {
        ItemStack armor = player.getItemBySlot(slot);
        Spell spell = SpellGear.isArmor(armor) && !armor.isEnchanted() ? armor.get(DustComponentDataRegistry.SPELL.get()) : null;
        // Taken off, nothing is forgotten: back on, it waits out what it last gave
        if (spell == null) return;
        Map<EquipmentSlot, Working> slots = WORKING.computeIfAbsent(player, key -> new EnumMap<>(EquipmentSlot.class));
        Working last = slots.get(slot);
        long now = player.level().getGameTime();
        if (last != null && last.element().equals(spell.element()) && last.waiting(player, now)) return;
        if (SpellMobEffects.isSilenced(player) || Beastification.formOf(player) != null) return;

        Map<Holder<MobEffect>, MobEffectInstance> before = new HashMap<>();
        // Copies: an effect given again changes the one already there
        player.getActiveEffectsMap().forEach((effect, instance) -> before.put(effect, new MobEffectInstance(instance)));
        var link = armor.get(DustComponentDataRegistry.SPELL_TREE.get());
        if (!SpellCasting.forTree(link == null ? null : link.tree(), () -> SpellCasting.castWithArmor(player, spell, armor, slot))) {
            boolean dry = SpellGear.uses(armor).entrySet().stream()
                    .anyMatch(use -> SpellGear.contents(armor).of(use.getKey()) < Math.max(1, PlayerMagicHelper.dustCost(player, use.getKey(), use.getValue())));
            if (dry && (last == null || !last.dry())) player.sendOverlayMessage(Component.translatable("dust.spell_gear.out_of_dust", armor.getHoverName()));
            slots.put(slot, new Working(spell.element(), now, now + EARLY_SHORT, java.util.Set.of(), dry));
            return;
        }
        SpellScrollItem.giveExperience(player, spell, link);
        // How long it gave: the longest of the effects it added or renewed
        int lasts = 0;
        java.util.Set<Holder<MobEffect>> gave = new java.util.HashSet<>();
        for (Map.Entry<Holder<MobEffect>, MobEffectInstance> active : player.getActiveEffectsMap().entrySet()) {
            MobEffectInstance had = before.get(active.getKey());
            if (had != null && had.equals(active.getValue())) continue;
            gave.add(active.getKey());
            lasts = Math.max(lasts, active.getValue().getDuration());
        }
        slots.put(slot, new Working(spell.element(), now, now + again(lasts > 0 ? lasts : spell.stats(1F).duration()), gave, false));
    }
}
