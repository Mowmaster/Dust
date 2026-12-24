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
import com.mowmaster.dust.Features.Golems.WorkGolem;
import com.mowmaster.dust.Features.Spells.Client.BlockOutlines;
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
// (GolemWandItem.showsRunes). Each is a glowing glyph (textures/golem/rune/<type>.png, in its dye's colour if it's been
// dyed; faint while it gives no orders) laid against its side of its block space, 12 pixels across. With a wand held,
// the picked rune is outlined, with the inventories and golems linked to it (BlockOutlines, sparkle lines to
// the golems; onClientTick). Runes come from the chunks' synced data (WorkRunes); drawn in 26.x's two steps (extract,
// then submit), as StickyPatchRenderer does.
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
        // Cleared first: the render state is kept between frames, so runes taken up (or a wand put away) would stay drawn
        event.getRenderState().setRenderData(RUNES, null);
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
            // A rune giving no orders now (off, or its redstone setting not met) is drawn faint
            ClientLevel level = Minecraft.getInstance().level;
            int alpha = level == null || rune.active(level) ? 230 : 70;
            event.getSubmitNodeCollector().submitCustomGeometry(poseStack, TYPES.get(rune.type()), (pose, buffer) -> quad(pose, buffer, rune.side(), color, alpha));
            poseStack.popPose();
        }
    }

    // The glyph against side `side` of the space at 0..1 (2 to 14 pixels across), facing into the space, at full light
    private static void quad(PoseStack.Pose pose, VertexConsumer buffer, Direction side, int color, int alpha)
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
                    .setColor((color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF, alpha)
                    .setUv(uvs[i][0], uvs[i][1])
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(0xF000F0)
                    .setNormal(pose, normal.getStepX(), normal.getStepY(), normal.getStepZ());
        }
    }

    // While a Golem Wand is held: with a rune picked, the rune's space outlined in gold, its linked inventories in green,
    // and the golems linked to it in blue, with a line of sparkles from each to the rune; looking at a golem, the runes
    // it's linked to, the same way (a golem's links: WorkGolem.clientLinks)
    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event)
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null || player.tickCount % 10 != 0 || !GolemWandItem.holding(player)) return;
        ItemStack wand = player.getMainHandItem().getItem() instanceof GolemWandItem ? player.getMainHandItem() : player.getOffhandItem();
        RuneRef picked = wand.get(DustComponentDataRegistry.SELECTED_RUNE.get());
        List<TimedOutlines.Outline> outlines = new ArrayList<>();
        if (picked != null) {
            WorkRune rune = WorkRunes.at(level, picked.space(), picked.side());
            if (rune != null) {
                outlines.add(new TimedOutlines.Outline(rune.space().relative(rune.side()), 0xFFFFD34D));
                for (BlockPos link : rune.links()) outlines.add(new TimedOutlines.Outline(link, 0xFF55FF77));
            }
            for (WorkGolem golem : level.getEntitiesOfClass(WorkGolem.class, player.getBoundingBox().inflate(LINK_RANGE), golem -> golem.clientLinks().contains(picked))) {
                outlines.add(new TimedOutlines.Outline(golem.blockPosition(), GOLEM_COLOR));
                sparkleLine(level, golem, picked);
            }
        }
        if (minecraft.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit && hit.getEntity() instanceof WorkGolem golem) {
            for (RuneRef link : golem.clientLinks()) {
                outlines.add(new TimedOutlines.Outline(link.space(), 0xFFFFD34D));
                sparkleLine(level, golem, link);
            }
        }
        if (outlines.isEmpty()) BlockOutlines.clear(OUTLINES);
        else BlockOutlines.show(OUTLINES, level, outlines, 15);
    }

    private static final double LINK_RANGE = 48.0;
    private static final int GOLEM_COLOR = 0xFF55CCFF;

    // Sparkles from the golem to the rune, half a block apart (at most MAX_SPARKLES)
    private static final int MAX_SPARKLES = 64;

    private static void sparkleLine(ClientLevel level, WorkGolem golem, RuneRef rune)
    {
        Vec3 from = golem.position().add(0, golem.getBbHeight() * 0.75, 0);
        Vec3 to = Vec3.atCenterOf(rune.space());
        double length = from.distanceTo(to);
        int steps = Math.min(MAX_SPARKLES, (int) (length / 0.5));
        net.minecraft.core.particles.DustParticleOptions sparkle = new net.minecraft.core.particles.DustParticleOptions(GOLEM_COLOR & 0xFFFFFF, 0.6F);
        for (int i = 0; i <= steps; i++) {
            Vec3 at = steps == 0 ? from : from.lerp(to, i / (double) steps);
            level.addParticle(sparkle, at.x, at.y, at.z, 0, 0, 0);
        }
    }
}
