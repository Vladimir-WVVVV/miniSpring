package edu.course.minispring.tests.business.command;

import edu.course.demo.library.api.LibraryOperations;
import edu.course.demo.library.app.LibraryApplication;
import edu.course.demo.library.command.BorrowCommand;
import edu.course.demo.library.command.CommandExecutor;
import edu.course.demo.library.command.CommandResult;
import edu.course.demo.library.command.ReturnCommand;
import edu.course.demo.library.domain.Book;
import edu.course.demo.library.domain.BorrowRecord;
import edu.course.demo.library.domain.BorrowRequest;
import edu.course.demo.library.domain.BorrowerType;
import edu.course.demo.library.event.AuditListener;
import edu.course.demo.library.event.DefaultBorrowEventPublisher;
import edu.course.demo.library.exception.BorrowRejectedException;
import edu.course.demo.library.notice.EmailNoticeSender;
import edu.course.demo.library.store.LibraryStore;
import edu.course.minispring.tests.framework.metrics.MetricsTestSupport;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LibraryCommandTest {
    @Test
    void submissionIsLazyAndBorrowAndReturnExecuteInFifoOrder() {
        RecordingOperations library = new RecordingOperations();
        BorrowRequest request = new BorrowRequest("S-1", BorrowerType.STUDENT, "B-1");
        BorrowCommand borrow = new BorrowCommand(library, request);
        ReturnCommand returnBook = new ReturnCommand(library, "B-1");
        CommandExecutor executor = new CommandExecutor();

        executor.submit(borrow);
        executor.submit(returnBook);
        assertTrue(library.calls.isEmpty());
        List<CommandResult> results = executor.executeAll();

        assertEquals(List.of("borrow:B-1", "return:B-1"), library.calls);
        assertSame(request, library.lastRequest);
        assertEquals(List.of(borrow, returnBook), results.stream().map(CommandResult::command).toList());
        assertTrue(results.stream().allMatch(CommandResult::successful));
        assertTrue(results.stream().allMatch(result -> result.failure() == null));
        assertTrue(executor.executeAll().isEmpty());
        assertEquals(2, library.calls.size());
    }

    @Test
    void businessFailureIsRecordedAndLaterCommandsContinue() {
        RecordingOperations library = new RecordingOperations();
        CommandExecutor executor = new CommandExecutor();
        BorrowCommand failed = new BorrowCommand(library,
                new BorrowRequest("S-1", BorrowerType.STUDENT, "fail"));
        executor.submit(failed);
        executor.submit(new ReturnCommand(library, "B-1"));
        executor.submit(new BorrowCommand(library,
                new BorrowRequest("T-1", BorrowerType.TEACHER, "B-2")));

        List<CommandResult> results = executor.executeAll();

        assertEquals(List.of("borrow:fail", "return:B-1", "borrow:B-2"), library.calls);
        assertEquals(List.of(false, true, true), results.stream().map(CommandResult::successful).toList());
        assertSame(failed, results.getFirst().command());
        assertSame(library.failure, results.getFirst().failure());
        assertEquals("recording operation rejected borrow", results.getFirst().failure().getMessage());
        assertNull(results.get(1).failure());
        assertNull(results.get(2).failure());
    }

    @Test
    void virtualMachineErrorPropagatesAndStopsTheCurrentBatch() {
        CommandExecutor executor = new CommandExecutor();
        InternalError fatal = new InternalError("test-only VM error");
        List<String> calls = new ArrayList<>();
        executor.submit(() -> { throw fatal; });
        executor.submit(() -> calls.add("must not run"));

        assertSame(fatal, assertThrows(InternalError.class, executor::executeAll));
        assertTrue(calls.isEmpty());
    }

    @Test
    void commandsReuseRealContainerProxyRulesAndSuccessNotifications() {
        List<String> trace = new ArrayList<>();
        try (var context = MetricsTestSupport.newContext(trace::add)) {
            LibraryApplication.registerEmailBeans(context);
            context.start();
            LibraryApplication.wireListeners(context);
            LibraryStore store = context.getBean(LibraryStore.class);
            store.addBook(new Book("B-CMD", "命令模式"));
            EmailNoticeSender notices = context.getBean(EmailNoticeSender.class);
            AuditListener audit = new AuditListener();
            context.getBean(DefaultBorrowEventPublisher.class).addListener(audit);
            LibraryOperations library = context.getBean(LibraryOperations.class);
            assertTrue(Proxy.isProxyClass(library.getClass()));
            long requestsBeforeCommands = context.getBeanAccessStats().totalRequests();

            CommandExecutor executor = new CommandExecutor();
            executor.submit(new BorrowCommand(library,
                    new BorrowRequest("S-1", BorrowerType.STUDENT, "B-CMD")));
            executor.submit(new BorrowCommand(library,
                    new BorrowRequest("S-2", BorrowerType.STUDENT, "B-CMD")));
            executor.submit(new ReturnCommand(library, "B-CMD"));
            executor.submit(new BorrowCommand(library,
                    new BorrowRequest("T-1", BorrowerType.TEACHER, "B-CMD")));
            executor.submit(new ReturnCommand(library, "B-CMD"));
            assertEquals(0, store.recordCount());
            assertEquals(0, notices.sendCount());
            assertEquals(0, audit.count());
            assertTrue(trace.isEmpty());

            List<CommandResult> results = executor.executeAll();

            assertEquals(List.of(true, false, true, true, true),
                    results.stream().map(CommandResult::successful).toList());
            assertInstanceOf(BorrowRejectedException.class, results.get(1).failure());
            assertEquals(2, store.recordCount());
            assertEquals(List.of(14, 30), store.records().stream().map(BorrowRecord::loanDays).toList());
            assertEquals(List.of("S-1", "T-1"), store.records().stream().map(BorrowRecord::borrowerId).toList());
            assertTrue(store.findBook("B-CMD").isAvailable());
            assertEquals(2, notices.sendCount());
            assertEquals(List.of("S-1", "T-1"),
                    notices.sentNotices().stream().map(notice -> notice.recipient()).toList());
            assertEquals(2, audit.count());
            assertEquals(store.records(), audit.records());
            List<String> oneInvocation = List.of("log-enter", "timer-start", "target", "timer-end", "log-exit");
            assertEquals(List.of(oneInvocation, oneInvocation, oneInvocation).stream().flatMap(List::stream).toList(), trace);
            assertEquals(requestsBeforeCommands, context.getBeanAccessStats().totalRequests());
        }
    }

    /** Unit-test receiver only; real rules and observers are exercised separately above. */
    private static final class RecordingOperations implements LibraryOperations {
        final List<String> calls = new ArrayList<>();
        final IllegalStateException failure = new IllegalStateException("recording operation rejected borrow");
        BorrowRequest lastRequest;

        @Override
        public BorrowRecord borrow(BorrowRequest request) {
            calls.add("borrow:" + request.bookId());
            lastRequest = request;
            if (request.bookId().equals("fail")) {
                throw failure;
            }
            return new BorrowRecord(request.borrowerId(), request.bookId(), 1);
        }

        @Override
        public void returnBook(String bookId) {
            calls.add("return:" + bookId);
        }
    }
}
