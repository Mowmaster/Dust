package com.mowmaster.dust.Features.Spells.effects;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustAttachmentTypeRegistry;
import com.mowmaster.dust.DustRegistries.DustEffectsRegistry;
import com.mowmaster.dust.Features.Spells.api.SpellCast;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

// Time Warp (the Energy + Warp fusion, SpellRegistries.FUSION_ENERGY_WARP). On a creature or player (or yourself, the
// same): where and how they are is noted (TimeWarpSnapshot) and they're Time Warped for the spell's duration. When it
// ends, for any reason (it runs out, milk, a cure, or a blow that would kill them), they go back:
//   to where they stood, facing the same way (from another dimension too)
//   to the health they had, and a player's hunger and experience
//   carrying only what they had: anything they picked up since drops where they are as they leave (matched by kind, so
//   a tool that's been used still counts), and anything they lost since stays lost
// Dying while warped doesn't kill them: they go back instead.
// On a block: TimeWarpBlocks (it goes back to where it was).
@EventBusSubscriber(modid = DustReferences.MODID)
public final class TimeWarp
{
    // Warps that ended inside an effect update (where moving the entity isn't safe): done on the next level tick
    private static final Set<UUID> DUE = new HashSet<>();

    private TimeWarp() {}

    public static void self(SpellCast cast, LivingEntity target)
    {
        entity(cast, target);
    }

    public static void entity(SpellCast cast, Entity target)
    {
        if (!(target instanceof LivingEntity living) || !living.isAlive() || PetGhosts.isGhost(living)) return;
        // Warped again: the first place still counts, only the time is renewed
        if (!living.hasData(DustAttachmentTypeRegistry.TIME_WARP)) living.setData(DustAttachmentTypeRegistry.TIME_WARP, snapshot(living));
        living.addEffect(new MobEffectInstance(DustEffectsRegistry.TIME_WARPED, cast.stats().duration(), 0), cast.caster());
        ServerLevel level = cast.level();
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, living.getX(), living.getY() + living.getBbHeight() / 2, living.getZ(), 30, 0.4, 0.6, 0.4, 0.05);
        level.playSound(null, living.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.6F, 1.8F);
    }

    private static TimeWarpSnapshot snapshot(LivingEntity living)
    {
        List<ItemStack> items = new ArrayList<>();
        int food = 20, xpLevel = 0, xpTotal = 0;
        float saturation = 5.0F, xpProgress = 0.0F;
        if (living instanceof Player player) {
            Inventory inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) items.add(inventory.getItem(slot).copy());
            food = player.getFoodData().getFoodLevel();
            saturation = player.getFoodData().getSaturationLevel();
            xpLevel = player.experienceLevel;
            xpProgress = player.experienceProgress;
            xpTotal = player.totalExperience;
        } else {
            for (EquipmentSlot slot : EquipmentSlot.values()) items.add(living.getItemBySlot(slot).copy());
        }
        return new TimeWarpSnapshot(living.level().dimension(), living.position(), living.getYRot(), living.getXRot(), living.getHealth(),
                food, saturation, xpLevel, xpProgress, xpTotal, items);
    }

    // ---- going back ----

    // Back to the snapshot (see the top). Its effect goes too, without coming back here (the snapshot is gone first).
    public static void warpBack(ServerLevel level, LivingEntity living)
    {
        TimeWarpSnapshot snap = living.getExistingDataOrNull(DustAttachmentTypeRegistry.TIME_WARP);
        if (snap == null) return;
        living.removeData(DustAttachmentTypeRegistry.TIME_WARP);
        living.removeEffect(DustEffectsRegistry.TIME_WARPED);
        Vec3 here = living.position();
        if (living instanceof Player player) {
            dropGained(level, player.getInventory(), snap.items(), here);
            player.getFoodData().setFoodLevel(snap.food());
            player.getFoodData().setSaturation(snap.saturation());
            player.experienceLevel = snap.xpLevel();
            player.experienceProgress = snap.xpProgress();
            player.totalExperience = snap.xpTotal();
        } else {
            EquipmentSlot[] slots = EquipmentSlot.values();
            for (int i = 0; i < slots.length && i < snap.items().size(); i++) {
                ItemStack now = living.getItemBySlot(slots[i]);
                if (now.isEmpty() || ItemStack.isSameItem(now, snap.items().get(i))) continue;
                drop(level, here, now.copy());
                living.setItemSlot(slots[i], ItemStack.EMPTY);
            }
        }
        living.setHealth(Math.max(1.0F, Math.min(living.getMaxHealth(), snap.health())));
        living.clearFire();
        living.resetFallDistance();
        living.setDeltaMovement(Vec3.ZERO);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, here.x, here.y + living.getBbHeight() / 2, here.z, 30, 0.4, 0.6, 0.4, 0.1);
        ServerLevel target = level.getServer().getLevel(snap.dimension());
        if (target == null) target = level;
        living.teleport(new TeleportTransition(target, snap.pos(), Vec3.ZERO, snap.yaw(), snap.pitch(), TeleportTransition.DO_NOTHING));
        target.sendParticles(ParticleTypes.REVERSE_PORTAL, snap.pos().x, snap.pos().y + living.getBbHeight() / 2, snap.pos().z, 30, 0.4, 0.6, 0.4, 0.1);
        target.playSound(null, net.minecraft.core.BlockPos.containing(snap.pos()), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 0.6F);
    }

    // What the inventory holds beyond what it held at the snapshot (matched by kind and counted) drops; what it no longer
    // holds isn't given back
    private static void dropGained(ServerLevel level, Inventory inventory, List<ItemStack> had, Vec3 at)
    {
        // How many of each snapshot stack are still owed (copies, so counting down doesn't change the snapshot)
        List<ItemStack> owed = new ArrayList<>();
        for (ItemStack stack : had) if (!stack.isEmpty()) owed.add(stack.copy());
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) continue;
            int kept = 0;
            for (ItemStack due : owed) {
                if (kept >= stack.getCount()) break;
                if (due.isEmpty() || !ItemStack.isSameItem(due, stack)) continue;
                int take = Math.min(due.getCount(), stack.getCount() - kept);
                due.shrink(take);
                kept += take;
            }
            int extra = stack.getCount() - kept;
            if (extra <= 0) continue;
            drop(level, at, stack.copyWithCount(extra));
            stack.shrink(extra);
        }
        inventory.setChanged();
    }

    private static void drop(ServerLevel level, Vec3 at, ItemStack stack)
    {
        ItemEntity item = new ItemEntity(level, at.x, at.y + 0.5, at.z, stack);
        item.setDefaultPickUpDelay();
        level.addFreshEntity(item);
    }

    // ---- when it ends ----

    // The effect ran out or was taken away: back on the next tick (this is inside the effect's own update)
    @SubscribeEvent
    public static void onExpired(MobEffectEvent.Expired event)
    {
        if (event.getEffectInstance() != null && event.getEffectInstance().getEffect().equals(DustEffectsRegistry.TIME_WARPED)) due(event.getEntity());
    }

    @SubscribeEvent
    public static void onRemoved(MobEffectEvent.Remove event)
    {
        if (event.getEffect().equals(DustEffectsRegistry.TIME_WARPED)) due(event.getEntity());
    }

    private static void due(LivingEntity living)
    {
        if (!living.level().isClientSide() && living.hasData(DustAttachmentTypeRegistry.TIME_WARP)) DUE.add(living.getUUID());
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event)
    {
        if (DUE.isEmpty() || !(event.getLevel() instanceof ServerLevel level)) return;
        for (UUID id : List.copyOf(DUE)) {
            if (level.getEntity(id) instanceof LivingEntity living) {
                DUE.remove(id);
                warpBack(level, living);
            }
        }
        // Ones no level has (logged out, unloaded) are forgotten here, once a tick: their snapshot is saved with them,
        // and onEntityTick sends them back when they're loaded again
        if (level.dimension() == net.minecraft.world.level.Level.OVERWORLD) DUE.removeIf(id -> notLoaded(level, id));
    }

    private static boolean notLoaded(ServerLevel any, UUID id)
    {
        for (ServerLevel level : any.getServer().getAllLevels()) if (level.getEntity(id) != null) return false;
        return true;
    }

    // A blow that would kill them sends them back instead. HIGHEST: before anything else treats it as a death.
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent event)
    {
        LivingEntity living = event.getEntity();
        if (!(living.level() instanceof ServerLevel level) || !living.hasData(DustAttachmentTypeRegistry.TIME_WARP)) return;
        if (event.getSource().is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)) return; // /kill still kills
        event.setCanceled(true);
        living.setHealth(1.0F);
        DUE.remove(living.getUUID());
        warpBack(level, living);
    }

    // Loaded again with a warp whose effect is gone (it ran out while they were away): back now
    @SubscribeEvent
    public static void onEntityTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Post event)
    {
        if (event.getEntity() instanceof LivingEntity living && living.tickCount % 20 == 0 && living.level() instanceof ServerLevel
                && living.hasData(DustAttachmentTypeRegistry.TIME_WARP) && !living.hasEffect(DustEffectsRegistry.TIME_WARPED)) {
            DUE.add(living.getUUID());
        }
    }
}
