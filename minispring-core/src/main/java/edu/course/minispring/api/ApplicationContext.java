package edu.course.minispring.api;

/**
 * Public application contract. Owner: A.
 * No concrete container is implemented in stage zero.
 */
public interface ApplicationContext extends BeanFactory, AutoCloseable {
    /** Record metadata only; permitted in NEW state. */
    void register(String name, Class<?> type, ScopeType scope);

    /** Transition to RUNNING; does not eagerly instantiate beans. */
    void start();

    /** Reading a snapshot must not count as a lookup. */
    BeanAccessStats getBeanAccessStats();

    /** Idempotent cleanup of successfully initialized singleton targets. */
    @Override
    void close();
}
