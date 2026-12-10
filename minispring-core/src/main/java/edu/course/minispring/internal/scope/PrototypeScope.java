package edu.course.minispring.internal.scope;

import edu.course.minispring.internal.beans.ManagedBean;
import java.util.function.Supplier;

/**
 * PROTOTYPE strategy: invoke the creator for every request and keep no references.
 *
 * <p>Single-threaded use only. The container never destroys prototype targets.</p>
 */
public final class PrototypeScope implements Scope {
    @Override
    public ManagedBean get(String beanName, Supplier<ManagedBean> creator) {
        return creator.get();
    }

    @Override
    public void clear() {
        // Prototype instances are not cached, so there is nothing to release.
    }
}
