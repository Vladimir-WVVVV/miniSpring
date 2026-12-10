package edu.course.minispring.tests.framework.scope;

import edu.course.minispring.api.ScopeType;
import edu.course.minispring.context.MiniApplicationContext;
import edu.course.minispring.tests.framework.scope.ContainerTestSupport.PrototypeTask;
import edu.course.minispring.tests.framework.scope.ContainerTestSupport.TaskHolder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static edu.course.minispring.tests.framework.scope.ContainerTestSupport.newContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

/** T03 on the real A context/factory with B's real prototype scope and lifecycle manager. */
class PrototypeContainerTest {
    @BeforeEach
    void resetFixtures() {
        ContainerTestSupport.resetAll();
    }

    @Test
    void t03EveryRequestBuildsAndInitializesANewPrototype() {
        try (MiniApplicationContext context = newContext()) {
            context.register("task", PrototypeTask.class, ScopeType.PROTOTYPE);
            context.start();

            PrototypeTask first = context.getBean(PrototypeTask.class);
            PrototypeTask second = context.getBean(PrototypeTask.class);

            assertNotSame(first, second);
            assertEquals(2, PrototypeTask.constructions);
            assertEquals(2, PrototypeTask.inits);
        }

        assertEquals(0, PrototypeTask.destroys, "the container never destroys prototypes");
    }

    @Test
    void singletonKeepsThePrototypeObtainedAtItsOwnCreationTime() {
        try (MiniApplicationContext context = newContext()) {
            context.register("task", PrototypeTask.class, ScopeType.PROTOTYPE);
            context.register("holder", TaskHolder.class, ScopeType.SINGLETON);
            context.start();

            TaskHolder first = context.getBean(TaskHolder.class);
            TaskHolder second = context.getBean(TaskHolder.class);

            assertSame(first, second);
            assertSame(first.task(), second.task());
            assertNotSame(first.task(), context.getBean(PrototypeTask.class));
            assertEquals(2, PrototypeTask.constructions, "one injected + one direct lookup");
            assertEquals(2, PrototypeTask.inits);
        }

        assertEquals(0, PrototypeTask.destroys);
    }
}
