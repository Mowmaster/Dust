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
// it runs on, its trait and its sounds) that takes orders from the Work Runes near it (GolemWorkGoal, GolemJobs). Made
// in the Element Crafter (its item: GolemItem) and placed from its item.
//   traits     straw: fire hurts it double. clay: hard to knock back. snow: melts (a heart every 2 seconds) in a hot
//              biome, leaves snow where it walks in a cold one (if mobs may change blocks). wool: silent, takes no fall
//              damage, dyeable (then only takes orders from runes of its colour). copper: oxidises (a stage every
//              OXIDISE_TICKS on average, each 15% slower) unless waxed with honeycomb; an axe scrapes a stage or the wax
//              off. iron and netherite: fight monsters near them when they have no work. gold: a harvest sometimes gives
//              one more. netherite: fire and lava can't hurt it.
//   fuel       up to MAX_FUEL dust of its material's element; each job uses golems.fuel_per_job (heavy jobs more:
//              useFuel). Running low (under REFUEL_BELOW) it fills up from Dust Jars of that element within REFUEL_RANGE;
//              empty, it does nothing (and puffs smoke now and then)
//   carrying   what it's picked up (its material's slots) until it can put it away
// Accessories (GolemAccessory: one, two from level SECOND_SLOT_LEVEL): a Resting Charm (with nothing to do it sits and
// draws its fuel from the chunk's aura, a dust every REST_EVERY ticks), a Satchel (two more stacks), Swift Bands (a
// quarter faster), Plating (half as much health again), a Ball and Chain (kept near its anchor), a Lantern (lights dark
// work), a Magnet (pulls in items while collecting), a Mending Charm (mends itself with fuel). Being mended (a Repair
// rune's golem: beingMended) it sits still and works at nothing.
// Orders from a Golem Wand (right-click it with one): WORK (takes jobs from runes), FOLLOW (follows you, no jobs), STAY
// (sits where it is). With a rune picked on the wand, right-clicking it links it to that rune instead (again to unlink;
// sneaking clears every link): a linked golem takes orders only from its linked runes, wherever it is. With a dye in the
// other hand, the wand puts it in that colour's group (a band on its arm; a Golem Ledger and that dye order the group).
// Given a tool, a weapon or a fishing rod it holds it and takes the jobs it suits first (suits). It can wear armor too,
// only for its looks (none of the armor's protection or other effects).
// Right-click it:
//   with an accessory                 puts it on (what it wore comes back to you)
//   with a piece of armor             puts it on, for looks only (what it wore there comes back to you)
//   with shears                       takes off its accessories, else its armor (helmet first), else its tool
//   with a tool, weapon or rod        it holds it (what it held comes back to you)
//   with a Golem Wand                 its next order: work, follow you, stay (or, with a rune picked, links it to that
//                                     rune; with a dye in the other hand, it joins that colour's group)
//   with dust of its fuel's element   feeds it (as much as it needs)
//   with an empty hand                what it is, its fuel, what it carries and how much work there is near it
//   sneaking, with an empty hand      picks it up (as its item, keeping its fuel and experience; what it carried drops,
//                                     what it wears and holds comes back to you)
// Levels: each job done earns it a point of experience; at experienceFor(level) points it goes up a level (up to
// TOP_LEVEL), each a little faster (5% walking, a tick less waiting at jobs) and tougher (two more health). Tools a
// rune's jobs need (a fishing rod, a pickaxe) it fetches and holds in its hand. It belongs to whoever set it down (owner:
// their Golem Ledger lists it). Clients know its order, accessories, armor, tool, links, group and job (synced data)
// to draw and animate it; the reading-glasses panel asks the server for the rest (GolemContentsPayload).
// It never despawns, and drops what it carried, what it wears, its tool and its Golem Core when it dies.
public class WorkGolem extends PathfinderMob
{
    public static final int MAX_FUEL = 100;
    public static final int REFUEL_BELOW = 20;
    public static final int REFUEL_RANGE = 8;

    private static final EntityDataAccessor<String> MATERIAL = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> CARRYING = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.BOOLEAN);
    // The first thing it carries (one of it), for clients to draw in its hands
    private static final EntityDataAccessor<ItemStack> LOAD = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.ITEM_STACK);
    // A Wool Golem's dye (its place in DyeColor's order), or -1; a Copper Golem's oxidation (0-3) and whether it's waxed
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> OXIDATION = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> WAXED = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.BOOLEAN);
    public static final int OXIDISE_TICKS = 20 * 60 * 20;
    private static final EntityDataAccessor<Boolean> SITTING = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.BOOLEAN);
    // Its order (Mode), the accessory it wears (its id, "" for none: drawn on it) and the armor it wears for its looks
    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> WORN = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<ItemStack> ARMOR_HEAD = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<ItemStack> ARMOR_CHEST = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<ItemStack> ARMOR_LEGS = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<ItemStack> ARMOR_FEET = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.ITEM_STACK);
    // How long it waits at a job before doing it (ticks): a Gold Golem hardly at all, a Straw Golem at crops hardly at all
    public static final int WORK_DELAY = 6;

    // What it's been told to do with a Golem Wand
    public enum Mode
    {
        WORK, FOLLOW, STAY;

        public final String id = name().toLowerCase(java.util.Locale.ROOT);
    }

    // Experience needed for each level (index: the level), times golems.experience_scale
    public static final int[] LEVELS = {0, 20, 60, 150, 300, 500};
    public static final int TOP_LEVEL = LEVELS.length - 1;
    // Runes it's linked to with a Golem Wand: it takes orders only from those (from anywhere), up to MAX_LINKED_RUNES
    public static final int MAX_LINKED_RUNES = 4;
    private final List<RuneRef> linkedRunes = new ArrayList<>();
    // The same, for clients (to draw the links while a Golem Wand is held): "x,y,z,side;..."
    private static final EntityDataAccessor<String> LINKS = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.STRING);
    // Its group (a dye's place in DyeColor's order, -1: none): set with a Golem Wand and a dye, ordered as one with a
    // Golem Ledger and that dye (GolemLedgerItem); worn as a coloured band on its arm
    private static final EntityDataAccessor<Integer> GROUP = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.INT);
    // The kind of job it's doing (its place in GolemJob.Kind, -1: none), for clients to animate it
    private static final EntityDataAccessor<Integer> JOB = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.INT);
    public static final int SECOND_SLOT_LEVEL = 3;
    private static final EntityDataAccessor<String> WORN_SECOND = SynchedEntityData.defineId(WorkGolem.class, EntityDataSerializers.STRING);
    private int experience;
    private ItemStack secondAccessory = ItemStack.EMPTY;
    // Whoever set it down (null: nobody, e.g. summoned)
    private java.util.@Nullable UUID owner;
    // The job it's doing now (GolemWorkGoal sets it), for the reading HUD
    private @Nullable GolemJob doing;

    // Who it follows (FOLLOW), and where its Ball and Chain holds it (null: nowhere)
    private java.util.@Nullable UUID followed;
    private net.minecraft.core.@Nullable BlockPos anchor;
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
        // Its tool always drops when it dies
        setDropChance(net.minecraft.world.entity.EquipmentSlot.MAINHAND, 2.0F);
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
        builder.define(LOAD, ItemStack.EMPTY);
        builder.define(COLOR, -1);
        builder.define(OXIDATION, 0);
        builder.define(WAXED, false);
        builder.define(SITTING, false);
        builder.define(MODE, Mode.WORK.ordinal());
        builder.define(WORN, "");
        builder.define(WORN_SECOND, "");
        builder.define(LINKS, "");
        builder.define(JOB, -1);
        builder.define(GROUP, -1);
        builder.define(ARMOR_HEAD, ItemStack.EMPTY);
        builder.define(ARMOR_CHEST, ItemStack.EMPTY);
        builder.define(ARMOR_LEGS, ItemStack.EMPTY);
        builder.define(ARMOR_FEET, ItemStack.EMPTY);
    }

    @Override
    protected void registerGoals()
    {
        goalSelector.addGoal(0, new FloatGoal(this));
        // Iron and Netherite Golems: monsters near them are fought first (only while they have no job: GolemDefendGoal)
        goalSelector.addGoal(1, new net.minecraft.world.entity.ai.goal.MeleeAttackGoal(this, 1.1, true));
        goalSelector.addGoal(2, new GolemWorkGoal(this));
        goalSelector.addGoal(2, new GolemFollowGoal(this));
        // A Ball and Chain: back inside its radius when it's been pushed out
        goalSelector.addGoal(4, new net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal(this, 1.0));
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
        if (health != null) health.setBaseValue(material.maxHealth * (wears(GolemAccessory.PLATED) ? 1.5 : 1.0) + 2.0 * golemLevel());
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
        return material().slots + (wears(GolemAccessory.SATCHEL) ? 2 : 0);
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

    public ItemStack secondAccessoryStack()
    {
        return secondAccessory;
    }

    // Its second accessory (from level SECOND_SLOT_LEVEL), or null
    public @Nullable GolemAccessory secondAccessory()
    {
        return secondAccessory.getItem() instanceof GolemAccessoryItem item ? item.accessory() : null;
    }

    // Whether it wears this accessory, in either slot
    public boolean wears(GolemAccessory accessory)
    {
        return accessory() == accessory || secondAccessory() == accessory;
    }

    // Puts on what it wears (EMPTY: nothing), its health, speed and stacks following; returns what it wore before. A Ball
    // and Chain anchors it where it stands.
    public ItemStack wear(ItemStack stack)
    {
        ItemStack before = accessory;
        accessory = stack;
        accessoriesChanged();
        return before;
    }

    // The same, in its second slot
    public ItemStack wearSecond(ItemStack stack)
    {
        ItemStack before = secondAccessory;
        secondAccessory = stack;
        accessoriesChanged();
        return before;
    }

    // Puts on an accessory where it goes: over the same one if it wears it, else in an empty slot (the second only from
    // level SECOND_SLOT_LEVEL), else over the first; returns what it took off
    public ItemStack putOn(ItemStack stack)
    {
        GolemAccessory adding = stack.getItem() instanceof GolemAccessoryItem item ? item.accessory() : null;
        boolean second = golemLevel() >= SECOND_SLOT_LEVEL;
        if (second && adding != null && secondAccessory() == adding) return wearSecond(stack);
        if (adding != null && accessory() == adding) return wear(stack);
        if (accessory.isEmpty()) return wear(stack);
        if (second && secondAccessory.isEmpty()) return wearSecond(stack);
        return wear(stack);
    }

    private void accessoriesChanged()
    {
        GolemAccessory first = accessory(), second = secondAccessory();
        entityData.set(WORN, first == null ? "" : first.id);
        entityData.set(WORN_SECOND, second == null ? "" : second.id);
        boolean chained = wears(GolemAccessory.BALL_AND_CHAIN);
        if (chained != (anchor != null)) anchorAt(chained ? blockPosition() : null);
        float health = getHealth();
        setMaterial(material());
        setHealth(Math.min(health, getMaxHealth()));
    }

    // The accessories it wears, as clients know them (to draw them)
    public @Nullable GolemAccessory wornAccessory()
    {
        return GolemAccessory.byId(entityData.get(WORN));
    }

    public @Nullable GolemAccessory wornSecondAccessory()
    {
        return GolemAccessory.byId(entityData.get(WORN_SECOND));
    }

    // ---- levels ----

    public int experience()
    {
        return experience;
    }

    public int golemLevel()
    {
        return levelFor(experience);
    }

    // The experience a level needs (golems.experience_scale times LEVELS)
    public static int experienceFor(int level)
    {
        return (int) Math.round(LEVELS[Math.max(0, Math.min(TOP_LEVEL, level))] * com.mowmaster.dust.DustConfig.GOLEM_EXPERIENCE_SCALE.get());
    }

    public static int levelFor(int experience)
    {
        int level = 0;
        while (level < TOP_LEVEL && experience >= experienceFor(level + 1)) level++;
        return level;
    }

    // A point of experience for a job done; a level up brightens it up (and makes it faster and tougher)
    public void gainExperience(int amount)
    {
        int before = golemLevel();
        experience = Math.min(experienceFor(TOP_LEVEL), experience + amount);
        if (golemLevel() == before || !(level() instanceof ServerLevel level)) return;
        float health = getHealth();
        setMaterial(material());
        setHealth(Math.min(getMaxHealth(), health + 2.0F));
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, getX(), getY() + getBbHeight(), getZ(), 12, 0.4, 0.4, 0.4, 0);
        level.playSound(null, blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.6F, 1.6F);
    }

    public void setExperience(int experience)
    {
        this.experience = Math.max(0, experience);
    }

    // ---- owner, tool and job ----

    public java.util.@Nullable UUID owner()
    {
        return owner;
    }

    public void setOwner(java.util.@Nullable UUID owner)
    {
        this.owner = owner;
    }

    public @Nullable GolemJob doing()
    {
        return doing;
    }

    void setDoing(@Nullable GolemJob job)
    {
        doing = job;
        int kind = job == null ? -1 : job.kind.ordinal();
        if (entityData.get(JOB) != kind) entityData.set(JOB, kind);
    }

    // The kind of job it's doing, as clients know it (null: none)
    public GolemJob.@Nullable Kind jobKind()
    {
        int id = entityData.get(JOB);
        return id >= 0 && id < GolemJob.Kind.values().length ? GolemJob.Kind.values()[id] : null;
    }

    // ---- sounds: its material's blocks' ----

    @Override
    protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource source)
    {
        return material().soundType().getHitSound();
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getDeathSound()
    {
        return material().soundType().getBreakSound();
    }

    @Override
    protected void playStepSound(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state)
    {
        playSound(material().soundType().getStepSound(), 0.15F, 1.2F);
    }

    // The tool in its hand (EMPTY: none)
    public ItemStack tool()
    {
        return getMainHandItem();
    }

    // Takes a tool in hand; returns what it held before
    public ItemStack holdTool(ItemStack stack)
    {
        ItemStack before = getMainHandItem();
        setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, stack);
        return before;
    }

    // ---- the Ball and Chain ----

    public net.minecraft.core.@Nullable BlockPos anchor()
    {
        return anchor;
    }

    private void anchorAt(net.minecraft.core.@Nullable BlockPos pos)
    {
        anchor = pos == null ? null : pos.immutable();
        if (anchor != null) setHomeTo(anchor, com.mowmaster.dust.DustConfig.GOLEM_ANCHOR_RADIUS.get());
        else clearHome();
    }

    // Whether it may go to pos: anywhere, unless a Ball and Chain holds it
    public boolean mayReach(net.minecraft.core.BlockPos pos)
    {
        return anchor == null || isWithinHome(pos);
    }

    // ---- orders ----

    public Mode mode()
    {
        int id = entityData.get(MODE);
        return id >= 0 && id < Mode.values().length ? Mode.values()[id] : Mode.WORK;
    }

    public java.util.@Nullable UUID followed()
    {
        return followed;
    }

    public int group()
    {
        return entityData.get(GROUP);
    }

    public void setGroup(int group)
    {
        entityData.set(GROUP, group);
    }

    // Given an order (a Golem Ledger's group order): following follows this player
    public void order(Mode mode, Player player)
    {
        entityData.set(MODE, mode.ordinal());
        followed = mode == Mode.FOLLOW ? player.getUUID() : null;
        getNavigation().stop();
    }

    // Told to follow this player (a Golem Ledger's recall)
    public void orderFollow(Player player)
    {
        entityData.set(MODE, Mode.FOLLOW.ordinal());
        followed = player.getUUID();
        getNavigation().stop();
    }

    // Its next order (a Golem Wand): work, follow the player, stay
    public void nextMode(Player player)
    {
        Mode next = Mode.values()[(mode().ordinal() + 1) % Mode.values().length];
        entityData.set(MODE, next.ordinal());
        followed = next == Mode.FOLLOW ? player.getUUID() : null;
        getNavigation().stop();
        player.sendOverlayMessage(Component.translatable("dust.golem.mode." + next.id, getDisplayName()));
    }

    // ---- armor, for its looks ----

    private static EntityDataAccessor<ItemStack> armorData(net.minecraft.world.entity.EquipmentSlot slot)
    {
        return switch (slot) {
            case HEAD -> ARMOR_HEAD;
            case CHEST -> ARMOR_CHEST;
            case LEGS -> ARMOR_LEGS;
            default -> ARMOR_FEET;
        };
    }

    // The piece it wears in that slot (HEAD, CHEST, LEGS or FEET): only drawn, never worn as armor (no protection, no
    // enchantments working)
    public ItemStack cosmetic(net.minecraft.world.entity.EquipmentSlot slot)
    {
        return entityData.get(armorData(slot));
    }

    private void setCosmetic(net.minecraft.world.entity.EquipmentSlot slot, ItemStack stack)
    {
        entityData.set(armorData(slot), stack);
    }

    private static final net.minecraft.world.entity.EquipmentSlot[] ARMOR_SLOTS = {net.minecraft.world.entity.EquipmentSlot.HEAD,
            net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};

    // The slot a piece of armor goes in (one with a look: helmets, chestplates, leggings, boots), or null
    public static net.minecraft.world.entity.@Nullable EquipmentSlot armorSlot(ItemStack stack)
    {
        net.minecraft.world.item.equipment.Equippable equippable = stack.get(net.minecraft.core.component.DataComponents.EQUIPPABLE);
        if (equippable == null || equippable.assetId().isEmpty()) return null;
        net.minecraft.world.entity.EquipmentSlot slot = equippable.slot();
        return slot.getType() == net.minecraft.world.entity.EquipmentSlot.Type.HUMANOID_ARMOR ? slot : null;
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
        boolean resting = wears(GolemAccessory.RESTING) && !busy() && idleTicks > 60 && fuel < MAX_FUEL
                && com.mowmaster.dust.Features.Magic.ChunkAura.of(level, blockPosition()).total() >= 1;
        boolean sit = beingMended() || resting || mode() == Mode.STAY;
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
        if (speed != null) speed.setBaseValue(material().speed * (1.0 - 0.15 * oxidation()) * (wears(GolemAccessory.SWIFT) ? 1.25 : 1.0)
                * (1.0 + 0.05 * golemLevel()));
    }

    // How long it waits at a job of this kind before doing it: a Gold Golem works fast at everything, a Straw Golem at
    // harvesting and planting
    public int workDelay(GolemJob.Kind kind)
    {
        GolemMaterial material = material();
        if (material == GolemMaterial.GOLD) return 1;
        if (material == GolemMaterial.STRAW && (kind == GolemJob.Kind.HARVEST || kind == GolemJob.Kind.PLANT)) return 1;
        return Math.max(1, WORK_DELAY - golemLevel());
    }

    // How fast it walks for a job (1: its usual speed): a Copper Golem hurries with a Carry rune's loads
    public double jobSpeed(boolean carryingLoad)
    {
        return carryingLoad && material() == GolemMaterial.COPPER ? 1.5 : 1.0;
    }

    // Lantern and Mending Charm; smoke now and then while it's out of fuel and has been told to work
    private void accessoryTick(ServerLevel level)
    {
        if (mode() == Mode.WORK && !canWork() && tickCount % 60 == 0) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.SMOKE, getX(), getY() + getBbHeight(), getZ(), 3, 0.15, 0.1, 0.15, 0.01);
        }
        if (wears(GolemAccessory.LANTERN) && tickCount % GolemAccessory.LANTERN_EVERY == 0 && busy() && canWork()) {
            net.minecraft.core.BlockPos pos = blockPosition();
            if (level.getMaxLocalRawBrightness(pos) < GolemAccessory.LANTERN_LIGHT
                    && level.getMaxLocalRawBrightness(pos.above()) < GolemAccessory.LANTERN_LIGHT
                    && com.mowmaster.dust.DustRegistries.DustBlockRegistry.SPELL_LIGHT.get() instanceof com.mowmaster.dust.Features.Spells.blocks.SpellLightBlock light
                    && light.place(level, pos.above(), 0xFFE6A0)) {
                useFuel();
                level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.5F, 1.6F);
            }
        }
        if (wears(GolemAccessory.MENDING) && tickCount % GolemAccessory.MENDING_EVERY == 0 && getHealth() < getMaxHealth() && !beingMended()
                && fuel >= Math.max(1, fuelPerJob())) {
            fuel -= Math.max(1, fuelPerJob());
            heal(2.0F);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, getX(), getY() + getBbHeight() * 0.7, getZ(), 3, 0.25, 0.25, 0.25, 0);
        }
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

    // Dust a job uses (golems.fuel_per_job)
    public static int fuelPerJob()
    {
        return com.mowmaster.dust.DustConfig.GOLEM_FUEL_PER_JOB.get();
    }

    public boolean canWork()
    {
        return fuel >= fuelPerJob();
    }

    public void useFuel()
    {
        fuel = Math.max(0, fuel - fuelPerJob());
    }

    // The fuel a job of this kind uses: heavy jobs (mining, felling, a catch) golems.heavy_job_fuel times as much
    public void useFuel(GolemJob.Kind kind)
    {
        boolean heavy = kind == GolemJob.Kind.MINE || kind == GolemJob.Kind.WOODCUT || kind == GolemJob.Kind.FISH;
        fuel = Math.max(0, fuel - fuelPerJob() * (heavy ? com.mowmaster.dust.DustConfig.GOLEM_HEAVY_JOB_FUEL.get() : 1));
    }

    // ---- runes it's linked to ----

    public List<RuneRef> linkedRunes()
    {
        return linkedRunes;
    }

    // Tells clients its links (after any change)
    private void syncLinks()
    {
        StringBuilder text = new StringBuilder();
        for (RuneRef ref : linkedRunes) {
            if (!text.isEmpty()) text.append(';');
            text.append(ref.space().getX()).append(',').append(ref.space().getY()).append(',').append(ref.space().getZ()).append(',').append(ref.side().ordinal());
        }
        entityData.set(LINKS, text.toString());
    }

    // Its links, as clients know them
    public List<RuneRef> clientLinks()
    {
        List<RuneRef> links = new ArrayList<>();
        String text = entityData.get(LINKS);
        if (text.isEmpty()) return links;
        for (String part : text.split(";")) {
            String[] bits = part.split(",");
            if (bits.length != 4) continue;
            try {
                links.add(new RuneRef(new net.minecraft.core.BlockPos(Integer.parseInt(bits[0]), Integer.parseInt(bits[1]), Integer.parseInt(bits[2])),
                        net.minecraft.core.Direction.values()[Integer.parseInt(bits[3])]));
            } catch (RuntimeException ignored) {
                // A malformed entry is skipped
            }
        }
        return links;
    }

    // Forgets links to runes that are gone (their chunk loaded, the rune not there)
    public void pruneLinks(ServerLevel level)
    {
        if (linkedRunes.removeIf(ref -> level.isLoaded(ref.space()) && WorkRunes.at(level, ref.space(), ref.side()) == null)) syncLinks();
    }

    // Links it to the rune, or unlinks it if it was; false if it's already linked to MAX_LINKED_RUNES others
    public boolean toggleLinked(RuneRef rune)
    {
        if (linkedRunes.remove(rune)) {
            syncLinks();
            return true;
        }
        if (linkedRunes.size() >= MAX_LINKED_RUNES) return false;
        linkedRunes.add(rune);
        syncLinks();
        return true;
    }

    // ---- tools and weapons ----

    // Something it can be given to hold: a tool (pickaxe, axe, shovel, hoe), a weapon, or a fishing rod; not shears
    // (they take things off it)
    public static boolean equippable(ItemStack stack)
    {
        if (stack.isEmpty() || stack.is(net.minecraft.world.item.Items.SHEARS)) return false;
        return stack.has(net.minecraft.core.component.DataComponents.TOOL) || stack.has(net.minecraft.core.component.DataComponents.WEAPON)
                || stack.getItem() instanceof net.minecraft.world.item.FishingRodItem;
    }

    // Whether what it holds suits this kind of job (it takes those first): a pickaxe or shovel that digs the block (Mine),
    // an axe (Woodcut), a fishing rod (Fish), a weapon (Guard, Hunt), a hoe (Harvest)
    public boolean suits(GolemJob.Kind kind, net.minecraft.core.BlockPos target)
    {
        ItemStack held = tool();
        if (held.isEmpty()) return false;
        return switch (kind) {
            case MINE -> level().isLoaded(target) && held.getDestroySpeed(level().getBlockState(target)) > 1.0F;
            case WOODCUT -> held.is(net.minecraft.tags.ItemTags.AXES);
            case FISH -> held.getItem() instanceof net.minecraft.world.item.FishingRodItem;
            case GUARD, HUNT -> held.has(net.minecraft.core.component.DataComponents.WEAPON);
            case HARVEST -> held.is(net.minecraft.tags.ItemTags.HOES);
            default -> false;
        };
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
            accessoryTick(level);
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
        ItemStack first = inventory.getItems().stream().filter(stack -> !stack.isEmpty()).findFirst().orElse(ItemStack.EMPTY);
        if (!ItemStack.isSameItemSameComponents(first, load())) entityData.set(LOAD, first.isEmpty() ? ItemStack.EMPTY : first.copyWithCount(1));
    }

    // The first thing it carries, as it's shown holding it
    public ItemStack load() { return entityData.get(LOAD); }

    // ---- players ----

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand)
    {
        ItemStack held = player.getItemInHand(hand);
        if (!(level() instanceof ServerLevel level)) return held.isEmpty() || isFuel(held) || traitItem(held) || held.getItem() instanceof GolemAccessoryItem
                || held.getItem() instanceof GolemWandItem || armorSlot(held) != null || equippable(held) || (held.is(net.minecraft.world.item.Items.SHEARS) && wearsAnything())
                ? InteractionResult.SUCCESS : InteractionResult.PASS;
        if (held.getItem() instanceof GolemWandItem) {
            RuneRef picked = held.get(DustComponentDataRegistry.SELECTED_RUNE.get());
            net.minecraft.world.item.DyeColor groupDye = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND)
                    .get(net.minecraft.core.component.DataComponents.DYE);
            if (groupDye != null) {
                // A dye in the other hand: it joins that colour's group (again: leaves it)
                int id = groupDye.ordinal();
                setGroup(group() == id ? -1 : id);
                player.sendOverlayMessage(group() < 0 ? Component.translatable("dust.golem.group_left", getDisplayName())
                        : Component.translatable("dust.golem.group_joined", getDisplayName(), Component.translatable("color.minecraft." + groupDye.getSerializedName())));
            } else if (player.isSecondaryUseActive()) {
                // Sneaking: every rune link cleared
                linkedRunes.clear();
                syncLinks();
                player.sendOverlayMessage(Component.translatable("dust.golem.links_cleared", getDisplayName()));
            } else if (picked != null) {
                boolean was = linkedRunes.contains(picked);
                if (!toggleLinked(picked)) player.sendOverlayMessage(Component.translatable("dust.golem.links_full", getDisplayName(), MAX_LINKED_RUNES));
                else player.sendOverlayMessage(Component.translatable(was ? "dust.golem.unlinked" : "dust.golem.linked", getDisplayName(), linkedRunes.size(), MAX_LINKED_RUNES));
            } else nextMode(player);
            level.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.8F, 1.2F);
            return InteractionResult.SUCCESS;
        }
        // (an axe on a waxed or oxidised Copper Golem scrapes it instead: traitInteract)
        boolean scrapes = material() == GolemMaterial.COPPER && held.is(net.minecraft.tags.ItemTags.AXES) && (waxed() || oxidation() > 0);
        if (equippable(held) && !scrapes) {
            ItemStack before = holdTool(held.split(1));
            if (!before.isEmpty()) com.mowmaster.mowlib.storage.StorageInteractions.giveToPlayer(player, before);
            level.playSound(null, blockPosition(), SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.NEUTRAL, 1.0F, 1.2F);
            return InteractionResult.SUCCESS;
        }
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
            ItemStack before = putOn(held.split(1));
            if (!before.isEmpty()) com.mowmaster.mowlib.storage.StorageInteractions.giveToPlayer(player, before);
            level.playSound(null, blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.NEUTRAL, 1.0F, 1.0F);
            return InteractionResult.SUCCESS;
        }
        net.minecraft.world.entity.EquipmentSlot armorSlot = armorSlot(held);
        if (armorSlot != null) {
            ItemStack before = cosmetic(armorSlot);
            setCosmetic(armorSlot, held.split(1));
            if (!before.isEmpty()) com.mowmaster.mowlib.storage.StorageInteractions.giveToPlayer(player, before);
            level.playSound(null, blockPosition(), SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.NEUTRAL, 1.0F, 1.0F);
            return InteractionResult.SUCCESS;
        }
        if (held.is(net.minecraft.world.item.Items.SHEARS) && wearsAnything()) {
            ItemStack off = ItemStack.EMPTY;
            if (!secondAccessory.isEmpty()) off = wearSecond(ItemStack.EMPTY);
            else if (!accessory.isEmpty()) off = wear(ItemStack.EMPTY);
            else for (net.minecraft.world.entity.EquipmentSlot slot : ARMOR_SLOTS) {
                if (cosmetic(slot).isEmpty()) continue;
                off = cosmetic(slot);
                setCosmetic(slot, ItemStack.EMPTY);
                break;
            }
            // Last, the tool in its hand
            if (off.isEmpty()) off = holdTool(ItemStack.EMPTY);
            com.mowmaster.mowlib.storage.StorageInteractions.giveToPlayer(player, off);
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

    private boolean wearsAnything()
    {
        if (!accessory.isEmpty() || !secondAccessory.isEmpty() || !tool().isEmpty()) return true;
        for (net.minecraft.world.entity.EquipmentSlot slot : ARMOR_SLOTS) if (!cosmetic(slot).isEmpty()) return true;
        return false;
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
        if (!secondAccessory.isEmpty()) com.mowmaster.mowlib.storage.StorageInteractions.giveToPlayer(player, wearSecond(ItemStack.EMPTY));
        if (!tool().isEmpty()) com.mowmaster.mowlib.storage.StorageInteractions.giveToPlayer(player, holdTool(ItemStack.EMPTY));
        for (net.minecraft.world.entity.EquipmentSlot slot : ARMOR_SLOTS) {
            if (!cosmetic(slot).isEmpty()) com.mowmaster.mowlib.storage.StorageInteractions.giveToPlayer(player, cosmetic(slot));
            setCosmetic(slot, ItemStack.EMPTY);
        }
        ItemStack item = new ItemStack(Golems.ITEMS.get(material()).get());
        item.set(DustComponentDataRegistry.GOLEM_FUEL.get(), fuel);
        if (experience > 0) item.set(DustComponentDataRegistry.GOLEM_EXPERIENCE.get(), experience);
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
        if (!secondAccessory.isEmpty()) spawnAtLocation(level, secondAccessory);
        for (net.minecraft.world.entity.EquipmentSlot slot : ARMOR_SLOTS) if (!cosmetic(slot).isEmpty()) spawnAtLocation(level, cosmetic(slot));
        spawnAtLocation(level, new ItemStack(Golems.CORE.get()));
    }

    // Gone (killed, picked up, unloaded): a block it was digging stops showing cracks
    @Override
    public void remove(RemovalReason reason)
    {
        if (doing != null && doing.kind == GolemJob.Kind.MINE && level() instanceof ServerLevel level) level.destroyBlockProgress(getId(), doing.target, -1);
        super.remove(reason);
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
        if (!secondAccessory.isEmpty()) output.store("second_accessory", ItemStack.CODEC, secondAccessory);
        output.putInt("experience", experience);
        if (!linkedRunes.isEmpty()) output.store("linked_runes", RuneRef.CODEC.listOf(), List.copyOf(linkedRunes));
        if (owner != null) output.store("owner", net.minecraft.core.UUIDUtil.CODEC, owner);
        output.putString("mode", mode().id);
        output.putInt("group", group());
        if (followed != null) output.store("followed", net.minecraft.core.UUIDUtil.CODEC, followed);
        if (anchor != null) output.store("anchor", net.minecraft.core.BlockPos.CODEC, anchor);
        List<ItemStack> armor = new ArrayList<>();
        for (net.minecraft.world.entity.EquipmentSlot slot : ARMOR_SLOTS) armor.add(cosmetic(slot).copy());
        output.store("cosmetic_armor", ItemStack.OPTIONAL_CODEC.listOf(), armor);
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
        secondAccessory = input.read("second_accessory", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        experience = input.getIntOr("experience", 0);
        linkedRunes.clear();
        input.read("linked_runes", RuneRef.CODEC.listOf()).ifPresent(linkedRunes::addAll);
        syncLinks();
        owner = input.read("owner", net.minecraft.core.UUIDUtil.CODEC).orElse(null);
        GolemAccessory worn = accessory(), wornSecond = secondAccessory();
        entityData.set(WORN, worn == null ? "" : worn.id);
        entityData.set(WORN_SECOND, wornSecond == null ? "" : wornSecond.id);
        entityData.set(GROUP, input.getIntOr("group", -1));
        String modeId = input.getStringOr("mode", Mode.WORK.id);
        for (Mode each : Mode.values()) if (each.id.equals(modeId)) entityData.set(MODE, each.ordinal());
        followed = input.read("followed", net.minecraft.core.UUIDUtil.CODEC).orElse(null);
        anchorAt(wears(GolemAccessory.BALL_AND_CHAIN) ? input.read("anchor", net.minecraft.core.BlockPos.CODEC).orElse(blockPosition()) : null);
        input.read("cosmetic_armor", ItemStack.OPTIONAL_CODEC.listOf()).ifPresent(armor -> {
            for (int i = 0; i < armor.size() && i < ARMOR_SLOTS.length; i++) setCosmetic(ARMOR_SLOTS[i], armor.get(i));
        });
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
