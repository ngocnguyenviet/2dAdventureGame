# Runtime art manifest

## NPC and area map follow-up

The single 32×32 images in assets/maps/objects/monk.png, old_man.png, villager.png and woman.png are the original grounded poses for objects.tsx tiles 13, 10, 11 and 12. The separate 16×16 drawing is preserved in assets_raw/objects/monk/portrait.png with region monk/portrait in assets/graphics/objects.atlas. The atlas page pixels are unchanged. The area preview renders the current TMX terrain at up to 768 pixels per side on demand. Pin shapes use the renderer's existing white pixel.

## E1 dungeon

Reuse assets/maps/Dungeon_Tileset.tsx local tiles 84 and 104 (16×16 closed and open), guardian_cache in dungeon_map3.tmx. Use assets/graphics/objects.atlas laurel_leaf/laurel_leaf (16×16, one frame) for the existing boss drop and Continue recovery. [In-game chest](namphong/e1/treasure.png).

## NamPhong

### N3I assets prepared for integration

Three single-frame transparent RGBA files copied unchanged from the project's `assets_raw/vendor/Ninja Adventure - Asset Pack/Items/` (pack LICENSE.txt identifies CC0 1.0). Inspected both copies and compared bytes. Paths below are relative to assets/. Use TextureAsset and AssetManager with nearest filters for pickup and inventory. N3I verified the managed textures, [inventory](namphong/n3i/items.png) and [weapon pickup](namphong/n3i/blade.png).

| Path | Pixels | Pack source | Usage |
|---|---|---|---|
| graphics/quests/heirloom-rod.png | 10×14 | Weapons/Fishing Rod/Sprite.png | Fisherman's rod |
| graphics/quests/spring-water.png | 9×11 | Potion/WaterPot.png | Sacred Spring Water |
| graphics/quests/frozen-heart.png | 9×8 | Potion/Heart.png | Snow Sprite reward, distinct from the heart container |

Keep objects.atlas regions `frost_iron_ore_block/frost_iron_ore_block` 16×15, `weapon_bow/weapon_bow` 15×7, `weapon_magicWand/weapon_magicWand` 5×18 and `weapon_sword/weapon_sword` 6×15 for ore and equipment. Existing 38×38 portraits in ui/npc_faceset/ are FighterWhite_faceset.png, fisher_man.png and black_smith.png. Inspected these alongside the corresponding originals in maps/objects/ (fighter_white.png 32×32, fisher_man.png and black_smith.png 16×16) and spirit.png 16×16.

N3F reuses single-frame RGBA 16×16 portraits `maps/objects/forest_spirit.png` and `maps/objects/stonetable.png`. Checked both in the packaged game. The existing transparent `maps/objects/SilverCoin.png` (6×6, objects.tsx local ID 28) is the relic. `maps/objects/coin.png` and atlas region `coin/coin` (7×7) represent money. The cup uses `maps/objects/SilverCup.png` (9×11, local ID 29). Use nearest filtering. A tinted gold icon alone was insufficient in review.

N1 retained the original runtime atlas, NPC portraits, map object sheet and item definitions. The winter menu is integrated. The 160 packaged assets exclude the seven unchanged chest previews under assets_raw/previews/chests. The counts in the original main inventory below describe the earlier source branch.

N2 uses the village art below and the existing single-frame RGBA portraits `ui/npc_faceset/monk.png`, `old_man.png` and `villager.png` in the same directory (38×38 each). Visually inspected together with `maps/objects/monk.png`, `old_man.png` and `villager.png` (32×32). Use objects.tsx local tile IDs 13, 10 and 11 respectively. Preserve this branch's GIDs for the Chief, Hunter, herbs, slimes and checkpoints. Rebase any copied tile layers by TSX name and local tile ID.

## Original campaign sources

Campaign sources checked for D1, relative to assets/. Both existing RGBA images were inspected visually. N2 verified the integration in the packaged game on NamPhong. See [village](namphong/n2/start.png), [hut](namphong/n2/hut.png) and [return landing](namphong/n2/exit.png).

| Asset | Geometry | Role |
|---|---|---|
| maps/TilesetFloor.png | 352×417, 22 columns, 572 static 16×16 cells, one spare bottom pixel | Existing TSX. Warm sand variants near the upper left, preserve transitions and shorelines. |
| maps/TilesetDesert.png | 320×192, 20 columns, 240 static 16×16 cells | Transparent oasis landmarks and desert details. The associated TilesetDesert.tsx from b8900cb has 62 unique in-bounds tile IDs and resolves to the same PNG on NamPhong. Git blob 77afbe9. |
| maps/village.tmx | 54×45 tiles, 16 px each | Keep map identifier, authored collision and portal positions while dressing the village. |
| maps/tileset_bed.png | 224×192 RGBA, 14 columns, 168 static tiles | D1 revision. Visually checked against the identical original source. Reuse maps/tileset_bed.tsx and a whole bed group next to the vial in village_house.tmx. |

Paths relative to assets/. All 680 region rectangles in graphics/objects.atlas were checked against their PNG page bounds. Frame counts below refer to atlas regions, independent of runtime playback. Existing content is preserved.

| Asset | Pixels | Frames | Usage and verification |
|---|---|---|---|
| ui/snow-village.png | 1672×941 RGB, 1,911,132 bytes | 1 | New ImageGen menu background. Integrated in b762b5f. Visually verified at [1120×630](m5/continue.png) and [700×700](m5/menu-square.png). |
| graphics/objects.png through objects6.png, objects7.png | 512×512 each, last 512×256 | 7 pages | Nearest RGBA atlas. Util packs assets_raw/objects into graphics. No repack needed. |
| player/* | 32×32 | 88 | Per direction idle, walk, attack and push 4 each, roll 3, damaged 2. Down-only pickup and dead 2 each. Preserve index order. |
| slime/idle_down, GiantBlueSamurai_Idle_00/idle_down | 64×64, 96×48 | 4, 6 | Enemy idle examples. Samurai attack frames are 96×96. |
| projectile_arrow/Arrow, projectile_fireball/Fireball | 13×5, 16×16 | 1, 4 available | Existing ranged regions, preserve case. |
| weapon_rusty_sword/weapon_rusty_sword, weapon_rusty_sword/sprite_in_hand | 3×16, 12×3 | 1 each | Quest reward and held weapon. |
| jungle_map_key/jungle_map_key, soothing_herb/soothing_herb, potion_health/potion_health | 16×16 | 1 each | Existing inventory and world drops. |
| ui/skin.atlas + ui/skin.png, ui/skin.json | 1024×1024 page | static | Scene2D frame, buttons, sliders, hearts, selection. |
| ui/DialogBoxFaceset.png, ui/DialogueBoxSimple.png | 300×58, 316×60 | 1 each | Dialogue and quest panels. GameView/DialogueBox currently own raw textures. |
| maps/*.tmx | 16×16 tiles | 12 maps | All loaded in desktop baseline. Preserve objects.tsx IDs and mystic.tiled-project. |

The packaged PNG matched SHA-256 `f021f86f41053ebd595d2d1f18cab9fe2ac96babc8393a549cf5be2b5992ee2d`. LoadingScreen queues TextureAsset.MENU_BACKGROUND once. AssetManager owns the texture. MenuScreen uses nearest filtering, centered fill and a non-interactive Scene2D Image. Long dialogue borrows the quest panel drawable and a 48×49 portrait frame region at (0,9) from DialogBoxFaceset.png. No additional sprite frames were required. Missing slash_fx/slash01 remains an optional effect outside the verified asset list.

## W1 motion

All paths are single frames in assets/graphics/objects.atlas unless noted. Native units are 16 pixels per tile. The hand rig uses the original transparent art at its native aspect ratio.

| Region | Pixels | Orientation |
|---|---|---|
| weapon_sword/sprite_in_hand | 6×11 | Guard at top, blade down |
| weapon_rusty_sword/sprite_in_hand | 12×3 | Hilt at left |
| weapon_magicWand/sprite_in_hand | 5×10 | Grip at top, crystal down |
| weapon_bow/weapon_bow | 15×7 | String along top |
| projectile_arrow/Arrow | 13×5 | Points right |
| projectile_fireball/Fireball | 16×16 | Four frames, 16 fps |
| player/attack_{up,down,left,right} | 32×32 | Four frames each |

Reuse the RenderSystem white pixel for the blade wake and casting glint. No new texture ownership or atlas repack.

[Weapon preview](namphong/w1/motion.gif) is a documentation-only gameplay recording at 230×180, 240 frames, eight seconds. Verified decoded frames and checked in-game samples at all three update rates. The game loads the atlas entries directly.
