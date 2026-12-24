package com.mowmaster.dust.Features.Magic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustComposition.DustElements;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.List;

// A player's magic (a data attachment: DustAttachmentTypeRegistry.PLAYER_MAGIC; PlayerMagicHelper has the rules):
//   mana, maxMana       what spells spend to activate (MagicConfig)
//   attunements         the elements the player is attuned to (0 to 3; machines and research give these)
//   exhausted           they've paid for magic with their health (burning Alchemical Dust with no mana left) and
//                       need to sleep it off
//   awakened            they've slept after that and woken with their magic: mana regenerates, and the HUD shows
//   magicXp             experience towards their Magic Level (PlayerMagicHelper: spell levels gained, items fully
//                       researched). The level sets maxMana.
//   workedOut           how many items they've fully researched so far (each one gave a point of magicXp once)
// (Dust isn't kept here: it's in the containers the player wears, Features/DustStorage/Pouches. What was saved here from
// before those is dropped as it loads.)
// Immutable: every change makes a new one (the with... methods), which is what setting the attachment syncs. The
// regeneration timers are kept apart (ManaTimers), so ticking doesn't send this to the client every tick.
public record PlayerMagic(int mana, int maxMana, List<DustElement> attunements,
                          boolean exhausted, boolean awakened, int magicXp, int workedOut)
{
    public static final PlayerMagic DEFAULT = new PlayerMagic(MagicConfig.START_MAX_MANA, MagicConfig.START_MAX_MANA,
            List.of(), false, false, 0, 0);

    public PlayerMagic
    {
        attunements = List.copyOf(attunements);
    }

    public static final Codec<PlayerMagic> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("mana", MagicConfig.START_MAX_MANA).forGetter(PlayerMagic::mana),
            Codec.INT.optionalFieldOf("max_mana", MagicConfig.START_MAX_MANA).forGetter(PlayerMagic::maxMana),
            DustElements.CODEC.listOf().optionalFieldOf("attunements", List.of()).forGetter(PlayerMagic::attunements),
            Codec.BOOL.optionalFieldOf("exhausted", false).forGetter(PlayerMagic::exhausted),
            Codec.BOOL.optionalFieldOf("awakened", false).forGetter(PlayerMagic::awakened),
            Codec.INT.optionalFieldOf("magic_xp", 0).forGetter(PlayerMagic::magicXp),
            Codec.INT.optionalFieldOf("worked_out", 0).forGetter(PlayerMagic::workedOut)
    ).apply(instance, PlayerMagic::new));

    // Sent to the player's own client (the HUD reads it), through the same codec
    public static final StreamCodec<RegistryFriendlyByteBuf, PlayerMagic> STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public PlayerMagic withMana(int mana, int maxMana)
    {
        return new PlayerMagic(mana, maxMana, attunements, exhausted, awakened, magicXp, workedOut);
    }

    public PlayerMagic withAwakening(boolean exhausted, boolean awakened)
    {
        return new PlayerMagic(mana, maxMana, attunements, exhausted, awakened, magicXp, workedOut);
    }

    public PlayerMagic withMagicXp(int magicXp, int workedOut)
    {
        return new PlayerMagic(mana, maxMana, attunements, exhausted, awakened, magicXp, workedOut);
    }

    public PlayerMagic withAttunements(List<DustElement> attunements)
    {
        return new PlayerMagic(mana, maxMana, attunements, exhausted, awakened, magicXp, workedOut);
    }
}
