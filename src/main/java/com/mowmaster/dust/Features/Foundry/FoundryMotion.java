package com.mowmaster.dust.Features.Foundry;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

// How an Elemental Foundry moves, worked out by each client for itself from what it knows of it (FoundryBlockEntity), and by
// guide scenes: called once a tick. Each part keeps where it was last tick too, so frames in between are smooth (at).
//   lungs      the bellows: 1 full, 0 squeezed flat. Working, they fill over the first part of a breath and are squeezed
//              hard at WORK_AT; with nothing to do they rise and fall slowly, as if asleep; out of Fire dust they hang half
//              empty, still
//   heart      swells on each beat, twice (lub-dub), once a second at work, slower asleep, not at all when it's out
//   rollers    turn while there's something going down (faster with Fracture dust: they're crushing ore)
//   wheel      the flywheel at the back, always a little behind the bellows
//   jaw        opens to spit, stays open while things come out, then drops shut
//   heat       how hot everything glows: 0 out, up to 1 with each breath out
//   eyes       the two gauges: they blink now and then
//   caps       the chimneys' lids, knocked up by each breath out
public final class FoundryMotion
{
    // One moving thing: where it is, and where it was last tick
    public static final class Part
    {
        private float now, before;

        private void to(float value)
        {
            before = now;
            now = value;
        }

        // Moves a share of the way there
        private void toward(float value, float share)
        {
            to(now + (value - now) * share);
        }

        public float at(float partialTick)
        {
            return Mth.lerp(partialTick, before, now);
        }

        public float now()
        {
            return now;
        }
    }

    public final Part lungs = new Part();
    public final Part heart = new Part();
    public final Part jaw = new Part();
    public final Part heat = new Part();
    public final Part eyes = new Part();
    public final Part caps = new Part();
    // Degrees, always growing
    public final Part rollers = new Part();
    public final Part wheel = new Part();

    private static final int SLEEP_BREATH = 120;
    private static final int WORK_BEAT = 20, SLEEP_BEAT = 44;
    private static final int JAW_STAYS_OPEN = 7;

    private final RandomSource random = RandomSource.create(7);
    private int ticks;
    private int sinceBeat = 1000;
    private int jawHeld;
    private int blink = 60;
    private float rollerSpeed, wheelSpeed;
    private float lastBreath = -1;

    // What happened this tick, for the sounds and smoke (Client/FoundryEffects)
    private boolean beat, breatheIn, breatheOut, jawShut, jawOpened, opening;

    public boolean beat() { return beat; }
    public boolean breatheIn() { return breatheIn; }
    public boolean breatheOut() { return breatheOut; }
    public boolean jawShut() { return jawShut; }
    public boolean jawOpened() { return jawOpened; }
    public boolean working() { return lastBreath >= 0; }
    public int ticks() { return ticks; }

    // Its mouth opens (again): something is coming out
    public void spit()
    {
        if (jawHeld <= 0) opening = true;
        jawHeld = JAW_STAYS_OPEN;
    }

    // breath: how far through a breath it is (0-1), or below 0 if it isn't working
    void tick(boolean lit, boolean paused, float breath, boolean air, boolean fracture)
    {
        beat = breatheIn = breatheOut = jawShut = false;
        // spit comes between ticks: seen on the next one
        jawOpened = opening;
        opening = false;
        ticks++;
        if (paused) {
            // It holds its breath: everything stops where it is, and cools a little
            for (Part part : new Part[] {lungs, jaw, eyes, caps, rollers, wheel}) part.to(part.now);
            heart.toward(0, 0.2F);
            heat.toward(lit ? 0.3F : 0, 0.05F);
            lastBreath = breath;
            return;
        }
        boolean working = lit && breath >= 0;

        // The bellows
        float squeeze = FoundryBlockEntity.WORK_AT;
        if (working) {
            boolean fresh = lastBreath < 0 || breath < lastBreath;
            if (fresh) breatheIn = true;
            float in = squeeze - 0.25F;
            if (breath >= in && lastBreath < in && !fresh) breatheOut = true;
            // Full by `in`, squeezed flat by a little after the work's done; deeper breaths with Air
            float depth = air ? 1F : 0.8F;
            float target = breath < in ? Mth.sin(breath / in * Mth.HALF_PI) * depth : depth * (1 - Mth.clamp((breath - in) / 0.3F, 0F, 1F));
            lungs.toward(target, 0.45F);
        } else if (lit) {
            float phase = ticks % SLEEP_BREATH / (float) SLEEP_BREATH;
            lungs.toward(0.35F + 0.2F * Mth.sin(phase * Mth.TWO_PI), 0.12F);
        } else lungs.toward(0.28F, 0.05F);

        // The heart: two swells a beat
        int every = working ? WORK_BEAT : SLEEP_BEAT;
        if (lit && ++sinceBeat >= every) {
            sinceBeat = 0;
            beat = true;
        }
        float swell = !lit ? 0 : swell(sinceBeat, 0) + 0.7F * swell(sinceBeat, 5);
        heart.to(working ? swell : swell * 0.6F);

        // Turning parts gather speed and run down again
        rollerSpeed += ((working ? fracture ? 16F : 9F : 0F) - rollerSpeed) * 0.12F;
        wheelSpeed += ((working ? 12F : lit ? 1.5F : 0F) - wheelSpeed) * 0.04F;
        rollers.to(rollers.now + rollerSpeed);
        wheel.to(wheel.now + wheelSpeed);

        // The mouth: quick to open, then dropped shut
        if (jawHeld > 0) {
            jawHeld--;
            jaw.toward(1F, 0.55F);
        } else {
            float before = jaw.now;
            jaw.to(Math.max(0F, jaw.now - 0.3F));
            if (before > 0 && jaw.now <= 0) jawShut = true;
        }

        // Heat: a glow that breathes out with it
        float glow = !lit ? 0F : working ? 0.65F + 0.35F * (breath >= squeeze - 0.25F ? 1F : 0F) : 0.42F;
        heat.toward(glow, glow > heat.now ? 0.25F : 0.06F);

        // The chimney lids: thrown up by a breath out, then rattling down
        if (breatheOut) caps.to(1F);
        else caps.toward(working ? 0.15F * (random.nextFloat()) : 0F, 0.22F);

        // The eyes: shut for a moment now and then (shut for good when it's out)
        if (!lit) eyes.toward(0.75F, 0.05F);
        else if (--blink <= 0) {
            eyes.toward(1F, 0.6F);
            if (blink < -3) blink = 50 + random.nextInt(130);
        } else eyes.toward(0F, 0.4F);

        lastBreath = working ? breath : -1;
    }

    // One swell of the heart, starting at a tick: up in two ticks, then dying away
    private static float swell(int since, int start)
    {
        float t = since - start;
        if (t < 0) return 0;
        return t < 2 ? t / 2 : Math.max(0F, 1 - (t - 2) / 6F);
    }
}
