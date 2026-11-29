package com.mowmaster.dust.Features.Spells.effects;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustAttachmentTypeRegistry;
import com.mowmaster.dust.DustRegistries.DustEffectsRegistry;
import com.mowmaster.dust.Features.Spells.api.SpellCast;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

// Charm (the Creature + Soul fusion, SpellRegistries.FUSION_CREATURE_SOUL):
//   a creature   your ally for the spell's duration, like a pet: it fights whatever attacks you and whatever you attack,
//                never turns on you, and follows you about; hearts float over its head. If it dies while charmed it
//                leaves a ghost only you can bring back with Life (PetGhosts), and its charm ends there.
//   a player     can't harm you: anything they do to you hurts them instead, in full
//   yourself     Alluring: animals near you are friendly and follow you as if you held their favourite food
//   a block      nothing
// Bosses (the c:bosses tag, and Archons) and anything in a Rage can't be charmed. When a charm wears off (or is
// cured), the creature or player flies into a Rage for BERSERK_TICKS: Rage, Strength and Speed.
// Who charmed it is the CHARMER attachment; the CHARMED effect is how long it lasts.
@EventBusSubscriber(modid = DustReferences.MODID)
public final class Charm
{
    public static final int BERSERK_TICKS = 20 * 120;
    // How far it goes after what you fight, how near it stays, how far animals come to an Alluring player (blocks)
    private static final double GUARD_RANGE = 24;
    private static final double FOLLOW_DISTANCE = 5;
    private static final double ALLURE_RANGE = 12;

    private Charm() {}

    // Who charmed it (null: nobody)
    public static @Nullable UUID charmer(Entity entity)
    {
        return entity.getExistingDataOrNull(DustAttachmentTypeRegistry.CHARMER);
    }

    // ---- the spell ----

    public static void entity(SpellCast cast, Entity target)
    {
        LivingEntity caster = cast.caster();
        if (!(target instanceof LivingEntity living) || caster == null || target == caster || !living.isAlive() || PetGhosts.isGhost(living)) return;
        if (immune(living)) {
            if (caster instanceof Player player) player.sendOverlayMessage(Component.translatable("dust.charm.resists", living.getDisplayName()));
            return;
        }
        living.setData(DustAttachmentTypeRegistry.CHARMER, caster.getUUID());
        living.addEffect(new MobEffectInstance(DustEffectsRegistry.CHARMED, cast.stats().duration(), cast.stats().amplifier()), caster);
        if (living instanceof Mob mob) {
            if (mob.getTarget() == caster) mob.setTarget(null);
            if (mob instanceof NeutralMob neutral) neutral.stopBeingAngry();
        }
        hearts(cast.level(), living, 8);
        cast.level().playSound(null, living.blockPosition(), SoundEvents.ALLAY_ITEM_GIVEN, SoundSource.NEUTRAL, 1.0F, 1.2F);
    }

    public static void self(SpellCast cast, LivingEntity target)
    {
        EffectHelper.give(cast, target, DustEffectsRegistry.ALLURING);
    }

    // Bosses, and anything raging
    private static boolean immune(LivingEntity living)
    {
        return living.is(Tags.EntityTypes.BOSSES) || living instanceof com.mowmaster.dust.Features.Bosses.ArchonEntity
                || living.hasEffect(DustEffectsRegistry.RAGE);
    }

    // Ends a charm quietly (no Rage after): it died and became a ghost, say
    public static void release(LivingEntity living)
    {
        living.removeData(DustAttachmentTypeRegistry.CHARMER);
        living.removeEffect(DustEffectsRegistry.CHARMED);
    }

    // The charm wore off (or was cured): the charmer forgotten, and a Rage
    private static void wearOff(LivingEntity living)
    {
        if (charmer(living) == null) return;
        living.removeData(DustAttachmentTypeRegistry.CHARMER);
        living.addEffect(new MobEffectInstance(DustEffectsRegistry.RAGE, BERSERK_TICKS, 0));
        living.addEffect(new MobEffectInstance(MobEffects.STRENGTH, BERSERK_TICKS, 0));
        living.addEffect(new MobEffectInstance(MobEffects.SPEED, BERSERK_TICKS, 0));
        if (living.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.ANGRY_VILLAGER, living.getX(), living.getY() + living.getBbHeight() + 0.3, living.getZ(), 4, 0.3, 0.2, 0.3, 0);
        }
    }

    private static void hearts(ServerLevel level, LivingEntity living, int count)
    {
        level.sendParticles(ParticleTypes.HEART, living.getX(), living.getY() + living.getBbHeight() + 0.4, living.getZ(), count, 0.3, 0.2, 0.3, 0);
    }

    // On the charmer's side: its own pets and the others it has charmed
    private static boolean allied(UUID charmer, Entity other)
    {
        if (other.getUUID().equals(charmer)) return true;
        if (charmer.equals(charmer(other))) return true;
        return other instanceof OwnableEntity ownable && ownable.getOwnerReference() != null && charmer.equals(ownable.getOwnerReference().getUUID());
    }

    // ---- while charmed ----

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event)
    {
        if (!(event.getEntity() instanceof LivingEntity living) || !(living.level() instanceof ServerLevel level)) return;
        if (living instanceof Player player && player.hasEffect(DustEffectsRegistry.ALLURING) && player.tickCount % 5 == 0) allure(level, player);
        UUID charmer = charmer(living);
        if (charmer == null) return;
        // Charmed, but its charm has gone (cured some way that sent no event, or loaded after it ran out): it wears off
        if (!living.hasEffect(DustEffectsRegistry.CHARMED)) {
            wearOff(living);
            return;
        }
        if (living.tickCount % 20 == 0) hearts(level, living, 1);
        if (!(living instanceof Mob mob) || living.tickCount % 10 != 0) return;
        Player owner = level.getPlayerByUUID(charmer);
        if (owner == null || !owner.isAlive()) return;
        // Its target: whatever lately hurt the charmer, or whatever the charmer lately hurt
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive() || allied(charmer, target)) {
            mob.setTarget(null);
            LivingEntity foe = foe(owner, mob, charmer);
            if (foe != null) mob.setTarget(foe);
        }
        // Nothing to fight: it stays near its charmer
        if (mob.getTarget() == null && mob.distanceToSqr(owner) > FOLLOW_DISTANCE * FOLLOW_DISTANCE) {
            mob.getNavigation().moveTo(owner, 1.2);
        }
    }

    private static @Nullable LivingEntity foe(Player owner, Mob mob, UUID charmer)
    {
        long now = owner.tickCount;
        for (LivingEntity candidate : new LivingEntity[] {
                now - owner.getLastHurtByMobTimestamp() < 200 ? owner.getLastHurtByMob() : null,
                now - owner.getLastHurtMobTimestamp() < 200 ? owner.getLastHurtMob() : null}) {
            if (candidate == null || candidate == mob || !candidate.isAlive() || allied(charmer, candidate)) continue;
            if (candidate.distanceToSqr(mob) > GUARD_RANGE * GUARD_RANGE) continue;
            return candidate;
        }
        return null;
    }

    // Alluring: animals near the player come over, and look at them
    private static void allure(ServerLevel level, Player player)
    {
        for (Animal animal : level.getEntitiesOfClass(Animal.class, player.getBoundingBox().inflate(ALLURE_RANGE), Animal::isAlive)) {
            if (animal.isLeashed() || animal.isPassenger() || animal.isVehicle()) continue;
            animal.getLookControl().setLookAt(player, 30.0F, 30.0F);
            if (animal.distanceToSqr(player) > 2.5 * 2.5) animal.getNavigation().moveTo(player, 1.1);
            else animal.getNavigation().stop();
            if (animal.getTarget() == player) animal.setTarget(null);
            if (level.getRandom().nextInt(40) == 0) hearts(level, animal, 1);
        }
    }

    // A charmed creature never turns on its charmer or the charmer's side; an Alluring player's animals are friendly
    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event)
    {
        LivingEntity next = event.getNewAboutToBeSetTarget();
        if (next == null) return;
        UUID charmer = charmer(event.getEntity());
        if (charmer != null && allied(charmer, next)) {
            event.setCanceled(true);
            return;
        }
        if (event.getEntity() instanceof Animal && next instanceof Player player && player.hasEffect(DustEffectsRegistry.ALLURING)) event.setCanceled(true);
    }

    // A charmed creature or player can't hurt its charmer: a creature's blow does nothing, a player's hurts them instead
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event)
    {
        Entity attacker = event.getSource().getEntity();
        if (!(attacker instanceof LivingEntity living) || attacker == event.getEntity()) return;
        UUID charmer = charmer(living);
        if (charmer == null || !charmer.equals(event.getEntity().getUUID())) return;
        event.setCanceled(true);
        if (living instanceof Player player && player.level() instanceof ServerLevel level) {
            player.hurtServer(level, level.damageSources().magic(), event.getAmount());
        }
    }

    // ---- when it ends ----

    @SubscribeEvent
    public static void onExpired(MobEffectEvent.Expired event)
    {
        if (event.getEffectInstance() != null && event.getEffectInstance().getEffect().equals(DustEffectsRegistry.CHARMED)) wearOff(event.getEntity());
    }

    @SubscribeEvent
    public static void onRemoved(MobEffectEvent.Remove event)
    {
        if (event.getEffect().equals(DustEffectsRegistry.CHARMED)) wearOff(event.getEntity());
    }
}
