package io.github.com.group31.system;

import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.systems.IteratingSystem;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.Body;
import com.badlogic.gdx.physics.box2d.Fixture;
import com.badlogic.gdx.physics.box2d.PolygonShape;
import com.badlogic.gdx.physics.box2d.QueryCallback;
import com.badlogic.gdx.physics.box2d.Shape.Type;
import com.badlogic.gdx.physics.box2d.World;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.badlogic.gdx.utils.ObjectSet;
import io.github.com.group31.audio.AudioService;
import io.github.com.group31.component.Attack;
import io.github.com.group31.component.Damaged;
import io.github.com.group31.component.Dead;
import io.github.com.group31.component.Facing;
import io.github.com.group31.component.Facing.FacingDirection;
import io.github.com.group31.component.Life;
import io.github.com.group31.component.Move;
import io.github.com.group31.component.Physic;

public class AttackSystem extends IteratingSystem {
    public static final Rectangle attackAABB = new Rectangle();
    private static final String[] ATTACK_SENSOR_NAMES;

    static {
        FacingDirection[] directions = FacingDirection.values();
        ATTACK_SENSOR_NAMES = new String[directions.length];
        for (int i = 0; i < directions.length; i++) {
            ATTACK_SENSOR_NAMES[i] = "attack_sensor_" + directions[i].getAtlasKey();
        }
    }

    private final AudioService audioService;
    private final World world;
    private final Vector2 tmpVertex;
    private final ObjectSet<Entity> hitEntities;
    private final QueryCallback attackQueryCallback;
    private Body attackerBody;
    private float attackDamage;
    private Entity attackerEntity;

    public AttackSystem(World world, AudioService audioService) {
        super(Family.all(Attack.class, Facing.class, Physic.class).get());
        this.audioService = audioService;
        this.world = world;
        this.tmpVertex = new Vector2();
        this.hitEntities = new ObjectSet<>();
        this.attackQueryCallback = this::attackCallback;
        this.attackerBody = null;
        this.attackDamage = 0f;
        this.attackerEntity = null;
    }

    /**
     * Processes attack logic including sound effects, movement locks, and melee damage detection.
     */
    @Override
    protected void processEntity(Entity entity, float deltaTime) {
        Attack attack = Attack.MAPPER.get(entity);
        if (Dead.MAPPER.has(entity)) {
            if (attack.isAttacking() || attack.getActiveMode() != Attack.Mode.NONE) {
                attack.cancelAttack();
            }
            return;
        }

        // can attack = true means that the attack was not started yet
        if (attack.canAttack()) return;

        if (attack.consumeAttackStart()) {
            if (attack.isMeleeAttack() && attack.getSfx() != null && audioService != null) {
                audioService.playSound(attack.getSfx());
            }
            Move move = Move.MAPPER.get(entity);
            if (move != null) {
                move.setRooted(true);
            }
        }

        attack.decAttackTimer(deltaTime);
        if (attack.canAttack()) {
            boolean resolveMelee = attack.isMeleeAttack();
            attack.finishAttack();

            if (resolveMelee) {
                FacingDirection facingDirection = Facing.MAPPER.get(entity).getDirection();
                attackerBody = Physic.MAPPER.get(entity).getBody();
                PolygonShape attackPolygonShape = getAttackFixture(attackerBody, facingDirection);
                updateAttackAABB(attackerBody.getPosition(), attackPolygonShape);

                this.attackDamage = attack.getDamage();
                this.attackerEntity = entity;
                this.hitEntities.clear();
                world.QueryAABB(attackQueryCallback, attackAABB.x, attackAABB.y, attackAABB.width, attackAABB.height);
                this.hitEntities.clear();
                this.attackerBody = null;
                this.attackerEntity = null;
            }

            Move move = Move.MAPPER.get(entity);
            if (move != null && !Dead.MAPPER.has(entity)) {
                move.setRooted(false);
            }
        }
    }

    private boolean attackCallback(Fixture fixture) {
        if (fixture == null || fixture.isSensor()) return true;

        Body body = fixture.getBody();
        if (body == null || body.equals(attackerBody)) return true;
        if (!(body.getUserData() instanceof Entity entity)) return true;
        if (entity.equals(attackerEntity) || Dead.MAPPER.has(entity)) return true;

        Life life = Life.MAPPER.get(entity);
        if (life == null || life.getLife() <= 0f) {
            return true;
        }

        if (!hitEntities.add(entity)) {
            return true;
        }

        Damaged damaged = Damaged.MAPPER.get(entity);
        if (damaged == null) {
            entity.add(new Damaged(this.attackDamage, this.attackerEntity));
        } else {
            damaged.addDamage(this.attackDamage);
        }
        return true;
    }

    private void updateAttackAABB(Vector2 bodyPosition, PolygonShape attackPolygonShape) {
        int vertexCount = attackPolygonShape.getVertexCount();
        if (vertexCount <= 0) {
            attackAABB.set(bodyPosition.x, bodyPosition.y, bodyPosition.x, bodyPosition.y);
            return;
        }

        attackPolygonShape.getVertex(0, tmpVertex);
        float minX = tmpVertex.x + bodyPosition.x;
        float minY = tmpVertex.y + bodyPosition.y;
        float maxX = minX;
        float maxY = minY;
        for (int i = 1; i < vertexCount; i++) {
            attackPolygonShape.getVertex(i, tmpVertex);
            float vx = tmpVertex.x + bodyPosition.x;
            float vy = tmpVertex.y + bodyPosition.y;
            if (vx < minX) minX = vx;
            if (vy < minY) minY = vy;
            if (vx > maxX) maxX = vx;
            if (vy > maxY) maxY = vy;
        }
        attackAABB.set(minX, minY, maxX, maxY);
    }

    private PolygonShape getAttackFixture(Body body, FacingDirection direction) {
        Array<Fixture> fixtureList = body.getFixtureList();
        String fixtureName = ATTACK_SENSOR_NAMES[direction.ordinal()];
        for (int i = 0; i < fixtureList.size; i++) {
            Fixture fixture = fixtureList.get(i);
            if (fixtureName.equals(fixture.getUserData()) && Type.Polygon.equals(fixture.getShape().getType())) {
                return (PolygonShape) fixture.getShape();
            }
        }

        throw new GdxRuntimeException("Entity has no polygon attack sensor with userData '" + fixtureName + "'");
    }
}
