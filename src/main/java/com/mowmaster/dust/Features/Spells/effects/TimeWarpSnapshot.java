package com.mowmaster.dust.Features.Spells.effects;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

// Where a creature or player was, and how, when a Time Warp was cast on them (TimeWarp): their place and facing, health,
// hunger and experience (a player's), and what they carried (a player's inventory slots, a creature's equipment slots,
// in EquipmentSlot order). Kept on them (the TIME_WARP attachment) until the warp ends.
public record TimeWarpSnapshot(ResourceKey<Level> dimension, Vec3 pos, float yaw, float pitch, float health, int food, float saturation,
                               int xpLevel, float xpProgress, int xpTotal, List<ItemStack> items)
{
    public static final TimeWarpSnapshot NONE = new TimeWarpSnapshot(Level.OVERWORLD, Vec3.ZERO, 0, 0, 0, 0, 0, 0, 0, 0, List.of());

    public static final Codec<TimeWarpSnapshot> CODEC = RecordCodecBuilder.create(i -> i.group(
            Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(TimeWarpSnapshot::dimension),
            Vec3.CODEC.fieldOf("pos").forGetter(TimeWarpSnapshot::pos),
            Codec.FLOAT.fieldOf("yaw").forGetter(TimeWarpSnapshot::yaw),
            Codec.FLOAT.fieldOf("pitch").forGetter(TimeWarpSnapshot::pitch),
            Codec.FLOAT.fieldOf("health").forGetter(TimeWarpSnapshot::health),
            Codec.INT.optionalFieldOf("food", 20).forGetter(TimeWarpSnapshot::food),
            Codec.FLOAT.optionalFieldOf("saturation", 5.0F).forGetter(TimeWarpSnapshot::saturation),
            Codec.INT.optionalFieldOf("xp_level", 0).forGetter(TimeWarpSnapshot::xpLevel),
            Codec.FLOAT.optionalFieldOf("xp_progress", 0.0F).forGetter(TimeWarpSnapshot::xpProgress),
            Codec.INT.optionalFieldOf("xp_total", 0).forGetter(TimeWarpSnapshot::xpTotal),
            ItemStack.OPTIONAL_CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(TimeWarpSnapshot::items)
    ).apply(i, TimeWarpSnapshot::new));
}
