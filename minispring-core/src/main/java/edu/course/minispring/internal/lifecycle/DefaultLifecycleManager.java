package edu.course.minispring.internal.lifecycle;

import edu.course.minispring.annotation.Destroy;
import edu.course.minispring.annotation.Init;
import edu.course.minispring.exception.ErrorCode;
import edu.course.minispring.exception.MiniSpringException;
import java.lang.annotation.Annotation;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tracks initialized singleton targets, invokes callbacks on the raw target, and destroys
 * singletons in reverse initialization order.
 *
 * <p>Single-threaded use only. The exposed proxy object, when present, is never passed here.</p>
 */
public final class DefaultLifecycleManager implements LifecycleManager {
    /** Insertion order is successful initialization completion order. */
    private final Map<String, Object> initializedSingletons = new LinkedHashMap<>();

    private boolean closed;

    @Override
    public void initialize(String beanName, Object target) {
        requireOpen(beanName);
        requireTarget(beanName, target);

        // Validate both callbacks before invoking @Init so a malformed @Destroy is reported
        // during creation rather than while the container is shutting down.
        Method initMethod = findCallback(beanName, target.getClass(), Init.class);
        findCallback(beanName, target.getClass(), Destroy.class);

        if (initMethod != null) {
            invoke(beanName, target, initMethod, "initialization");
        }
    }

    @Override
    public void registerSingleton(String beanName, Object initializedTarget) {
        requireOpen(beanName);
        requireTarget(beanName, initializedTarget);
        if (initializedSingletons.containsKey(beanName)) {
            throw failure(beanName, "Singleton target is already registered");
        }
        initializedSingletons.put(beanName, initializedTarget);
    }

    @Override
    public void destroySingleton(String beanName) {
        // Remove first so a failure can never cause a second destruction of the same target.
        Object target = initializedSingletons.remove(beanName);
        if (target != null) {
            destroyTarget(beanName, target);
        }
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;

        // Snapshot and release references before invoking callbacks: even if one fails,
        // the container must not keep the remaining targets reachable.
        List<Map.Entry<String, Object>> entries = new ArrayList<>(initializedSingletons.entrySet());
        initializedSingletons.clear();

        List<MiniSpringException> failures = new ArrayList<>();
        for (int i = entries.size() - 1; i >= 0; i--) {
            Map.Entry<String, Object> entry = entries.get(i);
            try {
                destroyTarget(entry.getKey(), entry.getValue());
            } catch (RuntimeException ex) {
                failures.add(asLifecycleFailure(entry.getKey(), ex));
            }
        }

        if (!failures.isEmpty()) {
            MiniSpringException summary = new MiniSpringException(
                    ErrorCode.LIFECYCLE_FAILED,
                    "Failed to destroy " + failures.size()
                            + " singleton bean(s) during lifecycle close",
                    failures.get(0));
            for (int i = 1; i < failures.size(); i++) {
                summary.addSuppressed(failures.get(i));
            }
            throw summary;
        }
    }

    private void destroyTarget(String beanName, Object target) {
        Method destroyMethod = findCallback(beanName, target.getClass(), Destroy.class);
        if (destroyMethod != null) {
            invoke(beanName, target, destroyMethod, "destruction");
        }
    }

    private Method findCallback(String beanName, Class<?> beanClass,
            Class<? extends Annotation> annotation) {
        Method found = null;
        for (Method method : beanClass.getDeclaredMethods()) {
            if (method.isBridge() || method.isSynthetic()
                    || !method.isAnnotationPresent(annotation)) {
                continue;
            }
            if (found != null) {
                throw failure(beanName, "Multiple @" + annotation.getSimpleName()
                        + " methods declared on " + beanClass.getName() + ": "
                        + found.getName() + ", " + method.getName());
            }
            found = method;
        }
        if (found != null) {
            validateCallback(beanName, beanClass, found, annotation);
        }
        return found;
    }

    private void validateCallback(String beanName, Class<?> beanClass, Method method,
            Class<? extends Annotation> annotation) {
        if (!Modifier.isPublic(method.getModifiers())
                || method.getParameterCount() != 0
                || method.getReturnType() != void.class) {
            throw failure(beanName, "@" + annotation.getSimpleName() + " method '"
                    + method.getName() + "' declared on " + beanClass.getName()
                    + " must be public, take no parameters and return void");
        }
    }

    private void invoke(String beanName, Object target, Method method, String phase) {
        try {
            method.invoke(target);
        } catch (InvocationTargetException ex) {
            Throwable cause = ex.getCause() == null ? ex : ex.getCause();
            throw new MiniSpringException(
                    ErrorCode.LIFECYCLE_FAILED,
                    "Bean '" + beanName + "' " + phase + " method '" + method.getName()
                            + "' failed",
                    cause);
        } catch (IllegalAccessException ex) {
            throw new MiniSpringException(
                    ErrorCode.LIFECYCLE_FAILED,
                    "Cannot access " + phase + " method '" + method.getName()
                            + "' for bean '" + beanName + "'",
                    ex);
        }
    }

    private void requireOpen(String beanName) {
        if (closed) {
            throw failure(beanName, "Lifecycle manager is already closed");
        }
    }

    private void requireTarget(String beanName, Object target) {
        if (target == null) {
            throw failure(beanName, "Lifecycle target must not be null");
        }
    }

    private static MiniSpringException asLifecycleFailure(String beanName, RuntimeException ex) {
        if (ex instanceof MiniSpringException miniSpringException) {
            return miniSpringException;
        }
        return new MiniSpringException(
                ErrorCode.LIFECYCLE_FAILED,
                "Failed to destroy singleton bean '" + beanName + "'",
                ex);
    }

    private static MiniSpringException failure(String beanName, String detail) {
        return new MiniSpringException(
                ErrorCode.LIFECYCLE_FAILED,
                "Lifecycle error for bean '" + beanName + "': " + detail);
    }
}
