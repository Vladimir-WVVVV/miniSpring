package edu.course.demo.library.domain;

import edu.course.demo.library.state.AvailableState;
import edu.course.demo.library.state.BookState;
import edu.course.demo.library.state.BorrowedState;
import edu.course.demo.library.state.MaintenanceState;

/**
 * The library book aggregate. It holds an identity and a mutable current
 * {@link BookState}; every borrow/return decision and transition is delegated
 * to the current state object (State pattern), never decided by a switch here.
 * Owner: E.
 */
public class Book {

    private final String id;
    private final String title;
    private BookState state;

    public Book(String id, String title) {
        this.id = id;
        this.title = title;
        this.state = new AvailableState(this);
    }

    /** Delegates the borrow decision and transition to the current state. */
    public BorrowRecord borrow(BorrowRequest request, int loanDays) {
        return state.borrow(request, loanDays);
    }

    /** Delegates the return decision and transition to the current state. */
    public void returnBook() {
        state.returnBook();
    }

    /** Simple domain entry point to put a book into maintenance. */
    public void markMaintenance() {
        this.state = new MaintenanceState(this);
    }

    /** Entry point used by state objects to move this book to another state. */
    public void changeState(BookState next) {
        this.state = next;
    }

    /** Readable state name for assertions and diagnostics. */
    public String stateName() {
        return state.name();
    }

    public boolean isAvailable() {
        return state instanceof AvailableState;
    }

    public boolean isBorrowed() {
        return state instanceof BorrowedState;
    }

    public boolean isMaintenance() {
        return state instanceof MaintenanceState;
    }

    public String id() {
        return id;
    }

    public String title() {
        return title;
    }
}
