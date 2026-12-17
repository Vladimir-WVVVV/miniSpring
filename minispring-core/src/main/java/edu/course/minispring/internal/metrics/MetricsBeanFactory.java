package edu.course.minispring.internal.metrics;

import edu.course.minispring.api.BeanAccessStats;
import edu.course.minispring.api.BeanFactory;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Counts external lookups without changing the delegate's objects or failures. Owner: D.
 * Internal dependency resolution must continue to use the raw factory.
 * Like the container, this decorator is intended for single-threaded use.
 */
public final class MetricsBeanFactory implements BeanFactory {
    private final BeanFactory delegate;
    private long successfulRequests;
    private long failedRequests;

    public MetricsBeanFactory(BeanFactory delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
    }

    @Override
    public Object getBean(String name) {
        return measure(() -> delegate.getBean(name));
    }

    @Override
    public <T> T getBean(Class<T> type) {
        return measure(() -> delegate.getBean(type));
    }

    /** A detached immutable snapshot of completed lookups; reading it is not a lookup. */
    public BeanAccessStats getBeanAccessStats() {
        return new BeanAccessStats(successfulRequests + failedRequests, successfulRequests, failedRequests);
    }

    private <T> T measure(Supplier<T> lookup) {
        try {
            T result = lookup.get();
            successfulRequests++;
            return result;
        } catch (RuntimeException | Error failure) {
            failedRequests++;
            throw failure;
        }
    }
}
