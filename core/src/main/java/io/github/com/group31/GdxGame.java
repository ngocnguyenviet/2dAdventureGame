package io.github.com.group31;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Game;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.assets.loaders.resolvers.InternalFileHandleResolver;
import com.badlogic.gdx.graphics.FPSLogger;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.profiling.GLProfiler;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import io.github.com.group31.asset.AssetService;
import io.github.com.group31.audio.AudioService;
import io.github.com.group31.save.SaveService;
import io.github.com.group31.screen.LoadingScreen;

import java.util.HashMap;
import java.util.Map;

public class GdxGame extends Game {
    public static final float WORLD_HEIGHT = 9f;
    public static final float WORLD_WIDTH = 16f;
    public static final float UNIT_SCALE = 1f / 16f;

    private Batch batch;
    private AssetService assetService;
    private AudioService audioService;
    private SaveService saveService;
    private OrthographicCamera camera;
    private Viewport viewport;
    private GLProfiler glProfiler;
    private FPSLogger fpsLogger;
    private InputMultiplexer inputMultiplexer;

    public boolean debug = false;
    private boolean newGameRequested = false;
    private String menuStatusMessage = "";

    private final Map<Class<? extends Screen>, Screen> screenCache = new HashMap<>();

    @Override
    public void create() {
        Gdx.app.setLogLevel(Application.LOG_DEBUG);
        inputMultiplexer = new InputMultiplexer();
        Gdx.input.setInputProcessor(inputMultiplexer);

        batch = new SpriteBatch();
        assetService = new AssetService(new InternalFileHandleResolver());
        audioService = new AudioService(assetService);
        saveService = new SaveService();
        camera = new OrthographicCamera();
        viewport = new FitViewport(WORLD_WIDTH, WORLD_HEIGHT, camera);

        if (debug) {
            glProfiler = new GLProfiler(Gdx.graphics);
            glProfiler.enable();
            fpsLogger = new FPSLogger();
        }

        addScreen(new LoadingScreen(this));
        setScreen(LoadingScreen.class);
    }

    public void addScreen(Screen screen) {
        screenCache.put(screen.getClass(), screen);
    }

    public void setScreen(Class<? extends Screen> screenClass) {
        Screen screen = screenCache.get(screenClass);
        if (screen == null) {
            throw new GdxRuntimeException("Screen " + screenClass.getSimpleName() + " not found in cache");
        }
        super.setScreen(screen);
    }

    public void removeScreen(Screen screen) {
        screenCache.remove(screen.getClass());
    }

    /**
     * Renders the current screen with performance monitoring.
     */
    @Override
    public void render() {
        if (debug) {
            glProfiler.reset();
        }

        Gdx.gl.glClearColor(0, 0, 0, 1);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

        super.render();

        if (debug) {
            Gdx.graphics.setTitle("Mystic Tutorial - Draw Calls: " + glProfiler.getDrawCalls());
            fpsLogger.log();
        }
    }

    @Override
    public void resize(int width, int height) {
        viewport.update(width, height, true);
        super.resize(width, height);
    }

    /**
     * Cleans up all game resources and services.
     */
    @Override
    public void dispose() {
        // Ensure active screen's hide() runs on app close (e.g., saving living state in GameScreen).
        super.dispose();

        for (Screen screen : screenCache.values()) {
            screen.dispose();
        }
        screenCache.clear();

        if (batch != null) {
            batch.dispose();
        }
        if (assetService != null) {
            assetService.debugDiagnostics();
            assetService.dispose();
        }
    }

    public Batch getBatch() {
        return batch;
    }

    public AssetService getAssetService() {
        return assetService;
    }

    public OrthographicCamera getCamera() {
        return camera;
    }

    public Viewport getViewport() {
        return viewport;
    }

    public void setInputProcessors(InputProcessor... processors) {
        inputMultiplexer.clear();
        if (processors == null) return;

        for (InputProcessor processor : processors) {
            inputMultiplexer.addProcessor(processor);
        }
    }

    public AudioService getAudioService() {
        return audioService;
    }

    public SaveService getSaveService() {
        return saveService;
    }

    public void requestNewGame() {
        this.newGameRequested = true;
    }

    public void clearNewGameRequest() {
        this.newGameRequested = false;
    }

    public boolean consumeNewGameRequest() {
        boolean requested = this.newGameRequested;
        this.newGameRequested = false;
        return requested;
    }

    public void setMenuStatusMessage(String message) {
        this.menuStatusMessage = message != null ? message : "";
    }

    public String consumeMenuStatusMessage() {
        String msg = this.menuStatusMessage;
        this.menuStatusMessage = "";
        return msg;
    }
}
