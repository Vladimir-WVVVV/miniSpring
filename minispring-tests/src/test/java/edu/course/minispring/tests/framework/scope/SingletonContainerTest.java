package edu.course.minispring.tests.framework.scope;

import edu.course.minispring.api.ScopeType;
import edu.course.minispring.context.MiniApplicationContext;
import edu.course.minispring.exception.ErrorCode;
import edu.course.minispring.exception.MiniSpringException;
import edu.course.minispring.internal.aop.ProxyFactory;
import edu.course.minispring.tests.framework.scope.ContainerTestSupport.CleanupBean;
import edu.course.minispring.tests.framework.scope.ContainerTestSupport.FailingInitBean;
import edu.course.minispring.tests.framework.scope.ContainerTestSupport.Greeting;
import edu.course.minispring.tests.framework.scope.ContainerTestSupport.GreetingService;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static edu.course.minispring.tests.framework.scope.ContainerTestSupport.newContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** T02 on the real A context/factory with B's real singleton scope and lifecycle manager. */
class SingletonContainerTest {
    @BeforeEach
    void resetFixtures() {
        ContainerTestSupport.resetAll();
    }

    @Test
    void t02SingletonIsBuiltAndInitializedOnceAndReturnsTheSameProxy() {
        try (MiniApplicationContext context = newContext(ContainerTestSupport.jdkProxyFactory())) {
            context.register("greeting", GreetingService.class, ScopeType.SINGLETON);
            context.start();

            Greeting first = context.getBean(Greeting.class);
            Greeting second = context.getBean(Greeting.class);

            assertSame(first, second);
            assertTrue(first instanceof Greeting);
            assertNotSame(GreetingService.lastTarget, first,
                    "exposed object must be the JDK proxy, not the raw target");
            assertEquals("hello", first.hello());
            assertEquals(1, GreetingService.constructions);
            assertEquals(1, GreetingService.inits);
        }

        assertEquals(1, GreetingService.destroys, "close destroys the raw target exactly once");
    }

    @Test
    void t02InitializationFailureIsNotCachedAndRetryCreatesANewTarget() {
        try (MiniApplicationContext context = newContext()) {
            context.register("failing", FailingInitBean.class, ScopeType.SINGLETON);
            context.start();

            MiniSpringException first = assertThrows(MiniSpringException.class,
                    () -> context.getBean("failing"));
            MiniSpringException second = assertThrows(MiniSpringException.class,
                    () -> context.getBean("failing"));

            assertEquals(ErrorCode.LIFECYCLE_FAILED, first.getCode());
            assertEquals(ErrorCode.LIFECYCLE_FAILED, second.getCode());
            assertEquals(2, FailingInitBean.constructions);
            assertEquals(0, FailingInitBean.destroys);
        }
    }

    @Test
    void proxyFailureCleansUpTheInitializedTargetAndAllowsRetry() {
        AtomicInteger proxyAttempts = new AtomicInteger();
        ProxyFactory failFirst = target -> {
            if (target instanceof CleanupBean && proxyAttempts.getAndIncrement() == 0) {
                throw new IllegalStateException("proxy boom");
            }
            return target;
        };

        try (MiniApplicationContext context = newContext(failFirst)) {
            context.register("cleanup", CleanupBean.class, ScopeType.SINGLETON);
            context.start();

            IllegalStateException error = assertThrows(IllegalStateException.class,
                    () -> context.getBean("cleanup"));

            assertEquals("proxy boom", error.getMessage());
            assertEquals(1, CleanupBean.constructions);
            assertEquals(1, CleanupBean.inits);
            assertEquals(1, CleanupBean.destroys, "proxy failure must destroy the raw target once");

            Object recovered = context.getBean("cleanup");

            assertNotNull(recovered);
            assertEquals(2, CleanupBean.constructions);
            assertEquals(2, CleanupBean.inits);
            assertEquals(1, CleanupBean.destroys);
        }

        assertEquals(2, CleanupBean.destroys, "successful retry is destroyed on close");
    }
}
