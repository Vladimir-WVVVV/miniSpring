package edu.course.minispring.tests.framework.metrics;

import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.api.BeanAccessStats;
import edu.course.minispring.api.ScopeType;
import edu.course.minispring.exception.ErrorCode;
import edu.course.minispring.exception.MiniSpringException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static edu.course.minispring.tests.framework.metrics.MetricsTestSupport.newContext;
import static org.junit.jupiter.api.Assertions.*;

/** T12/T13 with the real context, DI, scopes, lifecycle, AOP and statistics. */
class MetricsContainerTest {
    @Test
    void t12RealContainerCountsTwoSuccessesAndOneFailure() {
        try (var context = newContext(ignored -> { })) {
            context.register("leaf", Leaf.class, ScopeType.SINGLETON);
            context.start();
            Object first = context.getBean("leaf");
            assertSame(first, context.getBean(Leaf.class));
            MiniSpringException failure = assertThrows(MiniSpringException.class,
                    () -> context.getBean("missing"));
            assertEquals(ErrorCode.BEAN_NOT_FOUND, failure.getCode());
            assertEquals(new BeanAccessStats(3, 2, 1), context.getBeanAccessStats());
        }
    }

    @Test
    void t13RecursiveDependenciesAndMethodCallsDoNotCountAndScopesKeepTheirSemantics() {
        List<String> trace = new ArrayList<>();
        try (var context = newContext(trace::add)) {
            context.register("leaf", Leaf.class, ScopeType.SINGLETON);
            context.register("worker", Worker.class, ScopeType.PROTOTYPE);
            context.register("client", Client.class, ScopeType.SINGLETON);
            context.start();

            Client client = context.getBean(Client.class);
            assertEquals(new BeanAccessStats(1, 1, 0), context.getBeanAccessStats(),
                    "client -> worker -> leaf creates three targets but counts one external request");
            assertSame(client, context.getBean("client"));
            Work first = context.getBean(Work.class);
            Work second = (Work) context.getBean("worker");
            assertNotSame(first, second);
            assertNotSame(first, client.work);
            assertNotSame(second, client.work);
            assertTrue(Proxy.isProxyClass(client.work.getClass()));
            assertTrue(Proxy.isProxyClass(first.getClass()));
            assertTrue(Proxy.isProxyClass(second.getClass()));
            assertTrue(trace.isEmpty());

            assertEquals("done", client.work.execute());
            assertEquals("done", first.execute());
            assertEquals("done", second.execute());
            assertEquals(3, trace.stream().filter("target"::equals).count());
            assertEquals(List.of(
                    "log-enter", "timer-start", "target", "timer-end", "log-exit",
                    "log-enter", "timer-start", "target", "timer-end", "log-exit",
                    "log-enter", "timer-start", "target", "timer-end", "log-exit"), trace);
            assertEquals(new BeanAccessStats(4, 4, 0), context.getBeanAccessStats());
        }
    }

    @Test
    void bothLookupFormsBeforeStartAndAfterCloseCountAsFailures() {
        try (var context = newContext(ignored -> { })) {
            context.register("leaf", Leaf.class, ScopeType.SINGLETON);
            assertInvalidState(() -> context.getBean("leaf"));
            assertInvalidState(() -> context.getBean(Leaf.class));
            context.start();
            context.getBean(Leaf.class);
            context.close();
            assertInvalidState(() -> context.getBean("leaf"));
            assertInvalidState(() -> context.getBean(Leaf.class));
            assertEquals(new BeanAccessStats(5, 1, 4), context.getBeanAccessStats());
        }
    }

    @Test
    void registerStartCloseAndSnapshotsNeverCount() {
        try (var context = newContext(ignored -> { })) {
            BeanAccessStats zero = new BeanAccessStats(0, 0, 0);
            assertEquals(zero, context.getBeanAccessStats());
            context.register("leaf", Leaf.class, ScopeType.SINGLETON);
            context.start();
            assertEquals(zero, context.getBeanAccessStats());
            context.close();
            context.close();
            assertEquals(zero, context.getBeanAccessStats());
        }
    }

    @Test
    void concreteProxyTypeMismatchIsAFailedLookupAndDoesNotExposeTheTarget() {
        try (var context = newContext(ignored -> { })) {
            context.register("leaf", Leaf.class, ScopeType.SINGLETON);
            context.register("worker", Worker.class, ScopeType.SINGLETON);
            context.start();
            Work proxy = context.getBean(Work.class);
            MiniSpringException failure = assertThrows(MiniSpringException.class,
                    () -> context.getBean(Worker.class));
            assertEquals(ErrorCode.TYPE_MISMATCH, failure.getCode());
            assertSame(proxy, context.getBean("worker"));
            assertEquals(new BeanAccessStats(3, 2, 1), context.getBeanAccessStats());
        }
    }

    private static void assertInvalidState(org.junit.jupiter.api.function.Executable lookup) {
        assertEquals(ErrorCode.INVALID_STATE, assertThrows(MiniSpringException.class, lookup).getCode());
    }

    public interface Work {
        String execute();
    }

    public static final class Leaf {
        public Leaf() { }
    }

    public static final class Worker implements Work {
        private final Leaf leaf;

        public Worker(Leaf leaf) { this.leaf = leaf; }

        @Override
        @Monitored
        public String execute() { return leaf == null ? "missing" : "done"; }
    }

    public static final class Client {
        final Work work;
        public Client(Work work) { this.work = work; }
    }
}
