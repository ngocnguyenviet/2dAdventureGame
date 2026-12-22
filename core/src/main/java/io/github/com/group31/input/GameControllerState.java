package io.github.com.group31.input;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import io.github.com.group31.component.Controller;

public class GameControllerState implements ControllerState {

    private final ImmutableArray<Entity> controllerEntities;

    public GameControllerState(Engine engine) {
        this.controllerEntities = engine.getEntitiesFor(Family.all(Controller.class).get());
    }

    @Override
    public void keyDown(Command command) {
        for (int i = 0; i < controllerEntities.size(); i++) {
            Controller.MAPPER.get(controllerEntities.get(i)).pressCommand(command);
        }
    }

    @Override
    public void keyUp(Command command) {
        for (int i = 0; i < controllerEntities.size(); i++) {
            Controller.MAPPER.get(controllerEntities.get(i)).releaseCommand(command);
        }
    }
}
