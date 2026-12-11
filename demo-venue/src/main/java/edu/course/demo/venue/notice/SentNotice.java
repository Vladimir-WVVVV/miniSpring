package edu.course.demo.venue.notice;

/** One simulated notification; no network is involved. Owner: D. */
public record SentNotice(String recipient, String message) {
}
