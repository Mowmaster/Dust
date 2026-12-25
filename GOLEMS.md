# Work Golems

Small helpers that do simple jobs around your base. You place **Work Runes** to give orders; any golem near a rune
(or linked to it) takes its jobs one at a time. Code: `src/main/java/com/mowmaster/dust/Features/Golems`.

## Getting started

1. Make a **Golem Core** in the Element Crafter: Alchemical Soot round a Creature crystal, with 50 Creature and 50 Spirit
   dust.
2. Make a golem: the core on two blocks of a material (see below), with 20 of the dust it runs on.
3. Right-click a block to set it down. Feed it its fuel dust (right-click it), or put Dust Jars of that dust near it.
4. Make a **Golem Wand** (a stick and a Glyph Stone, 20 Creature dust) and a **Work Rune**, and right-click a block's face
   to lay the rune. Runes are only seen while a wand is in your hotbar (or with reading glasses on).
5. With the wand, right-click the rune to pick it, then right-click chests to link them: that's where the rune's golems
   fetch supplies, or put away what they collect.

## Materials

Every golem is one entity whose material is saved on it. Fuel is the dust of its material's element.

| Material  | Made from      | Fuel      | Health | Stacks | Trait |
|-----------|----------------|-----------|-------:|-------:|-------|
| Straw     | hay bales      | Seeds     | 10 | 1 | quick; fastest at harvesting and planting; fire hurts it double |
| Wood      | logs           | Life      | 20 | 2 | the all-rounder |
| Clay      | clay           | Earth     | 25 | 4 | slow and steady, hard to knock back |
| Snow      | snow blocks    | Ice       | 14 | 2 | quick; melts in hot biomes, leaves snow in cold ones |
| Wool      | wool           | Creature  | 16 | 2 | silent, no fall damage; dyed, it only answers runes of its colour |
| Copper    | copper blocks  | Metal     | 30 | 3 | hurries with Carry loads; oxidises (slower each stage) unless waxed; an axe scrapes it |
| Iron      | iron blocks    | Armor     | 40 | 6 | fights monsters near it when idle |
| Gold      | gold blocks    | Gem       | 12 | 2 | works fastest; fragile; harvests sometimes give one more |
| Netherite | netherite ingots | Fracture | 60 | 8 | toughest; fire and lava can't hurt it; fights monsters |

Golems sound like their material's blocks (straw like grass, iron and gold like metal...).

## Fuel

A golem holds up to 100 dust. Each job uses `golems.fuel_per_job` (mining, felling and fishing use
`golems.heavy_job_fuel` times as much). Below 20 it refills from Dust Jars of its fuel within 8 blocks. Out of fuel it
does nothing and puffs smoke.

## Interacting with a golem

| Right-click with | Does |
|---|---|
| its fuel dust | feeds it |
| an accessory | puts it on (what it wore comes back) |
| armor | wears it for looks only (no protection, no enchantments) |
| a tool, weapon or fishing rod | it holds it, and takes the jobs it suits first |
| shears | takes off accessories, then armor, then its tool |
| Golem Wand | next order: work, follow you, stay (sits) |
| Golem Wand, with a rune picked | links it to that rune (again: unlinks; sneak: clears all links) |
| Golem Wand, dye in the other hand | puts it in that colour's group (again: takes it out) |
| empty hand | status: fuel, load, jobs waiting |
| empty hand, sneaking | picks it up (keeps fuel and experience; what it wears and holds comes back) |

Dye a Wool Golem with a dye; wax a Copper Golem with honeycomb.

## Work Runes

Each rune does **one simple thing**. What a job makes is left on the ground; a Collect rune's golems pick it up. Each is
made in the Element Crafter from a Glyph Stone and Alchemical Soot, with 100 of its element(s).

| Rune | Element | Job |
|---|---|---|
| Harvest | Plants + Tool | break grown crops (drops left; a held hoe's Fortune counts) |
| Plant | Seeds | plant seeds from a linked inventory on farmland; saplings on open ground |
| Carry | Motion | move items from the inventory it's laid on into linked inventories, sorted |
| Collect | Vacuum | pick up items lying in its area into a linked inventory |
| Grow | Growth | bone meal growing crops and saplings |
| Tend | Tool | shear sheep, milk cows and goats into buckets |
| Repair | Healing | mend hurt golems with Armor and Tool dust from jars near the rune (the patient sits) |
| Guard | Protection | fight monsters in its area |
| Breed | Creature | feed animals that could breed (up to `golems.breed_limit` of a kind) |
| Fish | Water | fish with a rod from a linked inventory; fish are reeled in alive onto the shore |
| Smelt | Fire | laid on a furnace: fill its input and fuel, empty its output onto the ground. Laid on any block of an Elemental Foundry: only keep it fed (it lives on dust, and spits out what it makes) |
| Mine | Fracture | with an Area work card: dig its area top down (tools from a linked inventory) |
| Woodcut | Trees | fell grown trees (any shape, the elemental trees too); their leaves fall away fast |
| Hunt | Damage | kill fish, and grown animals past `golems.hunt_keep` of a kind (never babies, pets, named) |
| Light | Light | place torches (anything that gives light) in dark spots |
| Compost | Fungus | fill composters; empty full ones |
| Build | Order | with an Area work card: fill its area with blocks from a linked inventory, bottom up |
| Use | Tool + Motion | click the block it's laid on (with an Area work card: every block in its area) as a player would, with an item from a linked inventory (fetched again once used up; what's left in hand is kept), or an empty hand if none is linked; its action (lever) picks right-click, sneak right-click, left-click or sneak left-click. A click that does nothing leaves the block alone for 10 seconds |

**Area**: 9 x 9 x 5 round the rune by default; an Area work card (offhand + wand) sets another, up to
`golems.max_area_radius` from the rune. **Filter**: any MowLib filter (offhand + wand) limits what the rune works with.
**Dye** (offhand + wand) colours it for dyed Wool Golems. Sneak + right-click with the wand takes a rune up.

### Rune settings (wand + item in the other hand, right-click the rune)

| Item | Setting |
|---|---|
| redstone torch | on / off |
| redstone dust | redstone control: ignored, only while powered, only while not powered |
| glowstone dust | priority 1-5 (golems take jobs from higher-priority runes first) |
| Golem Core | how many golems may work it: any, 1, 2, 3, 4, 6, 8 |
| lever | (Use rune) its click: right-click, sneak right-click, left-click, sneak left-click |

A rune giving no orders is drawn faint.

## Links and groups

- **Linking**: a golem linked to runes (up to 4) takes orders only from them, from any distance. With a rune picked, the
  wand outlines its linked golems in blue with sparkles to the rune; looking at a golem shows its runes.
- **Groups**: a golem's group is a dye colour (a band on its arm). Hold the **Golem Ledger** with that dye: right-click
  for the group's next order, right-click a rune to link or unlink the whole group, sneak to list it.

## Accessories

Right-click to put on, shears to take off. From level 3 a golem wears two. Each shows on the golem.

| Accessory | Effect |
|---|---|
| Resting Charm | idle and low on fuel, it sits and draws dust from the chunk's aura |
| Satchel | two more stacks |
| Swift Bands | a quarter faster |
| Plating | half as much health again |
| Ball and Chain | stays within `golems.anchor_radius` of where it was put on |
| Lantern | places a light where it works in the dark (one fuel) |
| Magnet | pulls in items within 4 blocks while collecting |
| Mending Charm | heals a heart every 5 seconds for one fuel |

## Tools and levels

- Jobs that need a tool (fishing; mining blocks that need one) make a golem fetch one from the rune's linked inventory;
  what it held goes into that inventory.
- Every job done is a point of experience. Levels at 20, 60, 150, 300, 500 (times `golems.experience_scale`): each
  +5% speed, one tick less waiting at jobs, +2 health. Kept when picked up.

## Golem Ledger and the panel

- **Golem Ledger** (a book and soot, Knowledge + Creature): lists your loaded golems; sneak to call every one within 64
  blocks to follow you; with a dye, works on that group.
- **Reading glasses** (MowLib `ReadingSight`, e.g. Bibliomania's): looking at a golem shows a panel on the left (MowLib's
  reading paper spot) with its level, fuel, order, job, links, anchor, tool, accessories, armor and load. They also show
  Work Runes.

## Research

Four Research tab discoveries gate the recipes (all unlocked while `research.all_unlocked` is on, the default):
building an Element Crafter (Golem Core), the first core (golems, wand, ledger), the first wand (runes), the first golem
(accessories).

## Config (Dust's config file)

| Option | Default | Meaning |
|---|---|---|
| `golems.max_area_radius` | 32 | how far an Area work card may reach from its rune |
| `golems.fuel_per_job` | 1 | dust per job (0: no fuel needed) |
| `golems.anchor_radius` | 16 | Ball and Chain radius |
| `golems.heavy_job_fuel` | 2 | fuel multiplier for mining, felling, fishing |
| `golems.recruit_radius` | 8 | how close a golem must be to a rune |
| `golems.breed_limit` | 16 | Breed stops at this many of a kind |
| `golems.hunt_keep` | 6 | Hunt leaves this many of a kind |
| `golems.fish_spots` | 4 | golems fishing for one rune at once |
| `golems.fish_seconds` | 15 | time per catch |
| `golems.experience_scale` | 1.0 | how much experience levels need |
| `trees.felled_leaf_decay_speed` | 4.0 | how much faster a felled tree's leaves decay (golems and the felling spell) |

## How jobs flow (for development)

- **Runes** live on chunks (`WorkRunes`, a synced chunk attachment), not as blocks. `WorkRune` is a record: type,
  filter, area card, links, colour and settings.
- **Posting** (`GolemJobs`, once a second per level): each active rune that some working golem would serve looks over
  its area (block scans a slice at a time, `SCAN_PER_SECOND`; creatures and items all at once) and keeps a board of
  `GolemJob`s keyed by block or entity.
- **Claiming**: an idle golem (`GolemWorkGoal.canUse`, every 20 ticks, staggered) takes the best job from runes it serves:
  highest priority, then a job its tool suits, then the nearest; runes at their golem limit are skipped. Claims expire
  after a minute or when the golem is gone.
- **Doing** (`GolemWorkGoal`): SUPPLY (fetch supplies or a tool) -> PICKUP (Carry loads) -> TARGET (do the job) ->
  DEPOSIT (put away collected items). A step that takes over 20 seconds gives up and hands the job back.
- **Client side**: golems sync their order, accessories, armor, tool, links, group and job kind (to draw and animate);
  the reading-glasses panel asks the server for fuel and load (`GolemContentsPayload`).
- **Model**: `Client/GolemModel` (placeholder, in code) with `pose()` shared by the accessory, armor and band models so
  everything moves together.
- **Use rune**: clicks are made by a MowLib `MowLibFakePlayer` standing at the golem (as its owner while they're
  online, else `[Dust Golem]`), through vanilla's `ServerPlayerGameMode` (`useItemOn`, then `useItem`; a left-click is
  one `START_DESTROY_BLOCK`), so NeoForge's interaction events and protection mods apply.
- Guides: `assets/dust/guides/` (`work_golems`, `work_runes`, `golem_upkeep`, `golem_*`, `rune_*`).
