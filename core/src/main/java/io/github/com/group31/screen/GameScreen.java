package io.github.com.group31.screen;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.maps.tiled.TiledMap;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.World;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import io.github.com.group31.GdxGame;
import io.github.com.group31.asset.MapAsset;
import io.github.com.group31.asset.SkinAsset;
import io.github.com.group31.audio.AudioService;
import io.github.com.group31.combat.Weapon;
import io.github.com.group31.component.CombatState;
import io.github.com.group31.component.Dead;
import io.github.com.group31.component.Experience;
import io.github.com.group31.component.Inventory;
import io.github.com.group31.component.Item;
import io.github.com.group31.component.Life;
import io.github.com.group31.component.Physic;
import io.github.com.group31.component.Player;
import io.github.com.group31.component.Transform;
import io.github.com.group31.component.Trigger;
import io.github.com.group31.input.GameControllerState;
import io.github.com.group31.input.KeyboardController;
import io.github.com.group31.quest.QuestManager;
import io.github.com.group31.save.SaveData;
import io.github.com.group31.save.SaveService;
import io.github.com.group31.system.AiSystem;
import io.github.com.group31.system.AnimationSystem;
import io.github.com.group31.system.AttackSystem;
import io.github.com.group31.system.CameraSystem;
import io.github.com.group31.system.ControllerSystem;
import io.github.com.group31.system.DamagedSystem;
import io.github.com.group31.system.DeadSystem;
import io.github.com.group31.system.FacingSystem;
import io.github.com.group31.system.FsmSystem;
import io.github.com.group31.system.ItemSystem;
import io.github.com.group31.system.LifeSystem;
import io.github.com.group31.system.MapHazardSystem;
import io.github.com.group31.system.PhysicDebugRenderSystem;
import io.github.com.group31.system.PhysicMoveSystem;
import io.github.com.group31.system.PhysicSystem;
import io.github.com.group31.system.ProjectileSystem;
import io.github.com.group31.system.RenderSystem;
import io.github.com.group31.system.SlashFxLifetimeSystem;
import io.github.com.group31.system.SlashFxSystem;
import io.github.com.group31.system.SpawnSystem;
import io.github.com.group31.system.TriggerSystem;
import io.github.com.group31.system.WeaponHandSystem;
import io.github.com.group31.tiled.TiledAshleyConfigurator;
import io.github.com.group31.tiled.TiledService;
import io.github.com.group31.ui.model.GameViewModel;
import io.github.com.group31.ui.view.GameView;

import java.util.ArrayList;
import java.util.function.Consumer;

public class GameScreen extends ScreenAdapter {
    private static final Family PLAYER_FAMILY = Family.all(Player.class).get();

    private final GdxGame game;
    private final Stage stage;
    private final Skin skin;
    private final GameViewModel viewModel;
    private final Viewport uiViewport;
    private final TiledService tiledService;
    private final Engine engine;
    private final TiledAshleyConfigurator tiledAshleyConfigurator;
    private final World physicWorld;
    private final KeyboardController keyboardController;
    private final AudioService audioService;
    private GameView gameView;

    private boolean active = false;
    private long screenSessionId = 0L;
    private boolean portalTransitionPending = false;
    private boolean checkpointWritesBlocked = false;

    public GameScreen(GdxGame game) {
        this.game = game;
        this.uiViewport = new FitViewport(320f, 180f);
        this.stage = new Stage(uiViewport, game.getBatch());
        this.skin = game.getAssetService().get(SkinAsset.DEFAULT);
        this.viewModel = new GameViewModel(game);
        this.audioService = game.getAudioService();
        this.physicWorld = new World(Vector2.Zero, true);
        this.physicWorld.setAutoClearForces(false);
        this.tiledService = new TiledService(game.getAssetService(), this.physicWorld);
        this.engine = new Engine();
        this.tiledAshleyConfigurator = new TiledAshleyConfigurator(this.engine, this.physicWorld, this.game.getAssetService());
        QuestManager.INSTANCE.setConfigurator(this.tiledAshleyConfigurator);
        this.keyboardController = new KeyboardController(GameControllerState.class, engine, null);

        this.engine.addSystem(new AiSystem());
        this.engine.addSystem(new SpawnSystem(this.tiledAshleyConfigurator));
        this.engine.addSystem(new PhysicMoveSystem());
        this.engine.addSystem(new PhysicSystem(physicWorld, 1 / 60f));
        this.engine.addSystem(new FacingSystem());
        this.engine.addSystem(new AttackSystem(physicWorld, audioService));
        this.engine.addSystem(new FsmSystem());
        // DamagedSystem must run after FsmSystem to correctly
        // detect when a damaged animation should be played.
        // This is done by checking if an entity has a Damaged component,
        // and this component is removed in the DamagedSystem.
        this.engine.addSystem(new MapHazardSystem(this.tiledService, this.audioService));
        this.engine.addSystem(new DamagedSystem(viewModel));
        this.engine.addSystem(new TriggerSystem(audioService));
        this.engine.addSystem(new ItemSystem(audioService, viewModel));
        this.engine.addSystem(new LifeSystem(this.viewModel));
        this.engine.addSystem(new DeadSystem(this.viewModel));
        this.engine.addSystem(new AnimationSystem(game.getAssetService()));
        this.engine.addSystem(new CameraSystem(game.getCamera()));
        this.engine.addSystem(new SlashFxLifetimeSystem());
        this.engine.addSystem(new SlashFxSystem(this.engine, game.getAssetService()));
        WeaponHandSystem weaponHandSystem = new WeaponHandSystem(game.getBatch(), game.getAssetService());
        this.engine.addSystem(weaponHandSystem);
        this.engine.addSystem(new RenderSystem(game.getBatch(), game.getViewport(), game.getCamera(), weaponHandSystem));
        this.engine.addSystem(new PhysicDebugRenderSystem(this.physicWorld, game.getCamera()));
        this.engine.addSystem(new ProjectileSystem());
        this.engine.addSystem(new ControllerSystem(game, audioService, viewModel,
            physicWorld, game.getAssetService(), this.keyboardController));
    }

    private void resetInputAndModalState(boolean activateGameState) {
        if (activateGameState) {
            this.keyboardController.setActiveState(GameControllerState.class);
        } else {
            this.keyboardController.reset();
        }
        ControllerSystem controllerSystem = this.engine.getSystem(ControllerSystem.class);
        if (controllerSystem != null) {
            controllerSystem.resetState();
        }
        this.viewModel.closeMenu();
        this.viewModel.hideDialogue();
    }

    @Override
    public void show() {
        this.active = true;
        final long sessionId = ++this.screenSessionId;
        this.portalTransitionPending = false;
        this.checkpointWritesBlocked = false;

        disposeGameView();
        this.viewModel.clearPropertyChanges();
        this.game.setInputProcessors(stage, keyboardController);
        resetInputAndModalState(true);
        this.viewModel.resetState();

        gameView = new GameView(stage, skin, this.viewModel, this.game.getAssetService());
        this.stage.addActor(gameView);
        this.viewModel.onPropertyChange(GameViewModel.PLAYER_DEAD, Boolean.class, isDead -> {
            if (Boolean.TRUE.equals(isDead) && this.active && sessionId == this.screenSessionId) {
                Gdx.app.debug("GameScreen", "PLAYER_DEAD received! Switching to GameOverScreen...");
                // postRunnable ensures screen transition happens outside engine.update()
                Gdx.app.postRunnable(() -> {
                    if (this.active && this.game.getScreen() == GameScreen.this && sessionId == this.screenSessionId) {
                        this.game.setScreen(GameOverScreen.class);
                    }
                });
            }
        });

        Consumer<TiledMap> renderConsumer = this.engine.getSystem(RenderSystem.class)::setMap;
        Consumer<TiledMap> cameraConsumer = this.engine.getSystem(CameraSystem.class)::setMap;
        Consumer<TiledMap> audioConsumer = this.audioService::setMap;
        Consumer<TiledMap> spawnConsumer = this.tiledAshleyConfigurator::setCurrentMap;
        this.tiledService.setMapChangeConsumer(
            spawnConsumer.andThen(renderConsumer).andThen(cameraConsumer).andThen(audioConsumer));
        this.tiledService.setLoadTriggerConsumer(tiledAshleyConfigurator::onLoadTrigger);
        this.tiledService.setLoadObjectConsumer(tiledAshleyConfigurator::onLoadObject);
        this.tiledService.setLoadTileConsumer(tiledAshleyConfigurator::onLoadTile);
        QuestManager.INSTANCE.setConfigurator(this.tiledAshleyConfigurator);

        this.engine.getSystem(TriggerSystem.class).registerTrigger("portal_trigger", this::portalTrigger);

        boolean forceNewGame = this.game.consumeNewGameRequest();
        MapAsset startMapAsset = MapAsset.ICEMAP1;
        SaveData loadedData = null;
        String readFailureWarning = null;

        SaveService saveService = game.getSaveService();
        if (!forceNewGame && saveService != null) {
            SaveService.LoadResult result = saveService.loadResult();
            if (result.isSuccess()) {
                loadedData = result.getData();
                startMapAsset = result.getMapAsset();
            } else if (result.getStatus() == SaveService.LoadStatus.IO_ERROR) {
                // Never overwrite save.json on Escape/portal/close after an I/O read failure.
                this.checkpointWritesBlocked = true;
                readFailureWarning = "[RED]Save read error: checkpoints paused to protect save.json![]";
            } else if (result.getStatus() == SaveService.LoadStatus.MALFORMED) {
                // Guard against silently replacing malformed saves when entered directly without New Game.
                this.checkpointWritesBlocked = true;
                readFailureWarning = "[RED]Save file damaged: checkpoints paused until New Game![]";
            }
        }

        TiledMap startMap = this.tiledService.loadMap(startMapAsset);
        this.tiledService.setMap(startMap);

        Entity player = findPlayerEntity();
        if (loadedData != null && player != null) {
            restorePlayerState(player, loadedData, startMap, startMapAsset, true);
        } else {
            QuestManager.INSTANCE.setViewModel(viewModel);
            QuestManager.INSTANCE.reset();
            if (player != null) {
                QuestManager.INSTANCE.setPlayer(player);
                QuestManager.INSTANCE.updateQuestHUD();
                syncHudFromPlayer(player);
                if (readFailureWarning != null) {
                    Transform transform = Transform.MAPPER.get(player);
                    if (transform != null) {
                        viewModel.showFloatingText(readFailureWarning,
                            transform.getPosition().x, transform.getPosition().y + 1f);
                    }
                }
            }
        }
    }

    @Override
    public void hide() {
        if (!this.active) {
            return;
        }
        this.active = false;
        this.screenSessionId++;
        this.portalTransitionPending = false;

        // Only save when the player is alive; never overwrite a valid checkpoint with dead state.
        Entity player = findPlayerEntity();
        if (isLivingPlayer(player)) {
            saveLivingCheckpoint(player, currentMapAsset());
        }

        this.viewModel.clearPropertyChanges();
        resetInputAndModalState(false);
        this.engine.removeAllEntities();
        this.stage.clear();
        disposeGameView();
    }

    private void disposeGameView() {
        if (this.gameView != null) {
            this.gameView.dispose();
            this.gameView = null;
        }
    }

    @Override
    public void pause() {
        super.pause();
        this.keyboardController.reset();
        ControllerSystem controllerSystem = this.engine.getSystem(ControllerSystem.class);
        if (controllerSystem != null) {
            controllerSystem.clearHeldInputs();
        }
    }

    @Override
    public void resize(int width, int height) {
        super.resize(width, height);
        uiViewport.update(width, height, true);
    }

    @Override
    public void render(float delta) {
        delta = Math.min(1 / 30f, delta);
        engine.update(delta);

        uiViewport.apply();
        stage.getBatch().setColor(Color.WHITE);
        stage.act(delta);
        stage.draw();
    }

    @Override
    public void dispose() {
        super.dispose();
        for (EntitySystem system : this.engine.getSystems()) {
            if (system instanceof Disposable disposable) {
                disposable.dispose();
            }
        }
        this.physicWorld.dispose();
        this.stage.dispose();
        disposeGameView();
    }

    private void portalTrigger(Trigger trigger, Entity player) {
        if (!this.active || this.portalTransitionPending || this.game.getScreen() != this) {
            return;
        }
        if (trigger.getMapObject() == null || !isLivingPlayer(player)) {
            return;
        }

        String targetMapStr = trigger.getMapObject().getProperties().get("targetMap", String.class);
        MapAsset targetMapAsset = SaveService.parseMapAsset(targetMapStr);
        if (targetMapAsset == null) {
            return;
        }

        if (targetMapAsset == MapAsset.JUNGLEMAP1) {
            Inventory inventory = Inventory.MAPPER.get(player);
            int jungleMapKeys = inventory != null ? inventory.getItemCount(Item.Type.JUNGLE_MAP_KEY) : 0;
            if (jungleMapKeys <= 0) {
                Transform transform = Transform.MAPPER.get(player);
                if (transform != null) {
                    viewModel.showFloatingText("[RED]Yeu cau: Ban do da de (Jungle Map Key)![]",
                        transform.getPosition().x, transform.getPosition().y + 1f);
                }
                return;
            }
        }

        Float targetX = trigger.getMapObject().getProperties().get("targetX", Float.class);
        Float targetY = trigger.getMapObject().getProperties().get("targetY", Float.class);

        this.portalTransitionPending = true;
        final long sessionId = this.screenSessionId;

        // Transition asynchronously via postRunnable to stay outside Ashley's update loop.
        Gdx.app.postRunnable(() -> {
            if (!this.active || this.game.getScreen() != GameScreen.this || sessionId != this.screenSessionId) {
                return;
            }
            try {
                Entity currentPlayer = findPlayerEntity();
                if (!isLivingPlayer(currentPlayer)) {
                    return;
                }

                // 1. Capture live player snapshot before clearing entities
                SaveData snapshot = capturePlayerSnapshot(currentPlayer, currentMapAsset());

                // 2. Reset input/modal/NPC/dash state and clear current map entities
                resetInputAndModalState(true);
                engine.removeAllEntities();

                // 3. Load and activate destination map
                TiledMap newMap = tiledService.loadMap(targetMapAsset);
                tiledService.setMap(newMap);

                // 4. Place destination player, restore state, run quest checks after inventory, then save checkpoint
                Entity newPlayer = findPlayerEntity();
                if (newPlayer != null) {
                    if (targetX != null && targetY != null) {
                        int mapHeightTiles = newMap.getProperties().get("height", 0, Integer.class);
                        int tileHeightPx = newMap.getProperties().get("tileheight", 16, Integer.class);
                        float mapHeightPx = mapHeightTiles * tileHeightPx;

                        float worldX = targetX * GdxGame.UNIT_SCALE;
                        float worldY = (mapHeightPx - targetY) * GdxGame.UNIT_SCALE;
                        if (isWithinMapBounds(newMap, worldX, worldY)) {
                            placePlayer(newPlayer, worldX, worldY, newMap);
                        }
                    }

                    restorePlayerState(newPlayer, snapshot, newMap, targetMapAsset, false);
                    saveLivingCheckpoint(newPlayer, targetMapAsset);
                }
            } finally {
                if (sessionId == this.screenSessionId) {
                    this.portalTransitionPending = false;
                }
            }
        });
    }

    private Entity findPlayerEntity() {
        ImmutableArray<Entity> players = engine.getEntitiesFor(PLAYER_FAMILY);
        return players.size() > 0 ? players.first() : null;
    }

    private boolean isLivingPlayer(Entity player) {
        if (player == null || Dead.MAPPER.has(player)) {
            return false;
        }
        Life life = Life.MAPPER.get(player);
        return life != null && Float.isFinite(life.getLife()) && life.getLife() > 0f;
    }

    private MapAsset currentMapAsset() {
        if (tiledService.getCurrentMap() != null) {
            MapAsset asset = tiledService.getCurrentMap().getProperties().get("mapAsset", MapAsset.class);
            if (asset != null) {
                return asset;
            }
        }
        return MapAsset.ICEMAP1;
    }

    private SaveData capturePlayerSnapshot(Entity player, MapAsset mapAsset) {
        SaveData data = new SaveData();
        Life life = Life.MAPPER.get(player);
        data.playerHp = life != null ? life.getLife() : SaveService.DEFAULT_MAX_HP;
        data.playerMaxHp = life != null ? life.getMaxLife() : SaveService.DEFAULT_MAX_HP;

        Experience xp = Experience.MAPPER.get(player);
        if (xp != null) {
            data.playerXp = xp.getXp();
            data.playerLevel = xp.getLevel();
        } else {
            data.playerXp = 0f;
            data.playerLevel = 1;
        }

        Physic physic = Physic.MAPPER.get(player);
        if (physic != null && physic.getBody() != null) {
            data.playerX = physic.getBody().getPosition().x;
            data.playerY = physic.getBody().getPosition().y;
            data.hasValidPosition = true;
        } else {
            Transform transform = Transform.MAPPER.get(player);
            if (transform != null) {
                data.playerX = transform.getPosition().x;
                data.playerY = transform.getPosition().y;
                data.hasValidPosition = true;
            }
        }

        MapAsset resolvedMap = mapAsset != null ? mapAsset : MapAsset.ICEMAP1;
        data.mapName = resolvedMap.name();
        data.hasValidMap = true;

        Inventory inventory = Inventory.MAPPER.get(player);
        if (inventory != null) {
            data.playerPotions = inventory.getItemCount(Item.Type.POTION_HEALTH);
            data.playerCoins = inventory.getItemCount(Item.Type.COIN);
            data.playerKeys = inventory.getItemCount(Item.Type.KEY);
            data.playerGoldKeys = inventory.getItemCount(Item.Type.GOLD_KEY);
            data.playerSilverKeys = inventory.getItemCount(Item.Type.SILVER_KEY);
            data.playerSoothingHerbs = inventory.getItemCount(Item.Type.SOOTHING_HERB);
            data.playerJungleMapKeys = inventory.getItemCount(Item.Type.JUNGLE_MAP_KEY);
        }

        CombatState cs = CombatState.MAPPER.get(player);
        data.unlockedWeapons = new ArrayList<>();
        if (cs != null && !cs.getUnlockedWeapons().isEmpty()) {
            for (Weapon weapon : cs.getUnlockedWeapons()) {
                data.unlockedWeapons.add(weapon.name());
            }
            data.currentWeaponIndex = cs.getCurrentIndex();
        } else {
            data.unlockedWeapons.add(Weapon.FIST.name());
            data.currentWeaponIndex = 0;
        }

        data.questStage = QuestManager.INSTANCE.getStage();
        data.slimesDefeated = QuestManager.INSTANCE.getSlimesDefeated();
        return data;
    }

    private void restorePlayerState(Entity player, SaveData data, TiledMap map, MapAsset mapAsset, boolean applySavedPosition) {
        Life life = Life.MAPPER.get(player);
        if (life != null) {
            float maxHp = (Float.isFinite(data.playerMaxHp) && data.playerMaxHp > 0f)
                ? data.playerMaxHp
                : life.getMaxLife();
            life.setMaxLife(maxHp);
            float hp = (Float.isFinite(data.playerHp) && data.playerHp > 0f)
                ? Math.min(data.playerHp, maxHp)
                : maxHp;
            life.setLife(hp);
        }

        Experience xp = Experience.MAPPER.get(player);
        if (xp != null) {
            int level = Math.max(1, data.playerLevel);
            float xpVal = Float.isFinite(data.playerXp) ? Math.max(0f, data.playerXp) : 0f;
            xp.setLevel(level);
            xp.setXpToNextLevel(level * 100f);
            xp.setXp(xpVal);
        }

        if (applySavedPosition && data.hasValidPosition && data.hasValidMap
            && isWithinMapBounds(map, data.playerX, data.playerY)) {
            placePlayer(player, data.playerX, data.playerY, map);
        }

        Inventory inventory = Inventory.MAPPER.get(player);
        if (inventory != null) {
            inventory.setItemCount(Item.Type.POTION_HEALTH, data.playerPotions);
            inventory.setItemCount(Item.Type.COIN, data.playerCoins);
            inventory.setItemCount(Item.Type.KEY, data.playerKeys);
            inventory.setItemCount(Item.Type.GOLD_KEY, data.playerGoldKeys);
            inventory.setItemCount(Item.Type.SILVER_KEY, data.playerSilverKeys);
            inventory.setItemCount(Item.Type.SOOTHING_HERB, data.playerSoothingHerbs);
            inventory.setItemCount(Item.Type.JUNGLE_MAP_KEY, data.playerJungleMapKeys);
        }

        CombatState cs = CombatState.MAPPER.get(player);
        if (cs != null) {
            cs.getUnlockedWeapons().clear();
            if (data.unlockedWeapons != null) {
                for (String weaponName : data.unlockedWeapons) {
                    Weapon weapon = SaveService.parseWeaponName(weaponName);
                    if (weapon != null) {
                        cs.unlockWeapon(weapon);
                    }
                }
            }
            if (!cs.getUnlockedWeapons().contains(Weapon.FIST)) {
                cs.getUnlockedWeapons().add(0, Weapon.FIST);
            }
            int idx = (data.currentWeaponIndex >= 0 && data.currentWeaponIndex < cs.getUnlockedWeapons().size())
                ? data.currentWeaponIndex
                : 0;
            cs.setCurrentIndex(idx);
        }

        // Apply quest state & checks AFTER restoring inventory and weapons.
        QuestManager.INSTANCE.setViewModel(viewModel);
        QuestManager.INSTANCE.setPlayer(player);
        QuestManager.INSTANCE.restoreState(data.questStage, data.slimesDefeated);
        QuestManager.INSTANCE.onEnterMap(mapAsset.name(), player);

        syncHudFromPlayer(player);
    }

    private void placePlayer(Entity player, float worldX, float worldY, TiledMap map) {
        Physic physic = Physic.MAPPER.get(player);
        if (physic != null && physic.getBody() != null) {
            physic.getBody().setTransform(worldX, worldY, 0f);
            physic.getPrevPosition().set(worldX, worldY);
        }
        Transform transform = Transform.MAPPER.get(player);
        if (transform != null) {
            transform.getPosition().set(worldX, worldY);
        }
        CameraSystem cameraSystem = engine.getSystem(CameraSystem.class);
        if (cameraSystem != null && map != null) {
            cameraSystem.setMap(map);
        }
    }

    private void syncHudFromPlayer(Entity player) {
        if (player == null) return;

        Life life = Life.MAPPER.get(player);
        if (life != null) {
            viewModel.syncLifeInfo(life.getMaxLife(), life.getLife());
        }

        Experience xp = Experience.MAPPER.get(player);
        if (xp != null) {
            viewModel.updateXpInfo(xp.getXp(), xp.getXpToNextLevel(), xp.getLevel(), false);
        }

        Inventory inventory = Inventory.MAPPER.get(player);
        viewModel.updateInventory(inventory);

        CombatState cs = CombatState.MAPPER.get(player);
        viewModel.updateCombatState(cs);
    }

    private void saveLivingCheckpoint(Entity player, MapAsset mapAsset) {
        if (this.checkpointWritesBlocked) {
            return;
        }
        SaveService saveService = game.getSaveService();
        if (saveService == null || !isLivingPlayer(player)) {
            return;
        }
        SaveData snapshot = capturePlayerSnapshot(player, mapAsset);
        saveService.save(snapshot);
    }

    private static boolean isWithinMapBounds(TiledMap map, float worldX, float worldY) {
        if (map == null || !Float.isFinite(worldX) || !Float.isFinite(worldY)) {
            return false;
        }
        int widthTiles = map.getProperties().get("width", 0, Integer.class);
        int tileWidthPx = map.getProperties().get("tilewidth", 16, Integer.class);
        int heightTiles = map.getProperties().get("height", 0, Integer.class);
        int tileHeightPx = map.getProperties().get("tileheight", 16, Integer.class);
        float mapW = widthTiles * tileWidthPx * GdxGame.UNIT_SCALE;
        float mapH = heightTiles * tileHeightPx * GdxGame.UNIT_SCALE;
        return mapW > 0f && mapH > 0f
            && worldX > 0f && worldX < mapW
            && worldY > 0f && worldY < mapH;
    }
}
