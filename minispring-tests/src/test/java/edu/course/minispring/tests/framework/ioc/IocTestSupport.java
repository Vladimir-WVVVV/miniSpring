package edu.course.minispring.tests.framework.ioc;

import edu.course.minispring.annotation.Qualifier;
import edu.course.minispring.api.BeanAccessStats;
import edu.course.minispring.api.BeanFactory;
import edu.course.minispring.api.ScopeType;
import edu.course.minispring.context.MiniApplicationContext;
import edu.course.minispring.internal.aop.ProxyFactory;
import edu.course.minispring.internal.beans.DefaultBeanDefinitionRegistry;
import edu.course.minispring.internal.beans.ManagedBean;
import edu.course.minispring.internal.context.ContextState;
import edu.course.minispring.internal.factory.DefaultBeanFactory;
import edu.course.minispring.internal.lifecycle.LifecycleManager;
import edu.course.minispring.internal.scope.Scope;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * A-only test fixtures. These deliberately small doubles are NOT B/C/D implementations,
 * do not execute lifecycle annotations or AOP, and must never be used by production assembly.
 */
public final class IocTestSupport {
    private IocTestSupport() {
    }

    static final class Harness {
        final DefaultBeanDefinitionRegistry registry = new DefaultBeanDefinitionRegistry();
        final RecordingScope singleton = new RecordingScope(true);
        final RecordingScope prototype = new RecordingScope(false);
        final RecordingLifecycle lifecycle = new RecordingLifecycle();
        final RecordingMetrics metrics = new RecordingMetrics();

        Map<ScopeType, Scope> scopes() {
            return Map.of(ScopeType.SINGLETON, singleton, ScopeType.PROTOTYPE, prototype);
        }

        DefaultBeanFactory factory() {
            return factory(target -> target, () -> ContextState.RUNNING);
        }

        DefaultBeanFactory factory(ProxyFactory proxies, Supplier<ContextState> state) {
            return new DefaultBeanFactory(registry, scopes(), lifecycle, proxies, state);
        }

        MiniApplicationContext context() {
            return context(target -> target);
        }

        MiniApplicationContext context(ProxyFactory proxies) {
            return new MiniApplicationContext(scopes(), lifecycle, proxies, metrics::attach, metrics::snapshot);
        }
    }

    static final class RecordingScope implements Scope {
        final Map<String, ManagedBean> cache = new LinkedHashMap<>();
        final List<String> attempts = new ArrayList<>();
        final boolean reuse;
        int clears;
        RuntimeException clearFailure;

        RecordingScope(boolean reuse) {
            this.reuse = reuse;
        }

        @Override
        public ManagedBean get(String name, Supplier<ManagedBean> creator) {
            if (reuse && cache.containsKey(name)) {
                return cache.get(name);
            }
            attempts.add(name);
            ManagedBean result = creator.get();
            if (reuse) {
                cache.put(name, result);
            }
            return result;
        }

        @Override
        public void clear() {
            clears++;
            cache.clear();
            if (clearFailure != null) {
                throw clearFailure;
            }
        }
    }

    static final class RecordingLifecycle implements LifecycleManager {
        final List<String> calls = new ArrayList<>();
        final List<Object> initialized = new ArrayList<>();
        final Map<String, Object> tracked = new LinkedHashMap<>();
        RuntimeException initFailure;
        RuntimeException destroyFailure;
        RuntimeException closeFailure;
        int closes;

        @Override
        public void initialize(String name, Object target) {
            calls.add("init:" + name);
            if (initFailure != null) {
                throw initFailure;
            }
            initialized.add(target);
        }

        @Override
        public void registerSingleton(String name, Object target) {
            calls.add("track:" + name);
            tracked.put(name, target);
        }

        @Override
        public void destroySingleton(String name) {
            calls.add("destroy:" + name);
            tracked.remove(name);
            if (destroyFailure != null) {
                throw destroyFailure;
            }
        }

        @Override
        public void close() {
            closes++;
            calls.add("close");
            tracked.clear();
            if (closeFailure != null) {
                throw closeFailure;
            }
        }
    }

    /** Counts boundary calls only, to observe A's delegation; not D's implementation. */
    static final class RecordingMetrics implements BeanFactory {
        BeanFactory delegate;
        long successes;
        long failures;

        BeanFactory attach(BeanFactory raw) {
            delegate = raw;
            return this;
        }

        @Override
        public Object getBean(String name) {
            return observe(() -> delegate.getBean(name));
        }

        @Override
        public <T> T getBean(Class<T> type) {
            return observe(() -> delegate.getBean(type));
        }

        private <T> T observe(Supplier<T> action) {
            try {
                T result = action.get();
                successes++;
                return result;
            } catch (RuntimeException | Error failure) {
                failures++;
                throw failure;
            }
        }

        BeanAccessStats snapshot() {
            return new BeanAccessStats(successes + failures, successes, failures);
        }
    }

    public interface Greeting {
        String hello();
    }

    public static class GreetingOne implements Greeting {
        public GreetingOne() {
        }

        @Override
        public String hello() {
            return "one";
        }
    }

    public static class GreetingTwo implements Greeting {
        public GreetingTwo() {
        }

        @Override
        public String hello() {
            return "two";
        }
    }

    public static class Store {
        static int constructions;

        public Store() {
            constructions++;
        }
    }

    public static class Client {
        final Store store;

        public Client(Store store) {
            this.store = store;
        }
    }

    public static class QualifiedClient {
        final Greeting greeting;

        public QualifiedClient(@Qualifier("two") Greeting greeting) {
            this.greeting = greeting;
        }
    }

    public static class MissingQualifierClient {
        public MissingQualifierClient(@Qualifier("missing") Greeting greeting) {
        }
    }

    public static class WrongQualifierClient {
        public WrongQualifierClient(@Qualifier("store") Greeting greeting) {
        }
    }

    public static class GreetingClient {
        final Greeting greeting;

        public GreetingClient(Greeting greeting) {
            this.greeting = greeting;
        }
    }

    public static class QualifiedProxyClient {
        final Greeting greeting;

        public QualifiedProxyClient(@Qualifier("one") Greeting greeting) {
            this.greeting = greeting;
        }
    }

    public static class ConcreteGreetingClient {
        public ConcreteGreetingClient(GreetingOne greeting) {
        }
    }

    public static class MissingDependency {
        public MissingDependency() {
        }
    }

    public static class NeedsMissing {
        public NeedsMissing(MissingDependency dependency) {
        }
    }

    public static class Alpha {
        public Alpha(Beta beta) {
        }
    }

    public static class Beta {
        public Beta(Alpha alpha) {
        }
    }

    public static class Entry {
        public Entry(Alpha alpha) {
        }
    }

    public static class SelfCycle {
        public SelfCycle(SelfCycle self) {
        }
    }

    public static class FlakyBean {
        static int attempts;
        static boolean fail;
        static final IllegalStateException FAILURE = new IllegalStateException("constructor failure");

        public FlakyBean() {
            attempts++;
            if (fail) {
                throw FAILURE;
            }
        }
    }

    public abstract static class AbstractBean {
        public AbstractBean() {
        }
    }

    public static class MultipleConstructors {
        public MultipleConstructors() {
        }

        public MultipleConstructors(Store store) {
        }
    }

    public static class PrivateConstructor {
        private PrivateConstructor() {
        }
    }

    public static class ValueDependency {
        public ValueDependency(String text) {
        }
    }

    public static class PrimitiveDependency {
        public PrimitiveDependency(int number) {
        }
    }

    public static class CollectionDependency {
        public CollectionDependency(List<Store> stores) {
        }
    }

    public static class OptionalDependency {
        public OptionalDependency(Optional<Store> store) {
        }
    }

    public static class ArrayDependency {
        public ArrayDependency(Store[] stores) {
        }
    }
}
