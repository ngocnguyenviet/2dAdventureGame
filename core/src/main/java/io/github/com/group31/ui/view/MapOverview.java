package io.github.com.group31.ui.view;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import io.github.com.group31.asset.MapAsset;
import io.github.com.group31.component.Npc;
import io.github.com.group31.component.Player;
import io.github.com.group31.component.Transform;
import io.github.com.group31.component.Trigger;
import io.github.com.group31.save.SaveService;
import io.github.com.group31.system.ControllerSystem;
import io.github.com.group31.system.RenderSystem;

final class MapOverview extends Table {
    private enum Region {
        DESERT("Desert"), FOREST("Forest"), ICE("Ice Land"), DUNGEON("Dungeon");

        final String title;

        Region(String title) {
            this.title = title;
        }
    }

    private record Location(Region region, String title) {
        static Location of(MapAsset map) {
            return switch (map) {
                case VILLAGE -> new Location(Region.DESERT, "Oasis");
                case VILLAGE_HOUSE -> new Location(Region.DESERT, "Elder's Hut");
                case JUNGLEMAP1 -> new Location(Region.FOREST, "Forest 1");
                case JUNGLEMAP2 -> new Location(Region.FOREST, "Forest 2");
                case JUNGLEMAP3 -> new Location(Region.FOREST, "Forest 3");
                case ICEMAP1 -> new Location(Region.ICE, "Ice Land 1");
                case ICEMAP2 -> new Location(Region.ICE, "Ice Land 2");
                case ICEMAP3 -> new Location(Region.ICE, "Ice Land 3");
                case DUNGEONMAP2 -> new Location(Region.DUNGEON, "Entrance");
                case DUNGEONMAP4 -> new Location(Region.DUNGEON, "Maze");
                case DUNGEONMAP1 -> new Location(Region.DUNGEON, "Vault");
                case DUNGEONMAP3 -> new Location(Region.DUNGEON, "Sanctum");
            };
        }
    }

    private enum Pin {
        PLAYER("You", "FF5348"), NPC("NPC", "33EDD7"), EXIT("Exit", "FFCF38");

        final String title;
        final Color color;

        Pin(String title, String hex) {
            this.title = title;
            this.color = Color.valueOf(hex);
        }
    }

    private static final Color INK = Color.valueOf("30202A");

    MapOverview(Engine engine, Label.LabelStyle heading, Label.LabelStyle body) {
        RenderSystem.Overview overview = engine.getSystem(RenderSystem.class).getOverview();
        TextureRegion pixel = overview.pixel();
        Location here = Location.of(overview.map());
        float scale = Math.min(138f / overview.width(), 100f / overview.height());
        float width = overview.width() * scale;
        float height = overview.height() * scale;
        Label detail = new Label("", body);
        Table terrain = new Table();
        terrain.setBackground(new TextureRegionDrawable(overview.terrain()));
        terrain.setName("areaMap");
        for (Entity entity : engine.getEntitiesFor(Family.all(Transform.class).one(Trigger.class, Npc.class, Player.class).get())) {
            Pin pin = markerFor(entity);
            if (pin == null) continue;
            Transform transform = Transform.MAPPER.get(entity);
            float x = (transform.getPosition().x + transform.getSize().x * .5f) * scale;
            float y = (transform.getPosition().y + transform.getSize().y * .5f) * scale;
            Actor marker = marker(pixel, pin);
            marker.setPosition(MathUtils.clamp(x - 3, 0, width - 6), MathUtils.clamp(y - 3, 0, height - 6));
            terrain.addActor(marker);
            if (pin == Pin.PLAYER) {
                // Pass hover through to an NPC or exit when the player is standing beside it.
                marker.setTouchable(Touchable.disabled);
                continue;
            }
            String description = describe(entity, pin);
            marker.addListener(new InputListener() {
                @Override
                public void enter(InputEvent event, float x, float y, int pointer, Actor fromActor) {
                    detail.setText(description);
                }

                @Override
                public void exit(InputEvent event, float x, float y, int pointer, Actor toActor) {
                    detail.setText("");
                }
            });
        }
        Actor player = terrain.findActor(Pin.PLAYER.name());
        if (player != null) player.toFront();

        Table frame = new Table();
        frame.setBackground(new TextureRegionDrawable(pixel).tint(INK));
        frame.add(terrain).size(width, height).pad(1);
        add(frame).padRight(7);

        Table sidebar = new Table();
        sidebar.add(new Label(here.title(), heading)).left().padBottom(4).row();
        for (Region region : Region.values()) {
            Table row = new Table();
            Label label = new Label(region.title, body);
            if (here.region() == region) {
                row.setBackground(new TextureRegionDrawable(pixel).tint(INK));
                label.setStyle(new Label.LabelStyle(body.font, Color.WHITE));
            }
            row.add(label).expandX().left().padLeft(4);
            sidebar.add(row).left().width(91).height(12).row();
        }
        Table legend = new Table();
        for (Pin pin : Pin.values()) {
            legend.add(marker(pixel, pin)).size(6).padRight(2);
            legend.add(new Label(pin.title, body)).left().padRight(4);
        }
        sidebar.add(legend).left().padTop(6).row();
        sidebar.add(detail).left().width(92).height(11).padTop(3);
        add(sidebar);
    }

    private static String describe(Entity entity, Pin pin) {
        if (pin == Pin.NPC) return ControllerSystem.displaySpeakerName(Npc.MAPPER.get(entity).getName());
        var portal = Trigger.MAPPER.get(entity).getMapObject();
        MapAsset target = SaveService.parseMapAsset(portal.getProperties().get("targetMap", String.class));
        return target == null ? "Exit" : "To " + Location.of(target).title();
    }

    private static Pin markerFor(Entity entity) {
        if (Player.MAPPER.has(entity)) return Pin.PLAYER;
        Trigger trigger = Trigger.MAPPER.get(entity);
        if (trigger != null) return trigger.getName().startsWith("portal_trigger") ? Pin.EXIT : null;
        return switch (Npc.MAPPER.get(entity).getName()) {
            case "Monk", "villager", "truong_lang", "tho_san", "Old Man", "Forest_Spirit",
                 "FighterWhite", "black_smith", "fisher_man" -> Pin.NPC;
            default -> null;
        };
    }

    private static Actor marker(TextureRegion pixel, Pin pin) {
        Actor marker = new Actor() {
            @Override
            public void draw(Batch batch, float parentAlpha) {
                float old = batch.getPackedColor();
                float x = getX();
                float y = getY();
                batch.setColor(INK);
                if (pin == Pin.PLAYER) {
                    batch.draw(pixel, x + 3, y - 1, 0, 0, 5.66f, 5.66f, 1, 1, 45);
                } else {
                    batch.draw(pixel, x, y, 6, 6);
                }
                batch.setColor(pin.color);
                batch.draw(pixel, x + 1, y + 1, 4, 4);
                if (pin == Pin.EXIT) {
                    batch.setColor(INK);
                    batch.draw(pixel, x + 2, y + 2, 2, 2);
                } else if (pin == Pin.PLAYER) {
                    batch.setColor(Color.WHITE);
                    batch.draw(pixel, x + 2, y + 2, 2, 2);
                }
                batch.setPackedColor(old);
            }
        };
        marker.setName(pin.name());
        marker.setSize(6, 6);
        return marker;
    }
}
