package edu.course.minispring.tests.framework.aop;

import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.api.BeanAccessStats;
import edu.course.minispring.api.ScopeType;
import edu.course.minispring.context.MiniApplicationContext;
import edu.course.minispring.exception.ErrorCode;
import edu.course.minispring.exception.MiniSpringException;
import edu.course.minispring.internal.aop.JdkProxyFactory;
import edu.course.minispring.internal.beans.ManagedBean;
import edu.course.minispring.internal.lifecycle.DefaultLifecycleManager;
import edu.course.minispring.internal.scope.PrototypeScope;
import edu.course.minispring.internal.scope.Scope;
import edu.course.minispring.internal.scope.SingletonScope;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** T09-T11 and C-specific AOP boundary tests. */
public class JdkProxyFactoryTest {
    @Test
    void monitoredInterfaceMethodUsesRequiredChainAndInvokesTargetOnce() {
        List<String> trace = new ArrayList<>();
        MonitoredService target = new MonitoredService();
        Service exposed = (Service) new JdkProxyFactory(trace::add).createProxyIfNeeded(target);

        assertEquals("hello:mini", exposed.greet("mini"));
        assertEquals(1, target.greetCalls.get());
        assertEquals(List.of("log-enter", "timer-start", "target", "timer-end", "log-exit"), trace);
    }

    @Test
    void unmonitoredInterfaceMethodBypassesEnhancement() {
        List<String> trace = new ArrayList<>();
        MonitoredService target = new MonitoredService();
        Service exposed = (Service) new JdkProxyFactory(trace::add).createProxyIfNeeded(target);

        assertEquals("plain", exposed.plain());
        assertEquals(1, target.plainCalls.get());
        assertTrue(trace.isEmpty());
    }

    @Test
    void eachProxyCallGetsAnIndependentInvocationContext() {
        List<String> trace = new ArrayList<>();
        Service exposed = (Service) new JdkProxyFactory(trace::add)
                .createProxyIfNeeded(new MonitoredService());

        assertEquals("hello:first", exposed.greet("first"));
        assertEquals("hello:second", exposed.greet("second"));

        assertEquals(List.of(
                "log-enter", "timer-start", "target", "timer-end", "log-exit",
                "log-enter", "timer-start", "target", "timer-end", "log-exit"), trace);
    }

    @Test
    void originalBusinessExceptionPropagatesAndBothFinallyStepsRun() {
        List<String> trace = new ArrayList<>();
        IllegalStateException expected = new IllegalStateException("business failure");
        ThrowingService target = new ThrowingService(expected);
        Service exposed = (Service) new JdkProxyFactory(trace::add).createProxyIfNeeded(target);

        IllegalStateException actual = assertThrows(IllegalStateException.class, exposed::fail);

        assertSame(expected, actual);
        assertEquals(1, target.calls.get());
        assertEquals(List.of("log-enter", "timer-start", "target", "timer-end", "log-exit"), trace);
    }

    @Test
    void monitoredTargetWithoutInterfaceReportsConfigurationError() {
        MiniSpringException failure = assertThrows(MiniSpringException.class,
                () -> new JdkProxyFactory().createProxyIfNeeded(new NoInterfaceMonitoredService()));

        assertEquals(ErrorCode.AOP_CONFIGURATION_ERROR, failure.getCode());
    }

    @Test
    void contextInjectsExposedProxyAndConcreteLookupFailsClearly() {
        List<String> trace = new ArrayList<>();
        JdkProxyFactory proxies = new JdkProxyFactory(trace::add);
        Map<ScopeType, Scope> scopes = Map.of(
                ScopeType.SINGLETON, new SingletonScope(),
                ScopeType.PROTOTYPE, new PrototypeScope());
        MiniApplicationContext context = new MiniApplicationContext(
                scopes,
                new DefaultLifecycleManager(),
                proxies,
                raw -> raw,
                () -> new BeanAccessStats(0, 0, 0));
        context.register("service", MonitoredService.class, ScopeType.SINGLETON);
        context.register("client", ServiceClient.class, ScopeType.SINGLETON);
        context.start();

        Service service = context.getBean(Service.class);
        ServiceClient client = context.getBean(ServiceClient.class);

        assertInstanceOf(java.lang.reflect.Proxy.class, service);
        assertSame(service, client.service);
        assertEquals("hello:client", client.call());
        assertEquals(1, trace.size() / 5);

        MiniSpringException failure = assertThrows(MiniSpringException.class,
                () -> context.getBean(MonitoredService.class));
        assertEquals(ErrorCode.TYPE_MISMATCH, failure.getCode());
        context.close();
    }

    public interface Service {
        String greet(String name);

        String plain();

        String fail();
    }

    public static class MonitoredService implements Service {
        final AtomicInteger greetCalls = new AtomicInteger();
        final AtomicInteger plainCalls = new AtomicInteger();

        public MonitoredService() {
        }

        @Override
        @Monitored
        public String greet(String name) {
            greetCalls.incrementAndGet();
            return "hello:" + name;
        }

        @Override
        public String plain() {
            plainCalls.incrementAndGet();
            return "plain";
        }

        @Override
        public String fail() {
            return "unused";
        }
    }

    public static class ThrowingService implements Service {
        private final RuntimeException failure;
        final AtomicInteger calls = new AtomicInteger();

        public ThrowingService() {
            this(new IllegalStateException("default failure"));
        }

        ThrowingService(RuntimeException failure) {
            this.failure = failure;
        }

        @Override
        public String greet(String name) {
            return name;
        }

        @Override
        public String plain() {
            return "plain";
        }

        @Override
        @Monitored
        public String fail() {
            calls.incrementAndGet();
            throw failure;
        }
    }

    public static class NoInterfaceMonitoredService {
        public NoInterfaceMonitoredService() {
        }

        @Monitored
        public void monitored() {
        }
    }

    public static class ServiceClient {
        final Service service;

        public ServiceClient(Service service) {
            this.service = service;
        }

        String call() {
            return service.greet("client");
        }
    }
}
