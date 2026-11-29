package com.mowmaster.dust.Features.Golems;

import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.LivingEntity;

// Iron and Netherite Golems (GolemMaterial.defends): a monster within reach becomes their target, while they have no job
// to do and no carrying to finish (their MeleeAttackGoal then fights it)
public class GolemDefendGoal extends NearestAttackableTargetGoal<LivingEntity>
{
    private final WorkGolem golem;

    public GolemDefendGoal(WorkGolem golem)
    {
        super(golem, LivingEntity.class, 10, true, false, (target, level) -> target instanceof Enemy);
        this.golem = golem;
    }

    @Override
    public boolean canUse()
    {
        return golem.material().defends() && !golem.busy() && !golem.sitting() && super.canUse();
    }
}
