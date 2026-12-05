package boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import entity.Boss;
import org.junit.jupiter.api.Test;

class BossPublicApiTest {

    @Test
    void removedBossListenerStopsReceivingEvents() {
        BossEventManager manager = new BossEventManager();
        BossEvent event = BossEvent.spawned(
                new Boss(10, 20, Boss.BossType.ARGUS));
        int[] received = {0};
        BossEventListener listener = ignored -> received[0]++;
        manager.addListener(listener);
        manager.publish(event);

        manager.removeListener(listener);
        manager.publish(event);

        assertEquals(1, received[0]);
    }

    @Test
    void bossEventRetainsItsPublicPayloadGetters() {
        Boss boss = new Boss(10, 20, Boss.BossType.NOX);
        boss.setState(Boss.State.ATTACKING);
        BossEvent damaged = BossEvent.damaged(boss, 25);
        assertEquals(BossEvent.Type.DAMAGED, damaged.getType());
        assertSame(Boss.BossType.NOX, damaged.getBossType());
        assertEquals(10 + Boss.WIDTH / 2, damaged.getPositionX());
        assertEquals(20 + Boss.HEIGHT / 2, damaged.getPositionY());
        assertEquals(boss.getCurrentHealth(), damaged.getCurrentHealth());
        assertEquals(boss.getMaxHealth(), damaged.getMaxHealth());
        assertEquals(boss.getPhase(), damaged.getPhase());
        assertSame(Boss.State.ATTACKING, damaged.getState());
        assertEquals(25, damaged.getDamageAmount());
        assertEquals(0, damaged.getPreviousPhase());
        assertNull(damaged.getAttackType());
        assertFalse(damaged.isSpecial());
        assertFalse(damaged.isWindup());
        assertEquals(0, damaged.getBulletCount());

        BossEvent phase = BossEvent.phaseChanged(boss, 1, 2);
        assertEquals(2, phase.getPhase());
        assertEquals(1, phase.getPreviousPhase());

        BossEvent attack = BossEvent.attack(boss, "orbital_laser",
                true, true, 3);
        assertEquals("orbital_laser", attack.getAttackType());
        assertTrue(attack.isSpecial());
        assertTrue(attack.isWindup());
        assertEquals(3, attack.getBulletCount());
    }

    @Test
    void bossStatusRetainsItsBossTypeGetter() {
        BossStatus status = new BossStatus(true, false,
                Boss.BossType.OBELISK, BossStatus.BattleState.IN_BATTLE);

        assertTrue(status.isPresent());
        assertFalse(status.isDefeated());
        assertSame(Boss.BossType.OBELISK, status.getBossType());
        assertSame(BossStatus.BattleState.IN_BATTLE, status.getBattleState());
    }
}
