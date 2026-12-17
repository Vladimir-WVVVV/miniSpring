package edu.course.demo.venue.notice;

import java.util.ArrayList;
import java.util.List;

/** Observable simulated campus channel. Owner: D. */
public final class CampusNoticeSender implements NoticeSender {
    private final List<SentNotice> sent = new ArrayList<>();

    @Override
    public void send(String recipient, String message) {
        sent.add(new SentNotice(recipient, message));
    }

    public List<SentNotice> sentNotices() {
        return List.copyOf(sent);
    }

    public int sendCount() {
        return sent.size();
    }
}
