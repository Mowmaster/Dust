package com.mowmaster.dust.DustRegistries;

import com.mowmaster.dust.DustReferences;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// The mod's own sound events. Each one's sounds (and their volume) are listed in assets/dust/sounds.json under its
// name. createVariableRangeEvent: heard further away the louder it's played, like most sounds.
public final class DustSoundRegistry
{
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS = DeferredRegister.create(Registries.SOUND_EVENT, DustReferences.MODID);

    // A spell's explosion: vanilla's explosion sounds, played quieter. Explosions are played at volume 4.0 (which sets
    // how far they're heard); the sound's volume in sounds.json multiplies that, and the result is capped at 1.0 (full
    // loudness), so it has to be under 0.25 to be quieter at all: 0.1 makes 40%.
    public static final DeferredHolder<SoundEvent, SoundEvent> SPELL_EXPLOSION = SOUND_EVENTS.register("spell_explosion",
            id -> SoundEvent.createVariableRangeEvent(id));

    // The Elemental Foundry's (Features/Foundry/Client/FoundryEffects): coming to life; its roar, going round for as long as
    // it's lit (dust's own sound, sounds/foundry/roar.ogg: it ends the way it starts); its bellows filling and emptying, and the
    // fire they blow on; its heart; machinery; ores being crushed; its jaws; spitting things out, swallowing them; and the
    // rumble of a foundry that has eaten well. All but the roar are the game's own sounds, played lower and quieter.
    public static final DeferredHolder<SoundEvent, SoundEvent> FOUNDRY_BORN = foundry("born");
    public static final DeferredHolder<SoundEvent, SoundEvent> FOUNDRY_ROAR = foundry("roar");
    public static final DeferredHolder<SoundEvent, SoundEvent> FOUNDRY_BREATHE_IN = foundry("breathe_in");
    public static final DeferredHolder<SoundEvent, SoundEvent> FOUNDRY_BREATHE_OUT = foundry("breathe_out");
    public static final DeferredHolder<SoundEvent, SoundEvent> FOUNDRY_FIRE = foundry("fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> FOUNDRY_HEARTBEAT = foundry("heartbeat");
    public static final DeferredHolder<SoundEvent, SoundEvent> FOUNDRY_CLANK = foundry("clank");
    public static final DeferredHolder<SoundEvent, SoundEvent> FOUNDRY_CRUNCH = foundry("crunch");
    public static final DeferredHolder<SoundEvent, SoundEvent> FOUNDRY_JAW_OPEN = foundry("jaw_open");
    public static final DeferredHolder<SoundEvent, SoundEvent> FOUNDRY_JAW_SHUT = foundry("jaw_shut");
    public static final DeferredHolder<SoundEvent, SoundEvent> FOUNDRY_SPIT = foundry("spit");
    public static final DeferredHolder<SoundEvent, SoundEvent> FOUNDRY_GULP = foundry("gulp");
    public static final DeferredHolder<SoundEvent, SoundEvent> FOUNDRY_CONTENT = foundry("content");

    private static DeferredHolder<SoundEvent, SoundEvent> foundry(String name)
    {
        return SOUND_EVENTS.register("foundry." + name, id -> SoundEvent.createVariableRangeEvent(id));
    }

    private DustSoundRegistry() {}

    public static void register(IEventBus eventBus)
    {
        SOUND_EVENTS.register(eventBus);
    }
}
