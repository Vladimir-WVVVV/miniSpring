package edu.course.demo.venue.store;

import java.util.ArrayList;
import java.util.List;

/** Append-only in-memory venue registrations. Owner: D. */
public final class VenueStore {
    private final List<String> records = new ArrayList<>();

    public void save(String record) {
        records.add(record);
    }

    public List<String> records() {
        return List.copyOf(records);
    }

    public int recordCount() {
        return records.size();
    }
}
