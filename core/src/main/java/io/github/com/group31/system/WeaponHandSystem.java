package io.github.com.group31.system;

import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.systems.IteratingSystem;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import io.github.com.group31.GdxGame;
import io.github.com.group31.asset.AssetService;
import io.github.com.group31.asset.AtlasAsset;
import io.github.com.group31.combat.Weapon;
import io.github.com.group31.combat.WeaponPose;
import io.github.com.group31.component.Animation2D;
import io.github.com.group31.component.Animation2D.AnimationType;
import io.github.com.group31.component.Attack;
import io.github.com.group31.component.CombatState;
import io.github.com.group31.component.Dead;
import io.github.com.group31.component.Facing;
import io.github.com.group31.component.Move;
import io.github.com.group31.component.Transform;

public class WeaponHandSystem extends IteratingSystem {
    private final Batch batch;
    private final AssetService assets;
    private final TextureRegion[] hands = new TextureRegion[Weapon.values().length];
    private final TextureRegion[] drops = new TextureRegion[hands.length];
    private TextureAtlas atlas;

    public WeaponHandSystem(Batch batch, AssetService assets) {
        super(Family.all(CombatState.class, Transform.class, Facing.class, Animation2D.class, Attack.class).get());
        this.batch = batch;
        this.assets = assets;
    }

    @Override
    protected void processEntity(Entity entity, float deltaTime) {
        CombatState state = CombatState.MAPPER.get(entity);
        AnimationType type = Animation2D.MAPPER.get(entity).getType();
        Move move = Move.MAPPER.get(entity);
        boolean hidden = Dead.MAPPER.has(entity) || type == AnimationType.ROLL || (move != null && move.isDashing());
        state.pose.update(state, Attack.MAPPER.get(entity), Facing.MAPPER.get(entity).getDirection(),
            type == AnimationType.WALK, hidden, deltaTime);
    }

    public void drawWeapon(Entity entity, TextureRegion pixel) {
        CombatState state = CombatState.MAPPER.get(entity);
        if (state == null) return;
        WeaponPose pose = state.pose;
        Weapon weapon = pose.holstered == null ? state.getCurrentWeapon() : pose.holstered;
        if (pose.pickup == null && (weapon == Weapon.FIST || pose.scale == 0f)) return;
        TextureAtlas objects = assets.get(AtlasAsset.OBJECTS);
        if (atlas != objects) {
            atlas = objects;
            for (Weapon w : Weapon.values()) {
                if (w.inHandAtlasKey != null) hands[w.ordinal()] = atlas.findRegion(w.inHandAtlasKey);
                if (w.dropAtlasKey != null) drops[w.ordinal()] = atlas.findRegion(w.dropAtlasKey);
            }
        }
        Transform transform = Transform.MAPPER.get(entity);
        float cx = transform.getPosition().x + transform.getSize().x * .5f;
        float cy = transform.getPosition().y + transform.getSize().y * .5f;
        float tint = batch.getPackedColor();
        if (pose.pickup != null) {
            TextureRegion icon = drops[pose.pickup.ordinal()];
            float t = pose.pickupTime / .55f;
            float lift = 1f - (1f - t) * (1f - t);
            batch.setColor(1f, 1f, 1f, Math.min(1f, (1f - t) * 4f));
            if (icon != null) draw(icon, cx, cy + .65f + .52f * lift, .5f, .5f, 1f, -20f * (1f - lift));
            batch.setPackedColor(tint);
        }
        TextureRegion hand = hands[weapon.ordinal()];
        if (hand == null || pose.scale == 0f) return;
        float x = cx + pose.x, y = cy + pose.y;
        if (pose.flash > 0f) {
            if (weapon.isMelee()) {
                boolean ice = weapon == Weapon.SWORD;
                for (int i = 1; i <= 12; i++) {
                    float t = i / 12f;
                    float angle = pose.angle - pose.sweep * t;
                    float radius = .63f - .08f * t;
                    float width = .095f * (1f - t) + .015f;
                    batch.setColor(ice ? .58f : 1f, .91f, ice ? 1f : .55f, pose.flash * (1f - t));
                    batch.draw(pixel, x + radius * MathUtils.cosDeg(angle) - width / 2f,
                        y + radius * MathUtils.sinDeg(angle) - .05f, width / 2f, .05f, width, .1f, 1f, 1f, angle);
                }
            } else if (weapon == Weapon.MAGIC_WAND) {
                float tipX = x + .46f * MathUtils.cosDeg(pose.angle);
                float tipY = y + .46f * MathUtils.sinDeg(pose.angle);
                float r = .32f * pose.flash;
                batch.setColor(1f, .86f, .4f, pose.flash);
                batch.draw(pixel, tipX - r, tipY - .03f, 2f * r, .06f);
                batch.draw(pixel, tipX - .03f, tipY - r, .06f, 2f * r);
            }
            batch.setPackedColor(tint);
        }
        // Rusty blade points right. The other three hand regions point down.
        boolean rusty = weapon == Weapon.RUSTY_SWORD;
        draw(hand, x, y, rusty ? .2f : .5f, rusty ? .5f : (weapon == Weapon.BOW ? .32f : .89f),
            pose.scale, pose.angle + (rusty ? 0f : 90f));
    }

    private void draw(TextureRegion region, float x, float y, float gripX, float gripY, float scale, float angle) {
        float w = region.getRegionWidth() * GdxGame.UNIT_SCALE;
        float h = region.getRegionHeight() * GdxGame.UNIT_SCALE;
        float ox = w * gripX, oy = h * gripY;
        batch.draw(region, x - ox, y - oy, ox, oy, w, h, scale, scale, angle);
    }
}
