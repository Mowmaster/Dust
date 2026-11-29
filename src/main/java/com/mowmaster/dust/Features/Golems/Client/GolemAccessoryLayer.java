package com.mowmaster.dust.Features.Golems.Client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mowmaster.dust.DustReferences;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.Identifier;

// The accessory a Work Golem wears, drawn on it (GolemAccessoryModel, textures/entity/golem/accessories.png)
public class GolemAccessoryLayer extends RenderLayer<GolemRenderState, GolemModel>
{
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(DustReferences.MODID, "textures/entity/golem/accessories.png");

    private final GolemAccessoryModel model;

    public GolemAccessoryLayer(RenderLayerParent<GolemRenderState, GolemModel> parent, EntityRendererProvider.Context context)
    {
        super(parent);
        this.model = new GolemAccessoryModel(context.bakeLayer(GolemAccessoryModel.LAYER));
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, GolemRenderState state, float yRot, float xRot)
    {
        if ((state.accessory == null && state.secondAccessory == null) || state.isInvisible) return;
        renderColoredCutoutModel(model, TEXTURE, poseStack, collector, light, state, 0xFFFFFFFF, 1);
    }
}
