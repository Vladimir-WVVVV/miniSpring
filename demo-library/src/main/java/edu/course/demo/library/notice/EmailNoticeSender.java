package edu.course.demo.library.notice;

import java.util.ArrayList;
import java.util.List;

/**
 * Mock email channel: records every send for assertions. Owner: E.
 */
public class EmailNoticeSender implements NoticeSender {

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
