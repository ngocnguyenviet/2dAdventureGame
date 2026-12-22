package io.github.com.group31.save;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import io.github.com.group31.asset.MapAsset;
import io.github.com.group31.combat.Weapon;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Desktop-focused save persistence with strict JSON AST validation (no reflective class
 * deserialization), bounded numeric sanitization, unique owned temp siblings under
 * {@code save.json.*}, atomic replacement, and preservation of malformed bytes before replacement.
 * Supports full native NamPhong campaign state (stages 0-20, all items, ice quest flags,
 * exact 64-bit respawnTimes including {@code Long.MAX_VALUE}, and legacy LibGDX minimal JSON).
 */
public class SaveService {
    public static final String SAVE_FILE = "save.json";
    public static final MapAsset DEFAULT_MAP = MapAsset.VILLAGE;
    public static final float DEFAULT_MAX_HP = 20f;
    public static final float MIN_PLAYER_HP = 1f;
    public static final float MAX_PLAYER_HP = 200f;
    public static final int MAX_PLAYER_LEVEL = 999;
    public static final float MAX_PLAYER_XP = MAX_PLAYER_LEVEL * 100f;
    public static final int MAX_ITEM_COUNT = 999_999;
    public static final int MAX_QUEST_STAGE = 20;
    public static final int MAX_SLIMES_DEFEATED = 4;
    public static final int MAX_VILLAGE_INVESTIGATION_STAGE = 5;
    public static final int MAX_FROST_ORE_COUNT = 5;
    public static final int MAX_RESPAWN_ENTRIES = 10_000;
    public static final int MAX_RESPAWN_KEY_LENGTH = 128;

    private static final double MAX_EXACT_DOUBLE_LONG = 9_007_199_254_740_992.0; // 2^53
    private static final String TAG = "SaveService";
    private static final Set<String> KNOWN_KEYS = Set.of(
        "playerX", "playerY", "playerHp", "playerMaxHp", "playerXp", "playerLevel",
        "mapName", "playerPotions", "playerCoins", "playerSilverCoins", "playerKeys", "playerGoldKeys",
        "playerSilverKeys", "playerSoothingHerbs", "playerJungleMapKeys",
        "playerSilverCups", "playerHeartContainers", "playerLaurelLeaves", "playerMagicShards",
        "playerFrostOres", "playerFishingRods", "playerSacredWaters", "playerFrozenHearts",
        "questStage", "dungeonProgress", "slimesDefeated", "villageInvestigationStage", "unlockedWeapons", "currentWeaponIndex",
        "respawnTimes", "frostOreCount", "hasSacredSpringWater", "hasFrozenHeart", "fishingRodSpawned",
        "snowSpriteDefeated", "bowTrainingOffered", "wandRewardOffered",
        "scarecrowHits1", "scarecrowHits2", "scarecrowHits3", "scarecrowSolved",
        "forestCoinCollected", "forestCupCollected", "forestKeyCollected", "legacyCoinRelicEligible"
    );

    private final Path explicitPath;

    public SaveService() {
        this.explicitPath = null;
    }

    public SaveService(Path savePath) {
        this.explicitPath = savePath;
    }

    public Path getSavePath() {
        if (explicitPath != null) {
            return explicitPath;
        }
        if (Gdx.files != null) {
            return Gdx.files.local(SAVE_FILE).file().toPath();
        }
        return Path.of(SAVE_FILE);
    }

    /**
     * Returns true unless the save path is confirmed absent. Inaccessible or non-regular paths
     * stay visible so Continue can report an explicit I/O error instead of silently hiding data.
     */
    public boolean hasSaveFile() {
        return !Files.notExists(getSavePath());
    }

    /**
     * Explicit New Game cleanup. Returns true only if the save path is confirmed absent or was
     * cleanly removed (backing up malformed bytes first). Returns false on any I/O failure.
     */
    public boolean clearSave() {
        Path target = getSavePath();
        PathState state = probePathState(target);
        if (state == PathState.MISSING) {
            return true;
        }
        if (state != PathState.REGULAR_FILE) {
            logError("Cannot clear save: path is not a readable regular file: " + target);
            return false;
        }
        try {
            byte[] existing = Files.readAllBytes(target);
            if (!parseAndValidateBytes(existing).isSuccess()) {
                if (preserveCorruptBytes(target, existing) == null) {
                    logError("Aborting clearSave because malformed save backup could not be written");
                    return false;
                }
            }
            Files.deleteIfExists(target);
            return true;
        } catch (NoSuchFileException e) {
            return true;
        } catch (IOException | SecurityException e) {
            logError("Failed to clear save file: " + e.getMessage());
            return false;
        }
    }

    /**
     * Atomically persists validated living player state to {@code save.json}.
     * Never writes dead or non-finite state, preserves malformed existing bytes before
     * replacement, uses unique owned temp siblings, and leaves prior data untouched on failure.
     */
    public boolean save(SaveData data) {
        if (!isValidLivingData(data)) {
            logError("Refusing to save invalid or non-living SaveData");
            return false;
        }

        SaveData normalized = copyAndNormalize(data);
        String jsonText;
        try {
            jsonText = serialize(normalized);
        } catch (IOException e) {
            logError("Failed to serialize save data: " + e.getMessage());
            return false;
        }
        byte[] newBytes = jsonText.getBytes(StandardCharsets.UTF_8);

        Path target = getSavePath();
        PathState state = probePathState(target);
        if (state == PathState.DIRECTORY || state == PathState.INACCESSIBLE) {
            logError("Cannot save: target path is a directory or inaccessible: " + target);
            return false;
        }

        Path parent = parentDirectoryOf(target);
        if (!Files.exists(parent)) {
            try {
                Files.createDirectories(parent);
            } catch (IOException | SecurityException e) {
                logError("Failed to create save directory: " + e.getMessage());
                return false;
            }
        } else if (!Files.isDirectory(parent)) {
            logError("Save parent path is not a directory: " + parent);
            return false;
        }

        if (state == PathState.REGULAR_FILE) {
            byte[] existingBytes;
            try {
                existingBytes = Files.readAllBytes(target);
            } catch (IOException | SecurityException e) {
                logError("Existing save file is unreadable; aborting overwrite to protect data: " + e.getMessage());
                return false;
            }
            if (!parseAndValidateBytes(existingBytes).isSuccess()) {
                if (preserveCorruptBytes(target, existingBytes) == null) {
                    logError("Could not preserve malformed save bytes; aborting overwrite");
                    return false;
                }
            }
        }

        Path ownedTemp = null;
        try {
            ownedTemp = Files.createTempFile(parent, baseNameOf(target) + ".tmp.", ".part");
            writeBytesWithSync(ownedTemp, newBytes);
            replaceTargetFile(ownedTemp, target);
            ownedTemp = null;
            return true;
        } catch (IOException | SecurityException e) {
            logError("Failed to write save file safely: " + e.getMessage());
            return false;
        } finally {
            deleteQuietly(ownedTemp);
        }
    }

    /**
     * Loads and validates {@code save.json}, returning {@code null} when missing, unreadable,
     * or malformed. Never mutates or deletes the file on failure.
     */
    public SaveData load() {
        LoadResult result = loadResult();
        return result.isSuccess() ? result.getData() : null;
    }

    /**
     * Loads and validates {@code save.json}, distinguishing confirmed absence ({@code MISSING}),
     * I/O or accessibility errors ({@code IO_ERROR}), and corrupt/invalid content ({@code MALFORMED}).
     * Never mutates or deletes the file on failure.
     */
    public LoadResult loadResult() {
        Path path = getSavePath();
        PathState state = probePathState(path);
        if (state == PathState.MISSING) {
            return LoadResult.missing();
        }
        if (state == PathState.DIRECTORY) {
            logError("Save path is a directory: " + path);
            return LoadResult.ioError("Save path is a directory");
        }
        if (state == PathState.INACCESSIBLE) {
            logError("Save path is inaccessible: " + path);
            return LoadResult.ioError("Save path is inaccessible");
        }

        byte[] rawBytes;
        try {
            rawBytes = Files.readAllBytes(path);
        } catch (NoSuchFileException e) {
            return LoadResult.missing();
        } catch (IOException | SecurityException e) {
            logError("Failed to read save file: " + e.getMessage());
            return LoadResult.ioError("Failed to read save file: " + e.getMessage());
        }

        LoadResult result = parseAndValidateBytes(rawBytes);
        if (!result.isSuccess()) {
            logError("Save file validation failed: " + result.getMessage());
        }
        return result;
    }

    public static LoadResult parseAndValidateBytes(byte[] rawBytes) {
        if (rawBytes == null || rawBytes.length == 0) {
            return LoadResult.malformed("Save file is empty");
        }
        return parseAndValidate(new String(rawBytes, StandardCharsets.UTF_8));
    }

    public static LoadResult parseAndValidate(String jsonText) {
        if (jsonText == null || jsonText.isBlank()) {
            return LoadResult.malformed("Save file is blank");
        }

        JsonValue root;
        try {
            root = new JsonReader().parse(jsonText);
        } catch (RuntimeException e) {
            return LoadResult.malformed("Invalid JSON syntax: " + e.getMessage());
        }

        if (root == null || !root.isObject()) {
            return LoadResult.malformed("Save root must be a JSON object");
        }

        int recognizedFields = 0;
        for (JsonValue child = root.child; child != null; child = child.next) {
            if (child.name != null && KNOWN_KEYS.contains(child.name)) {
                recognizedFields++;
            }
        }
        if (recognizedFields == 0) {
            return LoadResult.malformed("No recognized save fields found");
        }

        try {
            SaveData data = new SaveData();
            data.mapName = readOptionalString(root, "mapName");

            Float px = readOptionalFiniteFloat(root, "playerX");
            Float py = readOptionalFiniteFloat(root, "playerY");
            if (px != null && py != null) {
                data.playerX = px;
                data.playerY = py;
                data.hasValidPosition = true;
            }

            Float hp = readOptionalFiniteFloat(root, "playerHp");
            Float maxHp = readOptionalFiniteFloat(root, "playerMaxHp");
            if (maxHp != null && maxHp <= 0f) {
                return LoadResult.malformed("playerMaxHp must be > 0");
            }
            if (hp != null && hp <= 0f) {
                return LoadResult.malformed("playerHp must be > 0");
            }
            data.playerMaxHp = (maxHp != null) ? maxHp : (hp != null && hp > DEFAULT_MAX_HP ? hp : DEFAULT_MAX_HP);
            data.playerHp = (hp != null) ? hp : data.playerMaxHp;

            Float xp = readOptionalFiniteFloat(root, "playerXp");
            Integer level = readOptionalInt(root, "playerLevel");
            data.playerXp = (xp != null) ? xp : 0f;
            data.playerLevel = (level != null) ? level : 1;

            data.playerPotions = readOptionalIntOrZero(root, "playerPotions");
            data.playerCoins = readOptionalIntOrZero(root, "playerCoins");
            Integer silverCoins = readOptionalInt(root, "playerSilverCoins");
            data.playerSilverCoins = silverCoins != null ? silverCoins : 0;
            data.playerKeys = readOptionalIntOrZero(root, "playerKeys");
            data.playerGoldKeys = readOptionalIntOrZero(root, "playerGoldKeys");
            data.playerSilverKeys = readOptionalIntOrZero(root, "playerSilverKeys");
            data.playerSoothingHerbs = readOptionalIntOrZero(root, "playerSoothingHerbs");
            data.playerJungleMapKeys = readOptionalIntOrZero(root, "playerJungleMapKeys");
            data.playerSilverCups = readOptionalIntOrZero(root, "playerSilverCups");
            data.playerHeartContainers = readOptionalIntOrZero(root, "playerHeartContainers");
            data.playerLaurelLeaves = readOptionalIntOrZero(root, "playerLaurelLeaves");
            data.playerMagicShards = readOptionalIntOrZero(root, "playerMagicShards");
            data.playerFrostOres = readOptionalIntOrZero(root, "playerFrostOres");
            data.playerFishingRods = readOptionalIntOrZero(root, "playerFishingRods");
            data.playerSacredWaters = readOptionalIntOrZero(root, "playerSacredWaters");
            data.playerFrozenHearts = readOptionalIntOrZero(root, "playerFrozenHearts");

            data.questStage = readOptionalIntOrZero(root, "questStage");
            data.dungeonProgress = readOptionalIntOrZero(root, "dungeonProgress");
            data.slimesDefeated = readOptionalIntOrZero(root, "slimesDefeated");
            Integer investigation = readOptionalInt(root, "villageInvestigationStage");
            if (investigation != null) {
                data.villageInvestigationStage = investigation;
                data.hasVillageInvestigationStage = true;
            } else {
                data.hasVillageInvestigationStage = false;
            }
            data.currentWeaponIndex = readOptionalIntOrZero(root, "currentWeaponIndex");
            data.unlockedWeapons = readWeaponList(root.get("unlockedWeapons"));
            data.respawnTimes = readRespawnTimes(root.get("respawnTimes"));

            data.frostOreCount = readOptionalIntOrZero(root, "frostOreCount");
            data.hasSacredSpringWater = readOptionalBooleanOrFalse(root, "hasSacredSpringWater");
            data.hasFrozenHeart = readOptionalBooleanOrFalse(root, "hasFrozenHeart");
            data.fishingRodSpawned = readOptionalBooleanOrFalse(root, "fishingRodSpawned");
            data.snowSpriteDefeated = readOptionalBooleanOrFalse(root, "snowSpriteDefeated");
            data.bowTrainingOffered = readOptionalBooleanOrFalse(root, "bowTrainingOffered");
            data.wandRewardOffered = readOptionalBooleanOrFalse(root, "wandRewardOffered");

            Integer sc1 = readOptionalInt(root, "scarecrowHits1");
            Integer sc2 = readOptionalInt(root, "scarecrowHits2");
            Integer sc3 = readOptionalInt(root, "scarecrowHits3");
            boolean hasScSolved = root.has("scarecrowSolved") && !root.get("scarecrowSolved").isNull();
            boolean hasFCoin = root.has("forestCoinCollected") && !root.get("forestCoinCollected").isNull();
            boolean hasFCup = root.has("forestCupCollected") && !root.get("forestCupCollected").isNull();
            boolean hasFKey = root.has("forestKeyCollected") && !root.get("forestKeyCollected").isNull();
            boolean hasLegacyCoin = root.has("legacyCoinRelicEligible") && !root.get("legacyCoinRelicEligible").isNull();

            data.scarecrowHits1 = sc1 != null ? sc1 : 0;
            data.scarecrowHits2 = sc2 != null ? sc2 : 0;
            data.scarecrowHits3 = sc3 != null ? sc3 : 0;
            data.scarecrowSolved = readOptionalBooleanOrFalse(root, "scarecrowSolved");
            data.forestCoinCollected = readOptionalBooleanOrFalse(root, "forestCoinCollected");
            data.forestCupCollected = readOptionalBooleanOrFalse(root, "forestCupCollected");
            data.forestKeyCollected = readOptionalBooleanOrFalse(root, "forestKeyCollected");
            data.legacyCoinRelicEligible = readOptionalBooleanOrFalse(root, "legacyCoinRelicEligible");
            data.hasForestTrialState = silverCoins != null || sc1 != null || sc2 != null || sc3 != null
                || hasScSolved || hasFCoin || hasFCup || hasFKey || hasLegacyCoin;

            MapAsset resolvedMap = normalizeInPlace(data);
            return LoadResult.ok(data, resolvedMap);
        } catch (ValidationException e) {
            return LoadResult.malformed(e.getMessage());
        }
    }

    public static boolean isValidLivingData(SaveData data) {
        return data != null
            && Float.isFinite(data.playerHp) && data.playerHp > 0f
            && Float.isFinite(data.playerMaxHp) && data.playerMaxHp > 0f
            && Float.isFinite(data.playerX) && Float.isFinite(data.playerY)
            && Float.isFinite(data.playerXp);
    }

    public static MapAsset parseMapAsset(String mapName) {
        if (mapName == null || mapName.isBlank()) return null;
        try {
            return MapAsset.valueOf(mapName.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static Weapon parseWeaponName(String weaponName) {
        if (weaponName == null || weaponName.isBlank()) return null;
        try {
            return Weapon.valueOf(weaponName.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Shared normalization and safe numeric bounding used by both read and write paths.
     */
    private static MapAsset normalizeInPlace(SaveData data) {
        MapAsset resolvedMap = parseMapAsset(data.mapName);
        if (resolvedMap != null) {
            data.mapName = resolvedMap.name();
            data.hasValidMap = true;
        } else {
            resolvedMap = DEFAULT_MAP;
            data.mapName = resolvedMap.name();
            data.hasValidMap = false;
            data.hasValidPosition = false;
        }

        data.playerMaxHp = clampFloat(data.playerMaxHp, MIN_PLAYER_HP, MAX_PLAYER_HP);
        data.playerHp = Math.min(data.playerHp, data.playerMaxHp);
        data.playerLevel = clampInt(data.playerLevel, 1, MAX_PLAYER_LEVEL);
        data.playerXp = clampFloat(data.playerXp, 0f, MAX_PLAYER_XP);

        data.playerPotions = clampInt(data.playerPotions, 0, MAX_ITEM_COUNT);
        data.playerCoins = clampInt(data.playerCoins, 0, MAX_ITEM_COUNT);
        data.playerSilverCoins = clampInt(data.playerSilverCoins, 0, MAX_ITEM_COUNT);
        data.playerKeys = clampInt(data.playerKeys, 0, MAX_ITEM_COUNT);
        data.playerGoldKeys = clampInt(data.playerGoldKeys, 0, MAX_ITEM_COUNT);
        data.playerSilverKeys = clampInt(data.playerSilverKeys, 0, MAX_ITEM_COUNT);
        data.playerSoothingHerbs = clampInt(data.playerSoothingHerbs, 0, MAX_ITEM_COUNT);
        data.playerJungleMapKeys = clampInt(data.playerJungleMapKeys, 0, MAX_ITEM_COUNT);
        data.playerSilverCups = clampInt(data.playerSilverCups, 0, MAX_ITEM_COUNT);
        data.playerHeartContainers = clampInt(data.playerHeartContainers, 0, MAX_ITEM_COUNT);
        data.playerLaurelLeaves = clampInt(data.playerLaurelLeaves, 0, MAX_ITEM_COUNT);
        data.playerMagicShards = clampInt(data.playerMagicShards, 0, MAX_ITEM_COUNT);
        data.playerFrostOres = clampInt(data.playerFrostOres, 0, MAX_ITEM_COUNT);
        data.playerFishingRods = clampInt(data.playerFishingRods, 0, MAX_ITEM_COUNT);
        data.playerSacredWaters = clampInt(data.playerSacredWaters, 0, MAX_ITEM_COUNT);
        data.playerFrozenHearts = clampInt(data.playerFrozenHearts, 0, MAX_ITEM_COUNT);

        data.questStage = clampInt(data.questStage, 0, MAX_QUEST_STAGE);
        if (data.questStage != MAX_QUEST_STAGE || data.dungeonProgress < 0 || data.dungeonProgress > 3) {
            data.dungeonProgress = 0;
        }
        data.slimesDefeated = clampInt(data.slimesDefeated, 0, MAX_SLIMES_DEFEATED);
        data.frostOreCount = clampInt(data.frostOreCount, 0, MAX_FROST_ORE_COUNT);
        // Restore inventory-derived progress in QuestManager, preserving the native save flags here.
        if (data.questStage < 6) {
            data.villageInvestigationStage = 0;
        } else if (data.questStage >= 7) {
            data.villageInvestigationStage = MAX_VILLAGE_INVESTIGATION_STAGE;
        } else if (!data.hasVillageInvestigationStage) {
            // Native legacy stage-6 save without investigation field continues unhindered.
            data.villageInvestigationStage = MAX_VILLAGE_INVESTIGATION_STAGE;
        } else {
            data.villageInvestigationStage = clampInt(
                data.villageInvestigationStage, 0, MAX_VILLAGE_INVESTIGATION_STAGE);
        }

        data.scarecrowHits1 = clampInt(data.scarecrowHits1, 0, 1);
        data.scarecrowHits2 = clampInt(data.scarecrowHits2, 0, 2);
        data.scarecrowHits3 = clampInt(data.scarecrowHits3, 0, 3);

        if (!data.hasForestTrialState) {
            // Preserve valid pre-N3F legacy saves (carried relics, post-trial stages)
            if (data.questStage >= 9) {
                data.forestCoinCollected = true;
                data.forestCupCollected = true;
                data.forestKeyCollected = true;
                data.scarecrowSolved = true;
                data.legacyCoinRelicEligible = false;
            } else {
                if (data.playerSilverCups > 0) {
                    data.forestCupCollected = true;
                    data.scarecrowSolved = true;
                }
                if (data.playerSilverKeys > 0) {
                    data.forestKeyCollected = true;
                }
                data.legacyCoinRelicEligible = (data.questStage == 7 || data.questStage == 8)
                    && data.playerSilverCoins == 0
                    && data.playerCoins >= 1;
            }
        } else {
            if (data.questStage < 7 || data.questStage >= 9 || data.playerSilverCoins > 0 || data.forestCoinCollected) {
                data.legacyCoinRelicEligible = false;
            } else if (data.playerCoins <= 0) {
                data.legacyCoinRelicEligible = false;
            }
        }

        if (data.playerSilverCoins > 0) {
            data.forestCoinCollected = true;
        }
        if (data.playerSilverCups > 0) {
            data.forestCupCollected = true;
        }
        if (data.playerSilverKeys > 0) {
            data.forestKeyCollected = true;
        }
        if (data.forestCupCollected) {
            data.scarecrowSolved = true;
        }
        if (data.scarecrowHits1 == 1 && data.scarecrowHits2 == 2 && data.scarecrowHits3 == 3) {
            data.scarecrowSolved = true;
        }
        if (data.scarecrowSolved) {
            data.scarecrowHits1 = 1;
            data.scarecrowHits2 = 2;
            data.scarecrowHits3 = 3;
        }

        Map<String, Long> normalizedRespawns = new LinkedHashMap<>();
        if (data.respawnTimes != null) {
            for (Map.Entry<String, Long> entry : data.respawnTimes.entrySet()) {
                if (normalizedRespawns.size() >= MAX_RESPAWN_ENTRIES) {
                    break;
                }
                String key = entry.getKey();
                Long value = entry.getValue();
                if (key == null || key.isBlank() || key.length() > MAX_RESPAWN_KEY_LENGTH) {
                    continue;
                }
                if (value == null || value < 0L) {
                    continue;
                }
                normalizedRespawns.put(key, value);
            }
        }
        data.respawnTimes = normalizedRespawns;

        List<Weapon> validWeapons = new ArrayList<>();
        Weapon selected = null;
        if (data.unlockedWeapons != null) {
            for (int i = 0; i < data.unlockedWeapons.size(); i++) {
                Weapon parsed = parseWeaponName(data.unlockedWeapons.get(i));
                if (parsed != null) {
                    if (i == data.currentWeaponIndex) {
                        selected = parsed;
                    }
                    if (!validWeapons.contains(parsed)) {
                        validWeapons.add(parsed);
                    }
                }
            }
        }
        if (!validWeapons.contains(Weapon.FIST)) {
            validWeapons.add(0, Weapon.FIST);
        }

        List<String> weaponNames = new ArrayList<>(validWeapons.size());
        for (Weapon w : validWeapons) {
            weaponNames.add(w.name());
        }
        data.unlockedWeapons = weaponNames;
        data.currentWeaponIndex = (selected != null)
            ? validWeapons.indexOf(selected)
            : Math.max(0, validWeapons.indexOf(Weapon.FIST));
        return resolvedMap;
    }

    private static SaveData copyAndNormalize(SaveData src) {
        SaveData copy = new SaveData();
        copy.playerX = src.playerX;
        copy.playerY = src.playerY;
        copy.playerHp = src.playerHp;
        copy.playerMaxHp = src.playerMaxHp;
        copy.playerXp = src.playerXp;
        copy.playerLevel = src.playerLevel;
        copy.mapName = src.mapName;
        copy.playerPotions = src.playerPotions;
        copy.playerCoins = src.playerCoins;
        copy.playerSilverCoins = src.playerSilverCoins;
        copy.playerKeys = src.playerKeys;
        copy.playerGoldKeys = src.playerGoldKeys;
        copy.playerSilverKeys = src.playerSilverKeys;
        copy.playerSoothingHerbs = src.playerSoothingHerbs;
        copy.playerJungleMapKeys = src.playerJungleMapKeys;
        copy.playerSilverCups = src.playerSilverCups;
        copy.playerHeartContainers = src.playerHeartContainers;
        copy.playerLaurelLeaves = src.playerLaurelLeaves;
        copy.playerMagicShards = src.playerMagicShards;
        copy.playerFrostOres = src.playerFrostOres;
        copy.playerFishingRods = src.playerFishingRods;
        copy.playerSacredWaters = src.playerSacredWaters;
        copy.playerFrozenHearts = src.playerFrozenHearts;
        copy.questStage = src.questStage;
        copy.dungeonProgress = src.dungeonProgress;
        copy.slimesDefeated = src.slimesDefeated;
        copy.villageInvestigationStage = src.villageInvestigationStage;
        copy.hasVillageInvestigationStage = true;
        copy.unlockedWeapons = src.unlockedWeapons != null ? new ArrayList<>(src.unlockedWeapons) : null;
        copy.currentWeaponIndex = src.currentWeaponIndex;
        copy.respawnTimes = src.respawnTimes != null ? new HashMap<>(src.respawnTimes) : new HashMap<>();
        copy.frostOreCount = src.frostOreCount;
        copy.hasSacredSpringWater = src.hasSacredSpringWater;
        copy.hasFrozenHeart = src.hasFrozenHeart;
        copy.fishingRodSpawned = src.fishingRodSpawned;
        copy.snowSpriteDefeated = src.snowSpriteDefeated;
        copy.bowTrainingOffered = src.bowTrainingOffered;
        copy.wandRewardOffered = src.wandRewardOffered;
        copy.scarecrowHits1 = src.scarecrowHits1;
        copy.scarecrowHits2 = src.scarecrowHits2;
        copy.scarecrowHits3 = src.scarecrowHits3;
        copy.scarecrowSolved = src.scarecrowSolved;
        copy.forestCoinCollected = src.forestCoinCollected;
        copy.forestCupCollected = src.forestCupCollected;
        copy.forestKeyCollected = src.forestKeyCollected;
        copy.legacyCoinRelicEligible = src.legacyCoinRelicEligible;
        copy.hasForestTrialState = true;
        copy.hasValidPosition = src.hasValidPosition;
        normalizeInPlace(copy);
        return copy;
    }

    private static List<String> readWeaponList(JsonValue weaponsVal) throws ValidationException {
        if (weaponsVal == null || weaponsVal.isNull()) {
            return null;
        }
        JsonValue arrayNode;
        if (weaponsVal.isArray()) {
            arrayNode = weaponsVal;
        } else if (weaponsVal.isObject()) {
            // Legacy LibGDX Json List<String>: {class:java.util.ArrayList,items:[...]}.
            // Ignore "class" completely without reflective class loading.
            JsonValue itemsNode = weaponsVal.get("items");
            if (itemsNode != null && itemsNode.isArray()) {
                arrayNode = itemsNode;
            } else {
                throw new ValidationException("unlockedWeapons object must contain an items array");
            }
        } else {
            throw new ValidationException("unlockedWeapons must be an array");
        }

        List<String> raw = new ArrayList<>();
        for (JsonValue item = arrayNode.child; item != null; item = item.next) {
            if (item.isNull()) {
                raw.add(null);
            } else if (item.isString()) {
                raw.add(item.asString());
            } else {
                throw new ValidationException("unlockedWeapons entries must be strings or null");
            }
        }
        return raw;
    }

    /**
     * Parses {@code respawnTimes} strictly without reflective class instantiation.
     * Supports both standard JSON ({@code {"VILLAGE_1": 9223372036854775807}}) and original
     * LibGDX minimal JSON ({@code {class:java.util.HashMap,VILLAGE_1:{class:java.lang.Long,value:9223372036854775807}}}).
     */
    private static Map<String, Long> readRespawnTimes(JsonValue respawnVal) throws ValidationException {
        Map<String, Long> result = new LinkedHashMap<>();
        if (respawnVal == null || respawnVal.isNull()) {
            return result;
        }
        if (!respawnVal.isObject()) {
            throw new ValidationException("respawnTimes must be a JSON object");
        }

        for (JsonValue entry = respawnVal.child; entry != null; entry = entry.next) {
            String key = entry.name;
            if (key == null || key.isBlank()) {
                throw new ValidationException("respawnTimes keys must be non-blank");
            }
            // Ignore LibGDX map class discriminator without class loading.
            if ("class".equals(key) && entry.isString()) {
                continue;
            }
            if (key.length() > MAX_RESPAWN_KEY_LENGTH) {
                throw new ValidationException("respawnTimes key exceeds maximum length");
            }
            if (result.size() >= MAX_RESPAWN_ENTRIES) {
                throw new ValidationException("respawnTimes exceeds maximum entry count");
            }
            long timestamp = readExactNonNegativeLong(entry, "respawnTimes." + key);
            result.put(key, timestamp);
        }
        return result;
    }

    private static long readExactNonNegativeLong(JsonValue val, String fieldName) throws ValidationException {
        if (val == null || val.isNull()) {
            throw new ValidationException("Field '" + fieldName + "' must be a non-negative integer");
        }
        if (val.isObject()) {
            // Legacy LibGDX boxed Long: {class:java.lang.Long,value:9223372036854775807}
            JsonValue valueNode = null;
            for (JsonValue child = val.child; child != null; child = child.next) {
                if ("class".equals(child.name) && child.isString()) {
                    continue;
                }
                if ("value".equals(child.name)) {
                    valueNode = child;
                } else {
                    throw new ValidationException("Unexpected property in boxed long '" + fieldName + "': " + child.name);
                }
            }
            if (valueNode == null || valueNode.isObject()) {
                throw new ValidationException("Boxed long '" + fieldName + "' missing numeric value");
            }
            return readExactNonNegativeLong(valueNode, fieldName);
        }
        if (!val.isNumber()) {
            throw new ValidationException("Field '" + fieldName + "' must be a non-negative integer");
        }
        if (val.isLong()) {
            long l = val.asLong();
            if (l < 0L) {
                throw new ValidationException("Field '" + fieldName + "' must be >= 0");
            }
            return l;
        }
        double d = val.asDouble();
        if (!Double.isFinite(d) || d < 0.0 || d != Math.rint(d) || d > MAX_EXACT_DOUBLE_LONG) {
            throw new ValidationException("Field '" + fieldName + "' must be an exact non-negative 64-bit integer");
        }
        return (long) d;
    }

    private static String serialize(SaveData data) throws IOException {
        StringWriter sw = new StringWriter(768);
        JsonWriter writer = new JsonWriter(sw);
        writer.setOutputType(JsonWriter.OutputType.json);
        writer.object();
        writer.name("playerX").value(data.playerX);
        writer.name("playerY").value(data.playerY);
        writer.name("playerHp").value(data.playerHp);
        writer.name("playerMaxHp").value(data.playerMaxHp);
        writer.name("playerXp").value(data.playerXp);
        writer.name("playerLevel").value(data.playerLevel);
        writer.name("mapName").value(data.mapName);
        writer.name("playerPotions").value(data.playerPotions);
        writer.name("playerCoins").value(data.playerCoins);
        writer.name("playerSilverCoins").value(data.playerSilverCoins);
        writer.name("playerKeys").value(data.playerKeys);
        writer.name("playerGoldKeys").value(data.playerGoldKeys);
        writer.name("playerSilverKeys").value(data.playerSilverKeys);
        writer.name("playerSoothingHerbs").value(data.playerSoothingHerbs);
        writer.name("playerJungleMapKeys").value(data.playerJungleMapKeys);
        writer.name("playerSilverCups").value(data.playerSilverCups);
        writer.name("playerHeartContainers").value(data.playerHeartContainers);
        writer.name("playerLaurelLeaves").value(data.playerLaurelLeaves);
        writer.name("playerMagicShards").value(data.playerMagicShards);
        writer.name("playerFrostOres").value(data.playerFrostOres);
        writer.name("playerFishingRods").value(data.playerFishingRods);
        writer.name("playerSacredWaters").value(data.playerSacredWaters);
        writer.name("playerFrozenHearts").value(data.playerFrozenHearts);
        writer.name("questStage").value(data.questStage);
        writer.name("dungeonProgress").value(data.dungeonProgress);
        writer.name("slimesDefeated").value(data.slimesDefeated);
        writer.name("villageInvestigationStage").value(data.villageInvestigationStage);
        writer.array("unlockedWeapons");
        for (String w : data.unlockedWeapons) {
            writer.value(w);
        }
        writer.pop();
        writer.name("currentWeaponIndex").value(data.currentWeaponIndex);
        writer.object("respawnTimes");
        if (data.respawnTimes != null) {
            for (Map.Entry<String, Long> entry : data.respawnTimes.entrySet()) {
                writer.name(entry.getKey()).value(entry.getValue());
            }
        }
        writer.pop();
        writer.name("frostOreCount").value(data.frostOreCount);
        writer.name("hasSacredSpringWater").value(data.hasSacredSpringWater);
        writer.name("hasFrozenHeart").value(data.hasFrozenHeart);
        writer.name("fishingRodSpawned").value(data.fishingRodSpawned);
        writer.name("snowSpriteDefeated").value(data.snowSpriteDefeated);
        writer.name("bowTrainingOffered").value(data.bowTrainingOffered);
        writer.name("wandRewardOffered").value(data.wandRewardOffered);
        writer.name("scarecrowHits1").value(data.scarecrowHits1);
        writer.name("scarecrowHits2").value(data.scarecrowHits2);
        writer.name("scarecrowHits3").value(data.scarecrowHits3);
        writer.name("scarecrowSolved").value(data.scarecrowSolved);
        writer.name("forestCoinCollected").value(data.forestCoinCollected);
        writer.name("forestCupCollected").value(data.forestCupCollected);
        writer.name("forestKeyCollected").value(data.forestKeyCollected);
        writer.name("legacyCoinRelicEligible").value(data.legacyCoinRelicEligible);
        writer.pop();
        writer.flush();
        return sw.toString();
    }

    private Path preserveCorruptBytes(Path target, byte[] corruptBytes) {
        Path parent = parentDirectoryOf(target);
        String baseName = baseNameOf(target);
        Path ownedTemp = null;
        try {
            for (int attempt = 0; attempt < 100; attempt++) {
                Path candidate = parent.resolve(attempt == 0
                    ? baseName + ".corrupt"
                    : baseName + ".corrupt." + attempt);
                PathState state = probePathState(candidate);
                if (state == PathState.REGULAR_FILE) {
                    try {
                        if (Arrays.equals(Files.readAllBytes(candidate), corruptBytes)) {
                            return candidate;
                        }
                    } catch (IOException | SecurityException ignored) {
                    }
                    continue;
                }
                if (state != PathState.MISSING) {
                    continue;
                }

                if (ownedTemp == null) {
                    ownedTemp = Files.createTempFile(parent, baseName + ".corrupt.", ".tmp");
                    writeBytesWithSync(ownedTemp, corruptBytes);
                }

                try {
                    Files.createLink(candidate, ownedTemp);
                    deleteQuietly(ownedTemp);
                    ownedTemp = null;
                    return candidate;
                } catch (FileAlreadyExistsException e) {
                    continue;
                } catch (UnsupportedOperationException | IOException linkUnsupported) {
                    try {
                        Files.move(ownedTemp, candidate);
                        ownedTemp = null;
                        return candidate;
                    } catch (FileAlreadyExistsException e) {
                        continue;
                    }
                }
            }
            return null;
        } catch (IOException | SecurityException e) {
            return null;
        } finally {
            deleteQuietly(ownedTemp);
        }
    }

    protected void replaceTargetFile(Path ownedTemp, Path target) throws IOException {
        try {
            moveAtomic(ownedTemp, target);
            return;
        } catch (AtomicMoveNotSupportedException ignored) {
            // Fall through to rollback-protected replacement
        }

        Path parent = parentDirectoryOf(target);
        Path ownedRollback = null;
        boolean backupReady = false;
        if (probePathState(target) == PathState.REGULAR_FILE) {
            try {
                ownedRollback = Files.createTempFile(parent, baseNameOf(target) + ".bak.", ".tmp");
                copyReplacing(target, ownedRollback);
                backupReady = true;
            } catch (IOException | SecurityException prepEx) {
                deleteQuietly(ownedRollback);
                throw prepEx;
            }
        }

        try {
            moveReplacing(ownedTemp, target);
            deleteQuietly(ownedRollback);
        } catch (IOException | SecurityException moveEx) {
            if (backupReady && ownedRollback != null) {
                try {
                    restoreBackup(ownedRollback, target);
                } catch (IOException | SecurityException restoreEx) {
                    IOException combined = new IOException(
                        "Replacement failed and restore failed; complete backup retained at " + ownedRollback,
                        moveEx
                    );
                    combined.addSuppressed(restoreEx);
                    throw combined;
                }
            }
            throw moveEx;
        }
    }

    protected void restoreBackup(Path ownedRollback, Path target) throws IOException {
        try {
            moveAtomic(ownedRollback, target);
        } catch (AtomicMoveNotSupportedException ignored) {
            copyReplacing(ownedRollback, target);
            deleteQuietly(ownedRollback);
        }
    }

    protected void moveAtomic(Path source, Path target) throws IOException {
        Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    protected void moveReplacing(Path source, Path target) throws IOException {
        Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
    }

    protected void copyReplacing(Path source, Path target) throws IOException {
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
    }

    private static PathState probePathState(Path path) {
        try {
            BasicFileAttributes attrs = Files.readAttributes(path, BasicFileAttributes.class);
            if (attrs.isRegularFile()) {
                return PathState.REGULAR_FILE;
            }
            return attrs.isDirectory() ? PathState.DIRECTORY : PathState.INACCESSIBLE;
        } catch (NoSuchFileException e) {
            return PathState.MISSING;
        } catch (IOException | SecurityException e) {
            return PathState.INACCESSIBLE;
        }
    }

    private static Path parentDirectoryOf(Path target) {
        Path parent = target.toAbsolutePath().normalize().getParent();
        return parent != null ? parent : Path.of(".").toAbsolutePath().normalize();
    }

    private static String baseNameOf(Path target) {
        Path fileName = target.getFileName();
        return fileName != null ? fileName.toString() : SAVE_FILE;
    }

    private static void writeBytesWithSync(Path file, byte[] bytes) throws IOException {
        try (FileChannel channel = FileChannel.open(
            file,
            StandardOpenOption.WRITE,
            StandardOpenOption.TRUNCATE_EXISTING
        )) {
            ByteBuffer buffer = ByteBuffer.wrap(bytes);
            while (buffer.hasRemaining()) {
                channel.write(buffer);
            }
            channel.force(true);
        }
    }

    private static void deleteQuietly(Path path) {
        if (path == null) return;
        try {
            Files.deleteIfExists(path);
        } catch (IOException | SecurityException ignored) {
        }
    }

    private static Float readOptionalFiniteFloat(JsonValue root, String key) throws ValidationException {
        JsonValue val = root.get(key);
        if (val == null) return null;
        if (!val.isNumber()) {
            throw new ValidationException("Field '" + key + "' must be a finite number");
        }
        double d = val.asDouble();
        float f = (float) d;
        if (!Double.isFinite(d) || !Float.isFinite(f)) {
            throw new ValidationException("Field '" + key + "' must be finite");
        }
        return f;
    }

    private static Integer readOptionalInt(JsonValue root, String key) throws ValidationException {
        JsonValue val = root.get(key);
        if (val == null) return null;
        if (!val.isNumber()) {
            throw new ValidationException("Field '" + key + "' must be an integer");
        }
        if (val.isLong()) {
            long l = val.asLong();
            if (l < Integer.MIN_VALUE || l > Integer.MAX_VALUE) {
                throw new ValidationException("Field '" + key + "' out of int range");
            }
            return (int) l;
        }
        double d = val.asDouble();
        if (!Double.isFinite(d) || d != Math.rint(d) || d < Integer.MIN_VALUE || d > Integer.MAX_VALUE) {
            throw new ValidationException("Field '" + key + "' must be a finite integer");
        }
        return (int) d;
    }

    private static int readOptionalIntOrZero(JsonValue root, String key) throws ValidationException {
        Integer v = readOptionalInt(root, key);
        return v != null ? v : 0;
    }

    private static boolean readOptionalBooleanOrFalse(JsonValue root, String key) throws ValidationException {
        JsonValue val = root.get(key);
        if (val == null) return false;
        if (!val.isBoolean()) {
            throw new ValidationException("Field '" + key + "' must be a boolean");
        }
        return val.asBoolean();
    }

    private static String readOptionalString(JsonValue root, String key) throws ValidationException {
        JsonValue val = root.get(key);
        if (val == null || val.isNull()) return null;
        if (!val.isString()) {
            throw new ValidationException("Field '" + key + "' must be a string");
        }
        return val.asString();
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(value, max));
    }

    private static float clampFloat(float value, float min, float max) {
        return Math.max(min, Math.min(value, max));
    }

    private static void logError(String message) {
        if (Gdx.app != null) {
            Gdx.app.error(TAG, message);
        }
    }

    private enum PathState {
        MISSING,
        REGULAR_FILE,
        DIRECTORY,
        INACCESSIBLE
    }

    private static final class ValidationException extends Exception {
        ValidationException(String message) {
            super(message);
        }
    }

    public enum LoadStatus {
        OK,
        MISSING,
        MALFORMED,
        IO_ERROR
    }

    public static final class LoadResult {
        private final LoadStatus status;
        private final SaveData data;
        private final MapAsset mapAsset;
        private final String message;

        private LoadResult(LoadStatus status, SaveData data, MapAsset mapAsset, String message) {
            this.status = status;
            this.data = data;
            this.mapAsset = mapAsset;
            this.message = message;
        }

        public static LoadResult ok(SaveData data, MapAsset mapAsset) {
            return new LoadResult(LoadStatus.OK, data, mapAsset, null);
        }

        public static LoadResult missing() {
            return new LoadResult(LoadStatus.MISSING, null, DEFAULT_MAP, "Save file not found");
        }

        public static LoadResult malformed(String message) {
            return new LoadResult(LoadStatus.MALFORMED, null, DEFAULT_MAP, message);
        }

        public static LoadResult ioError(String message) {
            return new LoadResult(LoadStatus.IO_ERROR, null, DEFAULT_MAP, message);
        }

        public LoadStatus getStatus() {
            return status;
        }

        public boolean isSuccess() {
            return status == LoadStatus.OK && data != null;
        }

        public boolean isFailure() {
            return status == LoadStatus.MALFORMED || status == LoadStatus.IO_ERROR;
        }

        public SaveData getData() {
            return data;
        }

        public MapAsset getMapAsset() {
            return mapAsset;
        }

        public boolean hasValidMap() {
            return data != null && data.hasValidMap;
        }

        public String getMessage() {
            return message;
        }
    }
}
