package edu.course.minispring.tests.framework.lifecycle;

import edu.course.minispring.api.ScopeType;
import edu.course.minispring.context.MiniApplicationContext;
import edu.course.minispring.exception.ErrorCode;
import edu.course.minispring.exception.MiniSpringException;
import edu.course.minispring.tests.framework.scope.ContainerTestSupport;
import edu.course.minispring.tests.framework.scope.ContainerTestSupport.OrderedBean;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static edu.course.minispring.tests.framework.scope.ContainerTestSupport.newContext;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** T08 on the real A context/factory with B's real lifecycle manager and scopes. */
class LifecycleContainerTest {
    @BeforeEach
    void resetFixtures() {
        ContainerTestSupport.resetAll();
    }

    @Test
    void t08SingletonsAreDestroyedInReverseInitializationOrder() {
        try (MiniApplicationContext context = newContext()) {
            context.register("a", OrderedBean.class, ScopeType.SINGLETON);
            context.register("b", OrderedBean.class, ScopeType.SINGLETON);
            context.register("c", OrderedBean.class, ScopeType.SINGLETON);
            context.start();

            context.getBean("a");
            context.getBean("b");
            context.getBean("c");

            assertEquals(List.of("init-0", "init-1", "init-2"), OrderedBean.events);
        }

        assertEquals(List.of(
                "init-0", "init-1", "init-2",
                "destroy-2", "destroy-1", "destroy-0"), OrderedBean.events);
    }

    @Test
    void t08CloseIsIdempotent() {
        MiniApplicationContext context = newContext();
        context.register("a", OrderedBean.class, ScopeType.SINGLETON);
        context.start();
        context.getBean("a");

        context.close();
        context.close();

        assertEquals(List.of("init-0", "destroy-0"), OrderedBean.events);
    }

    @Test
    void t08DestroyFailureDoesNotStopRemainingCleanupAndIsReported() {
        OrderedBean.failDestroyAt = 1;
        MiniApplicationContext context = newContext();
        context.register("a", OrderedBean.class, ScopeType.SINGLETON);
        context.register("b", OrderedBean.class, ScopeType.SINGLETON);
        context.register("c", OrderedBean.class, ScopeType.SINGLETON);
        context.start();
        context.getBean("a");
        context.getBean("b");
        context.getBean("c");

        MiniSpringException error = assertThrows(MiniSpringException.class, context::close);

        assertEquals(ErrorCode.LIFECYCLE_FAILED, error.getCode());
        assertEquals(List.of(
                "init-0", "init-1", "init-2",
                "destroy-2", "destroy-1", "destroy-0"), OrderedBean.events);
        assertDoesNotThrow(context::close);
    }
}
