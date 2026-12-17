package edu.course.minispring.context;

import edu.course.minispring.api.ApplicationContext;
import edu.course.minispring.api.BeanAccessStats;
import edu.course.minispring.api.BeanFactory;
import edu.course.minispring.api.ScopeType;
import edu.course.minispring.exception.ErrorCode;
import edu.course.minispring.exception.MiniSpringException;
import edu.course.minispring.internal.aop.ProxyFactory;
import edu.course.minispring.internal.aop.JdkProxyFactory;
import edu.course.minispring.internal.beans.BeanDefinition;
import edu.course.minispring.internal.beans.BeanDefinitionRegistry;
import edu.course.minispring.internal.beans.DefaultBeanDefinitionRegistry;
import edu.course.minispring.internal.context.ContextState;
import edu.course.minispring.internal.factory.DefaultBeanFactory;
import edu.course.minispring.internal.lifecycle.LifecycleManager;
import edu.course.minispring.internal.scan.ComponentScanner;
import edu.course.minispring.internal.lifecycle.DefaultLifecycleManager;
import edu.course.minispring.internal.metrics.MetricsBeanFactory;
import edu.course.minispring.internal.scope.Scope;
import edu.course.minispring.internal.scope.SingletonScope;
import edu.course.minispring.internal.scope.PrototypeScope;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Container state and delegation, owned by A.
 * Explicit collaborators are mandatory until B/C/D's real defaults are available.
 * The final no-argument assembly is intentionally not implemented with substitutes.
 */
public final class MiniApplicationContext implements ApplicationContext {
    private final BeanDefinitionRegistry registry = new DefaultBeanDefinitionRegistry();
    private final Map<ScopeType, Scope> scopes;
    private final LifecycleManager lifecycleManager;
    private final BeanFactory externalFactory;
    private final Supplier<BeanAccessStats> statsSnapshot;
    private ContextState state = ContextState.NEW;

    /** Assemble independent real components for this context. */
    public MiniApplicationContext() {
        this(new MetricsBeanFactory[1]);
    }

    private MiniApplicationContext(MetricsBeanFactory[] metrics) {
        this(Map.of(ScopeType.SINGLETON, new SingletonScope(), ScopeType.PROTOTYPE, new PrototypeScope()),
                new DefaultLifecycleManager(), new JdkProxyFactory(),
                raw -> {
                    metrics[0] = new MetricsBeanFactory(raw);
                    return metrics[0];
                },
                () -> metrics[0].getBeanAccessStats());
    }

    /**
     * metricsDecorator must wrap the supplied raw factory; statsSnapshot must read that same decorator.
     * No scopes, callbacks, proxies or counters are implemented by this constructor.
     */
    public MiniApplicationContext(Map<ScopeType, Scope> scopes, LifecycleManager lifecycleManager,
                                  ProxyFactory proxyFactory, UnaryOperator<BeanFactory> metricsDecorator,
                                  Supplier<BeanAccessStats> statsSnapshot) {
        this.scopes = Map.copyOf(scopes);
        this.lifecycleManager = Objects.requireNonNull(lifecycleManager, "lifecycleManager");
        this.statsSnapshot = Objects.requireNonNull(statsSnapshot, "statsSnapshot");
        BeanFactory rawFactory = new DefaultBeanFactory(registry, this.scopes, lifecycleManager, proxyFactory, () -> state);
        this.externalFactory = Objects.requireNonNull(
                Objects.requireNonNull(metricsDecorator, "metricsDecorator").apply(rawFactory), "externalFactory");
    }

    @Override
    public void register(String name, Class<?> type, ScopeType scope) {
        requireNew("register");
        registry.register(new BeanDefinition(name, type, scope));
    }

    @Override
    public void scan(String basePackage) {
        requireNew("scan");
        new ComponentScanner(registry).scan(basePackage);
    }

    @Override
    public void start() {
        requireNew("start");
        state = ContextState.RUNNING;
    }

    @Override
    public Object getBean(String name) {
        return externalFactory.getBean(name); // State rejection happens inside the decorated raw factory.
    }

    @Override
    public <T> T getBean(Class<T> type) {
        return externalFactory.getBean(type);
    }

    @Override
    public BeanAccessStats getBeanAccessStats() {
        return Objects.requireNonNull(statsSnapshot.get(), "statistics snapshot");
    }

    @Override
    public void close() {
        if (state == ContextState.CLOSED) {
            return;
        }
        state = ContextState.CLOSED;
        Throwable failure = null;
        try {
            lifecycleManager.close();
        } catch (RuntimeException | Error cleanupFailure) {
            failure = cleanupFailure;
        } finally {
            for (Scope scope : new LinkedHashSet<>(scopes.values())) {
                try {
                    scope.clear();
                } catch (RuntimeException | Error clearFailure) {
                    if (failure == null) {
                        failure = clearFailure;
                    } else if (failure != clearFailure) {
                        failure.addSuppressed(clearFailure);
                    }
                }
            }
        }
        if (failure instanceof RuntimeException runtimeFailure) {
            throw runtimeFailure;
        }
        if (failure instanceof Error errorFailure) {
            throw errorFailure;
        }
    }

    private void requireNew(String operation) {
        if (state != ContextState.NEW) {
            throw new MiniSpringException(ErrorCode.INVALID_STATE,
                    operation + " requires NEW; state=" + state);
        }
    }
}
