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

/**
 * T03 真实容器测试：使用 A 的 Context/Factory 与 B 的真实 PrototypeScope/Lifecycle。
 *
 * <p>验证每次获取都创建并初始化新对象、容器关闭不销毁原型，
 * 以及单例注入原型时只持有创建当时那个对象（不随每次业务调用刷新）。</p>
 */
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
