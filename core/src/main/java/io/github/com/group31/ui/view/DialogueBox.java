package io.github.com.group31.ui.view;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Stack;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Disposable;
import com.github.tommyettinger.textra.Styles;
import com.github.tommyettinger.textra.TypingLabel;

/**
 * Adaptive NPC dialogue box using DialogBoxFaceset.png as a compact 9-patch frame
 * and expanding upward onto a clean speech panel when longer lines require more height.
 * Preserves bottom-left faceset portrait framing and high-contrast dark ink typography.
 */
public class DialogueBox extends Table implements Disposable {

    // Virtual layout dimensions (320x180 UI viewport)
    private static final float BOX_X = 10f;
    private static final float BOX_Y = 4f;
    private static final float BOX_WIDTH = 300f;
    private static final float COMPACT_HEIGHT = 58f;
    private static final float MAX_BOX_HEIGHT = 172f;

    // DialogBoxFaceset.png = 300x58 px: portrait steel frame at (0, 9, 48, 49) top-down
    private static final int   PATCH_LEFT   = 6;
    private static final int   PATCH_RIGHT  = 6;
    private static final int   PATCH_TOP    = 15;
    private static final int   PATCH_BOTTOM = 8;

    private static final float FACESET_COL_WIDTH = 50f;
    private static final float FACESET_FRAME_X = 0f;
    private static final int   FACESET_FRAME_Y = 9;
    private static final int   FACESET_FRAME_W = 48;
    private static final int   FACESET_FRAME_H = 49;

    // Faceset slot dimensions (UI pixels)
    private static final float FACESET_W = 38f;
    private static final float FACESET_H = 38f;

    // Pale interior margins
    private static final float RIGHT_PAD_LEFT = 6f;
    private static final float RIGHT_PAD_RIGHT = 8f;
    private static final float COMPACT_PAD_TOP = 15f;
    private static final float COMPACT_PAD_BOTTOM = 7f;
    private static final float EXPANDED_PAD_TOP = 8f;
    private static final float EXPANDED_PAD_BOTTOM = 8f;
    private static final float NAME_PAD_BOTTOM = 1f;
    private static final float TEXT_AREA_WIDTH = BOX_WIDTH - FACESET_COL_WIDTH - RIGHT_PAD_LEFT - RIGHT_PAD_RIGHT;

    // Dark high-contrast ink colors for the pale (#f2eaf1) dialogue panel
    private static final Color NAME_INK_COLOR = new Color(0.45f, 0.18f, 0.05f, 1f);
    private static final Color BODY_INK_COLOR = new Color(0.16f, 0.12f, 0.10f, 1f);

    private final Skin skin;
    private final Texture dialogBgTexture;
    private final Drawable compactBgDrawable;
    private final Drawable expandedBgDrawable;
    private final Styles.LabelStyle dialogueBodyStyle;
    private boolean disposed = false;

    private final Image    portraitFrameImage;
    private final Image    facesetImage;
    private final Table    rightCol;
    private final Label    nameLabel;
    private Cell<TypingLabel> dialogueLabelCell;
    private TypingLabel    dialogueLabel;

    public DialogueBox(Skin skin) {
        this(skin, null);
    }

    public DialogueBox(Skin skin, Drawable expandedSpeechBg) {
        super(skin);
        this.skin = skin;

        dialogBgTexture = new Texture(Gdx.files.internal("ui/DialogBoxFaceset.png"));
        dialogBgTexture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);

        NinePatch patch = new NinePatch(
            new TextureRegion(dialogBgTexture),
            PATCH_LEFT, PATCH_RIGHT, PATCH_TOP, PATCH_BOTTOM
        );
        this.compactBgDrawable = new NinePatchDrawable(patch);
        this.expandedBgDrawable = expandedSpeechBg != null ? expandedSpeechBg : this.compactBgDrawable;
        setBackground(this.compactBgDrawable);

        pad(0);

        // Left column: fixed 48x49 portrait frame + 38x38 faceset image
        TextureRegion portraitFrameRegion = new TextureRegion(
            dialogBgTexture, (int) FACESET_FRAME_X, FACESET_FRAME_Y, FACESET_FRAME_W, FACESET_FRAME_H
        );
        portraitFrameImage = new Image(new TextureRegionDrawable(portraitFrameRegion));
        portraitFrameImage.setVisible(false);

        facesetImage = new Image();
        facesetImage.setScaling(com.badlogic.gdx.utils.Scaling.stretch);

        Table facesetOverlay = new Table();
        facesetOverlay.add(facesetImage).size(FACESET_W, FACESET_H).center();

        Stack facesetStack = new Stack();
        facesetStack.add(portraitFrameImage);
        facesetStack.add(facesetOverlay);

        Table facesetContainer = new Table();
        facesetContainer.align(Align.bottomLeft);
        facesetContainer.add(facesetStack).size(FACESET_FRAME_W, FACESET_FRAME_H).bottom().left();

        // Right column: speaker name + wrapped typing text
        rightCol = new Table();
        rightCol.align(Align.topLeft);
        rightCol.pad(COMPACT_PAD_TOP, RIGHT_PAD_LEFT, COMPACT_PAD_BOTTOM, RIGHT_PAD_RIGHT);

        // Local style copies keep shared skin colors/fonts untouched.
        Label.LabelStyle nameStyle = new Label.LabelStyle(skin.get("small", Label.LabelStyle.class));
        nameStyle.fontColor = new Color(NAME_INK_COLOR);

        Styles.LabelStyle baseTinyTextra = skin.optional("tiny", Styles.LabelStyle.class);
        if (baseTinyTextra != null) {
            dialogueBodyStyle = new Styles.LabelStyle(baseTinyTextra);
        } else {
            dialogueBodyStyle = new Styles.LabelStyle(skin.get("tiny", Label.LabelStyle.class));
        }
        dialogueBodyStyle.fontColor = new Color(BODY_INK_COLOR);

        nameLabel = new Label("", nameStyle);
        rightCol.add(nameLabel).left().padBottom(NAME_PAD_BOTTOM).row();

        dialogueLabel = new TypingLabel("", dialogueBodyStyle);
        dialogueLabel.setWrap(true);
        dialogueLabel.setAlignment(Align.topLeft);
        dialogueLabelCell = rightCol.add(dialogueLabel).width(TEXT_AREA_WIDTH).left().top();

        add(facesetContainer).width(FACESET_COL_WIDTH).fillY().bottom().left();
        add(rightCol).grow().left().top();

        setSize(BOX_WIDTH, COMPACT_HEIGHT);
        setPosition(BOX_X, BOX_Y);
    }

    /**
     * Show dialogue with optional NPC faceset texture.
     */
    public void show(String npcName, String text, Texture facesetTexture) {
        String safeName = npcName != null ? npcName : "";
        String safeText = text != null ? text : "";

        nameLabel.setFontScale(1f);
        nameLabel.setText(safeName);
        if (safeName.isBlank()) {
            nameLabel.setVisible(false);
        } else {
            nameLabel.setVisible(true);
            float prefWidth = nameLabel.getPrefWidth();
            if (prefWidth > TEXT_AREA_WIDTH) {
                nameLabel.setFontScale(TEXT_AREA_WIDTH / prefWidth);
            }
        }

        if (facesetTexture != null) {
            facesetImage.setDrawable(new TextureRegionDrawable(new TextureRegion(facesetTexture)));
            facesetImage.setVisible(true);
        } else {
            facesetImage.setDrawable(null);
            facesetImage.setVisible(false);
        }

        dialogueLabel = new TypingLabel("{SPEED=0.5}" + safeText, dialogueBodyStyle);
        dialogueLabel.setWrap(true);
        dialogueLabel.setAlignment(Align.topLeft);

        // Measure full wrapped text height at the exact text column width before typing begins
        dialogueLabel.setWidth(TEXT_AREA_WIDTH);
        dialogueLabel.getWorkingLayout().setTargetWidth(TEXT_AREA_WIDTH);
        dialogueLabel.getFont().regenerateLayout(dialogueLabel.getWorkingLayout());
        float wrappedTextHeight = dialogueLabel.getWorkingLayout().getHeight();

        dialogueLabelCell.setActor(dialogueLabel);

        // Grow upward only when full wrapped content exceeds compact 58px panel
        float nameHeight = safeName.isBlank() ? 0f : nameLabel.getPrefHeight();
        float compactNeeded = COMPACT_PAD_TOP + nameHeight + NAME_PAD_BOTTOM + wrappedTextHeight + COMPACT_PAD_BOTTOM;
        boolean expanded = compactNeeded > COMPACT_HEIGHT;

        float targetHeight;
        if (!expanded) {
            targetHeight = COMPACT_HEIGHT;
            setBackground(compactBgDrawable);
            portraitFrameImage.setVisible(false);
            rightCol.pad(COMPACT_PAD_TOP, RIGHT_PAD_LEFT, COMPACT_PAD_BOTTOM, RIGHT_PAD_RIGHT);
        } else {
            float expandedNeeded = (float) Math.ceil(
                EXPANDED_PAD_TOP + nameHeight + NAME_PAD_BOTTOM + wrappedTextHeight + EXPANDED_PAD_BOTTOM
            );
            targetHeight = Math.min(MAX_BOX_HEIGHT, Math.max(COMPACT_HEIGHT, expandedNeeded));
            setBackground(expandedBgDrawable);
            portraitFrameImage.setVisible(expandedBgDrawable != compactBgDrawable);
            rightCol.pad(EXPANDED_PAD_TOP, RIGHT_PAD_LEFT, EXPANDED_PAD_BOTTOM, RIGHT_PAD_RIGHT);
        }

        // Anchor bottom-left at (BOX_X, BOX_Y) so taller panels expand upward
        setSize(BOX_WIDTH, targetHeight);
        setPosition(BOX_X, BOX_Y);

        invalidateHierarchy();
        validate();
    }

    /** Overload without faceset. */
    public void show(String npcName, String text) {
        show(npcName, text, null);
    }

    public TypingLabel getDialogueLabel() {
        return dialogueLabel;
    }

    public void skipToTheEnd() {
        if (dialogueLabel != null) {
            dialogueLabel.skipToTheEnd();
        }
    }

    @Override
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        setBackground((Drawable) null);
        portraitFrameImage.setDrawable(null);
        facesetImage.setDrawable(null);
        dialogBgTexture.dispose();
    }
}
