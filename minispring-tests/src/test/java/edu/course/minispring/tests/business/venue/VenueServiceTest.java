package edu.course.minispring.tests.business.venue;

import edu.course.demo.venue.notice.CampusNoticeSender;
import edu.course.demo.venue.notice.EmailNoticeSender;
import edu.course.demo.venue.notice.SentNotice;
import edu.course.demo.venue.service.VenueService;
import edu.course.demo.venue.store.VenueStore;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VenueServiceTest {
    @Test
    void v01RecordsTheExactRegistrationAndSendsTheReturnedReceiptOnce() {
        VenueStore store = new VenueStore();
        EmailNoticeSender email = new EmailNoticeSender();
        VenueService service = new VenueService(store, email);

        String receipt = service.reserve("A-801", "教学楼 201", "小林");

        assertEquals("场地已登记:A-801:教学楼 201", receipt);
        assertEquals(List.of("A-801:教学楼 201"), store.records());
        assertEquals(1, service.getRegisteredCount());
        assertEquals(List.of(new SentNotice("小林", receipt)), email.sentNotices());
        assertEquals(1, email.sendCount());
        assertSame(receipt, email.sentNotices().getFirst().message());
    }

    @Test
    void savesBeforeSendingAndReturnsTheVerySameReceiptThatWasSent() {
        VenueStore store = new VenueStore();
        List<String> sent = new ArrayList<>();
        VenueService service = new VenueService(store, (recipient, message) -> {
            assertEquals(List.of("A-801:教学楼 201"), store.records(),
                    "the registration must already exist when notification begins");
            assertEquals("小林", recipient);
            assertEquals("场地已登记:A-801:教学楼 201", message);
            sent.add(message);
        });

        String receipt = service.reserve("A-801", "教学楼 201", "小林");
        assertEquals(1, sent.size());
        assertSame(sent.getFirst(), receipt);
    }

    @Test
    void eachCallAppendsARecordWithoutAddingConflictRules() {
        VenueStore store = new VenueStore();
        EmailNoticeSender email = new EmailNoticeSender();
        VenueService service = new VenueService(store, email);
        assertEquals(0, service.getRegisteredCount());

        service.reserve("A-801", "教学楼 201", "小林");
        service.reserve("A-802", "教学楼 201", "小王");

        assertEquals(List.of("A-801:教学楼 201", "A-802:教学楼 201"), store.records());
        assertEquals(2, service.getRegisteredCount());
        assertEquals(List.of(
                new SentNotice("小林", "场地已登记:A-801:教学楼 201"),
                new SentNotice("小王", "场地已登记:A-802:教学楼 201")), email.sentNotices());
        assertEquals(2, email.sendCount());
    }

    @Test
    void storedRecordsAndBothNotificationChannelsExposeDetachedReadOnlySnapshots() {
        VenueStore store = new VenueStore();
        EmailNoticeSender email = new EmailNoticeSender();
        CampusNoticeSender campus = new CampusNoticeSender();
        store.save("A-801:教学楼 201");
        email.send("小林", "邮件");
        campus.send("小王", "校园通知");
        var records = store.records();
        var emails = email.sentNotices();
        var campusNotices = campus.sentNotices();

        assertThrows(UnsupportedOperationException.class, () -> records.add("changed"));
        assertThrows(UnsupportedOperationException.class, emails::clear);
        assertThrows(UnsupportedOperationException.class, campusNotices::clear);
        store.save("A-802:教学楼 202");
        email.send("小李", "第二封邮件");
        campus.send("小张", "第二条校园通知");

        assertEquals(List.of("A-801:教学楼 201"), records);
        assertEquals(List.of(new SentNotice("小林", "邮件")), emails);
        assertEquals(List.of(new SentNotice("小王", "校园通知")), campusNotices);
        assertEquals(2, store.recordCount());
        assertEquals(2, email.sendCount());
        assertEquals(2, campus.sendCount());
    }
}
