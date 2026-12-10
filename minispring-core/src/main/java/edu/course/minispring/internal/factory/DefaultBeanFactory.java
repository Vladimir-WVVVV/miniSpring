package edu.course.minispring.internal.factory;

import edu.course.minispring.annotation.Qualifier;
import edu.course.minispring.api.BeanFactory;
import edu.course.minispring.api.ScopeType;
import edu.course.minispring.exception.ErrorCode;
import edu.course.minispring.exception.MiniSpringException;
import edu.course.minispring.internal.aop.ProxyFactory;
import edu.course.minispring.internal.beans.BeanDefinition;
import edu.course.minispring.internal.beans.BeanDefinitionRegistry;
import edu.course.minispring.internal.beans.ManagedBean;
import edu.course.minispring.internal.context.ContextState;
import edu.course.minispring.internal.lifecycle.LifecycleManager;
import edu.course.minispring.internal.scope.Scope;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/** Reflection creation and constructor DI. Scope, lifecycle, AOP and metrics are delegated. Owner: A. */
public final class DefaultBeanFactory implements BeanFactory {
    private final BeanDefinitionRegistry registry;
    private final Map<ScopeType, Scope> scopes;
    private final LifecycleManager lifecycleManager;
    private final ProxyFactory proxyFactory;
    private final Supplier<ContextState> state;
    private final Deque<String> creationPath = new ArrayDeque<>();

    public DefaultBeanFactory(BeanDefinitionRegistry registry, Map<ScopeType, Scope> scopes,
                              LifecycleManager lifecycleManager, ProxyFactory proxyFactory,
                              Supplier<ContextState> state) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.scopes = Map.copyOf(scopes);
        for (ScopeType scope : ScopeType.values()) {
            Objects.requireNonNull(this.scopes.get(scope), "Missing scope strategy: " + scope);
        }
        this.lifecycleManager = Objects.requireNonNull(lifecycleManager, "lifecycleManager");
        this.proxyFactory = Objects.requireNonNull(proxyFactory, "proxyFactory");
        this.state = Objects.requireNonNull(state, "state");
    }

    @Override
    public Object getBean(String name) {
        requireRunning();
        return getManagedBean(registry.getByName(name)).exposedObject();
    }

    @Override
    public <T> T getBean(Class<T> type) {
        requireRunning();
        List<BeanDefinition> candidates = registry.findByType(type);
        if (candidates.isEmpty()) {
            throw new MiniSpringException(ErrorCode.BEAN_NOT_FOUND,
                    "No registered bean assignable to: " + type.getTypeName());
        }
        if (candidates.size() > 1) {
            throw new MiniSpringException(ErrorCode.AMBIGUOUS_BEAN,
                    "Multiple beans assignable to " + type.getTypeName() + ": "
                            + candidates.stream().map(BeanDefinition::name).toList());
        }
        BeanDefinition definition = candidates.getFirst();
        return checkedReference(type, definition.name(), getManagedBean(definition).exposedObject());
    }

    private void requireRunning() {
        ContextState current = state.get();
        if (current != ContextState.RUNNING) {
            throw new MiniSpringException(ErrorCode.INVALID_STATE, "Bean lookup requires RUNNING; state=" + current);
        }
    }

    private ManagedBean getManagedBean(BeanDefinition definition) {
        ManagedBean bean = scopes.get(definition.scope()).get(definition.name(), () -> createBean(definition));
        if (bean == null || bean.target() == null || bean.exposedObject() == null) {
            throw new MiniSpringException(ErrorCode.BEAN_CREATION_FAILED,
                    "Scope returned an incomplete managed bean: " + definition.name());
        }
        return bean;
    }

    private ManagedBean createBean(BeanDefinition definition) {
        String name = definition.name();
        if (creationPath.contains(name)) {
            throw new MiniSpringException(ErrorCode.CIRCULAR_DEPENDENCY,
                    "Circular dependency: " + String.join(" -> ", creationPath) + " -> " + name);
        }
        creationPath.addLast(name);
        try {
            Object target = construct(definition);
            lifecycleManager.initialize(name, target);
            boolean singleton = definition.scope() == ScopeType.SINGLETON;
            try {
                if (singleton) {
                    lifecycleManager.registerSingleton(name, target);
                }
                Object exposed = proxyFactory.createProxyIfNeeded(target);
                if (exposed == null) {
                    throw new MiniSpringException(ErrorCode.AOP_CONFIGURATION_ERROR,
                            "Proxy factory returned null for bean: " + name);
                }
                return new ManagedBean(target, exposed);
            } catch (RuntimeException | Error failure) {
                if (singleton) {
                    try {
                        lifecycleManager.destroySingleton(name);
                    } catch (RuntimeException | Error cleanupFailure) {
                        if (cleanupFailure != failure) {
                            failure.addSuppressed(cleanupFailure);
                        }
                    }
                }
                throw failure;
            }
        } finally {
            creationPath.removeLast();
        }
    }

    private Object construct(BeanDefinition definition) {
        Class<?> type = definition.beanClass();
        Constructor<?>[] constructors = type.getConstructors();
        if (type.isInterface() || Modifier.isAbstract(type.getModifiers()) || constructors.length != 1) {
            throw new MiniSpringException(ErrorCode.INVALID_BEAN_DEFINITION,
                    "Bean '" + definition.name() + "' requires a concrete class with one public constructor: " + type);
        }
        Constructor<?> constructor = constructors[0];
        Parameter[] parameters = constructor.getParameters();
        Object[] arguments = new Object[parameters.length];
        for (int i = 0; i < parameters.length; i++) {
            arguments[i] = resolveDependency(parameters[i], definition.name());
        }
        try {
            return constructor.newInstance(arguments);
        } catch (InvocationTargetException failure) {
            throw new MiniSpringException(ErrorCode.BEAN_CREATION_FAILED,
                    "Constructor failed for bean '" + definition.name() + "' (" + type.getTypeName() + ")",
                    failure.getCause());
        } catch (ReflectiveOperationException | IllegalArgumentException failure) {
            throw new MiniSpringException(ErrorCode.BEAN_CREATION_FAILED,
                    "Cannot construct bean '" + definition.name() + "' (" + type.getTypeName() + ")", failure);
        }
    }

    private Object resolveDependency(Parameter parameter, String owner) {
        Class<?> type = parameter.getType();
        if (type.isPrimitive() || type.isArray() || type == String.class || type.isEnum()
                || Number.class.isAssignableFrom(type) || type == Boolean.class || type == Character.class
                || Collection.class.isAssignableFrom(type) || Map.class.isAssignableFrom(type)
                || Optional.class.isAssignableFrom(type)) {
            throw new MiniSpringException(ErrorCode.INVALID_BEAN_DEFINITION,
                    "Unsupported value/collection/optional dependency in bean '" + owner + "': " + type.getTypeName());
        }
        Qualifier qualifier = parameter.getAnnotation(Qualifier.class);
        if (qualifier == null) {
            return getBean(type); // Deliberately calls this raw factory, never the external decorator.
        }
        BeanDefinition dependency = registry.getByName(qualifier.value());
        if (!type.isAssignableFrom(dependency.beanClass())) {
            throw new MiniSpringException(ErrorCode.TYPE_MISMATCH,
                    "Qualifier '" + qualifier.value() + "' in bean '" + owner
                            + "' is not assignable to " + type.getTypeName());
        }
        return checkedReference(type, dependency.name(), getBean(dependency.name()));
    }

    private <T> T checkedReference(Class<T> type, String name, Object exposed) {
        if (!type.isInstance(exposed)) {
            throw new MiniSpringException(ErrorCode.TYPE_MISMATCH,
                    "Exposed bean '" + name + "' of type " + exposed.getClass().getTypeName()
                            + " cannot satisfy " + type.getTypeName() + "; use its business interface for JDK proxies");
        }
        return type.cast(exposed);
    }
}
