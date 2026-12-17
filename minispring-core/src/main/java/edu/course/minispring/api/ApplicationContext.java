package edu.course.minispring.api;

/**
 * Public application contract. Owner: A.
 * No concrete container is implemented in stage zero.
 */
public interface ApplicationContext extends BeanFactory, AutoCloseable {
    /** Record metadata only; permitted in NEW state. */
    void register(String name, Class<?> type, ScopeType scope);

    /**
     * Discover concrete classes directly annotated with {@code @Component} in the
     * given package and its subpackages, then register them as singletons.
     * Only permitted in NEW state and only scans ordinary classpath directories.
     */
    void scan(String basePackage);

    /** Transition to RUNNING; does not eagerly instantiate beans. */
    void start();

    /** Reading a snapshot must not count as a lookup. */
    BeanAccessStats getBeanAccessStats();

    /** Idempotent cleanup of successfully initialized singleton targets. */
    @Override
    void close();
}
