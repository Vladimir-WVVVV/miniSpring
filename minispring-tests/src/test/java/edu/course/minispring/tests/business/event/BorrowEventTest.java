package edu.course.minispring.tests.business.event;

import edu.course.demo.library.domain.Book;
import edu.course.demo.library.domain.BorrowRecord;
import edu.course.demo.library.domain.BorrowRequest;
import edu.course.demo.library.domain.BorrowerType;
import edu.course.demo.library.exception.BorrowRejectedException;
import edu.course.demo.library.notice.EmailNoticeSender;
import edu.course.demo.library.notice.SentNotice;
import edu.course.minispring.tests.business.library.LibraryTestSupport;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * T16: the observer wiring. A successful borrow notifies and audits exactly
 * once; a rejected borrow publishes no success event.
 */
class BorrowEventTest {

    @Test
    void successNotifiesAndAuditsExactlyOnce() {
        EmailNoticeSender email = new EmailNoticeSender();
        LibraryTestSupport s = LibraryTestSupport.assemble(email, new Book("B-100", "事件驱动"));

        s.service.borrow(new BorrowRequest("S-100", BorrowerType.STUDENT, "B-100"));

        assertEquals(1, email.sendCount());
        assertEquals(1, s.auditListener.count());

        SentNotice notice = email.sentNotices().get(0);
        assertEquals("S-100", notice.recipient());
        assertEquals("借阅成功：B-100，借期 14 天", notice.message());
    }

    @Test
    void failedBorrowPublishesNoSuccessEvent() {
        Book book = new Book("B-101", "状态机");
        book.markMaintenance();
        EmailNoticeSender email = new EmailNoticeSender();
        LibraryTestSupport s = LibraryTestSupport.assemble(email, book);

        assertThrows(BorrowRejectedException.class,
                () -> s.service.borrow(new BorrowRequest("S-101", BorrowerType.STUDENT, "B-101")));

        assertEquals(0, email.sendCount());
        assertEquals(0, s.auditListener.count());
    }

    @Test
    void auditRecordsTheSameSuccessfulRecord() {
        EmailNoticeSender email = new EmailNoticeSender();
        LibraryTestSupport s = LibraryTestSupport.assemble(email, new Book("B-102", "审计"));

        BorrowRecord record = s.service.borrow(
                new BorrowRequest("S-102", BorrowerType.STUDENT, "B-102"));

        assertEquals(1, s.auditListener.count());
        assertEquals(record, s.auditListener.records().get(0));
    }
}
