package edu.course.minispring.internal.scope;

import edu.course.minispring.internal.beans.ManagedBean;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * SINGLETON strategy: create on first request and cache the final exposed object.
 *
 * <p>Single-threaded use only. A failed creator call is never cached.</p>
 */
public final class SingletonScope implements Scope {
    private final Map<String, ManagedBean> singletons = new HashMap<>();

    @Override
    public ManagedBean get(String beanName, Supplier<ManagedBean> creator) {
        ManagedBean cached = singletons.get(beanName);
        if (cached != null) {
            return cached;
        }

        // Do not use computeIfAbsent: the creator may recursively resolve dependencies
        // and modify this same map while the outer lookup is still in progress.
        ManagedBean created = creator.get();
        singletons.put(beanName, created);
        return created;
    }

    @Override
    public void clear() {
        singletons.clear();
    }
}
