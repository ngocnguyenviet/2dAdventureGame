# Mystic Tutorial art direction

## Area overview

Keep the original 16-pixel terrain grid and north-up orientation. Fit the whole area into the existing parchment panel. Use a red diamond with a white center for the player, a solid turquoise square for story NPCs and a gold ring for exits. Show the area name and highlight the current region. Keep feet planted on village NPCs and retain the Forest Spirit's subtle hovering pose.

Use the current ice map as the visual reference. Orthogonal top-down movement, front-facing façades, compact dark outlines, pale blue ice, lilac snow, orange roofs and peach paths. Keep the green hood and the player's feet anchored to their current body. Preserve the silhouettes, hit boxes, map tiles and sprite timings. Short animations use indexed nearest-filtered regions. Match existing per-state frame bounds, padding and origin before considering any new art.

## Main menu

Use the new winter landscape behind the existing interactive parchment frame. The left cottage and right bridge surround a quiet center. Keep both visible. Center the panel in the 800×450 FitViewport with and without Continue. Place a non-interactive image behind the widgets, maintain aspect ratio with centered cover and viewport clipping. Prefer nearest filtering. No stretched art, baked labels, separate batch or per-frame texture allocation. Keep the game-over screen distinct. Validate at 1120×630 and a narrower letterboxed window.

## Gameplay

Use the Ice Land NPC portraits against the same parchment as in the forest. Distinguish the rod by its hook, the water by its cyan flask and the heart by its pixel silhouette. Keep the black outline and aspect ratio. Carry these cues into the inventory. Use the quest banner to identify each item in words on pickup.

In the forest, place each hit counter near its scarecrow with a visible gap from health, equipment and notice overlays. Keep the count and a matched cue legible without relying on hue. Use the pale silver relic icon with a small distinguishing mark so it cannot be mistaken for spendable money. Give the player a visual clue to interpret in each grove.

Use existing heart icons and a compact dark backing for level and weapon text over snow. Keep text readable at 320×180. The inventory, quest and map overlay must cover the HUD beneath it. Check five or more hearts, item quantities and mouse/keyboard tab selection. Retain 16 px world tiles, 32 px player frames, 16:9 composition and the current dialogue portrait positions.

## Campaign direction

NamPhong integration uses the real village as the gameplay reference. The desert TSX was transferred byte-for-byte from b8900cb. Keep the existing sand palette, checkpoint and native portraits. Adapt the oasis, tent, hut and stable notification panel from that revision. Use the NPC art and matching portraits for the Monk, Elder and villager listed in the manifest. The Chief and Hunter keep the NamPhong artwork. The Elder's bed should identify the unclaimed vial. Keep notices legible on sand and snow, separate from the player, dialogue and HUD.

Open on a sunlit desert settlement. Use warm sand, adobe details and palms around the water. Leave strips of green by the oasis, readable paths to the house and exits, and open space around characters. Retain the top-down camera, 16 px grid, shadows and existing silhouettes. Use the project's floor and desert tiles in Tiled. No new raster sheet is needed for this scene. Avoid covering walkable space with large props. Check the spawn, house and south trail at actual gameplay scale.

Carry the same scale into a shaded forest, the snow village foreshadowed by the menu, and the dungeon. Use distinct shape and text cues for puzzle order and upgrades. Keep movement readable under effects. Anchor weapons at the hand through anticipation, strike or release and recovery, preserving front and back ordering as the player turns.

## Generation record

Built-in ImageGen, opaque landscape, single static frame. Prompt used for [snow-village.png](../../assets/ui/snow-village.png)

> Create a single original full-bleed 16:9 widescreen background plate for a cozy 2D pixel-art fantasy adventure main menu. No text, characters, UI, logos, frames, or watermarks. A snowy hamlet at the blue hour viewed from a gently elevated three-quarter RPG perspective. At the far left a charming timber cottage with a steep terracotta roof capped with snow, honey-gold windows and a tiny chimney, at right a wooden bridge over a frozen pale turquoise stream, fir trees and a warm lantern. A winding peach-tinted snowy path leads to soft layered indigo mountains and a pale apricot winter horizon. Keep the central vertical third quiet, open, softly shaded dusky blue snow, clear of focal objects for an opaque parchment UI panel to be added later. Pine branches framing the outer corners. Crisp chunky handcrafted 16-bit pixel clusters, limited palette, stepped shadows, dark plum outlines, warm lighting from upper left, near-white lavender snow. Pixel density of a 400x225 canvas enlarged with nearest neighbor. No gradients, no smooth vector lines, no photography, no painterly texture. Landscape 16:9.

## NamPhong weapons

Preserve the player silhouette and nearest-filtered pixels. Pivot at the actual grip in each atlas region. The two-handed bow faces the shot. An upward strike passes behind the hood. Use a short tapered arc, ice blue on the forged sword and amber on the rusty blade. Keep the existing combat timing and brief pickup banner. Show a newly acquired weapon above the hood before the player switches with V.
