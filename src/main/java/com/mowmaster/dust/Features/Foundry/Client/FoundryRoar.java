package com.mowmaster.dust.Features.Foundry.Client;

import com.mowmaster.dust.DustRegistries.DustSoundRegistry;
import com.mowmaster.dust.Features.DustComposition.DustElements;
import com.mowmaster.dust.Features.Foundry.FoundryBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.lang.ref.WeakReference;

// The roar of a lit Elemental Foundry's fire: one sound going round and round for as long as the foundry is lit and the player
// is near, following how hot it is (FoundryMotion.heat): a low murmur while it's asleep, swelling with each breath out at work.
// Muffled as its other sounds are (FoundryEffects.loudness), down to nothing. When the fire goes out it dies away, then stops.
public class FoundryRoar extends AbstractTickableSoundInstance
{
    static final double RANGE = 20;
    private static final float QUIETEST = 0.12F, LOUDEST = 0.6F;

    // Held weakly: FoundryEffects keeps the sound by its foundry, and would never forget the foundry otherwise
    private final WeakReference<FoundryBlockEntity> source;

    private FoundryRoar(FoundryBlockEntity foundry)
    {
        super(DustSoundRegistry.FOUNDRY_ROAR.get(), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
        this.source = new WeakReference<>(foundry);
        this.looping = true;
        this.delay = 0;
        this.volume = 0F;
        Vec3 middle = Vec3.atCenterOf(foundry.getBlockPos());
        this.x = middle.x;
        this.y = middle.y;
        this.z = middle.z;
    }

    // The foundry's roar, started if it isn't sounding and the player is near enough to hear it
    static @Nullable FoundryRoar keepGoing(@Nullable FoundryRoar roar, FoundryBlockEntity foundry)
    {
        if (roar != null && !roar.isStopped() && Minecraft.getInstance().getSoundManager().isActive(roar)) return roar;
        if (!FoundryEffects.isNear(foundry, RANGE)) return null;
        FoundryRoar started = new FoundryRoar(foundry);
        Minecraft.getInstance().getSoundManager().play(started);
        return started;
    }

    // It starts from silence (the sound engine doesn't bother with a silent sound otherwise)
    @Override
    public boolean canStartSilent()
    {
        return true;
    }

    @Override
    public void tick()
    {
        FoundryBlockEntity foundry = source.get();
        Level level = foundry == null ? null : foundry.getLevel();
        if (foundry == null || foundry.isRemoved() || level == null || level != Minecraft.getInstance().level || !FoundryEffects.isNear(foundry, RANGE)) {
            stop();
            return;
        }
        float heat = foundry.motion().heat.now();
        boolean lit = foundry.amount(DustElements.FIRE) > 0;
        float target = lit ? (QUIETEST + (LOUDEST - QUIETEST) * Math.max(0F, (heat - 0.42F) / 0.58F)) * FoundryEffects.loudness(foundry, level) : 0F;
        volume += (target - volume) * 0.15F;
        pitch = 0.85F + 0.25F * heat;
        if (!lit && volume < 0.01F) stop();
    }
}
