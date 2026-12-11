package edu.course.demo.library.sms;

import edu.course.demo.library.exception.NotificationFailedException;
import edu.course.demo.library.notice.NoticeSender;

/**
 * Adapter that adapts the final {@link LegacySmsClient} to the library's
 * {@link NoticeSender} contract; a {@code false} push result is mapped to a
 * clear {@link NotificationFailedException}. Owner: E.
 */
public class SmsNoticeAdapter implements NoticeSender {

    private final LegacySmsClient client;

    public SmsNoticeAdapter(LegacySmsClient client) {
        this.client = client;
    }

    @Override
    public void send(String recipient, String message) {
        boolean ok = client.pushText(recipient, message);
        if (!ok) {
            throw new NotificationFailedException("短信发送失败，收件人: " + recipient);
        }
    }
}
