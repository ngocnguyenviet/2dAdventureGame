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
    private TiledAshleyConfigurator configurator;
    private int frostOreCount = 0;
    private boolean hasSacredSpringWater = false;
    private boolean hasFrozenHeart = false;
    private boolean fishingRodSpawned = false;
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
    public void setHasSacredSpringWater(boolean hasSacredSpringWater) { this.hasSacredSpringWater = hasSacredSpringWater; }
    public boolean isHasFrozenHeart() { return hasFrozenHeart; }
    public void setHasFrozenHeart(boolean hasFrozenHeart) { this.hasFrozenHeart = hasFrozenHeart; }
    public boolean isFishingRodSpawned() { return fishingRodSpawned; }
    public void setFishingRodSpawned(boolean fishingRodSpawned) { this.fishingRodSpawned = fishingRodSpawned; }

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
        this.frostOreCount = 0;
        this.hasSacredSpringWater = false;
        this.hasFrozenHeart = false;
        this.fishingRodSpawned = false;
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
        } else {
            this.frostOreCount = clampedOres;
        }

        this.hasSacredSpringWater = hasSacredSpringWater;
        this.hasFrozenHeart = hasFrozenHeart;
        this.fishingRodSpawned = fishingRodSpawned;
        this.currentStage = clampedStage;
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
        if (currentStage == 18) return "Find the Frozen Heart";
        if (currentStage == 19) return "All Materials Gathered";
        if (currentStage == 20) return "The Glacial Blade";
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
            case 13 -> "Find the Legendary Blacksmith in the frozen highlands (ice_map3).";
            case 14 -> "Mine 5 Frost-Iron Ore blocks at the Northern Quarry (near the dungeon gate) (collected: " + frostOreCount + "/5).";
            case 15 -> "Help the Fisherman to obtain the Sacred Spring Water.";
            case 16 -> "Find the Heirloom Fishing Rod hidden somewhere on the map!";
            case 17 -> "Return the Fishing Rod to the Fisherman.";
            case 18 -> "Find the Frozen Heart near where the Snow Sprite rests.";
            case 19 -> "Return to the Blacksmith — you have all the materials!";
            case 20 -> "The Glacial Blade is forged! Head to the Dark Dungeon.";
            default -> "No active quest.";
        };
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
            }
        }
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
            showFloating("[RAINBOW]Got new quest![]");
        }

        // Ice World map transitions: respawn dynamic quest items if needed without duplicating
        if ("ICEMAP2".equalsIgnoreCase(mapName) && configurator != null) {
            if (currentStage == 16) {
                Inventory inv = player != null ? Inventory.MAPPER.get(player) : null;
                boolean hasRod = inv != null && inv.getItemCount(Item.Type.HEIRLOOM_FISHING_ROD) > 0;
                if (!hasRod && !configurator.hasItemOfType(Item.Type.HEIRLOOM_FISHING_ROD)) {
                    Entity fisherman = configurator.findNpcByName("fisher_man");
                    if (fisherman != null) {
                        Transform npcT = Transform.MAPPER.get(fisherman);
                        if (npcT != null) {
                            configurator.spawnFishingRod(
                                npcT.getPosition().x + 4.5f,
                                npcT.getPosition().y - 3f
                            );
                            fishingRodSpawned = true;
                        }
                    }
                }
            }
        } else if ("ICEMAP1".equalsIgnoreCase(mapName) && configurator != null) {
            if (currentStage == 18 && !hasFrozenHeart) {
                Inventory inv = player != null ? Inventory.MAPPER.get(player) : null;
                boolean carriesHeart = inv != null && inv.getItemCount(Item.Type.FROZEN_HEART) > 0;
                if (!carriesHeart && !configurator.hasItemOfType(Item.Type.FROZEN_HEART)) {
                    Entity snowSprite = configurator.findEntityByObjectId(33);
                    if (snowSprite != null) {
                        Transform spriteT = Transform.MAPPER.get(snowSprite);
                        if (spriteT != null) {
                            configurator.spawnFrozenHeart(spriteT.getPosition().x + 1f, spriteT.getPosition().y);
                        }
                    } else {
                        configurator.spawnFrozenHeart(12f + 1f, 18f);
                    }
                }
            }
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
                if (currentStage == 9) {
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
            } else if ("ICEMAP2".equalsIgnoreCase(mapName)) {
                if (currentStage == 18 && !hasSacredSpringWater) {
                    Entity fisherman = configurator.findNpcByName("fisher_man");
                    ensureUnclaimedSacredWater(fisherman, player);
                }
            } else if ("ICEMAP3".equalsIgnoreCase(mapName)) {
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
        if (configurator == null || spiritEntity == null || player == null || currentStage != 9) {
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

    private void ensureUnclaimedSacredWater(Entity fishermanEntity, Entity player) {
        if (configurator == null || fishermanEntity == null || player == null || hasSacredSpringWater) {
            return;
        }
        Inventory inv = Inventory.MAPPER.get(player);
        boolean hasWater = inv != null && inv.getItemCount(Item.Type.SACRED_SPRING_WATER) > 0;
        if (!hasWater && !configurator.hasItemOfType(Item.Type.SACRED_SPRING_WATER)) {
            Transform npcT = Transform.MAPPER.get(fishermanEntity);
            if (npcT != null) {
                configurator.spawnSacredSpringWater(npcT.getPosition().x + 0.5f, npcT.getPosition().y);
            }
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

        float bladeX = npcT.getPosition().x - 1f;
        float bladeY = npcT.getPosition().y;
        if (!ownsSword && !configurator.hasNpcNamedNear(Item.Type.WEAPON_SWORD.name(), bladeX, bladeY, 0.75f)) {
            configurator.spawnSword(bladeX, bladeY);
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
        if (currentStage == 18 && !hasFrozenHeart && configurator != null
            && !configurator.hasItemOfType(Item.Type.FROZEN_HEART)) {
            configurator.spawnFrozenHeart(x, y);
            showFloating("[RAINBOW]The Snow Sprite dropped the Frozen Heart![]");
        }
    }

    public void checkFrostOrePickup(Entity player) {
        this.player = player;
        if (currentStage == 14) {
            frostOreCount = Math.min(REQUIRED_FROST_ORE, frostOreCount + 1);
            updateQuestHUD();
            showFloating("[RAINBOW]Frost-Iron Ore: " + frostOreCount + "/5[]");
            if (frostOreCount >= REQUIRED_FROST_ORE) {
                setStage(15);
                showFloating("[RAINBOW]Ores collected![]");
            }
        }
    }

    public void checkFishingRodPickup(Entity player) {
        this.player = player;
        if (currentStage == 16) {
            setStage(17);
            showFloating("[RAINBOW]Found the Fishing Rod![]");
        }
    }

    public void checkSacredWaterPickup(Entity player) {
        this.player = player;
        if (currentStage == 17 || currentStage == 18) {
            hasSacredSpringWater = true;
            if (currentStage == 17) {
                setStage(18);
            }
            showFloating("[RAINBOW]Obtained Sacred Spring Water! Find the Frozen Heart![]");
        }
    }

    public void checkFrozenHeartPickup(Entity player) {
        this.player = player;
        if (currentStage == 18) {
            hasFrozenHeart = true;
            setStage(19);
            showFloating("[RAINBOW]Obtained the Frozen Heart! Return to the Blacksmith![]");
        }
    }

    public void onTalkToNpc(Entity npcEntity, Entity player) {
        this.player = player;
        Npc npc = Npc.MAPPER.get(npcEntity);
        if (npc == null) return;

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
            npc.setDialogue(new String[]{
                "[IDLE]Carry the Golden Key back north to the Village Chief. He is waiting for you."
            });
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
                "[IDLE]Who are you? This is no place for the weak. Come back when you're stronger."
            });
            return;
        }

        if (currentStage == 13) {
            npc.setDialogue(new String[]{
                "[IDLE]Player: Excuse me... are you the Legendary Blacksmith?",
                "[IDLE]Blacksmith: Legendary? Hah, just an old man who likes pounding iron.",
                "[IDLE]Blacksmith: A human brat managed to withstand the cold to get here...",
                "[IDLE]Blacksmith: What do you want?",
                "[IDLE]Player: I need a weapon strong enough to break the seal...",
                "[IDLE]Player: ...and defeat the monsters in the Dark Dungeon to save my village!",
                "[IDLE]Blacksmith: With that piece of rusty junk?",
                "[IDLE]Blacksmith: Fine, I can forge a masterpiece for you.",
                "[IDLE]Blacksmith: But my forge has run completely dry of rare materials.",
                "[IDLE]Blacksmith: If you want a powerful weapon, you'll have to find the materials yourself!",
                "[IDLE]Blacksmith: First, mine 5 Frost-Iron Ore blocks at the Northern Quarry.",
                "[IDLE]Blacksmith: The quarry is near the dungeon gate. Go on, find those ores!"
            });
            frostOreCount = 0;
            hasSacredSpringWater = false;
            hasFrozenHeart = false;
            fishingRodSpawned = false;
            setStage(14);
            showFloating("[RAINBOW]Got new quest![]");
            return;
        }

        if (currentStage == 14) {
            npc.setDialogue(new String[]{
                "[IDLE]Blacksmith: Still gathering?",
                "[IDLE]Blacksmith: I need 5 Frost-Iron Ore blocks from the Northern Quarry.",
                "[IDLE]Blacksmith: The quarry is near the dungeon gate.",
                "[IDLE]Blacksmith: You have collected: " + frostOreCount + "/5."
            });
            return;
        }

        if (currentStage == 15 || currentStage == 16 || currentStage == 17) {
            npc.setDialogue(new String[]{
                "[IDLE]Blacksmith: Have you met the Fisherman yet?",
                "[IDLE]Blacksmith: He should be near the frozen lake.",
                "[IDLE]Blacksmith: Go help him to obtain the Sacred Spring Water."
            });
            return;
        }

        if (currentStage == 18) {
            npc.setDialogue(new String[]{
                "[IDLE]Blacksmith: Almost there. You have the ore and the water.",
                "[IDLE]Blacksmith: Now you need to find the Frozen Heart...",
                "[IDLE]Blacksmith: ...near where the Snow Sprite rests."
            });
            return;
        }

        if (currentStage == 19) {
            npc.setDialogue(new String[]{
                "[IDLE]Blacksmith: You actually found everything? I'm genuinely impressed.",
                "[IDLE]Blacksmith: Stand back... this will take a moment.",
                "[IDLE]Blacksmith: The forge hasn't burned this hot in decades.",
                "[IDLE]Blacksmith: Here it is — the Glacial Blade.",
                "[IDLE]Blacksmith: Forged from Frost-Iron and quenched in Sacred Spring Water.",
                "[IDLE]Blacksmith: The Frozen Heart is sealed within its core.",
                "[IDLE]Blacksmith: This weapon carries the fury of the blizzard...",
                "[IDLE]Blacksmith: ...and the purity of sacred waters. No seal can withstand its edge.",
                "[IDLE]Blacksmith: With this blade, the Dark Dungeon's seal will crumble.",
                "[IDLE]Blacksmith: Go, young warrior — the fate of your village rests with you!"
            });

            Inventory inv = Inventory.MAPPER.get(player);
            Experience xp = Experience.MAPPER.get(player);
            if (inv != null) {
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
                showFloating("[RAINBOW]+200 XP! The Glacial Blade is yours![]");
            }

            setStage(20);
            // Spawn the forged Glacial Blade (WEAPON_SWORD), not a rusty sword, without duplicating
            ensureUnclaimedGlacialBlade(npcEntity, player);
            return;
        }

        if (currentStage == 20) {
            npc.setDialogue(new String[]{
                "[IDLE]Blacksmith: You carry the Glacial Blade now.",
                "[IDLE]Blacksmith: The Dark Dungeon awaits.",
                "[IDLE]Blacksmith: Trust in your strength, young warrior.",
                "[IDLE]Blacksmith: And trust in that blade — it will not fail you."
            });
            ensureUnclaimedGlacialBlade(npcEntity, player);
            return;
        }

        npc.setDialogue(new String[]{
            "[IDLE]Blacksmith: Go. Your village needs you. Don't keep them waiting."
        });
    }

    private void handleFisherman(Npc npc, Entity npcEntity, Entity player) {
        if (currentStage < 15) {
            npc.setDialogue(new String[]{
                "[IDLE]Fisherman: Hmm? You don't look like you're from around here, kid.",
                "[IDLE]Fisherman: Be careful out here — blizzards come without warning in these parts."
            });
            return;
        }

        if (currentStage == 15) {
            npc.setDialogue(new String[]{
                "[IDLE]Player: Hello, sir.",
                "[IDLE]Player: I heard you possess the Sacred Spring Water.",
                "[IDLE]Player: Is there anything I can trade to get it?",
                "[IDLE]Fisherman: Sacred spring water? I have it.",
                "[IDLE]Fisherman: But I'm in no mood to worry about that now.",
                "[IDLE]Fisherman: A massive blizzard just swept by...",
                "[IDLE]Fisherman: ...and blew away my Heirloom Fishing Rod.",
                "[IDLE]Fisherman: Without it, I can't catch fish to feed my family through this winter...",
                "[IDLE]Player: Don't worry, sir.",
                "[IDLE]Player: I will definitely find your fishing rod for you!",
                "[IDLE]Fisherman: Please hurry... My children are going hungry.",
                "[IDLE]Fisherman: The rod should be somewhere nearby...",
                "[IDLE]Fisherman: ...maybe caught on something in the wind..."
            });

            if (!fishingRodSpawned && configurator != null && !configurator.hasItemOfType(Item.Type.HEIRLOOM_FISHING_ROD)) {
                Transform npcT = Transform.MAPPER.get(npcEntity);
                if (npcT != null) {
                    configurator.spawnFishingRod(
                        npcT.getPosition().x + 4.5f,
                        npcT.getPosition().y - 3f
                    );
                    fishingRodSpawned = true;
                }
            }
            setStage(16);
            showFloating("[RAINBOW]Got new quest![]");
            return;
        }

        if (currentStage == 16) {
            npc.setDialogue(new String[]{
                "[IDLE]Fisherman: Have you found my rod yet? Please hurry...",
                "[IDLE]Fisherman: My children haven't eaten since yesterday.",
                "[IDLE]Fisherman: That rod is the only thing keeping us alive through this winter."
            });
            return;
        }

        if (currentStage == 17) {
            npc.setDialogue(new String[]{
                "[IDLE]Player: Here is your fishing rod, sir!",
                "[IDLE]Fisherman: Oh, it really is! My precious rod...",
                "[IDLE]Fisherman: Thank you so much, kind young man.",
                "[IDLE]Fisherman: I am a man of my word.",
                "[IDLE]Fisherman: Here — take the Sacred Spring Water as promised.",
                "[IDLE]Fisherman: Wish you the best of luck on your journey.",
                "[IDLE]Fisherman: May the winds be kind to you!"
            });

            Transform playerT = Transform.MAPPER.get(player);
            if (playerT != null && configurator != null && !configurator.hasItemOfType(Item.Type.SACRED_SPRING_WATER)) {
                configurator.spawnSacredSpringWater(
                    playerT.getPosition().x + 0.5f,
                    playerT.getPosition().y
                );
            }

            Inventory inv = Inventory.MAPPER.get(player);
            if (inv != null) {
                inv.removeItem(Item.Type.HEIRLOOM_FISHING_ROD, 1);
                if (viewModel != null) {
                    viewModel.updateInventory(inv);
                }
            }

            setStage(18);
            showFloating("[RAINBOW]Got new quest![]");
            return;
        }

        npc.setDialogue(new String[]{
            "[IDLE]Fisherman: You've done so much for this family... I can't thank you enough.",
            "[IDLE]Fisherman: Godspeed, young hero. May your blade never dull."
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
