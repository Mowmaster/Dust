package com.mowmaster.dust.Features.Golems;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

// Which Work Rune: its block space and the side it's on (a Golem Wand's picked rune, a golem's job's rune)
public record RuneRef(BlockPos space, Direction side)
{
    public static final Codec<RuneRef> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockPos.CODEC.fieldOf("space").forGetter(RuneRef::space),
            Direction.CODEC.fieldOf("side").forGetter(RuneRef::side)
    ).apply(i, RuneRef::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, RuneRef> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, RuneRef::space,
            Direction.STREAM_CODEC, RuneRef::side,
            RuneRef::new);

    public static RuneRef of(WorkRune rune)
    {
        return new RuneRef(rune.space(), rune.side());
    }

    public boolean is(WorkRune rune)
    {
        return rune.at(space, side);
    }
}
