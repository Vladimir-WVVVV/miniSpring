package edu.course.minispring.tests.framework.scope;

import edu.course.minispring.annotation.Destroy;
import edu.course.minispring.annotation.Init;
import edu.course.minispring.internal.beans.ManagedBean;
import edu.course.minispring.internal.lifecycle.DefaultLifecycleManager;
import edu.course.minispring.internal.scope.PrototypeScope;
import edu.course.minispring.internal.scope.Scope;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** T03 and prototype-scope boundary behavior, without the application context. */
public class PrototypeScopeTest {
    private final Scope scope = new PrototypeScope();

    @Test
    void createsNewObjectForEveryRequest() {
        AtomicInteger creations = new AtomicInteger();
        Supplier<ManagedBean> creator = countingCreator(creations);

        ManagedBean first = scope.get("task", creator);
        ManagedBean second = scope.get("task", creator);

        assertNotSame(first, second);
        assertNotSame(first.exposedObject(), second.exposedObject());
        assertEquals(2, creations.get());
    }

    @Test
    void clearDoesNotAffectLaterCreations() {
        AtomicInteger creations = new AtomicInteger();
        Supplier<ManagedBean> creator = countingCreator(creations);

        ManagedBean first = scope.get("task", creator);
        scope.clear();
        ManagedBean second = scope.get("task", creator);

        assertNotSame(first.exposedObject(), second.exposedObject());
        assertEquals(2, creations.get());
    }

    @Test
    void creationFailurePropagatesWithoutLeavingState() {
        AtomicInteger attempts = new AtomicInteger();
        Supplier<ManagedBean> creator = () -> {
            if (attempts.incrementAndGet() == 1) {
                throw new IllegalStateException("boom");
            }
            return managed(new Object());
        };

        assertThrows(IllegalStateException.class, () -> scope.get("recoverable", creator));

        ManagedBean recovered = scope.get("recoverable", creator);

        assertEquals(2, attempts.get());
        assertEquals(recovered.exposedObject(), recovered.target());
    }

    @Test
    void everyCreatedPrototypeIsInitializedButNeverDestroyedByContainer() {
        List<String> events = new ArrayList<>();
        DefaultLifecycleManager lifecycle = new DefaultLifecycleManager();
        Supplier<ManagedBean> creator = () -> {
            RecordingBean bean = new RecordingBean(events);
            lifecycle.initialize("prototype", bean);
            return managed(bean);
        };

        ManagedBean first = scope.get("prototype", creator);
        ManagedBean second = scope.get("prototype", creator);

        assertNotSame(first.exposedObject(), second.exposedObject());
        assertEquals(List.of("init", "init"), events);

        lifecycle.close();

        assertEquals(List.of("init", "init"), events);
    }

    private static Supplier<ManagedBean> countingCreator(AtomicInteger counter) {
        return () -> {
            counter.incrementAndGet();
            return managed(new Object());
        };
    }

    private static ManagedBean managed(Object target) {
        return new ManagedBean(target, target);
    }

    public static final class RecordingBean {
        private final List<String> events;

        private RecordingBean(List<String> events) {
            this.events = events;
        }

        @Init
        public void init() {
            events.add("init");
        }

        @Destroy
        public void destroy() {
            events.add("destroy");
        }
    }
}
