package io.github.com.group31.system;

import com.badlogic.ashley.core.*;
import com.badlogic.ashley.systems.IteratingSystem;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureAtlas.AtlasRegion;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import io.github.com.group31.asset.*;
import io.github.com.group31.combat.Weapon;
import io.github.com.group31.component.*;
import io.github.com.group31.component.Facing.FacingDirection;
import io.github.com.group31.component.Animation2D.AnimationType;

public class WeaponHandSystem extends IteratingSystem {

    // Offset sprite vũ khí tính từ góc dưới-trái nhân vật (đơn vị tile = 1f)
    private static final float WEAPON_SIZE = 1f;
    private static final float FRAME_DURATION = 1 / 8f;

    private final Batch batch;
    private final AssetService assetService;

    // Offset theo hướng mặt (x, y) tính theo tile unit
    private static final Vector2 OFF_RIGHT = new Vector2( 0.5f, 0.0f);
    private static final Vector2 OFF_LEFT  = new Vector2(-0.5f, 0.0f);
    private static final Vector2 OFF_UP    = new Vector2( 0.0f, 0.5f);
    private static final Vector2 OFF_DOWN  = new Vector2( 0.0f,-0.3f);

    // stateTime theo từng entity — dùng entity id làm key (hoặc dùng Map<Entity, Float>)
    private final java.util.Map<Entity, float[]> stateTimeMap = new java.util.WeakHashMap<>();

    public WeaponHandSystem(Batch batch, AssetService assetService) {
        super(Family.all(CombatState.class, Transform.class, Facing.class, Animation2D.class).get());
        this.batch = batch;
        this.assetService = assetService;
    }

    @Override
    public void update(float deltaTime) {
        // Do nothing - rendering is orchestrated by RenderSystem to ensure correct Z-ordering and batch state
    }

    @Override
    protected void processEntity(Entity entity, float deltaTime) {
        // Handled in drawWeapon
    }

    public void drawWeapon(Entity entity, float deltaTime) {
        CombatState cs = CombatState.MAPPER.get(entity);
        if (cs == null) return;
        Weapon weapon = cs.getCurrentWeapon();

        // FIST không có sprite → bỏ qua
        if (weapon.inHandAtlasKey == null) return;

        Transform transform = Transform.MAPPER.get(entity);
        Facing facing = Facing.MAPPER.get(entity);
        if (facing == null) return;
        FacingDirection dir = facing.getDirection();

        Animation2D anim2d = Animation2D.MAPPER.get(entity);
        if (anim2d == null) return;

        // Lấy animation frame tương ứng hướng + trạng thái đánh
        Attack attack = Attack.MAPPER.get(entity);
        boolean isAttacking = anim2d.getType() == AnimationType.ATTACK
            && (attack == null || !weapon.isMelee() || attack.isMeleeAttack());
        TextureRegion frame = getWeaponFrame(entity, weapon, dir, isAttacking, deltaTime);
        if (frame == null) return;

        // Lấy stateTime đã được cập nhật bởi getWeaponFrame
        float[] st = stateTimeMap.computeIfAbsent(entity, e -> new float[]{0f});
        float stateTime = st[0];

        // Tính vị trí vẽ & origin (handle/chuôi kiếm làm tâm quay)
        Vector2 pos = transform.getPosition();
        Vector2 size = transform.getSize();
        Vector2 offset = getOffset(dir);

        // Đặt tâm xoay (origin) ở phần chuôi/cạnh dưới của ô gạch chứa vũ khí
        float originX = WEAPON_SIZE * 0.5f;
        float originY = WEAPON_SIZE * 0.15f;

        // Căn chỉnh sao cho tâm xoay trùng khớp với vị trí tay (pos + size * 0.5 + offset)
        float drawX = pos.x + size.x * 0.5f + offset.x - originX;
        float drawY = pos.y + size.y * 0.5f + offset.y - originY;

        // Tính toán góc xoay (rotation) dựa theo hướng mặt và trạng thái chém
        float rotation = 0f;
        switch (dir) {
            case RIGHT:
                rotation = -45f; // Nghiêng 45 độ về phía trước bên phải
                break;
            case LEFT:
                rotation = 45f;  // Nghiêng 45 độ về phía trước bên trái
                break;
            case UP:
                rotation = 15f;  // Nghiêng nhẹ sang phải khi đi lên
                break;
            case DOWN:
                rotation = -135f; // Chúc xuống dưới
                break;
        }

        // Hiệu ứng vung vũ khí (swing animation) khi đang đánh
        if (isAttacking) {
            // Tốc độ vung chém dựa trên tiến trình thời gian của đòn đánh
            float attackProgress = Math.min(1f, stateTime / 0.25f);
            switch (dir) {
                case RIGHT:
                    // Chém từ trên xuống dưới
                    rotation = -15f - attackProgress * 120f;
                    break;
                case LEFT:
                    // Chém từ trên xuống dưới (phía bên trái)
                    rotation = 15f + attackProgress * 120f;
                    break;
                case UP:
                    // Vung ngang trên đầu
                    rotation = -60f + attackProgress * 120f;
                    break;
                case DOWN:
                    // Vung ngang dưới chân
                    rotation = -120f - attackProgress * 120f;
                    break;
            }
        }

        // Vẽ vũ khí với gốc xoay và góc xoay
        batch.draw(
            frame,
            drawX, drawY,
            originX, originY,
            WEAPON_SIZE, WEAPON_SIZE,
            1f, 1f,
            rotation
        );
    }

    private TextureRegion getWeaponFrame(Entity entity, Weapon weapon,
                                         FacingDirection dir, boolean isAttacking,
                                         float deltaTime) {
        TextureAtlas atlas = assetService.get(AtlasAsset.OBJECTS);
        String key = weapon.inHandAtlasKey + "/" + (isAttacking ? "attack" : "idle") + "_" + dir.getAtlasKey();
        Array<AtlasRegion> regions = atlas.findRegions(key);

        // Fallback về idle nếu không có attack
        if (regions.isEmpty()) {
            key = weapon.inHandAtlasKey + "/idle_" + dir.getAtlasKey();
            regions = atlas.findRegions(key);
        }
        // Fallback về 1 frame tĩnh
        if (regions.isEmpty()) {
            AtlasRegion single = atlas.findRegion(weapon.inHandAtlasKey);
            return single;
        }

        // Cập nhật stateTime
        float[] st = stateTimeMap.computeIfAbsent(entity, e -> new float[]{0f});
        if (isAttacking) {
            st[0] += deltaTime;
        } else {
            st[0] = 0f;
        }
        Animation<TextureRegion> animation = new Animation<>(FRAME_DURATION, regions);
        animation.setPlayMode(Animation.PlayMode.NORMAL);
        return animation.getKeyFrame(st[0]);
    }

    private Vector2 getOffset(FacingDirection dir) {
        return switch (dir) {
            case RIGHT -> OFF_RIGHT;
            case LEFT  -> OFF_LEFT;
            case UP    -> OFF_UP;
            case DOWN  -> OFF_DOWN;
        };
    }
}
