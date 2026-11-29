package com.mowmaster.dust.Features.Golems.Client;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.Golems.Golems;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

// The Work Golem's renderer and model layer
@EventBusSubscriber(modid = DustReferences.MODID, value = Dist.CLIENT)
public final class GolemClient
{
    private GolemClient() {}

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event)
    {
        event.registerEntityRenderer(Golems.WORK_GOLEM.get(), GolemRenderer::new);
    }

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event)
    {
        event.registerLayerDefinition(GolemModel.LAYER, GolemModel::createBodyLayer);
        event.registerLayerDefinition(GolemAccessoryModel.LAYER, GolemAccessoryModel::createLayer);
        event.registerLayerDefinition(GolemBandModel.LAYER, GolemBandModel::createLayer);
    }
}
