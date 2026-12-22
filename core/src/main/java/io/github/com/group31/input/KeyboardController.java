package io.github.com.group31.input;

import com.badlogic.ashley.core.Engine;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.GdxRuntimeException;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public class KeyboardController extends InputAdapter {
    private static final byte KEY_UP = 0;
    private static final byte KEY_ACTIVE = 1;
    private static final byte KEY_STALE = 2;

    private static final Command[] COMMANDS = Command.values();
    private static final Command[] DIRECTIONAL_COMMANDS = {
        Command.UP, Command.DOWN, Command.LEFT, Command.RIGHT
    };
    private static final int[] DIRECTIONAL_KEYS = {
        Input.Keys.W, Input.Keys.UP,
        Input.Keys.S, Input.Keys.DOWN,
        Input.Keys.A, Input.Keys.LEFT,
        Input.Keys.D, Input.Keys.RIGHT
    };
    private static final Command[] KEY_TO_COMMAND = new Command[Input.Keys.MAX_KEYCODE + 1];

    static {
        KEY_TO_COMMAND[Input.Keys.W] = Command.UP;
        KEY_TO_COMMAND[Input.Keys.UP] = Command.UP;
        KEY_TO_COMMAND[Input.Keys.S] = Command.DOWN;
        KEY_TO_COMMAND[Input.Keys.DOWN] = Command.DOWN;
        KEY_TO_COMMAND[Input.Keys.A] = Command.LEFT;
        KEY_TO_COMMAND[Input.Keys.LEFT] = Command.LEFT;
        KEY_TO_COMMAND[Input.Keys.D] = Command.RIGHT;
        KEY_TO_COMMAND[Input.Keys.RIGHT] = Command.RIGHT;
        KEY_TO_COMMAND[Input.Keys.SPACE] = Command.SELECT;
        KEY_TO_COMMAND[Input.Keys.ESCAPE] = Command.CANCEL;
        KEY_TO_COMMAND[Input.Keys.H] = Command.USE_ITEM;
        KEY_TO_COMMAND[Input.Keys.E] = Command.INTERACT;
        KEY_TO_COMMAND[Input.Keys.SHIFT_LEFT] = Command.DASH;
        KEY_TO_COMMAND[Input.Keys.V] = Command.SWITCH_WEAPON;
        KEY_TO_COMMAND[Input.Keys.TAB] = Command.TOGGLE_MENU;
        KEY_TO_COMMAND[Input.Keys.I] = Command.OPEN_INVENTORY;
        KEY_TO_COMMAND[Input.Keys.Q] = Command.OPEN_QUEST;
    }

    private final byte[] keyState;
    private final int[] commandPressCount;
    private final Map<Class<? extends ControllerState>, ControllerState> stateCache;
    private ControllerState activeState;

    public KeyboardController(Class<? extends ControllerState> initialState,
                              Engine engine,
                              Stage stage) {
        this.keyState = new byte[Input.Keys.MAX_KEYCODE + 1];
        this.commandPressCount = new int[COMMANDS.length];
        this.stateCache = new HashMap<>();
        this.activeState = null;

        this.stateCache.put(IdleControllerState.class, new IdleControllerState());
        if (engine != null) {
            this.stateCache.put(GameControllerState.class, new GameControllerState(engine));
        }
        if (stage != null) {
            this.stateCache.put(UiControllerState.class, new UiControllerState(stage));
        }
        setActiveState(initialState);
    }

    public void setActiveState(Class<? extends ControllerState> stateClass) {
        ControllerState state = stateCache.get(stateClass);
        if (state == null) {
            throw new GdxRuntimeException("State " + stateClass.getSimpleName() + " not found in cache");
        }

        reset();
        this.activeState = state;
    }

    public void reset() {
        Arrays.fill(this.keyState, KEY_UP);
        for (Command command : COMMANDS) {
            int ordinal = command.ordinal();
            if (this.activeState != null && this.commandPressCount[ordinal] > 0) {
                this.activeState.keyUp(command);
            }
            this.commandPressCount[ordinal] = 0;
        }
    }

    /**
     * Marks currently held directional keys as stale across modal boundaries so
     * fresh alias presses work immediately while stale releases cannot cancel them
     * and stale holds cannot auto-resume locomotion.
     */
    public void clearDirectionalKeys() {
        for (int keycode : DIRECTIONAL_KEYS) {
            if (this.keyState[keycode] == KEY_ACTIVE) {
                this.keyState[keycode] = KEY_STALE;
            }
        }
        for (Command command : DIRECTIONAL_COMMANDS) {
            int ordinal = command.ordinal();
            if (this.commandPressCount[ordinal] > 0) {
                this.commandPressCount[ordinal] = 0;
                if (this.activeState != null) {
                    this.activeState.keyUp(command);
                }
            }
        }
    }

    @Override
    public boolean keyDown(int keycode) {
        if (keycode < 0 || keycode >= KEY_TO_COMMAND.length) return false;
        Command command = KEY_TO_COMMAND[keycode];
        if (command == null) return false;

        if (this.keyState[keycode] != KEY_UP) {
            return true;
        }

        this.keyState[keycode] = KEY_ACTIVE;
        int ordinal = command.ordinal();
        int prevCount = this.commandPressCount[ordinal];
        this.commandPressCount[ordinal] = prevCount + 1;
        if (prevCount == 0 && this.activeState != null) {
            this.activeState.keyDown(command);
        }
        return true;
    }

    @Override
    public boolean keyUp(int keycode) {
        if (keycode < 0 || keycode >= KEY_TO_COMMAND.length) return false;
        Command command = KEY_TO_COMMAND[keycode];
        if (command == null) return false;

        byte state = this.keyState[keycode];
        if (state == KEY_UP) return false;

        this.keyState[keycode] = KEY_UP;
        if (state == KEY_STALE) {
            return true;
        }

        int ordinal = command.ordinal();
        int newCount = this.commandPressCount[ordinal] - 1;
        if (newCount <= 0) {
            this.commandPressCount[ordinal] = 0;
            if (this.activeState != null) {
                this.activeState.keyUp(command);
            }
        } else {
            this.commandPressCount[ordinal] = newCount;
        }
        return true;
    }

    public boolean isCommandPressed(Command command) {
        return command != null && this.commandPressCount[command.ordinal()] > 0;
    }
}
