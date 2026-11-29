package com.mowmaster.dust.Features.Golems.Client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;

// Vanilla's armor pieces (the player's armor model) fitted to a Work Golem: each part moved to the golem's pivot,
// shrunk to its size (a 6-pixel head, a short wide body, thin arms, short legs) and posed as it is (GolemModel.pose).
// Drawn by GolemArmorLayer; the armor is only for its looks.
public class GolemArmorModel extends HumanoidModel<GolemRenderState>
{
    public GolemArmorModel(ModelPart root)
    {
        super(root);
    }

    @Override
    public void setupAnim(GolemRenderState state)
    {
        resetPose();
        head.setPos(0.0F, 9.0F, 0.0F);
        body.setPos(0.0F, 9.0F, 0.0F);
        rightArm.setPos(-4.75F, 10.5F, 0.0F);
        leftArm.setPos(4.75F, 10.5F, 0.0F);
        rightLeg.setPos(-2.0F, 18.0F, 0.0F);
        leftLeg.setPos(2.0F, 18.0F, 0.0F);
        GolemModel.pose(state, head, body, rightArm, leftArm, rightLeg, leftLeg);
        scale(head, 0.75F, 0.75F, 0.75F);
        scale(body, 1.0F, 0.75F, 1.25F);
        scale(rightArm, 0.75F, 0.75F, 0.75F);
        scale(leftArm, 0.75F, 0.75F, 0.75F);
        scale(rightLeg, 0.75F, 0.5F, 0.75F);
        scale(leftLeg, 0.75F, 0.5F, 0.75F);
    }

    private static void scale(ModelPart part, float x, float y, float z)
    {
        part.xScale = x;
        part.yScale = y;
        part.zScale = z;
    }
}
