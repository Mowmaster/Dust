package com.mowmaster.dust.Features.Golems.Client;

import com.mowmaster.dust.DustReferences;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;

// A golem's group band: a band round its left arm, tinted its group's dye (GolemBandLayer). The golem's six parts at
// GolemModel's pivots, posed as it is; only the band has a box. Texture textures/entity/golem/band.png (16 x 16, white).
public class GolemBandModel extends EntityModel<GolemRenderState>
{
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(DustReferences.MODID, "work_golem"), "band");

    private final ModelPart head, body, rightArm, leftArm, rightLeg, leftLeg;

    public GolemBandModel(ModelPart root)
    {
        super(root);
        head = root.getChild("head");
        body = root.getChild("body");
        rightArm = root.getChild("right_arm");
        leftArm = root.getChild("left_arm");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
    }

    public static LayerDefinition createLayer()
    {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.offset(0.0F, 9.0F, 0.0F));
        root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.offset(0.0F, 9.0F, 0.0F));
        root.addOrReplaceChild("right_arm", CubeListBuilder.create(), PartPose.offset(-4.0F, 10.0F, 0.0F));
        // The band: round the upper arm, just under the shoulder pad
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(0, 0).addBox(0.0F, 1.5F, -1.5F, 3, 1, 3, new CubeDeformation(0.3F)),
                PartPose.offset(4.0F, 10.0F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create(), PartPose.offset(-2.0F, 18.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create(), PartPose.offset(2.0F, 18.0F, 0.0F));
        return LayerDefinition.create(mesh, 16, 16);
    }

    @Override
    public void setupAnim(GolemRenderState state)
    {
        super.setupAnim(state);
        GolemModel.pose(state, head, body, rightArm, leftArm, rightLeg, leftLeg);
    }
}
