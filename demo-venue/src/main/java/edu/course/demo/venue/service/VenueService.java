package edu.course.demo.venue.service;

import edu.course.demo.venue.api.VenueOperations;
import edu.course.demo.venue.notice.NoticeSender;
import edu.course.demo.venue.store.VenueStore;
import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.annotation.Qualifier;

/** Save, acknowledge and notify in that order. Owner: D. */
public final class VenueService implements VenueOperations {
    private final VenueStore store;
    private final NoticeSender noticeSender;

    public VenueService(VenueStore store, @Qualifier("emailNotice") NoticeSender noticeSender) {
        this.store = store;
        this.noticeSender = noticeSender;
    }

    @Override
    @Monitored
    public String reserve(String activityId, String room, String leader) {
        String record = activityId + ":" + room;
        store.save(record);
        String receipt = "场地已登记:" + record;
        noticeSender.send(leader, receipt);
        return receipt;
    }

    @Override
    public int getRegisteredCount() {
        return store.recordCount();
    }
}
