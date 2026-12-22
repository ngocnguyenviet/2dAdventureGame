package io.github.com.group31.component;

import com.badlogic.ashley.core.Component;
import com.badlogic.ashley.core.ComponentMapper;
import io.github.com.group31.input.Command;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class Controller implements Component {
    public static final ComponentMapper<Controller> MAPPER = ComponentMapper.getFor(Controller.class);
    private static final int COMMAND_COUNT = Command.values().length;

    private final List<Command> pressedCommands;
    private final boolean[] heldCommands;

    public Controller() {
        this.pressedCommands = new ArrayList<>();
        this.heldCommands = new boolean[COMMAND_COUNT];
    }

    public List<Command> getPressedCommands() {
        return pressedCommands;
    }

    public void pressCommand(Command command) {
        this.heldCommands[command.ordinal()] = true;
        this.pressedCommands.add(command);
    }

    public void releaseCommand(Command command) {
        this.heldCommands[command.ordinal()] = false;
    }

    public boolean isHeld(Command command) {
        return this.heldCommands[command.ordinal()];
    }

    public void clearHeldCommands() {
        Arrays.fill(this.heldCommands, false);
    }

    public void clearPressedCommands() {
        this.pressedCommands.clear();
    }

    public void clearAll() {
        clearHeldCommands();
        clearPressedCommands();
    }
}
