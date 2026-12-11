package edu.course.demo.library.event;

import java.util.ArrayList;
import java.util.List;

/**
 * In-memory synchronous publisher of {@link BorrowSucceededEvent}. Listeners
 * are added explicitly at assembly time; no framework event bus is introduced.
 * Owner: E.
 */
public class DefaultBorrowEventPublisher implements BorrowEventPublisher {

    private final List<BorrowEventListener> listeners = new ArrayList<>();

    @Override
    public void addListener(BorrowEventListener listener) {
        listeners.add(listener);
    }

    @Override
    public void publish(BorrowSucceededEvent event) {
        for (BorrowEventListener listener : listeners) {
            listener.onBorrowSucceeded(event);
        }
    }
}
