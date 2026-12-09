package edu.course.demo.library.event;

/** Synchronous successful-borrow listener contract. Owner: E. */
public interface BorrowEventListener {
    void onBorrowSucceeded(BorrowSucceededEvent event);
}
