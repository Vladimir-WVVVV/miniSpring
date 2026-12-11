package edu.course.demo.library.notice;

/** Observability record of a single sent notification. Owner: E. */
public record SentNotice(String recipient, String message) {
}
