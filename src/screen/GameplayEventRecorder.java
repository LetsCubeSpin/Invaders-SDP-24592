package screen;

import event.BulletHitEvent;
import event.EnemyDefeatedEvent;
import event.GameplayEventIds;
import event.GameplayEventListener;
import event.GameplayEventPublisher;
import event.PlayerHitEvent;
import event.PlayerHitSource;
import event.ShotFiredEvent;
import records.RecordsService;
import records.RunSession;
import java.util.function.Supplier;

/** Publishes run-scoped gameplay events and forwards enemy defeats to records. */
final class GameplayEventRecorder {

    static final String SHOT_ID_KIND = "SHOT";
    static final String BULLET_HIT_ID_KIND = "BULLET_HIT";

    private final Supplier<RunSession> runSessionSupplier;
    private final GameplayEventPublisher events;

    GameplayEventRecorder(final Supplier<RunSession> runSessionSupplier,
            final RecordsService recordsService) {
        this.runSessionSupplier = runSessionSupplier;
        this.events = new GameplayEventPublisher();
        RunSession runSession = runSessionSupplier.get();
        if (runSession != null)
            runSession.listenTo(this.events);
        this.events.subscribe(EnemyDefeatedEvent.class,
                new GameplayEventListener<EnemyDefeatedEvent>() {
            public void onEvent(final EnemyDefeatedEvent event) {
                if (recordsService != null)
                    recordsService.enemyDefeated(event.getRunId(),
                            event.getEventId());
            }
        });
    }

    GameplayEventPublisher getEvents() {
        return this.events;
    }

    String getActiveRunId() {
        RunSession runSession = this.runSessionSupplier.get();
        return runSession == null ? null : runSession.getRunId();
    }

    void publishShotFired(final int bulletCount) {
        RunSession runSession = this.runSessionSupplier.get();
        if (bulletCount <= 0 || runSession == null)
            return;
        this.events.publish(new ShotFiredEvent(runSession.getRunId(),
                GameplayEventIds.newId(SHOT_ID_KIND), bulletCount));
    }

    void publishBulletHit() {
        RunSession runSession = this.runSessionSupplier.get();
        if (runSession == null)
            return;
        this.events.publish(new BulletHitEvent(runSession.getRunId(),
                GameplayEventIds.newId(BULLET_HIT_ID_KIND)));
    }

    void publishPlayerHit(final PlayerHitSource source, final int livesLost,
            final int livesRemaining) {
        RunSession runSession = this.runSessionSupplier.get();
        if (livesLost <= 0 || runSession == null)
            return;
        this.events.publish(new PlayerHitEvent(runSession.getRunId(),
                GameplayEventIds.newId(source.name()), source, livesLost,
                livesRemaining));
    }
}
