package edu.course.demo.library.state;

import edu.course.demo.library.domain.Book;
import edu.course.demo.library.domain.BorrowRecord;
import edu.course.demo.library.domain.BorrowRequest;

/**
 * Abstract state of a {@link Book}. Each concrete state owns the behavior for
 * borrow/return and performs the transition to the next state, so the book
 * itself never branches on a status field. Owner: E.
 */
public abstract class BookState {

    protected final Book book;

    protected BookState(Book book) {
        this.book = book;
    }

    /**
     * Attempt to borrow. A successful state builds the immutable
     * {@link BorrowRecord} and transitions the book; a rejecting state throws
     * {@link edu.course.demo.library.exception.BorrowRejectedException}.
     */
    public abstract BorrowRecord borrow(BorrowRequest request, int loanDays);

    /** Attempt to return. A successful state transitions back; others reject. */
    public abstract void returnBook();

    /** Stable state name for assertions and diagnostics. */
    public abstract String name();

    /** Helper for state objects to move the book to another state. */
    protected final void transitionTo(BookState next) {
        book.changeState(next);
    }
}
