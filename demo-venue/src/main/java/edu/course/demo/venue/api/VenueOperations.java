package edu.course.demo.venue.api;

/** Venue business boundary. Implementation and assembly belong to D. */
public interface VenueOperations {
    String reserve(String activityId, String room, String leader);

    int getRegisteredCount();
}
