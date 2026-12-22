package io.github.com.group31.ui.model;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.TimeUtils;
import io.github.com.group31.GdxGame;
import io.github.com.group31.asset.SoundAsset;
import io.github.com.group31.audio.AudioService;
import io.github.com.group31.save.SaveService;
import io.github.com.group31.screen.GameScreen;

public class MenuViewModel extends ViewModel {
    public static final String STATUS_MESSAGE = "statusMessage";

    private final AudioService audioService;
    private long lastSndPlayTime;
    private String statusMessage;

    public MenuViewModel(GdxGame game) {
        super(game);
        this.audioService = game.getAudioService();
        this.lastSndPlayTime = 0L;
        this.statusMessage = game.consumeMenuStatusMessage();
    }

    public float getMusicVolume() {
        return audioService.getMusicVolume();
    }

    public void setMusicVolume(float volume) {
        this.audioService.setMusicVolume(volume);
    }

    public float getSoundVolume() {
        return audioService.getSoundVolume();
    }

    public void setSoundVolume(float soundVolume) {
        this.audioService.setSoundVolume(soundVolume);
        if (TimeUtils.timeSinceMillis(lastSndPlayTime) > 500L) {
            this.lastSndPlayTime = TimeUtils.millis();
            this.audioService.playSound(SoundAsset.SWORD_HIT);
        }
    }

    public String getStatusMessage() {
        return statusMessage;
    }

    public void setStatusMessage(String message) {
        String next = message != null ? message : "";
        String prev = this.statusMessage;
        this.statusMessage = next;
        this.propertyChangeSupport.firePropertyChange(STATUS_MESSAGE, prev, next);
    }

    public void startGame() {
        SaveService saveService = game.getSaveService();
        if (saveService != null && !saveService.clearSave()) {
            setStatusMessage("Cannot reset save.json (file/directory access error). Fix permissions or remove it, then retry New Game.");
            return;
        }
        setStatusMessage("");
        game.requestNewGame();
        game.setScreen(GameScreen.class);
    }

    public boolean hasSaveFile() {
        return game.getSaveService() != null && game.getSaveService().hasSaveFile();
    }

    public void continueGame() {
        SaveService saveService = game.getSaveService();
        if (saveService != null) {
            SaveService.LoadResult result = saveService.loadResult();
            if (result.getStatus() == SaveService.LoadStatus.IO_ERROR) {
                setStatusMessage("Cannot read save.json (I/O error). Fix file access and retry Continue.");
                return;
            }
            if (result.getStatus() == SaveService.LoadStatus.MALFORMED) {
                setStatusMessage("save.json is damaged. Repair it or select New Game (a backup copy will be kept).");
                return;
            }
            if (result.getStatus() == SaveService.LoadStatus.MISSING) {
                setStatusMessage("save.json was not found. Select New Game to start fresh.");
                return;
            }
        }
        setStatusMessage("");
        game.clearNewGameRequest();
        game.setScreen(GameScreen.class);
    }

    public void quitGame() {
        Gdx.app.exit();
    }
}
