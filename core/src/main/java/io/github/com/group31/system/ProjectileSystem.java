package io.github.com.group31.system;

import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.systems.IteratingSystem;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.Body;
import com.badlogic.gdx.utils.Array;
import io.github.com.group31.asset.AssetService;
import io.github.com.group31.asset.AtlasAsset;
import io.github.com.group31.combat.Weapon.ProjectileType;
import io.github.com.group31.component.Graphic;
import io.github.com.group31.component.Physic;
import io.github.com.group31.component.Projectile;

/**
 * Quản lý vòng đời của các thực thể đạn bay:
 *  - Mỗi frame cập nhật vận tốc Box2D Body của đạn (giữ hướng bay không đổi).
 *  - Giảm thời gian sống (lifeTime). Khi hết hạn hoặc đã đánh trúng mục tiêu
 *    (hitTarget = true) → đưa vào hàng chờ hủy.
 */
public class ProjectileSystem extends IteratingSystem {

    private final Array<Entity> toRemove = new Array<>();

    private final AssetService assets;
    private Animation<TextureRegion> fireball;

    public ProjectileSystem() {
        this(null);
    }

    public ProjectileSystem(AssetService assets) {
        super(Family.all(Projectile.class, Physic.class).get());
        this.assets = assets;
    }

    @Override
    public void update(float deltaTime) {
        toRemove.clear();
        super.update(deltaTime);
        for (int i = 0; i < toRemove.size; i++) {
            getEngine().removeEntity(toRemove.get(i));
        }
        toRemove.clear();
    }

    @Override
    protected void processEntity(Entity entity, float deltaTime) {
        Projectile proj = Projectile.MAPPER.get(entity);

        // Đã trúng mục tiêu hoặc hết tuổi thọ → hủy
        if (proj.isHitTarget()) {
            toRemove.add(entity);
            return;
        }

        proj.decLifeTime(deltaTime);
        if (proj.isExpired()) {
            toRemove.add(entity);
            return;
        }

        if (assets != null && proj.getType() == ProjectileType.FIREBALL && Graphic.MAPPER.has(entity)) {
            if (fireball == null) {
                var frames = assets.get(AtlasAsset.OBJECTS).findRegions(ProjectileType.FIREBALL.atlasKey);
                if (frames.notEmpty()) fireball = new Animation<>(1f / 16f, frames, Animation.PlayMode.LOOP);
            }
            if (fireball != null) {
                float elapsed = proj.getType().maxLifeTime - proj.getLifeTime();
                Graphic.MAPPER.get(entity).setRegion(fireball.getKeyFrame(elapsed));
            }
        }

        // Đảm bảo Box2D body luôn giữ đúng vận tốc bay
        // (box2d có thể làm chậm velocity do ma sát linear damping)
        Physic physic = Physic.MAPPER.get(entity);
        Body body = physic != null ? physic.getBody() : null;
        if (body != null) {
            Vector2 vel = proj.getVelocity();
            body.setLinearVelocity(vel.x, vel.y);
        }
    }
}
