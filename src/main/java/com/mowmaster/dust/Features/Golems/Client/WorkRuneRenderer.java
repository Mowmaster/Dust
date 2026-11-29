package com.mowmaster.dust.Features.Golems.Client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.Features.Golems.GolemWandItem;
import com.mowmaster.dust.Features.Golems.RuneRef;
import com.mowmaster.dust.Features.Golems.RuneType;
import com.mowmaster.dust.Features.Golems.WorkRune;
import com.mowmaster.dust.Features.Golems.WorkRunes;
import com.mowmaster.mowlib.client.TimedOutlines;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

// Work Runes, as the player sees them: only while a Golem Wand is in the hotbar or offhand, or a helmet grants reading
// (GolemWandItem.showsRunes). Each is a glowing glyph (textures/golem/rune/
// <type>.png, in its dye's colour if it's been dyed) laid against its side of its block space, 12 pixels across. The rune the wand has picked is outlined, with
// the inventories it's linked to (MowLib's TimedOutlines). Runes come from the chunks' synced data (WorkRunes); drawn in
// 26.x's two steps (extract, then submit), as StickyPatchRenderer does.
@EventBusSubscriber(modid = DustReferences.MODID, value = Dist.CLIENT)
public final class WorkRuneRenderer
{
    private static final int CHUNK_RADIUS = 4;
    private static final float LIFT = 0.004F;
    private static final Map<RuneType, RenderType> TYPES = new EnumMap<>(RuneType.class);
    private static final Identifier OUTLINES = Identifier.fromNamespaceAndPath(DustReferences.MODID, "work_runes");
    private static final ContextKey<List<WorkRune>> RUNES = new ContextKey<>(Identifier.fromNamespaceAndPath(DustReferences.MODID, "work_runes"));

    static {
        for (RuneType type : RuneType.values()) {
            TYPES.put(type, RenderTypes.entityTranslucent(Identifier.fromNamespaceAndPath(DustReferences.MODID, "textures/golem/rune/" + type.id + ".png")));
        }
    }

    private WorkRuneRenderer() {}

    private static boolean showingRunes()
    {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && GolemWandItem.showsRunes(player);
    }

    @SubscribeEvent
    public static void onExtract(ExtractLevelRenderStateEvent event)
    {
        if (!showingRunes()) return;
        ClientLevel level = event.getLevel();
        BlockPos camera = BlockPos.containing(event.getCamera().position());
        int cx = camera.getX() >> 4, cz = camera.getZ() >> 4;
        List<WorkRune> runes = new ArrayList<>();
        for (int x = cx - CHUNK_RADIUS; x <= cx + CHUNK_RADIUS; x++) {
            for (int z = cz - CHUNK_RADIUS; z <= cz + CHUNK_RADIUS; z++) {
                // false: only chunks the client already has
                if (level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) instanceof LevelChunk chunk) runes.addAll(WorkRunes.of(chunk).runes());
            }
        }
        if (!runes.isEmpty()) event.getRenderState().setRenderData(RUNES, runes);
    }

    @SubscribeEvent
    public static void onSubmit(SubmitCustomGeometryEvent event)
    {
        List<WorkRune> runes = event.getLevelRenderState().getRenderData(RUNES);
        if (runes == null) return;
        Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
        PoseStack poseStack = event.getPoseStack();
        for (WorkRune rune : runes) {
            poseStack.pushPose();
            // Positions are drawn relative to the camera
            poseStack.translate(rune.space().getX() - camera.x, rune.space().getY() - camera.y, rune.space().getZ() - camera.z);
            int color = rune.color() >= 0 ? net.minecraft.world.item.DyeColor.values()[rune.color()].getTextureDiffuseColor() : 0xFFFFFF;
            event.getSubmitNodeCollector().submitCustomGeometry(poseStack, TYPES.get(rune.type()), (pose, buffer) -> quad(pose, buffer, rune.side(), color));
            poseStack.popPose();
        }
    }

    // The glyph against side `side` of the space at 0..1 (2 to 14 pixels across), facing into the space, at full light
    private static void quad(PoseStack.Pose pose, VertexConsumer buffer, Direction side, int color)
    {
        float a = 2 / 16F, b = 14 / 16F, lo = LIFT, hi = 1 - LIFT;
        float[][] corners = switch (side) {
            case DOWN -> new float[][] {{a, lo, b}, {b, lo, b}, {b, lo, a}, {a, lo, a}};
            case UP -> new float[][] {{a, hi, a}, {b, hi, a}, {b, hi, b}, {a, hi, b}};
            case NORTH -> new float[][] {{a, a, lo}, {b, a, lo}, {b, b, lo}, {a, b, lo}};
            case SOUTH -> new float[][] {{b, a, hi}, {a, a, hi}, {a, b, hi}, {b, b, hi}};
            case WEST -> new float[][] {{lo, a, b}, {lo, a, a}, {lo, b, a}, {lo, b, b}};
            case EAST -> new float[][] {{hi, a, a}, {hi, a, b}, {hi, b, b}, {hi, b, a}};
        };
        float[][] uvs = {{0, 1}, {1, 1}, {1, 0}, {0, 0}};
        Direction normal = side.getOpposite();
        for (int i = 0; i < 4; i++) {
            buffer.addVertex(pose, corners[i][0], corners[i][1], corners[i][2])
                    .setColor((color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF, 230)
                    .setUv(uvs[i][0], uvs[i][1])
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(0xF000F0)
                    .setNormal(pose, normal.getStepX(), normal.getStepY(), normal.getStepZ());
        }
    }

    // While a wand with a picked rune is held: the rune's space outlined in gold, its linked inventories in green
    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event)
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null || player.tickCount % 10 != 0) return;
        ItemStack wand = player.getMainHandItem().getItem() instanceof GolemWandItem ? player.getMainHandItem() : player.getOffhandItem();
        RuneRef picked = wand.getItem() instanceof GolemWandItem ? wand.get(DustComponentDataRegistry.SELECTED_RUNE.get()) : null;
        if (picked == null) return;
        WorkRune rune = WorkRunes.at(minecraft.level, picked.space(), picked.side());
        if (rune == null) return;
        List<TimedOutlines.Outline> outlines = new ArrayList<>();
        outlines.add(new TimedOutlines.Outline(rune.space().relative(rune.side()), 0xFFFFD34D));
        for (BlockPos link : rune.links()) outlines.add(new TimedOutlines.Outline(link, 0xFF55FF77));
        TimedOutlines.show(OUTLINES, minecraft.level, outlines, 15);
    }
}
