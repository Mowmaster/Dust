package com.mowmaster.dust.Features.Spells.Client;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.mowlib.client.OutlineRenderer;
import com.mowmaster.mowlib.client.TimedOutlines;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Blocks outlined for a while (a spell tree's lines, a Work Rune's links): MowLib's TimedOutlines (0.0.9), which leaves
// its last outlines on screen for good once its time is up. The frame's render state is kept from one frame to the next,
// and TimedOutlines only ever writes to it while it has something to draw; this one clears it first, every frame.
// Uses MowLib's Outline record and OutlineRenderer; go back to TimedOutlines once MowLib clears it too.
@EventBusSubscriber(modid = DustReferences.MODID, value = Dist.CLIENT)
public final class BlockOutlines
{
    private record Group(ResourceKey<Level> dimension, long until, List<TimedOutlines.Outline> outlines) {}

    private static final ContextKey<List<OutlineRenderer.Outline>> DRAWN = new ContextKey<>(Identifier.fromNamespaceAndPath(DustReferences.MODID, "block_outlines"));
    private static final Map<Identifier, Group> GROUPS = new LinkedHashMap<>();

    private BlockOutlines() {}

    // Outlines these blocks for this many ticks, replacing what the group showed before
    public static void show(Identifier group, Level level, List<TimedOutlines.Outline> outlines, int ticks)
    {
        GROUPS.put(group, new Group(level.dimension(), level.getGameTime() + ticks, List.copyOf(outlines)));
    }

    public static void clear(Identifier group)
    {
        GROUPS.remove(group);
    }

    @SubscribeEvent
    public static void extract(ExtractLevelRenderStateEvent event)
    {
        event.getRenderState().setRenderData(DRAWN, null);
        if (GROUPS.isEmpty()) return;
        ClientLevel level = event.getLevel();
        GROUPS.values().removeIf(group -> group.dimension() != level.dimension() || level.getGameTime() > group.until());
        List<OutlineRenderer.Outline> drawn = new ArrayList<>();
        for (Group group : GROUPS.values()) {
            for (TimedOutlines.Outline outline : group.outlines()) {
                if (!level.isLoaded(outline.pos())) continue;
                VoxelShape shape = level.getBlockState(outline.pos()).getShape(level, outline.pos());
                if (!shape.isEmpty()) drawn.add(new OutlineRenderer.Outline(outline.pos(), shape, outline.color(), OutlineRenderer.DEFAULT_LINE_WIDTH));
            }
        }
        if (!drawn.isEmpty()) event.getRenderState().setRenderData(DRAWN, drawn);
    }

    @SubscribeEvent
    public static void submit(SubmitCustomGeometryEvent event)
    {
        List<OutlineRenderer.Outline> drawn = event.getLevelRenderState().getRenderData(DRAWN);
        if (drawn != null) OutlineRenderer.submit(event, drawn);
    }
}
