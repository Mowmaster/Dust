package com.mowmaster.dust.Features.Golems.Client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mowmaster.dust.DustReferences;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;

// A golem in a group wears a band of its group's colour on its left arm (GolemBandModel)
public class GolemBandLayer extends RenderLayer<GolemRenderState, GolemModel>
{
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(DustReferences.MODID, "textures/entity/golem/band.png");

    private final GolemBandModel model;

    public GolemBandLayer(RenderLayerParent<GolemRenderState, GolemModel> parent, EntityRendererProvider.Context context)
    {
        super(parent);
        this.model = new GolemBandModel(context.bakeLayer(GolemBandModel.LAYER));
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, GolemRenderState state, float yRot, float xRot)
    {
        if (state.group < 0 || state.group >= DyeColor.values().length || state.isInvisible) return;
        int color = 0xFF000000 | DyeColor.values()[state.group].getTextureDiffuseColor();
        renderColoredCutoutModel(model, TEXTURE, poseStack, collector, light, state, color, 2);
    }
}
