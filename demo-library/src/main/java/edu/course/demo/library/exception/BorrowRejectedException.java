package edu.course.demo.library.exception;

/**
 * Business runtime exception raised when a borrow/return is rejected by the
 * library rules (duplicate borrow, maintenance, returning a non-borrowed book).
 * Owner: E.
 */
public class BorrowRejectedException extends RuntimeException {

    public BorrowRejectedException(String message) {
        super(message);
    }
}
