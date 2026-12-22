package io.github.com.group31;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.Box2D;
import com.badlogic.gdx.physics.box2d.World;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.badlogic.gdx.utils.Json;
import io.github.com.group31.asset.MapAsset;
import io.github.com.group31.asset.SoundAsset;
import io.github.com.group31.asset.TextureAsset;
import io.github.com.group31.audio.AudioService;
import io.github.com.group31.combat.Weapon;
import io.github.com.group31.component.BombComponent;
import io.github.com.group31.component.Chest;
import io.github.com.group31.component.CombatState;
import io.github.com.group31.component.Controller;
import io.github.com.group31.component.Damaged;
import io.github.com.group31.component.Experience;
import io.github.com.group31.component.Graphic;
import io.github.com.group31.component.Inventory;
import io.github.com.group31.component.Item;
import io.github.com.group31.component.Life;
import io.github.com.group31.component.Move;
import io.github.com.group31.component.Npc;
import io.github.com.group31.component.Physic;
import io.github.com.group31.component.Player;
import io.github.com.group31.component.ScarecrowComponent;
import io.github.com.group31.component.Tiled;
import io.github.com.group31.component.Transform;
import io.github.com.group31.input.GameControllerState;
import io.github.com.group31.input.KeyboardController;
import io.github.com.group31.puzzle.ScarecrowPuzzleManager;
import io.github.com.group31.quest.QuestManager;
import io.github.com.group31.save.RespawnState;
import io.github.com.group31.save.SaveData;
import io.github.com.group31.save.SaveService;
import io.github.com.group31.screen.GameScreen;
import io.github.com.group31.screen.MenuScreen;
import io.github.com.group31.system.BombSystem;
import io.github.com.group31.system.ControllerSystem;
import io.github.com.group31.system.DamagedSystem;
import io.github.com.group31.system.ItemSystem;
import io.github.com.group31.tiled.TiledAshleyConfigurator;
import io.github.com.group31.ui.model.GameOverViewModel;
import io.github.com.group31.ui.model.GameViewModel;
import io.github.com.group31.ui.model.MenuViewModel;
import io.github.com.group31.ui.view.GameView;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Dependency-free regression checks for M3 saves, bounds, portable failure/sibling safety,
 * Menu/Retry failure recovery, HUD/ViewModel sync, exact weapon matching, and quest continuity.
 */
public final class SaveAndQuestRegressionCheck {
    private static int checksRun = 0;

    public static void main(String[] args) throws Exception {
        GdxNativesLoader.load();
        Box2D.init();

        Path tempRoot = Files.createTempDirectory("m3-save-quest-check-");
        try {
            testLegacyAndNewSaveCompatibility(tempRoot.resolve("compat"));
            testNativeNamPhongSaveRoundTripAndValidation(tempRoot.resolve("namphong_save"));
            testValidationBoundsAndUntrustedInput(tempRoot.resolve("validation"));
            testCorruptPreservationSiblingsAndPortableFailures(tempRoot.resolve("failure"));
            testMenuAndRetryTransientFailureRecovery(tempRoot.resolve("menu_retry"));
            testWeaponMatchingAndQuestContinuity();
            testRealVillageMapAndMagicShardFlow();
            testN2MapsPortraitsAndFontCharset();
            testN2DesertInvestigationPersistenceAndLegacy(tempRoot.resolve("n2_investigation"));
            testN2EarlySlimesAndTimedRespawns();
            testN3FForestMapsAndAsciiCharset();
            testN3FForestTrialsMechanicsAndAntiExploit();
            testN3FPersistenceAndLegacySaves(tempRoot.resolve("n3f_forest"));
            testPortalGatesAndBackwardTravel();
            testViewModelResetAndQuestHudSync();
        } finally {
            deleteTree(tempRoot);
        }

        System.out.println("SaveAndQuestRegressionCheck: OK (" + checksRun + " checks passed)");
    }

    private static void testLegacyAndNewSaveCompatibility(Path dir) throws IOException {
        Files.createDirectories(dir);
        Path savePath = dir.resolve("save.json");
        SaveService service = new SaveService(savePath);

        // 1. Legacy LibGDX Json.toJson format (unquoted keys, {class:java.util.ArrayList,items:[...]}, omitted zeros)
        SaveData legacy = new SaveData();
        legacy.playerX = 12.5f;
        legacy.playerY = 8.25f;
        legacy.playerHp = 14f;
        legacy.playerMaxHp = 24f;
        legacy.playerXp = 45f;
        legacy.playerLevel = 2;
        legacy.mapName = "village";
        legacy.playerPotions = 3;
        legacy.playerCoins = 17;
        legacy.playerKeys = 1;
        legacy.playerGoldKeys = 2;
        legacy.playerSilverKeys = 1;
        legacy.playerSoothingHerbs = 4;
        legacy.playerJungleMapKeys = 1;
        legacy.questStage = 5;
        legacy.unlockedWeapons = new ArrayList<>(List.of("FIST", "SWORD", "RUSTY_SWORD"));
        legacy.currentWeaponIndex = 2;

        String legacyJson = new Json().toJson(legacy);
        Files.writeString(savePath, legacyJson, StandardCharsets.UTF_8);

        SaveService.LoadResult legacyRes = service.loadResult();
        check(legacyRes.isSuccess(), "Legacy LibGDX minimal JSON loads cleanly");
        check(legacyRes.getMapAsset() == MapAsset.VILLAGE && legacyRes.hasValidMap(), "Legacy lowercase map resolves to VILLAGE");
        SaveData loadedLegacy = legacyRes.getData();
        checkNear(loadedLegacy.playerX, 12.5f, 0.001f, "Legacy X preserved");
        checkNear(loadedLegacy.playerY, 8.25f, 0.001f, "Legacy Y preserved");
        checkNear(loadedLegacy.playerHp, 14f, 0.001f, "Legacy HP preserved");
        checkNear(loadedLegacy.playerMaxHp, 24f, 0.001f, "Legacy MaxHP preserved");
        checkNear(loadedLegacy.playerXp, 45f, 0.001f, "Legacy XP preserved");
        check(loadedLegacy.playerLevel == 2, "Legacy level preserved");
        check(loadedLegacy.playerPotions == 3 && loadedLegacy.playerCoins == 17
            && loadedLegacy.playerKeys == 1 && loadedLegacy.playerGoldKeys == 2
            && loadedLegacy.playerSilverKeys == 1 && loadedLegacy.playerSoothingHerbs == 4
            && loadedLegacy.playerJungleMapKeys == 1, "Legacy inventory preserved");
        check(loadedLegacy.questStage == 5 && loadedLegacy.slimesDefeated == 0, "Legacy questStage preserved and missing slimesDefeated defaults to 0");
        check(loadedLegacy.unlockedWeapons.equals(List.of("FIST", "SWORD", "RUSTY_SWORD")), "Legacy ArrayList items preserved");
        check(loadedLegacy.currentWeaponIndex == 2, "Legacy weapon index preserved");

        // 2. Minimal synthetic legacy save (only map + position)
        Files.writeString(savePath, "{\"mapName\":\"ICEMAP2\",\"playerX\":6,\"playerY\":5}", StandardCharsets.UTF_8);
        SaveService.LoadResult minimalRes = service.loadResult();
        check(minimalRes.isSuccess(), "Minimal synthetic save loads cleanly");
        check(minimalRes.getMapAsset() == MapAsset.ICEMAP2, "Minimal synthetic map resolves");
        checkNear(minimalRes.getData().playerHp, SaveService.DEFAULT_MAX_HP, 0.001f, "Minimal save defaults HP");
        check(minimalRes.getData().playerLevel == 1, "Minimal save defaults level to 1");
        check(minimalRes.getData().unlockedWeapons.equals(List.of("FIST")) && minimalRes.getData().currentWeaponIndex == 0,
            "Minimal save defaults weapons to FIST");

        // 3. New M3 save round-trip including slimesDefeated and standard JSON output without class tags
        SaveData fresh = new SaveData();
        fresh.playerX = 25.5f;
        fresh.playerY = 10.25f;
        fresh.playerHp = 18f;
        fresh.playerMaxHp = 20f;
        fresh.playerXp = 75f;
        fresh.playerLevel = 3;
        fresh.mapName = MapAsset.VILLAGE.name();
        fresh.playerPotions = 2;
        fresh.playerCoins = 20;
        fresh.playerSoothingHerbs = 3;
        fresh.playerJungleMapKeys = 1;
        fresh.questStage = 3;
        fresh.slimesDefeated = 2;
        fresh.unlockedWeapons = List.of("FIST", "RUSTY_SWORD");
        fresh.currentWeaponIndex = 1;

        check(service.save(fresh), "New save writes successfully");
        String writtenText = Files.readString(savePath, StandardCharsets.UTF_8);
        check(!writtenText.contains("\"class\""), "Serialized JSON emits no reflective class metadata");
        check(countMatchingSiblings(dir, "save.json.tmp.") == 0, "No owned temp file left behind after save");
        check(countMatchingSiblings(dir, "save.json.bak.") == 0, "No owned rollback file left behind after save");
        check(!Files.exists(dir.resolve("save.json.corrupt")), "No corrupt backup created when replacing valid save");

        SaveData roundTrip = service.load();
        check(roundTrip != null, "Round-trip save loads cleanly");
        check(roundTrip.questStage == 3 && roundTrip.slimesDefeated == 2, "Partial slime count preserved across round-trip");
        check(roundTrip.unlockedWeapons.equals(List.of("FIST", "RUSTY_SWORD")) && roundTrip.currentWeaponIndex == 1,
            "Weapons and selection preserved across round-trip");
    }

    private static void testValidationBoundsAndUntrustedInput(Path dir) throws IOException {
        Files.createDirectories(dir);

        // Hard malformed cases -> rejected without crash
        String[] malformedPayloads = {
            "",
            "   ",
            "{broken json",
            "[]",
            "\"hello\"",
            "123",
            "null",
            "{}",
            "{\"unrelated\": 42}",
            "{\"class\":\"java.lang.ProcessBuilder\",\"command\":[\"id\"]}",
            "{\"mapName\":\"VILLAGE\",\"playerHp\":\"twenty\"}",
            "{\"mapName\":\"VILLAGE\",\"playerHp\":NaN}",
            "{\"mapName\":\"VILLAGE\",\"playerHp\":Infinity}",
            "{\"mapName\":\"VILLAGE\",\"playerX\":-Infinity,\"playerY\":5}",
            "{\"mapName\":\"VILLAGE\",\"playerHp\":1e309}",
            "{\"mapName\":\"VILLAGE\",\"playerHp\":0,\"playerMaxHp\":20}",
            "{\"mapName\":\"VILLAGE\",\"playerHp\":-5,\"playerMaxHp\":20}",
            "{\"mapName\":\"VILLAGE\",\"playerHp\":10,\"playerMaxHp\":0}",
            "{\"mapName\":\"VILLAGE\",\"playerHp\":10,\"playerMaxHp\":-20}",
            "{\"mapName\":\"VILLAGE\",\"playerLevel\":1.5}",
            "{\"mapName\":\"VILLAGE\",\"playerLevel\":\"two\"}",
            "{\"mapName\":123,\"playerHp\":20}",
            "{\"mapName\":\"VILLAGE\",\"unlockedWeapons\":\"SWORD\"}",
            "{\"mapName\":\"VILLAGE\",\"unlockedWeapons\":[123]}",
            "{\"mapName\":\"VILLAGE\",\"currentWeaponIndex\":\"zero\"}"
        };
        for (String payload : malformedPayloads) {
            SaveService.LoadResult res = SaveService.parseAndValidate(payload);
            check(!res.isSuccess() && res.getStatus() == SaveService.LoadStatus.MALFORMED,
                "Malformed payload rejected: " + payload);
        }

        // Binary garbage
        byte[] binaryGarbage = new byte[]{(byte) 0xFF, (byte) 0xFE, 0x00, 0x01, 0x02};
        check(!SaveService.parseAndValidateBytes(binaryGarbage).isSuccess(), "Binary garbage rejected");

        // Untrusted class tag alongside valid fields: never instantiated, valid fields preserved
        String untrustedWithFields = "{\"class\":\"non.existent.EvilGadget\",\"mapName\":\"VILLAGE\",\"playerHp\":15,\"playerMaxHp\":20,\"playerCoins\":9}";
        SaveService.LoadResult untrustedRes = SaveService.parseAndValidate(untrustedWithFields);
        check(untrustedRes.isSuccess() && untrustedRes.getData().playerCoins == 9,
            "Untrusted class property ignored without class loading");

        // Pathological huge numeric values bounded safely (parser-only checks: no OOM / no int wrap)
        SaveService.LoadResult hugeHpRes = SaveService.parseAndValidate("{mapName:VILLAGE,playerHp:1e12,playerMaxHp:1e12}");
        check(hugeHpRes.isSuccess(), "Pathological max HP parsed safely");
        check(hugeHpRes.getData().playerMaxHp <= SaveService.MAX_PLAYER_HP && hugeHpRes.getData().playerMaxHp >= SaveService.MIN_PLAYER_HP,
            "Pathological max HP bounded to prevent unbounded heart actors");
        check(hugeHpRes.getData().playerHp <= hugeHpRes.getData().playerMaxHp && hugeHpRes.getData().playerHp > 0f,
            "Pathological HP bounded to bounded max HP");
        long heartActors = (((long) (int) hugeHpRes.getData().playerMaxHp) + 3L) / 4L;
        check(heartActors <= 50L, "Heart actor count strictly bounded (got " + heartActors + ")");

        SaveService.LoadResult hugeInvRes = SaveService.parseAndValidate(
            "{mapName:VILLAGE,playerHp:20,playerCoins:2147483647,playerPotions:2147483647,playerLevel:2147483647,playerXp:1e20}");
        check(hugeInvRes.isSuccess(), "Pathological inventory and progression parsed safely");
        SaveData hi = hugeInvRes.getData();
        check(hi.playerCoins <= SaveService.MAX_ITEM_COUNT && hi.playerCoins + 20 > hi.playerCoins,
            "Max int coins bounded so +20 quest reward cannot wrap");
        check(hi.playerPotions <= SaveService.MAX_ITEM_COUNT && hi.playerPotions + 2 > hi.playerPotions,
            "Max int potions bounded so +2 hunter reward cannot wrap");
        check(hi.playerLevel <= SaveService.MAX_PLAYER_LEVEL && hi.playerLevel + 1 > hi.playerLevel,
            "Max int level bounded so level-up cannot wrap");
        check(hi.playerXp <= SaveService.MAX_PLAYER_XP && Float.isFinite(hi.playerLevel * 100f),
            "Huge XP bounded safely");

        // Unknown map + negative counts + HP > maxHP + unknown/null/empty weapons + invalid selection
        String dirtyLegacy = "{"
            + "\"mapName\":\"UNKNOWN_REALM\","
            + "\"playerX\":500,\"playerY\":-10,"
            + "\"playerHp\":50,\"playerMaxHp\":20,"
            + "\"playerXp\":-12,\"playerLevel\":0,"
            + "\"playerCoins\":11,\"playerPotions\":-3,"
            + "\"questStage\":99,\"slimesDefeated\":-2,"
            + "\"unlockedWeapons\":[null,\"\",\"   \",\"MEGA_LAZER\"],"
            + "\"currentWeaponIndex\":7"
            + "}";
        SaveService.LoadResult dirtyRes = SaveService.parseAndValidate(dirtyLegacy);
        check(dirtyRes.isSuccess(), "Dirty legacy save sanitized cleanly");
        SaveData d = dirtyRes.getData();
        check(dirtyRes.getMapAsset() == MapAsset.VILLAGE && !dirtyRes.hasValidMap() && !d.hasValidPosition,
            "Unknown map falls back to VILLAGE and invalidates foreign coordinates");
        checkNear(d.playerHp, 20f, 0.001f, "HP clamped to maxHp");
        checkNear(d.playerXp, 0f, 0.001f, "Negative XP clamped to 0");
        check(d.playerLevel == 1, "Invalid level clamped to 1");
        check(d.playerCoins == 11 && d.playerPotions == 0, "Valid coins preserved and negative potions clamped");
        check(d.questStage == SaveService.MAX_QUEST_STAGE && d.questStage == 20 && d.slimesDefeated == 0,
            "Quest stage clamped to native max 20 (not truncated to 11) and slimes clamped");
        check(d.unlockedWeapons.equals(List.of("FIST")) && d.currentWeaponIndex == 0,
            "Invalid/null/empty weapons fall back to usable FIST at index 0");

        // Missing FIST in weapons list + valid selected weapon preserved after FIST prepend
        String missingFist = "{\"mapName\":\"VILLAGE\",\"playerHp\":20,\"playerMaxHp\":20,\"unlockedWeapons\":[\"BOGUS\",\"BOW\",\"SWORD\",\"BOW\"],\"currentWeaponIndex\":1}";
        SaveService.LoadResult mfRes = SaveService.parseAndValidate(missingFist);
        check(mfRes.isSuccess(), "Weapons without FIST sanitized");
        check(mfRes.getData().unlockedWeapons.equals(List.of("FIST", "BOW", "SWORD")),
            "FIST prepended and duplicates/unknowns removed");
        check(mfRes.getData().currentWeaponIndex == 1,
            "Selected weapon BOW index adjusted accurately after FIST prepend");
    }

    private static void testCorruptPreservationSiblingsAndPortableFailures(Path dir) throws IOException {
        Files.createDirectories(dir);
        Path savePath = dir.resolve("save.json");
        SaveService service = new SaveService(savePath);

        // 0. Confirmed absence reports MISSING and clearSave succeeds
        check(service.loadResult().getStatus() == SaveService.LoadStatus.MISSING, "Absent save reports MISSING");
        check(!service.hasSaveFile(), "Absent save hasSaveFile is false");
        check(service.clearSave(), "clearSave on confirmed missing save returns true");

        // 1. Corrupt file must NOT be modified or deleted by load()
        byte[] corruptBytes1 = "{corrupt-save-payload-1!!!".getBytes(StandardCharsets.UTF_8);
        Files.write(savePath, corruptBytes1);
        check(service.hasSaveFile(), "Corrupt save file detected as existing");
        SaveService.LoadResult badLoad = service.loadResult();
        check(badLoad.getStatus() == SaveService.LoadStatus.MALFORMED, "Corrupt load reports MALFORMED");
        check(Arrays.equals(Files.readAllBytes(savePath), corruptBytes1), "Failed read leaves corrupt save.json untouched");
        check(!Files.exists(dir.resolve("save.json.corrupt")), "Failed read does not mutate disk");

        // 2. Replacing corrupt save preserves exact original bytes in save.json.corrupt before atomic replace
        SaveData good = validSave(MapAsset.VILLAGE, 10f, 10f, 20f, 20f);
        check(service.save(good), "Save succeeds after backing up corrupt file");
        Path corruptBackup1 = dir.resolve("save.json.corrupt");
        check(Files.exists(corruptBackup1), "Corrupt backup created with save.json.* name");
        check(Arrays.equals(Files.readAllBytes(corruptBackup1), corruptBytes1), "Exact original corrupt bytes preserved");
        check(service.load() != null && "VILLAGE".equals(service.load().mapName), "New valid save readable");

        // 3. Second distinct corrupt file preserves to save.json.corrupt.1 without overwriting first backup
        byte[] corruptBytes2 = "{second-corrupt-payload-2???".getBytes(StandardCharsets.UTF_8);
        Files.write(savePath, corruptBytes2);
        check(service.save(good), "Second corrupt replacement succeeds");
        Path corruptBackup2 = dir.resolve("save.json.corrupt.1");
        check(Files.exists(corruptBackup2), "Second distinct corrupt backup created");
        check(Arrays.equals(Files.readAllBytes(corruptBackup1), corruptBytes1), "First corrupt backup not clobbered");
        check(Arrays.equals(Files.readAllBytes(corruptBackup2), corruptBytes2), "Second corrupt backup preserved");

        // 4. Pre-existing save.json.tmp directory/file and save.json.bak file NEVER clobbered or deleted
        Path priorTmp = dir.resolve("save.json.tmp");
        Path priorBak = dir.resolve("save.json.bak");
        Files.createDirectory(priorTmp);
        Files.writeString(priorBak, "user-bak-data", StandardCharsets.UTF_8);
        check(service.save(good), "Save succeeds with pre-existing save.json.tmp directory and save.json.bak file");
        check(Files.isDirectory(priorTmp), "Pre-existing save.json.tmp directory retained after save");
        check("user-bak-data".equals(Files.readString(priorBak, StandardCharsets.UTF_8)), "Pre-existing save.json.bak retained");
        Files.delete(priorTmp);

        Files.writeString(priorTmp, "previous interrupted checkpoint", StandardCharsets.UTF_8);
        check(service.save(good), "Save succeeds with pre-existing save.json.tmp file");
        check("previous interrupted checkpoint".equals(Files.readString(priorTmp, StandardCharsets.UTF_8)),
            "Pre-existing save.json.tmp file retained intact");

        // 5. Pre-existing directory at save.json.corrupt.2 is skipped without deletion
        Path corruptDir = dir.resolve("save.json.corrupt.2");
        Files.createDirectory(corruptDir);
        byte[] corruptBytes3 = "not-json-at-all".getBytes(StandardCharsets.UTF_8);
        Files.write(savePath, corruptBytes3);
        check(service.clearSave(), "clearSave succeeds on corrupt save while skipping corrupt directory");
        check(Files.isDirectory(corruptDir), "Pre-existing save.json.corrupt.2 directory untouched");
        check(!Files.exists(savePath), "clearSave removed corrupt save.json");
        check(Arrays.equals(Files.readAllBytes(dir.resolve("save.json.corrupt.3")), corruptBytes3),
            "clearSave preserved corrupt bytes into next free slot");

        // 6. Dead or non-finite SaveData refused without touching existing good save
        check(service.save(good), "Re-save good file");
        byte[] goodBytesBefore = Files.readAllBytes(savePath);
        check(!service.save(validSave(MapAsset.ICEMAP1, 5f, 5f, 0f, 20f)), "Dead SaveData (HP=0) refused");
        check(!service.save(validSave(MapAsset.ICEMAP1, Float.NaN, 5f, 20f, 20f)), "Non-finite SaveData refused");
        check(!service.save(null), "Null SaveData refused");
        check(Arrays.equals(Files.readAllBytes(savePath), goodBytesBefore), "Good save untouched after refused writes");

        // 7. Portable deterministic failure: save.json is a directory (works on all OSes and as root)
        Path dirTargetDir = dir.resolve("dir_target");
        Files.createDirectories(dirTargetDir);
        Path dirAsSave = dirTargetDir.resolve("save.json");
        Path siblingTmpDir = dirTargetDir.resolve("save.json.tmp");
        Files.createDirectory(dirAsSave);
        Files.createDirectory(siblingTmpDir);
        SaveService dirService = new SaveService(dirAsSave);
        check(dirService.hasSaveFile(), "Directory at save.json stays visible to Continue");
        check(dirService.loadResult().getStatus() == SaveService.LoadStatus.IO_ERROR, "Directory at save.json reports IO_ERROR");
        check(!dirService.save(good), "save fails when target is a directory");
        check(Files.isDirectory(dirAsSave), "Directory target not deleted on failed save");
        check(Files.isDirectory(siblingTmpDir), "Pre-existing save.json.tmp directory NOT deleted on failed save");
        check(!dirService.clearSave(), "clearSave returns false when target is a directory");
        check(Files.isDirectory(dirAsSave), "Directory target not deleted by clearSave");

        // 8. Portable deterministic failure: parent path is a regular file
        Path fileAsParent = dir.resolve("not_a_dir");
        Files.writeString(fileAsParent, "blocker", StandardCharsets.UTF_8);
        SaveService blockedParentService = new SaveService(fileAsParent.resolve("save.json"));
        check(!blockedParentService.save(good), "save fails when parent is a regular file");
        check("blocker".equals(Files.readString(fileAsParent, StandardCharsets.UTF_8)), "Regular file parent untouched");

        // 9. Portable deterministic failure: simulated replace failure protects existing good save & cleans only owned temp
        Path failDir = dir.resolve("sim_fail");
        Files.createDirectories(failDir);
        Path failSave = failDir.resolve("save.json");
        Path failPriorTmp = failDir.resolve("save.json.tmp");
        Files.createDirectory(failPriorTmp);
        SaveService failingService = new SaveService(failSave) {
            boolean failMove = false;
            @Override
            protected void replaceTargetFile(Path ownedTemp, Path target) throws IOException {
                if (failMove) {
                    throw new IOException("simulated disk failure");
                }
                super.replaceTargetFile(ownedTemp, target);
            }
        };
        check(failingService.save(good), "Initial save before simulated move failure");
        byte[] knownGood = Files.readAllBytes(failSave);
        try {
            failingService.getClass().getDeclaredField("failMove").setBoolean(failingService, true);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        SaveData replacement = validSave(MapAsset.ICEMAP1, 2f, 2f, 15f, 20f);
        check(!failingService.save(replacement), "Simulated replace failure returns false");
        check(Arrays.equals(Files.readAllBytes(failSave), knownGood), "Known-good save preserved after simulated replace failure");
        check(Files.isDirectory(failPriorTmp), "Pre-existing save.json.tmp directory preserved after simulated failure");
        check(countMatchingSiblings(failDir, "save.json.tmp.") == 0, "Owned temp file cleaned up after simulated failure");

        // 10. Portable deterministic non-atomic fallback & rollback checks (simulated AtomicMoveNotSupportedException)
        Path nonAtomicDir = dir.resolve("non_atomic");
        Files.createDirectories(nonAtomicDir);
        Path nonAtomicSave = nonAtomicDir.resolve("save.json");
        Path priorBak2 = nonAtomicDir.resolve("save.json.bak");
        Files.writeString(priorBak2, "do-not-clobber-bak", StandardCharsets.UTF_8);

        final int[] moveMode = {0}; // 0=ok, 1=delete+throw, 2=truncate+throw
        final int[] copyMode = {0}; // 0=ok, 1=fail-prep, 2=fail-restore
        final boolean[] moveCalled = {false};
        final String[] lastReplaceError = {null};
        SaveService nonAtomicService = new SaveService(nonAtomicSave) {
            @Override
            protected void replaceTargetFile(Path ownedTemp, Path target) throws IOException {
                lastReplaceError[0] = null;
                try {
                    super.replaceTargetFile(ownedTemp, target);
                } catch (IOException e) {
                    lastReplaceError[0] = e.getMessage();
                    throw e;
                }
            }
            @Override
            protected void moveAtomic(Path source, Path target) throws IOException {
                throw new AtomicMoveNotSupportedException(source.toString(), target.toString(), "simulated");
            }
            @Override
            protected void moveReplacing(Path source, Path target) throws IOException {
                moveCalled[0] = true;
                if (moveMode[0] == 1) {
                    Files.deleteIfExists(target);
                    throw new IOException("simulated non-atomic move failure after delete");
                }
                if (moveMode[0] == 2) {
                    Files.writeString(target, "{partial", StandardCharsets.UTF_8);
                    throw new IOException("simulated non-atomic move failure with truncated target");
                }
                super.moveReplacing(source, target);
            }
            @Override
            protected void copyReplacing(Path source, Path target) throws IOException {
                if (copyMode[0] == 1 && source.equals(nonAtomicSave)) {
                    Files.writeString(target, "{incomplete-bak", StandardCharsets.UTF_8);
                    throw new IOException("simulated backup preparation failure");
                }
                if (copyMode[0] == 2 && target.equals(nonAtomicSave)) {
                    throw new IOException("simulated restore failure");
                }
                super.copyReplacing(source, target);
            }
        };

        // 10a. Normal non-atomic fallback success
        check(nonAtomicService.save(good), "Non-atomic fallback succeeds");
        check("do-not-clobber-bak".equals(Files.readString(priorBak2, StandardCharsets.UTF_8)),
            "Non-atomic fallback does not clobber pre-existing save.json.bak");
        check(countMatchingSiblings(nonAtomicDir, "save.json.bak.") == 0, "Owned rollback sibling cleaned up on success");
        byte[] goodNonAtomic = Files.readAllBytes(nonAtomicSave);

        // 10b. Removed-target rollback restores exact original bytes
        moveMode[0] = 1;
        check(!nonAtomicService.save(replacement), "Non-atomic deleted-target failure returns false");
        check(Arrays.equals(Files.readAllBytes(nonAtomicSave), goodNonAtomic),
            "Non-atomic fallback restores prior save when target was removed");
        check("do-not-clobber-bak".equals(Files.readString(priorBak2, StandardCharsets.UTF_8)),
            "Pre-existing save.json.bak untouched on deleted-target rollback");
        check(countMatchingSiblings(nonAtomicDir, "save.json.tmp.") == 0, "Owned temp cleaned up on deleted-target rollback");
        check(countMatchingSiblings(nonAtomicDir, "save.json.bak.") == 0, "Owned rollback cleaned up on deleted-target rollback");

        // 10c. Truncated-but-existing target rollback restores exact original bytes (R3 rev1 repro)
        moveMode[0] = 2;
        check(!nonAtomicService.save(replacement), "Non-atomic truncated-target failure returns false");
        check(Arrays.equals(Files.readAllBytes(nonAtomicSave), goodNonAtomic),
            "Non-atomic fallback restores exact prior bytes even when partial target remains");
        check("do-not-clobber-bak".equals(Files.readString(priorBak2, StandardCharsets.UTF_8)),
            "Pre-existing save.json.bak untouched on truncated-target rollback");
        check(countMatchingSiblings(nonAtomicDir, "save.json.tmp.") == 0, "Owned temp cleaned up on truncated-target rollback");
        check(countMatchingSiblings(nonAtomicDir, "save.json.bak.") == 0, "Owned rollback cleaned up on truncated-target rollback");

        // 10d. Backup preparation failure never invokes replacement and never restores incomplete backup
        moveMode[0] = 0;
        copyMode[0] = 1;
        moveCalled[0] = false;
        check(!nonAtomicService.save(replacement), "Backup preparation failure returns false");
        check(!moveCalled[0], "Backup preparation failure aborts before moveReplacing");
        check(Arrays.equals(Files.readAllBytes(nonAtomicSave), goodNonAtomic),
            "Original save untouched after backup preparation failure");
        check(countMatchingSiblings(nonAtomicDir, "save.json.bak.") == 0,
            "Incomplete backup cleaned up after backup preparation failure");
        check(countMatchingSiblings(nonAtomicDir, "save.json.tmp.") == 0,
            "Owned temp cleaned up after backup preparation failure");

        // 10e. Failed replacement + failed restoration retains complete recoverable backup and reports path
        moveMode[0] = 2;
        copyMode[0] = 2;
        check(!nonAtomicService.save(replacement), "Failed replacement + failed restore returns false");
        List<Path> retainedBackups = listMatchingSiblings(nonAtomicDir, "save.json.bak.");
        check(retainedBackups.size() == 1, "Complete recoverable backup retained when restore fails");
        check(Arrays.equals(Files.readAllBytes(retainedBackups.get(0)), goodNonAtomic),
            "Retained backup contains exact original bytes");
        check(lastReplaceError[0] != null && lastReplaceError[0].contains(retainedBackups.get(0).toString()),
            "Error message makes retained backup path discoverable");
        check("do-not-clobber-bak".equals(Files.readString(priorBak2, StandardCharsets.UTF_8)),
            "Pre-existing save.json.bak still untouched when restore fails");
        check(countMatchingSiblings(nonAtomicDir, "save.json.tmp.") == 0,
            "Owned temp still cleaned up when restore fails");

        // Reset target from retained backup and verify normal recovery
        Files.move(retainedBackups.get(0), nonAtomicSave, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        check(Arrays.equals(Files.readAllBytes(nonAtomicSave), goodNonAtomic), "Manual recovery from retained backup succeeds");

        // 11. Optional POSIX permission checks (guarded by filesystem capability check; skipped gracefully on Windows/root)
        if (dir.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            Path roDir = dir.resolve("posix_ro");
            Files.createDirectories(roDir);
            Path roSave = roDir.resolve("save.json");
            SaveService roService = new SaveService(roSave);
            check(roService.save(good), "Initial POSIX save succeeds");
            byte[] savedBeforeLock = Files.readAllBytes(roSave);

            Set<PosixFilePermission> origPerms = Files.getPosixFilePermissions(roDir);
            try {
                // Read-only dir: save fails without modifying existing good save
                Files.setPosixFilePermissions(roDir, EnumSet.of(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_EXECUTE
                ));
                if (!Files.isWritable(roDir)) {
                    check(!roService.save(replacement), "POSIX read-only dir blocks save safely");
                    check(Arrays.equals(Files.readAllBytes(roSave), savedBeforeLock), "POSIX good save untouched on failed write");
                    check(countMatchingSiblings(roDir, "save.json.tmp.") == 0, "No owned temp left in read-only dir");
                }

                // No-access dir (000): loadResult must report IO_ERROR (NOT MISSING) and clearSave returns false
                Files.setPosixFilePermissions(roDir, EnumSet.noneOf(PosixFilePermission.class));
                if (!Files.isExecutable(roDir) && !Files.isReadable(roSave)) {
                    check(roService.loadResult().getStatus() == SaveService.LoadStatus.IO_ERROR,
                        "Inaccessible parent dir reports IO_ERROR, not MISSING");
                    check(!roService.clearSave(), "clearSave returns false when parent dir is inaccessible");
                }
            } finally {
                Files.setPosixFilePermissions(roDir, origPerms);
            }

            // Special file (FIFO) must report IO_ERROR without blocking reads or being deleted
            Path fifoDir = dir.resolve("posix_fifo");
            Files.createDirectories(fifoDir);
            Path fifoPath = fifoDir.resolve("save.json");
            try {
                Process p = new ProcessBuilder("mkfifo", fifoPath.toString()).start();
                if (p.waitFor() == 0 && Files.exists(fifoPath)) {
                    SaveService fifoService = new SaveService(fifoPath);
                    check(fifoService.loadResult().getStatus() == SaveService.LoadStatus.IO_ERROR,
                        "Non-regular FIFO reports IO_ERROR without blocking");
                    check(!fifoService.save(good), "save refuses non-regular FIFO target");
                    check(!fifoService.clearSave(), "clearSave refuses non-regular FIFO target");
                    check(Files.exists(fifoPath), "Non-regular FIFO not deleted");
                }
            } catch (IOException | InterruptedException ignored) {
                // Skip gracefully if mkfifo is unavailable
            }
        }
    }

    private static void testMenuAndRetryTransientFailureRecovery(Path dir) throws IOException {
        Files.createDirectories(dir);
        Path savePath = dir.resolve("save.json");
        SaveService saveService = new SaveService(savePath);
        StubGame game = new StubGame(saveService);

        // 1. Transient IO_ERROR on Continue: stays on menu with actionable message and never overwrites save
        SaveData villageHouse = validSave(MapAsset.VILLAGE_HOUSE, 6f, 5f, 20f, 20f);
        check(saveService.save(villageHouse), "Seed VILLAGE_HOUSE save");
        byte[] originalBytes = Files.readAllBytes(savePath);
        Path movedAside = dir.resolve("aside.json");
        Files.move(savePath, movedAside);
        Files.createDirectory(savePath);

        MenuViewModel menuVm = new MenuViewModel(game);
        menuVm.continueGame();
        check(game.lastScreen == null, "IO_ERROR on Continue aborts transition to GameScreen");
        check(!menuVm.getStatusMessage().isBlank(), "IO_ERROR on Continue provides actionable feedback");

        // Failed clearSave on explicit New Game: aborts without starting a fresh session over stuck path
        menuVm.startGame();
        check(game.lastScreen == null && !game.consumeNewGameRequest(),
            "Failed clearSave aborts New Game so stale save cannot persist silently");
        check(!menuVm.getStatusMessage().isBlank(), "Failed clearSave provides actionable feedback");

        // Retry on transient IO_ERROR routes to MenuScreen with status message instead of GameScreen
        GameOverViewModel overVm = new GameOverViewModel(game);
        overVm.retry();
        check(game.lastScreen == MenuScreen.class, "Retry on IO_ERROR returns to MenuScreen safely");
        check(!game.consumeMenuStatusMessage().isBlank(), "Retry on IO_ERROR passes actionable status message");

        // Restore original VILLAGE_HOUSE save -> Continue succeeds and original bytes are intact!
        Files.delete(savePath);
        Files.move(movedAside, savePath);
        game.lastScreen = null;
        menuVm.continueGame();
        check(game.lastScreen == GameScreen.class, "Continue succeeds once transient IO_ERROR clears");
        check(menuVm.getStatusMessage().isEmpty(), "Successful Continue clears status message");
        check(Arrays.equals(Files.readAllBytes(savePath), originalBytes), "Original VILLAGE_HOUSE save untouched");

        // 2. Malformed Continue aborts cleanly without touching file; subsequent explicit New Game backs up & starts fresh
        byte[] badBytes = "{bad-menu-continue".getBytes(StandardCharsets.UTF_8);
        Files.write(savePath, badBytes);
        game.lastScreen = null;
        menuVm.continueGame();
        check(game.lastScreen == null, "Malformed Continue stays on MenuScreen without crash");
        check(!menuVm.getStatusMessage().isBlank(), "Malformed Continue shows actionable feedback");
        check(Arrays.equals(Files.readAllBytes(savePath), badBytes), "Malformed Continue leaves bad save.json intact");

        overVm.retry();
        check(game.lastScreen == MenuScreen.class, "Retry on malformed save returns to MenuScreen");
        check(!game.consumeMenuStatusMessage().isBlank(), "Retry on malformed save shows actionable status");

        game.lastScreen = null;
        menuVm.startGame();
        check(game.lastScreen == GameScreen.class && game.consumeNewGameRequest(),
            "Explicit New Game succeeds after malformed Continue");
        check(!Files.exists(savePath), "Explicit New Game cleared malformed save.json");
        check(Arrays.equals(Files.readAllBytes(dir.resolve("save.json.corrupt")), badBytes),
            "Explicit New Game preserved malformed save backup");

        // 3. Retry on confirmed MISSING save (fresh game died before first checkpoint) enters GameScreen normally
        game.lastScreen = null;
        overVm.retry();
        check(game.lastScreen == GameScreen.class, "Retry on confirmed absent save starts fresh GameScreen");
    }

    private static void testWeaponMatchingAndQuestContinuity() {
        check(ItemSystem.weaponFor(Item.Type.WEAPON_RUSTY_SWORD) == Weapon.RUSTY_SWORD, "Exact enum WEAPON_RUSTY_SWORD");
        check(ItemSystem.weaponFor(Item.Type.WEAPON_SWORD) == Weapon.SWORD, "Exact enum WEAPON_SWORD");
        check(ItemSystem.weaponForItemName("WEAPON_RUSTY_SWORD") == Weapon.RUSTY_SWORD, "Exact name WEAPON_RUSTY_SWORD");
        check(ItemSystem.weaponForItemName("WEAPON_SWORD") == Weapon.SWORD, "Exact name WEAPON_SWORD");
        check(ItemSystem.weaponForItemName("WEAPON_BOW") == Weapon.BOW, "Exact name WEAPON_BOW");
        check(ItemSystem.weaponForItemName("WEAPON_MAGIC_WAND") == Weapon.MAGIC_WAND, "Exact name WEAPON_MAGIC_WAND");
        check(ItemSystem.weaponForItemName("WEAPON_UNKNOWN") == null, "Unknown weapon returns null");
        check(ItemSystem.weaponForItemName(null) == null, "Null weapon returns null");

        World world = new World(Vector2.Zero, true);
        try {
            Engine engine = new Engine();
            StubGame game = new StubGame(null);
            GameViewModel vm = new GameViewModel(game);
            TiledAshleyConfigurator configurator = new TiledAshleyConfigurator(engine, world, null);
            KeyboardController kc = new KeyboardController(GameControllerState.class, engine, null);
            ControllerSystem controllerSystem = new ControllerSystem(game, game.getAudioService(), vm, world, null, kc);
            ItemSystem itemSystem = new ItemSystem(game.getAudioService(), vm);
            engine.addSystem(itemSystem);
            engine.addSystem(controllerSystem);

            QuestManager qm = QuestManager.INSTANCE;
            qm.setConfigurator(configurator);
            qm.setViewModel(vm);
            qm.reset();

            Entity player = createTestPlayer(engine, 10f, 10f);
            CombatState cs = CombatState.MAPPER.get(player);
            Inventory inv = Inventory.MAPPER.get(player);
            Experience xp = Experience.MAPPER.get(player);
            qm.setPlayer(player);

            // Stage 3 partial slime kill restore & completion
            qm.restoreState(3, 2);
            check(qm.getStage() == 3 && qm.getSlimesDefeated() == 2, "Partial slime kill counter restored (2/4)");
            check(qm.getQuestObjective().contains("2/4"), "Quest objective reflects restored partial slime count");
            qm.onSlimeDefeated();
            check(qm.getStage() == 3 && qm.getSlimesDefeated() == 3, "Third slime increments to 3/4");
            qm.onSlimeDefeated();
            check(qm.getStage() == 4 && qm.getSlimesDefeated() == 4, "Fourth slime advances stage 3 -> 4");

            // Regular SWORD already owned at Stage 4 -> stays Stage 5
            cs.unlockWeapon(Weapon.SWORD);
            Entity hunter = addNpc(engine, "tho_san", 10.5f, 10f);
            qm.onTalkToNpc(hunter, player);
            check(qm.getStage() == 5, "Stage 5 does NOT falsely advance when only regular SWORD is owned");
            check(inv.getItemCount(Item.Type.POTION_HEALTH) == 2 && vm.getPotions() == 2,
                "Hunter grants 2 health potions and syncs HUD inventory");
            check(countNpcsNamed(engine, "WEAPON_RUSTY_SWORD") == 1, "Hunter spawned physical rusty sword");
            check(countItemsOfType(engine, Item.Type.JUNGLE_MAP_KEY) == 1, "Hunter spawned physical jungle map key");

            // Picking up BOW at Stage 5 must NOT advance Stage 5
            Entity bowDrop = addNpc(engine, "WEAPON_BOW", 10.2f, 10f);
            Transform.MAPPER.get(hunter).getPosition().set(50f, 50f);
            tapKey(kc, engine, Input.Keys.E);
            check(cs.getUnlockedWeapons().contains(Weapon.BOW), "Picked up BOW");
            check(qm.getStage() == 5, "Picking up BOW does not advance stage 5");
            check(engine.getEntitiesFor(Family.all(Npc.class).get()).indexOf(bowDrop, true) == -1, "Bow pickup removed");

            // Reload / return to VILLAGE at Stage 5 restores unclaimed drops without duplicating
            removeAllPickups(engine);
            Transform.MAPPER.get(hunter).getPosition().set(20f, 20f);
            qm.onEnterMap("VILLAGE", player);
            check(countNpcsNamed(engine, "WEAPON_RUSTY_SWORD") == 1, "Reload at Stage 5 restores unclaimed rusty sword");
            check(countItemsOfType(engine, Item.Type.JUNGLE_MAP_KEY) == 1, "Reload at Stage 5 restores unclaimed jungle key");
            check(inv.getItemCount(Item.Type.POTION_HEALTH) == 2, "Reload does not duplicate hunter potions");

            qm.onEnterMap("VILLAGE", player);
            check(countNpcsNamed(engine, "WEAPON_RUSTY_SWORD") == 1, "No duplicate rusty sword on repeated village enter");
            check(countItemsOfType(engine, Item.Type.JUNGLE_MAP_KEY) == 1, "No duplicate jungle key on repeated village enter");

            // E-key pickup of WEAPON_RUSTY_SWORD unlocks exact RUSTY_SWORD and advances Stage 5 -> 6
            Transform.MAPPER.get(player).getPosition().set(19f, 20f);
            tapKey(kc, engine, Input.Keys.E);
            check(cs.getUnlockedWeapons().contains(Weapon.RUSTY_SWORD), "ControllerSystem unlocks exact RUSTY_SWORD");
            check(qm.getStage() == 6, "Rusty sword pickup advances Stage 5 -> 6");
            check(vm.getUnlockedWeapons().contains("RUSTY_SWORD"), "HUD unlockedWeapons synced after pickup");

            // Missing jungle key AFTER Stage 5 restored on village return without respawning sword
            removeAllPickups(engine);
            qm.onEnterMap("VILLAGE", player);
            check(countNpcsNamed(engine, "WEAPON_RUSTY_SWORD") == 0, "Rusty sword not respawned once owned");
            check(countItemsOfType(engine, Item.Type.JUNGLE_MAP_KEY) == 1, "Missing jungle key after Stage 5 restored");

            Entity keyEntity = findItemOfType(engine, Item.Type.JUNGLE_MAP_KEY);
            Item.MAPPER.get(keyEntity).setCollectedBy(player);
            engine.update(1f / 60f);
            check(inv.getItemCount(Item.Type.JUNGLE_MAP_KEY) == 1 && vm.getJungleMapKeys() == 1,
                "Jungle key picked up and synced to HUD");
            qm.onEnterMap("VILLAGE", player);
            check(countItemsOfType(engine, Item.Type.JUNGLE_MAP_KEY) == 0, "No duplicate jungle key once owned");

            // Pre-quest RUSTY_SWORD acquired BEFORE talking to Hunter at Stage 4 -> advances 4 -> 5 -> 6 immediately
            removeAllPickups(engine);
            Entity prePlayer = createTestPlayer(engine, 30f, 30f);
            CombatState preCs = CombatState.MAPPER.get(prePlayer);
            Inventory preInv = Inventory.MAPPER.get(prePlayer);
            preCs.unlockWeapon(Weapon.RUSTY_SWORD);
            qm.restoreState(4, 4);
            qm.onTalkToNpc(hunter, prePlayer);
            check(qm.getStage() == 6, "Pre-acquired rusty sword immediately advances Stage 4 -> 5 -> 6");
            check(preInv.getItemCount(Item.Type.POTION_HEALTH) == 2, "Hunter still grants 2 potions with pre-acquired sword");
            check(countNpcsNamed(engine, "WEAPON_RUSTY_SWORD") == 0, "No duplicate rusty sword spawned when already owned");
            check(countItemsOfType(engine, Item.Type.JUNGLE_MAP_KEY) == 1, "Hunter still spawns physical jungle key");
            engine.removeEntity(prePlayer);

            // Native NamPhong stages 6..20: Forest Spirit, 3 relics, Gold Key, Chief + Magic Shard, Ice World, Blacksmith Glacial Blade
            removeAllPickups(engine);
            qm.restoreState(6, 4);
            qm.onEnterMap("JUNGLEMAP1", player);
            check(qm.getStage() == 7, "Entering JUNGLEMAP1 advances Stage 6 -> 7");

            Entity spirit = addNpc(engine, "Forest_Spirit", 25f, 25f);
            qm.onTalkToNpc(spirit, player);
            check(qm.getStage() == 8, "Talking to Forest Spirit advances Stage 7 -> 8");

            inv.addItem(Item.Type.COIN, 5);
            inv.addItem(Item.Type.SILVER_CUP, 1);
            inv.addItem(Item.Type.SILVER_KEY, 1);
            qm.onTalkToNpc(spirit, player);
            check(qm.getStage() == 8 && inv.getItemCount(Item.Type.COIN) == 5,
                "Generic COIN money does not qualify as Silver Coin in a new run");

            inv.addItem(Item.Type.SILVER_COIN, 1);
            qm.onTalkToNpc(spirit, player);
            check(qm.getStage() == 9, "Handing 3 silver relics to Forest Spirit advances Stage 8 -> 9");
            check(inv.getItemCount(Item.Type.SILVER_COIN) == 0
                && inv.getItemCount(Item.Type.SILVER_CUP) == 0
                && inv.getItemCount(Item.Type.SILVER_KEY) == 0
                && inv.getItemCount(Item.Type.COIN) == 5,
                "Forest Spirit consumes 1 of each silver relic while preserving unrelated coins");
            check(countItemsOfType(engine, Item.Type.GOLD_KEY) == 1, "Forest Spirit spawns Gold Key");

            // Reload on JUNGLEMAP1 at Stage 9 recovers missing Gold Key without duplicating
            removeAllPickups(engine);
            qm.onEnterMap("JUNGLEMAP1", player);
            check(countItemsOfType(engine, Item.Type.GOLD_KEY) == 1, "Reload at Stage 9 recovers unclaimed Gold Key");
            qm.onEnterMap("JUNGLEMAP1", player);
            check(countItemsOfType(engine, Item.Type.GOLD_KEY) == 1, "Repeated reload does not duplicate Gold Key");

            Entity goldKey = findItemOfType(engine, Item.Type.GOLD_KEY);
            Item.MAPPER.get(goldKey).setCollectedBy(player);
            engine.update(1f / 60f);
            check(inv.getItemCount(Item.Type.GOLD_KEY) == 1 && qm.getStage() == 10,
                "Gold Key pickup advances Stage 9 -> 10");

            // Chief Stage 10 -> 11 rewards +30 coins, +200 XP synced to HUD, and spawns Magic Shard
            Entity chief = addNpc(engine, "truong_lang", 35f, 35f);
            int coinsBeforeChief = inv.getItemCount(Item.Type.COIN);
            qm.onTalkToNpc(chief, player);
            check(qm.getStage() == 11, "Reporting to Chief at Stage 10 advances Stage 10 -> 11");
            check(inv.getItemCount(Item.Type.COIN) == coinsBeforeChief + 30, "Chief rewards +30 coins");
            check(xp.getLevel() == 2 && Math.abs(xp.getXp() - 100f) < 0.01f, "Chief rewards +200 XP");
            check(vm.getLevel() == 2 && vm.getCoins() == coinsBeforeChief + 30, "Chief reward syncs HUD level and coins");
            check(countItemsOfType(engine, Item.Type.MAGIC_SHARD) == 1, "Chief spawns Magic Shard");

            // Reload on VILLAGE at Stage 11 recovers missing Magic Shard without duplicating
            removeAllPickups(engine);
            qm.onEnterMap("VILLAGE", player);
            check(countItemsOfType(engine, Item.Type.MAGIC_SHARD) == 1, "Reload at Stage 11 recovers Magic Shard");
            qm.onEnterMap("VILLAGE", player);
            check(countItemsOfType(engine, Item.Type.MAGIC_SHARD) == 1, "Repeated reload does not duplicate Magic Shard");

            Entity shard = findItemOfType(engine, Item.Type.MAGIC_SHARD);
            Item.MAPPER.get(shard).setCollectedBy(player);
            engine.update(1f / 60f);
            check(inv.getItemCount(Item.Type.MAGIC_SHARD) == 1 && qm.getStage() == 12,
                "Magic Shard pickup advances Stage 11 -> 12");

            // Ice World: Stage 12 -> 13 -> 14 -> 15 -> 16 -> 17 -> 18 -> 19 -> 20
            qm.onEnterMap("ICEMAP1", player);
            check(qm.getStage() == 13, "Entering ICEMAP1 advances Stage 12 -> 13");

            Entity blacksmith = addNpc(engine, "black_smith", 40f, 40f);
            qm.onTalkToNpc(blacksmith, player);
            check(qm.getStage() == 14 && qm.getFrostOreCount() == 0, "Blacksmith starts Frost-Iron Ore quest (Stage 14)");

            // Partial ore restore (3/5) + pickup 2 more -> Stage 15
            qm.restoreState(14, 4, 3, false, false, false);
            check(qm.getStage() == 14 && qm.getFrostOreCount() == 3, "Partial Frost-Iron Ore count restored (3/5)");
            qm.checkFrostOrePickup(player);
            check(qm.getStage() == 14 && qm.getFrostOreCount() == 4, "4th ore keeps Stage 14");
            qm.checkFrostOrePickup(player);
            check(qm.getStage() == 15 && qm.getFrostOreCount() == 5, "5th ore advances Stage 14 -> 15");

            Entity fisherman = addNpc(engine, "fisher_man", 45f, 45f);
            qm.onTalkToNpc(fisherman, player);
            check(qm.getStage() == 16 && qm.isFishingRodSpawned(), "Fisherman starts Stage 16 and spawns rod");
            check(countItemsOfType(engine, Item.Type.HEIRLOOM_FISHING_ROD) == 1, "Fishing Rod spawned once");

            // Reload ICEMAP2 at Stage 16 recovers missing rod without duplicates
            removeAllPickups(engine);
            qm.onEnterMap("ICEMAP2", player);
            check(countItemsOfType(engine, Item.Type.HEIRLOOM_FISHING_ROD) == 1, "ICEMAP2 reload recovers Fishing Rod");
            qm.onEnterMap("ICEMAP2", player);
            check(countItemsOfType(engine, Item.Type.HEIRLOOM_FISHING_ROD) == 1, "No duplicate Fishing Rod on reload");

            Entity rod = findItemOfType(engine, Item.Type.HEIRLOOM_FISHING_ROD);
            Item.MAPPER.get(rod).setCollectedBy(player);
            engine.update(1f / 60f);
            check(inv.getItemCount(Item.Type.HEIRLOOM_FISHING_ROD) == 1 && qm.getStage() == 17,
                "Fishing Rod pickup advances Stage 16 -> 17");

            qm.onTalkToNpc(fisherman, player);
            check(qm.getStage() == 18 && inv.getItemCount(Item.Type.HEIRLOOM_FISHING_ROD) == 0,
                "Returning rod to Fisherman removes rod and advances Stage 17 -> 18");
            check(countItemsOfType(engine, Item.Type.SACRED_SPRING_WATER) == 1, "Fisherman spawns Sacred Spring Water");

            Entity water = findItemOfType(engine, Item.Type.SACRED_SPRING_WATER);
            Item.MAPPER.get(water).setCollectedBy(player);
            engine.update(1f / 60f);
            check(inv.getItemCount(Item.Type.SACRED_SPRING_WATER) == 1 && qm.isHasSacredSpringWater(),
                "Sacred Spring Water pickup sets hasSacredSpringWater even at Stage 18");

            // Frozen Heart drop & reload recovery without duplicates
            removeAllPickups(engine);
            qm.onEnterMap("ICEMAP1", player);
            check(countItemsOfType(engine, Item.Type.FROZEN_HEART) == 0, "No heart until the sprite falls");
            qm.onSnowSpriteDefeated(12f, 3f);
            check(countItemsOfType(engine, Item.Type.FROZEN_HEART) == 1, "Snow Sprite drops one heart");
            removeAllPickups(engine);
            qm.onEnterMap("ICEMAP1", player);
            check(countItemsOfType(engine, Item.Type.FROZEN_HEART) == 1, "Reload restores pending heart");
            qm.onEnterMap("ICEMAP1", player);
            check(countItemsOfType(engine, Item.Type.FROZEN_HEART) == 1, "No duplicate Frozen Heart on reload");

            Entity heart = findItemOfType(engine, Item.Type.FROZEN_HEART);
            Item.MAPPER.get(heart).setCollectedBy(player);
            engine.update(1f / 60f);
            check(inv.getItemCount(Item.Type.FROZEN_HEART) == 1 && qm.isHasFrozenHeart() && qm.getStage() == 19,
                "Frozen Heart pickup sets flag and advances Stage 18 -> 19");

            // Blacksmith Stage 19 -> 20 forges Glacial Blade (WEAPON_SWORD, NOT WEAPON_RUSTY_SWORD!)
            removeAllPickups(engine);
            Entity forgePlayer = createTestPlayer(engine, 40f, 40f);
            CombatState forgeCs = CombatState.MAPPER.get(forgePlayer);
            forgeCs.unlockWeapon(Weapon.RUSTY_SWORD); // owns rusty sword, NOT SWORD
            qm.onTalkToNpc(blacksmith, forgePlayer);
            check(qm.getStage() == 20, "Blacksmith at Stage 19 advances to final Stage 20");
            check(countNpcsNamed(engine, "WEAPON_SWORD") == 1,
                "Stage 19 Blacksmith spawns WEAPON_SWORD (Glacial Blade)");
            check(countNpcsNamed(engine, "WEAPON_RUSTY_SWORD") == 0,
                "Stage 19 Blacksmith does NOT spawn rusty sword");
            qm.onEnterMap("ICEMAP3", forgePlayer);
            check(countNpcsNamed(engine, "WEAPON_SWORD") == 1,
                "ICEMAP3 reload does not duplicate forged Glacial Blade");
            removeAllPickups(engine);
            qm.onEnterMap("ICEMAP3", forgePlayer);
            check(countNpcsNamed(engine, "WEAPON_SWORD") == 1,
                "ICEMAP3 reload recovers unclaimed forged Glacial Blade");
            Inventory forgeInv = Inventory.MAPPER.get(forgePlayer);
            check(!GameScreen.isPortalAllowed(MapAsset.ICEMAP3, MapAsset.DUNGEONMAP2, inv, forgeCs, 20, 5),
                "Unclaimed blade blocks dungeon entry");
            forgeCs.unlockWeapon(Weapon.SWORD);
            check(!GameScreen.isPortalAllowed(MapAsset.ICEMAP3, MapAsset.DUNGEONMAP2, forgeInv, forgeCs, 20, 5),
                "Missing Golden Key blocks dungeon entry");
            forgeInv.addItem(Item.Type.GOLD_KEY, 1);
            check(!GameScreen.isPortalAllowed(MapAsset.ICEMAP3, MapAsset.DUNGEONMAP2, forgeInv, forgeCs, 19, 5),
                "A pre-owned sword does not skip the forge");
            check(GameScreen.isPortalAllowed(MapAsset.ICEMAP3, MapAsset.DUNGEONMAP2, forgeInv, forgeCs, 20, 5),
                "Key and forged blade allow entry even with another weapon selected");
            qm.onTalkToNpc(blacksmith, forgePlayer);
            check(forgeInv.getItemCount(Item.Type.COIN) == 10, "Forge reward cannot repeat");
            removeAllPickups(engine);
            qm.onEnterMap("ICEMAP3", forgePlayer);
            check(countNpcsNamed(engine, "WEAPON_SWORD") == 0,
                "No duplicate Glacial Blade once WEAPON_SWORD is owned");
            qm.restoreState(13, 4, 0, false, false, false);
            Entity trainer = addNpc(engine, "FighterWhite", 31f, 31f);
            qm.onTalkToNpc(trainer, player);
            check(countNpcsNamed(engine, "WEAPON_BOW") == 0, "Already owned bow not offered again");
            qm.onTalkToNpc(trainer, forgePlayer);
            qm.onTalkToNpc(trainer, forgePlayer);
            engine.removeEntity(forgePlayer);
            check(countNpcsNamed(engine, "WEAPON_BOW") == 1, "Only one offered bow");
            inv.addItem(Item.Type.FROST_IRON_ORE, 5);
            qm.onTalkToNpc(blacksmith, player);
            check(qm.getStage() == 15, "Five prior ore contacts count at acceptance");
            qm.restoreState(18, 4, 5, false, false, true);
            inv.setItemCount(Item.Type.FROZEN_HEART, 0);
            inv.setItemCount(Item.Type.SACRED_SPRING_WATER, 0);
            qm.onSnowSpriteDefeated(12f, 3f);
            qm.onEnterMap("ICEMAP1", player);
            check(countItemsOfType(engine, Item.Type.FROZEN_HEART) == 0, "Defeat alone cannot skip water");
            qm.onEnterMap("ICEMAP2", player);
            Entity missedWater = findItemOfType(engine, Item.Type.SACRED_SPRING_WATER);
            check(missedWater != null, "Fisherman restores missed water");
            Item.MAPPER.get(missedWater).setCollectedBy(player);
            engine.update(1f / 60f);
            qm.onTalkToNpc(fisherman, player);
            qm.onTalkToNpc(fisherman, player);
            check(countNpcsNamed(engine, "WEAPON_MAGIC_WAND") == 1, "Wand offer appears once after water");
            qm.onEnterMap("ICEMAP1", player);
            check(countItemsOfType(engine, Item.Type.FROZEN_HEART) == 1, "Early kill recovers after taking water");

            qm.restoreState(20, 4);
            qm.onEnterMap("ICEMAP3", player);
            qm.onGuardianDefeated();
            check(qm.getDungeonProgress() == 0, "Other maps cannot unlock the guardian cache");
            qm.onEnterMap("DUNGEONMAP3", player);
            check(!qm.claimGuardianCache(player) && !qm.canLeaveSanctum(), "Living guardian seals the chest and gate");
            qm.onGuardianDefeated();
            check(!qm.claimGuardianCache(player) && !qm.canLeaveSanctum(), "Victory requires collecting the leaf");
            inv.addItem(Item.Type.LAUREL_LEAF, 1);
            qm.onLaurelPickup(player);
            qm.restoreState(20, 4);
            qm.onEnterMap("DUNGEONMAP3", player);
            check(qm.getDungeonProgress() == 1, "Legacy leaf restores victory");
            int beforeLoot = inv.getItemCount(Item.Type.COIN);
            check(qm.claimGuardianCache(player) && qm.canLeaveSanctum(), "Leaf opens the treasure and gate");
            check(!qm.claimGuardianCache(player) && inv.getItemCount(Item.Type.COIN) == beforeLoot + 50,
                "Guardian chest pays exactly once");
            qm.onEnterMap("VILLAGE", player);
            Entity healer = addNpc(engine, "Monk", 47f, 37f);
            qm.onTalkToNpc(healer, player);
            check(qm.getDungeonProgress() == 3 && inv.getItemCount(Item.Type.LAUREL_LEAF) == 0,
                "Monk uses the leaf for the cure");
            qm.onTalkToNpc(healer, player);
            check(qm.getQuestTitle().equals("The Village Is Healed") && inv.getItemCount(Item.Type.COIN) == beforeLoot + 50,
                "Repeat visits retain the ending");

            // New Game reset clears ALL quest progression, partial counters, and ice flags
            qm.reset();
            check(qm.getStage() == 0 && qm.getSlimesDefeated() == 0 && qm.getDungeonProgress() == 0
                && qm.getFrostOreCount() == 0 && !qm.isHasSacredSpringWater()
                && !qm.isHasFrozenHeart() && !qm.isFishingRodSpawned(),
                "QuestManager.reset clears stage, slimesDefeated, and all ice quest state");
        } finally {
            world.dispose();
        }
    }

    private static void testNativeNamPhongSaveRoundTripAndValidation(Path dir) throws IOException {
        Files.createDirectories(dir);
        Path savePath = dir.resolve("save.json");
        SaveService service = new SaveService(savePath);

        // 1. Full NamPhong native SaveData round-trip (stages 0-20, all 15 item counts, ice flags, exact Long.MAX_VALUE respawnTimes)
        SaveData nativeSave = new SaveData();
        nativeSave.playerX = 34.25f;
        nativeSave.playerY = 18.75f;
        nativeSave.playerHp = 22f;
        nativeSave.playerMaxHp = 28f;
        nativeSave.playerXp = 140f;
        nativeSave.playerLevel = 4;
        nativeSave.mapName = MapAsset.ICEMAP3.name();
        nativeSave.playerPotions = 3;
        nativeSave.playerCoins = 42;
        nativeSave.playerKeys = 1;
        nativeSave.playerGoldKeys = 1;
        nativeSave.playerSilverKeys = 1;
        nativeSave.playerSoothingHerbs = 2;
        nativeSave.playerJungleMapKeys = 1;
        nativeSave.playerSilverCups = 1;
        nativeSave.playerHeartContainers = 2;
        nativeSave.playerLaurelLeaves = 1;
        nativeSave.playerMagicShards = 1;
        nativeSave.playerFrostOres = 4;
        nativeSave.playerFishingRods = 1;
        nativeSave.playerSacredWaters = 1;
        nativeSave.playerFrozenHearts = 1;
        nativeSave.questStage = 18;
        nativeSave.slimesDefeated = 4;
        nativeSave.unlockedWeapons = List.of("FIST", "RUSTY_SWORD", "SWORD", "BOW", "MAGIC_WAND");
        nativeSave.currentWeaponIndex = 2;
        nativeSave.frostOreCount = 5;
        nativeSave.hasSacredSpringWater = true;
        nativeSave.hasFrozenHeart = false;
        nativeSave.fishingRodSpawned = true;
        nativeSave.snowSpriteDefeated = true;
        nativeSave.bowTrainingOffered = true;
        nativeSave.wandRewardOffered = true;
        nativeSave.respawnTimes = new HashMap<>();
        nativeSave.respawnTimes.put("VILLAGE_104", Long.MAX_VALUE);
        nativeSave.respawnTimes.put("JUNGLEMAP3_12", 1766424000123L);
        nativeSave.respawnTimes.put("VILLAGE_99", 0L);

        check(service.save(nativeSave), "Full NamPhong SaveData saves atomically");
        String written = Files.readString(savePath, StandardCharsets.UTF_8);
        check(!written.contains("\"class\""), "Native save emits no reflective class metadata");
        check(written.contains("9223372036854775807"), "Serialized JSON preserves exact Long.MAX_VALUE digits");
        check(written.contains("1766424000123"), "Serialized JSON preserves exact epoch millis");

        SaveService.LoadResult rtRes = service.loadResult();
        check(rtRes.isSuccess() && rtRes.getMapAsset() == MapAsset.ICEMAP3, "Native save loads back cleanly");
        SaveData rt = rtRes.getData();
        check(rt.questStage == 18, "Quest stage 18 preserved without truncation to 11");
        check(rt.playerSilverCups == 1 && rt.playerHeartContainers == 2
            && rt.playerLaurelLeaves == 1 && rt.playerMagicShards == 1, "NamPhong relics/items preserved");
        check(rt.playerFrostOres == 4 && rt.playerFishingRods == 1
            && rt.playerSacredWaters == 1 && rt.playerFrozenHearts == 1, "Carried Ice World inventory items preserved");
        check(rt.frostOreCount == 5 && rt.hasSacredSpringWater && !rt.hasFrozenHeart && rt.fishingRodSpawned,
            "Ice World quest flags preserved");
        check(rt.snowSpriteDefeated && rt.bowTrainingOffered && rt.wandRewardOffered, "Ice extras survive save");
        check(Long.valueOf(Long.MAX_VALUE).equals(rt.respawnTimes.get("VILLAGE_104")),
            "Exact Long.MAX_VALUE respawnTime preserved across round-trip");
        check(Long.valueOf(1766424000123L).equals(rt.respawnTimes.get("JUNGLEMAP3_12")),
            "Exact epoch millis respawnTime preserved across round-trip");
        check(Long.valueOf(0L).equals(rt.respawnTimes.get("VILLAGE_99")),
            "Zero respawnTime preserved across round-trip");
        check(rt.unlockedWeapons.equals(List.of("FIST", "RUSTY_SWORD", "SWORD", "BOW", "MAGIC_WAND"))
            && rt.currentWeaponIndex == 2, "All 5 weapons and selection preserved");

        // 2. Original NamPhong f9116a8 LibGDX minimal JSON (unquoted keys, HashMap/Long/ArrayList class tags, stage 20)
        SaveData gdxNative = new SaveData();
        gdxNative.mapName = "ICEMAP2";
        gdxNative.playerX = 12f;
        gdxNative.playerY = 9f;
        gdxNative.playerHp = 20f;
        gdxNative.playerMaxHp = 24f;
        gdxNative.playerSilverCups = 1;
        gdxNative.playerHeartContainers = 1;
        gdxNative.playerLaurelLeaves = 1;
        gdxNative.playerMagicShards = 1;
        gdxNative.questStage = 20;
        gdxNative.frostOreCount = 5;
        gdxNative.hasSacredSpringWater = true;
        gdxNative.hasFrozenHeart = true;
        gdxNative.fishingRodSpawned = true;
        gdxNative.unlockedWeapons = new ArrayList<>(List.of("FIST", "RUSTY_SWORD", "SWORD"));
        gdxNative.currentWeaponIndex = 2;
        gdxNative.respawnTimes = new HashMap<>();
        gdxNative.respawnTimes.put("VILLAGE_22", Long.MAX_VALUE);
        gdxNative.respawnTimes.put("VILLAGE_23", 1766424999999L);

        String minimalGdxJson = new Json().toJson(gdxNative);
        Files.writeString(savePath, minimalGdxJson, StandardCharsets.UTF_8);
        SaveService.LoadResult gdxRes = service.loadResult();
        check(gdxRes.isSuccess(), "Original LibGDX minimal JSON with respawnTimes loads cleanly");
        SaveData gdxLoaded = gdxRes.getData();
        check(gdxLoaded.questStage == 20 && gdxLoaded.frostOreCount == 5
            && gdxLoaded.hasSacredSpringWater && gdxLoaded.hasFrozenHeart && gdxLoaded.fishingRodSpawned,
            "LibGDX minimal JSON preserves stage 20 and all ice fields");
        check(Long.valueOf(Long.MAX_VALUE).equals(gdxLoaded.respawnTimes.get("VILLAGE_22"))
            && Long.valueOf(1766424999999L).equals(gdxLoaded.respawnTimes.get("VILLAGE_23"))
            && !gdxLoaded.respawnTimes.containsKey("class"),
            "LibGDX minimal JSON parses exact Long.MAX_VALUE and skips class discriminator without reflection");

        check(gdxLoaded.dungeonProgress == 0, "Native saves default to the original dungeon state");
        for (int progress : new int[]{1, 2, 3, -1, 4}) {
            gdxLoaded.dungeonProgress = progress;
            check(service.save(gdxLoaded) && service.loadResult().getData().dungeonProgress ==
                (progress >= 1 && progress <= 3 ? progress : 0), "Sanctum state round-trip " + progress);
        }

        // 3. Legacy main (5c0f5f7) save shape (no respawnTimes, no ice flags, stage 7, slimesDefeated=2)
        String mainShape = "{\"mapName\":\"JUNGLEMAP1\",\"playerX\":6,\"playerY\":5,\"playerHp\":16,\"playerMaxHp\":20,\"questStage\":7,\"slimesDefeated\":2,\"unlockedWeapons\":[\"FIST\",\"RUSTY_SWORD\"],\"currentWeaponIndex\":1}";
        SaveService.LoadResult mainRes = SaveService.parseAndValidate(mainShape);
        check(mainRes.isSuccess() && mainRes.getMapAsset() == MapAsset.JUNGLEMAP1, "Legacy main save shape loads cleanly");
        check(mainRes.getData().questStage == 7 && mainRes.getData().slimesDefeated == 2
            && mainRes.getData().respawnTimes.isEmpty() && mainRes.getData().frostOreCount == 0
            && !mainRes.getData().hasSacredSpringWater && !mainRes.getData().hasFrozenHeart,
            "Legacy main save preserves stage 7 natively and defaults missing NamPhong fields safely");

        // 4. Malformed NamPhong additions rejected cleanly without reflection or crash
        String[] badNativePayloads = {
            "{\"mapName\":\"VILLAGE\",\"respawnTimes\":[]}",
            "{\"mapName\":\"VILLAGE\",\"respawnTimes\":\"bad\"}",
            "{\"mapName\":\"VILLAGE\",\"respawnTimes\":{\"VILLAGE_1\":-1}}",
            "{\"mapName\":\"VILLAGE\",\"respawnTimes\":{\"VILLAGE_1\":12.5}}",
            "{\"mapName\":\"VILLAGE\",\"respawnTimes\":{\"VILLAGE_1\":1e30}}",
            "{\"mapName\":\"VILLAGE\",\"respawnTimes\":{\"VILLAGE_1\":\"forever\"}}",
            "{\"mapName\":\"VILLAGE\",\"respawnTimes\":{\"VILLAGE_1\":null}}",
            "{\"mapName\":\"VILLAGE\",\"respawnTimes\":{\"   \":100}}",
            "{\"mapName\":\"VILLAGE\",\"respawnTimes\":{\"VILLAGE_1\":{\"class\":\"java.lang.Long\",\"extra\":1,\"value\":10}}}",
            "{\"mapName\":\"VILLAGE\",\"respawnTimes\":{\"VILLAGE_1\":{\"class\":\"java.lang.Long\"}}}",
            "{\"mapName\":\"VILLAGE\",\"hasSacredSpringWater\":\"true\"}",
            "{\"mapName\":\"VILLAGE\",\"hasFrozenHeart\":1}",
            "{\"mapName\":\"VILLAGE\",\"fishingRodSpawned\":\"yes\"}",
            "{\"mapName\":\"VILLAGE\",\"frostOreCount\":2.5}",
            "{\"mapName\":\"VILLAGE\",\"playerMagicShards\":\"one\"}"
        };
        for (String bad : badNativePayloads) {
            SaveService.LoadResult r = SaveService.parseAndValidate(bad);
            check(r.getStatus() == SaveService.LoadStatus.MALFORMED, "Malformed native addition rejected: " + bad);
        }

        // Untrusted class inside respawnTimes never instantiated while valid entry loads
        String evilRespawnClass = "{\"mapName\":\"VILLAGE\",\"respawnTimes\":{\"class\":\"non.existent.EvilMap\",\"VILLAGE_5\":{\"class\":\"non.existent.EvilLong\",\"value\":9223372036854775807}}}";
        SaveService.LoadResult evilRes = SaveService.parseAndValidate(evilRespawnClass);
        check(evilRes.isSuccess() && Long.valueOf(Long.MAX_VALUE).equals(evilRes.getData().respawnTimes.get("VILLAGE_5")),
            "Untrusted class tags inside respawnTimes ignored without reflective loading");

        // RespawnState respects restored Long.MAX_VALUE and clears cleanly on null (New Game)
        RespawnState.getInstance().setEntityRespawnTimes(rt.respawnTimes);
        check(RespawnState.getInstance().isRespawning("VILLAGE_104"),
            "Restored Long.MAX_VALUE entry stays permanently respawning/looted");
        RespawnState.getInstance().setEntityRespawnTimes(null);
        check(!RespawnState.getInstance().isRespawning("VILLAGE_104"),
            "Clearing RespawnState on New Game removes stale respawn entries");
    }

    private static void testRealVillageMapAndMagicShardFlow() throws Exception {
        // 1. Inspect actual authored assets/maps/objects.tsx and assets/maps/village.tmx
        Document objectsDoc = parseResourceXml("maps/objects.tsx");
        int stationaryNpcs = 0;
        int magicShardLocalId = -1;
        int herbLocalId = -1;
        int slimeLocalId = -1;
        int chiefLocalId = -1;
        int hunterLocalId = -1;
        NodeList tiles = objectsDoc.getElementsByTagName("tile");
        for (int i = 0; i < tiles.getLength(); i++) {
            Element tile = (Element) tiles.item(i);
            int id = Integer.parseInt(tile.getAttribute("id"));
            NodeList props = tile.getElementsByTagName("property");
            for (int j = 0; j < props.getLength(); j++) {
                Element prop = (Element) props.item(j);
                String name = prop.getAttribute("name");
                String val = prop.getAttribute("value");
                if ("itemType".equals(name) && "MAGIC_SHARD".equals(val)) magicShardLocalId = id;
                if ("itemType".equals(name) && "SOOTHING_HERB".equals(val)) herbLocalId = id;
                if ("npcName".equals(name) && "truong_lang".equals(val)) chiefLocalId = id;
                if ("npcName".equals(name) && "tho_san".equals(val)) hunterLocalId = id;
            }
            NodeList imgs = tile.getElementsByTagName("image");
            if (id >= 10 && id <= 13) {
                // These four NPCs use their planted 32px Tiled poses. Their atlas idles included walk frames.
                Element image = (Element) imgs.item(0);
                check("32".equals(image.getAttribute("width")) && "32".equals(image.getAttribute("height")),
                    "Village NPC keeps the original frame size " + id);
                for (int j = 0; j < props.getLength(); j++) {
                    check(!"animation".equals(((Element) props.item(j)).getAttribute("name")),
                        "Stationary village NPC does not cycle walk frames " + id);
                }
                stationaryNpcs++;
            }
            if (imgs.getLength() > 0 && ((Element) imgs.item(0)).getAttribute("source").endsWith("slime.png")) {
                slimeLocalId = id;
            }
        }
        check(stationaryNpcs == 4, "Four stationary village NPC tiles");
        check(magicShardLocalId == 40, "objects.tsx retains MAGIC_SHARD at local tile 40");

        Document villageDoc = parseResourceXml("maps/village.tmx");
        int objectsFirstGid = -1;
        NodeList tilesets = villageDoc.getElementsByTagName("tileset");
        for (int i = 0; i < tilesets.getLength(); i++) {
            Element ts = (Element) tilesets.item(i);
            if ("objects.tsx".equals(ts.getAttribute("source"))) {
                objectsFirstGid = Integer.parseInt(ts.getAttribute("firstgid"));
                break;
            }
        }
        check(objectsFirstGid > 0, "village.tmx references objects.tsx");

        int magicShardObjects = 0;
        int herbObjects = 0;
        int slimeObjects = 0;
        boolean hasChief = false;
        boolean hasHunter = false;
        boolean hasCheckpoint = false;
        boolean hasNorthPortal = false;
        boolean hasSouthPortal = false;
        boolean hasHousePortal = false;
        float chiefWorldX = 0f;
        float chiefWorldY = 0f;
        int mapHeightPx = Integer.parseInt(villageDoc.getDocumentElement().getAttribute("height"))
            * Integer.parseInt(villageDoc.getDocumentElement().getAttribute("tileheight"));

        NodeList objs = villageDoc.getElementsByTagName("object");
        for (int i = 0; i < objs.getLength(); i++) {
            Element obj = (Element) objs.item(i);
            String objName = obj.getAttribute("name");
            if ("checkpoint_trigger".equals(objName)) hasCheckpoint = true;
            if ("portal_trigger".equals(objName)) {
                NodeList props = obj.getElementsByTagName("property");
                for (int j = 0; j < props.getLength(); j++) {
                    Element p = (Element) props.item(j);
                    if ("targetMap".equals(p.getAttribute("name"))) {
                        String target = p.getAttribute("value");
                        if ("ICEMAP1".equals(target)) hasNorthPortal = true;
                        if ("JUNGLEMAP1".equals(target)) hasSouthPortal = true;
                        if ("VILLAGE_HOUSE".equals(target)) hasHousePortal = true;
                    }
                }
            }
            if (obj.hasAttribute("gid")) {
                int localId = Integer.parseInt(obj.getAttribute("gid")) - objectsFirstGid;
                if (localId == magicShardLocalId) magicShardObjects++;
                if (localId == herbLocalId) herbObjects++;
                if (localId == slimeLocalId) slimeObjects++;
                if (localId == chiefLocalId) {
                    hasChief = true;
                    chiefWorldX = Float.parseFloat(obj.getAttribute("x")) * GdxGame.UNIT_SCALE;
                    chiefWorldY = (mapHeightPx - Float.parseFloat(obj.getAttribute("y"))) * GdxGame.UNIT_SCALE;
                }
                if (localId == hunterLocalId) hasHunter = true;
            }
        }

        check(magicShardObjects == 0, "Real village.tmx contains 0 static MAGIC_SHARD placements");
        check(hasChief && hasHunter && hasCheckpoint, "Real village.tmx retains Chief, Hunter, and checkpoint_trigger");
        check(herbObjects == 5 && slimeObjects == 4, "Real village.tmx retains 5 timed herbs and 4 timed slimes");
        check(hasNorthPortal && hasSouthPortal && hasHousePortal, "Real village.tmx retains all 3 portals");

        // 2. Exercise full Chief Magic Shard reward, pre-owned, missed-reward reload, stage 11 recovery, and later-stage replacement
        World world = new World(Vector2.Zero, true);
        try {
            Engine engine = new Engine();
            StubGame game = new StubGame(null);
            GameViewModel vm = new GameViewModel(game);
            TiledAshleyConfigurator configurator = new TiledAshleyConfigurator(engine, world, null);
            ItemSystem itemSystem = new ItemSystem(game.getAudioService(), vm);
            engine.addSystem(itemSystem);

            QuestManager qm = QuestManager.INSTANCE;
            qm.setConfigurator(configurator);
            qm.setViewModel(vm);
            qm.reset();

            Entity chief = addNpc(engine, "truong_lang", chiefWorldX, chiefWorldY);
            Entity player = createTestPlayer(engine, chiefWorldX, chiefWorldY - 1f);
            Inventory inv = Inventory.MAPPER.get(player);
            Experience xp = Experience.MAPPER.get(player);

            // Fresh game (stages 0..9): entering VILLAGE spawns 0 shards
            for (int st = 0; st <= 9; st++) {
                qm.restoreState(st, st >= 4 ? 4 : 0);
                qm.onEnterMap("VILLAGE", player);
                check(countItemsOfType(engine, Item.Type.MAGIC_SHARD) == 0,
                    "No Magic Shard spawned on VILLAGE before Chief report (stage=" + st + ")");
            }

            // Case A: Stage 10 with 0 shards -> report grants reward once, spawns physical shard beside Chief, guides player
            qm.restoreState(10, 4);
            qm.onTalkToNpc(chief, player);
            check(qm.getStage() == 11, "Stage 10 report with 0 shards advances to Stage 11");
            check(inv.getItemCount(Item.Type.COIN) == 30, "Stage 10 report grants +30 coins");
            check(xp.getLevel() == 2 && Math.abs(xp.getXp() - 100f) < 0.01f, "Stage 10 report grants +200 XP");
            check(countItemsOfType(engine, Item.Type.MAGIC_SHARD) == 1,
                "Stage 10 report spawns exactly 1 physical Magic Shard beside Chief");
            Entity spawnedShard = findItemOfType(engine, Item.Type.MAGIC_SHARD);
            Transform shardT = Transform.MAPPER.get(spawnedShard);
            checkNear(shardT.getPosition().x, chiefWorldX + 1f, 0.01f, "Magic Shard spawns right beside Chief X");
            checkNear(shardT.getPosition().y, chiefWorldY, 0.01f, "Magic Shard spawns right beside Chief Y");
            String reportLines = String.join(" ", Npc.MAPPER.get(chief).getDialogue());
            check(reportLines.contains("Magic Shard") && reportLines.contains("northern portal"),
                "Chief stage 10 dialogue directs player to pick up the Magic Shard and use the northern portal");

            // Reload before physical pickup at Stage 11 restores shard without duplicating or re-granting XP/coins
            removeAllPickups(engine);
            qm.onEnterMap("VILLAGE", player);
            check(qm.getStage() == 11, "Stage 11 reload with 0 shards stays Stage 11");
            check(countItemsOfType(engine, Item.Type.MAGIC_SHARD) == 1,
                "Stage 11 reload restores unclaimed Magic Shard beside Chief");
            qm.onEnterMap("VILLAGE", player);
            qm.onTalkToNpc(chief, player);
            check(countItemsOfType(engine, Item.Type.MAGIC_SHARD) == 1,
                "Repeated reload/talk at Stage 11 never duplicates Magic Shard");
            check(inv.getItemCount(Item.Type.COIN) == 30 && xp.getLevel() == 2,
                "Repeated talk at Stage 11 grants no second coins or XP");

            // Collect physical shard -> advances 11 -> 12; re-entering VILLAGE spawns no duplicate
            Entity restoredShard = findItemOfType(engine, Item.Type.MAGIC_SHARD);
            Item.MAPPER.get(restoredShard).setCollectedBy(player);
            engine.update(1f / 60f);
            check(inv.getItemCount(Item.Type.MAGIC_SHARD) == 1 && qm.getStage() == 12,
                "Collecting physical Magic Shard advances Stage 11 -> 12");
            qm.onEnterMap("VILLAGE", player);
            qm.onTalkToNpc(chief, player);
            check(countItemsOfType(engine, Item.Type.MAGIC_SHARD) == 0,
                "No duplicate Magic Shard spawned after pickup");
            check(inv.getItemCount(Item.Type.COIN) == 30 && xp.getLevel() == 2,
                "Talking to Chief at Stage 12 grants no second coins or XP");

            // Case B: Stage 10 pre-owned shard -> stays Stage 10 on load, advances 10 -> 12 ONLY after Chief report, no duplicate
            Entity prePlayer = createTestPlayer(engine, chiefWorldX, chiefWorldY - 1f);
            Inventory preInv = Inventory.MAPPER.get(prePlayer);
            Experience preXp = Experience.MAPPER.get(prePlayer);
            preInv.addItem(Item.Type.MAGIC_SHARD, 1);
            qm.restoreState(10, 4);
            qm.onEnterMap("VILLAGE", prePlayer);
            check(qm.getStage() == 10, "Pre-owned shard at Stage 10 does NOT auto-advance before Chief report");
            check(!GameScreen.isPortalAllowed(MapAsset.VILLAGE, MapAsset.ICEMAP1, preInv, qm.getStage()),
                "Pre-owned shard at Stage 10 cannot open north gate before Chief report");

            qm.onTalkToNpc(chief, prePlayer);
            check(qm.getStage() == 12, "Stage 10 owner advances directly 10 -> 12 after reporting to Chief");
            check(countItemsOfType(engine, Item.Type.MAGIC_SHARD) == 0,
                "Stage 10 owner does NOT get a duplicate physical Magic Shard");
            check(preInv.getItemCount(Item.Type.COIN) == 30 && preXp.getLevel() == 2,
                "Stage 10 owner receives +30 coins and +200 XP once");
            String preReportLines = String.join(" ", Npc.MAPPER.get(chief).getDialogue());
            check(preReportLines.contains("already carry a Magic Shard") && preReportLines.contains("northern portal"),
                "Chief dialogue matches pre-owned shard state and northern portal next step");
            check(GameScreen.isPortalAllowed(MapAsset.VILLAGE, MapAsset.ICEMAP1, preInv, qm.getStage()),
                "North gate opens after Stage 10 owner reports to Chief");

            // Repeated talk at Stage 12 grants no second coins or XP
            qm.onTalkToNpc(chief, prePlayer);
            check(preInv.getItemCount(Item.Type.COIN) == 30 && preXp.getLevel() == 2,
                "Follow-up talk at Stage 12 grants no second coins or XP");

            // Case C: Stage 11 pre-owned shard (legacy stuck save) recovers 11 -> 12 on load AND on Chief talk with no second reward
            qm.restoreState(11, 4);
            qm.onEnterMap("VILLAGE", prePlayer);
            check(qm.getStage() == 12, "Stage 11 owner recovers 11 -> 12 on VILLAGE load");
            check(preInv.getItemCount(Item.Type.COIN) == 30 && preXp.getLevel() == 2,
                "Stage 11 recovery on load grants no second coins or XP");
            check(countItemsOfType(engine, Item.Type.MAGIC_SHARD) == 0,
                "Stage 11 recovery spawns no duplicate Magic Shard");

            qm.restoreState(11, 4);
            qm.onTalkToNpc(chief, prePlayer);
            check(qm.getStage() == 12, "Stage 11 owner also recovers 11 -> 12 when talking to Chief");
            check(preInv.getItemCount(Item.Type.COIN) == 30 && preXp.getLevel() == 2,
                "Stage 11 recovery via Chief talk grants no second coins or XP");

            // Case D: Later-stage genuinely missing shard (Stage 15, 0 shards) gets replacement beside Chief without duplicates
            preInv.setItemCount(Item.Type.MAGIC_SHARD, 0);
            qm.restoreState(15, 4);
            qm.onEnterMap("VILLAGE", prePlayer);
            check(qm.getStage() == 15 && countItemsOfType(engine, Item.Type.MAGIC_SHARD) == 1,
                "Later-stage missing shard spawns 1 replacement beside Chief on VILLAGE return");
            qm.onEnterMap("VILLAGE", prePlayer);
            qm.onTalkToNpc(chief, prePlayer);
            check(countItemsOfType(engine, Item.Type.MAGIC_SHARD) == 1,
                "Later-stage replacement never duplicates on repeated enter or Chief talk");
            Entity replacementShard = findItemOfType(engine, Item.Type.MAGIC_SHARD);
            Item.MAPPER.get(replacementShard).setCollectedBy(prePlayer);
            engine.update(1f / 60f);
            check(preInv.getItemCount(Item.Type.MAGIC_SHARD) == 1 && qm.getStage() == 15,
                "Collecting replacement shard restores inventory without regressing Stage 15");
            check(GameScreen.isPortalAllowed(MapAsset.VILLAGE, MapAsset.ICEMAP1, preInv, qm.getStage()),
                "North gate works again after collecting later-stage replacement shard");

            qm.reset();
        } finally {
            world.dispose();
        }
    }

    private static void testN2MapsPortraitsAndFontCharset() throws Exception {
        // 1. Verify village.tmx tileset ranges, layers, retained NamPhong objects, and Monk/Villager
        Document villageDoc = parseResourceXml("maps/village.tmx");
        NodeList vTilesets = villageDoc.getElementsByTagName("tileset");
        int objectsFirstGid = -1;
        int towersFirstGid = -1;
        int desertFirstGid = -1;
        int prevEnd = 0;
        for (int i = 0; i < vTilesets.getLength(); i++) {
            Element ts = (Element) vTilesets.item(i);
            int firstGid = Integer.parseInt(ts.getAttribute("firstgid"));
            String src = ts.getAttribute("source");
            check(firstGid > prevEnd, "Non-overlapping tileset firstgid in village.tmx for " + src);
            int span = tsxSpan("maps/" + src);
            prevEnd = firstGid + span - 1;
            if ("objects.tsx".equals(src)) objectsFirstGid = firstGid;
            if ("TilesetTowers.tsx".equals(src)) towersFirstGid = firstGid;
            if ("TilesetDesert.tsx".equals(src)) desertFirstGid = firstGid;
        }
        check(objectsFirstGid == 2454, "village.tmx keeps objects.tsx at 2454");
        check(towersFirstGid == 2685, "village.tmx keeps TilesetTowers.tsx at 2685");
        check(desertFirstGid >= 2829, "village.tmx places TilesetDesert.tsx at >= 2829 (got " + desertFirstGid + ")");

        boolean hasFore2NoCollision = false;
        NodeList vLayers = villageDoc.getElementsByTagName("layer");
        for (int i = 0; i < vLayers.getLength(); i++) {
            Element layer = (Element) vLayers.item(i);
            if ("fore2".equals(layer.getAttribute("name"))) {
                NodeList props = layer.getElementsByTagName("property");
                for (int j = 0; j < props.getLength(); j++) {
                    Element p = (Element) props.item(j);
                    if ("collision".equals(p.getAttribute("name")) && "false".equals(p.getAttribute("value"))) {
                        hasFore2NoCollision = true;
                    }
                }
            }
        }
        check(hasFore2NoCollision, "village.tmx has non-colliding fore2 hut roof layer");

        int vNextLayerId = Integer.parseInt(villageDoc.getDocumentElement().getAttribute("nextlayerid"));
        java.util.HashSet<Integer> vLayerIds = new java.util.HashSet<>();
        for (int i = 0; i < vLayers.getLength(); i++) {
            int lid = Integer.parseInt(((Element) vLayers.item(i)).getAttribute("id"));
            check(vLayerIds.add(lid), "Unique layer id in village.tmx: " + lid);
            check(lid < vNextLayerId, "Layer id < nextlayerid in village.tmx: " + lid);
        }
        NodeList vObjGroups = villageDoc.getElementsByTagName("objectgroup");
        for (int i = 0; i < vObjGroups.getLength(); i++) {
            int lid = Integer.parseInt(((Element) vObjGroups.item(i)).getAttribute("id"));
            check(vLayerIds.add(lid), "Unique objectgroup layer id in village.tmx: " + lid);
            check(lid < vNextLayerId, "Objectgroup layer id < nextlayerid in village.tmx: " + lid);
        }

        int vNextObjId = Integer.parseInt(villageDoc.getDocumentElement().getAttribute("nextobjectid"));
        java.util.HashSet<Integer> vIds = new java.util.HashSet<>();
        boolean hasMonk = false;
        boolean hasVillager = false;
        int timedHerbs = 0;
        int timedSlimes = 0;
        int staticRustySwords = 0;
        boolean hasCheckpoint116 = false;
        NodeList vObjs = villageDoc.getElementsByTagName("object");
        for (int i = 0; i < vObjs.getLength(); i++) {
            Element obj = (Element) vObjs.item(i);
            int id = Integer.parseInt(obj.getAttribute("id"));
            check(vIds.add(id), "Unique object id in village.tmx: " + id);
            check(id < vNextObjId, "Object id < nextobjectid in village.tmx: " + id);
            check(id != 115 && id != 110, "Redundant shard 115 and static weapon 110 absent from village.tmx");
            if (id == 116 && "checkpoint_trigger".equals(obj.getAttribute("name"))) {
                hasCheckpoint116 = true;
            }
            if (obj.hasAttribute("gid")) {
                int localId = Integer.parseInt(obj.getAttribute("gid")) - objectsFirstGid;
                String faceset = readProperty(obj, "faceset");
                String npcName = readProperty(obj, "npcName");
                String respawn = readProperty(obj, "respawnTime");
                if (localId == 13 && "Monk".equals(npcName) && "ui/npc_faceset/monk.png".equals(faceset)) {
                    hasMonk = true;
                }
                if (localId == 11 && ("villager".equalsIgnoreCase(npcName) || "MinhBeo".equalsIgnoreCase(npcName))
                    && "ui/npc_faceset/villager.png".equals(faceset)) {
                    hasVillager = true;
                }
                if (localId == 32 && "120".equals(respawn)) timedHerbs++;
                if (localId == 9 && "60".equals(respawn)) timedSlimes++;
                if (localId == 34) staticRustySwords++;
            }
        }
        check(hasMonk, "village.tmx places Monk with local tile 13 and ui/npc_faceset/monk.png");
        check(hasVillager, "village.tmx places Villager with local tile 11 and ui/npc_faceset/villager.png");
        check(timedHerbs == 5, "village.tmx preserves all 5 timed herbs (respawnTime=120)");
        check(timedSlimes == 4, "village.tmx preserves all 4 timed slimes (respawnTime=60)");
        check(staticRustySwords == 0, "village.tmx has no static WEAPON_RUSTY_SWORD placement");
        check(hasCheckpoint116, "village.tmx preserves checkpoint_trigger id=116");

        // 2. Verify village_house.tmx non-overlapping tilesets, bed decor, return coords, and Elder portrait
        Document houseDoc = parseResourceXml("maps/village_house.tmx");
        NodeList hTilesets = houseDoc.getElementsByTagName("tileset");
        int hObjectsFirstGid = -1;
        int hBedFirstGid = -1;
        int hPrevEnd = 0;
        for (int i = 0; i < hTilesets.getLength(); i++) {
            Element ts = (Element) hTilesets.item(i);
            int firstGid = Integer.parseInt(ts.getAttribute("firstgid"));
            String src = ts.getAttribute("source");
            check(firstGid > hPrevEnd, "Non-overlapping tileset firstgid in village_house.tmx for " + src);
            int span = tsxSpan("maps/" + src);
            hPrevEnd = firstGid + span - 1;
            if ("objects.tsx".equals(src)) hObjectsFirstGid = firstGid;
            if ("tileset_bed.tsx".equals(src)) hBedFirstGid = firstGid;
        }
        check(hObjectsFirstGid == 2454, "village_house.tmx keeps objects.tsx at 2454");
        check(hBedFirstGid >= 2685, "village_house.tmx includes tileset_bed.tsx without overlap");

        boolean hasDecorNoCollision = false;
        NodeList hLayers = houseDoc.getElementsByTagName("layer");
        for (int i = 0; i < hLayers.getLength(); i++) {
            Element layer = (Element) hLayers.item(i);
            if ("decor".equals(layer.getAttribute("name"))
                && "false".equals(readProperty(layer, "collision"))) {
                hasDecorNoCollision = true;
            }
        }
        check(hasDecorNoCollision, "village_house.tmx has non-colliding red-bed decor layer");

        int hNextLayerId = Integer.parseInt(houseDoc.getDocumentElement().getAttribute("nextlayerid"));
        java.util.HashSet<Integer> hLayerIds = new java.util.HashSet<>();
        for (int i = 0; i < hLayers.getLength(); i++) {
            int lid = Integer.parseInt(((Element) hLayers.item(i)).getAttribute("id"));
            check(hLayerIds.add(lid), "Unique layer id in village_house.tmx: " + lid);
            check(lid < hNextLayerId, "Layer id < nextlayerid in village_house.tmx: " + lid);
        }
        NodeList hObjGroups = houseDoc.getElementsByTagName("objectgroup");
        for (int i = 0; i < hObjGroups.getLength(); i++) {
            int lid = Integer.parseInt(((Element) hObjGroups.item(i)).getAttribute("id"));
            check(hLayerIds.add(lid), "Unique objectgroup layer id in village_house.tmx: " + lid);
            check(lid < hNextLayerId, "Objectgroup layer id < nextlayerid in village_house.tmx: " + lid);
        }

        boolean houseReturnLandingOk = false;
        boolean hasElderPortrait = false;
        NodeList hObjs = houseDoc.getElementsByTagName("object");
        for (int i = 0; i < hObjs.getLength(); i++) {
            Element obj = (Element) hObjs.item(i);
            if ("portal_trigger".equals(obj.getAttribute("name"))) {
                if ("VILLAGE".equals(readProperty(obj, "targetMap"))
                    && "520".equals(readProperty(obj, "targetX"))
                    && "224".equals(readProperty(obj, "targetY"))) {
                    houseReturnLandingOk = true;
                }
            }
            if (obj.hasAttribute("gid")) {
                int localId = Integer.parseInt(obj.getAttribute("gid")) - hObjectsFirstGid;
                if (localId == 10 && "Old Man".equals(readProperty(obj, "npcName"))
                    && "ui/npc_faceset/old_man.png".equals(readProperty(obj, "faceset"))) {
                    hasElderPortrait = true;
                }
            }
        }
        check(houseReturnLandingOk, "village_house.tmx exits cleanly to clear landing (520, 224)");
        check(hasElderPortrait, "village_house.tmx Elder uses local tile 10 and ui/npc_faceset/old_man.png");

        // 3. Verify native 38px portrait files exist on classpath
        for (String portrait : new String[]{
            "ui/npc_faceset/monk.png",
            "ui/npc_faceset/villager.png",
            "ui/npc_faceset/old_man.png",
            "ui/npc_faceset/truong_lang.png",
            "ui/npc_faceset/tho_san.png"
        }) {
            try (InputStream is = SaveAndQuestRegressionCheck.class.getClassLoader().getResourceAsStream(portrait)) {
                check(is != null, "Portrait asset present on classpath: " + portrait);
            }
        }

        // 4. Verify ASCII weapon names and speaker names fit skin.json charset
        for (Weapon w : Weapon.values()) {
            checkSupportedFontText(w.displayName, "Weapon." + w.name());
        }
        for (String npcName : new String[]{"truong_lang", "tho_san", "Monk", "Old Man", "villager", "MinhBeo", "Forest_Spirit"}) {
            checkSupportedFontText(ControllerSystem.displaySpeakerName(npcName), "Speaker " + npcName);
        }
    }

    private static void testN2DesertInvestigationPersistenceAndLegacy(Path dir) throws IOException {
        Files.createDirectories(dir);
        Path savePath = dir.resolve("save.json");
        SaveService service = new SaveService(savePath);

        // 1. Legacy saves WITHOUT villageInvestigationStage field
        String legacyStage5Json = "{\"mapName\":\"VILLAGE\",\"playerX\":46,\"playerY\":6,\"playerHp\":20,\"playerMaxHp\":20,\"questStage\":5,\"slimesDefeated\":4,\"unlockedWeapons\":[\"FIST\"],\"currentWeaponIndex\":0}";
        SaveService.LoadResult leg5 = SaveService.parseAndValidate(legacyStage5Json);
        check(leg5.isSuccess() && leg5.getData().questStage == 5 && leg5.getData().villageInvestigationStage == 0,
            "Legacy Stage 5 save without investigation field defaults investigation to 0");

        String legacyStage6Json = "{\"mapName\":\"VILLAGE\",\"playerX\":20,\"playerY\":5,\"playerHp\":20,\"playerMaxHp\":20,\"questStage\":6,\"slimesDefeated\":4,\"playerJungleMapKeys\":1,\"unlockedWeapons\":[\"FIST\",\"RUSTY_SWORD\"],\"currentWeaponIndex\":1}";
        SaveService.LoadResult leg6 = SaveService.parseAndValidate(legacyStage6Json);
        check(leg6.isSuccess() && leg6.getData().questStage == 6
            && leg6.getData().villageInvestigationStage == QuestManager.INVESTIGATION_COMPLETE,
            "Legacy Stage 6 save without investigation field defaults to INVESTIGATION_COMPLETE (unhindered)");

        String legacyStage20Json = "{\"mapName\":\"ICEMAP3\",\"playerX\":10,\"playerY\":10,\"playerHp\":20,\"playerMaxHp\":24,\"questStage\":20,\"frostOreCount\":5,\"hasSacredSpringWater\":true,\"hasFrozenHeart\":true,\"unlockedWeapons\":[\"FIST\",\"RUSTY_SWORD\",\"SWORD\"],\"currentWeaponIndex\":2}";
        SaveService.LoadResult leg20 = SaveService.parseAndValidate(legacyStage20Json);
        check(leg20.isSuccess() && leg20.getData().questStage == 20
            && leg20.getData().villageInvestigationStage == QuestManager.INVESTIGATION_COMPLETE,
            "Legacy Stage 20 save without investigation field continues unhindered");

        // 2. Explicit villageInvestigationStage validation, clamping, and round-trip
        String newStage6Zero = "{\"mapName\":\"VILLAGE\",\"playerX\":34,\"playerY\":31,\"playerHp\":20,\"playerMaxHp\":20,\"questStage\":6,\"villageInvestigationStage\":0,\"playerJungleMapKeys\":1,\"unlockedWeapons\":[\"FIST\",\"RUSTY_SWORD\"],\"currentWeaponIndex\":1}";
        SaveService.LoadResult new6Zero = SaveService.parseAndValidate(newStage6Zero);
        check(new6Zero.isSuccess() && new6Zero.getData().villageInvestigationStage == 0,
            "New Stage 6 save with explicit villageInvestigationStage=0 preserves 0");

        SaveService.LoadResult stage3Clamped = SaveService.parseAndValidate(
            "{\"mapName\":\"VILLAGE\",\"playerHp\":20,\"questStage\":3,\"villageInvestigationStage\":4}");
        check(stage3Clamped.isSuccess() && stage3Clamped.getData().villageInvestigationStage == 0,
            "Investigation sub-stage forced to 0 for questStage < 6");

        SaveService.LoadResult stage10Clamped = SaveService.parseAndValidate(
            "{\"mapName\":\"VILLAGE\",\"playerHp\":20,\"questStage\":10,\"villageInvestigationStage\":1}");
        check(stage10Clamped.isSuccess() && stage10Clamped.getData().villageInvestigationStage == QuestManager.INVESTIGATION_COMPLETE,
            "Investigation sub-stage forced to COMPLETE for questStage >= 7");

        SaveService.LoadResult badInvType1 = SaveService.parseAndValidate(
            "{\"mapName\":\"VILLAGE\",\"playerHp\":20,\"questStage\":6,\"villageInvestigationStage\":\"done\"}");
        SaveService.LoadResult badInvType2 = SaveService.parseAndValidate(
            "{\"mapName\":\"VILLAGE\",\"playerHp\":20,\"questStage\":6,\"villageInvestigationStage\":2.5}");
        SaveService.LoadResult badInvType3 = SaveService.parseAndValidate(
            "{\"mapName\":\"VILLAGE\",\"playerHp\":20,\"questStage\":6,\"villageInvestigationStage\":true}");
        check(badInvType1.getStatus() == SaveService.LoadStatus.MALFORMED
            && badInvType2.getStatus() == SaveService.LoadStatus.MALFORMED
            && badInvType3.getStatus() == SaveService.LoadStatus.MALFORMED,
            "Malformed villageInvestigationStage types rejected cleanly");

        SaveData invSave = validSave(MapAsset.VILLAGE_HOUSE, 6f, 5f, 18f, 20f);
        invSave.questStage = 6;
        invSave.slimesDefeated = 4;
        invSave.villageInvestigationStage = QuestManager.INVESTIGATION_COLLECT_SAMPLE;
        invSave.playerJungleMapKeys = 1;
        invSave.unlockedWeapons = List.of("FIST", "RUSTY_SWORD");
        invSave.currentWeaponIndex = 1;
        check(service.save(invSave), "Stage 6 investigation snapshot saves atomically");
        SaveData invLoaded = service.load();
        check(invLoaded != null && invLoaded.questStage == 6
            && invLoaded.villageInvestigationStage == QuestManager.INVESTIGATION_COLLECT_SAMPLE,
            "Stage 6 investigation sub-stage round-trips through atomic SaveService");

        // 3. Full stage-6 investigation flow, distinct ELDER_SAMPLE vs POTION_HEALTH, no early coins,
        //    reload recovery, repeated talks, and south gate enforcement
        World world = new World(Vector2.Zero, true);
        try {
            Engine engine = new Engine();
            StubGame game = new StubGame(service);
            GameViewModel vm = new GameViewModel(game);
            TiledAshleyConfigurator configurator = new TiledAshleyConfigurator(engine, world, null);
            KeyboardController kc = new KeyboardController(GameControllerState.class, engine, null);
            ControllerSystem controllerSystem = new ControllerSystem(game, game.getAudioService(), vm, world, null, kc);
            ItemSystem itemSystem = new ItemSystem(game.getAudioService(), vm);
            engine.addSystem(itemSystem);
            engine.addSystem(controllerSystem);

            QuestManager qm = QuestManager.INSTANCE;
            qm.setConfigurator(configurator);
            qm.setViewModel(vm);
            qm.reset();

            Entity player = createTestPlayer(engine, 34f, 35f);
            CombatState cs = CombatState.MAPPER.get(player);
            Inventory inv = Inventory.MAPPER.get(player);
            Life life = Life.MAPPER.get(player);
            qm.setPlayer(player);
            qm.onEnterMap("VILLAGE", player);

            Entity chief = addNpc(engine, "truong_lang", 34.5f, 31.8f);
            Entity hunter = addNpc(engine, "tho_san", 46.5f, 5.9f);
            Entity monk = addNpc(engine, "Monk", 47.5f, 37.5f);
            Entity villager = addNpc(engine, "villager", 40.7f, 37.7f);
            Entity elder = addNpc(engine, "Old Man", 4f, 6f);

            // Stage 0 -> 1 -> 2 -> 3 -> 4 -> 5
            qm.onTalkToNpc(chief, player);
            check(qm.getStage() == 1, "Chief advances Stage 0 -> 1");
            checkSupportedDialogue(chief, "Chief stage 0");
            qm.onTalkToNpc(villager, player);
            checkSupportedDialogue(villager, "Villager pre-cure");
            inv.addItem(Item.Type.SOOTHING_HERB, 5);
            qm.onTalkToNpc(chief, player);
            check(qm.getStage() == 2 && inv.getItemCount(Item.Type.SOOTHING_HERB) == 0, "Chief consumes 5 herbs Stage 1 -> 2");
            checkSupportedDialogue(chief, "Chief stage 1 turn-in");

            qm.onTalkToNpc(hunter, player);
            check(qm.getStage() == 3, "Hunter starts slime hunt Stage 2 -> 3");
            String hunterHuntText = String.join(" ", Npc.MAPPER.get(hunter).getDialogue());
            check(hunterHuntText.contains("southwest clearing") && !hunterHuntText.contains("slimes in the forest"),
                "Hunter directs player to southwest clearing, not forest");
            checkSupportedDialogue(hunter, "Hunter stage 2");
            for (int i = 0; i < 4; i++) qm.onSlimeDefeated();
            check(qm.getStage() == 4, "4 slimes advance Stage 3 -> 4");

            qm.onTalkToNpc(hunter, player);
            check(qm.getStage() == 5 && inv.getItemCount(Item.Type.POTION_HEALTH) == 2,
                "Hunter gives 2 healing potions and advances Stage 4 -> 5");
            checkSupportedDialogue(hunter, "Hunter stage 4");
            check(inv.getItemCount(Item.Type.COIN) == 0, "No coins granted before forest coin trial");

            // Collect Jungle Pass BEFORE Rusty Sword -> still Stage 5, south gate blocked!
            Entity passEntity = findItemOfType(engine, Item.Type.JUNGLE_MAP_KEY);
            check(passEntity != null, "Jungle Pass spawned beside Hunter");
            Item.MAPPER.get(passEntity).setCollectedBy(player);
            engine.update(1f / 60f);
            check(inv.getItemCount(Item.Type.JUNGLE_MAP_KEY) == 1, "Jungle Pass collected");
            String stage5Gate = qm.checkVillageExitGate(MapAsset.VILLAGE, MapAsset.JUNGLEMAP1, player);
            check(stage5Gate != null, "South gate blocked at Stage 5 without Rusty Sword");
            checkSupportedFontText(stage5Gate, "Stage 5 south gate");

            // Pick up Rusty Sword -> Stage 6 with villageInvestigationStage == 0
            cs.unlockWeapon(Weapon.RUSTY_SWORD);
            qm.checkWeaponPickup(player);
            check(qm.getStage() == 6 && qm.getVillageInvestigationStage() == QuestManager.INVESTIGATION_NOT_STARTED,
                "Rusty Sword pickup enters Stage 6 with investigation sub-stage 0");
            checkSupportedFontText(qm.getQuestTitle(), "Stage 6.0 title");
            checkSupportedFontText(qm.getQuestObjective(), "Stage 6.0 objective");
            String gateSub0 = qm.checkVillageExitGate(MapAsset.VILLAGE, MapAsset.JUNGLEMAP1, player);
            check(gateSub0 != null, "South gate blocked at Stage 6 sub-stage 0");
            checkSupportedFontText(gateSub0, "Stage 6.0 south gate");

            // Monk sends hero to Elder's hut (0 -> 1); repeated talk stays 1
            qm.onTalkToNpc(monk, player);
            check(qm.getStage() == 6 && qm.getVillageInvestigationStage() == QuestManager.INVESTIGATION_VISIT_HUT,
                "Monk advances investigation 0 -> 1");
            checkSupportedDialogue(monk, "Monk 0->1");
            qm.onTalkToNpc(monk, player);
            check(qm.getVillageInvestigationStage() == QuestManager.INVESTIGATION_VISIT_HUT,
                "Repeated Monk talk stays at sub-stage 1");

            // Entering VILLAGE_HOUSE advances 1 -> 2 without spawning sample yet
            qm.onEnterMap("VILLAGE_HOUSE", player);
            check(qm.getStage() == 6 && qm.getVillageInvestigationStage() == QuestManager.INVESTIGATION_TALK_ELDER,
                "Entering VILLAGE_HOUSE advances investigation 1 -> 2");
            check(countItemsOfType(engine, Item.Type.ELDER_SAMPLE) == 0,
                "Bedside sample does not spawn before Elder speaks");

            // Elder points to bedside vial (2 -> 3) and spawns 1 ELDER_SAMPLE
            qm.onTalkToNpc(elder, player);
            check(qm.getStage() == 6 && qm.getVillageInvestigationStage() == QuestManager.INVESTIGATION_COLLECT_SAMPLE,
                "Elder advances investigation 2 -> 3");
            checkSupportedDialogue(elder, "Elder 2->3");
            check(countItemsOfType(engine, Item.Type.ELDER_SAMPLE) == 1,
                "Elder spawns physical ELDER_SAMPLE beside bed");

            // Healing potion use & ordinary POTION_HEALTH pickup MUST NOT advance or consume sample
            life.setLife(12f);
            tapKey(kc, engine, Input.Keys.H);
            check(inv.getItemCount(Item.Type.POTION_HEALTH) == 1 && life.getLife() > 12f,
                "Using H heals with ordinary POTION_HEALTH");
            check(qm.getVillageInvestigationStage() == QuestManager.INVESTIGATION_COLLECT_SAMPLE,
                "Using a healing potion never advances or completes sample pickup");

            Entity normalPotion = engine.createEntity();
            normalPotion.add(new Item(Item.Type.POTION_HEALTH, 1f, SoundAsset.PICKUP));
            engine.addEntity(normalPotion);
            Item.MAPPER.get(normalPotion).setCollectedBy(player);
            engine.update(1f / 60f);
            check(inv.getItemCount(Item.Type.POTION_HEALTH) == 2,
                "Ordinary POTION_HEALTH pickup adds to healing inventory");
            check(qm.getVillageInvestigationStage() == QuestManager.INVESTIGATION_COLLECT_SAMPLE,
                "Picking up ordinary POTION_HEALTH never completes bedside sample");

            // Reload before pickup recovers sample once with no duplication
            removeAllPickups(engine);
            qm.restoreState(6, 4, 0, false, false, false, QuestManager.INVESTIGATION_COLLECT_SAMPLE);
            qm.onEnterMap("VILLAGE_HOUSE", player);
            check(countItemsOfType(engine, Item.Type.ELDER_SAMPLE) == 1,
                "Reloading VILLAGE_HOUSE at sub-stage 3 restores bedside sample");
            qm.onEnterMap("VILLAGE_HOUSE", player);
            qm.onTalkToNpc(elder, player);
            check(countItemsOfType(engine, Item.Type.ELDER_SAMPLE) == 1,
                "Repeated reload/talk at sub-stage 3 never duplicates bedside sample");

            // Actual ELDER_SAMPLE pickup advances 3 -> 4 without changing healing potion count
            int potionsBeforeSample = inv.getItemCount(Item.Type.POTION_HEALTH);
            Entity sample = findItemOfType(engine, Item.Type.ELDER_SAMPLE);
            check(sample != null, "ELDER_SAMPLE entity present for pickup");
            Item.MAPPER.get(sample).setCollectedBy(player);
            engine.update(1f / 60f);
            check(qm.getStage() == 6 && qm.getVillageInvestigationStage() == QuestManager.INVESTIGATION_RETURN_TO_MONK,
                "Actual ELDER_SAMPLE pickup advances investigation 3 -> 4");
            check(inv.getItemCount(Item.Type.POTION_HEALTH) == potionsBeforeSample,
                "ELDER_SAMPLE pickup leaves healing potion count untouched");
            check(countItemsOfType(engine, Item.Type.ELDER_SAMPLE) == 0, "Sample entity removed after pickup");

            // Reloading hut at sub-stage 4 does NOT respawn sample; south gate still blocked
            qm.onEnterMap("VILLAGE_HOUSE", player);
            check(countItemsOfType(engine, Item.Type.ELDER_SAMPLE) == 0,
                "Re-entering hut at sub-stage 4 never respawns collected sample");
            String gateSub4 = qm.checkVillageExitGate(MapAsset.VILLAGE, MapAsset.JUNGLEMAP1, player);
            check(gateSub4 != null, "South gate still blocked before delivering sample to Monk");
            checkSupportedFontText(gateSub4, "Stage 6.4 south gate");

            // Deliver sample to Monk (4 -> 5): NO fungible coins, NO potion consumed, south gate opens!
            qm.onEnterMap("VILLAGE", player);
            qm.onTalkToNpc(monk, player);
            check(qm.getStage() == 6 && qm.getVillageInvestigationStage() == QuestManager.INVESTIGATION_COMPLETE,
                "Monk delivery advances investigation 4 -> 5 while keeping main quest at Stage 6");
            checkSupportedDialogue(monk, "Monk 4->5");
            check(inv.getItemCount(Item.Type.COIN) == 0,
                "Monk does NOT award fungible coins before the Forest Spirit's coin trial");
            check(inv.getItemCount(Item.Type.POTION_HEALTH) == potionsBeforeSample,
                "Monk does NOT consume ordinary healing potions on sample delivery");
            check(qm.checkVillageExitGate(MapAsset.VILLAGE, MapAsset.JUNGLEMAP1, player) == null,
                "South gate opens once investigation is complete and Jungle Pass is held");

            // Repeated Monk talk grants no coins and keeps sub-stage 5
            qm.onTalkToNpc(monk, player);
            check(qm.getStage() == 6 && qm.getVillageInvestigationStage() == QuestManager.INVESTIGATION_COMPLETE
                && inv.getItemCount(Item.Type.COIN) == 0,
                "Repeated Monk talk after completion stays sub-stage 5 with 0 coins");
            qm.onTalkToNpc(villager, player);
            checkSupportedDialogue(villager, "Villager post-cure");

            // Entering JUNGLEMAP1 advances native Stage 6 -> 7
            qm.onEnterMap("JUNGLEMAP1", player);
            check(qm.getStage() == 7 && qm.isVillageInvestigationComplete(),
                "Entering JUNGLEMAP1 advances native Stage 6 -> 7");

            // New Game reset clears investigation sub-stage back to 0
            qm.reset();
            check(qm.getStage() == 0 && qm.getVillageInvestigationStage() == QuestManager.INVESTIGATION_NOT_STARTED,
                "QuestManager.reset clears villageInvestigationStage to 0");
        } finally {
            world.dispose();
        }
    }

    private static void testN2EarlySlimesAndTimedRespawns() {
        World world = new World(Vector2.Zero, true);
        try {
            Engine engine = new Engine();
            StubGame game = new StubGame(null);
            GameViewModel vm = new GameViewModel(game);
            TiledAshleyConfigurator configurator = new TiledAshleyConfigurator(engine, world, null);

            QuestManager qm = QuestManager.INSTANCE;
            qm.setConfigurator(configurator);
            qm.setViewModel(vm);
            qm.reset();
            RespawnState.getInstance().setEntityRespawnTimes(null);

            Entity player = createTestPlayer(engine, 46f, 6f);
            Entity hunter = addNpc(engine, "tho_san", 46.5f, 5.9f);
            Inventory inv = Inventory.MAPPER.get(player);

            // 1. Two timed early village slime kills credited when talking to Hunter within respawn window
            qm.onEnterMap("VILLAGE", player);
            RespawnState.getInstance().registerDeath("VILLAGE_106", 60f);
            qm.onSlimeDefeated("VILLAGE_106", true);
            RespawnState.getInstance().registerDeath("VILLAGE_107", 60f);
            qm.onSlimeDefeated("VILLAGE_107", true);

            // Reload VILLAGE while those 2 timers are still active -> credits preserved without losing kills
            qm.onEnterMap("VILLAGE", player);
            qm.setStage(2);
            qm.onTalkToNpc(hunter, player);
            check(qm.getStage() == 3 && qm.getSlimesDefeated() == 2,
                "Two active timed early slime kills credited as 2/4 across VILLAGE reload");
            checkSupportedDialogue(hunter, "Hunter 2/4 early kills");
            qm.onSlimeDefeated("VILLAGE_108", true);
            qm.onSlimeDefeated("VILLAGE_109", true);
            check(qm.getStage() == 4 && qm.getSlimesDefeated() == 4,
                "Remaining 2 village slimes complete hunt Stage 3 -> 4");

            // 2. Respawn expiry clears early kill credit (zero double-counting!)
            qm.reset();
            RespawnState.getInstance().setEntityRespawnTimes(null);
            qm.onEnterMap("VILLAGE", player);
            RespawnState.getInstance().registerDeath("VILLAGE_106", 60f);
            qm.onSlimeDefeated("VILLAGE_106", true);
            // Simulate timed respawn occurring before Hunter talk
            RespawnState.getInstance().clearRespawn("VILLAGE_106");
            qm.onEntityRespawned("VILLAGE_106");
            // Kill the respawned same slime again -> should count as 1, NOT 2!
            RespawnState.getInstance().registerDeath("VILLAGE_106", 60f);
            qm.onSlimeDefeated("VILLAGE_106", true);
            qm.setStage(2);
            qm.onTalkToNpc(hunter, player);
            check(qm.getStage() == 3 && qm.getSlimesDefeated() == 1,
                "Respawned early slime killed again counts once (1/4), never double-counted");

            // 3. All 4 village slimes killed early -> Stage 2 -> 4 directly, next talk -> Stage 5 rewards
            qm.reset();
            RespawnState.getInstance().setEntityRespawnTimes(null);
            qm.onEnterMap("VILLAGE", player);
            for (int id = 106; id <= 109; id++) {
                RespawnState.getInstance().registerDeath("VILLAGE_" + id, 60f);
                qm.onSlimeDefeated("VILLAGE_" + id, true);
            }
            qm.setStage(2);
            qm.onTalkToNpc(hunter, player);
            check(qm.getStage() == 4 && qm.getSlimesDefeated() == 4,
                "All 4 early timed village kills advance Stage 2 -> 4 immediately");
            int potionsBefore = inv.getItemCount(Item.Type.POTION_HEALTH);
            qm.onTalkToNpc(hunter, player);
            check(qm.getStage() == 5 && inv.getItemCount(Item.Type.POTION_HEALTH) == potionsBefore + 2,
                "Follow-up Hunter talk grants Stage 4 -> 5 rewards");

            // 4. Non-village slimes (e.g. JUNGLEMAP1) never credit village hunt
            qm.reset();
            RespawnState.getInstance().setEntityRespawnTimes(null);
            qm.onEnterMap("JUNGLEMAP1", player);
            qm.onSlimeDefeated("JUNGLEMAP1_1", false);
            qm.onSlimeDefeated("JUNGLEMAP1_2", false);
            qm.onEnterMap("VILLAGE", player);
            qm.setStage(2);
            qm.onTalkToNpc(hunter, player);
            check(qm.getStage() == 3 && qm.getSlimesDefeated() == 0,
                "Other-region slime kills never credit village hunt");

            // 5. Notice banner clearing via GameViewModel.clearFloatingText()
            final boolean[] clearedEventSeen = {false};
            vm.onPropertyChange(GameViewModel.FLOATING_TEXT, Map.Entry.class, entry -> {
                if (entry == null) clearedEventSeen[0] = true;
            });
            vm.showFloatingText("[YELLOW]Test notice![]", 10f, 10f);
            check(vm.getFloatingText() != null, "showFloatingText stores active notice");
            vm.clearFloatingText();
            check(vm.getFloatingText() == null && clearedEventSeen[0],
                "clearFloatingText clears notice and fires null event to GameView");

            qm.reset();
            RespawnState.getInstance().setEntityRespawnTimes(null);
        } finally {
            world.dispose();
        }
    }

    private static int tsxSpan(String resourcePath) throws Exception {
        Document doc = parseResourceXml(resourcePath);
        int tileCount = Integer.parseInt(doc.getDocumentElement().getAttribute("tilecount"));
        int maxId = -1;
        NodeList tiles = doc.getElementsByTagName("tile");
        for (int i = 0; i < tiles.getLength(); i++) {
            int id = Integer.parseInt(((Element) tiles.item(i)).getAttribute("id"));
            if (id > maxId) maxId = id;
        }
        return Math.max(tileCount, maxId + 1);
    }

    private static String readProperty(Element element, String propName) {
        NodeList props = element.getElementsByTagName("property");
        for (int i = 0; i < props.getLength(); i++) {
            Element p = (Element) props.item(i);
            if (propName.equals(p.getAttribute("name"))) {
                return p.getAttribute("value");
            }
        }
        return null;
    }

    private static void checkSupportedDialogue(Entity npcEntity, String context) {
        Npc npc = Npc.MAPPER.get(npcEntity);
        check(npc != null && npc.getDialogue() != null && npc.getDialogue().length > 0,
            "Dialogue present for " + context);
        for (String line : npc.getDialogue()) {
            checkSupportedFontText(line, context);
        }
    }

    private static void checkSupportedFontText(String raw, String context) {
        check(raw != null && !raw.isBlank(), "Non-blank text for " + context);
        String plain = raw.replaceAll("\\[[A-Z_]*\\]", "");
        final String supported = " abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789!?.,'\"()/:+-";
        for (int i = 0; i < plain.length(); i++) {
            char c = plain.charAt(i);
            check(supported.indexOf(c) >= 0,
                "Unsupported skin.json character '" + c + "' in " + context + ": " + raw);
        }
    }

    private static Document parseResourceXml(String resourcePath) throws Exception {
        try (InputStream is = SaveAndQuestRegressionCheck.class.getClassLoader().getResourceAsStream(resourcePath)) {
            check(is != null, "Packaged resource exists on classpath: " + resourcePath);
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            return factory.newDocumentBuilder().parse(is);
        }
    }

    private static void testPortalGatesAndBackwardTravel() {
        Inventory empty = new Inventory();
        Inventory withJungleKey = new Inventory();
        withJungleKey.addItem(Item.Type.JUNGLE_MAP_KEY, 1);
        Inventory withMagicShard = new Inventory();
        withMagicShard.addItem(Item.Type.MAGIC_SHARD, 1);

        check(!GameScreen.isPortalAllowed(MapAsset.VILLAGE, MapAsset.JUNGLEMAP1, empty, 0),
            "First departure south VILLAGE -> JUNGLEMAP1 blocked without Jungle Pass");
        check(!GameScreen.isPortalAllowed(MapAsset.VILLAGE, MapAsset.JUNGLEMAP1, withJungleKey, 5, 0),
            "South departure blocked at Stage 5 even with Jungle Pass until Rusty Sword + investigation");
        for (int sub = 0; sub < QuestManager.INVESTIGATION_COMPLETE; sub++) {
            check(!GameScreen.isPortalAllowed(MapAsset.VILLAGE, MapAsset.JUNGLEMAP1, withJungleKey, 6, sub),
                "South departure blocked at Stage 6 investigation sub-stage " + sub);
        }
        check(GameScreen.isPortalAllowed(MapAsset.VILLAGE, MapAsset.JUNGLEMAP1, withJungleKey, 6, QuestManager.INVESTIGATION_COMPLETE),
            "South departure allowed at Stage 6 once investigation complete and Jungle Pass held");
        check(!GameScreen.isPortalAllowed(MapAsset.VILLAGE, MapAsset.JUNGLEMAP1, empty, 6, QuestManager.INVESTIGATION_COMPLETE),
            "South departure still requires Jungle Pass even after investigation complete");
        check(GameScreen.isPortalAllowed(MapAsset.VILLAGE, MapAsset.JUNGLEMAP1, withJungleKey, 6),
            "Legacy 4-arg Stage 6 south departure allowed with Jungle Pass");
        check(GameScreen.isPortalAllowed(MapAsset.JUNGLEMAP2, MapAsset.JUNGLEMAP1, empty, 0),
            "Backward travel JUNGLEMAP2 -> JUNGLEMAP1 allowed without Jungle Pass");

        // North departure gate requires BOTH Chief report (stage >= 12) AND Magic Shard
        check(!GameScreen.isPortalAllowed(MapAsset.VILLAGE, MapAsset.ICEMAP1, empty, 0),
            "First departure north VILLAGE -> ICEMAP1 blocked without Magic Shard at stage 0");
        check(!GameScreen.isPortalAllowed(MapAsset.VILLAGE, MapAsset.ICEMAP1, withMagicShard, 0),
            "Early Magic Shard at stage 0 cannot open north gate before Chief report");
        check(!GameScreen.isPortalAllowed(MapAsset.VILLAGE, MapAsset.ICEMAP1, withMagicShard, 10),
            "Early Magic Shard at stage 10 cannot open north gate before Chief report");
        check(!GameScreen.isPortalAllowed(MapAsset.VILLAGE, MapAsset.ICEMAP1, withMagicShard, 11),
            "Stage 11 cannot open north gate until shard state reaches stage 12");
        check(!GameScreen.isPortalAllowed(MapAsset.VILLAGE, MapAsset.ICEMAP1, empty, 12),
            "Stage 12 without Magic Shard still blocked at north gate");
        check(!GameScreen.isPortalAllowed(MapAsset.VILLAGE, MapAsset.ICEMAP1, empty, 15),
            "Later stage 15 without Magic Shard blocked until replacement shard collected");
        check(GameScreen.isPortalAllowed(MapAsset.VILLAGE, MapAsset.ICEMAP1, withMagicShard, 12),
            "Departure north VILLAGE -> ICEMAP1 allowed at stage 12 with Magic Shard");
        check(GameScreen.isPortalAllowed(MapAsset.VILLAGE, MapAsset.ICEMAP1, withMagicShard, 15),
            "Departure north VILLAGE -> ICEMAP1 allowed at later stage 15 with Magic Shard");
        check(GameScreen.isPortalAllowed(MapAsset.ICEMAP2, MapAsset.ICEMAP1, empty, 0),
            "Backward travel ICEMAP2 -> ICEMAP1 allowed without Magic Shard");

        check(GameScreen.isPortalAllowed(MapAsset.JUNGLEMAP1, MapAsset.VILLAGE, empty, 0),
            "Return JUNGLEMAP1 -> VILLAGE allowed");
        check(GameScreen.isPortalAllowed(MapAsset.ICEMAP1, MapAsset.VILLAGE, empty, 0),
            "Return ICEMAP1 -> VILLAGE allowed");
    }

    private static void testViewModelResetAndQuestHudSync() {
        StubGame game = new StubGame(null);
        GameViewModel vm = new GameViewModel(game);

        vm.updateLifeInfo(24f, 12f);
        vm.updateXpInfo(75f, 300f, 3, true);
        vm.updateInventory(4, 50, 2, 1, 1, 5, 1, 1, 2, 1, 1, 3, 1, 1, 1);
        vm.setSelectedItemType(Item.Type.POTION_HEALTH);
        vm.useInventoryItem();
        vm.updateUnlockedWeapons(List.of("FIST", "RUSTY_SWORD"));
        vm.updateWeaponName(Weapon.RUSTY_SWORD.displayName);
        vm.updateQuestInfo("Old Quest", "Old Objective");
        vm.showDialogue("Village Chief", "Old line", null);
        vm.toggleMenu();
        vm.setCurrentTab(2);

        vm.resetState();
        check(vm.getLifePoints() == 0 && vm.getMaxLife() == 0, "resetState clears life");
        check(vm.getXp() == 0f && vm.getXpToNextLevel() == 100f && vm.getLevel() == 1, "resetState resets XP/level");
        check(vm.getPotions() == 0 && vm.getCoins() == 0 && vm.getSilverCoins() == 0 && vm.getKeys() == 0
            && vm.getGoldKeys() == 0 && vm.getSilverKeys() == 0
            && vm.getSoothingHerbs() == 0 && vm.getJungleMapKeys() == 0
            && vm.getSilverCups() == 0 && vm.getHeartContainers() == 0
            && vm.getLaurelLeaves() == 0 && vm.getMagicShards() == 0
            && vm.getFrostOres() == 0 && vm.getFishingRods() == 0
            && vm.getSacredWaters() == 0 && vm.getFrozenHearts() == 0, "resetState clears all 15 inventory counts");
        check(vm.getSelectedItemType() == null && vm.consumeItemToUse() == null,
            "resetState clears selected item and pending UI use");
        check(Weapon.FIST.displayName.equals(vm.getCurrentWeaponName()), "resetState resets weapon name to FIST");
        check(vm.getUnlockedWeapons().equals(List.of("FIST")), "resetState resets unlocked weapons to FIST");
        check(vm.getActiveDialogue() == null && !vm.isDialogueTyping(), "resetState clears dialogue");
        check(!vm.isMenuOpen() && vm.getCurrentTab() == 0, "resetState closes menu and resets tab");

        CombatState cs = new CombatState();
        cs.unlockWeapon(Weapon.RUSTY_SWORD);
        cs.setCurrentIndex(1);
        vm.updateCombatState(cs);
        check(vm.getUnlockedWeapons().equals(List.of("FIST", "RUSTY_SWORD")), "updateCombatState syncs weapon list");
        check(Weapon.RUSTY_SWORD.displayName.equals(vm.getCurrentWeaponName()), "updateCombatState syncs equipped name");
    }

    private static void testN3FForestMapsAndAsciiCharset() throws Exception {
        String[] mapPaths = {"maps/jungle.tmx", "maps/jungle_2.tmx", "maps/jungle_3.tmx"};
        for (String mapPath : mapPaths) {
            Document doc = parseResourceXml(mapPath);
            Element mapEl = doc.getDocumentElement();
            int mapW = Integer.parseInt(mapEl.getAttribute("width")) * Integer.parseInt(mapEl.getAttribute("tilewidth"));
            int mapH = Integer.parseInt(mapEl.getAttribute("height")) * Integer.parseInt(mapEl.getAttribute("tileheight"));
            check(mapW == 432 && mapH == 240, mapPath + " preserves 27x15x16 map dimensions");

            Set<String> seenIds = new java.util.HashSet<>();
            NodeList children = mapEl.getChildNodes();
            for (int i = 0; i < children.getLength(); i++) {
                if (!(children.item(i) instanceof Element el)) continue;
                String tag = el.getTagName();
                if ("layer".equals(tag) || "objectgroup".equals(tag)) {
                    String id = el.getAttribute("id");
                    check(seenIds.add(id), mapPath + " has unique layer/objectgroup id=" + id);
                }
            }

            boolean foundStoneTable = false;
            NodeList objects = doc.getElementsByTagName("object");
            for (int i = 0; i < objects.getLength(); i++) {
                Element obj = (Element) objects.item(i);
                String gid = obj.getAttribute("gid");
                if (gid != null && !gid.isBlank()) {
                    float ox = Float.parseFloat(obj.getAttribute("x"));
                    float oy = Float.parseFloat(obj.getAttribute("y"));
                    check(ox >= 0f && ox <= mapW && oy >= 0f && oy <= mapH,
                        mapPath + " tile object id=" + obj.getAttribute("id") + " stays within map bounds");
                }
                String dialogue = readProperty(obj, "dialogue");
                if (dialogue != null) {
                    foundStoneTable = true;
                    check(!dialogue.isBlank(), mapPath + " Stone Table has non-empty dialogue");
                    check(!dialogue.toLowerCase().contains("sound of truth"),
                        mapPath + " Stone Table does not rely on audio-only clue");
                    for (String line : dialogue.split("\\|")) {
                        checkSupportedFontText(line, mapPath + " Stone Table line");
                    }
                }
            }
            check(foundStoneTable, mapPath + " includes readable Stone Table clue");
        }

        // Verify portrait & relic texture assets exist on classpath and TextureAsset.SILVER_COIN uses Nearest filtering
        for (String assetPath : new String[]{
            "maps/objects/forest_spirit.png",
            "maps/objects/stonetable.png",
            "maps/objects/SilverCoin.png"
        }) {
            try (InputStream is = SaveAndQuestRegressionCheck.class.getClassLoader().getResourceAsStream(assetPath)) {
                check(is != null, "Forest asset present on classpath: " + assetPath);
            }
        }
        check("maps/objects/SilverCoin.png".equals(TextureAsset.SILVER_COIN.getDescriptor().fileName),
            "TextureAsset.SILVER_COIN points to existing maps/objects/SilverCoin.png");
        com.badlogic.gdx.assets.loaders.TextureLoader.TextureParameter silverParams =
            (com.badlogic.gdx.assets.loaders.TextureLoader.TextureParameter) TextureAsset.SILVER_COIN.getDescriptor().params;
        check(silverParams != null
            && silverParams.minFilter == com.badlogic.gdx.graphics.Texture.TextureFilter.Nearest
            && silverParams.magFilter == com.badlogic.gdx.graphics.Texture.TextureFilter.Nearest,
            "TextureAsset.SILVER_COIN uses Nearest filtering");

        // Verify Stone Tables give fair visual riddles without printing explicit landmark answers
        for (String mapPath : mapPaths) {
            Document doc = parseResourceXml(mapPath);
            NodeList objects = doc.getElementsByTagName("object");
            for (int i = 0; i < objects.getLength(); i++) {
                Element obj = (Element) objects.item(i);
                String dialogue = readProperty(obj, "dialogue");
                if (dialogue == null) continue;
                String lower = dialogue.toLowerCase();
                if (mapPath.endsWith("jungle.tmx")) {
                    check(lower.contains("lowest") && lower.contains("southern") && !lower.contains("hearth"),
                        "jungle.tmx Stone Table uses lowest/southern glint riddle without printing hearth landmark");
                } else if (mapPath.endsWith("jungle_2.tmx")) {
                    check(lower.contains("space") && lower.contains("wrap") && lower.contains("southernmost")
                        && !lower.contains("stump") && !lower.contains("tower"),
                        "jungle_2.tmx Stone Table explains Space + wrap + south-to-north order without printing landmarks");
                } else if (mapPath.endsWith("jungle_3.tmx")) {
                    check(lower.contains("lone chest") && !lower.contains("frog") && !lower.contains("southwest"),
                        "jungle_3.tmx Stone Table hints lone chest without spelling out southwest/frog location");
                }
            }
        }

        // Verify GameView scarecrow badge layout: HUD avoidance, notice avoidance, viewport clamping, and off-screen hiding
        Vector2 out = new Vector2();
        // 1. Off-screen target right of viewport -> hidden
        check(!GameView.computeScarecrowBadgePosition(
            325f, 40f, 365f, 80f, 345f, 83f, 36f, 13f, 320f, 180f,
            true, 4f, 3f, 132f, 56f, false, 0f, 0f, 0f, out),
            "Off-screen scarecrow hides its floating badge");
        // 2. Scarecrow 1 near bottom-left HUD (5 hearts up to y=56) -> lifted cleanly above HUD with gap
        check(GameView.computeScarecrowBadgePosition(
            79f, 24f, 119f, 64f, 99f, 52f, 36f, 13f, 320f, 180f,
            true, 4f, 3f, 132f, 56f, false, 0f, 0f, 0f, out),
            "On-screen scarecrow_1 returns visible badge");
        check(out.y >= 60f, "Scarecrow_1 badge lifts at least 4px above bottom-left HUD (y=" + out.y + ")");
        // 3. Top scarecrow overlapping active notice banner -> pushed cleanly below notice banner
        check(GameView.computeScarecrowBadgePosition(
            140f, 120f, 180f, 160f, 160f, 162f, 36f, 13f, 320f, 180f,
            true, 4f, 3f, 132f, 56f, true, 60f, 156f, 260f, out),
            "Top scarecrow badge stays visible under notice banner");
        check(out.y + 13f <= 153f, "Top scarecrow badge avoids overlapping active notice banner (y=" + out.y + ")");
        // 4. Right-edge scarecrow -> clamped within viewport margin
        check(GameView.computeScarecrowBadgePosition(
            290f, 80f, 330f, 120f, 315f, 122f, 36f, 13f, 320f, 180f,
            true, 4f, 3f, 132f, 56f, false, 0f, 0f, 0f, out),
            "Near-edge scarecrow badge remains visible");
        check(out.x + 36f <= 317f && out.x >= 3f && out.y >= 3f && out.y + 13f <= 177f,
            "Near-edge scarecrow badge clamps cleanly inside 320x180 viewport margins");

        // Verify Forest Spirit dialogues and stage 7-12 journal strings stay strictly in skin.json charset
        QuestManager qm = QuestManager.INSTANCE;
        ScarecrowPuzzleManager.INSTANCE.reset();
        qm.setConfigurator(null);
        qm.reset();
        Engine engine = new Engine();
        try {
            Entity player = createTestPlayer(engine, 5f, 5f);
            Entity spirit = addNpc(engine, "Forest_Spirit", 6f, 5f);
            Inventory inv = Inventory.MAPPER.get(player);
            qm.setPlayer(player);

            for (int stage = 7; stage <= 12; stage++) {
                qm.restoreState(stage, 4);
                checkSupportedFontText(qm.getQuestTitle(), "Stage " + stage + " title");
                checkSupportedFontText(qm.getQuestObjective(), "Stage " + stage + " objective");
            }

            qm.restoreState(7, 4);
            qm.onTalkToNpc(spirit, player);
            for (String line : Npc.MAPPER.get(spirit).getDialogue()) {
                checkSupportedFontText(line, "Forest Spirit stage 7");
            }
            qm.onTalkToNpc(spirit, player);
            for (String line : Npc.MAPPER.get(spirit).getDialogue()) {
                checkSupportedFontText(line, "Forest Spirit stage 8 partial");
            }
            inv.addItem(Item.Type.SILVER_COIN, 1);
            inv.addItem(Item.Type.SILVER_CUP, 1);
            inv.addItem(Item.Type.SILVER_KEY, 1);
            checkSupportedFontText(qm.getQuestObjective(), "Stage 8 complete objective");
            qm.onTalkToNpc(spirit, player);
            for (String line : Npc.MAPPER.get(spirit).getDialogue()) {
                checkSupportedFontText(line, "Forest Spirit stage 8 hand-in");
            }
            qm.onTalkToNpc(spirit, player);
            for (String line : Npc.MAPPER.get(spirit).getDialogue()) {
                checkSupportedFontText(line, "Forest Spirit stage 9 reminder");
            }
            inv.addItem(Item.Type.GOLD_KEY, 1);
            qm.checkGoldKeyPickup(player);
            qm.onTalkToNpc(spirit, player);
            for (String line : Npc.MAPPER.get(spirit).getDialogue()) {
                checkSupportedFontText(line, "Forest Spirit stage 10");
            }
        } finally {
            qm.reset();
            ScarecrowPuzzleManager.INSTANCE.reset();
        }
    }

    private static void testN3FForestTrialsMechanicsAndAntiExploit() {
        QuestManager qm = QuestManager.INSTANCE;
        ScarecrowPuzzleManager spm = ScarecrowPuzzleManager.INSTANCE;
        qm.reset();
        spm.reset();
        RespawnState.getInstance().setEntityRespawnTimes(null);

        World world = new World(Vector2.Zero, true);
        Engine engine = new Engine();
        try {
            StubGame game = new StubGame(null);
            GameViewModel vm = new GameViewModel(game);
            TiledAshleyConfigurator cfg = new TiledAshleyConfigurator(engine, world, null);
            KeyboardController kc = new KeyboardController(GameControllerState.class, engine, null);
            engine.addSystem(new BombSystem(game.getAudioService(), vm));
            engine.addSystem(new DamagedSystem(vm));
            engine.addSystem(new ItemSystem(game.getAudioService(), vm));
            engine.addSystem(new ControllerSystem(game, game.getAudioService(), vm, world, null, cfg, kc));

            qm.setViewModel(vm);
            qm.setConfigurator(cfg);
            spm.setViewModel(vm);

            Entity player = createTestPlayer(engine, 10f, 10f);
            Inventory inv = Inventory.MAPPER.get(player);
            Life life = Life.MAPPER.get(player);
            qm.setPlayer(player);

            // Seed unrelated generic money before entering the forest
            inv.setItemCount(Item.Type.COIN, 25);
            qm.restoreState(6, 4);
            qm.onEnterMap("JUNGLEMAP1", player);
            check(qm.getStage() == 7, "Entering JUNGLEMAP1 advances Stage 6 -> 7");

            // 1. Early interaction before speaking with Forest Spirit: wrong coin1 bombs (recoverable) + true coin3
            Entity coin1 = addNpc(engine, "coin1", 10.2f, 10f);
            tapKey(kc, engine, Input.Keys.E);
            check(!engine.getEntities().contains(coin1, true), "Interacting with coin1 removes decoy coin1");
            int bombCount = engine.getEntitiesFor(Family.all(BombComponent.class).get()).size();
            check(bombCount == 2, "coin1 spawns 2 timed trap bombs");
            check(countItemsOfType(engine, Item.Type.BOMB) == 0,
                "Spawned trap bombs are not pickup Items (cannot be silently picked up before detonating)");
            for (int f = 0; f < 70; f++) {
                engine.update(1f / 60f);
            }
            check(engine.getEntitiesFor(Family.all(BombComponent.class).get()).size() == 0, "Bombs removed after detonation");
            check(life.getLife() < 20f && life.getLife() > 0f, "coin1 bombs deal recoverable damage");
            life.setLife(20f);

            Entity coin3 = addNpc(engine, "coin3", 10.2f, 10f);
            tapKey(kc, engine, Input.Keys.E);
            check(!engine.getEntities().contains(coin3, true), "True coin3 removed on pickup");
            check(inv.getItemCount(Item.Type.SILVER_COIN) == 1 && inv.getItemCount(Item.Type.COIN) == 25,
                "coin3 grants 1 SILVER_COIN relic without altering 25 unrelated COIN money");
            check(qm.isForestCoinCollected() && vm.getSilverCoins() == 1,
                "QuestManager and ViewModel record Silver Coin collection");

            // Revisit Jungle 1: coin3 cannot be farmed again
            addNpc(engine, "coin3", 17f, 1f);
            qm.onEnterMap("JUNGLEMAP1", player);
            check(countNpcsNamed(engine, "coin3") == 0, "Revisit removes coin3 so Silver Coin cannot be farmed");

            // 2. Jungle 2 scarecrows: no hidden cup via E search, exact 1 hit per strike, detach/revisit preserves progress
            Entity hiddenCup = engine.createEntity();
            com.badlogic.gdx.physics.box2d.BodyDef bd = new com.badlogic.gdx.physics.box2d.BodyDef();
            bd.type = com.badlogic.gdx.physics.box2d.BodyDef.BodyType.StaticBody;
            bd.position.set(10.2f, 10f);
            com.badlogic.gdx.physics.box2d.Body cupBody = world.createBody(bd);
            cupBody.setUserData(hiddenCup);
            hiddenCup.add(new Npc("silvercup", new String[0]))
                .add(new Graphic(null, com.badlogic.gdx.graphics.Color.WHITE.cpy()))
                .add(new Physic(cupBody, new Vector2(10.2f, 10f)))
                .add(new Transform(new Vector2(10.2f, 10f), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f));
            engine.addEntity(hiddenCup);
            spm.registerSilverCup(hiddenCup, engine);
            check(!cupBody.isActive() && Graphic.MAPPER.get(hiddenCup).getColor().a == 0f,
                "Silver Cup starts hidden and inactive before scarecrow puzzle solved");

            // Pressing E directly next to hidden cup MUST NOT collect it!
            tapKey(kc, engine, Input.Keys.E);
            check(inv.getItemCount(Item.Type.SILVER_CUP) == 0 && engine.getEntities().contains(hiddenCup, true),
                "Hidden Silver Cup cannot be collected via E search before puzzle is solved");

            Entity sc1 = engine.createEntity();
            sc1.add(new ScarecrowComponent(1)).add(new Life(99999, 9999f));
            engine.addEntity(sc1);
            Entity sc2 = engine.createEntity();
            sc2.add(new ScarecrowComponent(2)).add(new Life(99999, 9999f));
            engine.addEntity(sc2);
            Entity sc3 = engine.createEntity();
            sc3.add(new ScarecrowComponent(3)).add(new Life(99999, 9999f));
            engine.addEntity(sc3);

            sc1.add(new Damaged(100f, player));
            engine.update(1f / 60f);
            check(spm.getHits(1) == 1, "Single strike increments scarecrow 1 by exactly 1");
            sc1.add(new Damaged(100f, player));
            engine.update(1f / 60f);
            check(spm.getHits(1) == 0, "Scarecrow 1 wraps 1 -> 0 cleanly");
            sc1.add(new Damaged(100f, player));
            engine.update(1f / 60f);
            check(spm.getHits(1) == 1, "Scarecrow 1 wraps 0 -> 1 cleanly");

            for (int i = 0; i < 2; i++) {
                sc2.add(new Damaged(100f, player));
                engine.update(1f / 60f);
            }
            check(spm.getHits(2) == 2 && !spm.isSolved(), "Scarecrow 2 reaches 2/2");

            // Map transfer detachScene preserves partial hits (1, 2, 0) without stale ref
            spm.detachScene();
            check(spm.getHits(1) == 1 && spm.getHits(2) == 2 && spm.getHits(3) == 0 && !spm.isSolved(),
                "detachScene preserves partial scarecrow progress across map transfers");
            spm.registerSilverCup(hiddenCup, engine);
            check(!cupBody.isActive(), "Unresolved cup stays hidden after re-registering");

            for (int i = 0; i < 3; i++) {
                sc3.add(new Damaged(100f, player));
                engine.update(1f / 60f);
            }
            check(spm.isSolved() && cupBody.isActive() && Graphic.MAPPER.get(hiddenCup).getColor().a == 1f,
                "Solving 1/2/3 reveals and activates Silver Cup");

            // Solved-but-unclaimed cup survives map transfer detach + re-register
            spm.detachScene();
            Graphic.MAPPER.get(hiddenCup).getColor().a = 0f;
            cupBody.setActive(false);
            spm.registerSilverCup(hiddenCup, engine);
            check(spm.isSolved() && !spm.isSilverCupCollected() && cupBody.isActive()
                && Graphic.MAPPER.get(hiddenCup).getColor().a == 1f,
                "Solved but unclaimed Silver Cup remains visible and active after revisit");

            // Now E collects revealed cup and clears entity ref (no stale reference!)
            tapKey(kc, engine, Input.Keys.E);
            check(inv.getItemCount(Item.Type.SILVER_CUP) == 1 && spm.isSilverCupCollected()
                && !engine.getEntities().contains(hiddenCup, true),
                "Revealed Silver Cup collected via E and removed");

            // Revisit Jungle 2 after collecting cup: newly loaded map cup is removed (no duplicate farm)
            Entity revisitCup = engine.createEntity();
            revisitCup.add(new Npc("silvercup", new String[0]))
                .add(new Graphic(null, com.badlogic.gdx.graphics.Color.WHITE.cpy()))
                .add(new Transform(new Vector2(10.2f, 10f), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f));
            engine.addEntity(revisitCup);
            spm.registerSilverCup(revisitCup, engine);
            check(!engine.getEntities().contains(revisitCup, true),
                "Already-claimed Silver Cup is removed on Jungle 2 revisit (no duplicate farming)");

            // 3. Jungle 3 chests: trap chest recoverable + real Silver Key chest non-repeatable
            Entity trapChest = engine.createEntity();
            trapChest.add(new Chest(null, null, "TRAP", 2f))
                .add(new Transform(new Vector2(10.2f, 10f), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f));
            engine.addEntity(trapChest);
            tapKey(kc, engine, Input.Keys.E);
            engine.update(1f / 60f);
            check(Chest.MAPPER.get(trapChest).isOpen() && life.getLife() == 18f,
                "Jungle 3 trap chest deals 2 recoverable HP damage");
            engine.removeEntity(trapChest);

            Entity keyChest = engine.createEntity();
            com.badlogic.gdx.maps.MapObject chestObj = new com.badlogic.gdx.maps.MapObject();
            chestObj.setName("chest1");
            keyChest.add(new Chest(null, null, "SILVER_KEY", 0f))
                .add(new Tiled(chestObj, 948))
                .add(new Transform(new Vector2(10.2f, 10f), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f));
            engine.addEntity(keyChest);
            tapKey(kc, engine, Input.Keys.E);
            check(Chest.MAPPER.get(keyChest).isOpen() && inv.getItemCount(Item.Type.SILVER_KEY) == 1
                && qm.isForestKeyCollected(),
                "Jungle 3 chest1 grants Silver Key and marks forestKeyCollected");

            // Revisit Jungle 3: chest1 marked open on enter so Silver Key cannot be farmed
            Chest.MAPPER.get(keyChest).setOpen(false);
            qm.onEnterMap("JUNGLEMAP3", player);
            check(Chest.MAPPER.get(keyChest).isOpen(),
                "Revisit to Jungle 3 marks chest1 open so Silver Key cannot be farmed");
            engine.removeEntity(keyChest);

            // 4. Forest Spirit hand-in with early relics: 7 -> 8 -> 9 (1 key, 25 coins preserved) -> 10
            Entity spirit = addNpc(engine, "Forest_Spirit", 10.3f, 10f);
            qm.onTalkToNpc(spirit, player);
            check(qm.getStage() == 8 && inv.getItemCount(Item.Type.SILVER_COIN) == 1,
                "Talking to Forest Spirit after early relic collection advances Stage 7 -> 8 keeping relics");

            qm.onTalkToNpc(spirit, player);
            check(qm.getStage() == 9, "Handing all 3 silver relics advances Stage 8 -> 9");
            check(inv.getItemCount(Item.Type.SILVER_COIN) == 0
                && inv.getItemCount(Item.Type.SILVER_CUP) == 0
                && inv.getItemCount(Item.Type.SILVER_KEY) == 0
                && inv.getItemCount(Item.Type.COIN) == 25,
                "Single hand-in consumes 1 of each relic and preserves all 25 unrelated coins");
            check(countItemsOfType(engine, Item.Type.GOLD_KEY) == 1,
                "Exactly one physical Golden Key spawned beside Forest Spirit");

            // Repeated Spirit talk / revisit at Stage 9 never duplicates Golden Key
            qm.onTalkToNpc(spirit, player);
            qm.onEnterMap("JUNGLEMAP1", player);
            check(countItemsOfType(engine, Item.Type.GOLD_KEY) == 1,
                "Repeated Spirit talk/revisit at Stage 9 never duplicates Golden Key");

            // Pick up Golden Key via E -> Stage 10, no double pickup
            Entity goldKey = findItemOfType(engine, Item.Type.GOLD_KEY);
            Transform gkT = Transform.MAPPER.get(goldKey);
            Transform.MAPPER.get(player).getPosition().set(gkT.getPosition());
            tapKey(kc, engine, Input.Keys.E);
            check(inv.getItemCount(Item.Type.GOLD_KEY) == 1 && qm.getStage() == 10,
                "Picking up Golden Key advances Stage 9 -> 10 with exactly 1 Golden Key");
            check(countItemsOfType(engine, Item.Type.GOLD_KEY) == 0, "Golden Key entity removed after pickup");

            // 5. Return to Chief -> Stage 11 (+30 coins -> 55, 1 shard) -> pickup -> Stage 12 -> North gate allowed
            Entity chief = addNpc(engine, "truong_lang", 35f, 35f);
            qm.onTalkToNpc(chief, player);
            check(qm.getStage() == 11 && inv.getItemCount(Item.Type.COIN) == 55
                && countItemsOfType(engine, Item.Type.MAGIC_SHARD) == 1,
                "Chief at Stage 10 awards +30 coins (total 55) and 1 Magic Shard");
            Entity shard = findItemOfType(engine, Item.Type.MAGIC_SHARD);
            Item.MAPPER.get(shard).setCollectedBy(player);
            engine.update(1f / 60f);
            check(qm.getStage() == 12 && inv.getItemCount(Item.Type.MAGIC_SHARD) == 1,
                "Magic Shard pickup advances Stage 11 -> 12");
            check(GameScreen.isPortalAllowed(MapAsset.VILLAGE, MapAsset.ICEMAP1, inv, 12),
                "North portal to ICEMAP1 opens at Stage 12 with Magic Shard");
        } finally {
            qm.setConfigurator(null);
            qm.reset();
            spm.reset();
            RespawnState.getInstance().setEntityRespawnTimes(null);
            world.dispose();
        }
    }

    private static void testN3FPersistenceAndLegacySaves(Path dir) throws IOException {
        Files.createDirectories(dir);
        Path savePath = dir.resolve("save.json");
        SaveService service = new SaveService(savePath);

        // 1. Round-trip partial scarecrow counters + silver coin + unrelated money
        SaveData partial = validSave(MapAsset.JUNGLEMAP2, 6f, 8f, 18f, 20f);
        partial.questStage = 8;
        partial.playerCoins = 12;
        partial.playerSilverCoins = 1;
        partial.scarecrowHits1 = 1;
        partial.scarecrowHits2 = 2;
        partial.scarecrowHits3 = 0;
        partial.scarecrowSolved = false;
        partial.forestCoinCollected = true;
        partial.forestCupCollected = false;
        partial.forestKeyCollected = false;
        partial.hasForestTrialState = true;
        check(service.save(partial), "Save partial forest trial progress succeeds");

        SaveService.LoadResult partialRes = service.loadResult();
        check(partialRes.isSuccess(), "Reload partial forest trial save succeeds");
        SaveData loadedPartial = partialRes.getData();
        check(loadedPartial.playerCoins == 12 && loadedPartial.playerSilverCoins == 1
            && loadedPartial.scarecrowHits1 == 1 && loadedPartial.scarecrowHits2 == 2
            && loadedPartial.scarecrowHits3 == 0 && !loadedPartial.scarecrowSolved
            && loadedPartial.forestCoinCollected && !loadedPartial.forestCupCollected
            && !loadedPartial.forestKeyCollected && !loadedPartial.legacyCoinRelicEligible,
            "Partial forest trial fields round-trip accurately without enabling legacy coin fallback");

        // 2. Round-trip solved-but-unclaimed Silver Cup
        SaveData solvedUnclaimed = validSave(MapAsset.JUNGLEMAP2, 11f, 7f, 20f, 20f);
        solvedUnclaimed.questStage = 8;
        solvedUnclaimed.scarecrowHits1 = 1;
        solvedUnclaimed.scarecrowHits2 = 2;
        solvedUnclaimed.scarecrowHits3 = 3;
        solvedUnclaimed.scarecrowSolved = true;
        solvedUnclaimed.forestCupCollected = false;
        solvedUnclaimed.hasForestTrialState = true;
        check(service.save(solvedUnclaimed), "Save solved-but-unclaimed Silver Cup succeeds");
        SaveData loadedSolved = service.load();
        check(loadedSolved != null && loadedSolved.scarecrowSolved && !loadedSolved.forestCupCollected
            && loadedSolved.scarecrowHits1 == 1 && loadedSolved.scarecrowHits2 == 2 && loadedSolved.scarecrowHits3 == 3,
            "Solved-but-unclaimed Silver Cup persists accurately across save/reload");

        // 3. Bounds validation on new fields
        SaveService.LoadResult clampedRes = SaveService.parseAndValidate(
            "{\"mapName\":\"JUNGLEMAP2\",\"playerHp\":20,\"playerMaxHp\":20,\"questStage\":8,"
                + "\"scarecrowHits1\":9,\"scarecrowHits2\":-3,\"scarecrowHits3\":99,\"playerSilverCoins\":-5}");
        check(clampedRes.isSuccess(), "Out-of-range numeric scarecrow hits clamp safely");
        SaveData clamped = clampedRes.getData();
        check(clamped.scarecrowHits1 == 1 && clamped.scarecrowHits2 == 0 && clamped.scarecrowHits3 == 3
            && clamped.playerSilverCoins == 0,
            "Scarecrow hits clamped to 0..1 / 0..2 / 0..3 and negative silver coins clamped to 0");
        check(SaveService.parseAndValidate("{\"mapName\":\"JUNGLEMAP2\",\"playerHp\":20,\"scarecrowHits1\":\"bad\"}")
            .getStatus() == SaveService.LoadStatus.MALFORMED,
            "Non-numeric scarecrowHits1 rejected as MALFORMED");

        // 4. Legacy Stage 6 save with 20 unrelated coins MUST NOT qualify as Silver Coin in forest
        SaveService.LoadResult legacyStage6 = SaveService.parseAndValidate(
            "{\"mapName\":\"VILLAGE\",\"playerX\":10,\"playerY\":10,\"playerHp\":20,\"playerMaxHp\":20,"
                + "\"questStage\":6,\"playerCoins\":20,\"playerJungleMapKeys\":1}");
        check(legacyStage6.isSuccess() && !legacyStage6.getData().legacyCoinRelicEligible
            && legacyStage6.getData().playerCoins == 20,
            "Legacy stage 6 save keeps 20 coins as unrelated money without free coin relic credit");

        // 5. Legacy Stage 8 save carrying relics (playerCoins=15, playerSilverCups=1, playerSilverKeys=1)
        SaveService.LoadResult legacyStage8 = SaveService.parseAndValidate(
            "{\"mapName\":\"JUNGLEMAP1\",\"playerX\":7,\"playerY\":7,\"playerHp\":20,\"playerMaxHp\":20,"
                + "\"questStage\":8,\"playerCoins\":15,\"playerSilverCups\":1,\"playerSilverKeys\":1}");
        check(legacyStage8.isSuccess() && legacyStage8.getData().legacyCoinRelicEligible
            && legacyStage8.getData().forestCupCollected && legacyStage8.getData().forestKeyCollected
            && legacyStage8.getData().scarecrowSolved,
            "Legacy stage 8 carried-relic save enables legacy coin fallback and prevents duplicate cup/key farm");

        World world = new World(Vector2.Zero, true);
        Engine engine = new Engine();
        QuestManager qm = QuestManager.INSTANCE;
        ScarecrowPuzzleManager spm = ScarecrowPuzzleManager.INSTANCE;
        try {
            TiledAshleyConfigurator cfg = new TiledAshleyConfigurator(engine, world, null);
            qm.reset();
            spm.reset();
            qm.setConfigurator(cfg);

            Entity player = createTestPlayer(engine, 7f, 7f);
            Entity spirit = addNpc(engine, "Forest_Spirit", 7.5f, 7f);
            Inventory inv = Inventory.MAPPER.get(player);

            // Apply legacy stage 8 carried relics
            SaveData l8 = legacyStage8.getData();
            inv.setItemCount(Item.Type.COIN, l8.playerCoins);
            inv.setItemCount(Item.Type.SILVER_CUP, l8.playerSilverCups);
            inv.setItemCount(Item.Type.SILVER_KEY, l8.playerSilverKeys);
            qm.restoreState(l8.questStage, 4);
            qm.restoreForestTrialState(l8.forestCoinCollected, l8.forestCupCollected,
                l8.forestKeyCollected, l8.legacyCoinRelicEligible);
            qm.onTalkToNpc(spirit, player);
            check(qm.getStage() == 9 && inv.getItemCount(Item.Type.COIN) == 14
                && inv.getItemCount(Item.Type.SILVER_CUP) == 0 && inv.getItemCount(Item.Type.SILVER_KEY) == 0
                && countItemsOfType(engine, Item.Type.GOLD_KEY) == 1,
                "Legacy stage 8 carried relics hand in once, preserve 14 unrelated coins, spawn 1 Gold Key");

            // 6. Legacy Stage 8 save with pre-owned GOLD_KEY -> advances to Stage 10 without duplicate key or coin loss
            removeAllPickups(engine);
            SaveService.LoadResult legacyPreKey = SaveService.parseAndValidate(
                "{\"mapName\":\"JUNGLEMAP1\",\"playerX\":7,\"playerY\":7,\"playerHp\":20,\"playerMaxHp\":20,"
                    + "\"questStage\":8,\"playerCoins\":10,\"playerGoldKeys\":1}");
            check(legacyPreKey.isSuccess(), "Legacy stage 8 pre-owned Gold Key save loads cleanly");
            inv.setItemCount(Item.Type.COIN, 10);
            inv.setItemCount(Item.Type.SILVER_COIN, 0);
            inv.setItemCount(Item.Type.SILVER_CUP, 0);
            inv.setItemCount(Item.Type.SILVER_KEY, 0);
            inv.setItemCount(Item.Type.GOLD_KEY, 1);
            qm.restoreState(8, 4);
            qm.restoreForestTrialState(false, false, false, legacyPreKey.getData().legacyCoinRelicEligible);
            qm.onTalkToNpc(spirit, player);
            check(qm.getStage() == 10 && inv.getItemCount(Item.Type.GOLD_KEY) == 1
                && inv.getItemCount(Item.Type.COIN) == 10 && countItemsOfType(engine, Item.Type.GOLD_KEY) == 0,
                "Legacy stage 8 pre-owned Gold Key advances to Stage 10 with no duplicate key and coins untouched");

            // 7. Legacy Stage 9 unclaimed physical reward -> spawns 1 Gold Key on enter, no relic farming
            removeAllPickups(engine);
            SaveService.LoadResult legacyStage9Unclaimed = SaveService.parseAndValidate(
                "{\"mapName\":\"JUNGLEMAP1\",\"playerX\":7,\"playerY\":7,\"playerHp\":20,\"playerMaxHp\":20,"
                    + "\"questStage\":9,\"playerGoldKeys\":0}");
            check(legacyStage9Unclaimed.isSuccess() && legacyStage9Unclaimed.getData().forestCoinCollected
                && legacyStage9Unclaimed.getData().forestCupCollected && legacyStage9Unclaimed.getData().forestKeyCollected,
                "Legacy stage 9 unclaimed save marks trials complete");
            inv.setItemCount(Item.Type.GOLD_KEY, 0);
            qm.restoreState(9, 4);
            qm.restoreForestTrialState(true, true, true, false);
            qm.onEnterMap("JUNGLEMAP1", player);
            check(qm.getStage() == 9 && countItemsOfType(engine, Item.Type.GOLD_KEY) == 1,
                "Legacy stage 9 unclaimed reward spawns 1 physical Gold Key on JUNGLEMAP1 enter");

            // 8. Legacy Stage 9 save with pre-owned GOLD_KEY -> advances to Stage 10 on enter without duplicate key
            removeAllPickups(engine);
            inv.setItemCount(Item.Type.GOLD_KEY, 1);
            qm.restoreState(9, 4);
            qm.restoreForestTrialState(true, true, true, false);
            qm.onEnterMap("JUNGLEMAP1", player);
            check(qm.getStage() == 10 && countItemsOfType(engine, Item.Type.GOLD_KEY) == 0,
                "Legacy stage 9 with pre-owned Gold Key advances immediately to Stage 10 with no duplicate key");

            // 9. New Game reset clears all forest trial & scarecrow state
            qm.reset();
            spm.reset();
            check(!qm.isForestCoinCollected() && !qm.isForestCupCollected() && !qm.isForestKeyCollected()
                && !qm.isLegacyCoinRelicEligible() && !spm.isSolved() && !spm.isSilverCupCollected()
                && spm.getHits(1) == 0 && spm.getHits(2) == 0 && spm.getHits(3) == 0,
                "New Game reset clears all forest trial and scarecrow state cleanly");
        } finally {
            qm.setConfigurator(null);
            qm.reset();
            spm.reset();
            world.dispose();
        }
    }

    private static SaveData validSave(MapAsset map, float x, float y, float hp, float maxHp) {
        SaveData d = new SaveData();
        d.mapName = map.name();
        d.playerX = x;
        d.playerY = y;
        d.playerHp = hp;
        d.playerMaxHp = maxHp;
        d.playerLevel = 1;
        d.unlockedWeapons = List.of("FIST");
        d.currentWeaponIndex = 0;
        return d;
    }

    private static long countMatchingSiblings(Path dir, String prefix) throws IOException {
        return listMatchingSiblings(dir, prefix).size();
    }

    private static List<Path> listMatchingSiblings(Path dir, String prefix) throws IOException {
        try (var stream = Files.list(dir)) {
            return stream.filter(p -> p.getFileName().toString().startsWith(prefix)).toList();
        }
    }

    private static Entity createTestPlayer(Engine engine, float x, float y) {
        Entity e = engine.createEntity();
        e.add(new Player())
            .add(new Controller())
            .add(new Move(4f))
            .add(new Life(20, 0f))
            .add(new Experience(0f, 1, 100f))
            .add(new Inventory())
            .add(new CombatState())
            .add(new Transform(new Vector2(x, y), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f));
        engine.addEntity(e);
        return e;
    }

    private static Entity addNpc(Engine engine, String name, float x, float y) {
        Entity e = engine.createEntity();
        e.add(new Npc(name, new String[]{"Hi"}))
            .add(new Transform(new Vector2(x, y), 1, new Vector2(1f, 1f), new Vector2(1f, 1f), 0f, 0f));
        engine.addEntity(e);
        return e;
    }

    private static void tapKey(KeyboardController kc, Engine engine, int keycode) {
        kc.keyDown(keycode);
        kc.keyUp(keycode);
        engine.update(1f / 60f);
    }

    private static int countNpcsNamed(Engine engine, String name) {
        int count = 0;
        for (Entity e : engine.getEntitiesFor(Family.all(Npc.class).get())) {
            Npc npc = Npc.MAPPER.get(e);
            if (npc != null && name.equalsIgnoreCase(npc.getName())) count++;
        }
        return count;
    }

    private static int countItemsOfType(Engine engine, Item.Type type) {
        int count = 0;
        for (Entity e : engine.getEntitiesFor(Family.all(Item.class).get())) {
            Item item = Item.MAPPER.get(e);
            if (item != null && item.getType() == type) count++;
        }
        return count;
    }

    private static Entity findItemOfType(Engine engine, Item.Type type) {
        for (Entity e : engine.getEntitiesFor(Family.all(Item.class).get())) {
            Item item = Item.MAPPER.get(e);
            if (item != null && item.getType() == type) return e;
        }
        return null;
    }

    private static void removeAllPickups(Engine engine) {
        List<Entity> toRemove = new ArrayList<>();
        for (Entity e : engine.getEntitiesFor(Family.all(Item.class).get())) {
            toRemove.add(e);
        }
        for (Entity e : engine.getEntitiesFor(Family.all(Npc.class).get())) {
            Npc npc = Npc.MAPPER.get(e);
            if (npc != null && npc.getName() != null && npc.getName().startsWith("WEAPON_")) {
                toRemove.add(e);
            }
        }
        for (Entity e : toRemove) {
            engine.removeEntity(e);
        }
    }

    private static void deleteTree(Path root) throws IOException {
        if (!Files.exists(root)) return;
        try (var stream = Files.walk(root)) {
            List<Path> paths = stream.sorted((a, b) -> b.compareTo(a)).toList();
            for (Path p : paths) {
                Files.deleteIfExists(p);
            }
        }
    }

    private static void check(boolean condition, String message) {
        checksRun++;
        if (!condition) {
            throw new AssertionError("FAILED: " + message);
        }
    }

    private static void checkNear(float actual, float expected, float eps, String message) {
        check(Math.abs(actual - expected) <= eps, message + " (expected=" + expected + ", actual=" + actual + ")");
    }

    private static final class StubGame extends GdxGame {
        private final AudioService audio = new AudioService(null) {
            @Override
            public void playSound(SoundAsset soundAsset) {
            }
        };
        private final SaveService saveService;
        Class<? extends Screen> lastScreen;

        StubGame(SaveService saveService) {
            this.saveService = saveService;
        }

        @Override
        public AudioService getAudioService() {
            return audio;
        }

        @Override
        public SaveService getSaveService() {
            return saveService;
        }

        @Override
        public void setScreen(Class<? extends Screen> screenClass) {
            this.lastScreen = screenClass;
        }
    }
}
