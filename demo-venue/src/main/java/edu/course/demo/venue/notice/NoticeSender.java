package edu.course.demo.venue.notice;

/** Venue-local notification contract. Does not depend on the library demo. Owner: D. */
public interface NoticeSender {
    void send(String recipient, String message);
}
