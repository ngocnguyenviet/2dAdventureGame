package io.github.com.group31.ui.model;

import com.badlogic.gdx.Gdx;
import io.github.com.group31.GdxGame;
import io.github.com.group31.save.SaveService;
import io.github.com.group31.screen.GameScreen;
import io.github.com.group31.screen.MenuScreen;

public class GameOverViewModel extends ViewModel {

    public GameOverViewModel(GdxGame game) {
        super(game);
    }

    public void retry() {
        SaveService saveService = game.getSaveService();
        if (saveService != null) {
            SaveService.LoadResult result = saveService.loadResult();
            if (result.getStatus() == SaveService.LoadStatus.IO_ERROR) {
                game.setMenuStatusMessage("Cannot read save.json (I/O error). Fix file access and retry Continue.");
                game.setScreen(MenuScreen.class);
                return;
            }
            if (result.getStatus() == SaveService.LoadStatus.MALFORMED) {
                game.setMenuStatusMessage("save.json is damaged. Repair it or select New Game (a backup copy will be kept).");
                game.setScreen(MenuScreen.class);
                return;
            }
        }
        game.clearNewGameRequest();
        game.setScreen(GameScreen.class);
    }

    public void backToMenu() {
        game.setScreen(MenuScreen.class);
    }

    public void quitGame() {
        Gdx.app.exit();
    }
}
