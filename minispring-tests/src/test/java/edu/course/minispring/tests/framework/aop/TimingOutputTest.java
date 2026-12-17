package edu.course.minispring.tests.framework.aop;

import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.internal.aop.JdkProxyFactory;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

@ResourceLock(Resources.SYSTEM_OUT)
class TimingOutputTest {
    private static final List<String> TRACE =
            List.of("log-enter", "timer-start", "target", "timer-end", "log-exit");

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void elapsedNanosIsPrintedOnSuccessAndFailureWithoutChangingTrace(boolean businessFails) {
        List<String> trace = new ArrayList<>();
        TimedTarget target = new TimedTarget();
        TimedOperation proxy = (TimedOperation) new JdkProxyFactory(trace::add).createProxyIfNeeded(target);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream original = System.out;
        try (PrintStream capture = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            assertBusinessResult(target, proxy, businessFails);
        } finally {
            System.setOut(original);
        }
        assertTrue(bytes.toString(StandardCharsets.UTF_8).matches("elapsedNanos=\\d+\\R"));
        assertEquals(TRACE, trace);
        assertEquals(1, target.calls);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void outputFailureCannotReplaceBusinessReturnOrException(boolean businessFails) {
        List<String> trace = new ArrayList<>();
        TimedTarget target = new TimedTarget();
        TimedOperation proxy = (TimedOperation) new JdkProxyFactory(trace::add).createProxyIfNeeded(target);
        PrintStream original = System.out;
        try (PrintStream broken = new PrintStream(new ByteArrayOutputStream()) {
            @Override
            public void println(String value) {
                throw new IllegalStateException("test output failure");
            }
        }) {
            System.setOut(broken);
            assertBusinessResult(target, proxy, businessFails);
        } finally {
            System.setOut(original);
        }
        assertEquals(TRACE, trace);
        assertEquals(1, target.calls);
    }

    private void assertBusinessResult(TimedTarget target, TimedOperation proxy, boolean businessFails) {
        if (businessFails) {
            assertSame(target.failure, assertThrows(IllegalArgumentException.class, () -> proxy.execute(true)));
        } else {
            assertSame(target.result, proxy.execute(false));
        }
    }

    public interface TimedOperation {
        Object execute(boolean fail);
    }

    public static class TimedTarget implements TimedOperation {
        final Object result = new Object();
        final IllegalArgumentException failure = new IllegalArgumentException("business failure");
        int calls;

        @Override
        @Monitored
        public Object execute(boolean fail) {
            calls++;
            if (fail) {
                throw failure;
            }
            return result;
        }
    }
}
