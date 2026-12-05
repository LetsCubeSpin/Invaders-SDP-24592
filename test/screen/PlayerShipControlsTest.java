package screen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import engine.ControlsConfig;
import engine.InputManager;
import entity.PlayerStatus;
import entity.Ship;
import entity.ShipType;
import java.awt.event.KeyEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class PlayerShipControlsTest {

    @Test
    void simultaneousLeftAndRightAtLeftEdgeKeepsTheLegacyRightwardStep()
            throws Exception {
        Method getInstance = InputManager.class.getDeclaredMethod("getInstance");
        getInstance.setAccessible(true);
        InputManager input = (InputManager) getInstance.invoke(null);
        Field keysField = InputManager.class.getDeclaredField("keys");
        keysField.setAccessible(true);
        boolean[] keys = (boolean[]) keysField.get(null);
        int leftKey = ControlsConfig.getPlayerKey(0, ControlsConfig.LEFT);
        int rightKey = ControlsConfig.getPlayerKey(0, ControlsConfig.RIGHT);
        boolean oldLeft = keys[leftKey];
        boolean oldRight = keys[rightKey];

        Ship ship = new Ship(1, 100, ShipType.STANDARD);
        PlayerSlot player = new PlayerSlot(0, ship,
                new PlayerStatus(3, ShipType.STANDARD.getMaxLives()));
        PlayerShipControls controls = new PlayerShipControls(input,
                new ArrayList<>(List.of(player)), new HashSet<>(), 448,
                ignored -> { });
        try {
            keys[leftKey] = true;
            keys[rightKey] = true;

            controls.updatePlayer(player);

            assertEquals(3, ship.getPositionX());
        } finally {
            keys[leftKey] = oldLeft;
            keys[rightKey] = oldRight;
        }
    }
}
