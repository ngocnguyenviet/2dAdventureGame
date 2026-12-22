package io.github.com.group31.ui.view;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Stack;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Disposable;
import com.github.tommyettinger.textra.Styles;
import com.github.tommyettinger.textra.TypingLabel;

/**
 * Hộp thoại NPC dùng DialogBoxFaceset.png (Ninja Adventure Pack) làm nền 9-patch.
 * Layout: [Faceset 38×38] | [Tên NPC / Nội dung thoại]
 *
 * BUG FIX: TypingLabel.setWrap(true) yêu cầu cell có width xác định TRƯỚC khi layout.
 * Giải pháp: thêm TypingLabel trực tiếp vào right column với width=0 grow,
 * và gọi invalidateHierarchy() sau khi add để buộc Table tính lại layout.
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

    // Kích thước slot faceset trong hộp thoại (pixel UI)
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

        // ── Nền 9-patch từ DialogBoxFaceset.png ───────────────────────────
        dialogBgTexture = new Texture(Gdx.files.internal("ui/DialogBoxFaceset.png"));
        dialogBgTexture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);

        NinePatch patch = new NinePatch(
            new TextureRegion(dialogBgTexture),
            PATCH_LEFT, PATCH_RIGHT, PATCH_TOP, PATCH_BOTTOM
        );
        this.compactBgDrawable = new NinePatchDrawable(patch);
        this.expandedBgDrawable = expandedSpeechBg != null ? expandedSpeechBg : this.compactBgDrawable;
        setBackground(this.compactBgDrawable);

        // Do not use outer pad because we want the faceset frame anchored flush to bottom-left
        pad(0);

        // ── Cột trái: khung portrait cố định 48x49 + ảnh faceset 38x38 ────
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

        // ── Cột phải: table chứa tên + text ───────────────────────────────
        // Pale interior of DialogBoxFaceset.png (300x58) begins at y=14px from top and ends at y=51px.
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

        // Tên NPC
        nameLabel = new Label("", nameStyle);
        rightCol.add(nameLabel).left().padBottom(NAME_PAD_BOTTOM).row();

        // Placeholder cho TypingLabel – sẽ được thêm vào trong show()
        dialogueLabel = new TypingLabel("", dialogueBodyStyle);
        dialogueLabel.setWrap(true);
        dialogueLabel.setAlignment(Align.topLeft);
        dialogueLabelCell = rightCol.add(dialogueLabel).width(TEXT_AREA_WIDTH).left().top();

        // ── Ghép layout chính ─────────────────────────────────────────────
        add(facesetContainer).width(FACESET_COL_WIDTH).fillY().bottom().left();
        add(rightCol).grow().left().top();

        // ── Kích thước mặc định (UI world 320x180) ────────────────────────
        setSize(BOX_WIDTH, COMPACT_HEIGHT);
        setPosition(BOX_X, BOX_Y);
    }

    /**
     * Hiển thị dialogue với faceset tùy chọn.
     *
     * @param npcName        Tên NPC.
     * @param text           Nội dung thoại.
     * @param facesetTexture Texture avatar NPC, hoặc null nếu không có.
     */
    public void show(String npcName, String text, Texture facesetTexture) {
        // Cập nhật tên
        nameLabel.setText(npcName);

        // Cập nhật avatar
        if (facesetTexture != null) {
            facesetImage.setDrawable(new TextureRegionDrawable(new TextureRegion(facesetTexture)));
            facesetImage.setVisible(true);
        } else {
            facesetImage.setDrawable(null);
            facesetImage.setVisible(false);
        }

        // Tạo TypingLabel mới (để reset hiệu ứng gõ chữ từ đầu)
        dialogueLabel = new TypingLabel("{SPEED=0.5}" + text, dialogueBodyStyle);
        dialogueLabel.setWrap(true);
        dialogueLabel.setAlignment(Align.topLeft);

        // Measure full wrapped text height at the exact text column width before typing begins
        dialogueLabel.setWidth(TEXT_AREA_WIDTH);
        dialogueLabel.getWorkingLayout().setTargetWidth(TEXT_AREA_WIDTH);
        dialogueLabel.getFont().regenerateLayout(dialogueLabel.getWorkingLayout());
        float wrappedTextHeight = dialogueLabel.getWorkingLayout().getHeight();

        // Cập nhật cell với label mới
        dialogueLabelCell.setActor(dialogueLabel);

        // Grow upward only when full wrapped content exceeds compact 58px panel
        float nameHeight = nameLabel.getPrefHeight();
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

        // Buộc Table recompute layout ngay với kích thước mới
        invalidateHierarchy();
        validate();
    }

    /** Overload không cần faceset. */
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
