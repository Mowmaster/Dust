package com.mowmaster.dust.Features.Golems.Client;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.Golems.GolemMaterial;
import com.mowmaster.dust.Features.Golems.WorkGolem;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

import java.util.EnumMap;
import java.util.Map;

// Draws a Work Golem: GolemModel in its material's texture (textures/entity/golem/<material>.png)
public class GolemRenderer extends MobRenderer<WorkGolem, GolemRenderState, GolemModel>
{
    private static final Map<GolemMaterial, Identifier> TEXTURES = new EnumMap<>(GolemMaterial.class);

    static {
        for (GolemMaterial material : GolemMaterial.values()) {
            TEXTURES.put(material, Identifier.fromNamespaceAndPath(DustReferences.MODID, "textures/entity/golem/" + material.id + ".png"));
        }
    }

    public GolemRenderer(EntityRendererProvider.Context context)
    {
        super(context, new GolemModel(context.bakeLayer(GolemModel.LAYER)), 0.4F);
    }

    @Override
    public GolemRenderState createRenderState()
    {
        return new GolemRenderState();
    }

    @Override
    public void extractRenderState(WorkGolem golem, GolemRenderState state, float partialTicks)
    {
        super.extractRenderState(golem, state, partialTicks);
        state.material = golem.material();
        state.carrying = golem.carrying();
        state.swing = golem.swingTicks() > 0 ? golem.swingTicks() - partialTicks : 0;
    }

    @Override
    public Identifier getTextureLocation(GolemRenderState state)
    {
        return TEXTURES.get(state.material);
    }
}
