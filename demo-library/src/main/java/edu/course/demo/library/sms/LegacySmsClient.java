package edu.course.demo.library.sms;

import java.util.ArrayList;
import java.util.List;

/**
 * Final third-party SMS client whose signature must not change. It records
 * every call and can be configured to report failure, so tests can verify the
 * adapter without subclassing this final class. Owner: E.
 */
public final class LegacySmsClient {

    private final List<SmsDelivery> deliveries = new ArrayList<>();
    private boolean nextResult = true;

    public boolean pushText(String phone, String text) {
        deliveries.add(new SmsDelivery(phone, text));
        return nextResult;
    }

    /** Configures the result returned by the next {@link #pushText} calls. */
    public void setNextResult(boolean result) {
        this.nextResult = result;
    }

    public List<SmsDelivery> deliveries() {
        return List.copyOf(deliveries);
    }

    public int deliveryCount() {
        return deliveries.size();
    }

    /** Observability record of one {@code pushText} call. */
    public record SmsDelivery(String phone, String text) {
    }
}
