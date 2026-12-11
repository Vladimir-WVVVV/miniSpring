package edu.course.minispring.tests.business.library;

import java.util.List;

import edu.course.demo.library.domain.Book;
import edu.course.demo.library.domain.BorrowRecord;
import edu.course.demo.library.domain.BorrowRequest;
import edu.course.demo.library.domain.BorrowerType;
import edu.course.demo.library.exception.BorrowRejectedException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T15 / L01-L05: loan duration, state transitions, reject invariants and
 * return-then-reborrow. Runs against real business objects, no container.
 */
class LibraryBorrowFlowTest {

    @Test
    void studentBorrowsFourteenDaysAndBookBecomesBorrowed() {
        LibraryTestSupport s = LibraryTestSupport.withEmail(new Book("B-001", "设计模式"));

        BorrowRecord record = s.service.borrow(
                new BorrowRequest("S-1", BorrowerType.STUDENT, "B-001"));

        assertEquals(14, record.loanDays());
        assertEquals("S-1", record.borrowerId());
        assertEquals("B-001", record.bookId());
        assertTrue(s.book("B-001").isBorrowed());
        assertEquals(1, s.store.recordCount());
    }

    @Test
    void teacherBorrowsThirtyDays() {
        LibraryTestSupport s = LibraryTestSupport.withEmail(new Book("B-002", "重构"));

        BorrowRecord record = s.service.borrow(
                new BorrowRequest("T-1", BorrowerType.TEACHER, "B-002"));

        assertEquals(30, record.loanDays());
        assertTrue(s.book("B-002").isBorrowed());
    }

    @Test
    void duplicateBorrowIsRejectedAndNothingChanges() {
        LibraryTestSupport s = LibraryTestSupport.withEmail(new Book("B-003", "领域驱动设计"));
        s.service.borrow(new BorrowRequest("S-2", BorrowerType.STUDENT, "B-003"));
        int recordsBefore = s.store.recordCount();
        int auditBefore = s.auditListener.count();

        assertThrows(BorrowRejectedException.class,
                () -> s.service.borrow(new BorrowRequest("S-3", BorrowerType.STUDENT, "B-003")));

        assertTrue(s.book("B-003").isBorrowed());
        assertEquals(recordsBefore, s.store.recordCount());
        assertEquals(auditBefore, s.auditListener.count());
    }

    @Test
    void maintenanceBookRejectsBorrowAndNothingChanges() {
        Book book = new Book("B-004", "架构整洁之道");
        book.markMaintenance();
        LibraryTestSupport s = LibraryTestSupport.withEmail(book);
        int recordsBefore = s.store.recordCount();
        int auditBefore = s.auditListener.count();

        assertThrows(BorrowRejectedException.class,
                () -> s.service.borrow(new BorrowRequest("S-4", BorrowerType.STUDENT, "B-004")));

        assertTrue(s.book("B-004").isMaintenance());
        assertEquals(recordsBefore, s.store.recordCount());
        assertEquals(auditBefore, s.auditListener.count());
    }

    @Test
    void returnedBookCanBeBorrowedAgain() {
        LibraryTestSupport s = LibraryTestSupport.withEmail(new Book("B-005", "测试驱动开发"));
        s.service.borrow(new BorrowRequest("S-5", BorrowerType.STUDENT, "B-005"));
        assertTrue(s.book("B-005").isBorrowed());

        s.service.returnBook("B-005");
        assertTrue(s.book("B-005").isAvailable());

        BorrowRecord second = s.service.borrow(
                new BorrowRequest("S-6", BorrowerType.STUDENT, "B-005"));
        assertEquals(14, second.loanDays());
        assertEquals(2, s.store.recordCount());
    }

    @Test
    void returningAnAvailableBookIsRejected() {
        LibraryTestSupport s = LibraryTestSupport.withEmail(new Book("B-006", "演进式架构"));

        assertThrows(BorrowRejectedException.class, () -> s.service.returnBook("B-006"));

        assertTrue(s.book("B-006").isAvailable());
    }

    @Test
    void returningAMaintenanceBookIsRejected() {
        Book book = new Book("B-007", "代码整洁之道");
        book.markMaintenance();
        LibraryTestSupport s = LibraryTestSupport.withEmail(book);

        assertThrows(BorrowRejectedException.class, () -> s.service.returnBook("B-007"));

        assertTrue(s.book("B-007").isMaintenance());
    }

    @Test
    void borrowingUnknownBookIsRejected() {
        LibraryTestSupport s = LibraryTestSupport.withEmail();

        assertThrows(BorrowRejectedException.class,
                () -> s.service.borrow(new BorrowRequest("S-8", BorrowerType.STUDENT, "NO-SUCH")));

        assertEquals(0, s.store.recordCount());
        assertEquals(0, s.auditListener.count());
    }

    @Test
    void returningUnknownBookIsRejected() {
        LibraryTestSupport s = LibraryTestSupport.withEmail();

        assertThrows(BorrowRejectedException.class, () -> s.service.returnBook("NO-SUCH"));
    }

    @Test
    void recordsAreAppendedInOrder() {
        LibraryTestSupport s = LibraryTestSupport.withEmail(
                new Book("B-008", "书A"), new Book("B-009", "书B"));

        s.service.borrow(new BorrowRequest("S-7", BorrowerType.STUDENT, "B-008"));
        s.service.borrow(new BorrowRequest("T-7", BorrowerType.TEACHER, "B-009"));

        assertEquals(2, s.store.recordCount());
        List<BorrowRecord> records = s.store.records();
        assertEquals("B-008", records.get(0).bookId());
        assertEquals(14, records.get(0).loanDays());
        assertEquals("B-009", records.get(1).bookId());
        assertEquals(30, records.get(1).loanDays());
    }
}
