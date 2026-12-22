package io.github.com.group31.quest;

import com.badlogic.ashley.core.Entity;
import io.github.com.group31.asset.MapAsset;
import io.github.com.group31.combat.Weapon;
import io.github.com.group31.component.CombatState;
import io.github.com.group31.component.Experience;
import io.github.com.group31.component.Inventory;
import io.github.com.group31.component.Item;
import io.github.com.group31.component.Npc;
import io.github.com.group31.component.Transform;
import io.github.com.group31.save.RespawnState;
import io.github.com.group31.tiled.TiledAshleyConfigurator;
import io.github.com.group31.ui.model.GameViewModel;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

public class QuestManager {
    public static final QuestManager INSTANCE = new QuestManager();
    public static final int MAX_STAGE = 20;
    public static final int REQUIRED_SLIMES = 4;
    public static final int REQUIRED_FROST_ORE = 5;
    private static final int SNOW_SPRITE_TILE_ID = 19;
    private static final float FROZEN_HEART_FALLBACK_X = 12.25f;
    private static final float FROZEN_HEART_FALLBACK_Y = 3.0f;

    // Separate village investigation progress tracked ONLY within native stage 6
    public static final int INVESTIGATION_NOT_STARTED = 0;
    public static final int INVESTIGATION_VISIT_HUT = 1;
    public static final int INVESTIGATION_TALK_ELDER = 2;
    public static final int INVESTIGATION_COLLECT_SAMPLE = 3;
    public static final int INVESTIGATION_RETURN_TO_MONK = 4;
    public static final int INVESTIGATION_COMPLETE = 5;
    public static final int MAX_INVESTIGATION_STAGE = INVESTIGATION_COMPLETE;

    private int currentStage = 0;
    private GameViewModel viewModel;
    private Entity player;
    private int slimesDefeated = 0;
    private int villageInvestigationStage = INVESTIGATION_NOT_STARTED;
    private final Map<String, Boolean> earlyVillageSlimeKills = new LinkedHashMap<>();
    private int earlyUntrackedVillageSlimes = 0;
    private String currentMapName = "";
    // Keep stage 20 stable for native NamPhong saves.
    private static final int GUARDIAN_DOWN = 1;
    private static final int CACHE_OPEN = 2;
    private static final int CURED = 3;
    private int dungeonProgress;
    private TiledAshleyConfigurator configurator;
    private int frostOreCount = 0;
    private boolean hasSacredSpringWater = false;
    private boolean hasFrozenHeart = false;
    private boolean fishingRodSpawned = false;
    private boolean snowSpriteDefeated = false;
    private boolean bowTrainingOffered = false;
    private boolean wandRewardOffered = false;
    private boolean forestCoinCollected = false;
    private boolean forestCupCollected = false;
    private boolean forestKeyCollected = false;
    private boolean legacyCoinRelicEligible = false;

    private QuestManager() {}

    public int getFrostOreCount() { return frostOreCount; }
    public void setFrostOreCount(int frostOreCount) {
        this.frostOreCount = Math.max(0, Math.min(frostOreCount, REQUIRED_FROST_ORE));
        updateQuestHUD();
    }
    public boolean isHasSacredSpringWater() { return hasSacredSpringWater; }
    public void setHasSacredSpringWater(boolean hasSacredSpringWater) {
        this.hasSacredSpringWater = hasSacredSpringWater;
        updateQuestHUD();
    }
    public boolean isHasFrozenHeart() { return hasFrozenHeart; }
    public void setHasFrozenHeart(boolean hasFrozenHeart) {
        this.hasFrozenHeart = hasFrozenHeart;
        if (hasFrozenHeart) {
            this.snowSpriteDefeated = true;
        }
        updateQuestHUD();
    }
    public boolean isFishingRodSpawned() { return fishingRodSpawned; }
    public void setFishingRodSpawned(boolean fishingRodSpawned) { this.fishingRodSpawned = fishingRodSpawned; }
    public boolean isSnowSpriteDefeated() { return snowSpriteDefeated; }
    public void setSnowSpriteDefeated(boolean snowSpriteDefeated) {
        this.snowSpriteDefeated = snowSpriteDefeated;
        updateQuestHUD();
    }
    public boolean isBowTrainingOffered() { return bowTrainingOffered; }
    public void setBowTrainingOffered(boolean bowTrainingOffered) { this.bowTrainingOffered = bowTrainingOffered; }
    public boolean isWandRewardOffered() { return wandRewardOffered; }
    public void setWandRewardOffered(boolean wandRewardOffered) { this.wandRewardOffered = wandRewardOffered; }

    public void restoreIceWorldExtras(boolean snowSpriteDefeated, boolean bowTrainingOffered, boolean wandRewardOffered) {
        this.snowSpriteDefeated = snowSpriteDefeated || this.hasFrozenHeart || this.currentStage >= 19;
        this.bowTrainingOffered = bowTrainingOffered;
        this.wandRewardOffered = wandRewardOffered;
        updateQuestHUD();
    }

    public boolean isForestCoinCollected() { return forestCoinCollected; }
    public boolean isForestCupCollected() { return forestCupCollected; }
    public boolean isForestKeyCollected() { return forestKeyCollected; }
    public boolean isLegacyCoinRelicEligible() { return legacyCoinRelicEligible; }

    public void restoreForestTrialState(boolean coinCollected, boolean cupCollected,
                                        boolean keyCollected, boolean legacyCoinEligible) {
        boolean pastTrials = currentStage >= 9;
        this.forestCoinCollected = coinCollected || pastTrials;
        this.forestCupCollected = cupCollected || pastTrials;
        this.forestKeyCollected = keyCollected || pastTrials;
        this.legacyCoinRelicEligible = legacyCoinEligible && !this.forestCoinCollected
            && (currentStage == 7 || currentStage == 8);
        updateQuestHUD();
    }

    public boolean hasForestSilverCoinRelic(Inventory inv) {
        if (inv == null) return false;
        if (inv.getItemCount(Item.Type.SILVER_COIN) >= 1) return true;
        return legacyCoinRelicEligible && inv.getItemCount(Item.Type.COIN) >= 1;
    }

    public int countForestRelics(Entity playerEntity) {
        Inventory inv = playerEntity != null ? Inventory.MAPPER.get(playerEntity) : null;
        return countForestRelics(inv);
    }

    public int countForestRelics(Inventory inv) {
        if (inv == null) return 0;
        int count = 0;
        if (hasForestSilverCoinRelic(inv)) count++;
        if (inv.getItemCount(Item.Type.SILVER_CUP) >= 1) count++;
        if (inv.getItemCount(Item.Type.SILVER_KEY) >= 1) count++;
        return count;
    }

    public void onForestCoinCollected(Entity player) {
        this.player = player;
        this.forestCoinCollected = true;
        this.legacyCoinRelicEligible = false;
        updateQuestHUD();
    }

    public void onForestCupCollected(Entity player) {
        this.player = player;
        this.forestCupCollected = true;
        updateQuestHUD();
    }

    public void onForestKeyCollected(Entity player) {
        this.player = player;
        this.forestKeyCollected = true;
        updateQuestHUD();
    }

    public void setViewModel(GameViewModel viewModel) {
        this.viewModel = viewModel;
        updateQuestHUD();
    }

    public void setPlayer(Entity player) {
        this.player = player;
    }

    public void setConfigurator(TiledAshleyConfigurator configurator) {
        this.configurator = configurator;
    }

    public int getStage() {
        return currentStage;
    }

    public int getSlimesDefeated() {
        return slimesDefeated;
    }

    public int getVillageInvestigationStage() {
        return villageInvestigationStage;
    }

    public boolean isVillageInvestigationComplete() {
        return currentStage > 6
            || (currentStage == 6 && villageInvestigationStage >= INVESTIGATION_COMPLETE);
    }

    public void setVillageInvestigationStage(int investigationStage) {
        if (currentStage < 6) {
            this.villageInvestigationStage = INVESTIGATION_NOT_STARTED;
        } else if (currentStage >= 7) {
            this.villageInvestigationStage = INVESTIGATION_COMPLETE;
        } else {
            this.villageInvestigationStage = Math.max(INVESTIGATION_NOT_STARTED,
                Math.min(investigationStage, MAX_INVESTIGATION_STAGE));
        }
        updateQuestHUD();
    }

    public void setStage(int stage) {
        this.currentStage = Math.max(0, Math.min(stage, MAX_STAGE));
        if (this.currentStage < 6) {
            this.villageInvestigationStage = INVESTIGATION_NOT_STARTED;
        } else if (this.currentStage >= 7) {
            this.villageInvestigationStage = INVESTIGATION_COMPLETE;
        }
        updateQuestHUD();
    }

    /**
     * Resets all quest progression, investigation state, partial counters, and ice-world flags
     * for a fresh New Game.
     */
    public void reset() {
        this.currentStage = 0;
        this.slimesDefeated = 0;
        this.villageInvestigationStage = INVESTIGATION_NOT_STARTED;
        this.earlyVillageSlimeKills.clear();
        this.earlyUntrackedVillageSlimes = 0;
        this.currentMapName = "";
        dungeonProgress = 0;
        this.frostOreCount = 0;
        this.hasSacredSpringWater = false;
        this.hasFrozenHeart = false;
        this.fishingRodSpawned = false;
        this.snowSpriteDefeated = false;
        this.bowTrainingOffered = false;
        this.wandRewardOffered = false;
        this.forestCoinCollected = false;
        this.forestCupCollected = false;
        this.forestKeyCollected = false;
        this.legacyCoinRelicEligible = false;
        this.player = null;
        updateQuestHUD();
    }

    /**
     * Restores saved quest stage and partial slime kill counter safely, honoring native legacy
     * stage interpretation (stages >= 6 without explicit investigation data default complete).
     */
    public void restoreState(int stage, int slimesDefeated) {
        int clamped = Math.max(0, Math.min(stage, MAX_STAGE));
        int legacyInvestigation = clamped >= 6 ? INVESTIGATION_COMPLETE : INVESTIGATION_NOT_STARTED;
        restoreState(stage, slimesDefeated, 0, false, false, false, legacyInvestigation);
    }

    /**
     * Restores saved quest stage, partial counters, and ice-world flags safely, honoring native
     * legacy stage interpretation when investigation progress is not explicitly provided.
     */
    public void restoreState(int stage, int slimesDefeated, int frostOreCount,
                             boolean hasSacredSpringWater, boolean hasFrozenHeart,
                             boolean fishingRodSpawned) {
        int clamped = Math.max(0, Math.min(stage, MAX_STAGE));
        int legacyInvestigation = clamped >= 6 ? INVESTIGATION_COMPLETE : INVESTIGATION_NOT_STARTED;
        restoreState(stage, slimesDefeated, frostOreCount,
            hasSacredSpringWater, hasFrozenHeart, fishingRodSpawned, legacyInvestigation);
    }

    /**
     * Restores full saved quest stage, investigation sub-stage, partial counters, and ice-world
     * quest flags safely.
     */
    public void restoreState(int stage, int slimesDefeated, int frostOreCount,
                             boolean hasSacredSpringWater, boolean hasFrozenHeart,
                             boolean fishingRodSpawned, int villageInvestigationStage) {
        int clampedStage = Math.max(0, Math.min(stage, MAX_STAGE));
        int clampedSlimes = Math.max(0, Math.min(slimesDefeated, REQUIRED_SLIMES));
        this.earlyVillageSlimeKills.clear();
        this.earlyUntrackedVillageSlimes = 0;
        if (clampedStage < 3) {
            this.slimesDefeated = 0;
        } else if (clampedStage == 3) {
            this.slimesDefeated = clampedSlimes;
            if (this.slimesDefeated >= REQUIRED_SLIMES) {
                clampedStage = 4;
            }
        } else {
            this.slimesDefeated = REQUIRED_SLIMES;
        }

        if (clampedStage < 6) {
            this.villageInvestigationStage = INVESTIGATION_NOT_STARTED;
        } else if (clampedStage >= 7) {
            this.villageInvestigationStage = INVESTIGATION_COMPLETE;
        } else {
            this.villageInvestigationStage = Math.max(INVESTIGATION_NOT_STARTED,
                Math.min(villageInvestigationStage, MAX_INVESTIGATION_STAGE));
        }

        int clampedOres = Math.max(0, Math.min(frostOreCount, REQUIRED_FROST_ORE));
        if (clampedStage == 14) {
            this.frostOreCount = clampedOres;
            if (this.frostOreCount >= REQUIRED_FROST_ORE) {
                clampedStage = 15;
            }
        } else if (clampedStage >= 15) {
            this.frostOreCount = REQUIRED_FROST_ORE;
        } else {
            this.frostOreCount = clampedOres;
        }

        this.hasSacredSpringWater = hasSacredSpringWater || clampedStage >= 19;
        this.hasFrozenHeart = hasFrozenHeart || clampedStage >= 19;
        this.fishingRodSpawned = fishingRodSpawned || clampedStage >= 17;
        this.snowSpriteDefeated = this.hasFrozenHeart || clampedStage >= 19;
        this.bowTrainingOffered = false;
        this.wandRewardOffered = false;
        this.currentStage = clampedStage;
        dungeonProgress = 0;
        if (clampedStage >= 9) {
            this.forestCoinCollected = true;
            this.forestCupCollected = true;
            this.forestKeyCollected = true;
            this.legacyCoinRelicEligible = false;
        } else if (clampedStage < 7) {
            this.legacyCoinRelicEligible = false;
        }
        updateQuestHUD();
    }

    public void updateQuestHUD() {
        if (viewModel == null) return;
        String title = getQuestTitle();
        String objective = getQuestObjective();
        viewModel.updateQuestInfo(title, objective);
    }

    public int getDungeonProgress() { return dungeonProgress; }

    public void restoreDungeonProgress(int saved) {
        dungeonProgress = currentStage == 20 && saved >= 0 && saved <= CURED ? saved : 0;
    }

    private boolean carriesLeaf() {
        Inventory inv = player == null ? null : Inventory.MAPPER.get(player);
        return inv != null && inv.getItemCount(Item.Type.LAUREL_LEAF) > 0;
    }

    public boolean canLeaveSanctum() {
        return dungeonProgress >= CACHE_OPEN;
    }

    public void onGuardianDefeated() {
        if (currentStage != 20 || !"DUNGEONMAP3".equals(currentMapName) || dungeonProgress != 0) return;
        dungeonProgress = GUARDIAN_DOWN;
        showFloating("[GOLD]The seal broke! Take the Laurel Leaf where the guardian fell.[]");
        updateQuestHUD();
    }

    public void onLaurelPickup(Entity collector) {
        player = collector;
        if (dungeonProgress == GUARDIAN_DOWN) {
            showFloating("[GOLD]Laurel Leaf found! Press E at the chest by the north gate.[]");
            updateQuestHUD();
        }
    }

    public boolean claimGuardianCache(Entity collector) {
        player = collector;
        if (!"DUNGEONMAP3".equals(currentMapName) || currentStage != 20 || dungeonProgress >= CACHE_OPEN) return false;
        if (dungeonProgress != GUARDIAN_DOWN || !carriesLeaf()) {
            showFloating(dungeonProgress == 0 ? "[RED]Defeat the guardian to break the seal![]"
                : "[YELLOW]The Laurel Leaf unlocks this chest. Take it first![]");
            return false;
        }
        Inventory inv = Inventory.MAPPER.get(player);
        inv.addItem(Item.Type.COIN, 50);
        dungeonProgress = CACHE_OPEN;
        if (viewModel != null) viewModel.updateInventory(inv);
        showFloating("[GOLD]Treasure: 50 coins! Take the leaf north, then south through Ice Land.[]");
        updateQuestHUD();
        return true;
    }

    private void restoreSanctum() {
        // A carried leaf in an older save is proof of a prior guardian victory.
        if (dungeonProgress == 0 && carriesLeaf()) dungeonProgress = GUARDIAN_DOWN;
        if (!"DUNGEONMAP3".equals(currentMapName) || configurator == null) return;
        if (dungeonProgress == 0) {
            showFloating("[GOLD]Break the four green towers to weaken the guardian![]");
            return;
        }
        configurator.removeEntitiesByTileId(15);
        configurator.removeEntitiesByTileId(16);
        configurator.removeEntitiesByTileId(17);
        if (canLeaveSanctum()) configurator.markChestOpenByName("guardian_cache");
        if (dungeonProgress != CURED && !carriesLeaf() && !configurator.hasItemOfType(Item.Type.LAUREL_LEAF)) {
            configurator.spawnLaurelLeaf(14f, 11.5f);
            showFloating("[GOLD]Your Laurel Leaf waits beside the northern chest.[]");
        }
    }

    private boolean talkAfterGuardian(Npc npc) {
        if (currentStage != 20 || dungeonProgress < CACHE_OPEN) return false;
        boolean monk = "Monk".equalsIgnoreCase(npc.getName());
        boolean chief = "truong_lang".equalsIgnoreCase(npc.getName());
        boolean elder = "Old Man".equalsIgnoreCase(npc.getName());
        boolean villager = "villager".equalsIgnoreCase(npc.getName());
        if (!monk && !chief && !elder && !villager) return false;
        if (dungeonProgress == CURED) {
            npc.setDialogue(new String[]{elder ? "[IDLE]I walked to the well today. I had forgotten how warm the sun could feel."
                : "[IDLE]The fever is gone. Our village is alive again, thanks to you."});
        } else if (monk && carriesLeaf()) {
            Inventory inv = Inventory.MAPPER.get(player);
            inv.removeItem(Item.Type.LAUREL_LEAF, 1);
            dungeonProgress = CURED;
            if (viewModel != null) viewModel.updateInventory(inv);
            npc.setDialogue(new String[]{
                "[IDLE]The dust on this leaf matches the Elder's sample. Spores seeped through the dungeon seal.",
                "[IDLE]Watch. A drop of laurel sap in our herb tea clears the dark stain.",
                "[IDLE]By dawn the Elder could stand. By noon the last child was free of fever.",
                "[IDLE]You brought us more than treasure, traveler. You brought us another morning."
            });
            updateQuestHUD();
            showFloating("[GOLD]Journey complete! The village is healed.[]");
        } else {
            npc.setDialogue(new String[]{"[IDLE]Bring the Laurel Leaf to the Monk in the northeast of the village. Hurry!"});
        }
        return true;
    }

    public String getQuestTitle() {
        if (currentStage == 0) return "Speak to the Chief";
        if (currentStage == 1) return "Gather Soothing Herbs";
        if (currentStage == 2) return "Meet the Hunter";
        if (currentStage == 3) return "Defeat the Slimes";
        if (currentStage == 4) return "Report to the Hunter";
        if (currentStage == 5) return "Claim the Rusty Sword";
        if (currentStage == 6) {
            return switch (villageInvestigationStage) {
                case INVESTIGATION_NOT_STARTED -> "Consult the Monk";
                case INVESTIGATION_VISIT_HUT -> "Visit the Elder's Hut";
                case INVESTIGATION_TALK_ELDER -> "Speak with the Elder";
                case INVESTIGATION_COLLECT_SAMPLE -> "Take the Bedside Sample";
                case INVESTIGATION_RETURN_TO_MONK -> "Deliver the Sample";
                default -> "Enter the Ancient Forest";
            };
        }
        if (currentStage == 7) return "Meet the Forest Spirit";
        if (currentStage == 8) return "The Three Forest Trials";
        if (currentStage == 9) return "Claim the Golden Key";
        if (currentStage == 10) return "Return to the Chief";
        if (currentStage == 11) return "Pick up Magic Shard";
        if (currentStage == 12) return "Enter the Ice Land";
        if (currentStage == 13) return "The Legendary Blacksmith";
        if (currentStage == 14) return "Mine Frost-Iron Ore";
        if (currentStage == 15) return "Help the Fisherman";
        if (currentStage == 16) return "Find the Fishing Rod";
        if (currentStage == 17) return "Return the Fishing Rod";
        if (currentStage == 18) {
            if (!hasSacredSpringWater) return "Take Sacred Spring Water";
            return snowSpriteDefeated ? "Claim the Frozen Heart" : "Defeat the Snow Sprite";
        }
        if (currentStage == 19) return "Forge the Glacial Blade";
        if (currentStage == 20) {
            if (dungeonProgress == CURED) return "The Village Is Healed";
            if (dungeonProgress == CACHE_OPEN) return "Return to the Monk";
            if (dungeonProgress == GUARDIAN_DOWN) return carriesLeaf() ? "The Guardian Chest" : "The Laurel Leaf";
            if (currentMapName.startsWith("DUNGEON")) return "The Sealed Sanctum";
            if (!playerOwnsGlacialBlade(player)) return "Claim the Glacial Blade";
            if (!playerHasGoldKey(player)) return "Need the Golden Key";
            return "Enter the Dark Dungeon";
        }
        return "All Quests Completed";
    }

    public String getQuestObjective() {
        return switch (currentStage) {
            case 0 -> "Walk south from the oasis well and press E to speak with the Chief.";
            case 1 -> {
                int count = 0;
                if (player != null) {
                    Inventory inv = Inventory.MAPPER.get(player);
                    if (inv != null) {
                        count = inv.getItemCount(Item.Type.SOOTHING_HERB);
                    }
                }
                yield "Collect 5 Soothing Herbs around the oasis and southern grounds (Gathered: " + count + "/5).";
            }
            case 2 -> "Meet the Hunter at his camp in the southeast corner of the village.";
            case 3 -> "Defeat 4 Slimes in the southwest clearing of the village (Defeated: " + slimesDefeated + "/4).";
            case 4 -> "Return to the Hunter at his camp in the southeast.";
            case 5 -> "Press E to pick up the Rusty Sword and collect the Jungle Pass beside the Hunter.";
            case 6 -> switch (villageInvestigationStage) {
                case INVESTIGATION_NOT_STARTED ->
                    "Speak with the Monk in the northeast corner of the village.";
                case INVESTIGATION_VISIT_HUT ->
                    "Enter the wooden hut west of the Chief.";
                case INVESTIGATION_TALK_ELDER ->
                    "Press E to talk to the sick Elder inside the wooden hut.";
                case INVESTIGATION_COLLECT_SAMPLE ->
                    "Collect the Elder's bedside sample vial by the red bed inside the hut.";
                case INVESTIGATION_RETURN_TO_MONK ->
                    "Bring the bedside sample back to the Monk in the northeast.";
                default ->
                    "Use the Jungle Pass at the south exit to enter the Ancient Forest and seek the Forest Spirit.";
            };
            case 7 -> "Speak with the Forest Spirit in the first forest grove (press E) to learn how to forge the Golden Key.";
            case 8 -> {
                Inventory inv = player != null ? Inventory.MAPPER.get(player) : null;
                boolean hasCoin = hasForestSilverCoinRelic(inv);
                boolean hasCup = inv != null && inv.getItemCount(Item.Type.SILVER_CUP) >= 1;
                boolean hasKey = inv != null && inv.getItemCount(Item.Type.SILVER_KEY) >= 1;
                int count = (hasCoin ? 1 : 0) + (hasCup ? 1 : 0) + (hasKey ? 1 : 0);
                if (count >= 3) {
                    yield "All 3 relics gathered (3/3): Silver Coin, Silver Cup, Silver Key. Return to the Forest Spirit in Grove 1.";
                }
                String missing = formatMissingRelics(hasCoin, hasCup, hasKey);
                yield "Gather 3 relics for the Golden Key (" + count + "/3). Remaining: " + missing + ". Read each Stone Table for clues.";
            }
            case 9 -> "Pick up the Golden Key beside the Forest Spirit in the first forest grove.";
            case 10 -> "Return north to the Village Chief with the Golden Key to report and unlock the Ice Land route.";
            case 11 -> "Pick up the Magic Shard next to the Village Chief.";
            case 12 -> "Use the Magic Shard at the northern village portal to enter the Ice Land.";
            case 13 -> "Cross Ice Land north to Ice 3 and press E to speak with the Blacksmith. (Optional: train with Fighter White on Ice 1.)";
            case 14 -> "Collect 5 Frost-Iron Ore blocks scattered across Ice 3 (Collected: " + frostOreCount + "/5).";
            case 15 -> "Travel south to Ice 2 and press E to speak with the Fisherman by the frozen lake.";
            case 16 -> "Find and pick up the Heirloom Fishing Rod blown northeast of the frozen lake on Ice 2.";
            case 17 -> "Return the Heirloom Fishing Rod to the Fisherman by the frozen lake on Ice 2 (press E).";
            case 18 -> {
                if (!hasSacredSpringWater) {
                    yield "Pick up the Sacred Spring Water beside the Fisherman on Ice 2.";
                }
                if (snowSpriteDefeated) {
                    yield "Travel to Ice 1 and pick up the Frozen Heart where the Snow Sprite fell in the southwest.";
                }
                yield "Return to Ice 1, defeat the Snow Sprite in the southwest snowfield, and pick up its Frozen Heart.";
            }
            case 19 -> "Return north to the Blacksmith on Ice 3 with Frost-Iron, Sacred Spring Water, and the Frozen Heart.";
            case 20 -> {
                if (dungeonProgress == CURED) yield "The Laurel Leaf cured the village. Visit the Elder in his hut or keep exploring.";
                if (dungeonProgress == CACHE_OPEN) yield "Leave by the north gate. Go south through Ice Land to the village. Give the Laurel Leaf to the Monk in the northeast.";
                if (dungeonProgress == GUARDIAN_DOWN) yield carriesLeaf()
                    ? "Open the chest by the north gate in the guardian room with E. The leaf will unlock it."
                    : "Take the Laurel Leaf where the guardian fell. After a return it waits by the northern chest.";
                if ("DUNGEONMAP3".equals(currentMapName)) yield "Destroy the green towers in the four corners. Then defeat the guardian and take the Laurel Leaf for the cure.";
                if ("DUNGEONMAP4".equals(currentMapName)) yield "Cross the maze to the northern exit. Follow the corridors and look for doors that open as you approach.";
                if (currentMapName.startsWith("DUNGEON")) yield "Find the northern passage. The guardian of the Laurel Leaf waits beyond the maze and the vault.";

                if (!playerOwnsGlacialBlade(player)) {
                    yield "Press E beside the Blacksmith on Ice 3 to pick up the forged Glacial Blade before entering the Dark Dungeon.";
                }
                if (!playerHasGoldKey(player)) {
                    yield "Glacial Blade claimed! Retrieve the Golden Key from the Forest Spirit to enter the Dark Dungeon on Ice 3.";
                }
                yield "Glacial Blade claimed! Bring your Golden Key to the Dark Dungeon gate in northwest Ice 3 (press V to switch weapons).";
            }
            default -> "No active quest.";
        };
    }

    private static boolean playerOwnsGlacialBlade(Entity playerEntity) {
        if (playerEntity == null) return false;
        CombatState cs = CombatState.MAPPER.get(playerEntity);
        return cs != null && cs.getUnlockedWeapons().contains(Weapon.SWORD);
    }

    private static boolean playerHasGoldKey(Entity playerEntity) {
        if (playerEntity == null) return false;
        Inventory inv = Inventory.MAPPER.get(playerEntity);
        return inv != null && inv.getItemCount(Item.Type.GOLD_KEY) > 0;
    }

    /**
     * Checks whether a portal transition is blocked and returns a bounded ASCII guidance banner,
     * or null when travel is allowed.
     */
    public String checkPortalGate(MapAsset currentMap, MapAsset targetMap, Entity player) {
        if (currentMap == MapAsset.DUNGEONMAP3 && targetMap == MapAsset.ICEMAP3 && !canLeaveSanctum()) {
            return dungeonProgress == 0 ? "[RED]The guardian still guards this passage![]" : "[GOLD]Take the leaf and open the northern chest first![]";
        }
        String villageGate = checkVillageExitGate(currentMap, targetMap, player);
        if (villageGate != null) {
            return villageGate;
        }
        if (currentMap == MapAsset.ICEMAP3 && targetMap == MapAsset.DUNGEONMAP2) {
            boolean hasGoldKey = playerHasGoldKey(player);
            boolean ownsSword = playerOwnsGlacialBlade(player);
            if (hasGoldKey && currentStage >= 20 && ownsSword) {
                return null;
            }
            if (!hasGoldKey && currentStage < 20) {
                return "[RED]Sealed! Needs the Golden Key and the forged Glacial Blade![]";
            }
            if (!hasGoldKey && !ownsSword) {
                return "[RED]Sealed! Needs the Golden Key and the Glacial Blade beside the Blacksmith![]";
            }
            if (!hasGoldKey) {
                return "[RED]Sealed! Requires the Golden Key from the Forest Spirit![]";
            }
            if (currentStage < 20) {
                return "[YELLOW]Sealed! Forge the Glacial Blade with the Blacksmith first![]";
            }
            return "[YELLOW]Pick up the Glacial Blade beside the Blacksmith first (press E)![]";
        }
        return null;
    }

    /**
     * Checks whether a portal transition out of VILLAGE is blocked. Returns a readable ASCII
     * guidance banner if blocked, or null if allowed. Preserves N1's north shard gate while
     * gating south departure on exact rusty sword progression (stage >= 6), completed stage-6
     * desert investigation, and the Jungle Pass.
     */
    public String checkVillageExitGate(MapAsset currentMap, MapAsset targetMap, Entity player) {
        if (currentMap != MapAsset.VILLAGE || targetMap == null) {
            return null;
        }
        Inventory inventory = player != null ? Inventory.MAPPER.get(player) : null;
        if (targetMap == MapAsset.JUNGLEMAP1) {
            boolean hasJunglePass = inventory != null && inventory.getItemCount(Item.Type.JUNGLE_MAP_KEY) > 0;
            if (!hasJunglePass) {
                if (currentStage >= 5) {
                    return "[RED]Pick up the Jungle Pass beside the Hunter first![]";
                }
                return "[RED]South trail locked. Speak with the Chief and Hunter first![]";
            }
            if (currentStage < 6) {
                if (currentStage == 5) {
                    return "[YELLOW]Press E for the Rusty Sword and consult the Monk first![]";
                }
                return "[YELLOW]Help the Chief and Hunter before heading south![]";
            }
            if (currentStage == 6 && villageInvestigationStage < INVESTIGATION_COMPLETE) {
                if (villageInvestigationStage == INVESTIGATION_NOT_STARTED) {
                    return "[YELLOW]Consult the Monk in the northeast before heading south![]";
                }
                if (villageInvestigationStage == INVESTIGATION_RETURN_TO_MONK) {
                    return "[YELLOW]Deliver the bedside sample to the Monk first![]";
                }
                return "[YELLOW]Inspect the Elder's hut for the Monk before leaving![]";
            }
            return null;
        }
        if (targetMap == MapAsset.ICEMAP1) {
            boolean hasShard = inventory != null && inventory.getItemCount(Item.Type.MAGIC_SHARD) > 0;
            if (currentStage >= 12 && hasShard) {
                return null;
            }
            if (hasShard && currentStage < 12) {
                return "[RED]Report to the Village Chief before entering the Ice Land![]";
            }
            return "[RED]Requires: Magic Shard![]";
        }
        return null;
    }

    public void checkWeaponPickup(Entity player) {
        this.player = player;
        if (currentStage == 5 && player != null) {
            CombatState cs = CombatState.MAPPER.get(player);
            if (cs != null && cs.getUnlockedWeapons().contains(Weapon.RUSTY_SWORD)) {
                setStage(6);
                showFloating("[YELLOW]Consult the Monk in the northeast![]");
                return;
            }
        }
        updateQuestHUD();
    }

    public void checkMapEnter(String mapName, Entity player) {
        this.player = player;
        if (currentStage == 6 && villageInvestigationStage == INVESTIGATION_VISIT_HUT
            && "VILLAGE_HOUSE".equalsIgnoreCase(mapName)) {
            setVillageInvestigationStage(INVESTIGATION_TALK_ELDER);
            showFloating("[YELLOW]Speak with the Elder inside (press E)![]");
        }
        if (currentStage == 6 && "JUNGLEMAP1".equalsIgnoreCase(mapName)) {
            setStage(7);
            showFloating("[GOLD]Entered Ancient Forest. Speak with the Forest Spirit![]");
        }
        if (currentStage == 12 && "ICEMAP1".equalsIgnoreCase(mapName)) {
            setStage(13);
            showFloating("[GOLD]Entered Ice Land! Seek the Blacksmith on Ice 3![]");
        }
    }

    /**
     * Runs post-restore quest continuity checks when loading into or entering a map:
     * timed-respawn early slime sync, stage-5 exact rusty sword check, stage-6 bedside sample
     * recovery, stage-11 pre-owned magic shard recovery, map entry transitions, unclaimed dynamic
     * reward recovery without duplication, and HUD refresh.
     */
    public void onEnterMap(String mapName, Entity player) {
        this.player = player;
        this.currentMapName = mapName != null ? mapName : "";
        this.earlyUntrackedVillageSlimes = 0;
        pruneEarlyVillageSlimeKills(true);

        if ("VILLAGE".equalsIgnoreCase(mapName) && currentStage < 3 && configurator != null) {
            for (String slimeId : configurator.getRespawningVillageSlimeIds()) {
                this.earlyVillageSlimeKills.put(slimeId, Boolean.TRUE);
            }
        }

        checkWeaponPickup(player);
        checkGoldKeyPickup(player);
        checkMagicShardPickup(player);
        checkMapEnter(mapName, player);
        if (currentStage == 20) restoreSanctum();

        if (player != null) {
            Inventory inv = Inventory.MAPPER.get(player);
            if (inv != null) {
                if (inv.getItemCount(Item.Type.SILVER_COIN) > 0) {
                    forestCoinCollected = true;
                    legacyCoinRelicEligible = false;
                }
                if (inv.getItemCount(Item.Type.SILVER_CUP) > 0) {
                    forestCupCollected = true;
                }
                if (inv.getItemCount(Item.Type.SILVER_KEY) > 0) {
                    forestKeyCollected = true;
                }
                if (currentStage <= 14) {
                    int invOre = inv.getItemCount(Item.Type.FROST_IRON_ORE);
                    if (invOre > frostOreCount) {
                        frostOreCount = Math.min(REQUIRED_FROST_ORE, invOre);
                    }
                    if (currentStage == 14 && frostOreCount >= REQUIRED_FROST_ORE) {
                        setStage(15);
                    }
                }
                if (currentStage == 16 && inv.getItemCount(Item.Type.HEIRLOOM_FISHING_ROD) > 0) {
                    setStage(17);
                }
                if (inv.getItemCount(Item.Type.SACRED_SPRING_WATER) > 0) {
                    hasSacredSpringWater = true;
                }
                if (inv.getItemCount(Item.Type.FROZEN_HEART) > 0) {
                    hasFrozenHeart = true;
                    snowSpriteDefeated = true;
                }
                if (currentStage == 18 && hasSacredSpringWater && hasFrozenHeart) {
                    setStage(19);
                }
            }
        }

        if (configurator != null && player != null) {
            if ("VILLAGE".equalsIgnoreCase(mapName)) {
                if (currentStage >= 5) {
                    Entity hunterEntity = configurator.findNpcByName("tho_san");
                    ensureUnclaimedHunterRewards(hunterEntity, player);
                }
                if (currentStage >= 11) {
                    Entity chiefEntity = configurator.findNpcByName("truong_lang");
                    ensureUnclaimedMagicShard(chiefEntity, player);
                }
            } else if ("VILLAGE_HOUSE".equalsIgnoreCase(mapName)) {
                if (currentStage == 6 && villageInvestigationStage == INVESTIGATION_COLLECT_SAMPLE) {
                    ensureElderBedsideSample(player);
                }
            } else if ("JUNGLEMAP1".equalsIgnoreCase(mapName)) {
                if (forestCoinCollected || currentStage >= 9) {
                    configurator.removeNpcByName("coin3");
                }
                if (currentStage >= 9) {
                    Entity spiritEntity = configurator.findNpcByName("Forest_Spirit");
                    ensureUnclaimedGoldKey(spiritEntity, player);
                }
            } else if ("JUNGLEMAP2".equalsIgnoreCase(mapName)) {
                if (forestCupCollected || currentStage >= 9) {
                    configurator.removeNpcByName("silvercup");
                }
            } else if ("JUNGLEMAP3".equalsIgnoreCase(mapName)) {
                if (forestKeyCollected || currentStage >= 9) {
                    configurator.markChestOpenByName("chest1");
                }
            } else if ("ICEMAP1".equalsIgnoreCase(mapName)) {
                if (RespawnState.getInstance().isRespawning("ICEMAP1_33")) {
                    snowSpriteDefeated = true;
                }
                if (snowSpriteDefeated || hasFrozenHeart || currentStage >= 19) {
                    configurator.removeEntitiesByTileId(SNOW_SPRITE_TILE_ID);
                }
                if (currentStage == 18 && hasSacredSpringWater && !hasFrozenHeart && snowSpriteDefeated) {
                    ensureUnclaimedFrozenHeart(player);
                }
                if (currentStage >= 13 && bowTrainingOffered) {
                    Entity fighter = configurator.findNpcByName("FighterWhite");
                    if (fighter == null) {
                        fighter = configurator.findNpcByName("fighter_white");
                    }
                    ensureUnclaimedBow(fighter, player);
                }
            } else if ("ICEMAP2".equalsIgnoreCase(mapName)) {
                Entity fisherman = configurator.findNpcByName("fisher_man");
                if (currentStage == 16) {
                    ensureUnclaimedFishingRod(fisherman, player);
                }
                if (currentStage == 18 && !hasSacredSpringWater) {
                    ensureUnclaimedSacredWater(fisherman, player);
                }
                if (currentStage >= 18 && hasSacredSpringWater && wandRewardOffered) {
                    ensureUnclaimedMagicWand(fisherman, player);
                }
            } else if ("ICEMAP3".equalsIgnoreCase(mapName)) {
                if (currentStage >= 15 || frostOreCount >= REQUIRED_FROST_ORE) {
                    configurator.removeItemsOfType(Item.Type.FROST_IRON_ORE);
                }
                if (currentStage == 20) {
                    Entity blacksmith = configurator.findNpcByName("black_smith");
                    ensureUnclaimedGlacialBlade(blacksmith, player);
                }
            }
        }

        updateQuestHUD();
    }

    private void ensureElderBedsideSample(Entity player) {
        if (configurator == null || currentStage != 6
            || villageInvestigationStage != INVESTIGATION_COLLECT_SAMPLE) {
            return;
        }
        if (configurator.hasItemOfType(Item.Type.ELDER_SAMPLE)) {
            return;
        }
        float sampleX = 7.0f;
        float sampleY = 5.5f;
        Entity elder = configurator.findNpcByName("Old Man");
        if (elder != null) {
            Transform elderT = Transform.MAPPER.get(elder);
            if (elderT != null) {
                sampleX = elderT.getPosition().x + 3.0f;
                sampleY = elderT.getPosition().y - 0.5f;
            }
        } else if (player != null) {
            Transform playerT = Transform.MAPPER.get(player);
            if (playerT != null) {
                sampleX = playerT.getPosition().x + 1.5f;
                sampleY = playerT.getPosition().y;
            }
        }
        configurator.spawnElderSample(sampleX, sampleY);
    }

    /**
     * Advances the stage-6 investigation from sample collection to Monk delivery ONLY when the
     * Elder's actual bedside sample vial is collected. Ordinary healing potions never call this.
     */
    public void onElderSampleCollected(Entity player) {
        this.player = player;
        if (currentStage == 6 && villageInvestigationStage == INVESTIGATION_COLLECT_SAMPLE) {
            setVillageInvestigationStage(INVESTIGATION_RETURN_TO_MONK);
            showFloating("[GOLD]Collected bedside sample. Return to the Monk![]");
        }
    }

    private void ensureUnclaimedHunterRewards(Entity hunterEntity, Entity player) {
        if (configurator == null || hunterEntity == null || player == null || currentStage < 5) {
            return;
        }
        Transform npcT = Transform.MAPPER.get(hunterEntity);
        if (npcT == null) {
            return;
        }

        CombatState cs = CombatState.MAPPER.get(player);
        boolean ownsRustySword = cs != null && cs.getUnlockedWeapons().contains(Weapon.RUSTY_SWORD);
        float swordX = npcT.getPosition().x - 1f;
        float swordY = npcT.getPosition().y;
        if (currentStage == 5
            && !ownsRustySword
            && !configurator.hasNpcNamedNear(Item.Type.WEAPON_RUSTY_SWORD.name(), swordX, swordY, 0.75f)) {
            configurator.spawnRustySword(swordX, swordY);
        }

        Inventory inv = Inventory.MAPPER.get(player);
        boolean hasJungleKey = inv != null && inv.getItemCount(Item.Type.JUNGLE_MAP_KEY) > 0;
        if (!hasJungleKey && !configurator.hasItemOfType(Item.Type.JUNGLE_MAP_KEY)) {
            configurator.spawnJungleMapKey(npcT.getPosition().x + 1f, npcT.getPosition().y);
        }
    }

    private void ensureUnclaimedMagicShard(Entity chiefEntity, Entity player) {
        if (configurator == null || chiefEntity == null || player == null || currentStage < 11) {
            return;
        }
        Inventory inv = Inventory.MAPPER.get(player);
        boolean hasShard = inv != null && inv.getItemCount(Item.Type.MAGIC_SHARD) > 0;
        if (!hasShard && !configurator.hasItemOfType(Item.Type.MAGIC_SHARD)) {
            Transform npcT = Transform.MAPPER.get(chiefEntity);
            if (npcT != null) {
                configurator.spawnMagicShard(npcT.getPosition().x + 1f, npcT.getPosition().y);
            }
        }
    }

    private void ensureUnclaimedGoldKey(Entity spiritEntity, Entity player) {
        if (configurator == null || spiritEntity == null || player == null || currentStage < 9) {
            return;
        }
        Inventory inv = Inventory.MAPPER.get(player);
        boolean hasGoldKey = inv != null && inv.getItemCount(Item.Type.GOLD_KEY) > 0;
        if (!hasGoldKey && !configurator.hasItemOfType(Item.Type.GOLD_KEY)) {
            Transform npcT = Transform.MAPPER.get(spiritEntity);
            if (npcT != null) {
                configurator.spawnGoldKey(npcT.getPosition().x + 1f, npcT.getPosition().y);
            }
        }
    }

    private void ensureUnclaimedFishingRod(Entity fishermanEntity, Entity player) {
        if (configurator == null || fishermanEntity == null || player == null) {
            return;
        }
        Inventory inv = Inventory.MAPPER.get(player);
        boolean hasRod = inv != null && inv.getItemCount(Item.Type.HEIRLOOM_FISHING_ROD) > 0;
        if (!hasRod && !configurator.hasItemOfType(Item.Type.HEIRLOOM_FISHING_ROD)) {
            Transform npcT = Transform.MAPPER.get(fishermanEntity);
            if (npcT != null) {
                // Clear open snow northeast of the frozen lake on Ice 2 (19.52, 10.08)
                configurator.spawnFishingRod(npcT.getPosition().x + 6.5f, npcT.getPosition().y + 3.0f);
                fishingRodSpawned = true;
            }
        }
    }

    private void ensureUnclaimedSacredWater(Entity fishermanEntity, Entity player) {
        if (configurator == null || fishermanEntity == null || player == null || hasSacredSpringWater) {
            return;
        }
        Inventory inv = Inventory.MAPPER.get(player);
        boolean hasWater = inv != null && inv.getItemCount(Item.Type.SACRED_SPRING_WATER) > 0;
        if (!hasWater && !configurator.hasItemOfType(Item.Type.SACRED_SPRING_WATER)) {
            Transform npcT = Transform.MAPPER.get(fishermanEntity);
            if (npcT != null) {
                // Clear dry snow immediately west of the Fisherman on Ice 2 (12.02, 7.08)
                configurator.spawnSacredSpringWater(npcT.getPosition().x - 1.0f, npcT.getPosition().y);
            }
        }
    }

    private void ensureUnclaimedFrozenHeart(Entity player) {
        if (configurator == null || player == null || currentStage != 18
            || !hasSacredSpringWater || hasFrozenHeart || !snowSpriteDefeated) {
            return;
        }
        Inventory inv = Inventory.MAPPER.get(player);
        boolean carriesHeart = inv != null && inv.getItemCount(Item.Type.FROZEN_HEART) > 0;
        if (!carriesHeart && !configurator.hasItemOfType(Item.Type.FROZEN_HEART)) {
            configurator.spawnFrozenHeart(FROZEN_HEART_FALLBACK_X, FROZEN_HEART_FALLBACK_Y);
        }
    }

    private void ensureUnclaimedGlacialBlade(Entity blacksmithEntity, Entity player) {
        if (configurator == null || blacksmithEntity == null || player == null || currentStage < 20) {
            return;
        }
        CombatState cs = CombatState.MAPPER.get(player);
        boolean ownsSword = cs != null && cs.getUnlockedWeapons().contains(Weapon.SWORD);
        Transform npcT = Transform.MAPPER.get(blacksmithEntity);
        if (npcT == null) return;

        // Clear snow west of Blacksmith on Ice 3 (19.58, 13.27)
        float bladeX = npcT.getPosition().x - 1.5f;
        float bladeY = npcT.getPosition().y;
        if (!ownsSword && !configurator.hasNpcNamedNear(Item.Type.WEAPON_SWORD.name(), bladeX, bladeY, 1.0f)) {
            configurator.spawnSword(bladeX, bladeY);
        }
    }

    private void ensureUnclaimedBow(Entity fighterEntity, Entity player) {
        if (configurator == null || fighterEntity == null || player == null || currentStage < 13) {
            return;
        }
        CombatState cs = CombatState.MAPPER.get(player);
        boolean ownsBow = cs != null && cs.getUnlockedWeapons().contains(Weapon.BOW);
        Transform npcT = Transform.MAPPER.get(fighterEntity);
        if (npcT == null) return;

        // Clear snow southeast of FighterWhite on Ice 1 (17.61, 5.48)
        float bowX = npcT.getPosition().x + 1.5f;
        float bowY = npcT.getPosition().y - 1.2f;
        if (!ownsBow && !configurator.hasNpcNamedNear(Item.Type.WEAPON_BOW.name(), bowX, bowY, 1.0f)) {
            configurator.spawnBow(bowX, bowY);
        }
    }

    private void ensureUnclaimedMagicWand(Entity fishermanEntity, Entity player) {
        if (configurator == null || fishermanEntity == null || player == null
            || currentStage < 18 || !hasSacredSpringWater) {
            return;
        }
        CombatState cs = CombatState.MAPPER.get(player);
        boolean ownsWand = cs != null && cs.getUnlockedWeapons().contains(Weapon.MAGIC_WAND);
        Transform npcT = Transform.MAPPER.get(fishermanEntity);
        if (npcT == null) return;

        // Clear snow northwest of Fisherman on Ice 2 (11.52, 8.28), clear of Sacred Spring Water
        float wandX = npcT.getPosition().x - 1.5f;
        float wandY = npcT.getPosition().y + 1.2f;
        if (!ownsWand && !configurator.hasNpcNamedNear(Item.Type.WEAPON_MAGIC_WAND.name(), wandX, wandY, 1.0f)) {
            configurator.spawnMagicWand(wandX, wandY);
        }
    }

    public void checkMagicShardPickup(Entity player) {
        this.player = player;
        if (currentStage == 11 && player != null) {
            Inventory inv = Inventory.MAPPER.get(player);
            if (inv != null && inv.getItemCount(Item.Type.MAGIC_SHARD) > 0) {
                setStage(12);
                showFloating("[RAINBOW]Got new quest![]");
            }
        }
    }

    public void checkGoldKeyPickup(Entity player) {
        this.player = player;
        if (currentStage == 9 && player != null) {
            Inventory inv = Inventory.MAPPER.get(player);
            if (inv != null && inv.getItemCount(Item.Type.GOLD_KEY) > 0) {
                setStage(10);
                showFloating("[GOLD]Golden Key claimed! Return north to the Village Chief![]");
            }
        }
    }

    public void checkHerbPickup(Entity player) {
        this.player = player;
        if (currentStage == 1) {
            updateQuestHUD();
            Inventory inv = Inventory.MAPPER.get(player);
            if (inv != null && inv.getItemCount(Item.Type.SOOTHING_HERB) >= 5) {
                showFloating("[YELLOW]All 5 herbs found. Return to the Chief![]");
            }
        }
    }

    public void onEntityRespawned(String entityId) {
        if (entityId != null && !entityId.isBlank()) {
            earlyVillageSlimeKills.remove(entityId);
        }
    }

    public void onSlimeDefeated() {
        onSlimeDefeated(null, false);
    }

    public void onSlimeDefeated(String entityId, boolean timedRespawn) {
        if (currentStage < 3) {
            if ("VILLAGE".equalsIgnoreCase(currentMapName)) {
                if (entityId != null && !entityId.isBlank()) {
                    earlyVillageSlimeKills.put(entityId, timedRespawn);
                } else {
                    earlyUntrackedVillageSlimes = Math.min(REQUIRED_SLIMES, earlyUntrackedVillageSlimes + 1);
                }
            }
            return;
        }
        if (currentStage == 3) {
            slimesDefeated = Math.min(REQUIRED_SLIMES, slimesDefeated + 1);
            updateQuestHUD();
            if (slimesDefeated >= REQUIRED_SLIMES) {
                setStage(4);
                showFloating("[YELLOW]All 4 slimes cleared. Report to the Hunter![]");
            } else {
                showFloating("[RED]Slimes: " + slimesDefeated + "/4[]");
            }
        }
    }

    private void pruneEarlyVillageSlimeKills(boolean dropUntimedOnMapLoad) {
        Iterator<Map.Entry<String, Boolean>> it = earlyVillageSlimeKills.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Boolean> entry = it.next();
            boolean timed = Boolean.TRUE.equals(entry.getValue());
            if (timed) {
                if (!RespawnState.getInstance().isRespawning(entry.getKey())) {
                    it.remove();
                }
            } else if (dropUntimedOnMapLoad) {
                it.remove();
            }
        }
    }

    private int consumeEarlyVillageSlimeKills() {
        if (!"VILLAGE".equalsIgnoreCase(currentMapName)) {
            earlyVillageSlimeKills.clear();
            earlyUntrackedVillageSlimes = 0;
            return 0;
        }
        pruneEarlyVillageSlimeKills(false);
        if (configurator != null) {
            for (String slimeId : configurator.getRespawningVillageSlimeIds()) {
                earlyVillageSlimeKills.put(slimeId, Boolean.TRUE);
            }
        }
        int total = Math.min(REQUIRED_SLIMES, earlyVillageSlimeKills.size() + earlyUntrackedVillageSlimes);
        earlyVillageSlimeKills.clear();
        earlyUntrackedVillageSlimes = 0;
        return total;
    }

    public void onSnowSpriteDefeated(float x, float y) {
        this.snowSpriteDefeated = true;
        if (currentStage == 18 && hasSacredSpringWater && !hasFrozenHeart && configurator != null
            && !configurator.hasItemOfType(Item.Type.FROZEN_HEART)) {
            float dropX = (Float.isFinite(x) && x >= 1f && x <= 28.5f) ? (x + 0.25f) : FROZEN_HEART_FALLBACK_X;
            float dropY = (Float.isFinite(y) && y >= 1f && y <= 18.5f) ? (y + 0.25f) : FROZEN_HEART_FALLBACK_Y;
            configurator.spawnFrozenHeart(dropX, dropY);
            showFloating("[GOLD]Snow Sprite defeated! Pick up the Frozen Heart![]");
        } else if (currentStage == 18 && !hasSacredSpringWater) {
            showFloating("[YELLOW]Snow Sprite defeated! Take Sacred Spring Water on Ice 2 first![]");
        } else {
            showFloating("[CYAN]Snow Sprite defeated![]");
        }
        updateQuestHUD();
    }

    public void checkFrostOrePickup(Entity player) {
        this.player = player;
        Inventory inv = player != null ? Inventory.MAPPER.get(player) : null;
        int invOre = inv != null ? inv.getItemCount(Item.Type.FROST_IRON_ORE) : 0;
        if (currentStage < 14) {
            frostOreCount = Math.min(REQUIRED_FROST_ORE, Math.max(frostOreCount + 1, invOre));
            updateQuestHUD();
            showFloating("[CYAN]Frost-Iron Ore found (" + frostOreCount + "/5). Speak with the Blacksmith![]");
        } else if (currentStage == 14) {
            frostOreCount = Math.min(REQUIRED_FROST_ORE, Math.max(frostOreCount + 1, invOre));
            if (frostOreCount >= REQUIRED_FROST_ORE) {
                setStage(15);
                if (configurator != null) {
                    configurator.removeItemsOfType(Item.Type.FROST_IRON_ORE);
                }
                showFloating("[GOLD]All 5 Frost-Iron Ores mined! Help the Fisherman on Ice 2![]");
            } else {
                updateQuestHUD();
                showFloating("[CYAN]Frost-Iron Ore: " + frostOreCount + "/5[]");
            }
        }
    }

    public void checkFishingRodPickup(Entity player) {
        this.player = player;
        if (currentStage == 16) {
            setStage(17);
            showFloating("[GOLD]Found Heirloom Fishing Rod! Return to the Fisherman![]");
        } else {
            updateQuestHUD();
        }
    }

    public void checkSacredWaterPickup(Entity player) {
        this.player = player;
        hasSacredSpringWater = true;
        if (currentStage == 17) {
            setStage(18);
        }
        Inventory inv = player != null ? Inventory.MAPPER.get(player) : null;
        boolean carriesHeart = inv != null && inv.getItemCount(Item.Type.FROZEN_HEART) > 0;
        if (currentStage == 18) {
            if (hasFrozenHeart || carriesHeart) {
                hasFrozenHeart = true;
                snowSpriteDefeated = true;
                setStage(19);
                showFloating("[GOLD]Sacred Spring Water taken! Return to the Blacksmith on Ice 3![]");
            } else if (snowSpriteDefeated) {
                updateQuestHUD();
                showFloating("[GOLD]Sacred Spring Water taken! Claim the Frozen Heart on Ice 1![]");
            } else {
                updateQuestHUD();
                showFloating("[GOLD]Sacred Spring Water taken! Defeat the Snow Sprite on Ice 1![]");
            }
        } else {
            updateQuestHUD();
        }
    }

    public void checkFrozenHeartPickup(Entity player) {
        this.player = player;
        hasFrozenHeart = true;
        snowSpriteDefeated = true;
        if (currentStage == 18 && hasSacredSpringWater) {
            setStage(19);
            showFloating("[GOLD]Frozen Heart claimed! Return to the Blacksmith on Ice 3![]");
        } else if (currentStage == 18) {
            updateQuestHUD();
            showFloating("[YELLOW]Frozen Heart claimed! Still need Sacred Spring Water on Ice 2![]");
        } else {
            updateQuestHUD();
        }
    }

    public void onTalkToNpc(Entity npcEntity, Entity player) {
        this.player = player;
        Npc npc = Npc.MAPPER.get(npcEntity);
        if (npc == null) return;

        if (talkAfterGuardian(npc)) return;
        if ("truong_lang".equalsIgnoreCase(npc.getName())) {
            handleChief(npc, npcEntity, player);
        } else if ("tho_san".equalsIgnoreCase(npc.getName())) {
            handleHunter(npc, npcEntity, player);
        } else if ("Monk".equalsIgnoreCase(npc.getName())) {
            handleMonk(npc, npcEntity, player);
        } else if ("Old Man".equalsIgnoreCase(npc.getName())) {
            handleElder(npc, npcEntity, player);
        } else if ("villager".equalsIgnoreCase(npc.getName()) || "MinhBeo".equalsIgnoreCase(npc.getName())) {
            handleVillager(npc);
        } else if ("black_smith".equalsIgnoreCase(npc.getName())) {
            handleBlacksmith(npc, npcEntity, player);
        } else if ("fisher_man".equalsIgnoreCase(npc.getName())) {
            handleFisherman(npc, npcEntity, player);
        } else if ("FighterWhite".equalsIgnoreCase(npc.getName()) || "fighter_white".equalsIgnoreCase(npc.getName())) {
            handleFighterWhite(npc, npcEntity, player);
        } else if ("Forest_Spirit".equalsIgnoreCase(npc.getName())) {
            handleForestSpirit(npc, npcEntity, player);
        }
    }

    private void handleChief(Npc npc, Entity npcEntity, Entity player) {
        if (currentStage == 0) {
            npc.setDialogue(new String[]{
                "[IDLE]Thank goodness you arrived. A wasting sickness is killing our oasis, and victims fade away in days.",
                "[IDLE]Every victim fell ill after wandering near the sealed dungeon entrance.",
                "[IDLE]First, gather 5 Soothing Herbs around the oasis edge and southern grounds so I can ease their pain."
            });
            setStage(1);
            showFloating("[YELLOW]Gather 5 Soothing Herbs![]");
        } else if (currentStage == 1) {
            Inventory inv = Inventory.MAPPER.get(player);
            int herbCount = inv != null ? inv.getItemCount(Item.Type.SOOTHING_HERB) : 0;
            if (herbCount >= 5) {
                npc.setDialogue(new String[]{
                    "[IDLE]Thank you. These herbs calm the fever, yet they only buy our people a few more days.",
                    "[IDLE]Visit the Hunter at his camp in the southeast. He tracked the sickness and holds the Jungle Pass."
                });
                if (inv != null) {
                    inv.removeItem(Item.Type.SOOTHING_HERB, 5);
                }
                setStage(2);
                if (viewModel != null && inv != null) {
                    viewModel.updateInventory(inv);
                }
                showFloating("[YELLOW]Meet the Hunter in the southeast![]");
            } else {
                npc.setDialogue(new String[]{
                    "[IDLE]You have " + herbCount + "/5 Soothing Herbs. Search the southern grounds and the northeast edge."
                });
            }
        } else if (currentStage == 2) {
            npc.setDialogue(new String[]{
                "[IDLE]Visit the Hunter at his camp in the southeast. He holds the Jungle Pass for the southern forest."
            });
        } else if (currentStage == 3) {
            npc.setDialogue(new String[]{
                "[IDLE]Help the Hunter clear the slimes in the southwest clearing of the village so he trusts your strength."
            });
        } else if (currentStage == 4 || currentStage == 5) {
            npc.setDialogue(new String[]{
                "[IDLE]Speak with the Hunter in the southeast camp to claim his Rusty Sword and the Jungle Pass."
            });
        } else if (currentStage == 6) {
            if (villageInvestigationStage < INVESTIGATION_COMPLETE) {
                npc.setDialogue(new String[]{
                    "[IDLE]Our herbs only buy time. Consult the Monk in the northeast and inspect the wooden hut west of me."
                });
            } else {
                npc.setDialogue(new String[]{
                    "[IDLE]Our herbs only slow the sickness. A rare cure ingredient lies deep inside the sealed dungeon.",
                    "[IDLE]Take the Jungle Pass south into the Ancient Forest and seek the Forest Spirit for the Golden Key."
                });
            }
        } else if (currentStage == 7) {
            npc.setDialogue(new String[]{
                "[IDLE]Find and meet the Forest Spirit in the Ancient Forest south of the village."
            });
        } else if (currentStage == 8) {
            npc.setDialogue(new String[]{
                "[IDLE]Pass the Forest Spirit's three trials for the Silver Coin, Silver Cup, and Silver Key."
            });
        } else if (currentStage == 9) {
            npc.setDialogue(new String[]{
                "[IDLE]Pick up the Golden Key beside the Forest Spirit and bring it back here."
            });
        } else if (currentStage == 10) {
            Inventory inv = Inventory.MAPPER.get(player);
            boolean alreadyHasShard = inv != null && inv.getItemCount(Item.Type.MAGIC_SHARD) > 0;
            if (alreadyHasShard) {
                npc.setDialogue(new String[]{
                    "[IDLE]Ah! You have returned safely, and with the Golden Key! Incredible!",
                    "[IDLE]This Golden Key opens the Dark Dungeon, and you already carry a Magic Shard.",
                    "[IDLE]Use the Magic Shard to pass through the northern portal into the Ice Land."
                });
                setStage(12);
            } else {
                npc.setDialogue(new String[]{
                    "[IDLE]Ah! You have returned safely, and with the Golden Key! Incredible!",
                    "[IDLE]This Golden Key opens the Dark Dungeon, but you will need stronger gear from the Ice Land first.",
                    "[IDLE]Pick up the Magic Shard beside me and use it to pass through the northern portal."
                });
                setStage(11);
            }

            if (inv != null) {
                inv.addItem(Item.Type.COIN, 30);
            }
            Experience xp = Experience.MAPPER.get(player);
            boolean leveledUp = false;
            if (xp != null) {
                leveledUp = xp.addXp(200f);
            }

            if (!alreadyHasShard) {
                ensureUnclaimedMagicShard(npcEntity, player);
            }

            if (viewModel != null) {
                if (inv != null) {
                    viewModel.updateInventory(inv);
                }
                if (xp != null) {
                    viewModel.updateXpInfo(xp.getXp(), xp.getXpToNextLevel(), xp.getLevel(), leveledUp);
                }
                showFloating("[GOLD]+200 XP, +30 Coins![]");
            }
        } else {
            Inventory inv = Inventory.MAPPER.get(player);
            int magicShardCount = inv != null ? inv.getItemCount(Item.Type.MAGIC_SHARD) : 0;
            if (currentStage == 11 && magicShardCount <= 0) {
                npc.setDialogue(new String[]{
                    "[IDLE]Pick up the Magic Shard next to me and use it to pass through the northern portal into the Ice Land."
                });
                ensureUnclaimedMagicShard(npcEntity, player);
            } else if (currentStage == 11) {
                setStage(12);
                npc.setDialogue(new String[]{
                    "[IDLE]You already have the Magic Shard. Use it to pass through the northern portal into the Ice Land."
                });
            } else if (currentStage == 12 && magicShardCount <= 0) {
                npc.setDialogue(new String[]{
                    "[IDLE]Did you lose the Magic Shard? I will leave another one next to me so you can pass through the northern portal."
                });
                ensureUnclaimedMagicShard(npcEntity, player);
            } else if (currentStage == 12) {
                npc.setDialogue(new String[]{
                    "[IDLE]Use the Magic Shard to pass through the northern portal into the Ice Land."
                });
            } else if (currentStage >= 13 && magicShardCount <= 0) {
                npc.setDialogue(new String[]{
                    "[IDLE]Did you lose the Magic Shard? I will leave another one here for you."
                });
                ensureUnclaimedMagicShard(npcEntity, player);
            } else if (currentStage >= 13) {
                npc.setDialogue(new String[]{
                    "[IDLE]Prepare yourself well in the Ice Land before entering the Dark Dungeon.",
                    "[IDLE]I believe in your strength."
                });
            } else {
                npc.setDialogue(new String[]{
                    "[IDLE]Be careful. The village is counting on you."
                });
            }
        }
    }

    private void handleHunter(Npc npc, Entity npcEntity, Entity player) {
        if (currentStage < 2) {
            npc.setDialogue(new String[]{
                "[IDLE]I am the Hunter. Everyone wasting away here walked near the sealed dungeon entrance.",
                "[IDLE]Speak with the Chief south of the well first. He needs herbs before I clear you for the trails."
            });
        } else if (currentStage == 2) {
            int priorKills = consumeEarlyVillageSlimeKills();
            if (priorKills >= REQUIRED_SLIMES) {
                npc.setDialogue(new String[]{
                    "[IDLE]The Chief sent you? Every victim wandered too close to the sealed dungeon entrance.",
                    "[IDLE]I hold the Jungle Pass for the southern forest, where the Forest Spirit guards the Golden Key.",
                    "[IDLE]You already cleared all 4 slimes in the southwest clearing! Speak with me again to claim your gear."
                });
                slimesDefeated = REQUIRED_SLIMES;
                setStage(4);
                showFloating("[YELLOW]All 4 slimes cleared. Speak with the Hunter![]");
            } else if (priorKills > 0) {
                npc.setDialogue(new String[]{
                    "[IDLE]The Chief sent you? Every victim wandered too close to the sealed dungeon entrance.",
                    "[IDLE]I hold the Jungle Pass for the southern forest, where the Forest Spirit guards the Golden Key.",
                    "[IDLE]I saw you already cleared " + priorKills + "/4 slimes nearby. Finish the rest in the southwest clearing."
                });
                slimesDefeated = priorKills;
                setStage(3);
                showFloating("[YELLOW]Finish the slimes (" + slimesDefeated + "/4 cleared)![]");
            } else {
                npc.setDialogue(new String[]{
                    "[IDLE]The Chief sent you? Every victim wandered too close to the sealed dungeon entrance.",
                    "[IDLE]I hold the Jungle Pass for the southern forest, where the Forest Spirit guards the Golden Key.",
                    "[IDLE]Prove you can survive first. Clear the 4 slimes in the southwest clearing of the village."
                });
                slimesDefeated = 0;
                setStage(3);
                showFloating("[YELLOW]Defeat 4 slimes in the southwest clearing![]");
            }
        } else if (currentStage == 3) {
            npc.setDialogue(new String[]{
                "[IDLE]Clear the 4 slimes in the southwest clearing of the village first (Defeated: " + slimesDefeated + "/4)."
            });
        } else if (currentStage == 4) {
            npc.setDialogue(new String[]{
                "[IDLE]Well fought. Going past the oasis empty handed will still get you killed.",
                "[IDLE]Take these 2 healing potions. Press E beside my Rusty Sword and collect the Jungle Pass right here.",
                "[IDLE]The Jungle Pass opens only the southern forest trail, not the dungeon seal. Consult the Monk northeast next."
            });

            // Native Hunter reward: 2 ordinary health potions
            Inventory inv = Inventory.MAPPER.get(player);
            if (inv != null) {
                inv.addItem(Item.Type.POTION_HEALTH, 2);
                if (viewModel != null) {
                    viewModel.updateInventory(inv);
                }
            }

            setStage(5);
            checkWeaponPickup(player);
            ensureUnclaimedHunterRewards(npcEntity, player);
        } else if (currentStage == 5) {
            npc.setDialogue(new String[]{
                "[IDLE]Press E beside my Rusty Sword and pick up the Jungle Pass here, then consult the Monk in the northeast."
            });
            ensureUnclaimedHunterRewards(npcEntity, player);
        } else if (currentStage == 6 && villageInvestigationStage < INVESTIGATION_COMPLETE) {
            npc.setDialogue(new String[]{
                "[IDLE]The Jungle Pass opens only the southern forest trail. Report to the Monk in the northeast first."
            });
            ensureUnclaimedHunterRewards(npcEntity, player);
        } else {
            npc.setDialogue(new String[]{
                "[IDLE]Head south into the Ancient Forest, pass the Forest Spirit's three trials, and claim the Golden Key."
            });
        }
    }

    private void handleMonk(Npc npc, Entity npcEntity, Entity player) {
        if (currentStage <= 5) {
            npc.setDialogue(new String[]{
                "[IDLE]I am studying this wasting plague. Oasis herbs only buy time and never cure it.",
                "[IDLE]Help the Chief and earn the Hunter's Rusty Sword first, then return to me."
            });
        } else if (currentStage == 6 && villageInvestigationStage == INVESTIGATION_NOT_STARTED) {
            npc.setDialogue(new String[]{
                "[IDLE]Good, you have a blade and the Hunter's trust. We must confirm what causes this fatal sickness.",
                "[IDLE]An Elder who approached the sealed dungeon entrance rests in the wooden hut west of the Chief.",
                "[IDLE]Visit him and bring back his bedside sample vial so I can study it."
            });
            setVillageInvestigationStage(INVESTIGATION_VISIT_HUT);
            showFloating("[YELLOW]Enter the wooden hut west of the Chief![]");
        } else if (currentStage == 6 && villageInvestigationStage < INVESTIGATION_RETURN_TO_MONK) {
            npc.setDialogue(new String[]{
                "[IDLE]Visit the Elder inside the wooden hut west of the Chief and bring me his bedside sample vial."
            });
        } else if (currentStage == 6 && villageInvestigationStage == INVESTIGATION_RETURN_TO_MONK) {
            npc.setDialogue(new String[]{
                "[IDLE]This bedside sample confirms it. Oasis herbs only buy time and cannot stop the wasting.",
                "[IDLE]A true cure requires a rare ingredient hidden deep inside the sealed dungeon.",
                "[IDLE]Use your Jungle Pass at the south exit, pass the Forest Spirit's three trials for the Golden Key, then report to the Chief."
            });
            setVillageInvestigationStage(INVESTIGATION_COMPLETE);
            showFloating("[GOLD]Cure clue found! Head south into the Ancient Forest![]");
        } else if (currentStage == 6) {
            npc.setDialogue(new String[]{
                "[IDLE]The rare cure ingredient lies inside the sealed dungeon. The Jungle Pass opens only the forest trail.",
                "[IDLE]Head south into the Ancient Forest, pass the Spirit's three trials for the Golden Key, then report to the Chief."
            });
        } else if (currentStage <= 10) {
            npc.setDialogue(new String[]{
                "[IDLE]Seek the Forest Spirit south of the oasis and pass the three trials to earn the Golden Key."
            });
        } else if (currentStage <= 12) {
            npc.setDialogue(new String[]{
                "[IDLE]The Chief holds the Magic Shard for the northern portal. Seek stronger gear in the Ice Land before entering the dungeon."
            });
        } else {
            npc.setDialogue(new String[]{
                "[IDLE]Prepare well in the Ice Land and bring back the rare cure ingredient from the sealed dungeon."
            });
        }
    }

    private void handleElder(Npc npc, Entity npcEntity, Entity player) {
        if (currentStage < 6 || (currentStage == 6 && villageInvestigationStage < INVESTIGATION_TALK_ELDER)) {
            npc.setDialogue(new String[]{
                "[IDLE]Cough... I grew weak after approaching the sealed dungeon entrance. Herbs only buy me time.",
                "[IDLE]Speak with the Chief, the Hunter, and the Monk outside first."
            });
        } else if (currentStage == 6 && villageInvestigationStage == INVESTIGATION_TALK_ELDER) {
            npc.setDialogue(new String[]{
                "[IDLE]Cough... I walked too close to the sealed dungeon entrance, and my strength fades every day.",
                "[IDLE]The Chief's herbs only buy time. I left a bedside sample vial by the red bed for the Monk to test.",
                "[IDLE]Please take that bedside sample to the Monk in the northeast so he can find the true cure."
            });
            setVillageInvestigationStage(INVESTIGATION_COLLECT_SAMPLE);
            ensureElderBedsideSample(player);
            showFloating("[YELLOW]Collect the bedside sample vial by the bed![]");
        } else if (currentStage == 6 && villageInvestigationStage == INVESTIGATION_COLLECT_SAMPLE) {
            npc.setDialogue(new String[]{
                "[IDLE]My bedside sample vial is right beside the red bed. Collect it and bring it to the Monk."
            });
            ensureElderBedsideSample(player);
        } else {
            npc.setDialogue(new String[]{
                "[IDLE]Thank you for taking my sample to the Monk. Find the rare cure ingredient inside the sealed dungeon."
            });
        }
    }

    private void handleVillager(Npc npc) {
        if (!isVillageInvestigationComplete()) {
            npc.setDialogue(new String[]{
                "[IDLE]My neighbors grew weak and began wasting away after approaching the sealed dungeon entrance.",
                "[IDLE]The Chief's herbs calm their fever for a night, yet they never truly recover."
            });
        } else {
            npc.setDialogue(new String[]{
                "[IDLE]Please hurry south into the Ancient Forest. Only the rare cure ingredient inside the sealed dungeon can save us."
            });
        }
    }

    private void handleForestSpirit(Npc npc, Entity npcEntity, Entity player) {
        Inventory inv = player != null ? Inventory.MAPPER.get(player) : null;
        boolean alreadyHasGoldKey = inv != null && inv.getItemCount(Item.Type.GOLD_KEY) > 0;

        if (currentStage < 7) {
            npc.setDialogue(new String[]{
                "[IDLE]Speak with your Village Chief and the Monk before attempting the forest trials."
            });
            return;
        }

        if (currentStage == 7) {
            if (alreadyHasGoldKey) {
                npc.setDialogue(new String[]{
                    "[IDLE]You already carry the Golden Key that unlocks the sealed cave.",
                    "[IDLE]Return north to the Village Chief at once to prepare for the journey ahead."
                });
                forestCoinCollected = true;
                forestCupCollected = true;
                forestKeyCollected = true;
                legacyCoinRelicEligible = false;
                setStage(10);
                showFloating("[GOLD]Golden Key confirmed! Return to the Village Chief![]");
                return;
            }
            npc.setDialogue(new String[]{
                "[IDLE]Hold, traveler. I sense the village plague on you. The cure lies inside the sealed cave.",
                "[IDLE]To forge the Golden Key for that seal, pass three trials and bring me three silver relics.",
                "[IDLE]Claim the Silver Coin here, the Silver Cup in Grove 2, and the Silver Key in Grove 3.",
                "[IDLE]Read each Stone Table for clues, then return so I can unite them into the Golden Key."
            });
            setStage(8);
            int earlyCount = countForestRelics(inv);
            if (earlyCount > 0) {
                showFloating("[GOLD]Three trials begun (" + earlyCount + "/3 relics already found)![]");
            } else {
                showFloating("[GOLD]Read the Stone Tables to gather 3 silver relics![]");
            }
        } else if (currentStage == 8) {
            if (alreadyHasGoldKey) {
                npc.setDialogue(new String[]{
                    "[IDLE]You already carry the Golden Key that unlocks the sealed cave.",
                    "[IDLE]Return north to the Village Chief at once so he can guide you to the Ice Land."
                });
                forestCoinCollected = true;
                forestCupCollected = true;
                forestKeyCollected = true;
                legacyCoinRelicEligible = false;
                setStage(10);
                showFloating("[GOLD]Golden Key confirmed! Return to the Village Chief![]");
                return;
            }

            boolean hasSilverCoinItem = inv != null && inv.getItemCount(Item.Type.SILVER_COIN) >= 1;
            boolean hasLegacyCoin = !hasSilverCoinItem && legacyCoinRelicEligible
                && inv != null && inv.getItemCount(Item.Type.COIN) >= 1;
            boolean hasCoin = hasSilverCoinItem || hasLegacyCoin;
            boolean hasCup = inv != null && inv.getItemCount(Item.Type.SILVER_CUP) >= 1;
            boolean hasKey = inv != null && inv.getItemCount(Item.Type.SILVER_KEY) >= 1;

            if (hasCoin && hasCup && hasKey) {
                npc.setDialogue(new String[]{
                    "[IDLE]Well proven. Courage, wisdom, and truth are yours, and all three relics shine as one.",
                    "[IDLE]I unite the Silver Coin, Silver Cup, and Silver Key into the Golden Key for the sealed cave.",
                    "[IDLE]Take the Golden Key beside me, then return north to the Village Chief."
                });
                if (hasSilverCoinItem) {
                    inv.removeItem(Item.Type.SILVER_COIN, 1);
                } else {
                    inv.removeItem(Item.Type.COIN, 1);
                }
                inv.removeItem(Item.Type.SILVER_CUP, 1);
                inv.removeItem(Item.Type.SILVER_KEY, 1);

                forestCoinCollected = true;
                forestCupCollected = true;
                forestKeyCollected = true;
                legacyCoinRelicEligible = false;
                io.github.com.group31.puzzle.ScarecrowPuzzleManager.INSTANCE.markSolvedAndClaimed();
                if (configurator != null) {
                    configurator.removeNpcByName("coin3");
                }

                setStage(9);
                ensureUnclaimedGoldKey(npcEntity, player);
                if (viewModel != null) {
                    viewModel.updateInventory(inv);
                }
                showFloating("[GOLD]Golden Key forged! Pick it up beside the Forest Spirit![]");
            } else {
                int count = (hasCoin ? 1 : 0) + (hasCup ? 1 : 0) + (hasKey ? 1 : 0);
                String missing = formatMissingRelics(hasCoin, hasCup, hasKey);
                npc.setDialogue(new String[]{
                    "[IDLE]You have gathered " + count + "/3 silver relics for the Golden Key.",
                    "[IDLE]Still needed: " + missing + ". Read each grove's Stone Table for clues."
                });
            }
        } else if (currentStage == 9) {
            if (alreadyHasGoldKey) {
                npc.setDialogue(new String[]{
                    "[IDLE]You hold the Golden Key. Return north to the Village Chief at once."
                });
                checkGoldKeyPickup(player);
            } else {
                npc.setDialogue(new String[]{
                    "[IDLE]Pick up the Golden Key beside me, then return north to the Village Chief."
                });
                ensureUnclaimedGoldKey(npcEntity, player);
            }
        } else {
            if (!alreadyHasGoldKey) {
                npc.setDialogue(new String[]{
                    "[IDLE]Lost the Golden Key? I left a replacement beside me.",
                    "[IDLE]Pick up the Golden Key before challenging the sealed cave."
                });
                ensureUnclaimedGoldKey(npcEntity, player);
            } else {
                npc.setDialogue(new String[]{
                    "[IDLE]Carry the Golden Key back north to the Village Chief. He is waiting for you."
                });
            }
        }
    }

    private static String formatMissingRelics(boolean hasCoin, boolean hasCup, boolean hasKey) {
        StringBuilder sb = new StringBuilder();
        if (!hasCoin) {
            sb.append("Silver Coin (Grove 1)");
        }
        if (!hasCup) {
            if (sb.length() > 0) sb.append(", ");
            sb.append("Silver Cup (Grove 2)");
        }
        if (!hasKey) {
            if (sb.length() > 0) sb.append(", ");
            sb.append("Silver Key (Grove 3)");
        }
        return sb.toString();
    }

    private void handleBlacksmith(Npc npc, Entity npcEntity, Entity player) {
        if (currentStage < 13) {
            npc.setDialogue(new String[]{
                "[IDLE]Who are you? This highland forge is no place for the unprepared.",
                "[IDLE]Earn the Village Chief's trust and cross the northern portal first."
            });
            return;
        }

        Inventory inv = player != null ? Inventory.MAPPER.get(player) : null;
        int invOres = inv != null ? inv.getItemCount(Item.Type.FROST_IRON_ORE) : 0;

        if (currentStage == 13) {
            int priorOres = Math.min(REQUIRED_FROST_ORE, Math.max(frostOreCount, invOres));
            frostOreCount = priorOres;
            if (priorOres >= REQUIRED_FROST_ORE) {
                npc.setDialogue(new String[]{
                    "[IDLE]A rusty blade will not break the Dark Dungeon or bring back your village cure.",
                    "[IDLE]I see you already mined all 5 Frost-Iron Ore blocks across these highlands!",
                    "[IDLE]Next, travel south to Ice 2 and help the Fisherman for Sacred Spring Water."
                });
                setStage(15);
                if (configurator != null) {
                    configurator.removeItemsOfType(Item.Type.FROST_IRON_ORE);
                }
                showFloating("[GOLD]5/5 Frost-Iron Ore ready! Visit the Fisherman on Ice 2![]");
            } else if (priorOres > 0) {
                npc.setDialogue(new String[]{
                    "[IDLE]A rusty blade will not survive the Dark Dungeon or save your village.",
                    "[IDLE]I can forge the Glacial Blade, and you already hold " + priorOres + "/5 Frost-Iron Ore.",
                    "[IDLE]Collect the remaining " + (REQUIRED_FROST_ORE - priorOres) + " Frost-Iron Ore blocks scattered across Ice 3."
                });
                setStage(14);
                showFloating("[YELLOW]Mine Frost-Iron Ore on Ice 3 (" + priorOres + "/5)![]");
            } else {
                npc.setDialogue(new String[]{
                    "[IDLE]You want a blade strong enough for the Dark Dungeon and your village cure?",
                    "[IDLE]That rusty steel will shatter. I can forge the Glacial Blade if you bring rare materials.",
                    "[IDLE]First, collect 5 Frost-Iron Ore blocks scattered across these Ice 3 highlands."
                });
                setStage(14);
                showFloating("[YELLOW]Collect 5 Frost-Iron Ore blocks on Ice 3![]");
            }
            return;
        }

        if (currentStage == 14) {
            int currentOres = Math.min(REQUIRED_FROST_ORE, Math.max(frostOreCount, invOres));
            if (currentOres >= REQUIRED_FROST_ORE) {
                frostOreCount = REQUIRED_FROST_ORE;
                setStage(15);
                if (configurator != null) {
                    configurator.removeItemsOfType(Item.Type.FROST_IRON_ORE);
                }
                npc.setDialogue(new String[]{
                    "[IDLE]All 5 Frost-Iron Ores gathered! Now head south to Ice 2.",
                    "[IDLE]Speak with the Fisherman by the frozen lake to obtain Sacred Spring Water."
                });
                showFloating("[GOLD]All 5 Frost-Iron Ores mined! Help the Fisherman on Ice 2![]");
                return;
            }
            frostOreCount = currentOres;
            npc.setDialogue(new String[]{
                "[IDLE]Still mining? I need 5 Frost-Iron Ore blocks from across Ice 3.",
                "[IDLE]You have collected " + frostOreCount + "/5 so far."
            });
            return;
        }

        if (currentStage == 15 || currentStage == 16 || currentStage == 17) {
            npc.setDialogue(new String[]{
                "[IDLE]You have the Frost-Iron Ore. Travel south to Ice 2 by the frozen lake.",
                "[IDLE]Help the Fisherman there to earn the Sacred Spring Water."
            });
            return;
        }

        if (currentStage == 18) {
            if (!hasSacredSpringWater) {
                npc.setDialogue(new String[]{
                    "[IDLE]Do not leave the Sacred Spring Water behind on Ice 2.",
                    "[IDLE]Pick it up beside the Fisherman before hunting the Snow Sprite on Ice 1."
                });
            } else if (snowSpriteDefeated) {
                npc.setDialogue(new String[]{
                    "[IDLE]You have the ore and water, and the Snow Sprite has fallen.",
                    "[IDLE]Return to Ice 1 and pick up its Frozen Heart in the southwest snowfield."
                });
            } else {
                npc.setDialogue(new String[]{
                    "[IDLE]Good, you have the ore and Sacred Spring Water.",
                    "[IDLE]Now return to Ice 1, defeat the Snow Sprite in the southwest, and bring its Frozen Heart."
                });
            }
            return;
        }

        if (currentStage == 19) {
            boolean alreadyOwnsSword = playerOwnsGlacialBlade(player);
            if (alreadyOwnsSword) {
                npc.setDialogue(new String[]{
                    "[IDLE]Frost-Iron, Sacred Spring Water, and the Frozen Heart! Fine work.",
                    "[IDLE]I have tempered your Glacial Blade to full strength.",
                    "[IDLE]Bring your Golden Key to the Dark Dungeon gate northwest of here."
                });
            } else {
                npc.setDialogue(new String[]{
                    "[IDLE]Frost-Iron, Sacred Spring Water, and the Frozen Heart! Stand back.",
                    "[IDLE]The Glacial Blade is forged! Press E beside me to claim it, and press V to switch weapons.",
                    "[IDLE]With this blade and your Golden Key, the Dark Dungeon gate northwest will open."
                });
            }

            Experience xp = player != null ? Experience.MAPPER.get(player) : null;
            if (inv != null) {
                int removeOre = Math.min(REQUIRED_FROST_ORE, inv.getItemCount(Item.Type.FROST_IRON_ORE));
                if (removeOre > 0) inv.removeItem(Item.Type.FROST_IRON_ORE, removeOre);
                if (inv.getItemCount(Item.Type.SACRED_SPRING_WATER) > 0) {
                    inv.removeItem(Item.Type.SACRED_SPRING_WATER, 1);
                }
                if (inv.getItemCount(Item.Type.FROZEN_HEART) > 0) {
                    inv.removeItem(Item.Type.FROZEN_HEART, 1);
                }
                inv.addItem(Item.Type.COIN, 10);
            }
            boolean leveledUp = false;
            if (xp != null) {
                leveledUp = xp.addXp(200f);
            }
            if (viewModel != null) {
                if (inv != null) {
                    viewModel.updateInventory(inv);
                }
                if (xp != null) {
                    viewModel.updateXpInfo(xp.getXp(), xp.getXpToNextLevel(), xp.getLevel(), leveledUp);
                }
                showFloating(alreadyOwnsSword
                    ? "[GOLD]+200 XP, +10 Coins! Glacial Blade ready![]"
                    : "[GOLD]+200 XP, +10 Coins! Press E beside Blacksmith for Glacial Blade![]");
            }

            setStage(20);
            ensureUnclaimedGlacialBlade(npcEntity, player);
            return;
        }

        if (currentStage == 20) {
            if (!playerOwnsGlacialBlade(player)) {
                npc.setDialogue(new String[]{
                    "[IDLE]The forged Glacial Blade is resting right beside me.",
                    "[IDLE]Press E to pick it up before heading to the Dark Dungeon gate northwest."
                });
                ensureUnclaimedGlacialBlade(npcEntity, player);
            } else if (!playerHasGoldKey(player)) {
                npc.setDialogue(new String[]{
                    "[IDLE]You carry the Glacial Blade, yet the dungeon seal still demands the Golden Key.",
                    "[IDLE]Visit the Forest Spirit in Grove 1 if you misplaced your Golden Key."
                });
            } else {
                npc.setDialogue(new String[]{
                    "[IDLE]You hold the Glacial Blade and the Golden Key.",
                    "[IDLE]Head to the Dark Dungeon gate northwest and bring home the cure!"
                });
            }
            return;
        }

        npc.setDialogue(new String[]{
            "[IDLE]Go save your village. The Dark Dungeon awaits."
        });
    }

    private void handleFisherman(Npc npc, Entity npcEntity, Entity player) {
        if (currentStage < 15) {
            npc.setDialogue(new String[]{
                "[IDLE]Watch your step by the frozen lake, traveler.",
                "[IDLE]Speak with the Blacksmith up north on Ice 3 if you seek stronger steel."
            });
            return;
        }

        Inventory inv = player != null ? Inventory.MAPPER.get(player) : null;

        if (currentStage == 15) {
            if (inv != null && inv.getItemCount(Item.Type.HEIRLOOM_FISHING_ROD) > 0) {
                npc.setDialogue(new String[]{
                    "[IDLE]Wait, is that my Heirloom Fishing Rod? You already found it!",
                    "[IDLE]Speak with me again to hand it over for the Sacred Spring Water."
                });
                fishingRodSpawned = true;
                setStage(17);
                showFloating("[GOLD]Fishing Rod already found! Speak with the Fisherman![]");
                return;
            }
            npc.setDialogue(new String[]{
                "[IDLE]Sacred Spring Water? I can trade it, but a blizzard stole my Heirloom Fishing Rod.",
                "[IDLE]Without it, I cannot feed my family this winter.",
                "[IDLE]The wind carried it onto the snow northeast of this frozen lake. Please find it!"
            });
            ensureUnclaimedFishingRod(npcEntity, player);
            setStage(16);
            showFloating("[YELLOW]Find the Heirloom Fishing Rod northeast of the lake![]");
            return;
        }

        if (currentStage == 16) {
            if (inv != null && inv.getItemCount(Item.Type.HEIRLOOM_FISHING_ROD) > 0) {
                setStage(17);
                npc.setDialogue(new String[]{
                    "[IDLE]You found my Heirloom Fishing Rod! Speak with me again to trade for the Sacred Spring Water."
                });
                return;
            }
            npc.setDialogue(new String[]{
                "[IDLE]Have you spotted my Heirloom Fishing Rod yet?",
                "[IDLE]Search the open snow northeast of the frozen lake right here on Ice 2."
            });
            ensureUnclaimedFishingRod(npcEntity, player);
            return;
        }

        if (currentStage == 17) {
            boolean hasRod = inv != null && inv.getItemCount(Item.Type.HEIRLOOM_FISHING_ROD) > 0;
            if (!hasRod) {
                npc.setDialogue(new String[]{
                    "[IDLE]Looks like you do not have my rod on you yet.",
                    "[IDLE]Check the snow northeast of the frozen lake and bring it back here."
                });
                ensureUnclaimedFishingRod(npcEntity, player);
                return;
            }

            inv.removeItem(Item.Type.HEIRLOOM_FISHING_ROD, 1);
            if (viewModel != null) {
                viewModel.updateInventory(inv);
            }
            setStage(18);
            ensureUnclaimedSacredWater(npcEntity, player);

            npc.setDialogue(new String[]{
                "[IDLE]My Heirloom Fishing Rod! You saved my family through this winter.",
                "[IDLE]As promised, I set the Sacred Spring Water right beside me. Pick it up!",
                "[IDLE]Then return to Ice 1 and defeat the Snow Sprite in the southwest for its Frozen Heart."
            });
            showFloating("[GOLD]Pick up the Sacred Spring Water beside the Fisherman![]");
            return;
        }

        if (currentStage == 18 && !hasSacredSpringWater) {
            npc.setDialogue(new String[]{
                "[IDLE]Do not forget the Sacred Spring Water waiting beside me.",
                "[IDLE]Pick it up first, then defeat the Snow Sprite on Ice 1 for the Frozen Heart."
            });
            ensureUnclaimedSacredWater(npcEntity, player);
            return;
        }

        // Optional Magic Wand gift after helping the Fisherman and taking Sacred Spring Water
        CombatState cs = player != null ? CombatState.MAPPER.get(player) : null;
        boolean ownsWand = cs != null && cs.getUnlockedWeapons().contains(Weapon.MAGIC_WAND);
        if (currentStage >= 18 && hasSacredSpringWater && !ownsWand) {
            wandRewardOffered = true;
            ensureUnclaimedMagicWand(npcEntity, player);
            npc.setDialogue(new String[]{
                "[IDLE]Thank you again for saving my family! I once netted a Magic Wand from the ice lake.",
                "[IDLE]Press E beside me northwest to claim the Magic Wand if you want ranged spells.",
                "[IDLE]Press V to switch weapons and Space to cast homing fireballs."
            });
            showFloating("[CYAN]Optional Magic Wand left beside the Fisherman (press E)![]");
            return;
        }

        npc.setDialogue(new String[]{
            "[IDLE]Thank you for saving my family. May the Glacial Blade and that Magic Wand serve you well!"
        });
    }

    private void handleFighterWhite(Npc npc, Entity npcEntity, Entity player) {
        if (currentStage < 13) {
            npc.setDialogue(new String[]{
                "[IDLE]I train rangers who brave the cold northern trails.",
                "[IDLE]Earn the Village Chief's blessing to enter Ice Land, then come speak with me."
            });
            return;
        }

        CombatState cs = player != null ? CombatState.MAPPER.get(player) : null;
        boolean ownsBow = cs != null && cs.getUnlockedWeapons().contains(Weapon.BOW);
        if (!ownsBow) {
            bowTrainingOffered = true;
            ensureUnclaimedBow(npcEntity, player);
            npc.setDialogue(new String[]{
                "[IDLE]Welcome to Ice Land! The Snow Sprite and dungeon guards hit hard up close.",
                "[IDLE]I set my spare Bow on the snow southeast of me. Press E beside it to claim it.",
                "[IDLE]Press V to switch between weapons and Space to loose arrows."
            });
            showFloating("[CYAN]Optional Bow set beside Fighter White (press E)![]");
            return;
        }

        npc.setDialogue(new String[]{
            "[IDLE]Good form! Press V anytime to switch between melee and your Bow.",
            "[IDLE]Head north across Ice 2 to the Blacksmith on Ice 3 when you are ready."
        });
    }

    private void showFloating(String text) {
        if (viewModel == null || player == null) return;
        Transform transform = Transform.MAPPER.get(player);
        if (transform != null) {
            viewModel.showFloatingText(text,
                transform.getPosition().x,
                transform.getPosition().y + 1f);
        }
    }
}
