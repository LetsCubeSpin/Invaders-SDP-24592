package event;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class GameplayEventPublisherTest {

    @Test
    void unsubscribedListenerNoLongerReceivesEvents() {
        GameplayEventPublisher publisher = new GameplayEventPublisher();
        int[] received = {0};
        GameplayEventListener<ShotFiredEvent> listener =
                event -> received[0] += event.getBulletCount();
        publisher.subscribe(ShotFiredEvent.class, listener);
        publisher.publish(new ShotFiredEvent("run", "first", 1));

        publisher.unsubscribe(ShotFiredEvent.class, listener);
        publisher.publish(new ShotFiredEvent("run", "second", 2));

        assertEquals(1, received[0]);
    }

    @Test
    void listenerCanUnsubscribeDuringDispatch() {
        GameplayEventPublisher publisher = new GameplayEventPublisher();
        int[] received = {0};
        GameplayEventListener<ShotFiredEvent> listener =
                new GameplayEventListener<>() {
                    @Override
                    public void onEvent(ShotFiredEvent event) {
                        received[0]++;
                        publisher.unsubscribe(ShotFiredEvent.class, this);
                    }
                };
        publisher.subscribe(ShotFiredEvent.class, listener);

        publisher.publish(new ShotFiredEvent("run", "first", 1));
        publisher.publish(new ShotFiredEvent("run", "second", 1));

        assertEquals(1, received[0]);
    }
}
