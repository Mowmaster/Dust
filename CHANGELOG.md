# Dust changelog

## 0.0.6 (MowLib 0.0.6)

Dust now builds against MowLib 0.0.6 (`mowlib-26.3` / `mowlib-26.1.2`, range `[0.0.6,1.0.0)`), and its shared systems
moved into MowLib. MowLib's Check lines for 0.0.6 and after, for Dust:
- Maven name per Minecraft version: already done (`build.gradle`).
- `FaceItemRenderer.light` takes a `Level`: Dust doesn't use it.
- Fluid storages with several tanks / item slots over a stack: Dust's only transport reader (`CasterStorage`) already
  walks every slot and reads amounts, so nothing changes.
- Loot bags read a datapack loot table first: Dust's bags keep their documented path
  (`data/dust/loot_table/loot_bags/<set>.json`, `LootBagItem.lootTable`) and their broadcast; `LootBags.open` is now
  only Dust's built-in rolls.
- Place / pick-up keys in-game only, `GuideFrame` constructor: Dust has no key on them and builds no frames.
- On 26.1.2, MowLib runs older code for link outlines, Dual Handed recipes, key swings, `giveToPlayer`, page messages
  and the reading HUD: of these Dust uses `giveToPlayer` (loot bags, the Spell Caster, machines).

### Moved to MowLib

Nothing registered moved (no blocks, items, block entity types, entities, data components, attachments or saved data),
so no registry aliases are needed and old worlds load as before. Only code moved. One registration is gone: Dust's
`dust:sanctum` structure processor (its templates now use MowLib's `mowlib:stand_in` with Dust's `dust:sanctum` swap);
nothing saved or in data named it.

| Was (Dust) | Now (MowLib) |
|---|---|
| `com.mowmaster.dust.Features.Guide.*` | `com.mowmaster.mowlib.guide.*` |
| `com.mowmaster.dust.Features.Guide.Client.*` | `com.mowmaster.mowlib.guide.client.*` |
| `Features.Machines.StationSlot` | `com.mowmaster.mowlib.slots.ModelSlot` |
| `Features.Machines.IStationSlots` | `com.mowmaster.mowlib.slots.IModelSlots` |
| `Features.Machines.StationSlotHandler` | `com.mowmaster.mowlib.slots.ModelSlotHandler` |
| `Features.Machines.StationInteractions` | `com.mowmaster.mowlib.slots.ModelSlotInteractions` |
| `StationBlockEntity.noteUser` called by `StationInteractions` | `StationBlockEntity.onInserted` (overrides `IModelSlots.onInserted`) calls it |
| `Features.Spells.Client.PylonLineOutlines` (its own drawing) | kept, now only picks blocks and colours for `com.mowmaster.mowlib.client.TimedOutlines` |
| `Features.Sanctums.TemplateScan` | `com.mowmaster.mowlib.structure.TemplateScan` (`variants` takes an `Identifier`) |
| `Features.Trees.Flammable` | `com.mowmaster.mowlib.block.Flammable` |
| `Features.Trees.VerticalSlabBlock` | `com.mowmaster.mowlib.block.VerticalSlabBlock`; Dust's is `WoodBlocks.VerticalSlab` (adds `Flammable`) |
| `assets/dust/models/block/template_vertical_slab.json` | `assets/mowlib/models/block/template_vertical_slab.json` |
| `Features.Trees.Client.ElementalChestRenderer` | `com.mowmaster.mowlib.client.BlockTexturedChestRenderer`; `ElementalChestBlock` implements `ITexturedChest` |
| `Features.Spells.entities.CarriesBlock` | `com.mowmaster.mowlib.display.CarriesBlock` |
| `Features.Spells.Client.CarriedBlockRenderer` | `com.mowmaster.mowlib.client.CarriedBlockRenderer` |
| `DustConfig.rarity / flag / number` bodies | call `com.mowmaster.mowlib.util.SafeConfig.get` |
| `GUIDES.md` | MowLib's `GUIDES.md` |
| `Features.Sanctums.Build` | `com.mowmaster.mowlib.structure.Build` (`room` / `pillar` take blocks instead of a `SanctumPalette`) |
| `Features.Sanctums.SanctumProcessor` | `Features.Sanctums.SanctumStandIns` (a `StandInSwap`, registered as `dust:sanctum` from `Sanctums.init`); templates use `SanctumStandIns.processor(set)` (MowLib's `StandInProcessor`) |
| `DustFeatureRegistry.STRUCTURE_PROCESSORS` / `SANCTUM_PROCESSOR` | removed (MowLib registers `mowlib:stand_in`) |
| `SanctumPiece extends TemplateStructurePiece` | `SanctumPiece extends com.mowmaster.mowlib.structure.StandInTemplatePiece` (same saved tags: `rotation`, `set`) |
| `LabyrinthBuilder`'s `Placed`, `Corridor`, `place`, `connect`, `doorway`, `rotation`, `face`, `with`, `clear` | `com.mowmaster.mowlib.structure.LiveTemplates` (and `Build`) |
| `Features.Labyrinth.ReturnPoint`, `KeptInventory` | `com.mowmaster.mowlib.dungeon.ReturnPoint`, `KeptInventory` (attachments still Dust's `labyrinth_return` / `labyrinth_kept`) |
| `LabyrinthInstance` (its own fields and `State`) | `extends com.mowmaster.mowlib.dungeon.DungeonRun` (`State` is `DungeonRun.State`; `keystone` is `entrance`, saved as `keystone`) |
| `LabyrinthData` (its own slots, resets) | `extends com.mowmaster.mowlib.dungeon.DungeonData<LabyrinthInstance>` (same id and fields); `NewRun` is `DungeonData.NewRun` |
| `Labyrinth`'s event handlers | `com.mowmaster.mowlib.dungeon.Dungeons` / `Dungeon`; Dust's rules are `Labyrinth.LabyrinthDungeon` (registered in `Labyrinth.init`) |
| `LootBags.Tier`, `LootBags.Reward`, `weight`, the giving and telling | `com.mowmaster.mowlib.loot.LootTier`, `TieredLoot.Reward`, `TieredLoot.Weights.DEFAULT`, `TieredLoot.give` / `announce` |
| `LootBagItem extends Item` | `extends com.mowmaster.mowlib.loot.LootBagItem` (level still in `dust:loot_bag_level`) |
| `ArcaneSpawnerBlock.Phase` | `com.mowmaster.mowlib.spawner.WavePhase` (`ArcaneSpawnerBlock.PHASE` is `WavePhase.PROPERTY`, same name and values) |
| `ArcaneSpawnerBlockEntity` (all of it) | `extends com.mowmaster.mowlib.spawner.WaveSpawnerBlockEntity`; keeps the tier, mobs, reward, crystal display |
| `ArcaneVaultBlock.State` | `com.mowmaster.mowlib.vault.VaultPhase` (`ArcaneVaultBlock.STATE` is `VaultPhase.PROPERTY`, same name and values) |
| `ArcaneVaultBlockEntity` (all of it) | `extends com.mowmaster.mowlib.vault.KeyVaultBlockEntity`; keeps the key check, loot and particles |
| lang `key.category.dust.guide`, `key.dust.guide`, `guide.dust.hold/count/previous/next/replay/pause/play/hint/click.*` | MowLib's lang (`*.mowlib.*`); Dust's scene texts (`guide.dust.<scene>.*`) stay in Dust |

Lang moved to MowLib: `dust.loot_bag.open`, `dust.loot_bag.found`, `dust.loot_bag.tier.*`, `dust.vault.opened` (now
`mowlib.loot_bag.open`, `mowlib.loot.found`, `mowlib.loot.tier.*`, `mowlib.vault.opened`). Kept in Dust:
`dust.loot_bag.level`, `dust.loot_bag.broadcast`, `dust.vault.wrong_key`, `dust.vault.broadcast`,
`dust.labyrinth.unbreakable`.

Players: the guide key's binding resets to G (it's MowLib's key now, under "MowLib: Guide").


