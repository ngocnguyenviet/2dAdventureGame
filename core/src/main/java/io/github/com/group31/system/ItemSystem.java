package io.github.com.group31.system;

import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.systems.IteratingSystem;
import com.badlogic.gdx.utils.Array;
import io.github.com.group31.asset.SoundAsset;
import io.github.com.group31.audio.AudioService;
import io.github.com.group31.combat.Weapon;
import io.github.com.group31.component.CombatState;
import io.github.com.group31.component.Inventory;
import io.github.com.group31.component.Item;
import io.github.com.group31.component.Respawnable;
import io.github.com.group31.component.Transform;
import io.github.com.group31.quest.QuestManager;
import io.github.com.group31.save.RespawnState;
import io.github.com.group31.ui.model.GameViewModel;

import java.util.Locale;

/**
 * Handles map item pickups:
 *  - Detects items touched by Player (collectedBy != null, set by PhysicSystem).
 *  - Weapons: unlock in CombatState, play pickup SFX, notify QuestManager, sync HUD.
 *  - Regular and quest items: add to Inventory, trigger quest hooks, play SFX, sync HUD.
 *  - Registers respawn timers when Respawnable is present and removes collected entity.
 */
public class ItemSystem extends IteratingSystem {
    private final AudioService audioService;
    private final GameViewModel viewModel;
    /** Temporary buffer to avoid ConcurrentModificationException during iteration. */
    private final Array<Entity> toRemove = new Array<>();

    public ItemSystem(AudioService audioService, GameViewModel viewModel) {
        super(Family.all(Item.class).get());
        this.audioService = audioService;
        this.viewModel = viewModel;
    }

    @Override
    public void update(float deltaTime) {
        toRemove.clear();
        super.update(deltaTime);
        for (Entity entity : toRemove) {
            getEngine().removeEntity(entity);
        }
    }

    @Override
    protected void processEntity(Entity entity, float deltaTime) {
        Item item = Item.MAPPER.get(entity);
        Entity collector = item.getCollectedBy();
        if (collector == null) return;

        Item.Type type = item.getType();

        // --- Weapon pickup ---
        Weapon unlocked = weaponFor(type);
        if (unlocked != null) {
            CombatState combatState = CombatState.MAPPER.get(collector);
            if (combatState != null) {
                if (combatState.unlockWeapon(unlocked)) {
                    Transform t = Transform.MAPPER.get(collector);
                    if (t != null && viewModel != null) {
                        float x = t.getPosition().x + t.getSize().x * 0.5f;
                        float y = t.getPosition().y + t.getSize().y;
                        viewModel.showFloatingText(
                            "[YELLOW]Acquired " + unlocked.displayName + "! Press V to switch.[]", x, y);
                    }
                    if (audioService != null) {
                        audioService.playSound(item.getPickupSound());
                    }
                }
                QuestManager.INSTANCE.checkWeaponPickup(collector);
                if (viewModel != null) {
                    viewModel.updateCombatState(combatState);
                }
            }
            registerRespawn(entity);
            toRemove.add(entity);
            return;
        }

        // --- Elder's bedside sample (distinct from ordinary healing potions) ---
        if (type == Item.Type.ELDER_SAMPLE) {
            QuestManager.INSTANCE.onElderSampleCollected(collector);
            if (audioService != null) {
                audioService.playSound(item.getPickupSound());
            }
            registerRespawn(entity);
            toRemove.add(entity);
            return;
        }

        // --- Regular & quest item pickup ---
        Inventory inventory = Inventory.MAPPER.get(collector);
        if (inventory != null) {
            inventory.addItem(type, 1);
            if (type == Item.Type.SOOTHING_HERB) {
                QuestManager.INSTANCE.checkHerbPickup(collector);
            } else if (type == Item.Type.SILVER_COIN) {
                QuestManager.INSTANCE.onForestCoinCollected(collector);
            } else if (type == Item.Type.SILVER_CUP) {
                QuestManager.INSTANCE.onForestCupCollected(collector);
            } else if (type == Item.Type.SILVER_KEY) {
                QuestManager.INSTANCE.onForestKeyCollected(collector);
            } else if (type == Item.Type.LAUREL_LEAF) {
                QuestManager.INSTANCE.onLaurelPickup(collector);
            } else if (type == Item.Type.GOLD_KEY) {
                QuestManager.INSTANCE.checkGoldKeyPickup(collector);
            } else if (type == Item.Type.JUNGLE_MAP_KEY) {
                Transform t = Transform.MAPPER.get(collector);
                if (t != null && viewModel != null) {
                    float x = t.getPosition().x + t.getSize().x * 0.5f;
                    float y = t.getPosition().y + t.getSize().y;
                    viewModel.showFloatingText("[GOLD]Acquired Jungle Pass![]", x, y);
                }
            } else if (type == Item.Type.FROST_IRON_ORE) {
                QuestManager.INSTANCE.checkFrostOrePickup(collector);
            } else if (type == Item.Type.HEIRLOOM_FISHING_ROD) {
                QuestManager.INSTANCE.checkFishingRodPickup(collector);
            } else if (type == Item.Type.SACRED_SPRING_WATER) {
                QuestManager.INSTANCE.checkSacredWaterPickup(collector);
            } else if (type == Item.Type.FROZEN_HEART) {
                QuestManager.INSTANCE.checkFrozenHeartPickup(collector);
            } else if (type == Item.Type.MAGIC_SHARD) {
                QuestManager.INSTANCE.checkMagicShardPickup(collector);
            }
        }

        if (audioService != null) {
            if (type == Item.Type.SOOTHING_HERB) {
                audioService.playSound(SoundAsset.PICKUP);
            } else {
                audioService.playSound(item.getPickupSound());
            }
        }

        if (inventory != null && viewModel != null) {
            viewModel.updateInventory(inventory);
        }

        registerRespawn(entity);
        toRemove.add(entity);
    }

    private static void registerRespawn(Entity entity) {
        Respawnable respawnable = entity.getComponent(Respawnable.class);
        if (respawnable != null) {
            RespawnState.getInstance().registerDeath(respawnable.getEntityId(), respawnable.getRespawnTimeSec());
        }
    }

    /** Returns the Weapon corresponding to a weapon Item.Type, or null if not a weapon. */
    public static Weapon weaponFor(Item.Type type) {
        if (type == null) return null;
        return switch (type) {
            case WEAPON_SWORD       -> Weapon.SWORD;
            case WEAPON_BOW         -> Weapon.BOW;
            case WEAPON_MAGIC_WAND  -> Weapon.MAGIC_WAND;
            case WEAPON_RUSTY_SWORD -> Weapon.RUSTY_SWORD;
            default                 -> null;
        };
    }

    /** Maps an exact Item.Type name (e.g. WEAPON_RUSTY_SWORD) to its Weapon enum without suffix ambiguity. */
    public static Weapon weaponForItemName(String itemTypeName) {
        if (itemTypeName == null || itemTypeName.isBlank()) return null;
        try {
            return weaponFor(Item.Type.valueOf(itemTypeName.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
