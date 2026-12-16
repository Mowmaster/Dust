package com.mowmaster.dust.DustRegistries;

import com.mowmaster.dust.Features.Spells.mobeffects.SpellMobEffect;
import com.mowmaster.dust.Features.Spells.mobeffects.TickingMobEffect;
import com.mowmaster.dust.Features.Spells.mobeffects.SpellMobEffects;
import com.mowmaster.dust.Features.Spells.mobeffects.MovementEffects;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.EffectScrolls.DustEffects.EffectAuraReplentish;
import com.mowmaster.dust.Features.EffectScrolls.DustEffects.EffectFireScorch;
import com.mowmaster.dust.Features.EffectScrolls.DustEffects.EffectVoidMagnet;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.consume_effects.ConsumeEffect;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class DustEffectsRegistry
{
    public static final DeferredRegister<MobEffect> MOB_EFFECTS =
            DeferredRegister.create(BuiltInRegistries.MOB_EFFECT, DustReferences.MODID);


    //uses hex for color values
    public static final Holder<MobEffect> EFFECT_SCORCH =
            MOB_EFFECTS.register("effect_scorch", () -> new EffectFireScorch(MobEffectCategory.HARMFUL, 0x36ebab));
    public static final Holder<MobEffect> EFFECT_MAGNET =
            MOB_EFFECTS.register("effect_magnet", () -> new EffectVoidMagnet(MobEffectCategory.BENEFICIAL, 0x36ebab));


    // ---- spell effects (Features/Spells) ----
    // Earth on yourself: harder to knock back (+50% knockback resistance per level)
    public static final Holder<MobEffect> STEADFAST = MOB_EFFECTS.register("steadfast", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0x8B5A2B)
            .addAttributeModifier(Attributes.KNOCKBACK_RESISTANCE, Identifier.fromNamespaceAndPath(DustReferences.MODID, "effect.steadfast"), 0.5,
                    AttributeModifier.Operation.ADD_VALUE));
    // Order on a mob: it won't pick a target (SpellMobEffects)
    public static final Holder<MobEffect> CALMED = MOB_EFFECTS.register("calmed", () -> new SpellMobEffect(MobEffectCategory.NEUTRAL, 0xF0F0FF));
    // Chaos on yourself: steps up a full block (the strength, speed, hunger, mining fatigue and nausea that come with it
    // are added alongside: ChaosEffect)
    public static final Holder<MobEffect> RAGE = MOB_EFFECTS.register("rage", () -> new SpellMobEffect(MobEffectCategory.NEUTRAL, 0x5A0A2A)
            .addAttributeModifier(Attributes.STEP_HEIGHT, Identifier.fromNamespaceAndPath(DustReferences.MODID, "effect.rage"), 0.5,
                    AttributeModifier.Operation.ADD_VALUE));

    // Charm (the Creature + Soul fusion, Features/Spells/effects/Charm): on a creature or player, the caster's ally while it
    // lasts (hearts over its head); on yourself (Alluring), animals near you are friendly and follow you
    public static final Holder<MobEffect> CHARMED = MOB_EFFECTS.register("charmed", () -> new SpellMobEffect(MobEffectCategory.NEUTRAL, 0xFF6FB5));
    public static final Holder<MobEffect> ALLURING = MOB_EFFECTS.register("alluring", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0xFFA3D1));
    // Time Warp (the Energy + Warp fusion, Features/Spells/effects/TimeWarp): when it ends, for any reason, back to where
    // and how you were when it was cast
    public static final Holder<MobEffect> TIME_WARPED = MOB_EFFECTS.register("time_warped", () -> new SpellMobEffect(MobEffectCategory.NEUTRAL, 0x7AE0FF));

    // Ice on yourself: puts out fire and keeps it out while it lasts
    public static final Holder<MobEffect> COOLING = MOB_EFFECTS.register("cooling", () -> new TickingMobEffect(MobEffectCategory.BENEFICIAL, 0xA8E4FF, 1,
            (level, entity, amplifier) -> entity.clearFire()));
    // Ice on a mob: slowed (15% a level) and frosted over (the powder snow overlay, without its damage)
    public static final Holder<MobEffect> CHILLED = MOB_EFFECTS.register("chilled", () -> new TickingMobEffect(MobEffectCategory.HARMFUL, 0x7FCFFF, 1,
            (level, entity, amplifier) -> entity.setTicksFrozen(Math.max(entity.getTicksFrozen(), entity.getTicksRequiredToFreeze() - 1)))
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, id("effect.chilled"), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL,
                    amplifier -> -Math.min(0.9, 0.15 * (amplifier + 1))));
    // Stone on yourself: physical damage (anything armour can stop, and kinetic) is cut 20% a level, up to 80%
    public static final Holder<MobEffect> STONE_SKIN = MOB_EFFECTS.register("stone_skin", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0x8C8C8C));
    // Metal on yourself: projectiles do nothing (unless they pierce)
    public static final Holder<MobEffect> IRON_SKIN = MOB_EFFECTS.register("iron_skin", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0xD8D8D8));
    // Metal on a mob: half a heart every 2 seconds (faster with level), on any difficulty, until cured (milk, healing)
    public static final Holder<MobEffect> BLEEDING = MOB_EFFECTS.register("bleeding", () -> new TickingMobEffect(MobEffectCategory.HARMFUL, 0x8A0303, 40,
            (level, entity, amplifier) -> entity.hurtServer(level, level.damageSources().generic(), 1.0F)));
    // Abyss on yourself: heals you for 20% a level of the damage you deal
    public static final Holder<MobEffect> LIFE_LEECH = MOB_EFFECTS.register("life_leech", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0x3B0A4F));
    // Abyss on a mob: no spells, shields, drinking potions, or teleporting
    public static final Holder<MobEffect> SILENCED = MOB_EFFECTS.register("silenced", () -> new SpellMobEffect(MobEffectCategory.HARMFUL, 0x1E0A2E));
    // Damage on yourself: magic damage is cut 25% a level, up to 80%
    public static final Holder<MobEffect> MAGIC_WARD = MOB_EFFECTS.register("magic_ward", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0xB04BFF));
    // Energy on yourself: each hit you land gives you a point of mana back
    public static final Holder<MobEffect> ENERGY_DRAIN = MOB_EFFECTS.register("energy_drain", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0xFFE45C));
    // Energy on a mob: charge building up; the level is the stacks (EnergyCharge); at 100 it bursts
    public static final Holder<MobEffect> CHARGED = MOB_EFFECTS.register("charged", () -> new SpellMobEffect(MobEffectCategory.HARMFUL, 0xFFF27A));
    // Creature on yourself: double damage to what something else has just been fighting
    public static final Holder<MobEffect> PACK_TACTICS = MOB_EFFECTS.register("pack_tactics", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0xC47A3C));
    // Creature on a mob: it takes double damage from everything
    public static final Holder<MobEffect> MARKED = MOB_EFFECTS.register("marked", () -> new SpellMobEffect(MobEffectCategory.HARMFUL, 0xFF3030));
    // Plants on a mob: slowed 30% a level, and thorns prick it each second it keeps moving
    public static final Holder<MobEffect> TANGLED = MOB_EFFECTS.register("tangled", () -> new TickingMobEffect(MobEffectCategory.HARMFUL, 0x3C8A2E, 20,
            (level, entity, amplifier) -> {
                if (entity.position().distanceToSqr(entity.xo, entity.yo, entity.zo) > 1.0E-4) entity.hurtServer(level, level.damageSources().sweetBerryBush(), 1.0F);
            })
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, id("effect.tangled"), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL,
                    amplifier -> -Math.min(0.9, 0.3 * (amplifier + 1))));
    // Trees on yourself: whatever hits you takes half a heart a level back
    public static final Holder<MobEffect> THORNS = MOB_EFFECTS.register("thorns", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0x5A7A2A));
    // Knowledge on yourself: 50% more experience a level from orbs
    public static final Holder<MobEffect> INSIGHT = MOB_EFFECTS.register("insight", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0x7FFF7F));
    // Knowledge on a mob: it drops 50% more experience a level when killed
    public static final Holder<MobEffect> ENLIGHTENED = MOB_EFFECTS.register("enlightened", () -> new SpellMobEffect(MobEffectCategory.NEUTRAL, 0xB8FFB8));
    // Fungus on yourself: poison, mining fatigue and slowness can't take hold
    public static final Holder<MobEffect> FUNGAL = MOB_EFFECTS.register("fungal", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0x9C6B4E));
    // Death on yourself: withering, drowning and hunger can't touch you
    public static final Holder<MobEffect> DEATHLESS = MOB_EFFECTS.register("deathless", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0x2B2B2B));
    // Change on yourself: harmful effects take hold at half strength, and Fractured can't take hold
    public static final Holder<MobEffect> ADAPTIVE = MOB_EFFECTS.register("adaptive", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0xD45CFF));
    // Mud on yourself: slowing ground (soul sand, honey), water and being off the ground don't slow you
    public static final Holder<MobEffect> SURE_FOOTING = MOB_EFFECTS.register("sure_footing", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0x6B4A2B)
            .addAttributeModifier(Attributes.MOVEMENT_EFFICIENCY, id("effect.sure_footing.ground"), 1.0, AttributeModifier.Operation.ADD_VALUE)
            .addAttributeModifier(Attributes.WATER_MOVEMENT_EFFICIENCY, id("effect.sure_footing.water"), 1.0, AttributeModifier.Operation.ADD_VALUE)
            .addAttributeModifier(Attributes.SUBMERGED_MINING_SPEED, id("effect.sure_footing.mining"), 0.8, AttributeModifier.Operation.ADD_VALUE));
    // Gem on yourself: projectiles bounce back at whoever shot them
    public static final Holder<MobEffect> REFLECTING = MOB_EFFECTS.register("reflecting", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0x4FE0D0));
    // Sagittarius (blessed modifier): steps up full blocks
    public static final Holder<MobEffect> STEP_ASSIST = MOB_EFFECTS.register("step_assist", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0x8FBF5A)
            .addAttributeModifier(Attributes.STEP_HEIGHT, id("effect.step_assist"), 0.5, AttributeModifier.Operation.ADD_VALUE));
    // Capricorn (blessed modifier): the next attack is turned back on the attacker, and this ends (SpellMobEffects)
    public static final Holder<MobEffect> REBUKE = MOB_EFFECTS.register("rebuke", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0xE0D070));
    // Protection on a mob: projectiles do 50% more a level to it
    public static final Holder<MobEffect> PIERCED = MOB_EFFECTS.register("pierced", () -> new SpellMobEffect(MobEffectCategory.HARMFUL, 0xA0A0C0));
    // Fracture on a mob: its max health is lowered 20% a level (up to 80%)
    public static final Holder<MobEffect> FRACTURED = MOB_EFFECTS.register("fractured", () -> new SpellMobEffect(MobEffectCategory.HARMFUL, 0x9C7A5A)
            .addAttributeModifier(Attributes.MAX_HEALTH, id("effect.fractured"), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL,
                    amplifier -> -Math.min(0.8, 0.2 * (amplifier + 1))));
    // Lightning on a mob: lightning does 50% more a level to it (lightning spells homing on it come later)
    public static final Holder<MobEffect> CONDUCTIVE = MOB_EFFECTS.register("conductive", () -> new SpellMobEffect(MobEffectCategory.HARMFUL, 0x9FD8FF));

    // Vacuum on yourself: items, experience and creatures within 5 blocks (more with level) are drawn in to you
    public static final Holder<MobEffect> VACUUM = MOB_EFFECTS.register("vacuum", () -> new TickingMobEffect(MobEffectCategory.BENEFICIAL, 0x6A5ACD, 1,
            SpellMobEffects::vacuumTick));
    // Growth on yourself: bigger (a quarter more a level)
    public static final Holder<MobEffect> GROWN = MOB_EFFECTS.register("grown", () -> new SpellMobEffect(MobEffectCategory.NEUTRAL, 0x7FD650)
            .addAttributeModifier(Attributes.SCALE, id("effect.grown"), AttributeModifier.Operation.ADD_VALUE, amplifier -> 0.25 * (amplifier + 1)));
    // The Growth + Chaos fusion, on yourself or a mob: a quarter smaller a level (Grown the other way), down to a tenth
    public static final Holder<MobEffect> SHRUNK = MOB_EFFECTS.register("shrunk", () -> new SpellMobEffect(MobEffectCategory.NEUTRAL, 0xA070D8)
            .addAttributeModifier(Attributes.SCALE, id("effect.shrunk"), AttributeModifier.Operation.ADD_VALUE, amplifier -> -Math.min(0.9, 0.25 * (amplifier + 1))));
    // The Flight + Chaos fusion, on yourself or a mob: gravity turned upside down (Features/Spells/effects/GravityInversion).
    // The same upward pull as a block it lifts (GravityInversion.liftBlock): -0.05 a tick at level I, 0.02 more each level.
    // Vanilla gravity is 0.08, and ADD_MULTIPLIED_TOTAL multiplies it by (1 + amount): 1 - 1.625 = -0.625, times 0.08 is
    // -0.05; each level another -0.25 (-0.02).
    public static final Holder<MobEffect> INVERTED = MOB_EFFECTS.register("inverted", () -> new SpellMobEffect(MobEffectCategory.NEUTRAL, 0x8A4FD8)
            .addAttributeModifier(Attributes.GRAVITY, id("effect.inverted"), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, amplifier -> -(1.0625 + 0.0625 * amplifier)));
    // The Change + Creature fusion on a player: turned into a creature for its duration (Features/Spells/effects/Beastification;
    // the form itself is the player's beast_form attachment, cleared when this ends)
    public static final Holder<MobEffect> BEASTIFIED = MOB_EFFECTS.register("beastified", () -> new SpellMobEffect(MobEffectCategory.NEUTRAL, 0x8B5A2B));
    // Plants on yourself: in sunlight (the sky overhead, daytime, no rain on you) it heals half a heart; under cover (no
    // sky overhead) it feeds a player instead (1 food, and saturation). Every 2 seconds at level I, faster each level.
    public static final Holder<MobEffect> PHOTOSYNTHESIS = MOB_EFFECTS.register("photosynthesis", () -> new TickingMobEffect(MobEffectCategory.BENEFICIAL, 0x9ADB4A, 40,
            (level, entity, amplifier) -> {
                net.minecraft.core.BlockPos head = net.minecraft.core.BlockPos.containing(entity.getEyePosition());
                if (level.canSeeSky(head)) {
                    if (level.isBrightOutside() && !level.isRainingAt(head) && entity.getHealth() < entity.getMaxHealth()) entity.heal(1.0F);
                } else if (entity instanceof net.minecraft.world.entity.player.Player player) {
                    // eat(food, saturation modifier): 1 food, and 1 saturation (food x modifier x 2)
                    player.getFoodData().eat(1, 0.5F);
                }
            }));
    // Fungus on a mob: it hunts the monsters around it, and won't turn on whoever cast it or theirs
    public static final Holder<MobEffect> ENTHRALLED = MOB_EFFECTS.register("enthralled", () -> new TickingMobEffect(MobEffectCategory.NEUTRAL, 0xB07A50, 20,
            SpellMobEffects::thrallTick));
    // Flesh on a mob: it drops twice the meat, leather and the like when killed
    public static final Holder<MobEffect> BUTCHERED = MOB_EFFECTS.register("butchered", () -> new SpellMobEffect(MobEffectCategory.HARMFUL, 0xC05050));
    // Gem on a mob: held fast in crystal; when it breaks out it's hurt and left Brittle
    public static final Holder<MobEffect> ENCASED = MOB_EFFECTS.register("encased", () -> new SpellMobEffect(MobEffectCategory.HARMFUL, 0x4FE0D0)
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, id("effect.encased.move"), -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(Attributes.JUMP_STRENGTH, id("effect.encased.jump"), -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    // After breaking out of Encased: kinetic damage does 50% more a level
    public static final Holder<MobEffect> BRITTLE = MOB_EFFECTS.register("brittle", () -> new SpellMobEffect(MobEffectCategory.HARMFUL, 0x9FE0D8));

    // Tool on yourself: the right tool comes to hand, and a broken one is replaced (ToolSense)
    public static final Holder<MobEffect> TOOL_SENSE = MOB_EFFECTS.register("tool_sense", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0xC0C0C0));

    // ---- movement (Features/Spells/mobeffects/MovementEffects, the mixins) ----
    // Slime: the ground is as slick as ice
    public static final Holder<MobEffect> SLIPPERY = MOB_EFFECTS.register("slippery", () -> new SpellMobEffect(MobEffectCategory.NEUTRAL, 0x7FD67F));
    // Lightning on yourself: double-tap a movement key to dash a couple of blocks that way (client: DashHandler)
    public static final Holder<MobEffect> DASHING = MOB_EFFECTS.register("dashing", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0xBFE8FF));
    // Flight (stronger): glide like with an elytra, without one
    public static final Holder<MobEffect> GLIDING = MOB_EFFECTS.register("gliding", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0xE0F0FF));
    // Flight (strongest): fly as in creative while it lasts
    public static final Holder<MobEffect> SOARING = MOB_EFFECTS.register("soaring", () -> new TickingMobEffect(MobEffectCategory.BENEFICIAL, 0xFFFFFF, 10,
            MovementEffects::keepFlight));
    // Spirit on yourself: fly through blocks like a spectator
    public static final Holder<MobEffect> SPIRIT_FORM = MOB_EFFECTS.register("spirit_form", () -> new TickingMobEffect(MobEffectCategory.BENEFICIAL, 0xC8F0FF, 10,
            MovementEffects::keepFlight));
    // Spirit on a mob: a ghost for a while: it can't act or be hurt
    public static final Holder<MobEffect> GHOSTLY = MOB_EFFECTS.register("ghostly", () -> new SpellMobEffect(MobEffectCategory.NEUTRAL, 0xA0E0FF));
    // Soul on a player: their soul is out of their body (Features/Spells/soul/SoulEvents); it must get back before this ends
    public static final Holder<MobEffect> SOUL_SEVERED = MOB_EFFECTS.register("soul_severed", () -> new SpellMobEffect(MobEffectCategory.HARMFUL, 0x5FD9D9));
    // Magic on yourself: mana regenerates twice as fast (Features/Magic/PlayerMagicHelper.onPlayerTick)
    public static final Holder<MobEffect> MANA_SURGE = MOB_EFFECTS.register("mana_surge", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0x9F5FFF));
    // Radiance: fought another player in the last 5 minutes (can't be removed; Features/Spells/radiance/Radiance)
    public static final Holder<MobEffect> HOSTILE = MOB_EFFECTS.register("hostile", () -> new SpellMobEffect(MobEffectCategory.HARMFUL, 0xD03030));
    // Radiance: marked friendly by another player
    public static final Holder<MobEffect> FRIENDLY = MOB_EFFECTS.register("friendly", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0x40C040));
    // Trees on a mob: roots building up, a stack a level (Features/Spells/effects/RootParts). Each stack slows it
    // 0.8% (80% at 100); at 100 stacks a tree grows where it stands
    public static final Holder<MobEffect> ROOTING = MOB_EFFECTS.register("rooting", () -> new SpellMobEffect(MobEffectCategory.HARMFUL, 0x6B4F2A)
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, id("effect.rooting"), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL,
                    amplifier -> -Math.min(0.8, 0.008 * (amplifier + 1))));
    // Trees: held fast by the tree that grew around it: it can't move, jump or be knocked back
    public static final Holder<MobEffect> ROOTED = MOB_EFFECTS.register("rooted", () -> new SpellMobEffect(MobEffectCategory.HARMFUL, 0x3E6B2A)
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, id("effect.rooted"), -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(Attributes.JUMP_STRENGTH, id("effect.rooted_jump"), -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(Attributes.KNOCKBACK_RESISTANCE, id("effect.rooted_knockback"), 1.0, AttributeModifier.Operation.ADD_VALUE));
    // Crystal on yourself: holds half again as much mana and dust a level (Features/Magic/PlayerMagicHelper.manaCap)
    public static final Holder<MobEffect> CRYSTALLIZED = MOB_EFFECTS.register("crystallized", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0xB58CFF));
    // Seeds on yourself: mana stored as a seed (its level is how much, less 1), that bursts into healing when you drop
    // under 30% health (Features/Spells/effects/StoreParts)
    public static final Holder<MobEffect> SEED_OF_LIFE = MOB_EFFECTS.register("seed_of_life", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0x7FBF3F));
    // Rust on yourself: attacks on you are 15% weaker a level, up to 60% (Features/Spells/effects/RustParts)
    public static final Holder<MobEffect> CORROSIVE_AURA = MOB_EFFECTS.register("corrosive_aura", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0xB7591F));
    // Rust on a mob: its armour, tools and weapons wear twice as fast, once more a level (mixin/ItemStackCorrodingMixin)
    public static final Holder<MobEffect> CORRODING = MOB_EFFECTS.register("corroding", () -> new SpellMobEffect(MobEffectCategory.HARMFUL, 0x8A4A1C));
    // Fire on a mob: Scorch stacks burning it, its level the stacks (Features/Spells/effects/Scorching does the burning;
    // this shows it, and milk ends it)
    public static final Holder<MobEffect> SCORCHING = MOB_EFFECTS.register("scorching", () -> new SpellMobEffect(MobEffectCategory.HARMFUL, 0xFF6A00));
    // Water on yourself (WaterEffect): its potency's steps go to these in turn. Tidal Breath: Respiration (breath lasts
    // longer); Tidal Swiftness: 25% faster swimming a level; Tidal Grip: Aqua Affinity (mining underwater, 0.8 a level)
    public static final Holder<MobEffect> TIDAL_BREATH = MOB_EFFECTS.register("tidal_breath", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0x3F76E4)
            .addAttributeModifier(Attributes.OXYGEN_BONUS, id("effect.tidal_breath"), AttributeModifier.Operation.ADD_VALUE, amplifier -> amplifier + 1));
    public static final Holder<MobEffect> TIDAL_SWIFTNESS = MOB_EFFECTS.register("tidal_swiftness", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0x5FA8E8)
            .addAttributeModifier(net.neoforged.neoforge.common.NeoForgeMod.SWIM_SPEED, id("effect.tidal_swiftness"), AttributeModifier.Operation.ADD_MULTIPLIED_BASE,
                    amplifier -> 0.25 * (amplifier + 1)));
    public static final Holder<MobEffect> TIDAL_GRIP = MOB_EFFECTS.register("tidal_grip", () -> new SpellMobEffect(MobEffectCategory.BENEFICIAL, 0x2E5AA8)
            .addAttributeModifier(Attributes.SUBMERGED_MINING_SPEED, id("effect.tidal_grip"), AttributeModifier.Operation.ADD_VALUE, amplifier -> 0.8 * (amplifier + 1)));

    private static Identifier id(String path)
    {
        return Identifier.fromNamespaceAndPath(DustReferences.MODID, path);
    }

    public static void register(IEventBus eventBus)
    {
        MOB_EFFECTS.register(eventBus);
    }
}
