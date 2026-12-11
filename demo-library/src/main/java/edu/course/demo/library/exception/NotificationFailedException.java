package edu.course.demo.library.exception;

/**
 * Business runtime exception raised when a notification channel fails, e.g.
 * the legacy SMS client returns {@code false}. Owner: E.
 */
public class NotificationFailedException extends RuntimeException {

    public NotificationFailedException(String message) {
        super(message);
    }
}
