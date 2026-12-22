package io.github.com.group31.system;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntityListener;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.systems.IteratingSystem;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.physics.box2d.Body;
import com.badlogic.gdx.physics.box2d.Contact;
import com.badlogic.gdx.physics.box2d.ContactImpulse;
import com.badlogic.gdx.physics.box2d.ContactListener;
import com.badlogic.gdx.physics.box2d.Fixture;
import com.badlogic.gdx.physics.box2d.Manifold;
import com.badlogic.gdx.physics.box2d.World;
import com.badlogic.gdx.utils.Array;
import io.github.com.group31.component.Attack;
import io.github.com.group31.component.Damaged;
import io.github.com.group31.component.Dead;
import io.github.com.group31.component.Item;
import io.github.com.group31.component.Life;
import io.github.com.group31.component.Physic;
import io.github.com.group31.component.Player;
import io.github.com.group31.component.Projectile;
import io.github.com.group31.component.Transform;
import io.github.com.group31.component.Trigger;


public class PhysicSystem extends IteratingSystem implements EntityListener, ContactListener {

    private final World world;
    private final float interval;
    private final Array<Body> pendingDestroyBodies = new Array<>();
    private float accumulator;

    public PhysicSystem(World world, float interval) {
        super(Family.all(Physic.class, Transform.class).get());
        this.world = world;
        this.interval = interval;
        this.accumulator = 0f;
        world.setContactListener(this);
    }

    @Override
    public void addedToEngine(Engine engine) {
        super.addedToEngine(engine);
        engine.addEntityListener(getFamily(), this);
    }

    @Override
    public void removedFromEngine(Engine engine) {
        super.removedFromEngine(engine);
        engine.removeEntityListener(this);
        destroyPendingBodies();
    }

    /**
     * Updates physics simulation with fixed timestep and interpolation.
     */
    @Override
    public void update(float deltaTime) {
        destroyPendingBodies();
        this.accumulator += deltaTime;
        PhysicMoveSystem moveSystem = getEngine() != null ? getEngine().getSystem(PhysicMoveSystem.class) : null;

        while (this.accumulator >= this.interval) {
            this.accumulator -= this.interval;
            if (moveSystem != null && moveSystem.checkProcessing()) {
                moveSystem.stepPhysics(this.interval);
            }
            super.update(interval);
            this.world.step(interval, 6, 2);
            destroyPendingBodies();
        }
        world.clearForces();

        float alpha = this.accumulator / this.interval;
        for (int i = 0; i < getEntities().size(); ++i) {
            this.interpolateEntity(getEntities().get(i), alpha);
        }
    }

    /**
     * Stores previous position for interpolation.
     */
    @Override
    protected void processEntity(Entity entity, float deltaTime) {
        Physic physic = Physic.MAPPER.get(entity);
        physic.getPrevPosition().set(physic.getBody().getPosition());
    }

    /**
     * Interpolates entity position between physics steps.
     */
    private void interpolateEntity(Entity entity, float alpha) {
        Transform transform = Transform.MAPPER.get(entity);
        Physic physic = Physic.MAPPER.get(entity);

        transform.getPosition().set(
            MathUtils.lerp(physic.getPrevPosition().x, physic.getBody().getPosition().x, alpha),
            MathUtils.lerp(physic.getPrevPosition().y, physic.getBody().getPosition().y, alpha)
        );
    }

    @Override
    public void entityAdded(Entity entity) {
    }

    @Override
    public void entityRemoved(Entity entity) {
        // !!! Important !!!
        // This does not work if the Physic component gets removed from an entity
        // because the component is no longer accessible here.
        // This ONLY works when an entity with a Physic component gets removed entirely from the engine.
        Physic physic = Physic.MAPPER.get(entity);
        if (physic != null) {
            Body body = physic.getBody();
            if (body != null) {
                body.setUserData(null);
                if (world.isLocked()) {
                    if (!pendingDestroyBodies.contains(body, true)) {
                        pendingDestroyBodies.add(body);
                    }
                } else {
                    destroyBodySafely(body);
                }
            }
        }
    }

    private void destroyPendingBodies() {
        if (pendingDestroyBodies.isEmpty() || world.isLocked()) {
            return;
        }
        for (int i = 0; i < pendingDestroyBodies.size; i++) {
            destroyBodySafely(pendingDestroyBodies.get(i));
        }
        pendingDestroyBodies.clear();
    }

    private void destroyBodySafely(Body body) {
        if (body == null || body.getWorld() != world) {
            return;
        }
        body.setUserData(null);
        world.destroyBody(body);
    }

    /**
     * Handles collision detection between entities, projectiles, terrain, and triggers.
     */
    @Override
    public void beginContact(Contact contact) {
        Fixture fixtureA = contact.getFixtureA();
        Fixture fixtureB = contact.getFixtureB();
        if (fixtureA == null || fixtureB == null) {
            return;
        }

        Body bodyA = fixtureA.getBody();
        Body bodyB = fixtureB.getBody();
        if (bodyA == null || bodyB == null) {
            return;
        }

        Object userDataA = bodyA.getUserData();
        Object userDataB = bodyB.getUserData();

        if (userDataA instanceof Entity entityA) {
            projectileContact(entityA, userDataB, fixtureB);
        }
        if (userDataB instanceof Entity entityB) {
            projectileContact(entityB, userDataA, fixtureA);
        }

        if (!(userDataA instanceof Entity entityA) || !(userDataB instanceof Entity entityB)) {
            return;
        }

        playerTriggerContact(entityA, fixtureA, entityB, fixtureB);
        playerItemContact(entityA, fixtureA, entityB, fixtureB);
    }

    private static void playerTriggerContact(Entity entityA, Fixture fixtureA, Entity entityB, Fixture fixtureB) {
        Trigger trigger = Trigger.MAPPER.get(entityA);
        boolean isPlayer = Player.MAPPER.get(entityB) != null && !fixtureB.isSensor();
        if (trigger != null && isPlayer) {
            trigger.setTriggeringEntity(entityB);
            return;
        }

        trigger = Trigger.MAPPER.get(entityB);
        isPlayer = Player.MAPPER.get(entityA) != null && !fixtureA.isSensor();
        if (trigger != null && isPlayer) {
            trigger.setTriggeringEntity(entityA);
        }
    }

    @Override
    public void endContact(Contact contact) {
        Fixture fixtureA = contact.getFixtureA();
        Fixture fixtureB = contact.getFixtureB();
        if (fixtureA == null || fixtureB == null) {
            return;
        }

        Body bodyA = fixtureA.getBody();
        Body bodyB = fixtureB.getBody();
        if (bodyA == null || bodyB == null) {
            return;
        }

        Object userDataA = bodyA.getUserData();
        Object userDataB = bodyB.getUserData();

        if (!(userDataA instanceof Entity entityA) || !(userDataB instanceof Entity entityB)) {
            return;
        }

        playerTriggerEndContact(entityA, fixtureA, entityB, fixtureB);
    }

    private static void playerTriggerEndContact(Entity entityA, Fixture fixtureA, Entity entityB, Fixture fixtureB) {
        Trigger trigger = Trigger.MAPPER.get(entityA);
        boolean isPlayer = Player.MAPPER.get(entityB) != null && !fixtureB.isSensor();
        if (trigger != null && isPlayer) {
            trigger.setTriggeringEntity(null);
            return;
        }

        trigger = Trigger.MAPPER.get(entityB);
        isPlayer = Player.MAPPER.get(entityA) != null && !fixtureA.isSensor();
        if (trigger != null && isPlayer) {
            trigger.setTriggeringEntity(null);
        }
    }

    /**
     * Resolves projectile contact once against either a valid living target hurtbox
     * or solid terrain/obstacles (including non-entity map solids).
     * Never mutates the Box2D world inside the locked contact callback.
     */
    private static void projectileContact(Entity candidate, Object otherUserData, Fixture otherFixture) {
        Projectile proj = Projectile.MAPPER.get(candidate);
        if (proj == null || proj.isHitTarget() || proj.isExpired()) {
            return;
        }

        // Ignore nonblocking sensors (attack sensors, triggers, pickups, hidden barriers, other projectiles)
        if (otherFixture == null || otherFixture.isSensor()) {
            return;
        }

        if (otherUserData instanceof Entity otherEntity) {
            if (otherEntity.equals(proj.getOwner())) {
                return;
            }
            if (Dead.MAPPER.has(otherEntity)) {
                return;
            }

            Life life = Life.MAPPER.get(otherEntity);
            if (life != null && life.getLife() > 0f) {
                Attack attack = Attack.MAPPER.get(candidate);
                float damage = attack != null ? attack.getDamage() : 1f;

                Damaged damaged = Damaged.MAPPER.get(otherEntity);
                if (damaged == null) {
                    otherEntity.add(new Damaged(damage, proj.getOwner()));
                } else {
                    damaged.addDamage(damage);
                }
            }
        }

        proj.setHitTarget(true);
    }

    private static void playerItemContact(Entity entityA, Fixture fixtureA, Entity entityB, Fixture fixtureB) {
        // Kiểm tra cặp (itemEntity + playerEntity)
        Item item = Item.MAPPER.get(entityA);
        boolean isPlayer = Player.MAPPER.get(entityB) != null && !fixtureB.isSensor();
        if (item != null && isPlayer && item.getCollectedBy() == null) {
            item.setCollectedBy(entityB);
            return;
        }

        item = Item.MAPPER.get(entityB);
        isPlayer = Player.MAPPER.get(entityA) != null && !fixtureA.isSensor();
        if (item != null && isPlayer && item.getCollectedBy() == null) {
            item.setCollectedBy(entityA);
        }
    }

    @Override
    public void preSolve(Contact contact, Manifold oldManifold) {
    }

    @Override
    public void postSolve(Contact contact, ContactImpulse impulse) {
    }
}
