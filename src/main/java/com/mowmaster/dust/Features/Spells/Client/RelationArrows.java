package com.mowmaster.dust.Features.Spells.Client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustAttachmentTypeRegistry;
import com.mowmaster.dust.Features.Spells.radiance.RadianceRelations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

import java.util.ArrayList;
import java.util.List;

// An arrow pointing down above the head of each player you have a standing with (Radiance, Social), following them as
// they move: red over your enemies and players you've fought in the last 5 minutes, green over your friends, allies and
// players you've marked friendly. It always faces you, glows at full light and bobs gently; walls hide it as they hide
// the player. Only players your client can see (loaded nearby, not invisible to you) who are still on the server. Read from your own
// RadianceRelations, which the server syncs to you alone. Drawn in 26.x's two steps (extract, then submit), as
// WorkRuneRenderer does.
@EventBusSubscriber(modid = DustReferences.MODID, value = Dist.CLIENT)
public final class RelationArrows
{
    // A white arrow pointing up (16x16), tinted red or green and drawn upside down
    private static final RenderType ARROW = RenderTypes.entityTranslucent(Identifier.fromNamespaceAndPath(DustReferences.MODID, "textures/gui/relation_arrow.png"));
    private static final ContextKey<List<Marker>> MARKERS = new ContextKey<>(Identifier.fromNamespaceAndPath(DustReferences.MODID, "relation_arrows"));
    // Size in blocks, and the gap between the top of the head (or name tag) and the arrow's point
    private static final float SIZE = 0.4F;
    private static final double GAP = 0.8;
    private static final int RED = 0xFF4040;
    private static final int GREEN = 0x40FF40;

    private record Marker(Vec3 at, int color) {}

    private RelationArrows() {}

    @SubscribeEvent
    public static void onExtract(ExtractLevelRenderStateEvent event)
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer self = minecraft.player;
        if (self == null || minecraft.level == null) return;
        // Cleared first every frame: the render state is kept from one frame to the next, so arrows left in it from a
        // frame that had some would stay frozen where they were once there are none (a Hostile running out)
        event.getRenderState().setRenderData(MARKERS, List.of());
        RadianceRelations relations = self.getData(DustAttachmentTypeRegistry.RADIANCE_RELATIONS);
        if (relations.hostile().isEmpty() && relations.marked().isEmpty() && relations.friends().isEmpty()
                && relations.allies().isEmpty() && relations.enemies().isEmpty()) return;
        long now = minecraft.level.getGameTime();
        float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        // A slow bob, shared by every arrow
        double bob = Mth.sin((now + partialTick) * 0.12F) * 0.06;
        List<Marker> markers = new ArrayList<>();
        for (Player other : minecraft.level.players()) {
            if (other == self || other.isRemoved() || !other.isAlive() || other.isInvisibleTo(self) || other.isSpectator()) continue;
            // Gone from the server (left, or dropped): the client can keep a player entity a little after they leave,
            // but their tab-list entry goes at once
            if (minecraft.getConnection() == null || minecraft.getConnection().getPlayerInfo(other.getUUID()) == null) continue;
            int color;
            if (relations.isHostile(other.getUUID(), now)) color = RED;
            else if (relations.isFriendly(other.getUUID(), now)) color = GREEN;
            else continue;
            // Above the name tag (which sits about half a block over the head)
            Vec3 at = other.getPosition(partialTick).add(0, other.getBbHeight() + GAP + bob, 0);
            markers.add(new Marker(at, color));
        }
        if (!markers.isEmpty()) event.getRenderState().setRenderData(MARKERS, markers);
    }

    @SubscribeEvent
    public static void onSubmit(SubmitCustomGeometryEvent event)
    {
        List<Marker> markers = event.getLevelRenderState().getRenderData(MARKERS);
        if (markers == null || markers.isEmpty()) return;
        Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
        PoseStack poseStack = event.getPoseStack();
        for (Marker marker : markers) {
            poseStack.pushPose();
            // Positions are drawn relative to the camera; then turned to face it (as name tags are)
            poseStack.translate(marker.at().x - camera.x, marker.at().y - camera.y, marker.at().z - camera.z);
            poseStack.rotate(event.getLevelRenderState().cameraRenderState.orientation);
            int color = marker.color();
            event.getSubmitNodeCollector().submitCustomGeometry(poseStack, ARROW, (pose, buffer) -> quad(pose, buffer, color));
            poseStack.popPose();
        }
    }

    // The arrow from 0 (its point, at the marker) up to SIZE, SIZE wide, drawn on both faces. The texture points up, so
    // its top (v = 0) goes at the bottom.
    private static void quad(PoseStack.Pose pose, VertexConsumer buffer, int color)
    {
        float h = SIZE / 2;
        float[][] front = {{-h, SIZE, 0, 1}, {h, SIZE, 1, 1}, {h, 0, 1, 0}, {-h, 0, 0, 0}};
        for (int i = 0; i < 4; i++) vertex(pose, buffer, front[i], color, 1);
        for (int i = 3; i >= 0; i--) vertex(pose, buffer, front[i], color, -1);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float[] c, int color, float facing)
    {
        buffer.addVertex(pose, c[0], c[1], 0)
                .setColor((color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF, 230)
                .setUv(c[2], c[3])
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xF000F0)
                .setNormal(pose, 0, 0, facing);
    }
}
