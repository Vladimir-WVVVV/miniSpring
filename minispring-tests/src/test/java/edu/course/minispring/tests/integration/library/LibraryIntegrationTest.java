package edu.course.minispring.tests.integration.library;

import edu.course.demo.library.api.LibraryOperations;
import edu.course.demo.library.app.LibraryApplication;
import edu.course.demo.library.domain.Book;
import edu.course.demo.library.domain.BorrowRecord;
import edu.course.demo.library.domain.BorrowRequest;
import edu.course.demo.library.domain.BorrowerType;
import edu.course.demo.library.notice.EmailNoticeSender;
import edu.course.demo.library.sms.LegacySmsClient;
import edu.course.demo.library.store.LibraryStore;
import edu.course.minispring.api.ScopeType;
import edu.course.minispring.context.MiniApplicationContext;
import edu.course.minispring.internal.aop.JdkProxyFactory;
import edu.course.minispring.internal.lifecycle.DefaultLifecycleManager;
import edu.course.minispring.internal.metrics.MetricsBeanFactory;
import edu.course.minispring.internal.scope.PrototypeScope;
import edu.course.minispring.internal.scope.SingletonScope;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T18 / L06: real-container assembly of the library business. Every framework
 * collaborator is a real A/B/C/D implementation; the container proxies
 * {@link LibraryOperations} and the {@code @Monitored} borrow emits the AOP
 * trace {@code log-enter -> timer-start -> target -> timer-end -> log-exit}.
 */
class LibraryIntegrationTest {

    private static final List<String> AOP_TRACE =
            List.of("log-enter", "timer-start", "target", "timer-end", "log-exit");

    @Test
    void emailAssemblyBorrowsThroughProxyWithAopTrace() {
        List<String> trace = new ArrayList<>();
        try (MiniApplicationContext context = newContext(trace)) {
            LibraryApplication.registerEmailBeans(context);
            context.start();
            LibraryApplication.wireListeners(context);
            context.getBean(LibraryStore.class).addBook(new Book("B-001", "设计模式"));

            BorrowRecord record = context.getBean(LibraryOperations.class)
                    .borrow(new BorrowRequest("S-1", BorrowerType.STUDENT, "B-001"));

            assertEquals(14, record.loanDays());
            assertEquals("B-001", record.bookId());
            assertTrue(context.getBean(LibraryStore.class).findBook("B-001").isBorrowed());
            assertEquals(AOP_TRACE, trace);
            assertEquals(1, context.getBean(EmailNoticeSender.class).sendCount());
        }
    }

    @Test
    void smsAssemblyBorrowsThroughLegacyClient() {
        List<String> trace = new ArrayList<>();
        try (MiniApplicationContext context = newContext(trace)) {
            LibraryApplication.registerSmsBeans(context);
            context.start();
            LibraryApplication.wireListeners(context);
            context.getBean(LibraryStore.class).addBook(new Book("B-200", "适配器模式"));

            BorrowRecord record = context.getBean(LibraryOperations.class)
                    .borrow(new BorrowRequest("13812345678", BorrowerType.TEACHER, "B-200"));

            assertEquals(30, record.loanDays());
            assertEquals(AOP_TRACE, trace);

            LegacySmsClient client = context.getBean(LegacySmsClient.class);
            assertEquals(1, client.deliveryCount());
            assertEquals("13812345678", client.deliveries().get(0).phone());
            assertEquals("借阅成功：B-200，借期 30 天", client.deliveries().get(0).text());
        }
    }

    private static MiniApplicationContext newContext(List<String> trace) {
        MetricsBeanFactory[] metrics = new MetricsBeanFactory[1];
        return new MiniApplicationContext(
                Map.of(ScopeType.SINGLETON, new SingletonScope(), ScopeType.PROTOTYPE, new PrototypeScope()),
                new DefaultLifecycleManager(),
                new JdkProxyFactory(trace::add),
                raw -> {
                    metrics[0] = new MetricsBeanFactory(raw);
                    return metrics[0];
                },
                () -> metrics[0].getBeanAccessStats());
    }
}
