package io.github.com.group31.screen;

import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Scaling;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import io.github.com.group31.GdxGame;
import io.github.com.group31.asset.MusicAsset;
import io.github.com.group31.asset.SkinAsset;
import io.github.com.group31.asset.TextureAsset;
import io.github.com.group31.input.KeyboardController;
import io.github.com.group31.input.UiControllerState;
import io.github.com.group31.ui.model.MenuViewModel;
import io.github.com.group31.ui.view.MenuView;

public class MenuScreen extends ScreenAdapter {

    private final GdxGame game;
    private final Stage stage;
    private final Skin skin;
    private final Viewport uiViewport;
    private final KeyboardController keyboardController;
    private final Image backgroundImage;

    public MenuScreen(GdxGame game) {
        this.game = game;
        this.uiViewport = new FitViewport(800f, 450f);
        this.stage = new Stage(uiViewport, game.getBatch());
        this.skin = game.getAssetService().get(SkinAsset.DEFAULT);
        this.keyboardController = new KeyboardController(UiControllerState.class, null, stage);

        Texture menuBackground = game.getAssetService().get(TextureAsset.MENU_BACKGROUND);
        this.backgroundImage = new Image(menuBackground);
        this.backgroundImage.setScaling(Scaling.fill);
        this.backgroundImage.setAlign(Align.center);
        this.backgroundImage.setTouchable(Touchable.disabled);
        this.backgroundImage.setFillParent(true);
    }

    @Override
    public void resize(int width, int height) {
        uiViewport.update(width, height, true);
    }

    @Override
    public void show() {
        this.keyboardController.reset();
        this.game.setInputProcessors(stage, keyboardController);

        this.stage.addActor(this.backgroundImage);
        this.stage.addActor(new MenuView(stage, skin, new MenuViewModel(game)));
        this.game.getAudioService().playMusic(MusicAsset.MENU);
    }

    @Override
    public void hide() {
        this.keyboardController.reset();
        this.stage.clear();
    }

    @Override
    public void pause() {
        super.pause();
        this.keyboardController.reset();
    }

    @Override
    public void render(float delta) {
        uiViewport.apply();
        stage.getBatch().setColor(Color.WHITE);
        stage.act(delta);
        stage.draw();
    }

    @Override
    public void dispose() {
        stage.dispose();
    }
}
