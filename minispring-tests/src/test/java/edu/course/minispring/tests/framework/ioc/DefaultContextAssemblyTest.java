package edu.course.minispring.tests.framework.ioc;

import edu.course.minispring.annotation.Destroy;
import edu.course.minispring.annotation.Init;
import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.api.BeanAccessStats;
import edu.course.minispring.api.ScopeType;
import edu.course.minispring.context.MiniApplicationContext;
import edu.course.minispring.exception.ErrorCode;
import edu.course.minispring.exception.MiniSpringException;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DefaultContextAssemblyTest {
    @Test
    void defaultsWireRealScopesLifecycleProxyAndTheMatchingMetricsSnapshot() {
        MiniApplicationContext context = new MiniApplicationContext();
        try {
            context.register("probe", Probe.class, ScopeType.SINGLETON);
            context.register("operation", ManagedOperation.class, ScopeType.SINGLETON);
            context.register("transient", TransientBean.class, ScopeType.PROTOTYPE);
            assertEquals(ErrorCode.INVALID_STATE, assertThrows(MiniSpringException.class,
                    () -> context.getBean(Operation.class)).getCode());
            context.start();

            Probe probe = context.getBean(Probe.class);
            Operation operation = context.getBean(Operation.class);
            assertTrue(Proxy.isProxyClass(operation.getClass()));
            assertSame(operation, context.getBean("operation"));
            assertEquals("ok", operation.execute());
            assertEquals(1, probe.serviceInit);
            assertNotSame(context.getBean(TransientBean.class), context.getBean(TransientBean.class));
            assertEquals(2, probe.prototypeInit);
            assertEquals(new BeanAccessStats(6, 5, 1), context.getBeanAccessStats());

            context.close();
            context.close();
            assertEquals(1, probe.serviceDestroy);
            assertEquals(1, probe.closes);
            assertEquals(0, probe.prototypeDestroy);
            assertEquals(ErrorCode.INVALID_STATE, assertThrows(MiniSpringException.class,
                    () -> context.getBean("operation")).getCode());
            assertEquals(new BeanAccessStats(7, 5, 2), context.getBeanAccessStats());
        } finally {
            context.close();
        }
    }

    @Test
    void separateContextsDoNotShareCachesLifecycleOrCounters() {
        try (MiniApplicationContext first = new MiniApplicationContext();
             MiniApplicationContext second = new MiniApplicationContext()) {
            first.register("probe", Probe.class, ScopeType.SINGLETON);
            second.register("probe", Probe.class, ScopeType.SINGLETON);
            first.start();
            second.start();
            Probe left = first.getBean(Probe.class);
            Probe right = second.getBean(Probe.class);
            assertNotSame(left, right);
            assertSame(left, first.getBean(Probe.class));
            assertEquals(new BeanAccessStats(2, 2, 0), first.getBeanAccessStats());
            assertEquals(new BeanAccessStats(1, 1, 0), second.getBeanAccessStats());
            first.close();
            assertEquals(1, left.closes);
            assertEquals(0, right.closes);
            assertSame(right, second.getBean(Probe.class));
            assertEquals(new BeanAccessStats(2, 2, 0), second.getBeanAccessStats());
            second.close();
            assertEquals(1, right.closes);
        }
    }

    public interface Operation {
        String execute();
    }

    public static class Probe {
        int serviceInit;
        int serviceDestroy;
        int prototypeInit;
        int prototypeDestroy;
        int closes;

        public Probe() {
        }

        @Destroy
        public void close() {
            closes++;
        }
    }

    public static class ManagedOperation implements Operation {
        private final Probe probe;

        public ManagedOperation(Probe probe) {
            this.probe = probe;
        }

        @Init
        public void initialize() {
            probe.serviceInit++;
        }

        @Destroy
        public void destroy() {
            probe.serviceDestroy++;
        }

        @Override
        @Monitored
        public String execute() {
            return "ok";
        }
    }

    public static class TransientBean {
        private final Probe probe;

        public TransientBean(Probe probe) {
            this.probe = probe;
        }

        @Init
        public void initialize() {
            probe.prototypeInit++;
        }

        @Destroy
        public void destroy() {
            probe.prototypeDestroy++;
        }
    }
}
