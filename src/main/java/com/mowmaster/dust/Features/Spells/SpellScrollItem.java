package com.mowmaster.dust.Features.Spells;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemUseAnimation;
import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.Features.Spells.api.Spell;
import com.mowmaster.dust.Features.Spells.pylons.SpellTreeData;
import com.mowmaster.dust.Features.Spells.pylons.SpellTreeLink;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

// A Spell Scroll: holds one spell (the dust:spell data component), recorded from a spell pylon (step 2; for now
// /dustmagic spell gives one). Right-click to cast it (SpellCasting). A blank scroll does nothing. Its seal is tinted
// the spell's element colour (Client/SpellTint); its tooltip says what the spell is (Client/SpellTooltips).
// A spell with other shapes (Spell.alternates: a Shape Pylon on a Spell Branch pylon) swaps to the next with MowLib's
// activation key (V by default), held or hovered in an inventory.
public class SpellScrollItem extends Item implements com.mowmaster.mowlib.keys.IActivatable
{
    // Ticks between casts
    private static final int COOLDOWN = 10;

    public SpellScrollItem(Properties properties)
    {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand)
    {
        ItemStack stack = player.getItemInHand(hand);
        Spell spell = stack.get(DustComponentDataRegistry.SPELL.get());
        if (spell == null) {
            if (!level.isClientSide()) player.sendOverlayMessage(Component.translatable("dust.spell.blank"));
            return InteractionResult.FAIL;
        }
        // A Beam spell is channelled: held down, it pulses (onUseTick)
        if (Channeling.channels(spell)) {
            if (player.getCooldowns().isOnCooldown(stack)) return InteractionResult.FAIL;
            // Telekinesis casts the moment it's pressed (a quick click may be let go before the first held tick), then
            // it's held (onUseTick) until let go (releaseUsing)
            if (com.mowmaster.dust.Features.Spells.effects.Telekinesis.applies(spell) && player instanceof ServerPlayer serverPlayer && !castFrom(serverPlayer, stack)) return InteractionResult.FAIL;
            player.startUsingItem(hand);
            return InteractionResult.CONSUME;
        }
        if (player instanceof ServerPlayer serverPlayer && castFrom(serverPlayer, stack)) {
            player.getCooldowns().addCooldown(stack, cooldownFor(spell));
        }
        return InteractionResult.SUCCESS;
    }

    // ---- channelling a Beam spell (held use) ----

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity)
    {
        Spell spell = stack.get(DustComponentDataRegistry.SPELL.get());
        return spell != null && Channeling.channels(spell) ? Channeling.MAX_USE : 0;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack)
    {
        return ItemUseAnimation.BOW;
    }

    // Each tick it's held: a pulse every interval (Efficiency cheaper the longer it's held); out of dust, it stops
    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining)
    {
        if (!(entity instanceof ServerPlayer player)) return;
        Spell spell = stack.get(DustComponentDataRegistry.SPELL.get());
        if (spell == null) return;
        int held = Channeling.MAX_USE - remaining;
        // Telekinesis (already cast in use): each tick held, what it took hold of is pulled in
        if (com.mowmaster.dust.Features.Spells.effects.Telekinesis.applies(spell)) {
            com.mowmaster.dust.Features.Spells.effects.Telekinesis.hold(player);
            return;
        }
        if (held % Channeling.interval(spell) != 0) return;
        if (!castFrom(player, stack, Channeling.reduction(spell, held))) player.stopUsingItem();
    }

    // Let go: the usual wait before it can be cast again
    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining)
    {
        Spell spell = stack.get(DustComponentDataRegistry.SPELL.get());
        // Telekinesis let go: a push, a throw, or a drop (effects/Telekinesis)
        if (entity instanceof ServerPlayer player && com.mowmaster.dust.Features.Spells.effects.Telekinesis.applies(spell)) {
            com.mowmaster.dust.Features.Spells.effects.Telekinesis.release(player, Channeling.MAX_USE - remaining);
        }
        if (entity instanceof Player player && spell != null) player.getCooldowns().addCooldown(stack, cooldownFor(spell));
        return true;
    }

    // Carried: once a second it catches up with its tree (SpellSync), or locks if the tree's Spell Pylon is gone
    @Override
    public void inventoryTick(ItemStack stack, net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.Entity entity,
                              net.minecraft.world.entity.@org.jspecify.annotations.Nullable EquipmentSlot slot)
    {
        if (level.getGameTime() % 20 == 0) SpellSync.refresh(stack, level.getServer());
    }

    // Casts the spell on a scroll (held, or kept in a Grimoire) and gives its tree the experience. True if it was cast.
    public static boolean castFrom(ServerPlayer player, ItemStack scroll)
    {
        return castFrom(player, scroll, 0);
    }

    // The same, with this much (percent) off the cost (a channelled beam's Efficiency)
    public static boolean castFrom(ServerPlayer player, ItemStack scroll, int costReduction)
    {
        // The spell as its tree has it now (SpellSync)
        SpellSync.refresh(scroll, player.level().getServer());
        Spell spell = scroll.get(DustComponentDataRegistry.SPELL.get());
        SpellTreeLink link = scroll.get(DustComponentDataRegistry.SPELL_TREE.get());
        // The cast carries its tree (SpellCast.tree), for the bonus experience from kills and new effects on yourself
        if (spell == null || !SpellCasting.forTree(link == null ? null : link.tree(), () -> SpellCasting.cast(player, spell, costReduction))) return false;
        giveExperience(player, spell, scroll.get(DustComponentDataRegistry.SPELL_TREE.get()));
        return true;
    }

    // A cast's experience to its spell's tree (scrolls, Grimoires, spell tools), wherever the tree is: 1, or with Spell
    // XP Gain 1 + 0.1 a level, rounded up. Each level the tree gains is a point of the caster's Magic Level experience
    // (MagicCredits: taken back if the spell is broken).
    public static void giveExperience(ServerPlayer player, Spell spell, @org.jspecify.annotations.Nullable SpellTreeLink link)
    {
        if (link != null) {
            SpellTreeData trees = SpellTreeData.get(player.level().getServer());
            int before = com.mowmaster.dust.Features.Spells.pylons.SpellLevels.levelForXp(trees.experience(link.tree()));
            // xpPercent: Spell XP Gain's bonus in percent (10 a level); Math.ceil rounds up
            int xp = (int) Math.ceil((100 + spell.stats(1F).xpPercent()) / 100.0);
            // Cast from the Akashic: ten times as much
            if (SpellCasting.isAkashic()) xp *= SpellCasting.AKASHIC_XP;
            trees.addExperience(link.tree(), xp);
            // How far they've taken a spell of this element (fusions need two at FUSION_LEVEL)
            int treeLevel = com.mowmaster.dust.Features.Spells.pylons.SpellLevels.levelForXp(trees.experience(link.tree()));
            SpellMastery.note(player, spell.element(), treeLevel);
            com.mowmaster.dust.Features.Magic.MagicCredits.get(player.level().getServer()).credit(player, link.tree(), treeLevel - before);
        }
    }

    // Bonus experience for a spell tree (no Spell XP Gain on it): a creature its cast killed, or an effect it put on its
    // caster they didn't have (SpellCast.KILL_XP / SELF_XP). Not for blocks. Counts for the Magic Level as a cast's does.
    public static void bonusExperience(ServerPlayer player, com.mowmaster.dust.Features.DustComposition.DustElement element, java.util.UUID tree, int xp)
    {
        SpellTreeData trees = SpellTreeData.get(player.level().getServer());
        int before = com.mowmaster.dust.Features.Spells.pylons.SpellLevels.levelForXp(trees.experience(tree));
        trees.addExperience(tree, xp);
        int treeLevel = com.mowmaster.dust.Features.Spells.pylons.SpellLevels.levelForXp(trees.experience(tree));
        SpellMastery.note(player, element, treeLevel);
        com.mowmaster.dust.Features.Magic.MagicCredits.get(player.level().getServer()).credit(player, tree, treeLevel - before);
    }

    // ---- swapping shapes (MowLib's activation key) ----

    @Override
    public boolean canActivate(ItemStack stack)
    {
        Spell spell = stack.get(DustComponentDataRegistry.SPELL.get());
        return spell != null && spell.hasAlternates();
    }

    @Override
    public void activate(ItemStack stack, ServerPlayer player)
    {
        Spell spell = stack.get(DustComponentDataRegistry.SPELL.get());
        if (spell == null || !spell.hasAlternates()) return;
        Spell next = spell.next();
        stack.set(DustComponentDataRegistry.SPELL.get(), next);
        announceShape(player, next);
    }

    // "Shape: Projectile" over the hotbar, with a page-turn sound
    public static void announceShape(ServerPlayer player, Spell spell)
    {
        player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN,
                net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 1.2F);
        player.sendOverlayMessage(Component.translatable("dust.spell.shape_swapped",
                Component.translatable("spell_shape." + spell.shape().getNamespace() + "." + spell.shape().getPath())));
    }

    public static final int CAST_COOLDOWN = COOLDOWN;

    // The wait before this spell can be cast again: the usual, less Cast Speed (at least 1 tick)
    public static int cooldownFor(Spell spell)
    {
        int cooldown = Math.max(1, COOLDOWN + spell.stats(1F).cooldown());
        // Sloth: half the wait
        return com.mowmaster.dust.Features.Spells.modifiers.Sins.slothful(spell) ? Math.max(1, cooldown / 2) : cooldown;
    }
}
