package com.mowmaster.dust.Features.Golems.Client;

import com.mowmaster.dust.DustReferences;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

// The Work Golem's placeholder model, built in code (a Blockbench model can replace it later): a stout little figure,
// 21 pixels tall, on a 64 x 64 texture (textures/entity/golem/<material>.png):
//   head  6 x 6 x 6 with a small nose          texture (0, 0)
//   nose  2 x 2 x 1                            texture (24, 0)
//   body  8 x 9 x 5                            texture (0, 16)
//   arms  3 x 9 x 3 each                       texture (32, 16)
//   legs  3 x 6 x 3 each                       texture (32, 32)
// Model space: y grows downward, 24 is the ground. It walks swinging its arms and legs, holds its arms forward while it
// carries something, swings them down when it works, and sits with its legs out while it rests, stays or is being mended.
// What it wears is drawn over it: its accessories (GolemAccessoryModel) and its armor (GolemArmorModel); a tool it holds
// (a fishing rod, a pickaxe) is in its right hand.
public class GolemModel extends EntityModel<GolemRenderState> implements net.minecraft.client.model.ArmedModel<GolemRenderState>
{
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(DustReferences.MODID, "work_golem"), "main");

    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;

    public GolemModel(ModelPart root)
    {
        super(root);
        this.head = root.getChild("head");
        this.body = root.getChild("body");
        this.rightArm = root.getChild("right_arm");
        this.leftArm = root.getChild("left_arm");
        this.rightLeg = root.getChild("right_leg");
        this.leftLeg = root.getChild("left_leg");
    }

    public static LayerDefinition createBodyLayer()
    {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // Each part: its boxes (offsets from its pivot) and its pivot (PartPose.offset)
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-3.0F, -6.0F, -3.0F, 6, 6, 6),
                PartPose.offset(0.0F, 9.0F, 0.0F));
        head.addOrReplaceChild("nose", CubeListBuilder.create().texOffs(24, 0).addBox(-1.0F, -3.0F, -4.0F, 2, 2, 1), PartPose.ZERO);
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 16).addBox(-4.0F, 0.0F, -2.5F, 8, 9, 5), PartPose.offset(0.0F, 9.0F, 0.0F));
        root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(32, 16).addBox(-3.0F, -1.0F, -1.5F, 3, 9, 3), PartPose.offset(-4.0F, 10.0F, 0.0F));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(32, 16).mirror().addBox(0.0F, -1.0F, -1.5F, 3, 9, 3), PartPose.offset(4.0F, 10.0F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(32, 32).addBox(-1.5F, 0.0F, -1.5F, 3, 6, 3), PartPose.offset(-2.0F, 18.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(32, 32).mirror().addBox(-1.5F, 0.0F, -1.5F, 3, 6, 3), PartPose.offset(2.0F, 18.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(GolemRenderState state)
    {
        // Back to the resting pose first
        super.setupAnim(state);
        pose(state, head, body, rightArm, leftArm, rightLeg, leftLeg);
    }

    // Where a held tool goes: its hand, at the end of its (shorter, thinner) arm, a little smaller than a player's
    @Override
    public void translateToHand(GolemRenderState state, net.minecraft.world.entity.HumanoidArm arm, com.mojang.blaze3d.vertex.PoseStack poseStack)
    {
        boolean right = arm == net.minecraft.world.entity.HumanoidArm.RIGHT;
        (right ? rightArm : leftArm).translateAndRotate(poseStack);
        poseStack.translate((right ? -0.5F : 0.5F) / 16.0F, -2.0F / 16.0F, 0.0F);
        poseStack.scale(0.75F, 0.75F, 0.75F);
    }

    // Its pose this frame, on any six parts set at its pivots (this model's, GolemAccessoryModel's, GolemArmorModel's)
    public static void pose(GolemRenderState state, ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg)
    {
        head.yRot = state.yRot * Mth.DEG_TO_RAD;
        head.xRot = state.xRot * Mth.DEG_TO_RAD;
        // Walking: legs and arms swing opposite ways, as far as it's moving fast
        float walk = state.walkAnimationPos * 0.6662F;
        float amount = Math.min(1.0F, state.walkAnimationSpeed);
        rightLeg.xRot = Mth.cos(walk) * 1.4F * amount;
        leftLeg.xRot = Mth.cos(walk + Mth.PI) * 1.4F * amount;
        rightArm.xRot = Mth.cos(walk + Mth.PI) * 0.9F * amount;
        leftArm.xRot = Mth.cos(walk) * 0.9F * amount;
        // Carrying: both arms held out in front
        if (state.carrying) {
            rightArm.xRot = -0.9F;
            leftArm.xRot = -0.9F;
        }
        // Working: both arms swing down from up high (as an iron golem's)
        if (state.swing > 0) {
            float swing = -2.0F + 1.5F * Mth.triangleWave(state.swing, 10.0F);
            rightArm.xRot = swing;
            leftArm.xRot = swing;
        }
        // Sitting (resting, staying, or being mended): everything six pixels lower, legs straight out in front, hands on
        // knees
        if (state.sitting) {
            body.y += 6.0F;
            head.y += 6.0F;
            rightArm.y += 6.0F;
            leftArm.y += 6.0F;
            rightArm.xRot = -0.4F;
            leftArm.xRot = -0.4F;
            rightLeg.y += 4.0F;
            leftLeg.y += 4.0F;
            rightLeg.xRot = -Mth.HALF_PI;
            leftLeg.xRot = -Mth.HALF_PI;
        }
    }
}
