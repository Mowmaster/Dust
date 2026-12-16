package com.mowmaster.dust.Features.Spells.effects;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustEffectsRegistry;
import com.mowmaster.dust.Features.EffectScrolls.DustEffects.DustDamageTypes;
import com.mowmaster.dust.Features.Spells.api.SpellCast;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

// A Fire spell on a creature: Scorch stacks that burn it.
//   Potency   stacks a hit adds: STACKS_PER_POTENCY a potency (5 at potency 1)
//   Damage    the burn each second (the spell's damage: a heart at potency 1, half a heart more a Damage level)
//   Duration  how long each stack lasts: a fifth of the spell's duration (a second by default, 4 ticks more a Duration
//             level). The stacks burn off one at a time: when the newest has lasted that long, it goes, and the next
//             one starts its time.
// At MAX_STACKS it explodes (as the old Scorch did) and the stacks are gone. Water puts it out; milk cures it (it shows
// as the Scorching effect, its level the stacks). Fire-immune creatures don't take stacks.
// Kept in memory only (a burn lasts seconds): on a restart the burning just stops.
@EventBusSubscriber(modid = DustReferences.MODID)
public final class Scorching
{
    public static final int STACKS_PER_POTENCY = 5;
    public static final int MAX_STACKS = 100;
    private static final float EXPLOSION_RADIUS = 3.0F;
    private static final float EXPLOSION_DAMAGE = 10.0F;
    private static final int MIN_STACK_TICKS = 10;

    // One creature's burn: how many stacks, how long each lasts, the burn a second, who set it, and the ticks the
    // newest stack has left
    private static final class Burn
    {
        int stacks;
        int stackTicks;
        float damagePerSecond;
        @Nullable Entity caster;
        int ticksLeft;
        int shownStacks;
    }

    // WeakHashMap: a creature unloaded or gone is dropped without us holding on to it. Server thread only.
    private static final Map<LivingEntity, Burn> BURNING = new WeakHashMap<>();

    private Scorching() {}

    public static void scorch(SpellCast cast, LivingEntity target)
    {
        if (target.fireImmune() || !(target.level() instanceof ServerLevel level)) return;
        Burn burn = BURNING.computeIfAbsent(target, key -> new Burn());
        burn.stacks += Math.max(1, Math.round(STACKS_PER_POTENCY * cast.stats().potency()));
        // The strongest burn and the longest stacks of the hits so far
        burn.stackTicks = Math.max(burn.stackTicks, Math.max(MIN_STACK_TICKS, cast.stats().duration() / 5));
        burn.damagePerSecond = Math.max(burn.damagePerSecond, cast.stats().damage());
        if (cast.caster() != null) burn.caster = cast.caster();
        burn.ticksLeft = burn.stackTicks;
        level.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY() + target.getBbHeight() / 2, target.getZ(), 8,
                target.getBbWidth() / 2, target.getBbHeight() / 3, target.getBbWidth() / 2, 0.02);
        if (burn.stacks >= MAX_STACKS) {
            BURNING.remove(target);
            target.removeEffect(DustEffectsRegistry.SCORCHING);
            explode(level, target, burn);
            return;
        }
        show(target, burn);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event)
    {
        if (BURNING.isEmpty()) return;
        // A copy: hurting a creature can set off things that scorch another
        for (Map.Entry<LivingEntity, Burn> entry : new ArrayList<>(BURNING.entrySet())) {
            LivingEntity target = entry.getKey();
            Burn burn = entry.getValue();
            if (target == null) continue;
            if (BURNING.get(target) != burn) continue;
            if (!target.isAlive() || target.isRemoved() || !(target.level() instanceof ServerLevel level)) {
                BURNING.remove(target);
                continue;
            }
            // Cured (milk), or put out by water
            if (burn.shownStacks > 0 && !target.hasEffect(DustEffectsRegistry.SCORCHING)) {
                BURNING.remove(target);
                continue;
            }
            if (target.isInWater()) {
                BURNING.remove(target);
                target.removeEffect(DustEffectsRegistry.SCORCHING);
                level.playSound(null, target.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.NEUTRAL, 0.5F, 1.6F);
                continue;
            }
            // A second's burn
            if (target.tickCount % 20 == 0) {
                target.hurtServer(level, DustDamageTypes.create(level, DustDamageTypes.SCORCH_KEY, burn.caster), burn.damagePerSecond);
            }
            if (target.tickCount % 5 == 0) {
                level.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY() + target.getBbHeight() / 2, target.getZ(),
                        1 + Math.min(4, burn.stacks / 20), target.getBbWidth() / 3, target.getBbHeight() / 3, target.getBbWidth() / 3, 0.01);
            }
            // The newest stack burns off; the next one starts its time
            if (--burn.ticksLeft <= 0) {
                burn.stacks--;
                burn.ticksLeft = burn.stackTicks;
                if (burn.stacks <= 0) {
                    BURNING.remove(target);
                    target.removeEffect(DustEffectsRegistry.SCORCHING);
                    continue;
                }
                show(target, burn);
            }
        }
    }

    // The Scorching effect, its level the stacks and its time what's left of all of them (taken off and put back, as a
    // lower level doesn't replace a higher one)
    private static void show(LivingEntity target, Burn burn)
    {
        int ticks = burn.ticksLeft + (burn.stacks - 1) * burn.stackTicks;
        target.removeEffect(DustEffectsRegistry.SCORCHING);
        target.addEffect(new MobEffectInstance(DustEffectsRegistry.SCORCHING, ticks + 1, burn.stacks - 1, false, false, true), burn.caster);
        burn.shownStacks = burn.stacks;
    }

    private static void explode(ServerLevel level, LivingEntity target, Burn burn)
    {
        SpellExplosions.explode(level, target, target.getX(), target.getY(), target.getZ(), EXPLOSION_RADIUS, Level.ExplosionInteraction.NONE);
        target.hurtServer(level, DustDamageTypes.create(level, DustDamageTypes.IGNITION_KEY, burn.caster), EXPLOSION_DAMAGE);
    }
}
