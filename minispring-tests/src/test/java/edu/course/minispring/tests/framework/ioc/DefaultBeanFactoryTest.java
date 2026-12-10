package edu.course.minispring.tests.framework.ioc;

import edu.course.minispring.api.ScopeType;
import edu.course.minispring.exception.ErrorCode;
import edu.course.minispring.exception.MiniSpringException;
import edu.course.minispring.internal.beans.BeanDefinition;
import edu.course.minispring.internal.context.ContextState;
import edu.course.minispring.internal.factory.DefaultBeanFactory;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import static edu.course.minispring.tests.framework.ioc.IocTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Real A factory with test-only scope/lifecycle/exposure collaborators, not final framework integration. */
class DefaultBeanFactoryTest {
    private final Harness h = new Harness();

    @BeforeEach
    void resetCounters() {
        Store.constructions = 0;
        FlakyBean.attempts = 0;
        FlakyBean.fail = false;
    }

    private void register(String name, Class<?> type) {
        h.registry.register(new BeanDefinition(name, type, ScopeType.SINGLETON));
    }

    @Test
    void T01_nameAndInterfaceLookupReturnTheExposedBean() {
        register("one", GreetingOne.class);
        DefaultBeanFactory factory = h.factory();
        Object byName = factory.getBean("one");
        assertInstanceOf(GreetingOne.class, byName);
        assertSame(byName, factory.getBean(Greeting.class));
        assertEquals("one", factory.getBean(Greeting.class).hello());
    }

    @Test
    void T04_constructorDependencyUsesTheScopeProvidedReference() {
        register("store", Store.class);
        register("client", Client.class);
        DefaultBeanFactory factory = h.factory();
        Client client = factory.getBean(Client.class);
        assertNotNull(client.store);
        assertSame(factory.getBean(Store.class), client.store);
        assertSame(client, factory.getBean(Client.class));
        assertEquals(1, Store.constructions);
        assertEquals(List.of("init:store", "track:store", "init:client", "track:client"), h.lifecycle.calls);
    }

    @Test
    void T04_singletonReceivesItsPrototypeDependencyOnlyAtConstruction() {
        h.registry.register(new BeanDefinition("store", Store.class, ScopeType.PROTOTYPE));
        register("client", Client.class);
        DefaultBeanFactory factory = h.factory();
        Client client = factory.getBean(Client.class);
        assertSame(client.store, factory.getBean(Client.class).store);
        assertNotSame(client.store, factory.getBean(Store.class));
        assertEquals(2, Store.constructions);
        assertFalse(h.lifecycle.tracked.containsKey("store"));
    }

    @Test
    void T05_ambiguousLookupAndUnqualifiedInjectionFailBeforeCreation() {
        register("one", GreetingOne.class);
        register("two", GreetingTwo.class);
        register("client", GreetingClient.class);
        DefaultBeanFactory factory = h.factory();
        var direct = assertThrows(MiniSpringException.class, () -> factory.getBean(Greeting.class));
        assertEquals(ErrorCode.AMBIGUOUS_BEAN, direct.getCode());
        assertTrue(direct.getMessage().contains("one"));
        assertTrue(direct.getMessage().contains("two"));
        assertEquals(ErrorCode.AMBIGUOUS_BEAN,
                assertThrows(MiniSpringException.class, () -> factory.getBean(GreetingClient.class)).getCode());
        assertTrue(h.lifecycle.initialized.isEmpty());
        assertTrue(h.singleton.cache.isEmpty());
    }

    @Test
    void T06_qualifierSelectsTheExactRegisteredCandidate() {
        register("one", GreetingOne.class);
        register("two", GreetingTwo.class);
        register("client", QualifiedClient.class);
        DefaultBeanFactory factory = h.factory();
        assertSame(factory.getBean("two"), factory.getBean(QualifiedClient.class).greeting);
        assertEquals("two", factory.getBean(QualifiedClient.class).greeting.hello());
        assertFalse(h.singleton.cache.containsKey("one"));
    }

    @Test
    void T06_qualifierWithMissingNameIsNotSilentlyReplacedByType() {
        register("one", GreetingOne.class);
        register("client", MissingQualifierClient.class);
        var failure = assertThrows(MiniSpringException.class, () -> h.factory().getBean(MissingQualifierClient.class));
        assertEquals(ErrorCode.BEAN_NOT_FOUND, failure.getCode());
        assertTrue(failure.getMessage().contains("missing"));
        assertTrue(h.singleton.cache.isEmpty());
    }

    @Test
    void T06_qualifierWithIncompatibleRegisteredClassFailsBeforeCreatingIt() {
        register("store", Store.class);
        register("client", WrongQualifierClient.class);
        var failure = assertThrows(MiniSpringException.class, () -> h.factory().getBean(WrongQualifierClient.class));
        assertEquals(ErrorCode.TYPE_MISMATCH, failure.getCode());
        assertTrue(failure.getMessage().contains("store"));
        assertEquals(0, Store.constructions);
    }

    @Test
    void missingDependencyIsNotAutomaticallyRegisteredOrInjectedAsNull() {
        register("needsMissing", NeedsMissing.class);
        register("store", Store.class);
        DefaultBeanFactory factory = h.factory();
        assertEquals(ErrorCode.BEAN_NOT_FOUND,
                assertThrows(MiniSpringException.class, () -> factory.getBean(NeedsMissing.class)).getCode());
        assertTrue(h.registry.findByType(MissingDependency.class).isEmpty());
        assertFalse(h.singleton.cache.containsKey("needsMissing"));
        assertNotNull(factory.getBean(Store.class));
        assertEquals(ErrorCode.BEAN_NOT_FOUND,
                assertThrows(MiniSpringException.class, () -> factory.getBean(NeedsMissing.class)).getCode());
    }

    @Test
    void missingTopLevelNameAndTypeReportMissingBeans() {
        DefaultBeanFactory factory = h.factory();
        assertEquals(ErrorCode.BEAN_NOT_FOUND,
                assertThrows(MiniSpringException.class, () -> factory.getBean("unknown")).getCode());
        assertEquals(ErrorCode.BEAN_NOT_FOUND,
                assertThrows(MiniSpringException.class, () -> factory.getBean(Store.class)).getCode());
    }

    @Test
    void T07_indirectCycleIncludesFullPathAndAllowsUnrelatedBeansAndRetry() {
        register("entry", Entry.class);
        register("alpha", Alpha.class);
        register("beta", Beta.class);
        register("store", Store.class);
        DefaultBeanFactory factory = h.factory();
        var first = assertThrows(MiniSpringException.class, () -> factory.getBean(Entry.class));
        assertEquals(ErrorCode.CIRCULAR_DEPENDENCY, first.getCode());
        assertTrue(first.getMessage().contains("entry -> alpha -> beta -> alpha"));
        assertTrue(h.singleton.cache.isEmpty());
        assertNotNull(factory.getBean(Store.class));
        var retry = assertThrows(MiniSpringException.class, () -> factory.getBean(Entry.class));
        assertEquals(first.getMessage(), retry.getMessage());
        assertEquals(ErrorCode.CIRCULAR_DEPENDENCY, retry.getCode());
        assertEquals(List.of("store"), List.copyOf(h.singleton.cache.keySet()));
    }

    @Test
    void T07_directSelfCycleIsReportedAndDoesNotLeaveCreationMarkers() {
        register("self", SelfCycle.class);
        DefaultBeanFactory factory = h.factory();
        for (int i = 0; i < 2; i++) {
            var failure = assertThrows(MiniSpringException.class, () -> factory.getBean(SelfCycle.class));
            assertEquals(ErrorCode.CIRCULAR_DEPENDENCY, failure.getCode());
            assertTrue(failure.getMessage().contains("self -> self"));
        }
        assertTrue(h.singleton.cache.isEmpty());
    }

    @Test
    void constructorFailurePreservesCauseAndCanBeRetriedAfterRecovery() {
        register("flaky", FlakyBean.class);
        register("store", Store.class);
        DefaultBeanFactory factory = h.factory();
        FlakyBean.fail = true;
        var failure = assertThrows(MiniSpringException.class, () -> factory.getBean(FlakyBean.class));
        assertEquals(ErrorCode.BEAN_CREATION_FAILED, failure.getCode());
        assertSame(FlakyBean.FAILURE, failure.getCause());
        assertFalse(h.singleton.cache.containsKey("flaky"));
        assertTrue(h.lifecycle.calls.isEmpty());
        assertNotNull(factory.getBean(Store.class));
        FlakyBean.fail = false;
        assertNotNull(factory.getBean(FlakyBean.class));
        assertEquals(2, FlakyBean.attempts);
    }

    @Test
    void initializationFailureDoesNotCacheOrRegisterTheFailedTarget() {
        register("store", Store.class);
        DefaultBeanFactory factory = h.factory();
        RuntimeException failure = new IllegalStateException("initialization rejected");
        h.lifecycle.initFailure = failure;
        assertSame(failure, assertThrows(IllegalStateException.class, () -> factory.getBean(Store.class)));
        assertTrue(h.singleton.cache.isEmpty());
        assertTrue(h.lifecycle.tracked.isEmpty());
        h.lifecycle.initFailure = null;
        assertNotNull(factory.getBean(Store.class));
        assertEquals(2, Store.constructions);
    }

    @Test
    void initializationAndTrackingHappenBeforeExposureAndTargetIsRetained() {
        register("one", GreetingOne.class);
        Greeting exposed = () -> "exposed test reference";
        DefaultBeanFactory factory = h.factory(target -> {
            assertTrue(h.lifecycle.initialized.contains(target));
            assertSame(target, h.lifecycle.tracked.get("one"));
            return exposed;
        }, () -> ContextState.RUNNING);
        assertSame(exposed, factory.getBean(Greeting.class));
        assertInstanceOf(GreetingOne.class, h.singleton.cache.get("one").target());
        assertSame(exposed, h.singleton.cache.get("one").exposedObject());
        assertEquals(1, h.lifecycle.initialized.size());
    }

    @Test
    void proxyFailureDestroysInitializedSingletonAndRetryBuildsANewTarget() {
        register("store", Store.class);
        var failOnce = new AtomicBoolean(true);
        var failure = new MiniSpringException(ErrorCode.AOP_CONFIGURATION_ERROR, "exposure failed");
        DefaultBeanFactory factory = h.factory(target -> {
            if (failOnce.getAndSet(false)) {
                throw failure;
            }
            return target;
        }, () -> ContextState.RUNNING);
        assertSame(failure, assertThrows(MiniSpringException.class, () -> factory.getBean(Store.class)));
        assertEquals(List.of("init:store", "track:store", "destroy:store"), h.lifecycle.calls);
        assertTrue(h.lifecycle.tracked.isEmpty());
        assertTrue(h.singleton.cache.isEmpty());
        assertNotNull(factory.getBean(Store.class));
        assertEquals(2, Store.constructions);
    }

    @Test
    void cleanupFailureIsSuppressedWithoutReplacingTheProxyFailure() {
        register("store", Store.class);
        var original = new IllegalStateException("proxy failed");
        var cleanup = new IllegalArgumentException("cleanup failed");
        h.lifecycle.destroyFailure = cleanup;
        DefaultBeanFactory factory = h.factory(target -> { throw original; }, () -> ContextState.RUNNING);
        assertSame(original, assertThrows(IllegalStateException.class, () -> factory.getBean(Store.class)));
        assertArrayEquals(new Throwable[]{cleanup}, original.getSuppressed());
        assertTrue(h.singleton.cache.isEmpty());
        assertTrue(h.lifecycle.tracked.isEmpty());
    }

    @Test
    void proxyFailureForPrototypeDoesNotTriggerContainerDestruction() {
        h.registry.register(new BeanDefinition("store", Store.class, ScopeType.PROTOTYPE));
        var original = new IllegalStateException("prototype exposure failed");
        DefaultBeanFactory factory = h.factory(target -> { throw original; }, () -> ContextState.RUNNING);
        assertSame(original, assertThrows(IllegalStateException.class, () -> factory.getBean(Store.class)));
        assertEquals(List.of("init:store"), h.lifecycle.calls);
        assertTrue(h.lifecycle.tracked.isEmpty());
    }

    @Test
    void interfaceDependenciesReceiveExposedReferenceAndConcreteRequestsFailClearly() {
        register("one", GreetingOne.class);
        register("client", GreetingClient.class);
        register("qualified", QualifiedProxyClient.class);
        register("concrete", ConcreteGreetingClient.class);
        // A prebuilt JDK proxy is an exposure fixture only: no Monitored or interceptor implementation.
        Object proxy = Proxy.newProxyInstance(Greeting.class.getClassLoader(), new Class<?>[]{Greeting.class},
                (ignored, method, args) -> "proxy fixture");
        DefaultBeanFactory factory = h.factory(target -> target instanceof Greeting ? proxy : target,
                () -> ContextState.RUNNING);
        assertSame(proxy, factory.getBean(GreetingClient.class).greeting);
        assertSame(proxy, factory.getBean(QualifiedProxyClient.class).greeting);
        assertSame(proxy, factory.getBean(Greeting.class));
        assertEquals(ErrorCode.TYPE_MISMATCH,
                assertThrows(MiniSpringException.class, () -> factory.getBean(GreetingOne.class)).getCode());
        assertEquals(ErrorCode.TYPE_MISMATCH,
                assertThrows(MiniSpringException.class, () -> factory.getBean(ConcreteGreetingClient.class)).getCode());
    }

    @ParameterizedTest
    @EnumSource(value = ContextState.class, names = {"NEW", "CLOSED"})
    void nonRunningStateIsRejectedBeforeAnyLookupOrConstruction(ContextState state) {
        register("store", Store.class);
        DefaultBeanFactory factory = h.factory(target -> target, () -> state);
        assertEquals(ErrorCode.INVALID_STATE,
                assertThrows(MiniSpringException.class, () -> factory.getBean("missing")).getCode());
        assertEquals(ErrorCode.INVALID_STATE,
                assertThrows(MiniSpringException.class, () -> factory.getBean(Store.class)).getCode());
        assertEquals(0, Store.constructions);
    }

    @ParameterizedTest
    @MethodSource("unsupportedDependencies")
    void unsupportedInjectionFormsAreRejected(Class<?> type) {
        register("unsupported", type);
        var failure = assertThrows(MiniSpringException.class, () -> h.factory().getBean(type));
        assertEquals(ErrorCode.INVALID_BEAN_DEFINITION, failure.getCode());
        assertTrue(h.singleton.cache.isEmpty());
    }

    static Stream<Class<?>> unsupportedDependencies() {
        return Stream.of(ValueDependency.class, PrimitiveDependency.class, CollectionDependency.class,
                OptionalDependency.class, ArrayDependency.class);
    }
}
