package edu.course.demo.library.app;

import edu.course.demo.library.api.LibraryOperations;
import edu.course.demo.library.domain.Book;
import edu.course.demo.library.domain.BorrowRecord;
import edu.course.demo.library.domain.BorrowRequest;
import edu.course.demo.library.domain.BorrowerType;
import edu.course.demo.library.event.AuditListener;
import edu.course.demo.library.event.DefaultBorrowEventPublisher;
import edu.course.demo.library.event.NoticeListener;
import edu.course.demo.library.notice.EmailNoticeSender;
import edu.course.demo.library.policy.BorrowPolicyRouter;
import edu.course.demo.library.service.LibraryService;
import edu.course.demo.library.sms.LegacySmsClient;
import edu.course.demo.library.sms.SmsNoticeAdapter;
import edu.course.demo.library.store.LibraryStore;
import edu.course.demo.library.workflow.StandardBorrowWorkflow;
import edu.course.minispring.api.ApplicationContext;
import edu.course.minispring.api.ScopeType;

/**
 * Business assembly for the library demo, using only the public container API.
 * Two channel configurations (email / SMS) register the same bean name
 * {@code libraryNotice}, so the workflow and listeners never change. Owner: E.
 */
public final class LibraryApplication {

    private LibraryApplication() {
    }

    /** Registers all library collaborators with the email notice channel. */
    public static void registerEmailBeans(ApplicationContext context) {
        registerCommon(context);
        context.register("libraryNotice", EmailNoticeSender.class, ScopeType.SINGLETON);
    }

    /** Registers all library collaborators with the SMS notice channel. */
    public static void registerSmsBeans(ApplicationContext context) {
        registerCommon(context);
        context.register("smsClient", LegacySmsClient.class, ScopeType.SINGLETON);
        context.register("libraryNotice", SmsNoticeAdapter.class, ScopeType.SINGLETON);
    }

    /** Registers the channel-independent collaborators. */
    private static void registerCommon(ApplicationContext context) {
        context.register("libraryStore", LibraryStore.class, ScopeType.SINGLETON);
        context.register("borrowPolicyRouter", BorrowPolicyRouter.class, ScopeType.SINGLETON);
        context.register("borrowEventPublisher", DefaultBorrowEventPublisher.class, ScopeType.SINGLETON);
        context.register("borrowWorkflow", StandardBorrowWorkflow.class, ScopeType.SINGLETON);
        context.register("noticeListener", NoticeListener.class, ScopeType.SINGLETON);
        context.register("libraryService", LibraryService.class, ScopeType.SINGLETON);
    }

    /** Explicitly attaches the notice and audit observers before the first borrow. */
    public static void wireListeners(ApplicationContext context) {
        DefaultBorrowEventPublisher publisher = context.getBean(DefaultBorrowEventPublisher.class);
        publisher.addListener(context.getBean(NoticeListener.class));
        publisher.addListener(new AuditListener());
    }

    /** Email-channel demo: seed a book and borrow it through the container. */
    public static BorrowRecord run(ApplicationContext context) {
        registerEmailBeans(context);
        context.start();
        wireListeners(context);
        context.getBean(LibraryStore.class).addBook(new Book("B-001", "设计模式"));
        return context.getBean(LibraryOperations.class)
                .borrow(new BorrowRequest("S-1", BorrowerType.STUDENT, "B-001"));
    }
}
