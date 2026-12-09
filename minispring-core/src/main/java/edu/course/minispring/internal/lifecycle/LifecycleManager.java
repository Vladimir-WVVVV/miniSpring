package edu.course.minispring.internal.lifecycle;

/** Raw-target lifecycle contract only. Owner: B. */
public interface LifecycleManager extends AutoCloseable {
    /** Validate and invoke initialization on a newly constructed target. */
    void initialize(String beanName, Object target);

    /** Track an initialized singleton before proxy creation, preserving completion order. */
    void registerSingleton(String beanName, Object initializedTarget);

    /** Remove and destroy a tracked target after proxy creation failure, at most once. */
    void destroySingleton(String beanName);

    /** Reverse-order destruction; continue after failures, report them and release references. */
    @Override
    void close();
}
