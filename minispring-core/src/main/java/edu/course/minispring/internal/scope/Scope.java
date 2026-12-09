package edu.course.minispring.internal.scope;

import edu.course.minispring.internal.beans.ManagedBean;
import java.util.function.Supplier;

/** Strategy contract only. Implementations belong to B. Single-threaded use. */
public interface Scope {
    /**
     * SINGLETON reuses a successful result; PROTOTYPE invokes creator each time.
     * A failed creator result must never enter a singleton cache.
     */
    ManagedBean get(String beanName, Supplier<ManagedBean> creator);

    /** Clear cached references after lifecycle cleanup; does not invoke callbacks. */
    void clear();
}
