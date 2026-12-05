package boss;

import java.util.Collection;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.LongSupplier;

import engine.StoryDebugModifiers;
import entity.Boss;
import entity.BossBullet;
import event.BossDefeatedEvent;
import event.DefeatedEnemyType;
import event.GameplayEventIds;
import event.GameplayEventPublisher;

/**
 * Connects the boss made by Boss Developer 1 with the attack system,
 * sends boss events and gives boss information to the Level Design System
 * and Gameplay HUD.
 *
 * Changes in health, phase and defeat are found by comparing the boss
 * values with the previous ones, as suggested in Boss.takeDamage().
 *
 * Boss Developer 2.
 */
public final class BossManager {

    /** Sends events to other systems. */
    private final BossEventManager eventManager = new BossEventManager();
    /** Random generator used to pick attack patterns. */
    private final Random random;
    /** Current time in milliseconds, for the battle duration. */
    private final LongSupplier clock;
    /** Bosses already defeated, so they are not spawned again. */
    private final Set<String> defeatedBosses = new HashSet<String>();

    /** Current boss, or null. */
    private Boss boss;
    /** Attack system of the current boss. */
    private BossAttackSystem attackSystem;
    /** Key of the current boss (type, level, wave). */
    private String currentKey;
    /** Health seen in the previous check. */
    private int lastHealth;
    /** Phase seen in the previous check. */
    private int lastPhase;
    /** True once the current boss battle is over. */
    private boolean finished;
    /** True if this class set the boss state to ATTACKING. */
    private boolean attackingStateSet;
    /**
     * True once the current boss battle has started, at the first
     * {@link #update} after the spawn. GameScreen spawns the boss before the
     * start countdown and calls update only after it, so the countdown is
     * not part of the battle.
     */
    private boolean battleStarted;
    /** Time the current boss battle started, in milliseconds. */
    private long battleStartMillis;
    /** Shared gameplay bus that receives BossDefeatedEvent, or null. */
    private GameplayEventPublisher gameplayEvents;
    /** Run the defeats belong to, or null outside a recorded run. */
    private String runId;
    /** Defeat ID of each boss, so one boss always has the same ID. */
    private final Map<Boss, String> defeatIds = new IdentityHashMap<Boss, String>();

    /** Constructor. */
    public BossManager() {
        this(new Random());
    }

    /**
     * Constructor with a given random generator.
     *
     * @param random
     *            Random generator used to pick attack patterns.
     */
    public BossManager(final Random random) {
        this(random, System::currentTimeMillis);
    }

    /**
     * Constructor with a given random generator and clock.
     *
     * @param random
     *            Random generator used to pick attack patterns.
     * @param clock
     *            Current time in milliseconds.
     */
    public BossManager(final Random random, final LongSupplier clock) {
        this.random = random;
        this.clock = clock;
    }

    /**
     * Publishes a {@link BossDefeatedEvent} on the shared gameplay bus for
     * every boss this manager defeats from now on. Without a run ID nothing
     * is published, like the other run events.
     *
     * @param publisher
     *            Shared gameplay bus, or null to stop publishing.
     * @param runId
     *            Run the defeats belong to, or null outside a recorded run.
     */
    public void connectGameplayEvents(final GameplayEventPublisher publisher,
            final String runId) {
        this.gameplayEvents = publisher;
        this.runId = runId;
    }

    /**
     * Spawns a boss when the Level Design System says the conditions are
     * met. The boss itself is created with Boss Developer 1's constructor.
     *
     * @param request
     *            Boss type, position, level and wave.
     * @return The new boss, or null if a boss is already fighting or this
     *         boss was already defeated.
     */
    public Boss spawn(final BossSpawnRequest request) {
        return spawn(request, StoryDebugModifiers.defaults());
    }

    /** Creates a boss with the health and movement settings of this battle. */
    public Boss spawn(final BossSpawnRequest request, final StoryDebugModifiers modifiers) {
        return spawn(request, modifiers, 1.0);
    }

    /**
     * Creates a boss with the health and movement settings of this battle
     * and a longer or shorter time between its attacks.
     *
     * @param request
     *            Boss type, position, level and wave.
     * @param modifiers
     *            Health and movement settings of this battle.
     * @param attackIntervalScale
     *            Multiplier of the boss's normal attack interval and special
     *            attack cooldown; 1 keeps them.
     * @return The new boss, or null if a boss is already fighting or this
     *         boss was already defeated.
     */
    public Boss spawn(final BossSpawnRequest request, final StoryDebugModifiers modifiers,
            final double attackIntervalScale) {
        if (this.boss != null && !this.finished)
            return null;
        String key = request.getBossType().getId() + ":" + request.getLevel() + ":"
                + request.getWave();
        if (this.defeatedBosses.contains(key))
            return null;

        // Built first, so an invalid scale leaves the manager unchanged.
        BossAttackConfig attackConfig = BossAttackConfig
                .forType(request.getBossType(), attackIntervalScale);
        this.boss = new Boss(request.getPositionX(), request.getPositionY(),
                request.getBossType(), modifiers);
        this.attackSystem = new BossAttackSystem(attackConfig, this.random);
        this.currentKey = key;
        this.lastHealth = this.boss.getCurrentHealth();
        this.lastPhase = this.boss.getPhase();
        this.finished = false;
        this.attackingStateSet = false;
        this.battleStarted = false;
        this.eventManager.publish(BossEvent.spawned(this.boss));
        return this.boss;
    }

    /**
     * Checks the boss for damage, phase change and defeat, and sends the
     * events. Called by {@link #update}; call it right after
     * Boss.takeDamage() too, to send the events in the same frame.
     */
    public void sync() {
        if (this.boss == null || this.finished)
            return;

        int health = this.boss.getCurrentHealth();
        if (health < this.lastHealth)
            this.eventManager.publish(
                    BossEvent.damaged(this.boss, this.lastHealth - health));
        this.lastHealth = health;

        // Each threshold is sent once, even if a phase is skipped.
        int phase = this.boss.getPhase();
        if (phase > this.lastPhase) {
            for (int newPhase = this.lastPhase + 1; newPhase <= phase;
                    newPhase++)
                this.eventManager.publish(BossEvent.phaseChanged(this.boss,
                        newPhase - 1, newPhase));
            this.attackSystem.setPhase(phase);
            this.lastPhase = phase;
        }

        if (this.boss.isDefeated()) {
            // A DEFEATED listener may spawn the next boss, which replaces
            // this.boss and the battle start, so read them before notifying.
            Boss defeated = this.boss;
            long duration = this.battleStarted ? Math.max(0L,
                    this.clock.getAsLong() - this.battleStartMillis) : 0L;
            this.attackSystem.stop();
            this.finished = true;
            this.defeatedBosses.add(this.currentKey);
            this.eventManager.publish(BossEvent.defeated(defeated));
            publishBossDefeated(defeated, duration);
        }
    }

    /**
     * Sends a boss defeat to the shared gameplay bus. Runs once per boss, as
     * {@link #sync} marks the battle finished first.
     *
     * @param defeated
     *            Defeated boss.
     * @param duration
     *            Time from its spawn to its defeat, in milliseconds.
     */
    private void publishBossDefeated(final Boss defeated, final long duration) {
        if (this.gameplayEvents == null || this.runId == null
                || this.runId.trim().isEmpty())
            return;
        DefeatedEnemyType type = classify(defeated.getType());
        this.gameplayEvents.publish(new BossDefeatedEvent(this.runId,
                defeatIdOf(defeated, type), type, duration));
    }

    /**
     * Gives the boss its defeat ID the first time and the same ID after
     * that, as GameScreen does for the enemy defeat IDs.
     *
     * @param defeated
     *            Defeated boss.
     * @param type
     *            Classification of the boss, which groups the ID.
     * @return Defeat ID of this boss.
     */
    private String defeatIdOf(final Boss defeated, final DefeatedEnemyType type) {
        String id = this.defeatIds.get(defeated);
        if (id == null) {
            id = GameplayEventIds.newId(type.name());
            this.defeatIds.put(defeated, id);
        }
        return id;
    }

    /**
     * @param type
     *            Kind of boss.
     * @return Classification of the boss, UNKNOWN for an unlisted kind.
     */
    private static DefeatedEnemyType classify(final Boss.BossType type) {
        switch (type) {
        case ARGUS:
            return DefeatedEnemyType.BOSS_A;
        case NOX:
            return DefeatedEnemyType.BOSS_B;
        case VESPERA:
            return DefeatedEnemyType.BOSS_C;
		case OBELISK:
			return DefeatedEnemyType.BOSS_D;
        default:
            return DefeatedEnemyType.UNKNOWN;
        }
    }

    /**
     * Runs the boss attacks. Call once per frame, after Boss.update().
     *
     * @param targetX
     *            Horizontal center of the player.
     * @param targetY
     *            Top of the player.
     * @param bossBullets
     *            Set the new boss bullets are added to.
     */

    public void update(final int targetX, final int targetY,
                       final Collection<BossBullet> bossBullets) {
        update(targetX, targetY, bossBullets, null);
    }

    public void update(final int targetX, final int targetY,
                       final Collection<BossBullet> bossBullets,
                       final Collection<BossAttackSystem.SummonRequest> summonRequests) {
        if (this.boss != null && !this.finished && !this.battleStarted) {
            this.battleStarted = true;
            this.battleStartMillis = this.clock.getAsLong();
        }
        sync();
        if (this.boss == null || this.finished)
            return;

        if (this.attackingStateSet && !this.attackSystem.isWindingUp()) {
            if (this.boss.getState() == Boss.State.ATTACKING)
                this.boss.setState(Boss.State.MOVING);
            this.attackingStateSet = false;
        }

        int originX = this.boss.getPositionX() + this.boss.getWidth() / 2;
        int originY = this.boss.getPositionY() + this.boss.getHeight();
        BossAttackSystem.AttackResult result = this.attackSystem.update(
                originX, originY, targetX, targetY);
		this.boss.setShieldActive(this.attackSystem.isShieldActive());
		if (this.attackSystem.consumeShieldActivated()) {
			this.eventManager.publish(BossEvent.shieldActivated(this.boss));
		}
        if (result == null)
            return;

        bossBullets.addAll(result.getBullets());
        if (summonRequests != null && !result.getSummons().isEmpty()) {
            summonRequests.addAll(result.getSummons());
        }

        if (!result.getBullets().isEmpty() || result.isWindup() || result.isSpecial()) {
            if (this.boss.getState() == Boss.State.MOVING
                    || this.boss.getState() == Boss.State.IDLE) {
                this.boss.setState(Boss.State.ATTACKING);
                this.attackingStateSet = true;
            }
            this.eventManager.publish(BossEvent.attack(this.boss,
                    result.getAttackType(), result.isSpecial(), result.isWindup(),
                    result.getBullets().size()));
        }
    }

    /** @return Boss information for the Level Design System. */
    public BossStatus getStatus() {
        if (this.boss == null)
            return new BossStatus(false, false, null,
                    BossStatus.BattleState.NONE);
        if (this.finished)
            return new BossStatus(false, true, this.boss.getType(),
                    BossStatus.BattleState.ENDED);
        return new BossStatus(true, false, this.boss.getType(),
                BossStatus.BattleState.IN_BATTLE);
    }

    /** @return Boss information for the HUD, or null if no boss. */
    public BossHudInfo getHudInfo() {
        if (this.boss == null)
            return null;
        return new BossHudInfo(this.boss);
    }

    /** @return Event manager where other systems register listeners. */
    public BossEventManager getEventManager() {
        return this.eventManager;
    }

    /** @return Current boss, or null. */
    public Boss getBoss() {
        return this.boss;
    }

    /** @return Attack system of the current boss, or null. */
    public BossAttackSystem getAttackSystem() {
        return this.attackSystem;
    }
}
