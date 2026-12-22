package io.github.com.group31.save;

import java.util.List;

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
    public int playerKeys;
    public int playerGoldKeys;
    public int playerSilverKeys;
    public int playerSoothingHerbs;
    public int playerJungleMapKeys;
    public int questStage;
    public int slimesDefeated;
    public List<String> unlockedWeapons;
    public int currentWeaponIndex;

    public transient boolean hasValidPosition;
    public transient boolean hasValidMap;

    public SaveData() {
        // Default constructor
    }
}
