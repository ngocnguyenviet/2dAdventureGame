package io.github.com.group31.quest;

import com.badlogic.ashley.core.Entity;
import io.github.com.group31.combat.Weapon;
import io.github.com.group31.component.CombatState;
import io.github.com.group31.component.Experience;
import io.github.com.group31.component.Inventory;
import io.github.com.group31.component.Item;
import io.github.com.group31.component.Npc;
import io.github.com.group31.component.Transform;
import io.github.com.group31.tiled.TiledAshleyConfigurator;
import io.github.com.group31.ui.model.GameViewModel;

public class QuestManager {
    public static final QuestManager INSTANCE = new QuestManager();
    public static final int MAX_STAGE = 20;
    public static final int REQUIRED_SLIMES = 4;
    public static final int REQUIRED_FROST_ORE = 5;

    private int currentStage = 0;
    private GameViewModel viewModel;
    private Entity player;
    private int slimesDefeated = 0;
    private TiledAshleyConfigurator configurator;
    private int frostOreCount = 0;
    private boolean hasSacredSpringWater = false;
    private boolean hasFrozenHeart = false;
    private boolean fishingRodSpawned = false;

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

    public void setStage(int stage) {
        this.currentStage = Math.max(0, Math.min(stage, MAX_STAGE));
        updateQuestHUD();
    }

    /**
     * Resets all quest progression, partial counters, and ice-world flags for a fresh New Game.
     */
    public void reset() {
        this.currentStage = 0;
        this.slimesDefeated = 0;
        this.frostOreCount = 0;
        this.hasSacredSpringWater = false;
        this.hasFrozenHeart = false;
        this.fishingRodSpawned = false;
        this.player = null;
        updateQuestHUD();
    }

    /**
     * Restores saved quest stage and partial slime kill counter safely (preserving ice flags as defaults).
     */
    public void restoreState(int stage, int slimesDefeated) {
        restoreState(stage, slimesDefeated, 0, false, false, false);
    }

    /**
     * Restores full saved quest stage, partial counters, and ice-world quest flags safely.
     */
    public void restoreState(int stage, int slimesDefeated, int frostOreCount,
                             boolean hasSacredSpringWater, boolean hasFrozenHeart,
                             boolean fishingRodSpawned) {
        int clampedStage = Math.max(0, Math.min(stage, MAX_STAGE));
        int clampedSlimes = Math.max(0, Math.min(slimesDefeated, REQUIRED_SLIMES));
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
        updateQuestHUD();
    }

    public void updateQuestHUD() {
        if (viewModel == null) return;
        String title = getQuestTitle();
        String objective = getQuestObjective();
        viewModel.updateQuestInfo(title, objective);
    }

    public String getQuestTitle() {
        if (currentStage == 0) return "Meet the Village Chief";
        if (currentStage == 1) return "Gather Soothing Herbs";
        if (currentStage == 2) return "Meet the Hunter";
        if (currentStage == 3) return "Defeat the Slimes";
        if (currentStage == 4) return "Report to the Hunter";
        if (currentStage == 5) return "Pick up the Rusty Sword";
        if (currentStage == 6) return "Enter the Ancient Forest";
        if (currentStage == 7) return "Secrets of the Forest";
        if (currentStage == 8) return "The Three Relics";
        if (currentStage == 9) return "The Golden Key";
        if (currentStage == 10) return "Report to the Chief";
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
            case 0 -> "Go meet the Village Chief to receive instructions.";
            case 1 -> {
                int count = 0;
                if (player != null) {
                    Inventory inv = Inventory.MAPPER.get(player);
                    if (inv != null) {
                        count = inv.getItemCount(Item.Type.SOOTHING_HERB);
                    }
                }
                yield "Gather 5 Soothing Herbs (Gathered: " + count + "/5).";
            }
            case 2 -> "Go to the cabin at the edge of the village and meet the Hunter.";
            case 3 -> "Defeat 4 Slimes in the village (Defeated: " + slimesDefeated + "/4).";
            case 4 -> "Go back and report to the Hunter.";
            case 5 -> "Pick up the rusty sword near the Hunter.";
            case 6 -> "Enter the Ancient Forest to investigate its secrets.";
            case 7 -> "Meet the Forest Spirit to talk.";
            case 8 -> {
                int count = 0;
                if (player != null) {
                    Inventory inv = Inventory.MAPPER.get(player);
                    if (inv != null) {
                        if (inv.getItemCount(Item.Type.COIN) >= 1) count++;
                        if (inv.getItemCount(Item.Type.SILVER_CUP) >= 1) count++;
                        if (inv.getItemCount(Item.Type.SILVER_KEY) >= 1) count++;
                    }
                }
                yield "Find all 3 objects: coin, silver cup, and silver key (collected: " + count + "/3).";
            }
            case 9 -> "Pick up the golden key to the right of the Forest Spirit.";
            case 10 -> "Return to the Village Chief to report and receive further instructions.";
            case 11 -> "Pick up the Magic Shard next to the Chief.";
            case 12 -> "Enter the Ice Land through the northern portal.";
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

    public void checkWeaponPickup(Entity player) {
        this.player = player;
        if (currentStage == 5 && player != null) {
            CombatState cs = CombatState.MAPPER.get(player);
            if (cs != null && cs.getUnlockedWeapons().contains(Weapon.RUSTY_SWORD)) {
                setStage(6);
                showFloating("[RAINBOW]Got new quest![]");
            }
        }
    }

    public void checkMapEnter(String mapName, Entity player) {
        this.player = player;
        if (currentStage == 6 && "JUNGLEMAP1".equalsIgnoreCase(mapName)) {
            setStage(7);
            showFloating("[RAINBOW]Got new quest![]");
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
     * stage-5 exact rusty sword check, stage-11 pre-owned magic shard recovery,
     * map entry transitions, unclaimed dynamic reward recovery without duplication,
     * and HUD refresh.
     */
    public void onEnterMap(String mapName, Entity player) {
        this.player = player;
        checkWeaponPickup(player);
        checkMagicShardPickup(player);
        checkMapEnter(mapName, player);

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
            } else if ("JUNGLEMAP1".equalsIgnoreCase(mapName)) {
                if (currentStage == 9) {
                    Entity spiritEntity = configurator.findNpcByName("Forest_Spirit");
                    ensureUnclaimedGoldKey(spiritEntity, player);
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

    public void checkPotionPickup(Entity player) {
        // Potion pickup is not a quest stage in the native campaign; kept for compatibility.
    }

    public void checkGoldKeyPickup(Entity player) {
        this.player = player;
        if (currentStage == 9) {
            setStage(10);
            showFloating("[RAINBOW]Got new quest![]");
        }
    }

    public void checkHerbPickup(Entity player) {
        this.player = player;
        if (currentStage == 1) {
            updateQuestHUD();
            Inventory inv = Inventory.MAPPER.get(player);
            if (inv != null && inv.getItemCount(Item.Type.SOOTHING_HERB) >= 5) {
                showFloating("[RAINBOW]Got 5 herbs![]");
            }
        }
    }

    public void onSlimeDefeated() {
        if (currentStage == 3) {
            slimesDefeated++;
            updateQuestHUD();
            showFloating("[RAINBOW]Slime: " + slimesDefeated + "/4[]");
            if (slimesDefeated >= REQUIRED_SLIMES) {
                setStage(4);
                showFloating("[RAINBOW]Defeated 4 Slimes![]");
            }
        }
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
                "[IDLE]Ah, you're finally here... Look at them, this strange disease is consuming our village day by day.",
                "[IDLE]The only antidote lies deep within the Dark Dungeon, but that place has been sealed away for centuries.",
                "[IDLE]Before you leave, there is a small favor I must ask.",
                "[IDLE]Please help me gather 5 Soothing Herbs from the south so I can brew some medicine to help the sick hold on."
            });
            setStage(1);
            showFloating("[RAINBOW]Got new quest![]");
        } else if (currentStage == 1) {
            Inventory inv = Inventory.MAPPER.get(player);
            int herbCount = inv != null ? inv.getItemCount(Item.Type.SOOTHING_HERB) : 0;
            if (herbCount >= 5) {
                npc.setDialogue(new String[]{
                    "[IDLE]Excellent, this will buy everyone a few more days. Now, to enter the Ancient Forest without getting lost, you will need a map.",
                    "[IDLE]Head to the cabin at the edge of the village and meet the Hunter. I've already asked him to prepare a Parchment Map for you."
                });
                if (inv != null) {
                    inv.removeItem(Item.Type.SOOTHING_HERB, 5);
                }
                setStage(2);
                if (viewModel != null && inv != null) {
                    viewModel.updateInventory(inv);
                }
                showFloating("[RAINBOW]Got new quest![]");
            } else {
                npc.setDialogue(new String[]{
                    "[IDLE]Before you leave, there is a small favor I must ask.",
                    "[IDLE]Please help me gather 5 Soothing Herbs from the south so I can brew some medicine to help the sick hold on."
                });
            }
        } else if (currentStage == 2) {
            npc.setDialogue(new String[]{
                "[IDLE]Head to the cabin at the edge of the village and meet the Hunter. I've already asked him to prepare a Parchment Map for you."
            });
        } else if (currentStage == 3) {
            npc.setDialogue(new String[]{
                "[IDLE]Help the Hunter by defeating the slimes in the forest so he can trust your strength."
            });
        } else if (currentStage == 4 || currentStage == 5) {
            npc.setDialogue(new String[]{
                "[IDLE]Now that you have the map, prepare yourself and enter the Ancient Forest to investigate its secrets."
            });
        } else if (currentStage == 6) {
            npc.setDialogue(new String[]{
                "[IDLE]Enter the forest to investigate its secrets."
            });
        } else if (currentStage == 7) {
            npc.setDialogue(new String[]{
                "[IDLE]Find and meet the Forest Spirit in the forest."
            });
        } else if (currentStage == 8) {
            npc.setDialogue(new String[]{
                "[IDLE]Find all 3 relics following the instructions of the 3 stone tablets."
            });
        } else if (currentStage == 9) {
            npc.setDialogue(new String[]{
                "[IDLE]Pick up the Golden Key and bring it back here."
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
                "[IDLE]Hello! I am the Hunter. Is there something you need?"
            });
        } else if (currentStage == 2) {
            npc.setDialogue(new String[]{
                "[IDLE]The Chief told me about your plan. You intend to venture into the Ancient Forest all by yourself?",
                "[IDLE]That place has become treacherous lately. One careless mistake, and it'll cost you your life.",
                "[IDLE]Here is your map. However, you must first destroy some slimes in the forest to prove your strength"
            });
            slimesDefeated = 0;
            setStage(3);
            showFloating("[RAINBOW]Got new quest![]");
        } else if (currentStage == 3) {
            npc.setDialogue(new String[]{
                "[IDLE]Here is your map. However, you must first destroy some slimes in the forest to prove your strength (Defeated: " + slimesDefeated + "/4)."
            });
        } else if (currentStage == 4) {
            npc.setDialogue(new String[]{
                "[IDLE]Not bad. But look at you, going into battle empty-handed like that? You'll become wolf bait before you even reach the forest edge",
                "[IDLE]This is a rusty sword I used in my youth. It’s old, but it still gets the job done. Take it, along with these wound ointments.",
                "[IDLE]Keep your wits about you, young man."
            });

            // Give wound ointments (represented by 2 health potions)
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
        } else {
            npc.setDialogue(new String[]{
                "[IDLE]Keep your wits about you, young man."
            });
        }
    }

    private void handleForestSpirit(Npc npc, Entity npcEntity, Entity player) {
        if (currentStage == 7) {
            npc.setDialogue(new String[]{
                "[IDLE]Halt, mortal... This forest does not welcome the weak and shallow-minded. You come seeking the guardian relics, do you not?",
                "[IDLE]Hahaha! Pleading holds no value here. If you wish to claim the Key, the Chalice, and the Coin, you must overcome three trials representing the three virtues of a hero: Courage, Wisdom, and Character.",
                "[IDLE]Venture deeper inside, the mist shall guide your way."
            });
            setStage(8);
        } else if (currentStage == 8) {
            Inventory inv = Inventory.MAPPER.get(player);
            boolean hasCoin = inv != null && inv.getItemCount(Item.Type.COIN) >= 1;
            boolean hasCup = inv != null && inv.getItemCount(Item.Type.SILVER_CUP) >= 1;
            boolean hasKey = inv != null && inv.getItemCount(Item.Type.SILVER_KEY) >= 1;

            if (hasCoin && hasCup && hasKey) {
                npc.setDialogue(new String[]{
                    "[IDLE]Impressive, human youth. You possess the Courage to endure, the Wisdom to see through, and the Character to choose wisely. You have gathered all three relics."
                });
                if (inv != null) {
                    inv.removeItem(Item.Type.COIN, 1);
                    inv.removeItem(Item.Type.SILVER_CUP, 1);
                    inv.removeItem(Item.Type.SILVER_KEY, 1);
                }
                setStage(9);
                ensureUnclaimedGoldKey(npcEntity, player);
                if (viewModel != null && inv != null) {
                    viewModel.updateInventory(inv);
                }
                showFloating("[RAINBOW]Got new quest![]");
            } else {
                int count = 0;
                if (hasCoin) count++;
                if (hasCup) count++;
                if (hasKey) count++;
                npc.setDialogue(new String[]{
                    "[IDLE]You have gathered " + count + "/3 relics.",
                    "[IDLE]Go search the forest for the remaining relics to prove your worth."
                });
            }
        } else if (currentStage == 9) {
            npc.setDialogue(new String[]{
                "[IDLE]Take the Golden Key on the right and return to the village chief."
            });
            ensureUnclaimedGoldKey(npcEntity, player);
        } else {
            npc.setDialogue(new String[]{
                "[IDLE]Return to your village chief. He is waiting for you."
            });
        }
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
