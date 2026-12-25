package com.mowmaster.dust.Features.Foundry.Client;

import com.mowmaster.dust.DustClientConfig;
import com.mowmaster.dust.DustDataGen.DustTags;
import com.mowmaster.dust.DustRegistries.DustSoundRegistry;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustComposition.DustElements;
import com.mowmaster.dust.Features.Facades.FacadeBlock;
import com.mowmaster.dust.Features.Foundry.FoundryBlockEntity;
import com.mowmaster.dust.Features.Foundry.FoundryLayout;
import com.mowmaster.dust.Features.Foundry.FoundryMotion;
import com.mowmaster.mowlib.util.SafeConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

// What an Elemental Foundry sounds like, and what comes off it, on each client by itself, in step with how it moves
// (FoundryMotion):
//   the roar of its fire all the time it's lit (FoundryRoar), rising as it works
//   working: its bellows, the fire they blow on, machinery clanking to the beat of its breath, ore crunching while it has
//   Fracture dust, its jaws and what it spits; smoke thrown up both chimneys with each breath out, embers from the hopper, Air
//   and Fracture dust round the bellows and the rollers
//   asleep: a slow heartbeat, and a wisp of smoke now and then
// Muffled by wool: each of the nine blocks right under it that's wool (#dust:foundry/muffling, or a facade that looks like it)
// takes an eighth of the loudness away, so eight of them (with a tube in the ninth) silence it. The client config's
// foundry.volume turns every foundry up or down.
public final class FoundryEffects
{
    private static final float PER_WOOL = 1 / 8F;
    // How near the player has to be for any of this (blocks)
    private static final double SEEN_FROM = 40;
    // How often the wool is looked at again (ticks)
    private static final int LISTEN_AGAIN = 20;
    // The least time between two spitting sounds (ticks)
    private static final int SPIT_AGAIN = 6;
    // How long a meal has to be for it to rumble contentedly at the end (breaths)
    private static final int GOOD_MEAL = 4;

    // What each foundry near the player is doing, forgotten with its block entity (WeakHashMap)
    private static final Map<FoundryBlockEntity, Heard> HEARD = new WeakHashMap<>();

    private static final class Heard
    {
        float loudness = -1;
        int listened;
        int breaths;
        boolean worked;
        long spat;
        FoundryRoar roar;
    }

    private FoundryEffects() {}

    // How loud a foundry is, 0-1 (and up to 2 if the player has turned them up)
    static float loudness(FoundryBlockEntity foundry, Level level)
    {
        Heard heard = HEARD.computeIfAbsent(foundry, key -> new Heard());
        if (heard.loudness < 0 || --heard.listened <= 0) {
            heard.listened = LISTEN_AGAIN;
            int wool = 0;
            for (BlockPos pos : FoundryLayout.under(foundry.getBlockPos(), foundry.facing())) {
                BlockState state = level.getBlockState(pos);
                BlockState look = state.getBlock() instanceof FacadeBlock ? FacadeBlock.lookAt(level, pos) : null;
                if ((look == null ? state : look).is(DustTags.Blocks.FOUNDRY_MUFFLING)) wool++;
            }
            heard.loudness = Math.max(0F, 1 - wool * PER_WOOL) * SafeConfig.get(DustClientConfig.FOUNDRY_VOLUME) / 100F;
        }
        return heard.loudness;
    }

    // Once a tick (FoundryBlockEntity.clientTick)
    public static void tick(FoundryBlockEntity foundry, Level level)
    {
        // (Nothing to hear or see from far off)
        if (!isNear(foundry, SEEN_FROM)) return;
        FoundryMotion motion = foundry.motion();
        RandomSource random = level.getRandom();
        boolean lit = foundry.amount(DustElements.FIRE) > 0;
        boolean fracture = foundry.amount(DustElements.FRACTURE) > 0, air = foundry.amount(DustElements.AIR) > 0;
        float loud = loudness(foundry, level);
        Heard heard = HEARD.get(foundry);
        if (lit) heard.roar = FoundryRoar.keepGoing(heard.roar, foundry);

        if (motion.beat()) play(foundry, level, DustSoundRegistry.FOUNDRY_HEARTBEAT, 24, 28, 8, motion.working() ? 0.7F : 0.4F, 1F, loud);
        if (motion.jawOpened()) play(foundry, level, DustSoundRegistry.FOUNDRY_JAW_OPEN, 24, 9, 2, 0.8F, 1F, loud);
        if (motion.jawShut()) play(foundry, level, DustSoundRegistry.FOUNDRY_JAW_SHUT, 24, 9, 2, 0.8F, 1F, loud);

        if (motion.breatheIn()) {
            heard.breaths++;
            play(foundry, level, DustSoundRegistry.FOUNDRY_BREATHE_IN, 24, 32, 24, 0.8F, 1F, loud);
            play(foundry, level, DustSoundRegistry.FOUNDRY_CLANK, 8, 30, 24, 0.7F, 1F, loud);
        }
        if (motion.breatheOut()) {
            play(foundry, level, DustSoundRegistry.FOUNDRY_BREATHE_OUT, 24, 32, 24, 0.9F, 1F, loud);
            play(foundry, level, DustSoundRegistry.FOUNDRY_FIRE, 24, 10, 8, 0.8F, 1F, loud);
            play(foundry, level, DustSoundRegistry.FOUNDRY_CLANK, 40, 44, 24, 0.6F, 0.85F, loud);
            for (int x : new int[] {8, 39}) {
                for (int i = 0; i < 2; i++) puff(foundry, level, ParticleTypes.CAMPFIRE_COSY_SMOKE, x + 0.5F, 71, 43, 2, 0.09 + random.nextDouble() * 0.04);
                puff(foundry, level, ParticleTypes.LAVA, x + 0.5F, 70, 43, 1, 0);
            }
        }

        if (motion.working()) {
            // Machinery, on the off beats of the breath
            if (motion.ticks() % 10 == 5) play(foundry, level, DustSoundRegistry.FOUNDRY_CLANK, 24, 36, 46, 0.35F, 1.15F, loud);
            if (fracture && motion.ticks() % 7 == 0) play(foundry, level, DustSoundRegistry.FOUNDRY_CRUNCH, 24, 54, 20, 0.6F, 1F, loud);
            // What's going down between the rollers
            if (motion.ticks() % 2 == 0 && foundry.breathShare(0) < 0.7F) {
                BlockState crumbs = foundry.chewing().getItem() instanceof BlockItem item ? item.getBlock().defaultBlockState() : Blocks.COAL_BLOCK.defaultBlockState();
                puff(foundry, level, new BlockParticleOption(ParticleTypes.BLOCK, crumbs), 14 + random.nextInt(20), 57, 16 + random.nextInt(8), 1, 0.1);
            }
            if (random.nextInt(3) == 0) puff(foundry, level, ParticleTypes.SMALL_FLAME, 12 + random.nextInt(24), 57, 12 + random.nextInt(16), 1, 0.04);
            if (random.nextInt(8) == 0) puff(foundry, level, ParticleTypes.SMALL_FLAME, 15 + random.nextInt(18), 8, 3, 1, 0.01);
            if (fracture && random.nextInt(2) == 0) puff(foundry, level, dust(DustElements.FRACTURE), 14 + random.nextInt(20), 58, 14 + random.nextInt(12), 2, 0.05);
            if (air && random.nextInt(2) == 0) puff(foundry, level, dust(DustElements.AIR), random.nextBoolean() ? 0 : 48, 22 + random.nextInt(22), 12 + random.nextInt(24), 1, 0.02);
            heard.worked = true;
        } else {
            // It has eaten its fill
            if (heard.worked && lit) {
                if (heard.breaths >= GOOD_MEAL) {
                    play(foundry, level, DustSoundRegistry.FOUNDRY_CONTENT, 24, 12, 4, 0.8F, 1F, loud);
                    for (int x : new int[] {8, 39}) puff(foundry, level, ParticleTypes.CAMPFIRE_COSY_SMOKE, x + 0.5F, 71, 43, 0, 0.06);
                }
                heard.breaths = 0;
            }
            heard.worked = false;
            if (lit && random.nextInt(24) == 0) puff(foundry, level, ParticleTypes.SMOKE, random.nextBoolean() ? 8.5F : 39.5F, 70, 43, 1, 0.03);
            if (lit && random.nextInt(50) == 0) puff(foundry, level, ParticleTypes.SMALL_FLAME, 15 + random.nextInt(18), 7, 3, 1, 0.005);
        }
    }

    // Something the server says has just happened (FoundryBlockEntity.triggerEvent)
    public static void happened(FoundryBlockEntity foundry, Level level, int event)
    {
        float loud = loudness(foundry, level);
        RandomSource random = level.getRandom();
        switch (event) {
            case FoundryBlockEntity.EVENT_BORN -> {
                play(foundry, level, DustSoundRegistry.FOUNDRY_BORN, 24, 32, 24, 1F, 1F, loud);
                play(foundry, level, DustSoundRegistry.FOUNDRY_FIRE, 24, 10, 8, 1F, 0.8F, loud);
            }
            case FoundryBlockEntity.EVENT_SPIT -> {
                foundry.motion().spit();
                // Not with every mouthful: they come faster than the sound is long
                Heard heard = HEARD.get(foundry);
                if (level.getGameTime() - heard.spat >= SPIT_AGAIN) {
                    heard.spat = level.getGameTime();
                    play(foundry, level, DustSoundRegistry.FOUNDRY_SPIT, 24, 9, 0, 0.6F, 1F, loud);
                }
                Vec3 out = foundry.facing().getUnitVec3().scale(0.08);
                // Steam and a lick of flame
                for (int i = 0; i < 5; i++) {
                    Vec3 at = point(foundry, 15 + random.nextInt(18), 7 + random.nextInt(6), 0);
                    level.addParticle(i < 2 ? ParticleTypes.FLAME : ParticleTypes.WHITE_SMOKE, at.x, at.y, at.z, out.x + spread(random), 0.01 + random.nextDouble() * 0.03, out.z + spread(random));
                }
                Vec3 lips = point(foundry, 24, 9, -1);
                level.addParticle(ParticleTypes.LAVA, lips.x, lips.y, lips.z, 0, 0, 0);
            }
            case FoundryBlockEntity.EVENT_GULP -> {
                play(foundry, level, DustSoundRegistry.FOUNDRY_GULP, 24, 56, 20, 0.7F, 1F, loud);
                for (int i = 0; i < 4; i++) puff(foundry, level, ParticleTypes.WHITE_SMOKE, 14 + random.nextInt(20), 57, 14 + random.nextInt(12), 1, 0.04);
            }
            default -> {}
        }
    }

    private static double spread(RandomSource random)
    {
        return (random.nextDouble() - 0.5) * 0.05;
    }

    private static Vec3 point(FoundryBlockEntity foundry, float x, float y, float z)
    {
        return FoundryLayout.point(foundry.getBlockPos(), foundry.facing(), x, y, z);
    }

    // A particle at a point on it (pixels), strayed a little (pixels), rising
    private static void puff(FoundryBlockEntity foundry, Level level, ParticleOptions particle, float x, float y, float z, float stray, double up)
    {
        RandomSource random = level.getRandom();
        Vec3 at = point(foundry, x + (random.nextFloat() * 2 - 1) * stray, y, z + (random.nextFloat() * 2 - 1) * stray);
        level.addParticle(particle, at.x, at.y, at.z, spread(random) * 0.3, up, spread(random) * 0.3);
    }

    private static ParticleOptions dust(DustElement element)
    {
        return new DustParticleOptions(element.color(), 0.7F);
    }

    // A sound from a point on it (pixels), its pitch a little different each time
    private static void play(FoundryBlockEntity foundry, Level level, Supplier<SoundEvent> sound, float x, float y, float z, float volume, float pitch, float loud)
    {
        if (volume * loud <= 0.01F) return;
        Vec3 at = point(foundry, x, y, z);
        level.playLocalSound(at.x, at.y, at.z, sound.get(), SoundSource.BLOCKS, volume * loud, pitch * (0.93F + level.getRandom().nextFloat() * 0.14F), false);
    }

    // Whether the player is within this many blocks of it
    static boolean isNear(FoundryBlockEntity foundry, double range)
    {
        var player = Minecraft.getInstance().player;
        return player != null && player.position().closerThan(Vec3.atCenterOf(foundry.getBlockPos()), range);
    }
}
