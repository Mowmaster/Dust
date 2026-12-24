package com.mowmaster.dust.Features.Golems.Client;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.Golems.GolemMaterial;
import com.mowmaster.dust.Features.Golems.WorkGolem;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

import java.util.EnumMap;
import java.util.Map;

// Draws a Work Golem: GolemModel in its material's texture (textures/entity/golem/<material>.png, tinted for a dyed
// Wool Golem or an oxidised Copper Golem), then its armor (GolemArmorLayer), accessories (GolemAccessoryLayer), the tool
// in its hand and what it carries (vanilla's ItemInHandLayer) and its group band (GolemBandLayer)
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
        addLayer(new GolemArmorLayer(this, context));
        addLayer(new GolemAccessoryLayer(this, context));
        addLayer(new net.minecraft.client.renderer.entity.layers.ItemInHandLayer<>(this));
        addLayer(new GolemBandLayer(this, context));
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
        state.sitting = golem.sitting();
        state.swing = golem.swingTicks() > 0 ? golem.swingTicks() - partialTicks : 0;
        state.tint = tint(golem);
        state.accessory = golem.wornAccessory();
        state.secondAccessory = golem.wornSecondAccessory();
        state.job = golem.jobKind();
        state.group = golem.group();
        // The tool in its hand
        net.minecraft.client.renderer.entity.state.ArmedEntityRenderState.extractArmedEntityRenderState(golem, state, itemModelResolver, partialTicks);
        // What it carries: in its hand, or its other hand when it holds a tool
        net.minecraft.world.item.ItemStack load = golem.load();
        if (!load.isEmpty()) {
            boolean right = (state.mainArm == net.minecraft.world.entity.HumanoidArm.RIGHT) == golem.tool().isEmpty();
            itemModelResolver.updateForLiving(right ? state.rightHandItemState : state.leftHandItemState, load,
                    right ? net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_LEFT_HAND, golem);
            if (right) state.rightHandItemStack = load;
            else state.leftHandItemStack = load;
        }
        state.headEquipment = golem.cosmetic(net.minecraft.world.entity.EquipmentSlot.HEAD);
        state.chestEquipment = golem.cosmetic(net.minecraft.world.entity.EquipmentSlot.CHEST);
        state.legsEquipment = golem.cosmetic(net.minecraft.world.entity.EquipmentSlot.LEGS);
        state.feetEquipment = golem.cosmetic(net.minecraft.world.entity.EquipmentSlot.FEET);
    }

    // A dyed Wool Golem in its dye's colour; a Copper Golem greener with each stage of oxidation (exposed, weathered,
    // oxidised); everything else as its texture is
    private static int tint(WorkGolem golem)
    {
        if (golem.material() == GolemMaterial.WOOL && golem.color() >= 0) {
            return 0xFF000000 | net.minecraft.world.item.DyeColor.values()[golem.color()].getTextureDiffuseColor();
        }
        if (golem.material() == GolemMaterial.COPPER) {
            return switch (golem.oxidation()) {
                case 1 -> 0xFFC9B39A;
                case 2 -> 0xFF8FB89A;
                case 3 -> 0xFF6CC6A8;
                default -> 0xFFFFFFFF;
            };
        }
        return 0xFFFFFFFF;
    }

    @Override
    protected int getModelTint(GolemRenderState state)
    {
        return state.tint;
    }

    @Override
    public Identifier getTextureLocation(GolemRenderState state)
    {
        return TEXTURES.get(state.material);
    }
}
