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
import io.github.com.group31.audio.AudioService;
import io.github.com.group31.combat.Weapon;
import io.github.com.group31.component.CombatState;
import io.github.com.group31.component.Controller;
import io.github.com.group31.component.Experience;
import io.github.com.group31.component.Inventory;
import io.github.com.group31.component.Item;
import io.github.com.group31.component.Life;
import io.github.com.group31.component.Move;
import io.github.com.group31.component.Npc;
import io.github.com.group31.component.Player;
import io.github.com.group31.component.Transform;
import io.github.com.group31.input.GameControllerState;
import io.github.com.group31.input.KeyboardController;
import io.github.com.group31.quest.QuestManager;
import io.github.com.group31.save.SaveData;
import io.github.com.group31.save.SaveService;
import io.github.com.group31.screen.GameScreen;
import io.github.com.group31.screen.MenuScreen;
import io.github.com.group31.system.ControllerSystem;
import io.github.com.group31.system.ItemSystem;
import io.github.com.group31.tiled.TiledAshleyConfigurator;
import io.github.com.group31.ui.model.GameOverViewModel;
import io.github.com.group31.ui.model.GameViewModel;
import io.github.com.group31.ui.model.MenuViewModel;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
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
            testValidationBoundsAndUntrustedInput(tempRoot.resolve("validation"));
            testCorruptPreservationSiblingsAndPortableFailures(tempRoot.resolve("failure"));
            testMenuAndRetryTransientFailureRecovery(tempRoot.resolve("menu_retry"));
            testWeaponMatchingAndQuestContinuity();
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
        check(dirtyRes.getMapAsset() == MapAsset.ICEMAP1 && !dirtyRes.hasValidMap() && !d.hasValidPosition,
            "Unknown map falls back to ICEMAP1 and invalidates foreign coordinates");
        checkNear(d.playerHp, 20f, 0.001f, "HP clamped to maxHp");
        checkNear(d.playerXp, 0f, 0.001f, "Negative XP clamped to 0");
        check(d.playerLevel == 1, "Invalid level clamped to 1");
        check(d.playerCoins == 11 && d.playerPotions == 0, "Valid coins preserved and negative potions clamped");
        check(d.questStage == SaveService.MAX_QUEST_STAGE && d.slimesDefeated == 0, "Quest stage and slimes clamped");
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

            // Stage 7 -> 8, 9 -> 10, 10 -> 11 Monk XP + Coins HUD sync
            qm.setStage(7);
            qm.onEnterMap("VILLAGE_HOUSE", player);
            check(qm.getStage() == 8, "Entering VILLAGE_HOUSE advances Stage 7 -> 8");

            qm.setStage(9);
            qm.checkPotionPickup(player);
            check(qm.getStage() == 10, "Potion pickup at Stage 9 advances Stage 9 -> 10");

            Entity monk = addNpc(engine, "Monk", 40f, 40f);
            int coinsBefore = inv.getItemCount(Item.Type.COIN);
            int potionsBefore = inv.getItemCount(Item.Type.POTION_HEALTH);
            qm.onTalkToNpc(monk, player);
            check(qm.getStage() == 11, "Talking to Monk at Stage 10 completes quest (Stage 11)");
            check(inv.getItemCount(Item.Type.COIN) == coinsBefore + 20, "Monk rewards +20 coins");
            check(inv.getItemCount(Item.Type.POTION_HEALTH) == potionsBefore - 1, "Monk consumes 1 quest potion");
            check(xp.getLevel() == 2 && Math.abs(xp.getXp() - 50f) < 0.01f, "Monk rewards +150 XP leveling 1 -> 2 with 50 XP");
            check(vm.getLevel() == 2 && Math.abs(vm.getXp() - 50f) < 0.01f && vm.getCoins() == coinsBefore + 20,
                "Monk reward syncs HUD XP, level, and coins");

            // New Game reset clears stage and partial slime counter
            qm.reset();
            check(qm.getStage() == 0 && qm.getSlimesDefeated() == 0, "QuestManager.reset clears stage and slimesDefeated");
        } finally {
            world.dispose();
        }
    }

    private static void testViewModelResetAndQuestHudSync() {
        StubGame game = new StubGame(null);
        GameViewModel vm = new GameViewModel(game);

        vm.updateLifeInfo(24f, 12f);
        vm.updateXpInfo(75f, 300f, 3, true);
        vm.updateInventory(4, 50, 2, 1, 1, 5, 1);
        vm.updateUnlockedWeapons(List.of("FIST", "RUSTY_SWORD"));
        vm.updateWeaponName(Weapon.RUSTY_SWORD.displayName);
        vm.updateQuestInfo("Old Quest", "Old Objective");
        vm.showDialogue("Monk", "Old line", null);
        vm.toggleMenu();
        vm.setCurrentTab(2);

        vm.resetState();
        check(vm.getLifePoints() == 0 && vm.getMaxLife() == 0, "resetState clears life");
        check(vm.getXp() == 0f && vm.getXpToNextLevel() == 100f && vm.getLevel() == 1, "resetState resets XP/level");
        check(vm.getPotions() == 0 && vm.getCoins() == 0 && vm.getKeys() == 0
            && vm.getGoldKeys() == 0 && vm.getSilverKeys() == 0
            && vm.getSoothingHerbs() == 0 && vm.getJungleMapKeys() == 0, "resetState clears all inventory counts");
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
