package edu.course.minispring.tests.business.library;

import edu.course.demo.library.domain.Book;
import edu.course.demo.library.event.AuditListener;
import edu.course.demo.library.event.DefaultBorrowEventPublisher;
import edu.course.demo.library.event.NoticeListener;
import edu.course.demo.library.notice.EmailNoticeSender;
import edu.course.demo.library.notice.NoticeSender;
import edu.course.demo.library.policy.BorrowPolicyRouter;
import edu.course.demo.library.service.LibraryService;
import edu.course.demo.library.store.LibraryStore;
import edu.course.demo.library.workflow.StandardBorrowWorkflow;

/**
 * Shared fixture that wires a real (non-container) library service with a
 * notice channel, a publisher and two listeners. Test-only support; not a test
 * itself and never run by Surefire.
 */
public final class LibraryTestSupport {

    public final LibraryStore store;
    public final DefaultBorrowEventPublisher publisher;
    public final AuditListener auditListener;
    public final LibraryService service;

    private LibraryTestSupport(LibraryStore store,
                               DefaultBorrowEventPublisher publisher,
                               AuditListener auditListener,
                               LibraryService service) {
        this.store = store;
        this.publisher = publisher;
        this.auditListener = auditListener;
        this.service = service;
    }

    /** Assembles the service with the given notice channel and initial books. */
    public static LibraryTestSupport assemble(NoticeSender sender, Book... books) {
        LibraryStore store = new LibraryStore();
        for (Book book : books) {
            store.addBook(book);
        }
        DefaultBorrowEventPublisher publisher = new DefaultBorrowEventPublisher();
        AuditListener auditListener = new AuditListener();
        publisher.addListener(new NoticeListener(sender));
        publisher.addListener(auditListener);

        BorrowPolicyRouter router = new BorrowPolicyRouter();
        StandardBorrowWorkflow workflow = new StandardBorrowWorkflow(store, publisher, router);
        LibraryService service = new LibraryService(workflow, store);
        return new LibraryTestSupport(store, publisher, auditListener, service);
    }

    /** Convenience for the email channel. */
    public static LibraryTestSupport withEmail(Book... books) {
        return assemble(new EmailNoticeSender(), books);
    }

    public Book book(String id) {
        return store.findBook(id);
    }
}
