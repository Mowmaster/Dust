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

// A Work Golem: a small helper of one material (GolemMaterial: its health, speed, how many stacks it carries, the dust
// it runs on, and its trait) that takes orders from the Work Runes near it (GolemWorkGoal, GolemJobs). Made in the
// Element Crafter (its item: GolemItem) and placed from its item.
//   traits     straw: fire hurts it double. clay: hard to knock back. snow: melts (a heart every 2 seconds) in a hot
//              biome, leaves snow where it walks in a cold one (if mobs may change blocks). wool: silent, takes no fall
//              damage, dyeable (then only takes orders from runes of its colour). copper: oxidises (a stage every
//              OXIDISE_TICKS on average, each 15% slower) unless waxed with honeycomb; an axe scrapes a stage or the wax
//              off. iron and netherite: fight monsters near them when they have no work. gold: a harvest sometimes gives
//              one more. netherite: fire and lava can't hurt it.
//   fuel       up to MAX_FUEL dust of its material's element; each job done uses FUEL_PER_JOB. Running low (under
//              REFUEL_BELOW) it fills up from Dust Jars of that element within REFUEL_RANGE; empty, it does nothing
//   carrying   what it's picked up (its material's slots) until it can put it away
// Accessories (GolemAccessory, one at a time): a Resting Charm (with nothing to do it sits and draws its fuel from the
// chunk's aura, a dust every REST_EVERY ticks), a Satchel (two more stacks), Swift Bands (a quarter faster), Plating (half
// as much health again). Being mended (a Repair rune's golem: repairedBy) it sits still and works at nothing.
// Right-click it:
//   with an accessory                 puts it on (what it wore comes back to you); shears take it off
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
    // A Wool Golem's dye (its place in DyeColor's order), or -1; a Copper Golem's oxidation (0-3) and whether it's waxed
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> OXIDATION = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> WAXED = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.BOOLEAN);
    public static final int OXIDISE_TICKS = 20 * 60 * 20;
    private static final EntityDataAccessor<Boolean> SITTING = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.BOOLEAN);
    public static final int REST_EVERY = 40;
    // Being mended: until this game time (the mender renews it each tick it works)
    private long mendedUntil;
    private ItemStack accessory = ItemStack.EMPTY;
    private int idleTicks;

    private int fuel;
    private SimpleContainer inventory = new SimpleContainer(GolemMaterial.WOOD.slots);

    public WorkGolem(EntityType<? extends WorkGolem> type, Level level)
    {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes()
    {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.FOLLOW_RANGE, 32.0)
                .add(Attributes.ATTACK_DAMAGE, 2.0).add(Attributes.KNOCKBACK_RESISTANCE, 0.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder)
    {
        super.defineSynchedData(builder);
        builder.define(MATERIAL, GolemMaterial.WOOD.id);
        builder.define(CARRYING, false);
        builder.define(COLOR, -1);
        builder.define(OXIDATION, 0);
        builder.define(WAXED, false);
        builder.define(SITTING, false);
    }

    @Override
    protected void registerGoals()
    {
        goalSelector.addGoal(0, new FloatGoal(this));
        // Iron and Netherite Golems: monsters near them are fought first (only while they have no job: GolemDefendGoal)
        goalSelector.addGoal(1, new net.minecraft.world.entity.ai.goal.MeleeAttackGoal(this, 1.1, true));
        goalSelector.addGoal(2, new GolemWorkGoal(this));
        targetSelector.addGoal(1, new GolemDefendGoal(this));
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
        if (health != null) health.setBaseValue(material.maxHealth * (accessory() == GolemAccessory.PLATED ? 1.5 : 1.0));
        var damage = getAttribute(Attributes.ATTACK_DAMAGE);
        if (damage != null) damage.setBaseValue(material.attackDamage());
        var knockback = getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (knockback != null) knockback.setBaseValue(material.knockbackResistance());
        updateSpeed();
        setHealth(getMaxHealth());
        resize(slots());
        applyTraits();
    }

    // How many stacks it carries: its material's, two more with a Satchel
    public int slots()
    {
        return material().slots + (accessory() == GolemAccessory.SATCHEL ? 2 : 0);
    }

    // ---- accessories ----

    public @Nullable GolemAccessory accessory()
    {
        return accessory.getItem() instanceof GolemAccessoryItem item ? item.accessory() : null;
    }

    public ItemStack accessoryStack()
    {
        return accessory;
    }

    // Puts on what it wears (EMPTY: nothing), its health, speed and stacks following; returns what it wore before
    public ItemStack wear(ItemStack stack)
    {
        ItemStack before = accessory;
        accessory = stack;
        float health = getHealth();
        setMaterial(material());
        setHealth(Math.min(health, getMaxHealth()));
        return before;
    }

    // ---- sitting: resting, or being mended ----

    public boolean sitting()
    {
        return entityData.get(SITTING);
    }

    // A Repair rune's golem is mending it (call each tick it works at it)
    public void mendedNow()
    {
        mendedUntil = level().getGameTime() + 5;
    }

    public boolean beingMended()
    {
        return level().getGameTime() < mendedUntil;
    }

    // Sitting, it doesn't walk anywhere
    @Override
    protected boolean isImmobile()
    {
        return sitting() || super.isImmobile();
    }

    // Each tick: sitting while being mended, or resting with a Resting Charm when idle and short of fuel (drawing a dust
    // from the aura every REST_EVERY ticks)
    private void sitTick(ServerLevel level)
    {
        idleTicks = busy() ? 0 : idleTicks + 1;
        boolean resting = accessory() == GolemAccessory.RESTING && !busy() && idleTicks > 60 && fuel < MAX_FUEL
                && com.mowmaster.dust.Features.Magic.ChunkAura.of(level, blockPosition()).total() >= 1;
        boolean sit = beingMended() || resting;
        if (sit != sitting()) entityData.set(SITTING, sit);
        if (sit) getNavigation().stop();
        if (resting && tickCount % REST_EVERY == 0 && com.mowmaster.dust.Features.Magic.ChunkAura.take(level, blockPosition(), 1) >= 1) {
            fuel = Math.min(MAX_FUEL, fuel + 1);
            level.sendParticles(new DustParticleOptions(material().fuel().color(), 0.8F), getX(), getY() + getBbHeight() + 0.2, getZ(), 3, 0.3, 0.2, 0.3, 0);
        }
    }

    // Its speed: its material's, less 15% for each stage of oxidation
    private void updateSpeed()
    {
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.setBaseValue(material().speed * (1.0 - 0.15 * oxidation()) * (accessory() == GolemAccessory.SWIFT ? 1.25 : 1.0));
    }

    // What its material changes about how it moves and sounds
    private void applyTraits()
    {
        GolemMaterial material = material();
        setSilent(material == GolemMaterial.WOOL);
        // Netherite walks through fire and lava; the rest keep out of them
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.LAVA, material.fireproof() ? 0.0F : -1.0F);
    }

    // ---- traits ----

    public int color() { return entityData.get(COLOR); }
    public int oxidation() { return entityData.get(OXIDATION); }
    public boolean waxed() { return entityData.get(WAXED); }

    // Whether it takes this rune's orders: a dyed Wool Golem only a rune of its colour's
    public boolean answers(WorkRune rune)
    {
        return material() != GolemMaterial.WOOL || color() < 0 || color() == rune.color();
    }

    @Override
    public boolean fireImmune()
    {
        return material().fireproof() || super.fireImmune();
    }

    // Straw burns badly; wool lands softly; netherite shrugs off fire
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount)
    {
        GolemMaterial material = material();
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE)) {
            if (material.fireproof()) return false;
            if (material == GolemMaterial.STRAW) amount *= 2;
        }
        if (material == GolemMaterial.WOOL && source.is(net.minecraft.tags.DamageTypeTags.IS_FALL)) return false;
        return super.hurtServer(level, source, amount);
    }

    // Snow melts or leaves a trail; copper oxidises
    private void traitTick(ServerLevel level)
    {
        GolemMaterial material = material();
        net.minecraft.core.BlockPos pos = blockPosition();
        if (material == GolemMaterial.SNOW) {
            var biome = level.getBiome(pos).value();
            if (biome.getBaseTemperature() > 1.0F) {
                if (tickCount % 40 == 0) hurtServer(level, level.damageSources().onFire(), 1.0F);
            } else if (biome.coldEnoughToSnow(pos, level.getSeaLevel()) && level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING)) {
                net.minecraft.world.level.block.state.BlockState snow = net.minecraft.world.level.block.Blocks.SNOW.defaultBlockState();
                if (level.getBlockState(pos).isAir() && snow.canSurvive(level, pos)) level.setBlockAndUpdate(pos, snow);
            }
        }
        if (material == GolemMaterial.COPPER && !waxed() && oxidation() < 3 && getRandom().nextInt(OXIDISE_TICKS) == 0) {
            entityData.set(OXIDATION, oxidation() + 1);
            updateSpeed();
        }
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
        if (level() instanceof ServerLevel level) {
            traitTick(level);
            sitTick(level);
        }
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

    // Doing a job or carrying something (GolemWorkGoal sets working)
    private boolean working;

    public boolean busy()
    {
        return working || carrying();
    }

    void setWorking(boolean working)
    {
        this.working = working;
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
        if (!(level() instanceof ServerLevel level)) return held.isEmpty() || isFuel(held) || traitItem(held) || held.getItem() instanceof GolemAccessoryItem
                || (held.is(net.minecraft.world.item.Items.SHEARS) && !accessory.isEmpty()) ? InteractionResult.SUCCESS : InteractionResult.PASS;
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
        if (held.getItem() instanceof GolemAccessoryItem) {
            ItemStack before = wear(held.split(1));
            if (!before.isEmpty()) com.mowmaster.mowlib.storage.StorageInteractions.giveToPlayer(player, before);
            level.playSound(null, blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.NEUTRAL, 1.0F, 1.0F);
            return InteractionResult.SUCCESS;
        }
        if (held.is(net.minecraft.world.item.Items.SHEARS) && !accessory.isEmpty()) {
            com.mowmaster.mowlib.storage.StorageInteractions.giveToPlayer(player, wear(ItemStack.EMPTY));
            level.playSound(null, blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.NEUTRAL, 1.0F, 1.0F);
            return InteractionResult.SUCCESS;
        }
        InteractionResult trait = traitInteract(level, player, held);
        if (trait != null) return trait;
        if (!held.isEmpty()) return InteractionResult.PASS;
        if (player.isSecondaryUseActive()) {
            pickUp(level, player);
            return InteractionResult.SUCCESS;
        }
        int carried = 0;
        for (ItemStack stack : inventory.getItems()) carried += stack.getCount();
        player.sendOverlayMessage(Component.translatable("dust.golem.status", getDisplayName(), fuel, MAX_FUEL,
                ElementNames.forViewer(material().fuel(), player), carried, GolemJobs.openFor(level, this)));
        return InteractionResult.SUCCESS;
    }

    // Items its trait answers to: a dye (wool), honeycomb or an axe (copper)
    private boolean traitItem(ItemStack held)
    {
        GolemMaterial material = material();
        if (material == GolemMaterial.WOOL) return held.has(net.minecraft.core.component.DataComponents.DYE);
        if (material == GolemMaterial.COPPER) return held.is(net.minecraft.world.item.Items.HONEYCOMB)
                || held.is(net.minecraft.tags.ItemTags.AXES);
        return false;
    }

    private @Nullable InteractionResult traitInteract(ServerLevel level, Player player, ItemStack held)
    {
        if (!traitItem(held)) return null;
        net.minecraft.world.item.DyeColor dye = held.get(net.minecraft.core.component.DataComponents.DYE);
        if (dye != null) {
            int id = dye.ordinal();
            if (color() == id) return InteractionResult.PASS;
            entityData.set(COLOR, id);
            held.consume(1, player);
            level.playSound(null, blockPosition(), SoundEvents.DYE_USE, SoundSource.NEUTRAL, 1.0F, 1.0F);
            return InteractionResult.SUCCESS;
        }
        if (held.is(net.minecraft.world.item.Items.HONEYCOMB)) {
            if (waxed()) return InteractionResult.PASS;
            entityData.set(WAXED, true);
            held.consume(1, player);
            level.levelEvent(3003, blockPosition(), 0); // Level event 3003: waxing (its name differs between versions)
            return InteractionResult.SUCCESS;
        }
        // An axe: the wax comes off first, then a stage of oxidation
        if (waxed()) {
            entityData.set(WAXED, false);
            level.levelEvent(net.minecraft.world.level.block.LevelEvent.PARTICLES_WAX_OFF, blockPosition(), 0);
        } else if (oxidation() > 0) {
            entityData.set(OXIDATION, oxidation() - 1);
            updateSpeed();
            level.levelEvent(net.minecraft.world.level.block.LevelEvent.PARTICLES_SCRAPE, blockPosition(), 0);
        } else return InteractionResult.PASS;
        held.hurtAndBreak(1, player, player.getUsedItemHand() == null ? net.minecraft.world.entity.EquipmentSlot.MAINHAND
                : player.getUsedItemHand().asEquipmentSlot());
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
        if (!accessory.isEmpty()) com.mowmaster.mowlib.storage.StorageInteractions.giveToPlayer(player, wear(ItemStack.EMPTY));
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
        if (!accessory.isEmpty()) spawnAtLocation(level, accessory);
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
        output.putInt("color", color());
        output.putInt("oxidation", oxidation());
        output.putBoolean("waxed", waxed());
        if (!accessory.isEmpty()) output.store("accessory", ItemStack.CODEC, accessory);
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
        accessory = input.read("accessory", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        inventory = new SimpleContainer(slots());
        fuel = input.getIntOr("fuel", 0);
        entityData.set(COLOR, input.getIntOr("color", -1));
        entityData.set(OXIDATION, input.getIntOr("oxidation", 0));
        entityData.set(WAXED, input.getBooleanOr("waxed", false));
        applyTraits();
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
