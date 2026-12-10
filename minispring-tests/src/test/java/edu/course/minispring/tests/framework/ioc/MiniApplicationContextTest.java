package edu.course.minispring.tests.framework.ioc;

import edu.course.minispring.api.BeanAccessStats;
import edu.course.minispring.api.ScopeType;
import edu.course.minispring.context.MiniApplicationContext;
import edu.course.minispring.exception.ErrorCode;
import edu.course.minispring.exception.MiniSpringException;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static edu.course.minispring.tests.framework.ioc.IocTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Real A context/factory/registry, but all B/C/D collaborators are test-only doubles. */
class MiniApplicationContextTest {
    private final Harness h = new Harness();

    @BeforeEach
    void resetCounter() {
        Store.constructions = 0;
    }

    @Test
    void registerAndStartAreLazyAndRepeatedStartIsRejected() {
        try (MiniApplicationContext context = h.context()) {
            context.register("store", Store.class, ScopeType.SINGLETON);
            assertEquals(0, Store.constructions);
            assertTrue(h.lifecycle.calls.isEmpty());
            context.start();
            assertEquals(0, Store.constructions);
            assertTrue(h.lifecycle.calls.isEmpty());
            assertEquals(ErrorCode.INVALID_STATE,
                    assertThrows(MiniSpringException.class, context::start).getCode());
            assertInstanceOf(Store.class, context.getBean("store"));
            assertEquals(1, Store.constructions);
        }
    }

    @Test
    void duplicateRegistrationIsRejectedWithoutOverwritingTheOriginal() {
        try (MiniApplicationContext context = h.context()) {
            context.register("one", GreetingOne.class, ScopeType.SINGLETON);
            assertEquals(ErrorCode.DUPLICATE_BEAN, assertThrows(MiniSpringException.class,
                    () -> context.register("one", GreetingTwo.class, ScopeType.SINGLETON)).getCode());
            context.start();
            assertEquals("one", context.getBean(Greeting.class).hello());
        }
    }

    @Test
    void registrationIsForbiddenAfterStartAndAfterClose() {
        MiniApplicationContext context = h.context();
        context.start();
        assertEquals(ErrorCode.INVALID_STATE, assertThrows(MiniSpringException.class,
                () -> context.register("store", Store.class, ScopeType.SINGLETON)).getCode());
        context.close();
        assertEquals(ErrorCode.INVALID_STATE, assertThrows(MiniSpringException.class,
                () -> context.register("store", Store.class, ScopeType.SINGLETON)).getCode());
        assertEquals(0, Store.constructions);
    }

    @Test
    void stateFailuresReachTheExternalDecoratorExactlyOnceForBothLookupForms() {
        MiniApplicationContext context = h.context();
        assertEquals(new BeanAccessStats(0, 0, 0), context.getBeanAccessStats());
        assertStateRejection(() -> context.getBean("store"));
        assertStateRejection(() -> context.getBean(Store.class));
        assertEquals(new BeanAccessStats(2, 0, 2), context.getBeanAccessStats());
        context.register("store", Store.class, ScopeType.SINGLETON);
        context.start();
        assertEquals(new BeanAccessStats(2, 0, 2), context.getBeanAccessStats());
        assertSame(context.getBean("store"), context.getBean(Store.class));
        context.close();
        assertStateRejection(() -> context.getBean("store"));
        assertStateRejection(() -> context.getBean(Store.class));
        assertEquals(new BeanAccessStats(6, 2, 4), context.getBeanAccessStats());
        assertEquals(new BeanAccessStats(6, 2, 4), context.getBeanAccessStats());
        assertEquals(1, Store.constructions);
    }

    @Test
    void recursiveDependencyLookupsBypassTheExternalDecorator() {
        try (MiniApplicationContext context = h.context()) {
            context.register("store", Store.class, ScopeType.SINGLETON);
            context.register("client", Client.class, ScopeType.SINGLETON);
            context.start();
            Client client = context.getBean(Client.class);
            BeanAccessStats firstSnapshot = context.getBeanAccessStats();
            assertEquals(new BeanAccessStats(1, 1, 0), firstSnapshot);
            assertSame(client.store, context.getBean("store"));
            assertEquals(new BeanAccessStats(2, 2, 0), context.getBeanAccessStats());
            assertEquals(new BeanAccessStats(1, 1, 0), firstSnapshot);
        }
    }

    @Test
    void closeIsIdempotentAndReleasesCachesEvenWhenLifecycleCleanupFails() {
        MiniApplicationContext context = h.context();
        context.register("one", GreetingOne.class, ScopeType.SINGLETON);
        context.register("store", Store.class, ScopeType.PROTOTYPE);
        context.start();
        context.getBean("one");
        context.getBean("store");
        var original = new IllegalStateException("lifecycle close failed");
        h.lifecycle.closeFailure = original;
        assertSame(original, assertThrows(IllegalStateException.class, context::close));
        assertTrue(h.singleton.cache.isEmpty());
        assertEquals(1, h.singleton.clears);
        assertEquals(1, h.prototype.clears);
        assertStateRejection(() -> context.getBean(Greeting.class));
        assertDoesNotThrow(context::close);
        assertEquals(1, h.lifecycle.closes);
        assertEquals(1, h.singleton.clears);
        assertEquals(1, h.prototype.clears);
        assertEquals(ErrorCode.INVALID_STATE,
                assertThrows(MiniSpringException.class, context::start).getCode());
    }

    @Test
    void cleanupFailuresDoNotPreventTheOtherScopeFromBeingCleared() {
        MiniApplicationContext context = h.context();
        var original = new IllegalStateException("lifecycle failed");
        var singletonFailure = new IllegalArgumentException("singleton clear failed");
        var prototypeFailure = new IllegalArgumentException("prototype clear failed");
        h.lifecycle.closeFailure = original;
        h.singleton.clearFailure = singletonFailure;
        h.prototype.clearFailure = prototypeFailure;
        assertSame(original, assertThrows(IllegalStateException.class, context::close));
        assertEquals(Set.of(singletonFailure, prototypeFailure),
                Arrays.stream(original.getSuppressed()).collect(Collectors.toSet()));
        assertEquals(1, h.singleton.clears);
        assertEquals(1, h.prototype.clears);
        assertDoesNotThrow(context::close);
    }

    @Test
    void closingBeforeStartIsSafeAndPermanentlyRejectsAccess() {
        MiniApplicationContext context = h.context();
        context.register("store", Store.class, ScopeType.SINGLETON);
        context.close();
        context.close();
        assertEquals(0, Store.constructions);
        assertEquals(1, h.lifecycle.closes);
        assertEquals(ErrorCode.INVALID_STATE,
                assertThrows(MiniSpringException.class, context::start).getCode());
        assertStateRejection(() -> context.getBean("store"));
        assertEquals(new BeanAccessStats(1, 0, 1), context.getBeanAccessStats());
    }

    @Test
    void collaboratorFailureIsNotRewrappedByContextAndDoesNotDisableUnrelatedLookup() {
        var original = new IllegalStateException("exposure fixture rejected store");
        try (MiniApplicationContext context = h.context(target -> {
            if (target instanceof Store) {
                throw original;
            }
            return target;
        })) {
            context.register("store", Store.class, ScopeType.SINGLETON);
            context.register("one", GreetingOne.class, ScopeType.SINGLETON);
            context.start();
            assertSame(original, assertThrows(IllegalStateException.class, () -> context.getBean("store")));
            assertEquals("one", context.getBean(Greeting.class).hello());
            assertEquals(new BeanAccessStats(2, 1, 1), context.getBeanAccessStats());
        }
    }

    private void assertStateRejection(org.junit.jupiter.api.function.Executable action) {
        assertEquals(ErrorCode.INVALID_STATE, assertThrows(MiniSpringException.class, action).getCode());
    }
}
