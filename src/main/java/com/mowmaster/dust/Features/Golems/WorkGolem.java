package com.mowmaster.dust.Features.Golems;

import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.Features.DustComposition.CrystalElements;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustComposition.ElementNames;
import com.mowmaster.dust.Features.DustStorage.DustJarBlockEntity;
import com.mowmaster.dust.Features.DustStorage.DustJars;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// A Work Golem: a small helper of one material (GolemMaterial: its health, speed, how many stacks it carries and the
// dust it runs on) that takes orders from the Work Runes near it (GolemWorkGoal, GolemJobs). Made in the Element Crafter
// (its item: GolemItem) and placed from its item.
//   fuel       up to MAX_FUEL dust of its material's element; each job done uses FUEL_PER_JOB. Running low (under
//              REFUEL_BELOW) it fills up from Dust Jars of that element within REFUEL_RANGE; empty, it does nothing
//   carrying   what it's picked up (its material's slots) until it can put it away
// Right-click it:
//   with dust of its fuel's element   feeds it (as much as it needs)
//   with an empty hand                what it is, its fuel, what it carries and how much work there is near it
//   sneaking, with an empty hand      picks it up (as its item, keeping its fuel; what it carried drops)
// It never despawns, and drops what it carried and its Golem Core when it dies.
public class WorkGolem extends PathfinderMob
{
    public static final int MAX_FUEL = 100;
    public static final int FUEL_PER_JOB = 1;
    public static final int REFUEL_BELOW = 20;
    public static final int REFUEL_RANGE = 8;

    private static final EntityDataAccessor<String> MATERIAL = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> CARRYING = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.BOOLEAN);

    private int fuel;
    private SimpleContainer inventory = new SimpleContainer(GolemMaterial.WOOD.slots);

    public WorkGolem(EntityType<? extends WorkGolem> type, Level level)
    {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes()
    {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder)
    {
        super.defineSynchedData(builder);
        builder.define(MATERIAL, GolemMaterial.WOOD.id);
        builder.define(CARRYING, false);
    }

    @Override
    protected void registerGoals()
    {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new GolemWorkGoal(this));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.6));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 6.0F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    // ---- what it's made of ----

    public GolemMaterial material()
    {
        return GolemMaterial.byId(entityData.get(MATERIAL));
    }

    // Its material: its health and speed, and room for that many stacks (anything that no longer fits drops)
    public void setMaterial(GolemMaterial material)
    {
        entityData.set(MATERIAL, material.id);
        var health = getAttribute(Attributes.MAX_HEALTH);
        if (health != null) health.setBaseValue(material.maxHealth);
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.setBaseValue(material.speed);
        setHealth(getMaxHealth());
        resize(material.slots);
    }

    private void resize(int slots)
    {
        if (inventory.getContainerSize() == slots) return;
        SimpleContainer resized = new SimpleContainer(slots);
        for (ItemStack stack : inventory.removeAllItems()) {
            ItemStack left = resized.addItem(stack);
            if (!left.isEmpty() && level() instanceof ServerLevel server) spawnAtLocation(server, left);
        }
        inventory = resized;
    }

    // ---- fuel ----

    public int fuel() { return fuel; }

    public boolean canWork()
    {
        return fuel >= FUEL_PER_JOB;
    }

    public void useFuel()
    {
        fuel = Math.max(0, fuel - FUEL_PER_JOB);
    }

    public void setFuel(int fuel)
    {
        this.fuel = Math.max(0, Math.min(MAX_FUEL, fuel));
    }

    // Fills up from Dust Jars of its fuel's element nearby, the dust shown flowing to it. True if it took any.
    public boolean refuel(ServerLevel level)
    {
        DustElement element = material().fuel();
        boolean took = false;
        for (DustJarBlockEntity jar : DustJars.nearby(level, blockPosition(), REFUEL_RANGE)) {
            if (fuel >= MAX_FUEL) break;
            if (!element.equals(jar.element())) continue;
            int taken = jar.extract(MAX_FUEL - fuel);
            if (taken <= 0) continue;
            fuel += taken;
            took = true;
            com.mowmaster.dust.Features.DustStorage.DustStream.send(level, net.minecraft.world.phys.Vec3.atCenterOf(jar.getBlockPos()),
                    position().add(0, getBbHeight() / 2, 0), element.color(), taken);
        }
        return took;
    }

    // ---- its arms (client) ----

    // Entity event WORK_EVENT: its arms swing down (as an iron golem's when it attacks)
    private static final byte WORK_EVENT = 4;
    private int swingTicks;

    public void workSwing()
    {
        level().broadcastEntityEvent(this, WORK_EVENT);
    }

    @Override
    public void handleEntityEvent(byte event)
    {
        if (event == WORK_EVENT) swingTicks = 10;
        else super.handleEntityEvent(event);
    }

    @Override
    public void aiStep()
    {
        super.aiStep();
        if (swingTicks > 0) swingTicks--;
    }

    // How far through a swing its arms are (0: none)
    public int swingTicks() { return swingTicks; }

    // ---- carrying ----

    public SimpleContainer inventory() { return inventory; }

    // Takes in what it can; returns what didn't fit
    public ItemStack carry(ItemStack stack)
    {
        ItemStack left = inventory.addItem(stack);
        updateCarrying();
        return left;
    }

    public boolean carrying()
    {
        return entityData.get(CARRYING);
    }

    public void updateCarrying()
    {
        entityData.set(CARRYING, !inventory.isEmpty());
    }

    // ---- players ----

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand)
    {
        ItemStack held = player.getItemInHand(hand);
        if (!(level() instanceof ServerLevel level)) return held.isEmpty() || isFuel(held) ? InteractionResult.SUCCESS : InteractionResult.PASS;
        if (isFuel(held)) {
            int room = MAX_FUEL - fuel;
            if (room <= 0) {
                player.sendOverlayMessage(Component.translatable("dust.golem.full", getDisplayName()));
                return InteractionResult.SUCCESS;
            }
            int fed = Math.min(room, held.getCount());
            fuel += fed;
            held.consume(fed, player);
            level.sendParticles(new DustParticleOptions(material().fuel().color(), 1.0F), getX(), getY() + getBbHeight() * 0.6, getZ(), 10, 0.25, 0.3, 0.25, 0);
            return InteractionResult.SUCCESS;
        }
        if (!held.isEmpty()) return InteractionResult.PASS;
        if (player.isSecondaryUseActive()) {
            pickUp(level, player);
            return InteractionResult.SUCCESS;
        }
        int carried = 0;
        for (ItemStack stack : inventory.getItems()) carried += stack.getCount();
        player.sendOverlayMessage(Component.translatable("dust.golem.status", getDisplayName(), fuel, MAX_FUEL,
                ElementNames.forViewer(material().fuel(), player), carried, GolemJobs.openNear(level, blockPosition())));
        return InteractionResult.SUCCESS;
    }

    // Dust of its fuel's element
    private boolean isFuel(ItemStack stack)
    {
        DustElement element = CrystalElements.ofDust(stack);
        return element != null && element.equals(material().fuel());
    }

    // Back into its item (with its fuel); what it carried drops
    private void pickUp(ServerLevel level, Player player)
    {
        dropCarried(level);
        ItemStack item = new ItemStack(Golems.ITEMS.get(material()).get());
        item.set(DustComponentDataRegistry.GOLEM_FUEL.get(), fuel);
        com.mowmaster.mowlib.storage.StorageInteractions.giveToPlayer(player, item);
        level.playSound(null, blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.NEUTRAL, 0.8F, 0.8F);
        discard();
    }

    public void dropCarried(ServerLevel level)
    {
        for (ItemStack stack : inventory.removeAllItems()) spawnAtLocation(level, stack);
        updateCarrying();
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit)
    {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        dropCarried(level);
        spawnAtLocation(level, new ItemStack(Golems.CORE.get()));
    }

    @Override
    public boolean removeWhenFarAway(double distance)
    {
        return false;
    }

    // "Straw Golem", "Copper Golem"...
    @Override
    protected Component getTypeName()
    {
        return Component.translatable("entity.dust.work_golem." + material().id);
    }

    // ---- saving ----

    @Override
    protected void addAdditionalSaveData(ValueOutput output)
    {
        super.addAdditionalSaveData(output);
        output.putString("material", material().id);
        output.putInt("fuel", fuel);
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack stack : inventory.getItems()) items.add(stack.copy());
        output.store("carried", ItemStack.OPTIONAL_CODEC.listOf(), items);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input)
    {
        super.readAdditionalSaveData(input);
        GolemMaterial material = GolemMaterial.byId(input.getStringOr("material", GolemMaterial.WOOD.id));
        entityData.set(MATERIAL, material.id);
        inventory = new SimpleContainer(material.slots);
        fuel = input.getIntOr("fuel", 0);
        input.read("carried", ItemStack.OPTIONAL_CODEC.listOf()).ifPresent(items -> {
            for (int i = 0; i < items.size() && i < inventory.getContainerSize(); i++) inventory.setItem(i, items.get(i));
        });
        updateCarrying();
    }

    // The item it's placed from (for pick-block in creative)
    @Override
    public @Nullable ItemStack getPickResult()
    {
        return new ItemStack(Golems.ITEMS.get(material()).get());
    }
}
