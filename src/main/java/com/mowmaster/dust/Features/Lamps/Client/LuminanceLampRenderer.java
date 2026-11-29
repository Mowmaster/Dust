package com.mowmaster.dust.Features.Lamps.Client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mowmaster.dust.Features.Apparatus.still.Client.LabelQuads;
import com.mowmaster.dust.Features.Lamps.LuminanceLampBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

// A filtered Lamp of Luminance's element symbol, on the underside of the lamp's body (vanilla's lantern shape: 6
// pixels across, its bottom on the floor standing, a pixel up hanging). Nothing for an element the player hasn't
// discovered (LabelQuads.iconFor).
public class LuminanceLampRenderer implements BlockEntityRenderer<LuminanceLampBlockEntity, LuminanceLampRenderer.State>
{
    public LuminanceLampRenderer(BlockEntityRendererProvider.Context context) {}

    public static class State extends BlockEntityRenderState
    {
        @Nullable Identifier icon;
        boolean hanging;
    }

    @Override
    public State createRenderState()
    {
        return new State();
    }

    @Override
    public void extractRenderState(LuminanceLampBlockEntity lamp, State state, float partialTick, Vec3 cameraPos, ModelFeatureRenderer.@Nullable CrumblingOverlay crumblingOverlay)
    {
        BlockEntityRenderer.super.extractRenderState(lamp, state, partialTick, cameraPos, crumblingOverlay);
        state.icon = LabelQuads.iconFor(lamp.filter());
        state.hanging = lamp.getBlockState().hasProperty(LanternBlock.HANGING) && lamp.getBlockState().getValue(LanternBlock.HANGING);
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera)
    {
        if (state.icon == null) return;
        poseStack.pushPose();
        // LabelQuads draws on a north face (an x-y square at depth z). Turned a quarter about x, that square lies flat:
        // (x, y, z) -> (x, -z, y), so its depth becomes the height (negated) and its up-down runs north-south.
        poseStack.rotate(Axis.XP.rotationDegrees(90));
        float bottom = (state.hanging ? 1 : 0) - 0.03F;
        LabelQuads.quad(RenderTypes.entityCutout(state.icon), 5.75F, 5.75F, 10.25F, 10.25F, -bottom, state.lightCoords, poseStack, collector);
        poseStack.popPose();
    }
}
