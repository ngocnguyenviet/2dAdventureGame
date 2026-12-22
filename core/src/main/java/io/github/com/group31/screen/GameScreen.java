package io.github.com.group31.screen;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.maps.objects.RectangleMapObject;
import com.badlogic.gdx.maps.tiled.TiledMap;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.World;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.TimeUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import io.github.com.group31.GdxGame;
import io.github.com.group31.asset.MapAsset;
import io.github.com.group31.asset.SkinAsset;
import io.github.com.group31.asset.SoundAsset;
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
import io.github.com.group31.component.Tiled;
import io.github.com.group31.component.Transform;
import io.github.com.group31.component.Trigger;
import io.github.com.group31.input.GameControllerState;
import io.github.com.group31.input.KeyboardController;
import io.github.com.group31.puzzle.ScarecrowPuzzleManager;
import io.github.com.group31.quest.QuestManager;
import io.github.com.group31.save.RespawnState;
import io.github.com.group31.save.SaveData;
import io.github.com.group31.save.SaveService;
import io.github.com.group31.system.AiSystem;
import io.github.com.group31.system.AnimationSystem;
import io.github.com.group31.system.AttackSystem;
import io.github.com.group31.system.BombSystem;
import io.github.com.group31.system.CameraSystem;
import io.github.com.group31.system.ControllerSystem;
import io.github.com.group31.system.DamagedSystem;
import io.github.com.group31.system.DeadSystem;
import io.github.com.group31.system.DoorSystem;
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
import io.github.com.group31.system.RespawnSystem;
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
import java.util.HashMap;
import java.util.function.Consumer;

public class GameScreen extends ScreenAdapter {
    private static final Family PLAYER_FAMILY = Family.all(Player.class).get();
    private static final long CHECKPOINT_COOLDOWN_MS = 5000L;
    private static final float BLOCKED_PORTAL_NOTICE_INTERVAL = 1.5f;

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
    private long lastCheckpointTime = 0L;
    private Rectangle lastCheckpointRect = null;
    private float blockedPortalNoticeCooldown = 0f;
    private MapAsset lastBlockedPortalTarget = null;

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
        // DamagedSystem must run after FsmSystem to correctly detect damaged animation transitions.
        this.engine.addSystem(new MapHazardSystem(this.tiledService, this.audioService));
        this.engine.addSystem(new BombSystem(this.audioService, this.viewModel));
        this.engine.addSystem(new DamagedSystem(viewModel));
        this.engine.addSystem(new TriggerSystem(audioService));
        this.engine.addSystem(new DoorSystem());
        this.engine.addSystem(new ItemSystem(audioService, viewModel));
        this.engine.addSystem(new LifeSystem(this.viewModel));
        this.engine.addSystem(new DeadSystem(this.viewModel, this.tiledAshleyConfigurator));
        this.engine.addSystem(new AnimationSystem(game.getAssetService()));
        this.engine.addSystem(new CameraSystem(game.getCamera()));
        this.engine.addSystem(new SlashFxLifetimeSystem());
        this.engine.addSystem(new SlashFxSystem(this.engine, game.getAssetService()));
        WeaponHandSystem weaponHandSystem = new WeaponHandSystem(game.getBatch(), game.getAssetService());
        this.engine.addSystem(weaponHandSystem);
        this.engine.addSystem(new RenderSystem(game.getBatch(), game.getViewport(), game.getCamera(), weaponHandSystem));
        this.engine.addSystem(new PhysicDebugRenderSystem(this.physicWorld, game.getCamera()));
        this.engine.addSystem(new ProjectileSystem());
        this.engine.addSystem(new RespawnSystem(this.tiledAshleyConfigurator, this.audioService));
        this.engine.addSystem(new ControllerSystem(game, audioService, viewModel,
            physicWorld, game.getAssetService(), tiledAshleyConfigurator, keyboardController));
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
        this.viewModel.clearFloatingText();
    }

    @Override
    public void show() {
        this.active = true;
        final long sessionId = ++this.screenSessionId;
        this.portalTransitionPending = false;
        this.checkpointWritesBlocked = false;
        this.lastCheckpointTime = 0L;
        this.lastCheckpointRect = null;
        this.blockedPortalNoticeCooldown = 0f;
        this.lastBlockedPortalTarget = null;

        ScarecrowPuzzleManager.INSTANCE.detachScene();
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

        TriggerSystem triggerSystem = this.engine.getSystem(TriggerSystem.class);
        triggerSystem.registerTrigger("portal_trigger", this::portalTrigger);
        triggerSystem.registerTrigger("checkpoint_trigger", this::checkpointTrigger);

        boolean forceNewGame = this.game.consumeNewGameRequest();
        MapAsset startMapAsset = MapAsset.VILLAGE;
        SaveData loadedData = null;
        String readFailureWarning = null;

        SaveService saveService = game.getSaveService();
        if (!forceNewGame && saveService != null) {
            SaveService.LoadResult result = saveService.loadResult();
            if (result.isSuccess()) {
                loadedData = result.getData();
                startMapAsset = result.getMapAsset();
            } else if (result.getStatus() == SaveService.LoadStatus.IO_ERROR) {
                this.checkpointWritesBlocked = true;
                readFailureWarning = "[RED]Save read error: checkpoints paused to protect save.json![]";
            } else if (result.getStatus() == SaveService.LoadStatus.MALFORMED) {
                this.checkpointWritesBlocked = true;
                readFailureWarning = "[RED]Save file damaged: checkpoints paused until New Game![]";
            }
        }

        // Restore respawns BEFORE populating the map; clear stale static state on New Game or load failure.
        if (loadedData != null) {
            RespawnState.getInstance().setEntityRespawnTimes(loadedData.respawnTimes);
        } else {
            RespawnState.getInstance().setEntityRespawnTimes(null);
        }

        TiledMap startMap = this.tiledService.loadMap(startMapAsset);
        this.tiledService.setMap(startMap);

        Entity player = findPlayerEntity();
        if (loadedData != null && player != null) {
            restorePlayerState(player, loadedData, startMap, startMapAsset, true);
            checkMapPuzzleSetup(startMapAsset);
            CameraSystem cameraSystem = engine.getSystem(CameraSystem.class);
            if (cameraSystem != null) {
                cameraSystem.setMap(startMap);
            }
        } else {
            ScarecrowPuzzleManager.INSTANCE.reset();
            QuestManager.INSTANCE.setViewModel(viewModel);
            QuestManager.INSTANCE.reset();
            if (player != null) {
                QuestManager.INSTANCE.setPlayer(player);
                QuestManager.INSTANCE.onEnterMap(startMapAsset.name(), player);
                checkMapPuzzleSetup(startMapAsset);
                syncHudFromPlayer(player);
                CameraSystem cameraSystem = engine.getSystem(CameraSystem.class);
                if (cameraSystem != null) {
                    cameraSystem.setMap(startMap);
                }
                Transform transform = Transform.MAPPER.get(player);
                if (transform != null) {
                    if (readFailureWarning != null) {
                        viewModel.showFloatingText(readFailureWarning,
                            transform.getPosition().x, transform.getPosition().y + 1f);
                    } else if (startMapAsset == MapAsset.VILLAGE) {
                        viewModel.showFloatingText("[YELLOW]Speak to the Chief south of the well (press E)![]",
                            transform.getPosition().x, transform.getPosition().y + 1f);
                    }
                }
            } else {
                checkMapPuzzleSetup(startMapAsset);
            }
        }
    }

    private void checkpointTrigger(Trigger trigger, Entity player) {
        if (!this.active || this.portalTransitionPending || this.game.getScreen() != this || !isLivingPlayer(player)) {
            return;
        }
        if (lastCheckpointTime != 0L && TimeUtils.timeSinceMillis(lastCheckpointTime) < CHECKPOINT_COOLDOWN_MS) {
            return;
        }

        Rectangle currentRect = null;
        if (trigger.getMapObject() instanceof RectangleMapObject rectObj) {
            currentRect = rectObj.getRectangle();
        }
        if (lastCheckpointRect != null && currentRect != null && lastCheckpointRect.equals(currentRect)) {
            return;
        }

        if (this.checkpointWritesBlocked) {
            Transform transform = Transform.MAPPER.get(player);
            if (transform != null) {
                viewModel.showFloatingText("[RED]Checkpoint paused: save file protected![]",
                    transform.getPosition().x, transform.getPosition().y + 1f);
            }
            return;
        }

        boolean saved = saveGame(true);
        if (!saved) {
            Transform transform = Transform.MAPPER.get(player);
            if (transform != null) {
                viewModel.showFloatingText("[RED]Checkpoint save failed![]",
                    transform.getPosition().x, transform.getPosition().y + 1f);
            }
            return;
        }

        lastCheckpointRect = currentRect;
        lastCheckpointTime = TimeUtils.millis();

        Transform transform = Transform.MAPPER.get(player);
        if (transform != null) {
            viewModel.showFloatingText("[GREEN]Checkpoint Reached! Game Saved.[]",
                transform.getPosition().x, transform.getPosition().y + 1f);
        }
        audioService.playSound(SoundAsset.PICKUP);
    }

    /**
     * Atomically saves living player state. When {@code restoreHealth} is true, full health
     * is written to the snapshot and applied to the live player only if the save succeeds.
     */
    public boolean saveGame(boolean restoreHealth) {
        if (this.checkpointWritesBlocked) {
            return false;
        }
        SaveService saveService = game.getSaveService();
        Entity player = findPlayerEntity();
        if (saveService == null || !isLivingPlayer(player)) {
            return false;
        }

        SaveData snapshot = capturePlayerSnapshot(player, currentMapAsset());
        if (restoreHealth) {
            snapshot.playerHp = snapshot.playerMaxHp;
        }

        boolean saved = saveService.save(snapshot);
        if (saved && restoreHealth) {
            Life life = Life.MAPPER.get(player);
            if (life != null) {
                life.setLife(life.getMaxLife());
                viewModel.updateLifeInfo(life.getMaxLife(), life.getLife());
            }
        }
        return saved;
    }

    @Override
    public void hide() {
        if (!this.active) {
            return;
        }
        this.active = false;
        this.screenSessionId++;
        this.portalTransitionPending = false;
        this.lastCheckpointRect = null;
        this.blockedPortalNoticeCooldown = 0f;
        this.lastBlockedPortalTarget = null;

        // Only save when the player is alive; never overwrite a valid checkpoint with dead state.
        Entity player = findPlayerEntity();
        if (isLivingPlayer(player)) {
            saveLivingCheckpoint(player, currentMapAsset());
        }

        ScarecrowPuzzleManager.INSTANCE.detachScene();
        ScarecrowPuzzleManager.INSTANCE.setViewModel(null);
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
        if (blockedPortalNoticeCooldown > 0f) {
            blockedPortalNoticeCooldown = Math.max(0f, blockedPortalNoticeCooldown - delta);
        }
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

    /**
     * Checks whether travel from {@code currentMap} to {@code targetMap} is allowed given the
     * player's inventory, quest stage, and stage-6 investigation progress. Enforces first-departure
     * gates from VILLAGE south (Rusty Sword / stage >= 6, completed investigation, and Jungle Pass)
     * and north (Chief report + Magic Shard), while allowing backward travel within regions.
     */
    public static boolean isPortalAllowed(MapAsset currentMap, MapAsset targetMap, Inventory inventory) {
        return isPortalAllowed(currentMap, targetMap, inventory,
            QuestManager.INSTANCE.getStage(),
            QuestManager.INSTANCE.getVillageInvestigationStage());
    }

    public static boolean isPortalAllowed(MapAsset currentMap, MapAsset targetMap, Inventory inventory, int questStage) {
        int legacyInvestigation = questStage >= 6
            ? QuestManager.INVESTIGATION_COMPLETE
            : QuestManager.INVESTIGATION_NOT_STARTED;
        return isPortalAllowed(currentMap, targetMap, inventory, questStage, legacyInvestigation);
    }

    public static boolean isPortalAllowed(MapAsset currentMap, MapAsset targetMap,
                                          Inventory inventory, int questStage,
                                          int villageInvestigationStage) {
        return isPortalAllowed(currentMap, targetMap, inventory, null, questStage, villageInvestigationStage);
    }

    public static boolean isPortalAllowed(MapAsset currentMap, MapAsset targetMap,
                                          Inventory inventory, CombatState combatState,
                                          int questStage, int villageInvestigationStage) {
        if (targetMap == null) {
            return false;
        }
        if (currentMap == MapAsset.VILLAGE && targetMap == MapAsset.JUNGLEMAP1) {
            boolean hasJunglePass = inventory != null && inventory.getItemCount(Item.Type.JUNGLE_MAP_KEY) > 0;
            boolean investigationComplete = questStage > 6
                || (questStage == 6 && villageInvestigationStage >= QuestManager.INVESTIGATION_COMPLETE);
            return hasJunglePass && investigationComplete;
        }
        if (currentMap == MapAsset.VILLAGE && targetMap == MapAsset.ICEMAP1) {
            return questStage >= 12 && inventory != null && inventory.getItemCount(Item.Type.MAGIC_SHARD) > 0;
        }
        if (currentMap == MapAsset.ICEMAP3 && targetMap == MapAsset.DUNGEONMAP2) {
            boolean hasGoldKey = inventory != null && inventory.getItemCount(Item.Type.GOLD_KEY) > 0;
            boolean forged = questStage >= 20;
            boolean hasSword = combatState != null && combatState.getUnlockedWeapons().contains(Weapon.SWORD);
            return hasGoldKey && forged && hasSword;
        }
        return true;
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

        MapAsset currentMap = currentMapAsset();
        Inventory inventory = Inventory.MAPPER.get(player);
        CombatState combatState = CombatState.MAPPER.get(player);
        int questStage = QuestManager.INSTANCE.getStage();
        int investigationStage = QuestManager.INSTANCE.getVillageInvestigationStage();
        boolean missingTreasure = currentMap == MapAsset.DUNGEONMAP3 && targetMapAsset == MapAsset.ICEMAP3
            && questStage == 20 && !QuestManager.INSTANCE.canLeaveSanctum();
        if (missingTreasure || !isPortalAllowed(currentMap, targetMapAsset, inventory, combatState, questStage, investigationStage)) {
            if (this.blockedPortalNoticeCooldown <= 0f || targetMapAsset != this.lastBlockedPortalTarget) {
                String gateMessage = QuestManager.INSTANCE.checkPortalGate(currentMap, targetMapAsset, player);
                Transform transform = Transform.MAPPER.get(player);
                if (transform != null && gateMessage != null) {
                    viewModel.showFloatingText(gateMessage,
                        transform.getPosition().x, transform.getPosition().y + 1f);
                }
                this.blockedPortalNoticeCooldown = BLOCKED_PORTAL_NOTICE_INTERVAL;
                this.lastBlockedPortalTarget = targetMapAsset;
            }
            return;
        }

        Float targetX = trigger.getMapObject().getProperties().get("targetX", Float.class);
        Float targetY = trigger.getMapObject().getProperties().get("targetY", Float.class);

        this.portalTransitionPending = true;
        this.blockedPortalNoticeCooldown = 0f;
        this.lastBlockedPortalTarget = null;
        final long sessionId = this.screenSessionId;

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

                // 2. Reset input/modal/NPC/dash/checkpoint state, detach puzzle scene refs, and clear current map entities
                this.lastCheckpointRect = null;
                ScarecrowPuzzleManager.INSTANCE.detachScene();
                resetInputAndModalState(true);
                engine.removeAllEntities();

                // 3. Load and activate destination map
                TiledMap newMap = tiledService.loadMap(targetMapAsset);
                tiledService.setMap(newMap);

                // 4. Place destination player, restore state, run quest/puzzle checks after inventory, then save checkpoint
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
                    checkMapPuzzleSetup(targetMapAsset);
                    saveLivingCheckpoint(newPlayer, targetMapAsset);
                } else {
                    checkMapPuzzleSetup(targetMapAsset);
                }
            } finally {
                if (sessionId == this.screenSessionId) {
                    this.portalTransitionPending = false;
                }
            }
        });
    }

    private void checkMapPuzzleSetup(MapAsset mapAsset) {
        if (mapAsset == MapAsset.JUNGLEMAP2) {
            ScarecrowPuzzleManager.INSTANCE.detachScene();
            ScarecrowPuzzleManager.INSTANCE.setViewModel(viewModel);

            ImmutableArray<Entity> tiledEntities = engine.getEntitiesFor(Family.all(Tiled.class).get());
            Entity silverCupEntity = null;
            for (Entity e : tiledEntities) {
                Tiled tiled = Tiled.MAPPER.get(e);
                if (tiled != null && (tiled.getTileId() == 29
                    || (tiled.getMapObjectRef() != null && "silvercup".equalsIgnoreCase(tiled.getMapObjectRef().getName())))) {
                    silverCupEntity = e;
                    break;
                }
            }
            ScarecrowPuzzleManager.INSTANCE.registerSilverCup(silverCupEntity, engine);

            if (gameView != null) {
                gameView.setupScarecrowLabels(engine);
            }
        } else {
            ScarecrowPuzzleManager.INSTANCE.detachScene();
            if (gameView != null) {
                gameView.clearScarecrowLabels();
            }
        }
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
        return MapAsset.VILLAGE;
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

        MapAsset resolvedMap = mapAsset != null ? mapAsset : MapAsset.VILLAGE;
        data.mapName = resolvedMap.name();
        data.hasValidMap = true;

        Inventory inventory = Inventory.MAPPER.get(player);
        if (inventory != null) {
            data.playerPotions = inventory.getItemCount(Item.Type.POTION_HEALTH);
            data.playerCoins = inventory.getItemCount(Item.Type.COIN);
            data.playerSilverCoins = inventory.getItemCount(Item.Type.SILVER_COIN);
            data.playerKeys = inventory.getItemCount(Item.Type.KEY);
            data.playerGoldKeys = inventory.getItemCount(Item.Type.GOLD_KEY);
            data.playerSilverKeys = inventory.getItemCount(Item.Type.SILVER_KEY);
            data.playerSoothingHerbs = inventory.getItemCount(Item.Type.SOOTHING_HERB);
            data.playerJungleMapKeys = inventory.getItemCount(Item.Type.JUNGLE_MAP_KEY);
            data.playerSilverCups = inventory.getItemCount(Item.Type.SILVER_CUP);
            data.playerHeartContainers = inventory.getItemCount(Item.Type.HEART_CONTAINER);
            data.playerLaurelLeaves = inventory.getItemCount(Item.Type.LAUREL_LEAF);
            data.playerMagicShards = inventory.getItemCount(Item.Type.MAGIC_SHARD);
            data.playerFrostOres = inventory.getItemCount(Item.Type.FROST_IRON_ORE);
            data.playerFishingRods = inventory.getItemCount(Item.Type.HEIRLOOM_FISHING_ROD);
            data.playerSacredWaters = inventory.getItemCount(Item.Type.SACRED_SPRING_WATER);
            data.playerFrozenHearts = inventory.getItemCount(Item.Type.FROZEN_HEART);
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
        data.dungeonProgress = QuestManager.INSTANCE.getDungeonProgress();
        data.slimesDefeated = QuestManager.INSTANCE.getSlimesDefeated();
        data.villageInvestigationStage = QuestManager.INSTANCE.getVillageInvestigationStage();
        data.hasVillageInvestigationStage = true;
        data.frostOreCount = QuestManager.INSTANCE.getFrostOreCount();
        data.hasSacredSpringWater = QuestManager.INSTANCE.isHasSacredSpringWater();
        data.hasFrozenHeart = QuestManager.INSTANCE.isHasFrozenHeart();
        data.fishingRodSpawned = QuestManager.INSTANCE.isFishingRodSpawned();
        data.snowSpriteDefeated = QuestManager.INSTANCE.isSnowSpriteDefeated();
        data.bowTrainingOffered = QuestManager.INSTANCE.isBowTrainingOffered();
        data.wandRewardOffered = QuestManager.INSTANCE.isWandRewardOffered();
        data.scarecrowHits1 = ScarecrowPuzzleManager.INSTANCE.getHits(1);
        data.scarecrowHits2 = ScarecrowPuzzleManager.INSTANCE.getHits(2);
        data.scarecrowHits3 = ScarecrowPuzzleManager.INSTANCE.getHits(3);
        data.scarecrowSolved = ScarecrowPuzzleManager.INSTANCE.isSolved();
        data.forestCoinCollected = QuestManager.INSTANCE.isForestCoinCollected();
        data.forestCupCollected = QuestManager.INSTANCE.isForestCupCollected()
            || ScarecrowPuzzleManager.INSTANCE.isSilverCupCollected();
        data.forestKeyCollected = QuestManager.INSTANCE.isForestKeyCollected();
        data.legacyCoinRelicEligible = QuestManager.INSTANCE.isLegacyCoinRelicEligible();
        data.hasForestTrialState = true;
        data.respawnTimes = new HashMap<>(RespawnState.getInstance().getEntityRespawnTimes());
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
            inventory.setItemCount(Item.Type.SILVER_COIN, data.playerSilverCoins);
            inventory.setItemCount(Item.Type.KEY, data.playerKeys);
            inventory.setItemCount(Item.Type.GOLD_KEY, data.playerGoldKeys);
            inventory.setItemCount(Item.Type.SILVER_KEY, data.playerSilverKeys);
            inventory.setItemCount(Item.Type.SOOTHING_HERB, data.playerSoothingHerbs);
            inventory.setItemCount(Item.Type.JUNGLE_MAP_KEY, data.playerJungleMapKeys);
            inventory.setItemCount(Item.Type.SILVER_CUP, data.playerSilverCups);
            inventory.setItemCount(Item.Type.HEART_CONTAINER, data.playerHeartContainers);
            inventory.setItemCount(Item.Type.LAUREL_LEAF, data.playerLaurelLeaves);
            inventory.setItemCount(Item.Type.MAGIC_SHARD, data.playerMagicShards);
            inventory.setItemCount(Item.Type.FROST_IRON_ORE, data.playerFrostOres);
            inventory.setItemCount(Item.Type.HEIRLOOM_FISHING_ROD, data.playerFishingRods);
            inventory.setItemCount(Item.Type.SACRED_SPRING_WATER, data.playerSacredWaters);
            inventory.setItemCount(Item.Type.FROZEN_HEART, data.playerFrozenHearts);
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

        // Apply quest & forest trial state AFTER restoring inventory and weapons.
        ScarecrowPuzzleManager.INSTANCE.restoreState(
            data.scarecrowHits1,
            data.scarecrowHits2,
            data.scarecrowHits3,
            data.scarecrowSolved,
            data.forestCupCollected || data.playerSilverCups > 0 || data.questStage >= 9
        );
        QuestManager.INSTANCE.setViewModel(viewModel);
        QuestManager.INSTANCE.setPlayer(player);
        QuestManager.INSTANCE.restoreState(
            data.questStage,
            data.slimesDefeated,
            data.frostOreCount,
            data.hasSacredSpringWater,
            data.hasFrozenHeart,
            data.fishingRodSpawned,
            data.villageInvestigationStage
        );
        QuestManager.INSTANCE.restoreDungeonProgress(data.dungeonProgress);
        QuestManager.INSTANCE.restoreIceWorldExtras(
            data.snowSpriteDefeated,
            data.bowTrainingOffered,
            data.wandRewardOffered
        );
        QuestManager.INSTANCE.restoreForestTrialState(
            data.forestCoinCollected || data.playerSilverCoins > 0,
            data.forestCupCollected || data.playerSilverCups > 0,
            data.forestKeyCollected || data.playerSilverKeys > 0,
            data.legacyCoinRelicEligible
        );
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

    private boolean saveLivingCheckpoint(Entity player, MapAsset mapAsset) {
        if (this.checkpointWritesBlocked) {
            return false;
        }
        SaveService saveService = game.getSaveService();
        if (saveService == null || !isLivingPlayer(player)) {
            return false;
        }
        SaveData snapshot = capturePlayerSnapshot(player, mapAsset);
        return saveService.save(snapshot);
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
