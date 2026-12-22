package io.github.com.group31.ui.view;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.HorizontalGroup;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ProgressBar;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.Scaling;
import com.github.tommyettinger.textra.TextraLabel;
import com.github.tommyettinger.textra.TypingAdapter;
import com.github.tommyettinger.textra.TypingLabel;
import io.github.com.group31.asset.AssetService;
import io.github.com.group31.asset.AtlasAsset;
import io.github.com.group31.combat.Weapon;
import io.github.com.group31.component.Item;
import io.github.com.group31.component.ScarecrowComponent;
import io.github.com.group31.component.Transform;
import io.github.com.group31.puzzle.ScarecrowPuzzleManager;
import io.github.com.group31.ui.model.GameViewModel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class GameView extends View<GameViewModel> implements Disposable {
    // Dark high-contrast ink colors for pale (#f2eaf1) quest and map panels
    private static final Color PANEL_TITLE_COLOR = new Color(0.45f, 0.18f, 0.05f, 1f);
    private static final Color PANEL_TEXT_COLOR = new Color(0.16f, 0.12f, 0.10f, 1f);
    private static final Color SLOT_COUNT_TEXT_COLOR = new Color(1f, 0.95f, 0.78f, 1f);
    private static final Color SLOT_COUNT_BG_COLOR = new Color(0.08f, 0.06f, 0.05f, 0.96f);
    private static final Color NOTICE_BG_TINT = new Color(0.55f, 0.55f, 0.62f, 0.96f);
    private static final Color NOTICE_DEFAULT_COLOR = new Color(0.98f, 0.95f, 0.86f, 1f);
    private static final Color NOTICE_GOLD_COLOR = new Color(1f, 0.93f, 0.48f, 1f);
    private static final Color NOTICE_RED_COLOR = new Color(1f, 0.62f, 0.56f, 1f);
    private static final Color NOTICE_GREEN_COLOR = new Color(0.64f, 0.98f, 0.68f, 1f);
    private static final Color NOTICE_CYAN_COLOR = new Color(0.62f, 0.94f, 1f, 1f);
    private static final Color NOTICE_SILVER_COLOR = new Color(0.90f, 0.92f, 0.96f, 1f);
    private static final float NOTICE_TOP_MARGIN = 6f;
    private static final float NOTICE_SIDE_MARGIN = 16f;
    private static final float NOTICE_DURATION = 2.4f;
    private static final float SLOT_COUNT_MAX_WIDTH = 19f;
    private static final float SLOT_COUNT_MAX_HEIGHT = 7f;
    private static final float SLOT_COUNT_MAX_SCALE = 0.85f;

    private Table bottomLeft;
    private final HorizontalGroup lifeGroup;
    private ProgressBar xpBar;
    private Label levelLabel;
    private Label weaponLabel;
    private final DialogueBox dialogueBox;

    // Local label styles for pale panels (leaves shared skin styles/fonts untouched)
    private Label.LabelStyle panelTitleStyle;
    private Label.LabelStyle panelBodyStyle;
    private Label.LabelStyle mapBodyStyle;
    private Label.LabelStyle noticeTextStyle;

    // Single reusable top-center notification banner (no jumping, no stacking, no texture leak)
    private Table noticeBanner;
    private Label noticeLabel;
    private Cell<Label> noticeLabelCell;
    private final GlyphLayout noticeLayout = new GlyphLayout();
    private boolean noticeActive = false;

    // Quest Panel Background
    private Texture questBgTexture;
    private NinePatchDrawable questBgDrawable;
    private NinePatchDrawable tabActiveDrawable;
    private NinePatchDrawable tabInactiveDrawable;

    // Dynamically drawn inventory slot background
    private Texture slotTexture;
    private TextureRegionDrawable slotDrawable;
    private Drawable countBadgeDrawable;

    /**
     * Lazy-loaded faceset texture cache keyed by asset path (e.g. "ui/npc_faceset/truong_lang.png").
     * All textures are disposed in dispose().
     */
    private final HashMap<String, Texture> facesetCache = new HashMap<>();

    // Tabbed Menu Overlay & Scarecrow puzzle HUD labels
    private Table menuContainer;
    private final Label[] scarecrowLabels = new Label[4];

    private final AssetService assetService;
    private final TypingAdapter dialogueTypingListener;
    private boolean disposed = false;

    public GameView(Stage stage, Skin skin, GameViewModel viewModel, AssetService assetService) {
        super(stage, skin, viewModel);
        this.assetService = assetService;
        this.dialogueTypingListener = new TypingAdapter() {
            @Override
            public void end() {
                viewModel.setDialogueTyping(false);
            }
        };

        this.dialogueBox = new DialogueBox(skin, questBgDrawable);
        this.lifeGroup = findActor("lifeGroup");
        updateLife(viewModel.getLifePoints());
        updateXp(viewModel.getXp());
        updateLevel(viewModel.getLevel());
        updateWeaponLabel(viewModel.getCurrentWeaponName());

        setupMenuContainer();
        updateHudVisibility();
    }

    @Override
    protected void setStage(Stage stage) {
        super.setStage(stage);
        if (stage != null) {
            if (noticeBanner != null && noticeBanner.getParent() == null) {
                stage.addActor(noticeBanner);
            }
            if (menuContainer != null) {
                if (menuContainer.getParent() == null) {
                    stage.addActor(menuContainer);
                }
                menuContainer.toFront();
            }
        }
    }

    @Override
    protected void setupPropertyChanges() {
        viewModel.onPropertyChange(GameViewModel.LIFE_POINTS, Integer.class, this::updateLife);
        viewModel.onPropertyChange(GameViewModel.PLAYER_DAMAGE, Map.Entry.class, this::showDamage);
        viewModel.onPropertyChange(GameViewModel.FLOATING_TEXT, Map.Entry.class, this::showFloatingText);
        viewModel.onPropertyChange(GameViewModel.XP_CHANGED, Float.class, this::updateXp);
        viewModel.onPropertyChange(GameViewModel.LEVEL_CHANGED, Integer.class, this::updateLevel);
        viewModel.onPropertyChange(GameViewModel.SCARECROW_HITS_CHANGED, int[].class, indexAndHits -> {
            if (!disposed && indexAndHits != null && indexAndHits.length >= 2) {
                int index = indexAndHits[0];
                int hits = indexAndHits[1];
                if (index >= 1 && index <= 3 && scarecrowLabels[index] != null) {
                    scarecrowLabels[index].setText(hits + "/" + index);
                    scarecrowLabels[index].addAction(Actions.sequence(
                        Actions.color(Color.RED),
                        Actions.color(Color.YELLOW, 0.5f)
                    ));
                }
            }
        });
        viewModel.onPropertyChange(GameViewModel.INVENTORY_CHANGED, int[].class, counts -> {
            if (!disposed && menuContainer != null && menuContainer.isVisible()) {
                rebuildMenu();
            }
        });
        viewModel.onPropertyChange(GameViewModel.DIALOGUE_CHANGED, String[].class, this::updateDialogue);
        viewModel.onPropertyChange(GameViewModel.SKIP_DIALOGUE_TYPING, Boolean.class, skip -> {
            if (Boolean.TRUE.equals(skip) && dialogueBox != null) {
                dialogueBox.skipToTheEnd();
            }
        });
        viewModel.onPropertyChange(GameViewModel.WEAPON_CHANGED, String.class, this::updateWeaponLabel);
        viewModel.onPropertyChange(GameViewModel.QUEST_CHANGED, String[].class, questInfo -> {
            if (!disposed && menuContainer != null && menuContainer.isVisible()) {
                rebuildMenu();
            }
        });
        viewModel.onPropertyChange(GameViewModel.MENU_TOGGLED, Boolean.class, this::setMenuVisible);
        viewModel.onPropertyChange(GameViewModel.TAB_CHANGED, Integer.class, tab -> {
            if (!disposed && menuContainer != null && menuContainer.isVisible()) {
                rebuildMenu();
            }
        });
        viewModel.onPropertyChange(GameViewModel.UNLOCKED_WEAPONS_CHANGED, List.class, weapons -> {
            if (!disposed && menuContainer != null && menuContainer.isVisible()) {
                rebuildMenu();
            }
        });
        viewModel.onPropertyChange(GameViewModel.SELECTED_ITEM_CHANGED, Item.Type.class, type -> {
            if (!disposed && menuContainer != null && menuContainer.isVisible()) {
                rebuildMenu();
            }
        });
    }

    private void updateDialogue(String[] data) {
        if (disposed) {
            return;
        }
        if (data != null) {
            if (dialogueBox.getParent() == null) {
                stage.addActor(dialogueBox);
            }
            if (menuContainer != null && menuContainer.isVisible()) {
                menuContainer.toFront();
            }
            String facesetPath = (data.length > 2 && !data[2].isBlank()) ? data[2] : null;
            Texture faceset = loadFaceset(facesetPath);
            dialogueBox.show(data[0], data[1], faceset);
            if (dialogueBox.getDialogueLabel() != null) {
                dialogueBox.getDialogueLabel().setTypingListener(dialogueTypingListener);
            }
        } else {
            dialogueBox.remove();
        }
        updateHudVisibility();
    }

    private void updateHudVisibility() {
        boolean menuOpen = menuContainer != null && menuContainer.isVisible();
        boolean dialogueOpen = dialogueBox != null && dialogueBox.getParent() != null;
        if (bottomLeft != null) {
            bottomLeft.setVisible(!menuOpen && !dialogueOpen);
        }
        if (noticeBanner != null) {
            boolean dialogueCrowdsTop = dialogueOpen
                && (dialogueBox.getTop() + 4f >= noticeBanner.getY());
            noticeBanner.setVisible(noticeActive && !menuOpen && !dialogueCrowdsTop);
        }
    }

    private Texture loadFaceset(String path) {
        if (path == null || path.isBlank()) return null;
        if (facesetCache.containsKey(path)) {
            return facesetCache.get(path);
        }
        if (!Gdx.files.internal(path).exists()) {
            facesetCache.put(path, null);
            return null;
        }
        Texture tex = new Texture(Gdx.files.internal(path));
        tex.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        facesetCache.put(path, tex);
        return tex;
    }

    @Override
    protected void setupUI() {
        setFillParent(true);

        questBgTexture = new Texture(Gdx.files.internal("ui/DialogueBoxSimple.png"));
        questBgTexture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        questBgDrawable = new NinePatchDrawable(new NinePatch(new TextureRegion(questBgTexture), 6, 6, 6, 6));

        NinePatch activeTabPatch = new NinePatch(skin.getPatch("button"));
        activeTabPatch.setColor(Color.WHITE);
        tabActiveDrawable = new NinePatchDrawable(activeTabPatch);

        NinePatch inactiveTabPatch = new NinePatch(skin.getPatch("button"));
        inactiveTabPatch.setColor(new Color(0.5f, 0.45f, 0.4f, 1f));
        tabInactiveDrawable = new NinePatchDrawable(inactiveTabPatch);

        // Local copies keep shared skin colors/fonts unchanged.
        panelTitleStyle = new Label.LabelStyle(skin.get("small", Label.LabelStyle.class));
        panelTitleStyle.fontColor = new Color(PANEL_TITLE_COLOR);
        panelBodyStyle = new Label.LabelStyle(skin.get("tiny", Label.LabelStyle.class));
        panelBodyStyle.fontColor = new Color(PANEL_TEXT_COLOR);
        mapBodyStyle = new Label.LabelStyle(skin.get("small", Label.LabelStyle.class));
        mapBodyStyle.fontColor = new Color(PANEL_TEXT_COLOR);
        noticeTextStyle = new Label.LabelStyle(skin.get("tiny", Label.LabelStyle.class));
        noticeTextStyle.fontColor = new Color(NOTICE_DEFAULT_COLOR);

        // Single reusable top-center notice banner backed by existing skin nine-patch
        noticeBanner = new Table();
        noticeBanner.setTouchable(Touchable.disabled);
        NinePatchDrawable noticeBg = new NinePatchDrawable(skin.getPatch("bar_frame"));
        noticeBanner.setBackground(noticeBg.tint(NOTICE_BG_TINT));
        noticeBanner.pad(4f, 8f, 5f, 8f);
        noticeLabel = new Label("", noticeTextStyle);
        noticeLabel.setAlignment(Align.center);
        noticeLabel.setWrap(true);
        noticeLabelCell = noticeBanner.add(noticeLabel).center();
        noticeBanner.setVisible(false);

        // Reuse skin's flat bar region with dark tint for slot quantity strips (no new texture).
        countBadgeDrawable = new TextureRegionDrawable(skin.getRegion("bar")).tint(SLOT_COUNT_BG_COLOR);

        // ── Bottom-left: life hearts + compact dark HUD backing ──
        bottomLeft = new Table();
        bottomLeft.align(Align.bottomLeft);
        bottomLeft.padLeft(4f);
        bottomLeft.padBottom(3f);

        HorizontalGroup horizontalGroup = new HorizontalGroup();
        horizontalGroup.setName("lifeGroup");
        horizontalGroup.space(3.0f);
        bottomLeft.add(horizontalGroup).left().padBottom(2f).row();

        Table hudPanel = new Table();
        NinePatchDrawable panelBg = new NinePatchDrawable(skin.getPatch("bar_frame"));
        hudPanel.setBackground(panelBg.tint(new Color(0.72f, 0.72f, 0.78f, 0.94f)));
        hudPanel.pad(3f, 5f, 4f, 5f);

        // ── XP bar row ──
        Table xpRow = new Table();
        levelLabel = new Label("Lv.1", skin, "small");
        levelLabel.setName("levelLabel");
        levelLabel.setColor(skin.getColor("sand"));
        xpRow.add(levelLabel).left().padRight(5f);

        xpBar = new ProgressBar(0f, 100f, 0.5f, false, skin);
        xpBar.setName("xpBar");
        xpRow.add(xpBar).width(68f).height(12f).left();
        hudPanel.add(xpRow).left().row();

        // ── Weapon row (ASCII labels matching skin.json glyphs) ──
        Table weaponRow = new Table();
        Label weaponTitle = new Label("Weapon", skin, "tiny");
        weaponTitle.setColor(new Color(0.82f, 0.80f, 0.72f, 1f));
        weaponLabel = new Label("Fist", skin, "tiny");
        weaponLabel.setColor(new Color(1f, 0.90f, 0.55f, 1f));
        weaponRow.add(weaponTitle).left().padRight(4f);
        weaponRow.add(weaponLabel).left();
        hudPanel.add(weaponRow).left().padTop(2f);

        bottomLeft.add(hudPanel).left();
        add(bottomLeft).expand().align(Align.bottomLeft);
    }

    /**
     * Set up the menu container centered on the stage viewport.
     * Added to the stage in setStage() after this HUD view so it renders above hearts and XP.
     */
    private void setupMenuContainer() {
        menuContainer = new Table();
        menuContainer.setSize(260f, 146f);
        menuContainer.setPosition(
            (stage.getViewport().getWorldWidth() - menuContainer.getWidth()) / 2f,
            (stage.getViewport().getWorldHeight() - menuContainer.getHeight()) / 2f
        );
        menuContainer.setVisible(false);

        slotDrawable = createSlotDrawable(24);
    }

    private TextureRegionDrawable createSlotDrawable(int size) {
        Pixmap pixmap = new Pixmap(size, size, Pixmap.Format.RGBA8888);

        pixmap.setColor(0.145f, 0.122f, 0.110f, 1.0f);
        pixmap.fill();

        pixmap.setColor(0.082f, 0.067f, 0.055f, 1.0f);
        pixmap.drawLine(0, 0, 0, size - 1);
        pixmap.drawLine(0, 0, size - 1, 0);

        pixmap.setColor(0.388f, 0.318f, 0.278f, 1.0f);
        pixmap.drawLine(0, size - 1, size - 1, size - 1);
        pixmap.drawLine(size - 1, 0, size - 1, size - 1);

        pixmap.setColor(0.05f, 0.04f, 0.03f, 1.0f);
        pixmap.drawLine(1, 1, 1, size - 2);
        pixmap.drawLine(1, 1, size - 2, 1);

        pixmap.setColor(0.25f, 0.20f, 0.17f, 1.0f);
        pixmap.drawLine(1, size - 2, size - 2, size - 2);
        pixmap.drawLine(size - 2, 1, size - 2, size - 2);

        slotTexture = new Texture(pixmap);
        slotTexture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        pixmap.dispose();

        return new TextureRegionDrawable(new TextureRegion(slotTexture));
    }

    // ── Life ──────────────────────────────────────────────────────────────────

    private void updateLife(int lifePoints) {
        lifeGroup.clear();

        int maxLife = viewModel.getMaxLife();
        while (maxLife > 0) {
            int imgIdx = MathUtils.clamp(lifePoints, 0, 4);
            Image image = new Image(skin, "life_0" + imgIdx);
            lifeGroup.addActor(image);

            maxLife -= 4;
            lifePoints -= 4;
        }
    }

    // ── XP / Level ────────────────────────────────────────────────────────────

    private void updateXp(float xp) {
        if (xpBar == null) return;
        float ratio = viewModel.getXpToNextLevel() > 0
            ? (xp / viewModel.getXpToNextLevel()) * 100f
            : 0f;
        xpBar.setValue(MathUtils.clamp(ratio, 0f, 100f));
    }

    private void updateLevel(int level) {
        if (levelLabel == null) return;
        levelLabel.setText("Lv." + level);
    }

    private void setMenuVisible(boolean visible) {
        if (menuContainer != null) {
            menuContainer.setVisible(visible);
            if (visible) {
                if (menuContainer.getParent() == null && stage != null) {
                    stage.addActor(menuContainer);
                }
                rebuildMenu();
                menuContainer.toFront();
            }
        }
        updateHudVisibility();
    }

    private Table createTabButton(String text, boolean active) {
        Table tab = new Table();
        tab.setTouchable(Touchable.enabled);
        Label label = new Label(text, skin, "tiny");
        label.setTouchable(Touchable.disabled);
        tab.add(label).pad(3f, 6f, 3f, 6f);
        tab.setBackground(active ? tabActiveDrawable : tabInactiveDrawable);
        return tab;
    }

    private void rebuildMenu() {
        if (disposed || menuContainer == null) return;
        menuContainer.clear();

        Table tabRow = new Table();
        tabRow.align(Align.left);

        Table invTab = createTabButton("INVENTORY", viewModel.getCurrentTab() == 0);
        invTab.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                viewModel.setCurrentTab(0);
            }
        });
        tabRow.add(invTab).padRight(2f);

        Table questTab = createTabButton("QUEST", viewModel.getCurrentTab() == 1);
        questTab.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                viewModel.setCurrentTab(1);
            }
        });
        tabRow.add(questTab).padRight(2f);

        Table mapTab = createTabButton("MAP", viewModel.getCurrentTab() == 2);
        mapTab.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                viewModel.setCurrentTab(2);
            }
        });
        tabRow.add(mapTab);

        menuContainer.add(tabRow).left().padLeft(10f).row();

        Table contentArea = new Table();
        contentArea.setTouchable(Touchable.enabled);
        contentArea.setBackground(questBgDrawable);
        contentArea.pad(5f);

        Table tabContent = switch (viewModel.getCurrentTab()) {
            case 0 -> buildInventoryContent();
            case 1 -> buildQuestContent();
            case 2 -> buildMapContent();
            default -> new Table();
        };
        contentArea.add(tabContent).expand().fill();

        menuContainer.add(contentArea).width(260f).height(124f).padTop(-1f);
    }

    private Table buildInventoryContent() {
        Table content = new Table();
        content.align(Align.center);

        Table grid = new Table();
        grid.align(Align.center);

        class InvItem {
            TextureRegion region;
            int count;
            Item.Type type;
            InvItem(TextureRegion region, int count, Item.Type type) {
                this.region = region;
                this.count = count;
                this.type = type;
            }
        }
        List<InvItem> items = new ArrayList<>();

        TextureAtlas atlas = assetService.get(AtlasAsset.OBJECTS);
        if (atlas != null) {
            if (viewModel.getPotions() > 0) {
                items.add(new InvItem(atlas.findRegion("potion_health/potion_health"), viewModel.getPotions(), Item.Type.POTION_HEALTH));
            }
            if (viewModel.getHeartContainers() > 0) {
                items.add(new InvItem(atlas.findRegion("heart_container/heart_container"), viewModel.getHeartContainers(), Item.Type.HEART_CONTAINER));
            }
            if (viewModel.getCoins() > 0) {
                items.add(new InvItem(atlas.findRegion("coin/coin"), viewModel.getCoins(), Item.Type.COIN));
            }
            if (viewModel.getKeys() > 0) {
                items.add(new InvItem(atlas.findRegion("key/key"), viewModel.getKeys(), Item.Type.KEY));
            }
            if (viewModel.getGoldKeys() > 0) {
                items.add(new InvItem(atlas.findRegion("gold_key/gold_key"), viewModel.getGoldKeys(), Item.Type.GOLD_KEY));
            }
            if (viewModel.getSilverKeys() > 0) {
                items.add(new InvItem(atlas.findRegion("silver_key/silver_key"), viewModel.getSilverKeys(), Item.Type.SILVER_KEY));
            }
            if (viewModel.getSoothingHerbs() > 0) {
                items.add(new InvItem(atlas.findRegion("soothing_herb/soothing_herb"), viewModel.getSoothingHerbs(), Item.Type.SOOTHING_HERB));
            }
            if (viewModel.getJungleMapKeys() > 0) {
                items.add(new InvItem(atlas.findRegion("jungle_map_key/jungle_map_key"), viewModel.getJungleMapKeys(), Item.Type.JUNGLE_MAP_KEY));
            }
            if (viewModel.getSilverCups() > 0) {
                items.add(new InvItem(atlas.findRegion("silver_cup/silver_cup"), viewModel.getSilverCups(), Item.Type.SILVER_CUP));
            }
            if (viewModel.getLaurelLeaves() > 0) {
                items.add(new InvItem(atlas.findRegion("laurel_leaf/laurel_leaf"), viewModel.getLaurelLeaves(), Item.Type.LAUREL_LEAF));
            }
            if (viewModel.getMagicShards() > 0) {
                items.add(new InvItem(atlas.findRegion("magic_shard/magic_shard"), viewModel.getMagicShards(), Item.Type.MAGIC_SHARD));
            }
            if (viewModel.getFrostOres() > 0) {
                items.add(new InvItem(atlas.findRegion("frost_iron_ore_block/frost_iron_ore_block"), viewModel.getFrostOres(), Item.Type.FROST_IRON_ORE));
            }
            if (viewModel.getFishingRods() > 0) {
                items.add(new InvItem(atlas.findRegion("jungle_map_key/jungle_map_key"), viewModel.getFishingRods(), Item.Type.HEIRLOOM_FISHING_ROD));
            }
            if (viewModel.getSacredWaters() > 0) {
                items.add(new InvItem(atlas.findRegion("potion_health/potion_health"), viewModel.getSacredWaters(), Item.Type.SACRED_SPRING_WATER));
            }
            if (viewModel.getFrozenHearts() > 0) {
                items.add(new InvItem(atlas.findRegion("heart_container/heart_container"), viewModel.getFrozenHearts(), Item.Type.FROZEN_HEART));
            }
            for (String wName : viewModel.getUnlockedWeapons()) {
                if ("SWORD".equalsIgnoreCase(wName)) {
                    items.add(new InvItem(atlas.findRegion("weapon_sword/weapon_sword"), 1, Item.Type.WEAPON_SWORD));
                } else if ("BOW".equalsIgnoreCase(wName)) {
                    items.add(new InvItem(atlas.findRegion("weapon_bow/weapon_bow"), 1, Item.Type.WEAPON_BOW));
                } else if ("MAGIC_WAND".equalsIgnoreCase(wName)) {
                    items.add(new InvItem(atlas.findRegion("weapon_magicWand/weapon_magicWand"), 1, Item.Type.WEAPON_MAGIC_WAND));
                } else if ("RUSTY_SWORD".equalsIgnoreCase(wName)) {
                    items.add(new InvItem(atlas.findRegion("weapon_rusty_sword/weapon_rusty_sword"), 1, Item.Type.WEAPON_RUSTY_SWORD));
                }
            }
        }

        int totalSlots = 24;
        for (int i = 0; i < totalSlots; i++) {
            Table slot = new Table();
            slot.setBackground(slotDrawable);
            slot.pad(2f);

            if (i < items.size()) {
                InvItem item = items.get(i);
                if (item.region != null) {
                    Image img = new Image(item.region);
                    img.setScaling(Scaling.fit);

                    if (item.count > 1) {
                        slot.add(img).size(12f, 12f).top().center().padBottom(1f).row();

                        Label countLabel = new Label(Integer.toString(item.count), skin, "tiny");
                        countLabel.setColor(SLOT_COUNT_TEXT_COLOR);
                        countLabel.setAlignment(Align.center);
                        float rawW = countLabel.getPrefWidth();
                        float rawH = countLabel.getPrefHeight();
                        float scaleX = rawW > SLOT_COUNT_MAX_WIDTH ? SLOT_COUNT_MAX_WIDTH / rawW : 1f;
                        float scaleY = rawH > SLOT_COUNT_MAX_HEIGHT ? SLOT_COUNT_MAX_HEIGHT / rawH : 1f;
                        countLabel.setFontScale(Math.min(SLOT_COUNT_MAX_SCALE, Math.min(scaleX, scaleY)));

                        Table countBadge = new Table();
                        countBadge.setBackground(countBadgeDrawable);
                        countBadge.add(countLabel).center();
                        slot.add(countBadge).width(20f).height(7f).bottom().center();
                    } else {
                        slot.add(img).size(16f, 16f).center();
                    }

                    slot.setTouchable(Touchable.enabled);
                    slot.addListener(new ClickListener() {
                        @Override
                        public void clicked(InputEvent event, float x, float y) {
                            viewModel.setSelectedItemType(item.type);
                        }
                    });

                    slot.setColor(viewModel.getSelectedItemType() == item.type ? Color.YELLOW : Color.WHITE);
                }
            } else {
                slot.add().size(16f, 16f);
                slot.setColor(Color.WHITE);
            }

            grid.add(slot).size(24f, 24f).pad(2f);
            if ((i + 1) % 8 == 0) {
                grid.row();
            }
        }

        content.add(grid).center().row();

        TextButton useBtn = new TextButton("USE", skin);
        Item.Type selType = viewModel.getSelectedItemType();
        boolean canUse = (selType == Item.Type.POTION_HEALTH && viewModel.getPotions() > 0)
            || (selType == Item.Type.HEART_CONTAINER && viewModel.getHeartContainers() > 0);
        useBtn.setDisabled(!canUse);
        useBtn.setColor(canUse ? Color.WHITE : Color.DARK_GRAY);
        useBtn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (!useBtn.isDisabled()) {
                    viewModel.useInventoryItem();
                }
            }
        });

        Table btnTable = new Table();
        btnTable.add(useBtn).height(18f);
        content.add(btnTable).padTop(3f).center();

        return content;
    }

    private Table buildQuestContent() {
        Table content = new Table();
        content.align(Align.top);

        Label titleLabel = new Label("Quest Log", panelTitleStyle);
        content.add(titleLabel).padBottom(5f).row();

        Table questBox = new Table();
        questBox.setBackground(questBgDrawable);
        questBox.pad(6f);

        String[] questInfo = viewModel.getActiveQuest();
        String questTitle = (questInfo != null && !questInfo[0].isEmpty()) ? questInfo[0] : "No Active Quest";
        String questObjective = (questInfo != null && !questInfo[1].isEmpty()) ? questInfo[1] : "No quest accepted yet.";

        Label qTitle = new Label(questTitle, panelTitleStyle);
        Label qObjective = new Label(questObjective, panelBodyStyle);
        qObjective.setWrap(true);

        questBox.add(qTitle).left().row();
        questBox.add(qObjective).width(210f).left().padTop(2f);

        content.add(questBox).width(230f).row();
        return content;
    }

    private Table buildMapContent() {
        Table content = new Table();
        content.align(Align.center);
        Label label = new Label("Map (Locked)", mapBodyStyle);
        content.add(label);
        return content;
    }

    private void updateWeaponLabel(String weaponName) {
        if (weaponLabel != null) {
            weaponLabel.setText(formatHudWeaponName(weaponName));
        }
    }

    private static String formatHudWeaponName(String weaponName) {
        if (weaponName == null || weaponName.isBlank()) {
            return "Fist";
        }
        for (Weapon weapon : Weapon.values()) {
            if (weapon.displayName.equals(weaponName) || weapon.name().equalsIgnoreCase(weaponName)) {
                return switch (weapon) {
                    case FIST -> "Fist";
                    case SWORD -> "Sword";
                    case RUSTY_SWORD -> "Rusty Sword";
                    case BOW -> "Bow";
                    case MAGIC_WAND -> "Magic Wand";
                };
            }
        }
        return weaponName;
    }

    // ── Coordinate helper ─────────────────────────────────────────────────────

    private Vector2 toStageCoords(Vector2 gamePosition) {
        Vector2 resultPosition = viewModel.toScreenCoords(gamePosition);
        stage.getViewport().unproject(resultPosition);
        resultPosition.y = stage.getViewport().getWorldHeight() - resultPosition.y;
        return resultPosition;
    }

    // ── Floating text ─────────────────────────────────────────────────────────

    private void showDamage(Map.Entry<Vector2, Integer> damAndPos) {
        final Vector2 position = damAndPos.getKey();
        int damage = damAndPos.getValue();

        TextraLabel textraLabel = new TypingLabel("[%75]{JUMP=2.0;0.5;0.9}{RAINBOW}" + damage, skin, "small");
        stage.addActor(textraLabel);

        textraLabel.addAction(
            Actions.parallel(
                Actions.sequence(Actions.delay(1.25f), Actions.removeActor()),
                Actions.forever(Actions.run(() -> {
                    Vector2 stageCoords = toStageCoords(position);
                    textraLabel.setPosition(stageCoords.x, stageCoords.y);
                }))
            )
        );
    }

    private void showFloatingText(Map.Entry<Vector2, String> textAndPos) {
        if (disposed || noticeBanner == null || noticeLabel == null) {
            return;
        }
        if (textAndPos == null || textAndPos.getValue() == null || textAndPos.getValue().isBlank()) {
            hideNoticeBanner();
            return;
        }

        String raw = textAndPos.getValue().trim();
        Color inkColor = NOTICE_DEFAULT_COLOR;
        String clean = raw;
        if (clean.startsWith("[")) {
            int close = clean.indexOf(']');
            if (close > 1) {
                String tag = clean.substring(1, close).toUpperCase(java.util.Locale.ROOT);
                inkColor = colorForNoticeTag(tag);
                clean = clean.substring(close + 1);
            }
        }
        if (clean.endsWith("[]")) {
            clean = clean.substring(0, clean.length() - 2);
        }
        clean = clean.trim();
        if (clean.isEmpty()) {
            hideNoticeBanner();
            return;
        }

        float stageW = stage != null ? stage.getViewport().getWorldWidth() : 320f;
        float stageH = stage != null ? stage.getViewport().getWorldHeight() : 180f;
        float padX = noticeBanner.getPadLeft() + noticeBanner.getPadRight();
        float maxTextW = Math.max(80f, stageW - (NOTICE_SIDE_MARGIN * 2f) - padX);

        noticeLayout.setText(noticeTextStyle.font, clean);
        float targetTextW = Math.min(maxTextW, (float) Math.ceil(noticeLayout.width) + 2f);
        noticeLayout.setText(noticeTextStyle.font, clean, Color.WHITE, targetTextW, Align.center, true);
        float measuredW = Math.min(maxTextW, Math.max(24f, (float) Math.ceil(noticeLayout.width) + 2f));
        float measuredH = Math.max(noticeTextStyle.font.getLineHeight(), (float) Math.ceil(noticeLayout.height) + 1f);

        noticeLabel.setText(clean);
        noticeLabel.setColor(inkColor);
        noticeLabel.setWidth(measuredW);
        noticeLabel.invalidateHierarchy();
        noticeLabelCell.width(measuredW).height(measuredH);
        noticeBanner.invalidateHierarchy();
        noticeBanner.pack();

        float bannerW = Math.min(stageW - NOTICE_SIDE_MARGIN * 2f, noticeBanner.getWidth());
        float bannerH = noticeBanner.getHeight();
        noticeBanner.setSize(bannerW, bannerH);
        float bx = Math.round((stageW - bannerW) * 0.5f);
        float by = Math.round(Math.max(NOTICE_TOP_MARGIN, stageH - bannerH - NOTICE_TOP_MARGIN));
        noticeBanner.setPosition(bx, by);

        if (stage != null && noticeBanner.getParent() == null) {
            stage.addActor(noticeBanner);
        }
        if (dialogueBox != null && dialogueBox.getParent() != null) {
            dialogueBox.toFront();
        }
        if (menuContainer != null && menuContainer.isVisible()) {
            menuContainer.toFront();
        }

        noticeActive = true;
        noticeBanner.clearActions();
        noticeBanner.addAction(Actions.sequence(
            Actions.delay(NOTICE_DURATION),
            Actions.run(this::hideNoticeBanner)
        ));
        updateHudVisibility();
    }

    private void hideNoticeBanner() {
        noticeActive = false;
        if (noticeBanner != null) {
            noticeBanner.clearActions();
            noticeBanner.setVisible(false);
        }
    }

    private static Color colorForNoticeTag(String tag) {
        return switch (tag) {
            case "RED" -> NOTICE_RED_COLOR;
            case "YELLOW", "GOLD", "RAINBOW" -> NOTICE_GOLD_COLOR;
            case "GREEN" -> NOTICE_GREEN_COLOR;
            case "CYAN" -> NOTICE_CYAN_COLOR;
            case "LIGHT_GRAY" -> NOTICE_SILVER_COLOR;
            default -> NOTICE_DEFAULT_COLOR;
        };
    }

    // ── Scarecrow puzzle labels ───────────────────────────────────────────────

    public void clearScarecrowLabels() {
        for (int i = 1; i <= 3; i++) {
            if (scarecrowLabels[i] != null) {
                scarecrowLabels[i].remove();
                scarecrowLabels[i] = null;
            }
        }
    }

    public void setupScarecrowLabels(Engine engine) {
        clearScarecrowLabels();
        if (disposed || engine == null) return;

        ImmutableArray<Entity> scarecrows = engine.getEntitiesFor(
            Family.all(ScarecrowComponent.class, Transform.class).get()
        );
        for (Entity sc : scarecrows) {
            final ScarecrowComponent scComp = ScarecrowComponent.MAPPER.get(sc);
            if (scComp != null) {
                int index = scComp.getIndex();
                if (index < 1 || index > 3) continue;
                int target = index;
                int current = ScarecrowPuzzleManager.INSTANCE.getHits(index);

                final Label label = new Label(current + "/" + target, skin, "small");
                label.setColor(Color.YELLOW);
                stage.addActor(label);
                scarecrowLabels[index] = label;
                scComp.setLabel(label);

                label.addAction(Actions.forever(
                    Actions.run(() -> {
                        Transform transform = Transform.MAPPER.get(sc);
                        if (transform != null) {
                            Vector2 pos = transform.getPosition();
                            Vector2 size = transform.getSize();
                            Vector2 stageCoords = toStageCoords(new Vector2(pos.x + size.x * 0.5f, pos.y + size.y + 0.2f));
                            label.setPosition(stageCoords.x - label.getPrefWidth() * 0.5f, stageCoords.y);
                        }
                    })
                ));
            }
        }
    }

    /** Dispose all private textures, facesets, overlays, and dialogue box cleanly. */
    @Override
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        clearScarecrowLabels();
        if (stage != null) {
            stage.removeListener(this);
        }
        remove();
        if (menuContainer != null) {
            menuContainer.clear();
            menuContainer.remove();
            menuContainer = null;
        }
        hideNoticeBanner();
        if (noticeBanner != null) {
            noticeBanner.clear();
            noticeBanner.remove();
            noticeBanner = null;
        }
        noticeLabel = null;
        noticeLabelCell = null;
        noticeTextStyle = null;
        if (dialogueBox != null) {
            dialogueBox.remove();
            dialogueBox.dispose();
        }
        for (Texture tex : facesetCache.values()) {
            if (tex != null) tex.dispose();
        }
        facesetCache.clear();
        if (questBgTexture != null) {
            questBgTexture.dispose();
            questBgTexture = null;
        }
        questBgDrawable = null;
        tabActiveDrawable = null;
        tabInactiveDrawable = null;
        countBadgeDrawable = null;
        panelTitleStyle = null;
        panelBodyStyle = null;
        mapBodyStyle = null;
        bottomLeft = null;
        if (slotTexture != null) {
            slotTexture.dispose();
            slotTexture = null;
        }
        slotDrawable = null;
    }
}
