# Runtime art manifest

Paths relative to assets/. All 680 region rectangles in graphics/objects.atlas were checked against their PNG page bounds. Frame counts below refer to atlas regions, independent of runtime playback. Existing content is preserved.

| Asset | Pixels | Frames | Usage and verification |
|---|---|---|---|
| ui/snow-village.png | 1672×941 RGB, 1,911,132 bytes | 1 | New ImageGen menu background. Decoded and visually inspected. Cottage left, clear center, bridge right, no embedded text. M5 integration pending. |
| graphics/objects.png through objects6.png, objects7.png | 512×512 each, last 512×256 | 7 pages | Nearest RGBA atlas. Util packs assets_raw/objects into graphics. No repack needed. |
| player/* | 32×32 | 88 | Per direction idle, walk, attack and push 4 each, roll 3, damaged 2. Down-only pickup and dead 2 each. Preserve index order. |
| slime/idle_down, GiantBlueSamurai_Idle_00/idle_down | 64×64, 96×48 | 4, 6 | Enemy idle examples. Samurai attack frames are 96×96. |
| projectile_arrow/Arrow, projectile_fireball/Fireball | 13×5, 16×16 | 1, 4 available | Existing ranged regions, preserve case. |
| weapon_rusty_sword/weapon_rusty_sword, weapon_rusty_sword/sprite_in_hand | 3×16, 12×3 | 1 each | Quest reward and held weapon. |
| jungle_map_key/jungle_map_key, soothing_herb/soothing_herb, potion_health/potion_health | 16×16 | 1 each | Existing inventory and world drops. |
| ui/skin.atlas + ui/skin.png, ui/skin.json | 1024×1024 page | static | Scene2D frame, buttons, sliders, hearts, selection. |
| ui/DialogBoxFaceset.png, ui/DialogueBoxSimple.png | 300×58, 316×60 | 1 each | Dialogue and quest panels. GameView/DialogueBox currently own raw textures. |
| maps/*.tmx | 16×16 tiles | 12 maps | All loaded in desktop baseline. Preserve objects.tsx IDs and mystic.tiled-project. |

New image SHA-256 `f021f86f41053ebd595d2d1f18cab9fe2ac96babc8393a549cf5be2b5992ee2d`. Load once through the existing AssetService and LoadingScreen, use a non-touchable Scene2D background within MenuScreen or MenuView. Keep the manager as sole owner. Verify the packaged JAR, stable texture count and aspect ratio on resize. No new sprites or replacement UI controls required. Missing slash_fx/slash01 remains an optional effect, outside the verified asset list.
