package edu.course.demo.library.event;

/** D invokes publish; E implements publishing and assembles listeners explicitly. */
public interface BorrowEventPublisher {
    void addListener(BorrowEventListener listener);

    void publish(BorrowSucceededEvent event);
}
