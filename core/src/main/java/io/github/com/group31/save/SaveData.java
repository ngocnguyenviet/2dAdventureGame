package io.github.com.group31.save;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SaveData {
    public float playerX;
    public float playerY;
    public float playerHp;
    public float playerMaxHp;
    public float playerXp;
    public int playerLevel;
    public String mapName;
    public int playerPotions;
    public int playerCoins;
    public int playerSilverCoins;
    public int playerKeys;
    public int playerGoldKeys;
    public int playerSilverKeys;
    public int playerSoothingHerbs;
    public int playerJungleMapKeys;
    public int playerSilverCups;
    public int playerHeartContainers;
    public int playerLaurelLeaves;
    public int dungeonProgress;
    public int playerMagicShards;
    public int playerFrostOres;
    public int playerFishingRods;
    public int playerSacredWaters;
    public int playerFrozenHearts;
    public int questStage;
    public int slimesDefeated;
    public int villageInvestigationStage;
    public List<String> unlockedWeapons;
    public int currentWeaponIndex;
    public Map<String, Long> respawnTimes = new HashMap<>();

    // Ancient Forest trial tracking fields
    public int scarecrowHits1;
    public int scarecrowHits2;
    public int scarecrowHits3;
    public boolean scarecrowSolved;
    public boolean forestCoinCollected;
    public boolean forestCupCollected;
    public boolean forestKeyCollected;
    public boolean legacyCoinRelicEligible;

    // Ice World quest tracking fields
    public int frostOreCount;
    public boolean hasSacredSpringWater;
    public boolean hasFrozenHeart;
    public boolean fishingRodSpawned;
    public boolean snowSpriteDefeated;
    public boolean bowTrainingOffered;
    public boolean wandRewardOffered;

    public transient boolean hasValidPosition;
    public transient boolean hasValidMap;
    public transient boolean hasVillageInvestigationStage;
    public transient boolean hasForestTrialState;

    public SaveData() {
        // Default constructor
    }
}
