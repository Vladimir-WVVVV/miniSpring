package edu.course.minispring.tests.business.sms;

import edu.course.demo.library.domain.Book;
import edu.course.demo.library.domain.BorrowRequest;
import edu.course.demo.library.domain.BorrowerType;
import edu.course.demo.library.exception.NotificationFailedException;
import edu.course.demo.library.sms.LegacySmsClient;
import edu.course.demo.library.sms.SmsNoticeAdapter;
import edu.course.minispring.tests.business.library.LibraryTestSupport;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * T17 / L07 / L08: the SMS adapter delegates to the final legacy client, maps a
 * {@code false} result to a clear failure, and works as the notice channel.
 */
class SmsNoticeAdapterTest {

    @Test
    void adapterDelegatesToLegacyClient() {
        LegacySmsClient client = new LegacySmsClient();
        SmsNoticeAdapter adapter = new SmsNoticeAdapter(client);

        adapter.send("13800000000", "hello");

        assertEquals(1, client.deliveryCount());
        assertEquals("13800000000", client.deliveries().get(0).phone());
        assertEquals("hello", client.deliveries().get(0).text());
    }

    @Test
    void falseResultIsMappedToNotificationFailure() {
        LegacySmsClient client = new LegacySmsClient();
        client.setNextResult(false);
        SmsNoticeAdapter adapter = new SmsNoticeAdapter(client);

        assertThrows(NotificationFailedException.class,
                () -> adapter.send("13800000000", "hello"));

        assertEquals(1, client.deliveryCount());
    }

    @Test
    void smsChannelSendsOnceWithCorrectRecipientAndMessage() {
        LegacySmsClient client = new LegacySmsClient();
        SmsNoticeAdapter adapter = new SmsNoticeAdapter(client);
        LibraryTestSupport s = LibraryTestSupport.assemble(
                adapter, new Book("B-200", "适配器模式"));

        s.service.borrow(new BorrowRequest("13812345678", BorrowerType.TEACHER, "B-200"));

        assertEquals(1, client.deliveryCount());
        LegacySmsClient.SmsDelivery delivery = client.deliveries().get(0);
        assertEquals("13812345678", delivery.phone());
        assertEquals("借阅成功：B-200，借期 30 天", delivery.text());
        assertEquals(1, s.auditListener.count());
    }
}
