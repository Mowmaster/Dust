package com.mowmaster.dust.Features.Golems.Client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;

// The armor a Work Golem wears for its looks (WorkGolem.cosmetic, copied into the render state's headEquipment...):
// each piece drawn as vanilla draws worn armor (its equipment asset's layers, trims and dye), on GolemArmorModel
public class GolemArmorLayer extends RenderLayer<GolemRenderState, GolemModel>
{
    private final ArmorModelSet<GolemArmorModel> models;
    private final EquipmentLayerRenderer equipment;

    public GolemArmorLayer(RenderLayerParent<GolemRenderState, GolemModel> parent, EntityRendererProvider.Context context)
    {
        super(parent);
        this.models = ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), GolemArmorModel::new);
        this.equipment = context.getEquipmentRenderer();
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, GolemRenderState state, float yRot, float xRot)
    {
        piece(poseStack, collector, light, state, state.chestEquipment, EquipmentSlot.CHEST);
        piece(poseStack, collector, light, state, state.legsEquipment, EquipmentSlot.LEGS);
        piece(poseStack, collector, light, state, state.feetEquipment, EquipmentSlot.FEET);
        piece(poseStack, collector, light, state, state.headEquipment, EquipmentSlot.HEAD);
    }

    private void piece(PoseStack poseStack, SubmitNodeCollector collector, int light, GolemRenderState state, ItemStack stack, EquipmentSlot slot)
    {
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        if (equippable == null || equippable.slot() != slot || equippable.assetId().isEmpty()) return;
        EquipmentClientInfo.LayerType layer = slot == EquipmentSlot.LEGS ? EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS : EquipmentClientInfo.LayerType.HUMANOID;
        equipment.renderLayers(layer, equippable.assetId().get(), models.get(slot), state, stack, poseStack, collector, light, state.outlineColor);
    }
}
