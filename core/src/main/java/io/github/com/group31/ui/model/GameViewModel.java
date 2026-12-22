package io.github.com.group31.ui.model;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Vector2;
import io.github.com.group31.GdxGame;
import io.github.com.group31.asset.SoundAsset;
import io.github.com.group31.audio.AudioService;
import io.github.com.group31.combat.Weapon;
import io.github.com.group31.component.CombatState;
import io.github.com.group31.component.Inventory;
import io.github.com.group31.component.Item;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class GameViewModel extends ViewModel {
    public static final String LIFE_POINTS = "lifePoints";
    public static final String MAX_LIFE = "maxLife";
    public static final String PLAYER_DAMAGE = "playerDamage";
    public static final String FLOATING_TEXT = "floatingText";
    public static final String PLAYER_DEAD = "playerDead";
    public static final String XP_CHANGED = "xpChanged";
    public static final String LEVEL_CHANGED = "levelChanged";
    public static final String INVENTORY_CHANGED = "inventoryChanged";
    public static final String DIALOGUE_CHANGED = "dialogueChanged";
    public static final String WEAPON_CHANGED = "weaponChanged";
    public static final String QUEST_CHANGED = "questChanged";
    public static final String MENU_TOGGLED = "menuToggled";
    public static final String UNLOCKED_WEAPONS_CHANGED = "unlockedWeaponsChanged";
    public static final String SCARECROW_HITS_CHANGED = "scarecrowHitsChanged";
    public static final String USE_INVENTORY_ITEM = "useInventoryItem";
    public static final String SELECTED_ITEM_CHANGED = "selectedItemChanged";
    public static final String SKIP_DIALOGUE_TYPING = "skipDialogueTyping";
    public static final String TAB_CHANGED = "tabChanged";

    private final AudioService audioService;
    private int lifePoints;
    private int maxLife;
    private Map.Entry<Vector2, Integer> playerDamage;
    private Map.Entry<Vector2, String> floatingText;
    private final Vector2 tmpVec2;

    // XP / Level tracking
    private float xp;
    private float xpToNextLevel;
    private int level;

    // Inventory tracking
    private int potions;
    private int coins;
    private int silverCoins;
    private int keys;
    private int goldKeys;
    private int silverKeys;
    private int soothingHerbs;
    private int jungleMapKeys;
    private int silverCups;
    private int heartContainers;
    private int laurelLeaves;
    private int magicShards;
    private int frostOres;
    private int fishingRods;
    private int sacredWaters;
    private int frozenHearts;

    private Item.Type selectedItemType = null;
    private Item.Type itemToUse = null;

    private String[] activeDialogue = null;
    private boolean dialogueTyping = false;
    private String currentWeaponName = Weapon.FIST.displayName;
    private String[] activeQuest = new String[]{"", ""};
    private boolean menuOpen = false;
    private int currentTab = 0; // 0 = INVENTORY, 1 = QUEST, 2 = MAP
    private List<String> unlockedWeapons = new ArrayList<>(List.of(Weapon.FIST.name()));

    public GameViewModel(GdxGame game) {
        super(game);
        this.audioService = game.getAudioService();
        this.tmpVec2 = new Vector2();
        resetState();
    }

    /**
     * Resets all cached HUD and modal fields to fresh default values silently
     * (without playing audio or firing stale events) before building a new view.
     */
    public void resetState() {
        this.lifePoints = 0;
        this.maxLife = 0;
        this.playerDamage = null;
        this.floatingText = null;
        this.xp = 0f;
        this.xpToNextLevel = 100f;
        this.level = 1;
        this.potions = 0;
        this.coins = 0;
        this.silverCoins = 0;
        this.keys = 0;
        this.goldKeys = 0;
        this.silverKeys = 0;
        this.soothingHerbs = 0;
        this.jungleMapKeys = 0;
        this.silverCups = 0;
        this.heartContainers = 0;
        this.laurelLeaves = 0;
        this.magicShards = 0;
        this.frostOres = 0;
        this.fishingRods = 0;
        this.sacredWaters = 0;
        this.frozenHearts = 0;
        this.selectedItemType = null;
        this.itemToUse = null;
        this.activeDialogue = null;
        this.dialogueTyping = false;
        this.currentWeaponName = Weapon.FIST.displayName;
        this.activeQuest = new String[]{"", ""};
        this.menuOpen = false;
        this.currentTab = 0;
        this.unlockedWeapons = new ArrayList<>(List.of(Weapon.FIST.name()));
    }

    public void setMaxLife(int maxLife) {
        if (this.maxLife != maxLife) {
            int oldMax = this.maxLife;
            this.maxLife = maxLife;
            this.propertyChangeSupport.firePropertyChange(MAX_LIFE, oldMax, maxLife);
        }
    }

    public int getMaxLife() {
        return maxLife;
    }

    public void setLifePoints(int lifePoints) {
        if (this.lifePoints != lifePoints) {
            int oldLife = this.lifePoints;
            this.lifePoints = lifePoints;
            this.propertyChangeSupport.firePropertyChange(LIFE_POINTS, oldLife, lifePoints);
            if (oldLife != 0 && oldLife < lifePoints && audioService != null) {
                audioService.playSound(SoundAsset.LIFE_REG);
            }
        }
    }

    public int getLifePoints() {
        return lifePoints;
    }

    public void updateLifeInfo(float maxLife, float life) {
        int newMax = (int) maxLife;
        int newLife = (int) life;
        boolean maxChanged = this.maxLife != newMax;
        boolean lifeChanged = this.lifePoints != newLife;
        setMaxLife(newMax);
        setLifePoints(newLife);
        if (maxChanged && !lifeChanged) {
            this.propertyChangeSupport.firePropertyChange(LIFE_POINTS, -1, newLife);
        }
    }

    /**
     * Synchronizes life HUD state during load/restore/new-game without playing regen audio.
     */
    public void syncLifeInfo(float maxLife, float life) {
        int newMax = (int) maxLife;
        int newLife = (int) life;
        int oldMax = this.maxLife;
        int oldLife = this.lifePoints;
        this.maxLife = newMax;
        this.lifePoints = newLife;
        if (oldMax != newMax) {
            this.propertyChangeSupport.firePropertyChange(MAX_LIFE, oldMax, newMax);
        }
        if (oldMax != newMax || oldLife != newLife) {
            this.propertyChangeSupport.firePropertyChange(LIFE_POINTS, oldLife == newLife ? -1 : oldLife, newLife);
        }
    }

    public void playerDamage(int amount, float x, float y) {
        Vector2 position = new Vector2(x, y);
        this.playerDamage = Map.entry(position, amount);
        this.propertyChangeSupport.firePropertyChange(PLAYER_DAMAGE, null, this.playerDamage);
    }

    public void showFloatingText(String text, float x, float y) {
        Vector2 position = new Vector2(x, y);
        this.floatingText = Map.entry(position, text);
        this.propertyChangeSupport.firePropertyChange(FLOATING_TEXT, null, this.floatingText);
    }

    /** Clears any active top-center notification banner across map or screen transitions. */
    public void clearFloatingText() {
        Map.Entry<Vector2, String> prev = this.floatingText;
        this.floatingText = null;
        if (prev != null) {
            this.propertyChangeSupport.firePropertyChange(FLOATING_TEXT, prev, null);
        }
    }

    public Map.Entry<Vector2, String> getFloatingText() {
        return floatingText;
    }

    // ── Inventory ────────────────────────────────────────────────────────────

    public int getPotions() { return potions; }
    public int getCoins()   { return coins; }
    public int getSilverCoins() { return silverCoins; }
    public int getKeys()    { return keys; }
    public int getGoldKeys() { return goldKeys; }
    public int getSilverKeys() { return silverKeys; }
    public int getSoothingHerbs() { return soothingHerbs; }
    public int getJungleMapKeys() { return jungleMapKeys; }
    public int getSilverCups() { return silverCups; }
    public int getHeartContainers() { return heartContainers; }
    public int getLaurelLeaves() { return laurelLeaves; }
    public int getMagicShards() { return magicShards; }
    public int getFrostOres() { return frostOres; }
    public int getFishingRods() { return fishingRods; }
    public int getSacredWaters() { return sacredWaters; }
    public int getFrozenHearts() { return frozenHearts; }

    public Item.Type getSelectedItemType() {
        return selectedItemType;
    }

    public void setSelectedItemType(Item.Type type) {
        if (this.selectedItemType != type) {
            this.selectedItemType = type;
            this.propertyChangeSupport.firePropertyChange(SELECTED_ITEM_CHANGED, null, type);
        }
    }

    public void useInventoryItem() {
        if (this.selectedItemType != null) {
            this.itemToUse = this.selectedItemType;
        }
    }

    public Item.Type consumeItemToUse() {
        Item.Type type = this.itemToUse;
        this.itemToUse = null;
        return type;
    }

    public void updateInventory(int potions, int coins, int keys) {
        updateInventory(potions, coins, keys, this.goldKeys, this.silverKeys, this.soothingHerbs, this.jungleMapKeys,
            this.silverCups, this.heartContainers, this.laurelLeaves, this.magicShards,
            this.frostOres, this.fishingRods, this.sacredWaters, this.frozenHearts);
    }

    public void updateInventory(int potions, int coins, int keys, int goldKeys, int silverKeys) {
        updateInventory(potions, coins, keys, goldKeys, silverKeys, this.soothingHerbs, this.jungleMapKeys,
            this.silverCups, this.heartContainers, this.laurelLeaves, this.magicShards,
            this.frostOres, this.fishingRods, this.sacredWaters, this.frozenHearts);
    }

    public void updateInventory(int potions, int coins, int keys, int goldKeys, int silverKeys, int soothingHerbs) {
        updateInventory(potions, coins, keys, goldKeys, silverKeys, soothingHerbs, this.jungleMapKeys,
            this.silverCups, this.heartContainers, this.laurelLeaves, this.magicShards,
            this.frostOres, this.fishingRods, this.sacredWaters, this.frozenHearts);
    }

    public void updateInventory(int potions, int coins, int keys, int goldKeys, int silverKeys,
                                int soothingHerbs, int jungleMapKeys) {
        updateInventory(potions, coins, keys, goldKeys, silverKeys, soothingHerbs, jungleMapKeys,
            this.silverCups, this.heartContainers, this.laurelLeaves, this.magicShards,
            this.frostOres, this.fishingRods, this.sacredWaters, this.frozenHearts);
    }

    public void updateInventory(int potions, int coins, int keys, int goldKeys, int silverKeys,
                                int soothingHerbs, int jungleMapKeys, int silverCups) {
        updateInventory(potions, coins, keys, goldKeys, silverKeys, soothingHerbs, jungleMapKeys,
            silverCups, this.heartContainers, this.laurelLeaves, this.magicShards,
            this.frostOres, this.fishingRods, this.sacredWaters, this.frozenHearts);
    }

    public void updateInventory(int potions, int coins, int keys, int goldKeys, int silverKeys,
                                int soothingHerbs, int jungleMapKeys, int silverCups, int heartContainers) {
        updateInventory(potions, coins, keys, goldKeys, silverKeys, soothingHerbs, jungleMapKeys,
            silverCups, heartContainers, this.laurelLeaves, this.magicShards,
            this.frostOres, this.fishingRods, this.sacredWaters, this.frozenHearts);
    }

    public void updateInventory(int potions, int coins, int keys, int goldKeys, int silverKeys,
                                int soothingHerbs, int jungleMapKeys, int silverCups,
                                int heartContainers, int laurelLeaves) {
        updateInventory(potions, coins, keys, goldKeys, silverKeys, soothingHerbs, jungleMapKeys,
            silverCups, heartContainers, laurelLeaves, this.magicShards,
            this.frostOres, this.fishingRods, this.sacredWaters, this.frozenHearts);
    }

    public void updateInventory(int potions, int coins, int keys, int goldKeys, int silverKeys,
                                int soothingHerbs, int jungleMapKeys, int silverCups,
                                int heartContainers, int laurelLeaves, int magicShards) {
        updateInventory(potions, coins, keys, goldKeys, silverKeys, soothingHerbs, jungleMapKeys,
            silverCups, heartContainers, laurelLeaves, magicShards,
            this.frostOres, this.fishingRods, this.sacredWaters, this.frozenHearts);
    }

    public void updateInventory(int potions, int coins, int keys, int goldKeys, int silverKeys,
                                int soothingHerbs, int jungleMapKeys, int silverCups,
                                int heartContainers, int laurelLeaves, int magicShards,
                                int frostOres, int fishingRods, int sacredWaters, int frozenHearts) {
        updateInventory(potions, coins, keys, goldKeys, silverKeys, soothingHerbs, jungleMapKeys,
            silverCups, heartContainers, laurelLeaves, magicShards, frostOres, fishingRods,
            sacredWaters, frozenHearts, this.silverCoins);
    }

    public void updateInventory(int potions, int coins, int keys, int goldKeys, int silverKeys,
                                int soothingHerbs, int jungleMapKeys, int silverCups,
                                int heartContainers, int laurelLeaves, int magicShards,
                                int frostOres, int fishingRods, int sacredWaters, int frozenHearts,
                                int silverCoins) {
        this.potions = potions;
        this.coins = coins;
        this.keys = keys;
        this.goldKeys = goldKeys;
        this.silverKeys = silverKeys;
        this.soothingHerbs = soothingHerbs;
        this.jungleMapKeys = jungleMapKeys;
        this.silverCups = silverCups;
        this.heartContainers = heartContainers;
        this.laurelLeaves = laurelLeaves;
        this.magicShards = magicShards;
        this.frostOres = frostOres;
        this.fishingRods = fishingRods;
        this.sacredWaters = sacredWaters;
        this.frozenHearts = frozenHearts;
        this.silverCoins = silverCoins;
        this.propertyChangeSupport.firePropertyChange(INVENTORY_CHANGED, null, new int[]{
            this.potions, this.coins, this.keys, this.goldKeys, this.silverKeys,
            this.soothingHerbs, this.jungleMapKeys, this.silverCups, this.heartContainers,
            this.laurelLeaves, this.magicShards, this.frostOres, this.fishingRods,
            this.sacredWaters, this.frozenHearts, this.silverCoins
        });
    }

    public void updateInventory(Inventory inventory) {
        if (inventory == null) {
            updateInventory(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
            return;
        }
        updateInventory(
            inventory.getItemCount(Item.Type.POTION_HEALTH),
            inventory.getItemCount(Item.Type.COIN),
            inventory.getItemCount(Item.Type.KEY),
            inventory.getItemCount(Item.Type.GOLD_KEY),
            inventory.getItemCount(Item.Type.SILVER_KEY),
            inventory.getItemCount(Item.Type.SOOTHING_HERB),
            inventory.getItemCount(Item.Type.JUNGLE_MAP_KEY),
            inventory.getItemCount(Item.Type.SILVER_CUP),
            inventory.getItemCount(Item.Type.HEART_CONTAINER),
            inventory.getItemCount(Item.Type.LAUREL_LEAF),
            inventory.getItemCount(Item.Type.MAGIC_SHARD),
            inventory.getItemCount(Item.Type.FROST_IRON_ORE),
            inventory.getItemCount(Item.Type.HEIRLOOM_FISHING_ROD),
            inventory.getItemCount(Item.Type.SACRED_SPRING_WATER),
            inventory.getItemCount(Item.Type.FROZEN_HEART),
            inventory.getItemCount(Item.Type.SILVER_COIN)
        );
    }

    public void scarecrowHitsChanged(int index, int hits) {
        this.propertyChangeSupport.firePropertyChange(SCARECROW_HITS_CHANGED, null, new int[]{index, hits});
    }

    /** Called by LifeSystem when player life reaches 0. */
    public void onPlayerDead() {
        if (Gdx.app != null) {
            Gdx.app.debug("GameViewModel", "onPlayerDead() called -> firing PLAYER_DEAD event");
        }
        this.propertyChangeSupport.firePropertyChange(PLAYER_DEAD, false, true);
    }

    // ── XP / Level ──────────────────────────────────────────────────────────

    public float getXp() {
        return xp;
    }

    public float getXpToNextLevel() {
        return xpToNextLevel;
    }

    public int getLevel() {
        return level;
    }

    public void updateXpInfo(float xp, float xpToNextLevel, int level, boolean leveledUp) {
        this.xp = xp;
        this.xpToNextLevel = xpToNextLevel;
        this.propertyChangeSupport.firePropertyChange(XP_CHANGED, -1f, xp);
        if (leveledUp || this.level != level) {
            this.level = level;
            this.propertyChangeSupport.firePropertyChange(LEVEL_CHANGED, -1, level);
        }
    }

    // ── Coordinate projection ────────────────────────────────────────────────

    public Vector2 toScreenCoords(Vector2 position) {
        tmpVec2.set(position);
        game.getViewport().project(tmpVec2);
        return tmpVec2;
    }

    public boolean isDialogueTyping() {
        return dialogueTyping;
    }

    public void setDialogueTyping(boolean typing) {
        this.dialogueTyping = typing;
    }

    public void skipDialogueTyping() {
        this.propertyChangeSupport.firePropertyChange(SKIP_DIALOGUE_TYPING, false, true);
        this.dialogueTyping = false;
    }

    public void showDialogue(String npcName, String line, String facesetPath) {
        setDialogueTyping(true);
        String[] prev = this.activeDialogue;
        this.activeDialogue = new String[]{npcName, line, facesetPath != null ? facesetPath : ""};
        this.propertyChangeSupport.firePropertyChange(DIALOGUE_CHANGED, prev, this.activeDialogue);
    }

    /** Overload backward-compat without faceset. */
    public void showDialogue(String npcName, String line) {
        showDialogue(npcName, line, null);
    }

    public void hideDialogue() {
        setDialogueTyping(false);
        String[] prev = this.activeDialogue;
        this.activeDialogue = null;
        this.propertyChangeSupport.firePropertyChange(DIALOGUE_CHANGED, prev, null);
    }

    public String[] getActiveDialogue() {
        return activeDialogue;
    }

    public void updateWeaponName(String name) {
        String normalized = (name != null && !name.isBlank()) ? name : Weapon.FIST.displayName;
        String oldName = this.currentWeaponName;
        this.currentWeaponName = normalized;
        this.propertyChangeSupport.firePropertyChange(WEAPON_CHANGED, oldName, normalized);
    }

    public String getCurrentWeaponName() {
        return currentWeaponName;
    }

    public void updateCombatState(CombatState combatState) {
        if (combatState == null || combatState.getUnlockedWeapons().isEmpty()) {
            updateUnlockedWeapons(List.of(Weapon.FIST.name()));
            updateWeaponName(Weapon.FIST.displayName);
            return;
        }
        List<String> names = new ArrayList<>(combatState.getUnlockedWeapons().size());
        for (Weapon weapon : combatState.getUnlockedWeapons()) {
            names.add(weapon.name());
        }
        updateUnlockedWeapons(names);
        Weapon equipped = combatState.getCurrentWeapon();
        updateWeaponName(equipped != null ? equipped.displayName : Weapon.FIST.displayName);
    }

    public void updateQuestInfo(String title, String objective) {
        String[] prev = this.activeQuest;
        this.activeQuest = new String[]{title, objective};
        this.propertyChangeSupport.firePropertyChange(QUEST_CHANGED, prev, this.activeQuest);
    }

    public String[] getActiveQuest() {
        return activeQuest;
    }

    public void toggleMenu() {
        boolean prev = this.menuOpen;
        this.menuOpen = !this.menuOpen;
        this.propertyChangeSupport.firePropertyChange(MENU_TOGGLED, prev, this.menuOpen);
        if (this.menuOpen && audioService != null) {
            audioService.playSound(SoundAsset.PICKUP);
        }
    }

    public void closeMenu() {
        if (this.menuOpen) {
            this.menuOpen = false;
            this.propertyChangeSupport.firePropertyChange(MENU_TOGGLED, true, false);
        }
    }

    public boolean isMenuOpen() {
        return menuOpen;
    }

    public int getCurrentTab() {
        return currentTab;
    }

    public void setCurrentTab(int tab) {
        int prev = this.currentTab;
        this.currentTab = (tab + 3) % 3;
        if (prev != this.currentTab) {
            this.propertyChangeSupport.firePropertyChange(TAB_CHANGED, prev, this.currentTab);
            if (audioService != null) {
                audioService.playSound(SoundAsset.PICKUP);
            }
        }
    }

    public void nextTab() {
        setCurrentTab(currentTab + 1);
    }

    public void prevTab() {
        setCurrentTab(currentTab - 1);
    }

    public void updateUnlockedWeapons(List<String> weapons) {
        List<String> prev = this.unlockedWeapons;
        List<String> next = (weapons == null || weapons.isEmpty())
            ? new ArrayList<>(List.of(Weapon.FIST.name()))
            : new ArrayList<>(weapons);
        this.unlockedWeapons = next;
        this.propertyChangeSupport.firePropertyChange(UNLOCKED_WEAPONS_CHANGED, prev, next);
    }

    public List<String> getUnlockedWeapons() {
        return unlockedWeapons;
    }
}
