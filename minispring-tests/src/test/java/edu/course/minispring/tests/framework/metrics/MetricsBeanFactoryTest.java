package edu.course.minispring.tests.framework.metrics;

import edu.course.minispring.api.BeanAccessStats;
import edu.course.minispring.api.BeanFactory;
import edu.course.minispring.internal.metrics.MetricsBeanFactory;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MetricsBeanFactoryTest {
    @Test
    void t12TwoSuccessesAndOneFailureCountEachOverloadOnce() {
        RecordingFactory delegate = new RecordingFactory();
        MetricsBeanFactory metrics = new MetricsBeanFactory(delegate);

        assertSame(delegate.bean, metrics.getBean("bean"));
        assertSame(delegate.bean, metrics.getBean(Object.class));
        assertSame(delegate.failure, assertThrows(IllegalArgumentException.class,
                () -> metrics.getBean("missing")));

        assertEquals(new BeanAccessStats(3, 2, 1), metrics.getBeanAccessStats());
        assertEquals(List.of("bean", Object.class, "missing"), delegate.requests);
    }

    @Test
    void typedLookupFailureIsCountedAndRethrownUnchanged() {
        RecordingFactory delegate = new RecordingFactory();
        MetricsBeanFactory metrics = new MetricsBeanFactory(delegate);

        assertSame(delegate.failure, assertThrows(IllegalArgumentException.class,
                () -> metrics.getBean(String.class)));
        assertEquals(new BeanAccessStats(1, 0, 1), metrics.getBeanAccessStats());
        assertEquals(List.of(String.class), delegate.requests);
    }

    @Test
    void errorsAreCountedWithoutWrappingAndSubsequentRequestsStillWork() {
        AssertionError expected = new AssertionError("delegate error");
        BeanFactory delegate = new BeanFactory() {
            public Object getBean(String name) { throw expected; }
            public <T> T getBean(Class<T> type) { return type.cast("ok"); }
        };
        MetricsBeanFactory metrics = new MetricsBeanFactory(delegate);

        assertSame(expected, assertThrows(AssertionError.class, () -> metrics.getBean("bean")));
        assertEquals("ok", metrics.getBean(String.class));
        assertEquals(new BeanAccessStats(2, 1, 1), metrics.getBeanAccessStats());
    }

    @Test
    void snapshotsAreDetachedAndReadingThemDoesNotCount() {
        MetricsBeanFactory metrics = new MetricsBeanFactory(new RecordingFactory());
        BeanAccessStats before = metrics.getBeanAccessStats();
        metrics.getBean("bean");
        BeanAccessStats after = metrics.getBeanAccessStats();

        assertEquals(new BeanAccessStats(0, 0, 0), before);
        assertEquals(new BeanAccessStats(1, 1, 0), after);
        assertEquals(after, metrics.getBeanAccessStats());
    }

    @Test
    void decoratorsMaintainIndependentCounters() {
        RecordingFactory delegate = new RecordingFactory();
        MetricsBeanFactory first = new MetricsBeanFactory(delegate);
        MetricsBeanFactory second = new MetricsBeanFactory(delegate);
        first.getBean("bean");
        assertEquals(new BeanAccessStats(1, 1, 0), first.getBeanAccessStats());
        assertEquals(new BeanAccessStats(0, 0, 0), second.getBeanAccessStats());
    }

    @Test
    void nullDelegateIsRejectedAtConstruction() {
        assertThrows(NullPointerException.class, () -> new MetricsBeanFactory(null));
    }

    private static final class RecordingFactory implements BeanFactory {
        final Object bean = new Object();
        final IllegalArgumentException failure = new IllegalArgumentException("missing bean");
        final List<Object> requests = new ArrayList<>();

        @Override
        public Object getBean(String name) {
            requests.add(name);
            if (!"bean".equals(name)) { throw failure; }
            return bean;
        }

        @Override
        public <T> T getBean(Class<T> type) {
            requests.add(type);
            if (!type.isInstance(bean)) { throw failure; }
            return type.cast(bean);
        }
    }
}
