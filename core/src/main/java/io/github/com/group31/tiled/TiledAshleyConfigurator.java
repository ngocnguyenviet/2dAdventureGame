package io.github.com.group31.tiled;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.FileTextureData;
import com.badlogic.gdx.maps.MapObject;
import com.badlogic.gdx.maps.MapObjects;
import com.badlogic.gdx.maps.objects.RectangleMapObject;
import com.badlogic.gdx.maps.tiled.TiledMap;
import com.badlogic.gdx.maps.tiled.TiledMapTile;
import com.badlogic.gdx.maps.tiled.TiledMapTileSet;
import com.badlogic.gdx.maps.tiled.TiledMapTileSets;
import com.badlogic.gdx.maps.tiled.objects.TiledMapTileMapObject;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.Body;
import com.badlogic.gdx.physics.box2d.BodyDef;
import com.badlogic.gdx.physics.box2d.BodyDef.BodyType;
import com.badlogic.gdx.physics.box2d.Fixture;
import com.badlogic.gdx.physics.box2d.FixtureDef;
import com.badlogic.gdx.physics.box2d.PolygonShape;
import com.badlogic.gdx.physics.box2d.World;
import com.badlogic.gdx.utils.GdxRuntimeException;
import io.github.com.group31.GdxGame;
import io.github.com.group31.asset.AssetService;
import io.github.com.group31.asset.AtlasAsset;
import io.github.com.group31.asset.MapAsset;
import io.github.com.group31.asset.SoundAsset;
import io.github.com.group31.asset.TextureAsset;
import io.github.com.group31.component.Ai;
import io.github.com.group31.component.Animation2D;
import io.github.com.group31.component.Animation2D.AnimationType;
import io.github.com.group31.component.Attack;
import io.github.com.group31.component.BombComponent;
import io.github.com.group31.component.CameraFollow;
import io.github.com.group31.component.Chest;
import io.github.com.group31.component.CombatState;
import io.github.com.group31.component.Controller;
import io.github.com.group31.component.Door;
import io.github.com.group31.component.Experience;
import io.github.com.group31.component.Facing;
import io.github.com.group31.component.Facing.FacingDirection;
import io.github.com.group31.component.Fsm;
import io.github.com.group31.component.Graphic;
import io.github.com.group31.component.Inventory;
import io.github.com.group31.component.Item;
import io.github.com.group31.component.Life;
import io.github.com.group31.component.Move;
import io.github.com.group31.component.Npc;
import io.github.com.group31.component.Physic;
import io.github.com.group31.component.Player;
import io.github.com.group31.component.Respawnable;
import io.github.com.group31.component.ScarecrowComponent;
import io.github.com.group31.component.Tiled;
import io.github.com.group31.component.Transform;
import io.github.com.group31.component.Trigger;
import io.github.com.group31.save.RespawnState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TiledAshleyConfigurator {
    private static final Vector2 DEFAULT_PHYSIC_SCALING = new Vector2(1f, 1f);

    private final Engine engine;
    private final World physicWorld;
    private final MapObjects tmpMapObjects;
    private final Vector2 tmpVec2;
    private final AssetService assetService;
    private TiledMap currentMap;
    private final Map<String, TiledMapTileMapObject> currentMapObjects = new HashMap<>();
    private final List<Vector2> coin2SlimePositions = new ArrayList<>();
    private final List<Vector2> chest2SkullPositions = new ArrayList<>();

    public TiledAshleyConfigurator(Engine engine, World physicWorld, AssetService assetService) {
        this.engine = engine;
        this.physicWorld = physicWorld;
        this.tmpMapObjects = new MapObjects();
        this.tmpVec2 = new Vector2();
        this.assetService = assetService;
    }

    public Map<String, TiledMapTileMapObject> getCurrentMapObjects() {
        return currentMapObjects;
    }

    private int getGlobalGidForObjectsTile(int localTileId) {
        if (currentMap == null) return localTileId;
        for (TiledMapTileSet ts : currentMap.getTileSets()) {
            if ("objects".equals(ts.getName())) {
                int firstgid = ts.getProperties().get("firstgid", 1, Integer.class);
                return firstgid + localTileId;
            }
        }
        return localTileId;
    }

    public void spawnCoin2Slimes() {
        int slimeGid = getGlobalGidForObjectsTile(9);
        for (Vector2 pos : coin2SlimePositions) {
            spawnMob(slimeGid, pos.x, pos.y);
        }
        this.coin2SlimePositions.clear();
    }

    public void spawnChest2Skulls() {
        int skullGid = getGlobalGidForObjectsTile(20);
        for (Vector2 pos : chest2SkullPositions) {
            spawnMob(skullGid, pos.x, pos.y);
        }
        this.chest2SkullPositions.clear();
    }

    public void setCurrentMap(TiledMap map) {
        this.currentMap = map;
        this.coin2SlimePositions.clear();
        this.chest2SkullPositions.clear();
        this.currentMapObjects.clear();
    }

    public void onLoadTile(TiledMapTile tile, float x, float y) {
        createBody(tile.getObjects(),
            new Vector2(x, y),
            DEFAULT_PHYSIC_SCALING,
            BodyType.StaticBody,
            Vector2.Zero,
            "environment");
    }

    public void onLoadTrigger(String triggerName, MapObject mapObject) {
        if (mapObject instanceof RectangleMapObject rectMapObj) {
            if (triggerName.startsWith("spawn_")) {
                Entity entity = this.engine.createEntity();
                entity.add(new Trigger(triggerName, 0, rectMapObj));
                entity.add(new Tiled(rectMapObj));
                this.engine.addEntity(entity);
                return;
            }

            Entity entity = this.engine.createEntity();
            Rectangle rect = rectMapObj.getRectangle();
            rectMapObj.getProperties().put("sensor", true);
            addEntityTransform(
                rect.getX(), rect.getY(), 0,
                rect.getWidth(), rect.getHeight(),
                1f, 1f,
                0f,
                0,
                entity);
            addEntityPhysic(
                rectMapObj,
                BodyType.StaticBody,
                tmpVec2.set(rect.getX(), rect.getY()).scl(GdxGame.UNIT_SCALE),
                entity);
            int targetId = rectMapObj.getProperties().get("targetId", 0, Integer.class);
            entity.add(new Trigger(triggerName, targetId, rectMapObj));
            entity.add(new Tiled(rectMapObj));
            this.engine.addEntity(entity);
        } else {
            throw new GdxRuntimeException("Unsupported map object type for trigger: " + mapObject.getClass().getSimpleName());
        }
    }

    /**
     * Creates and configures an entity from a Tiled map object with all necessary components.
     */
    public void onLoadObject(TiledMapTileMapObject tileMapObject) {
        TiledMapTile tile = tileMapObject.getTile();
        TextureRegion textureRegion = getTextureRegion(tile);

        int objTileId = getLocalTileId(tile);
        MapAsset mapAsset = currentMap != null ? currentMap.getProperties().get("mapAsset", MapAsset.class) : null;
        float mapHeightPx = currentMap != null
            ? currentMap.getProperties().get("height", 0, Integer.class)
                * currentMap.getProperties().get("tileheight", 16, Integer.class)
            : 0f;
        float mapWidthPx = currentMap != null
            ? currentMap.getProperties().get("width", 0, Integer.class)
                * currentMap.getProperties().get("tilewidth", 16, Integer.class)
            : 0f;
        boolean isJungleMap = mapAsset == MapAsset.JUNGLEMAP1;
        boolean isCoin2Slime = false;
        if (isJungleMap && objTileId == 9) {
            float coin2Y = mapHeightPx > 0f ? (mapHeightPx - 90.6667f) : 90.6667f;
            float dx = tileMapObject.getX() - 253.333f;
            float dy = tileMapObject.getY() - coin2Y;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            if (dist < 100f || "coin2_slime".equalsIgnoreCase(tileMapObject.getName())) {
                isCoin2Slime = true;
            }
        }

        boolean isJungleMap3 = mapAsset == MapAsset.JUNGLEMAP3;
        boolean isChest2Skull = false;
        if (isJungleMap3 && objTileId == 20) {
            float chest2Y = mapHeightPx > 0f ? (mapHeightPx - 97.0f) : 97.0f;
            float dx = tileMapObject.getX() - 368.333f;
            float dy = tileMapObject.getY() - chest2Y;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            if (dist < 150f || "chest2_skull".equalsIgnoreCase(tileMapObject.getName())) {
                isChest2Skull = true;
            }
        }

        if (isCoin2Slime) {
            float worldCenterX = (tileMapObject.getX() + textureRegion.getRegionWidth() * 0.5f) * GdxGame.UNIT_SCALE;
            float worldCenterY = (tileMapObject.getY() + textureRegion.getRegionHeight() * 0.5f) * GdxGame.UNIT_SCALE;
            if (mapWidthPx <= 0f || (worldCenterX > 0.5f && worldCenterX < mapWidthPx * GdxGame.UNIT_SCALE - 0.5f
                && worldCenterY > 0.5f && worldCenterY < mapHeightPx * GdxGame.UNIT_SCALE - 0.5f)) {
                coin2SlimePositions.add(new Vector2(worldCenterX, worldCenterY));
            }
            return;
        }

        if (isChest2Skull) {
            float worldCenterX = (tileMapObject.getX() + textureRegion.getRegionWidth() * 0.5f) * GdxGame.UNIT_SCALE;
            float worldCenterY = (tileMapObject.getY() + textureRegion.getRegionHeight() * 0.5f) * GdxGame.UNIT_SCALE;
            if (mapWidthPx <= 0f || (worldCenterX > 0.5f && worldCenterX < mapWidthPx * GdxGame.UNIT_SCALE - 0.5f
                && worldCenterY > 0.5f && worldCenterY < mapHeightPx * GdxGame.UNIT_SCALE - 0.5f)) {
                chest2SkullPositions.add(new Vector2(worldCenterX, worldCenterY));
            }
            return;
        }

        Entity entity = this.engine.createEntity();
        float sortOffsetY = tile.getProperties().get("sortOffsetY", 0, Integer.class);
        sortOffsetY *= GdxGame.UNIT_SCALE;
        int z = tile.getProperties().get("z", 1, Integer.class);
        boolean hiddenBarrier = tile.getProperties().get("hiddenBarrier", false, Boolean.class);

        addEntityTransform(
            tileMapObject.getX(), tileMapObject.getY(), z,
            textureRegion.getRegionWidth(), textureRegion.getRegionHeight(),
            tileMapObject.getScaleX(), tileMapObject.getScaleY(),
            -tileMapObject.getRotation(), // LibGDX RenderSystem rotation is CCW, Tiled is CW
            sortOffsetY,
            entity);

        String objName = tileMapObject.getName();
        if (objName != null) {
            if (objName.equalsIgnoreCase("scarecrow_1")) {
                entity.add(new ScarecrowComponent(1));
            } else if (objName.equalsIgnoreCase("scarecrow_2")) {
                entity.add(new ScarecrowComponent(2));
            } else if (objName.equalsIgnoreCase("scarecrow_3")) {
                entity.add(new ScarecrowComponent(3));
            }
        }

        boolean isCoin1 = objName != null && objName.equalsIgnoreCase("coin1");
        boolean isCoin2 = objName != null && objName.equalsIgnoreCase("coin2");
        boolean isCoin3 = objName != null && objName.equalsIgnoreCase("coin3");
        boolean isSilverCup = (objName != null && objName.equalsIgnoreCase("silvercup")) || objTileId == 29;
        boolean isInteractableCoin = isCoin1 || isCoin2 || isCoin3 || isSilverCup;

        Float respawnTimeObj = tileMapObject.getProperties().get("respawnTime", Float.class);
        if (respawnTimeObj == null) {
            Object prop = tile.getProperties().get("respawnTime");
            if (prop != null) {
                try {
                    respawnTimeObj = Float.parseFloat(prop.toString());
                } catch (Exception ignored) {
                }
            }
        }

        String mapName = mapAsset != null ? mapAsset.name() : "UNKNOWN";
        Integer objId = tileMapObject.getProperties().get("id", Integer.class);
        String uniqueId = mapName + "_" + (objId != null ? objId : tileMapObject.hashCode());

        currentMapObjects.put(uniqueId, tileMapObject);

        float respawnTime = respawnTimeObj != null ? respawnTimeObj : 0f;
        entity.add(new Respawnable(uniqueId, respawnTime));

        boolean isRespawning = RespawnState.getInstance().isRespawning(uniqueId);

        String classType = tileMapObject.getProperties().get("type", "", String.class);
        if (classType.isBlank()) classType = tile.getProperties().get("type", "", String.class);

        if (isRespawning && !"chest".equals(classType)) {
            return; // Entity is still dead/looted, do not spawn
        }

        // ── Item tile branch ──
        String itemTypeStr = tile.getProperties().get("itemType", null, String.class);
        if (!isInteractableCoin && itemTypeStr != null && !itemTypeStr.isBlank()) {
            BodyType bodyType = BodyType.StaticBody;
            addEntityPhysic(tile.getObjects(), bodyType, Vector2.Zero, entity);

            if (!Physic.MAPPER.has(entity)) {
                addDefaultSensorBox(entity);
            }

            if (itemTypeStr.startsWith("WEAPON_")) {
                entity.add(new Npc(itemTypeStr, new String[0]));
            } else {
                addEntityItem(tile, entity, itemTypeStr);
            }
            entity.add(new Graphic(textureRegion, Color.WHITE.cpy()));
            entity.add(new Tiled(tileMapObject, getLocalTileId(tileMapObject.getTile())));
            this.engine.addEntity(entity);
            return;
        }

        // ── NPC tile branch ──
        String npcName = tileMapObject.getProperties().get("npcName", null, String.class);
        if (npcName == null) {
            npcName = tile.getProperties().get("npcName", null, String.class);
        }
        if (isCoin1) {
            npcName = "coin1";
        } else if (isCoin2) {
            npcName = "coin2";
        } else if (isCoin3) {
            npcName = "coin3";
        } else if (isSilverCup) {
            npcName = "silvercup";
        }
        if (npcName != null && !npcName.isBlank()) {
            String dialogueStr = tileMapObject.getProperties().get("dialogue", "", String.class);
            if (dialogueStr.isBlank()) {
                dialogueStr = tile.getProperties().get("dialogue", "...", String.class);
            }
            if (isInteractableCoin) {
                dialogueStr = "";
            }
            String[] dialogue = dialogueStr.split("\\|");

            String facesetPath = tileMapObject.getProperties().get("faceset", null, String.class);
            if (facesetPath == null || facesetPath.isBlank()) {
                facesetPath = tile.getProperties().get("faceset", null, String.class);
            }
            if ((facesetPath == null || facesetPath.isBlank()) && Gdx.files != null) {
                String normalized = npcName.toLowerCase().replace(' ', '_');
                String candidatePath1 = "ui/npc_faceset/" + npcName.toLowerCase() + ".png";
                String candidatePath2 = "ui/npc_faceset/" + normalized + ".png";
                String candidatePath3 = "ui/npc_faceset/" + npcName + ".png";
                String candidatePath4 = "ui/npc_faceset/" + npcName + "_faceset.png";
                if (Gdx.files.internal(candidatePath1).exists()) {
                    facesetPath = candidatePath1;
                } else if (Gdx.files.internal(candidatePath2).exists()) {
                    facesetPath = candidatePath2;
                } else if (Gdx.files.internal(candidatePath3).exists()) {
                    facesetPath = candidatePath3;
                } else if (Gdx.files.internal(candidatePath4).exists()) {
                    facesetPath = candidatePath4;
                } else if ("forest_spirit".equalsIgnoreCase(npcName)
                    && Gdx.files.internal("maps/objects/forest_spirit.png").exists()) {
                    facesetPath = "maps/objects/forest_spirit.png";
                } else if ("stone table".equalsIgnoreCase(npcName)
                    && Gdx.files.internal("maps/objects/stonetable.png").exists()) {
                    facesetPath = "maps/objects/stonetable.png";
                }
            }
            if (facesetPath != null && facesetPath.isBlank()) {
                facesetPath = null;
            }
            if (isInteractableCoin) {
                facesetPath = null;
            }

            entity.add(new Npc(npcName, dialogue, facesetPath));
            entity.add(new Facing(FacingDirection.DOWN));
            entity.add(new Graphic(textureRegion, Color.WHITE.cpy()));
            entity.add(new Tiled(tileMapObject, getLocalTileId(tileMapObject.getTile())));
            if (isInteractableCoin) {
                addEntityPhysic(tile.getObjects(), BodyType.StaticBody, Vector2.Zero, entity, true);
                if (!Physic.MAPPER.has(entity)) {
                    addDefaultSensorBox(entity);
                }
            } else {
                addEntityPhysic(tile.getObjects(), BodyType.StaticBody, Vector2.Zero, entity);
            }

            addEntityAnimation(tile, entity);
            this.engine.addEntity(entity);
            return;
        }

        BodyType bodyType = getObjectBodyType(tile);
        addEntityPhysic(
            tile.getObjects(),
            bodyType,
            Vector2.Zero,
            entity,
            hiddenBarrier);
        addEntityAnimation(tile, entity);
        addEntityMove(tile, entity);
        addEntityController(tileMapObject, entity);
        addEntityCameraFollow(tileMapObject, entity);
        addEntityLife(tile, entity);
        addEntityPlayer(tileMapObject, entity);
        addEntityAttack(tile, entity);
        addEntityAi(tile, entity);
        addEntityExperience(tile, entity);
        addEntityDoor(tile, tileMapObject, entity);
        addEntityChest(tile, tileMapObject, entity);
        entity.add(new Facing(FacingDirection.DOWN));
        entity.add(new Fsm(entity));
        Color graphicColor = Color.WHITE.cpy();
        if (hiddenBarrier) {
            graphicColor.a = 0f;
        }
        entity.add(new Graphic(textureRegion, graphicColor));
        int localTileId = getLocalTileId(tileMapObject.getTile());
        if ((localTileId == 15 || localTileId == 16) && Gdx.app != null) {
            Gdx.app.log("TiledAshleyConfigurator", "onLoadObject: loaded tile " + localTileId + " (GID=" + tileMapObject.getTile().getId() + ")");
        }
        entity.add(new Tiled(tileMapObject, localTileId));

        Chest chest = entity.getComponent(Chest.class);
        if (chest != null && chest.isOpen()) {
            Graphic graphic = entity.getComponent(Graphic.class);
            if (graphic != null && chest.getOpenRegion() != null) {
                graphic.setRegion(chest.getOpenRegion());
            }
        }

        this.engine.addEntity(entity);
    }

    private void addDefaultSensorBox(Entity entity) {
        Transform transform = Transform.MAPPER.get(entity);
        if (transform == null) return;

        BodyDef bodyDef = new BodyDef();
        bodyDef.type = BodyType.StaticBody;
        bodyDef.position.set(
            transform.getPosition().x + transform.getSize().x * 0.5f,
            transform.getPosition().y + transform.getSize().y * 0.5f
        );
        Body body = this.physicWorld.createBody(bodyDef);
        body.setUserData(entity);

        PolygonShape shape = new PolygonShape();
        shape.setAsBox(transform.getSize().x * 0.5f, transform.getSize().y * 0.5f);

        FixtureDef fixtureDef = new FixtureDef();
        fixtureDef.shape = shape;
        fixtureDef.isSensor = true;
        body.createFixture(fixtureDef);
        shape.dispose();

        entity.add(new Physic(body, new Vector2(body.getPosition())));
    }

    private void addEntityDoor(TiledMapTile tile, TiledMapTileMapObject tileMapObject, Entity entity) {
        String classType = tileMapObject.getProperties().get("type", "", String.class);
        if (classType.isBlank()) {
            classType = tile.getProperties().get("type", "", String.class);
        }
        if (!"door".equals(classType)) return;

        int openTileLocalId = tileMapObject.getProperties().get("openTileId", -1, Integer.class);
        if (openTileLocalId == -1) {
            openTileLocalId = tile.getProperties().get("openTileId", -1, Integer.class);
        }

        float openRotation = tileMapObject.getProperties().get("openRotation", 0f, Float.class);
        if (openRotation == 0f) {
            openRotation = tile.getProperties().get("openRotation", 0f, Float.class);
        }

        if (openTileLocalId != -1) {
            TiledMapTileSet tileset = null;
            int firstGid = -1;
            for (TiledMapTileSet ts : currentMap.getTileSets()) {
                if (ts.getTile(tile.getId()) != null) {
                    tileset = ts;
                    firstGid = ts.getProperties().get("firstgid", 1, Integer.class);
                    break;
                }
            }

            if (tileset != null) {
                TiledMapTile openTile = tileset.getTile(firstGid + openTileLocalId);
                if (openTile != null) {
                    entity.add(new Door(getTextureRegion(tile), getTextureRegion(openTile), openRotation));
                } else if (Gdx.app != null) {
                    Gdx.app.error("TiledAshleyConfigurator", "Door openTileId " + openTileLocalId + " not found in tileset!");
                }
            }
        } else if (Gdx.app != null) {
            Gdx.app.error("TiledAshleyConfigurator", "Door tile missing openTileId property!");
        }
    }

    private void addEntityChest(TiledMapTile tile, TiledMapTileMapObject tileMapObject, Entity entity) {
        String classType = tileMapObject.getProperties().get("type", "", String.class);
        if (classType.isBlank()) {
            classType = tile.getProperties().get("type", "", String.class);
        }
        if (!"chest".equals(classType)) return;

        int openTileLocalId = tileMapObject.getProperties().get("openTileId", -1, Integer.class);
        if (openTileLocalId == -1) {
            openTileLocalId = tile.getProperties().get("openTileId", -1, Integer.class);
        }

        String lootType = tileMapObject.getProperties().get("lootType", "COIN", String.class);
        if (lootType.equals("COIN")) {
            lootType = tile.getProperties().get("lootType", "COIN", String.class);
        }

        float trapDamage = 2f;
        Object trapDmgObj = tileMapObject.getProperties().get("trapDamage");
        if (trapDmgObj == null) trapDmgObj = tile.getProperties().get("trapDamage");
        if (trapDmgObj != null) {
            try {
                trapDamage = Float.parseFloat(trapDmgObj.toString());
            } catch (Exception ignored) {
            }
        }

        if (openTileLocalId != -1) {
            TiledMapTileSet tileset = null;
            int firstGid = -1;
            for (TiledMapTileSet ts : currentMap.getTileSets()) {
                if (ts.getTile(tile.getId()) != null) {
                    tileset = ts;
                    firstGid = ts.getProperties().get("firstgid", 1, Integer.class);
                    break;
                }
            }

            if (tileset != null) {
                TiledMapTile openTile = tileset.getTile(firstGid + openTileLocalId);
                if (openTile != null) {
                    Chest chest = new Chest(getTextureRegion(tile), getTextureRegion(openTile), lootType, trapDamage);
                    Respawnable respawnable = entity.getComponent(Respawnable.class);
                    if (respawnable != null && RespawnState.getInstance().isRespawning(respawnable.getEntityId())) {
                        chest.setOpen(true);
                    }
                    entity.add(chest);
                } else if (Gdx.app != null) {
                    Gdx.app.error("TiledAshleyConfigurator", "Chest openTileId " + openTileLocalId + " not found in tileset!");
                }
            }
        } else if (Gdx.app != null) {
            Gdx.app.error("TiledAshleyConfigurator", "Chest tile missing openTileId property!");
        }
    }

    private BodyType getObjectBodyType(TiledMapTile tile) {
        String classType = tile.getProperties().get("type", "", String.class);
        if ("Prop".equals(classType)) {
            return BodyType.StaticBody;
        }

        String bodyTypeStr = tile.getProperties().get("bodyType", "DynamicBody", String.class);
        return BodyType.valueOf(bodyTypeStr);
    }

    private void addEntityAttack(TiledMapTile tile, Entity entity) {
        float damage = tile.getProperties().get("damage", 0f, Float.class);
        if (damage == 0f) return;

        float damageDelay = tile.getProperties().get("damageDelay", 0f, Float.class);
        String soundAssetStr = tile.getProperties().get("attackSound", String.class);
        SoundAsset soundAsset = null;
        if (soundAssetStr != null) {
            soundAsset = SoundAsset.valueOf(soundAssetStr);
        }
        entity.add(new Attack(damage, damageDelay, soundAsset));
    }

    private void addEntityAi(TiledMapTile tile, Entity entity) {
        if (Player.MAPPER.has(entity)) return;
        if (Move.MAPPER.get(entity) == null) return;
        if (Life.MAPPER.get(entity) == null) return;

        String classType = tile.getProperties().get("type", "", String.class);
        if (!"mob".equalsIgnoreCase(classType)) return;

        float sightRange = tile.getProperties().get("sightRange", 3f, Float.class);
        float attackRange = tile.getProperties().get("attackRange", 0.8f, Float.class);
        entity.add(new Ai(sightRange, attackRange));
    }

    private void addEntityExperience(TiledMapTile tile, Entity entity) {
        float xpReward = tile.getProperties().get("xpReward", 0f, Float.class);
        if (xpReward <= 0f) return;
        entity.add(new Experience(xpReward));
    }

    private void addEntityPlayer(TiledMapTileMapObject tileMapObject, Entity entity) {
        if ("Player".equals(tileMapObject.getName())) {
            entity.add(new Player());
            entity.add(new Experience(0f, 1, 100f));
            entity.add(new Inventory());
            entity.add(new CombatState());
        }
    }

    /**
     * Returns unique IDs of village slimes (objects.tsx local tile 9) currently suppressed
     * on active respawn timers so early village kills stay accurate across reloads.
     */
    public List<String> getRespawningVillageSlimeIds() {
        List<String> result = new ArrayList<>();
        MapAsset mapAsset = currentMap != null ? currentMap.getProperties().get("mapAsset", MapAsset.class) : null;
        if (mapAsset != MapAsset.VILLAGE) {
            return result;
        }
        for (Map.Entry<String, TiledMapTileMapObject> entry : currentMapObjects.entrySet()) {
            TiledMapTileMapObject obj = entry.getValue();
            if (obj != null && obj.getTile() != null && getLocalTileId(obj.getTile()) == 9
                && RespawnState.getInstance().isRespawning(entry.getKey())) {
                result.add(entry.getKey());
            }
        }
        return result;
    }

    public void spawnElderSample(float x, float y) {
        Entity itemEntity = this.engine.createEntity();

        float size = 0.5f;
        Transform transform = new Transform(
            new Vector2(x, y),
            1,
            new Vector2(size, size),
            new Vector2(1f, 1f),
            0f,
            0f
        );
        itemEntity.add(transform);

        TextureAtlas atlas = assetService != null ? assetService.get(AtlasAsset.OBJECTS) : null;
        TextureRegion region = atlas != null ? atlas.findRegion("potion_health/potion_health") : null;
        if (region != null) {
            itemEntity.add(new Graphic(region, Color.WHITE.cpy()));
        } else if (Gdx.app != null) {
            Gdx.app.error("TiledAshleyConfigurator", "Failed to find atlas region: potion_health/potion_health");
        }

        BodyDef bodyDef = new BodyDef();
        bodyDef.type = BodyType.StaticBody;
        bodyDef.position.set(x + size * 0.5f, y + size * 0.5f);
        Body body = this.physicWorld.createBody(bodyDef);
        body.setUserData(itemEntity);

        PolygonShape shape = new PolygonShape();
        shape.setAsBox(size * 0.5f, size * 0.5f);

        FixtureDef fixtureDef = new FixtureDef();
        fixtureDef.shape = shape;
        fixtureDef.isSensor = true;
        body.createFixture(fixtureDef);
        shape.dispose();

        itemEntity.add(new Physic(body, new Vector2(body.getPosition())));
        itemEntity.add(new Item(Item.Type.ELDER_SAMPLE, 1f, SoundAsset.PICKUP));

        this.engine.addEntity(itemEntity);
    }

    public Entity findNpcByName(String npcName) {
        if (npcName == null || npcName.isBlank()) return null;
        ImmutableArray<Entity> npcs = engine.getEntitiesFor(Family.all(Npc.class, Transform.class).get());
        for (int i = 0; i < npcs.size(); i++) {
            Entity entity = npcs.get(i);
            Npc npc = Npc.MAPPER.get(entity);
            if (npc != null && npcName.equalsIgnoreCase(npc.getName())) {
                return entity;
            }
        }
        return null;
    }

    public boolean removeNpcByName(String npcName) {
        if (npcName == null || npcName.isBlank()) return false;
        boolean removed = false;
        ImmutableArray<Entity> npcs = engine.getEntitiesFor(Family.all(Npc.class).get());
        List<Entity> matches = new ArrayList<>();
        for (int i = 0; i < npcs.size(); i++) {
            Entity entity = npcs.get(i);
            Npc npc = Npc.MAPPER.get(entity);
            if (npc != null && npcName.equalsIgnoreCase(npc.getName())) {
                matches.add(entity);
            }
        }
        for (Entity match : matches) {
            engine.removeEntity(match);
            removed = true;
        }
        return removed;
    }

    public boolean markChestOpenByName(String chestName) {
        if (chestName == null || chestName.isBlank()) return false;
        boolean updated = false;
        ImmutableArray<Entity> chests = engine.getEntitiesFor(Family.all(Chest.class, Tiled.class).get());
        for (int i = 0; i < chests.size(); i++) {
            Entity entity = chests.get(i);
            Tiled tiled = Tiled.MAPPER.get(entity);
            if (tiled != null && tiled.getMapObjectRef() != null
                && chestName.equalsIgnoreCase(tiled.getMapObjectRef().getName())) {
                Chest chest = Chest.MAPPER.get(entity);
                if (chest != null) {
                    chest.setOpen(true);
                    Graphic graphic = Graphic.MAPPER.get(entity);
                    if (graphic != null && chest.getOpenRegion() != null) {
                        graphic.setRegion(chest.getOpenRegion());
                    }
                    updated = true;
                }
            }
        }
        return updated;
    }

    public boolean hasNpcNamedNear(String npcName, float x, float y, float radius) {
        if (npcName == null || npcName.isBlank()) return false;
        float radiusSq = radius * radius;
        ImmutableArray<Entity> npcs = engine.getEntitiesFor(Family.all(Npc.class, Transform.class).get());
        for (int i = 0; i < npcs.size(); i++) {
            Entity entity = npcs.get(i);
            Npc npc = Npc.MAPPER.get(entity);
            if (npc == null || !npcName.equalsIgnoreCase(npc.getName())) continue;
            Transform t = Transform.MAPPER.get(entity);
            if (t != null && t.getPosition().dst2(x, y) <= radiusSq) {
                return true;
            }
        }
        return false;
    }

    public boolean hasItemOfType(Item.Type itemType) {
        if (itemType == null) return false;
        ImmutableArray<Entity> items = engine.getEntitiesFor(Family.all(Item.class).get());
        for (int i = 0; i < items.size(); i++) {
            Item item = Item.MAPPER.get(items.get(i));
            if (item != null && item.getType() == itemType) {
                return true;
            }
        }
        return false;
    }

    public boolean removeItemsOfType(Item.Type itemType) {
        if (itemType == null) return false;
        ImmutableArray<Entity> items = engine.getEntitiesFor(Family.all(Item.class).get());
        List<Entity> matches = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            Entity entity = items.get(i);
            Item item = Item.MAPPER.get(entity);
            if (item != null && item.getType() == itemType) {
                matches.add(entity);
            }
        }
        for (Entity match : matches) {
            engine.removeEntity(match);
        }
        return !matches.isEmpty();
    }

    public boolean removeEntitiesByTileId(int localTileId) {
        ImmutableArray<Entity> entities = engine.getEntitiesFor(Family.all(Tiled.class).get());
        List<Entity> matches = new ArrayList<>();
        for (int i = 0; i < entities.size(); i++) {
            Entity entity = entities.get(i);
            Tiled tiled = Tiled.MAPPER.get(entity);
            if (tiled != null && tiled.getTileId() == localTileId) {
                matches.add(entity);
            }
        }
        for (Entity match : matches) {
            engine.removeEntity(match);
        }
        return !matches.isEmpty();
    }

    public Entity findEntityByObjectId(int id) {
        for (Entity entity : engine.getEntities()) {
            Tiled tiled = Tiled.MAPPER.get(entity);
            if (tiled != null && tiled.getId() == id) {
                return entity;
            }
        }
        return null;
    }

    public void spawnRustySword(float x, float y) {
        spawnWeaponPickup(Item.Type.WEAPON_RUSTY_SWORD, x, y, "weapon_rusty_sword/weapon_rusty_sword");
    }

    public void spawnSword(float x, float y) {
        spawnWeaponPickup(Item.Type.WEAPON_SWORD, x, y, "weapon_sword/weapon_sword");
    }

    public void spawnBow(float x, float y) {
        spawnWeaponPickup(Item.Type.WEAPON_BOW, x, y, "weapon_bow/weapon_bow");
    }

    public void spawnMagicWand(float x, float y) {
        spawnWeaponPickup(Item.Type.WEAPON_MAGIC_WAND, x, y, "weapon_magicWand/weapon_magicWand");
    }

    public void spawnFishingRod(float x, float y) {
        spawnTexturedQuestItem(Item.Type.HEIRLOOM_FISHING_ROD, x, y, TextureAsset.HEIRLOOM_ROD);
    }

    public void spawnSacredSpringWater(float x, float y) {
        spawnTexturedQuestItem(Item.Type.SACRED_SPRING_WATER, x, y, TextureAsset.SPRING_WATER);
    }

    public void spawnFrozenHeart(float x, float y) {
        spawnTexturedQuestItem(Item.Type.FROZEN_HEART, x, y, TextureAsset.FROZEN_HEART);
    }

    public void spawnFrostOre(float x, float y) {
        spawnAtlasQuestItem(Item.Type.FROST_IRON_ORE, x, y, "frost_iron_ore_block/frost_iron_ore_block", Color.WHITE);
    }

    public void spawnFrostOreCluster(float centerX, float centerY) {
        float[][] offsets = {
            { 0f,    0f  },
            { 1.5f,  0.5f},
            {-1.5f,  1f  },
            { 0.5f, -1.5f},
            {-0.5f,  2f  }
        };
        for (float[] offset : offsets) {
            spawnFrostOre(centerX + offset[0], centerY + offset[1]);
        }
    }

    private void spawnTexturedQuestItem(Item.Type type, float x, float y, TextureAsset textureAsset) {
        Texture texture = assetService != null ? assetService.get(textureAsset) : null;
        TextureRegion region = texture != null ? new TextureRegion(texture) : null;
        spawnDynamicQuestItem(type, x, y, region, Color.WHITE);
    }

    private void spawnAtlasQuestItem(Item.Type type, float x, float y, String atlasRegion, Color tint) {
        TextureAtlas atlas = assetService != null ? assetService.get(AtlasAsset.OBJECTS) : null;
        TextureRegion region = atlas != null ? atlas.findRegion(atlasRegion) : null;
        if (region == null && atlas != null) {
            region = atlas.findRegion("potion_health/potion_health");
        }
        spawnDynamicQuestItem(type, x, y, region, tint);
    }

    private void spawnDynamicQuestItem(Item.Type type, float x, float y, TextureRegion region, Color tint) {
        Entity itemEntity = this.engine.createEntity();

        float width = region != null ? region.getRegionWidth() * GdxGame.UNIT_SCALE : 0.5f;
        float height = region != null ? region.getRegionHeight() * GdxGame.UNIT_SCALE : 0.5f;
        Transform transform = new Transform(
            new Vector2(x, y),
            1,
            new Vector2(width, height),
            new Vector2(1f, 1f),
            0f,
            0f
        );
        itemEntity.add(transform);

        if (region != null) {
            itemEntity.add(new Graphic(region, tint != null ? tint.cpy() : Color.WHITE.cpy()));
        }

        BodyDef bodyDef = new BodyDef();
        bodyDef.type = BodyType.StaticBody;
        bodyDef.position.set(x + width * 0.5f, y + height * 0.5f);
        Body body = this.physicWorld.createBody(bodyDef);
        body.setUserData(itemEntity);

        PolygonShape shape = new PolygonShape();
        shape.setAsBox(Math.max(0.3f, width * 0.5f), Math.max(0.3f, height * 0.5f));

        FixtureDef fixtureDef = new FixtureDef();
        fixtureDef.shape = shape;
        fixtureDef.isSensor = true;
        body.createFixture(fixtureDef);
        shape.dispose();

        itemEntity.add(new Physic(body, new Vector2(body.getPosition())));
        itemEntity.add(new Item(type, 1f, SoundAsset.PICKUP));

        this.engine.addEntity(itemEntity);
    }

    private void spawnQuestItem(Item.Type type, float x, float y, String atlasRegion) {
        spawnAtlasQuestItem(type, x, y, atlasRegion, Color.CYAN);
    }

    public void spawnMagicShard(float x, float y) {
        spawnQuestItem(Item.Type.MAGIC_SHARD, x, y, "magic_shard/magic_shard");
    }

    public void spawnLaurelLeaf(float x, float y) {
        spawnQuestItem(Item.Type.LAUREL_LEAF, x, y, "laurel_leaf/laurel_leaf");
    }

    public void spawnJungleMapKey(float x, float y) {
        Entity itemEntity = this.engine.createEntity();

        float size = 0.5f;
        Transform transform = new Transform(
            new Vector2(x, y),
            1,
            new Vector2(size, size),
            new Vector2(1f, 1f),
            0f,
            0f
        );
        itemEntity.add(transform);

        TextureAtlas atlas = assetService != null ? assetService.get(AtlasAsset.OBJECTS) : null;
        TextureRegion region = atlas != null ? atlas.findRegion("jungle_map_key/jungle_map_key") : null;
        if (region != null) {
            itemEntity.add(new Graphic(region, Color.WHITE.cpy()));
        } else if (Gdx.app != null) {
            Gdx.app.error("TiledAshleyConfigurator", "Failed to find atlas region: jungle_map_key/jungle_map_key");
        }

        BodyDef bodyDef = new BodyDef();
        bodyDef.type = BodyType.StaticBody;
        bodyDef.position.set(x + size * 0.5f, y + size * 0.5f);
        Body body = this.physicWorld.createBody(bodyDef);
        body.setUserData(itemEntity);

        PolygonShape shape = new PolygonShape();
        shape.setAsBox(size * 0.5f, size * 0.5f);

        FixtureDef fixtureDef = new FixtureDef();
        fixtureDef.shape = shape;
        fixtureDef.isSensor = true;
        body.createFixture(fixtureDef);
        shape.dispose();

        itemEntity.add(new Physic(body, new Vector2(body.getPosition())));
        itemEntity.add(new Item(Item.Type.JUNGLE_MAP_KEY, 1f, SoundAsset.PICKUP));

        this.engine.addEntity(itemEntity);
    }

    public void spawnGoldKey(float x, float y) {
        Entity itemEntity = this.engine.createEntity();

        float size = 0.5f;
        Transform transform = new Transform(
            new Vector2(x, y),
            1,
            new Vector2(size, size),
            new Vector2(1f, 1f),
            0f,
            0f
        );
        itemEntity.add(transform);

        TextureAtlas atlas = assetService != null ? assetService.get(AtlasAsset.OBJECTS) : null;
        TextureRegion region = atlas != null ? atlas.findRegion("gold_key/gold_key") : null;
        if (region != null) {
            itemEntity.add(new Graphic(region, Color.WHITE.cpy()));
        } else if (Gdx.app != null) {
            Gdx.app.error("TiledAshleyConfigurator", "Failed to find atlas region: gold_key/gold_key");
        }

        BodyDef bodyDef = new BodyDef();
        bodyDef.type = BodyType.StaticBody;
        bodyDef.position.set(x + size * 0.5f, y + size * 0.5f);
        Body body = this.physicWorld.createBody(bodyDef);
        body.setUserData(itemEntity);

        PolygonShape shape = new PolygonShape();
        shape.setAsBox(size * 0.5f, size * 0.5f);

        FixtureDef fixtureDef = new FixtureDef();
        fixtureDef.shape = shape;
        fixtureDef.isSensor = true;
        body.createFixture(fixtureDef);
        shape.dispose();

        itemEntity.add(new Physic(body, new Vector2(body.getPosition())));
        itemEntity.add(new Item(Item.Type.GOLD_KEY, 1f, SoundAsset.PICKUP));
        itemEntity.add(new Npc("Gold Key", new String[0]));

        this.engine.addEntity(itemEntity);
    }

    public void spawnBomb(float x, float y) {
        Entity bombEntity = this.engine.createEntity();

        float size = 0.5f;
        Transform transform = new Transform(
            new Vector2(x, y),
            1,
            new Vector2(size, size),
            new Vector2(1f, 1f),
            0f,
            0f
        );
        bombEntity.add(transform);

        TextureAtlas atlas = assetService != null ? assetService.get(AtlasAsset.OBJECTS) : null;
        TextureRegion region = atlas != null ? atlas.findRegion("bomb/bomb") : null;
        if (region != null) {
            bombEntity.add(new Graphic(region, Color.WHITE.cpy()));
        } else if (Gdx.app != null) {
            Gdx.app.error("TiledAshleyConfigurator", "Failed to find atlas region: bomb/bomb");
        }

        BodyDef bodyDef = new BodyDef();
        bodyDef.type = BodyType.StaticBody;
        bodyDef.position.set(x + size * 0.5f, y + size * 0.5f);
        Body body = this.physicWorld.createBody(bodyDef);
        body.setUserData(bombEntity);

        PolygonShape shape = new PolygonShape();
        shape.setAsBox(size * 0.5f, size * 0.5f);

        FixtureDef fixtureDef = new FixtureDef();
        fixtureDef.shape = shape;
        fixtureDef.isSensor = true;
        body.createFixture(fixtureDef);
        shape.dispose();

        bombEntity.add(new Physic(body, new Vector2(body.getPosition())));
        bombEntity.add(new BombComponent());

        this.engine.addEntity(bombEntity);
    }

    private void spawnWeaponPickup(Item.Type type, float x, float y, String atlasRegionName) {
        Entity itemEntity = this.engine.createEntity();

        TextureAtlas atlas = assetService != null ? assetService.get(AtlasAsset.OBJECTS) : null;
        TextureRegion region = atlas != null ? atlas.findRegion(atlasRegionName) : null;
        float width = region != null ? region.getRegionWidth() * GdxGame.UNIT_SCALE : 0.5f;
        float height = region != null ? region.getRegionHeight() * GdxGame.UNIT_SCALE : 0.5f;
        Transform transform = new Transform(
            new Vector2(x, y),
            1,
            new Vector2(width, height),
            new Vector2(1f, 1f),
            0f,
            0f
        );
        itemEntity.add(transform);

        if (region != null) {
            itemEntity.add(new Graphic(region, Color.WHITE.cpy()));
        } else if (Gdx.app != null && assetService != null) {
            Gdx.app.error("TiledAshleyConfigurator", "Failed to find atlas region: " + atlasRegionName);
        }

        BodyDef bodyDef = new BodyDef();
        bodyDef.type = BodyType.StaticBody;
        bodyDef.position.set(x + width * 0.5f, y + height * 0.5f);
        Body body = this.physicWorld.createBody(bodyDef);
        body.setUserData(itemEntity);

        PolygonShape shape = new PolygonShape();
        shape.setAsBox(Math.max(0.3f, width * 0.5f), Math.max(0.3f, height * 0.5f));

        FixtureDef fixtureDef = new FixtureDef();
        fixtureDef.shape = shape;
        fixtureDef.isSensor = true;
        body.createFixture(fixtureDef);
        shape.dispose();

        itemEntity.add(new Physic(body, new Vector2(body.getPosition())));
        itemEntity.add(new Npc(type.name(), new String[0]));

        this.engine.addEntity(itemEntity);
    }

    private void addEntityItem(TiledMapTile tile, Entity entity, String itemTypeStr) {
        if (itemTypeStr == null || itemTypeStr.isBlank()) return;

        Item.Type type;
        try {
            type = Item.Type.valueOf(itemTypeStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            if (Gdx.app != null) {
                Gdx.app.error("TiledAshleyConfigurator", "Unknown itemType: " + itemTypeStr);
            }
            return;
        }

        SoundAsset sound = switch (type) {
            case COIN                -> SoundAsset.COIN;
            case SILVER_COIN         -> SoundAsset.COIN;
            case POTION_HEALTH       -> SoundAsset.PICKUP;
            case KEY                 -> SoundAsset.PICKUP;
            case GOLD_KEY            -> SoundAsset.PICKUP;
            case SILVER_KEY          -> SoundAsset.PICKUP;
            case SOOTHING_HERB       -> SoundAsset.PICKUP;
            case WEAPON_SWORD        -> SoundAsset.PICKUP;
            case WEAPON_BOW          -> SoundAsset.PICKUP;
            case WEAPON_MAGIC_WAND   -> SoundAsset.PICKUP;
            case WEAPON_RUSTY_SWORD  -> SoundAsset.PICKUP;
            case JUNGLE_MAP_KEY      -> SoundAsset.PICKUP;
            case BOMB                -> SoundAsset.TRAP;
            case SILVER_CUP          -> SoundAsset.PICKUP;
            case HEART_CONTAINER     -> SoundAsset.HEAL;
            case LAUREL_LEAF         -> SoundAsset.PICKUP;
            case MAGIC_SHARD         -> SoundAsset.PICKUP;
            case FROST_IRON_ORE      -> SoundAsset.PICKUP;
            case HEIRLOOM_FISHING_ROD -> SoundAsset.PICKUP;
            case SACRED_SPRING_WATER -> SoundAsset.PICKUP;
            case FROZEN_HEART        -> SoundAsset.PICKUP;
            case ELDER_SAMPLE        -> SoundAsset.PICKUP;
        };

        entity.add(new Item(type, 1f, sound));
        if (type == Item.Type.BOMB) {
            entity.add(new BombComponent());
        }
    }

    private void addEntityLife(TiledMapTile tile, Entity entity) {
        int life = tile.getProperties().get("life", 0, Integer.class);
        if (life == 0) return;

        float lifeReg = tile.getProperties().get("lifeReg", 0f, Float.class);
        entity.add(new Life(life, lifeReg));
    }

    private TextureRegion getTextureRegion(TiledMapTile tile) {
        String atlasAssetStr = tile.getProperties().get("atlasAsset", "OBJECTS", String.class);
        AtlasAsset atlasAsset = AtlasAsset.valueOf(atlasAssetStr);
        FileTextureData textureData = (FileTextureData) tile.getTextureRegion().getTexture().getTextureData();
        String atlasKey = textureData.getFileHandle().nameWithoutExtension();
        TextureAtlas textureAtlas = assetService.get(atlasAsset);
        TextureAtlas.AtlasRegion region = textureAtlas.findRegion(atlasKey + "/" + atlasKey);
        if (region != null) {
            return region;
        }
        return tile.getTextureRegion();
    }

    private void addEntityCameraFollow(TiledMapTileMapObject tileMapObject, Entity entity) {
        boolean cameraFollow = tileMapObject.getProperties().get("camFollow", false, Boolean.class);
        if (!cameraFollow) return;

        entity.add(new CameraFollow());
    }

    private void addEntityController(TiledMapTileMapObject tileMapObject, Entity entity) {
        boolean controller = tileMapObject.getProperties().get("controller", false, Boolean.class);
        if (!controller) return;

        entity.add(new Controller());
    }

    private void addEntityMove(TiledMapTile tile, Entity entity) {
        float speed = tile.getProperties().get("speed", 0f, Float.class);
        if (speed == 0f) return;

        entity.add(new Move(speed));
    }

    private void addEntityAnimation(TiledMapTile tile, Entity entity) {
        String animationStr = tile.getProperties().get("animation", "", String.class);
        if (animationStr.isBlank()) {
            return;
        }
        AnimationType animationType = AnimationType.valueOf(animationStr);

        String atlasAssetStr = tile.getProperties().get("atlasAsset", "OBJECTS", String.class);
        AtlasAsset atlasAsset = AtlasAsset.valueOf(atlasAssetStr);
        FileTextureData textureData = (FileTextureData) tile.getTextureRegion().getTexture().getTextureData();
        String atlasKey = textureData.getFileHandle().nameWithoutExtension();
        float speed = tile.getProperties().get("animationSpeed", 0f, Float.class);

        entity.add(new Animation2D(atlasAsset, atlasKey, animationType, Animation.PlayMode.LOOP, speed));
    }

    private void addEntityPhysic(MapObject mapObject, @SuppressWarnings("SameParameterValue") BodyType bodyType, Vector2 relativeTo, Entity entity) {
        addEntityPhysic(mapObject, bodyType, relativeTo, entity, false);
    }

    private void addEntityPhysic(MapObject mapObject, @SuppressWarnings("SameParameterValue") BodyType bodyType, Vector2 relativeTo, Entity entity, boolean isSensor) {
        if (tmpMapObjects.getCount() > 0) tmpMapObjects.remove(0);

        tmpMapObjects.add(mapObject);
        addEntityPhysic(tmpMapObjects, bodyType, relativeTo, entity, isSensor);
    }

    private void addEntityPhysic(MapObjects mapObjects, BodyType bodyType, Vector2 relativeTo, Entity entity) {
        addEntityPhysic(mapObjects, bodyType, relativeTo, entity, false);
    }

    private void addEntityPhysic(MapObjects mapObjects, BodyType bodyType, Vector2 relativeTo, Entity entity, boolean isSensor) {
        if (mapObjects.getCount() == 0) return;

        Transform transform = Transform.MAPPER.get(entity);
        Body body = createBody(mapObjects,
            transform.getPosition(),
            transform.getScaling(),
            bodyType,
            relativeTo,
            entity,
            isSensor);

        entity.add(new Physic(body, new Vector2(body.getPosition())));
    }

    private Body createBody(MapObjects mapObjects,
                            Vector2 position,
                            Vector2 scaling,
                            BodyType bodyType,
                            Vector2 relativeTo,
                            Object userData) {
        return createBody(mapObjects, position, scaling, bodyType, relativeTo, userData, false);
    }

    private Body createBody(MapObjects mapObjects,
                            Vector2 position,
                            Vector2 scaling,
                            BodyType bodyType,
                            Vector2 relativeTo,
                            Object userData,
                            boolean isSensor) {
        BodyDef bodyDef = new BodyDef();
        bodyDef.type = bodyType;
        bodyDef.position.set(position);
        bodyDef.fixedRotation = true;

        Body body = this.physicWorld.createBody(bodyDef);
        body.setUserData(userData);
        for (MapObject object : mapObjects) {
            FixtureDef fixtureDef = TiledPhysics.fixtureDefOf(object, scaling, relativeTo);
            if (isSensor) {
                fixtureDef.isSensor = true;
            }
            Fixture fixture = body.createFixture(fixtureDef);
            fixture.setUserData(object.getName());
            fixtureDef.shape.dispose();
        }
        return body;
    }

    private static void addEntityTransform(
        float x, float y, int z,
        float w, float h,
        float scaleX, float scaleY,
        float rotation,
        float sortOffsetY,
        Entity entity
    ) {
        Vector2 position = new Vector2(x, y);
        Vector2 size = new Vector2(w, h);
        Vector2 scaling = new Vector2(scaleX, scaleY);

        position.scl(GdxGame.UNIT_SCALE);
        size.scl(GdxGame.UNIT_SCALE);

        entity.add(new Transform(position, z, size, scaling, rotation, sortOffsetY));
    }

    public Entity spawnMob(int mobTileId, float worldX, float worldY) {
        if (currentMap == null) {
            if (Gdx.app != null) {
                Gdx.app.error("TiledAshleyConfigurator", "spawnMob: currentMap is null");
            }
            return null;
        }

        TiledMapTileSets tileSets = currentMap.getTileSets();
        TiledMapTile tile = tileSets.getTile(mobTileId);
        if (tile == null) {
            for (TiledMapTileSet ts : tileSets) {
                tile = ts.getTile(ts.getProperties().get("firstgid", 1, Integer.class) + mobTileId - 1);
                if (tile != null) break;
            }
        }
        if (tile == null) {
            if (Gdx.app != null) {
                Gdx.app.error("TiledAshleyConfigurator", "spawnMob: cannot find tile with id=" + mobTileId);
            }
            return null;
        }

        TextureRegion textureRegion = getTextureRegion(tile);
        float sortOffsetY = tile.getProperties().get("sortOffsetY", 0, Integer.class) * GdxGame.UNIT_SCALE;
        int z = tile.getProperties().get("z", 1, Integer.class);

        float tileW = textureRegion.getRegionWidth();
        float tileH = textureRegion.getRegionHeight();

        float pixelX = worldX / GdxGame.UNIT_SCALE - tileW * 0.5f;
        float pixelY = worldY / GdxGame.UNIT_SCALE - tileH * 0.5f;

        Entity entity = this.engine.createEntity();
        addEntityTransform(pixelX, pixelY, z, tileW, tileH, 1f, 1f, 0f, sortOffsetY, entity);

        BodyType bodyType = getObjectBodyType(tile);
        addEntityPhysic(tile.getObjects(), bodyType, Vector2.Zero, entity);
        addEntityAnimation(tile, entity);
        addEntityMove(tile, entity);
        addEntityLife(tile, entity);
        addEntityAttack(tile, entity);
        addEntityAi(tile, entity);
        addEntityExperience(tile, entity);
        entity.add(new Facing(FacingDirection.DOWN));
        entity.add(new Fsm(entity));
        entity.add(new Graphic(textureRegion, Color.WHITE.cpy()));
        entity.add(new Tiled(getLocalTileId(tile)));

        this.engine.addEntity(entity);
        return entity;
    }

    private int getLocalTileId(TiledMapTile tile) {
        if (tile == null || currentMap == null) return -1;
        int gid = tile.getId();
        TiledMapTileSets tileSets = currentMap.getTileSets();
        TiledMapTileSet matchingTileset = null;
        int maxFirstGid = -1;

        for (TiledMapTileSet ts : tileSets) {
            int firstgid = ts.getProperties().get("firstgid", 1, Integer.class);
            if (gid >= firstgid && firstgid > maxFirstGid) {
                maxFirstGid = firstgid;
                matchingTileset = ts;
            }
        }

        if (matchingTileset != null) {
            return gid - maxFirstGid;
        }
        return gid;
    }
}
