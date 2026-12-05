package entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PlayerBulletRegressionTest {

    @Test
    void standardShipFiresTheExpectedBulletAndHonorsItsCooldown()
            throws Exception {
        Ship ship = new Ship(100, 200, ShipType.STANDARD);
        Set<Bullet> bullets = new HashSet<>();

        assertEquals(1, ship.shoot(bullets));
        assertEquals(1, bullets.size());
        Bullet first = bullets.iterator().next();
        assertEquals(ship.getPositionX() + ship.getWidth() / 2
                        - first.getWidth() / 2,
                first.getPositionX());
        assertEquals(ship.getPositionY(), first.getPositionY());
        assertEquals(-6, first.getSpeed());
        assertEquals(Bullet.Owner.PLAYER, first.getOwner());

        assertEquals(0, ship.shoot(bullets),
                "A second shot is blocked during the standard cooldown");
        assertEquals(1, bullets.size());

        Field lastShotTime = Ship.class.getDeclaredField("lastShotTime");
        lastShotTime.setAccessible(true);
        int interval = ship.getShootingInterval();
        lastShotTime.setLong(ship, System.currentTimeMillis() - interval + 100);
        assertEquals(0, ship.shoot(bullets),
                "The cooldown remains active just before its boundary");

        lastShotTime.setLong(ship, System.currentTimeMillis() - interval - 100);
        assertEquals(1, ship.shoot(bullets),
                "Firing resumes after the cooldown expires");
        assertEquals(2, bullets.size());
    }
}
