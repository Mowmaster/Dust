package com.mowmaster.dust.Features.Golems.Client;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.Golems.GolemAccessory;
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

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

// What a Work Golem's accessory looks like on it: placeholder shapes in code on the golem's six parts (the same pivots
// as GolemModel, posed the same way), one group per accessory, only the worn ones shown. Texture
// textures/entity/golem/accessories.png (64 x 64):
//   resting    a cord round its neck with a pale blue gem          collar (0, 0), gem (0, 8)
//   mending    the cord with a red gem                             collar (0, 0), gem (8, 8)
//   satchel    a bag on its back                                   (0, 14)
//   swift      a band round each leg                               (20, 8)
//   plated     plates on its shoulders and chest                   shoulders (0, 24), chest (16, 24)
//   ball and chain   a cuff on its right leg, a chain, an iron ball   cuff (34, 8), chain (28, 0), ball (40, 0)
//   lantern    a lantern on its chest                              (36, 14)
//   magnet     a horseshoe magnet on its head                      prongs (24, 14), bridge (24, 19)
public class GolemAccessoryModel extends EntityModel<GolemRenderState>
{
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(DustReferences.MODID, "work_golem"), "accessories");
    private static final String[] PARTS = {"head", "body", "right_arm", "left_arm", "right_leg", "left_leg"};

    private final ModelPart head, body, rightArm, leftArm, rightLeg, leftLeg;
    // Each accessory's pieces (on whichever parts they sit)
    private final Map<GolemAccessory, List<ModelPart>> pieces = new EnumMap<>(GolemAccessory.class);

    public GolemAccessoryModel(ModelPart root)
    {
        super(root);
        head = root.getChild("head");
        body = root.getChild("body");
        rightArm = root.getChild("right_arm");
        leftArm = root.getChild("left_arm");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        for (GolemAccessory accessory : GolemAccessory.values()) {
            List<ModelPart> found = new ArrayList<>();
            for (String name : PARTS) {
                ModelPart part = root.getChild(name);
                if (part.hasChild(accessory.id)) found.add(part.getChild(accessory.id));
            }
            pieces.put(accessory, found);
        }
    }

    public static LayerDefinition createLayer()
    {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.offset(0.0F, 9.0F, 0.0F));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.offset(0.0F, 9.0F, 0.0F));
        PartDefinition rightArm = root.addOrReplaceChild("right_arm", CubeListBuilder.create(), PartPose.offset(-4.0F, 10.0F, 0.0F));
        PartDefinition leftArm = root.addOrReplaceChild("left_arm", CubeListBuilder.create(), PartPose.offset(4.0F, 10.0F, 0.0F));
        PartDefinition rightLeg = root.addOrReplaceChild("right_leg", CubeListBuilder.create(), PartPose.offset(-2.0F, 18.0F, 0.0F));
        PartDefinition leftLeg = root.addOrReplaceChild("left_leg", CubeListBuilder.create(), PartPose.offset(2.0F, 18.0F, 0.0F));
        CubeDeformation snug = new CubeDeformation(0.25F);
        // Boxes: x, y, z from the part's pivot, then width, height, depth
        body.addOrReplaceChild(GolemAccessory.RESTING.id, CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3.5F, -0.5F, -3.0F, 7, 1, 6, snug)
                .texOffs(0, 8).addBox(-1.0F, 1.0F, -3.6F, 2, 2, 1), PartPose.ZERO);
        body.addOrReplaceChild(GolemAccessory.MENDING.id, CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3.5F, -0.5F, -3.0F, 7, 1, 6, snug)
                .texOffs(8, 8).addBox(-1.5F, 1.0F, -3.6F, 3, 3, 1), PartPose.ZERO);
        body.addOrReplaceChild(GolemAccessory.SATCHEL.id, CubeListBuilder.create()
                .texOffs(0, 14).addBox(-3.0F, 1.0F, 2.5F, 6, 6, 2), PartPose.ZERO);
        rightLeg.addOrReplaceChild(GolemAccessory.SWIFT.id, CubeListBuilder.create()
                .texOffs(20, 8).addBox(-1.5F, 3.5F, -1.5F, 3, 1, 3, new CubeDeformation(0.3F)), PartPose.ZERO);
        leftLeg.addOrReplaceChild(GolemAccessory.SWIFT.id, CubeListBuilder.create()
                .texOffs(20, 8).addBox(-1.5F, 3.5F, -1.5F, 3, 1, 3, new CubeDeformation(0.3F)), PartPose.ZERO);
        rightArm.addOrReplaceChild(GolemAccessory.PLATED.id, CubeListBuilder.create()
                .texOffs(0, 24).addBox(-3.5F, -1.5F, -2.0F, 4, 3, 4, new CubeDeformation(0.1F)), PartPose.ZERO);
        leftArm.addOrReplaceChild(GolemAccessory.PLATED.id, CubeListBuilder.create()
                .texOffs(0, 24).mirror().addBox(-0.5F, -1.5F, -2.0F, 4, 3, 4, new CubeDeformation(0.1F)), PartPose.ZERO);
        body.addOrReplaceChild(GolemAccessory.PLATED.id, CubeListBuilder.create()
                .texOffs(16, 24).addBox(-4.0F, 0.5F, -3.2F, 8, 6, 1), PartPose.ZERO);
        rightLeg.addOrReplaceChild(GolemAccessory.BALL_AND_CHAIN.id, CubeListBuilder.create()
                .texOffs(34, 8).addBox(-1.5F, 4.5F, -1.5F, 3, 1, 3, new CubeDeformation(0.35F))
                .texOffs(28, 0).addBox(-0.5F, 5.0F, 1.5F, 1, 1, 4)
                .texOffs(40, 0).addBox(-1.5F, 3.0F, 5.5F, 3, 3, 3), PartPose.ZERO);
        body.addOrReplaceChild(GolemAccessory.LANTERN.id, CubeListBuilder.create()
                .texOffs(36, 14).addBox(-1.5F, 2.0F, -5.5F, 3, 4, 3), PartPose.ZERO);
        head.addOrReplaceChild(GolemAccessory.MAGNET.id, CubeListBuilder.create()
                .texOffs(24, 14).addBox(-2.0F, -9.0F, -0.5F, 1, 3, 1)
                .texOffs(24, 14).addBox(1.0F, -9.0F, -0.5F, 1, 3, 1)
                .texOffs(24, 19).addBox(-2.0F, -10.0F, -0.5F, 4, 1, 1), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(GolemRenderState state)
    {
        super.setupAnim(state);
        GolemModel.pose(state, head, body, rightArm, leftArm, rightLeg, leftLeg);
        for (Map.Entry<GolemAccessory, List<ModelPart>> entry : pieces.entrySet()) {
            for (ModelPart piece : entry.getValue()) piece.visible = entry.getKey() == state.accessory || entry.getKey() == state.secondAccessory;
        }
    }
}
