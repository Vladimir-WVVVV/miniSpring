package edu.course.minispring.internal.aop;

import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.exception.ErrorCode;
import edu.course.minispring.exception.MiniSpringException;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Creates interface-based JDK proxies for targets with monitored methods.
 *
 * <p>The target class, rather than the interface, is the source of the
 * {@link Monitored} annotation.  This keeps the public business interfaces
 * free of framework annotations and also makes the proxy work with inherited
 * public implementation methods.</p>
 */
public final class JdkProxyFactory implements ProxyFactory {
    private static final Consumer<String> NOOP_TRACE = ignored -> { };

    private final Consumer<String> trace;

    /** Creates a factory that does not publish trace events. */
    public JdkProxyFactory() {
        this(NOOP_TRACE);
    }

    /**
     * Creates a factory with an observable trace sink for tests and demos.
     * The sink receives only the five contract labels, in invocation order.
     */
    public JdkProxyFactory(Consumer<String> trace) {
        this.trace = trace == null ? NOOP_TRACE : trace;
    }

    @Override
    public Object createProxyIfNeeded(Object initializedTarget) {
        Objects.requireNonNull(initializedTarget, "initializedTarget");

        Class<?> targetType = initializedTarget.getClass();
        List<Class<?>> interfaces = collectInterfaces(targetType);
        List<Method> monitoredMethods = findMonitoredInterfaceMethods(targetType, interfaces);

        if (interfaces.isEmpty()) {
            if (hasMonitoredPublicMethod(targetType)) {
                throw configuration("@Monitored requires a target implementing an interface: "
                        + targetType.getTypeName());
            }
            return initializedTarget;
        }
        if (monitoredMethods.isEmpty()) {
            return initializedTarget;
        }

        InvocationHandler handler = new Handler(initializedTarget, targetType, this.trace);
        return Proxy.newProxyInstance(targetType.getClassLoader(), interfaces.toArray(Class<?>[]::new), handler);
    }

    private static List<Class<?>> collectInterfaces(Class<?> targetType) {
        Set<Class<?>> result = new LinkedHashSet<>();
        for (Class<?> current = targetType; current != null; current = current.getSuperclass()) {
            for (Class<?> type : current.getInterfaces()) {
                collectInterfaceTree(type, result);
            }
        }
        return List.copyOf(result);
    }

    private static void collectInterfaceTree(Class<?> type, Set<Class<?>> result) {
        if (!result.add(type)) {
            return;
        }
        for (Class<?> parent : type.getInterfaces()) {
            collectInterfaceTree(parent, result);
        }
    }

    private static List<Method> findMonitoredInterfaceMethods(Class<?> targetType, List<Class<?>> interfaces) {
        List<Method> result = new ArrayList<>();
        Set<MethodKey> seen = new LinkedHashSet<>();
        for (Class<?> type : interfaces) {
            for (Method interfaceMethod : type.getMethods()) {
                MethodKey key = new MethodKey(interfaceMethod);
                if (!seen.add(key)) {
                    continue;
                }
                Method implementation = implementationMethod(targetType, interfaceMethod);
                if (implementation != null && implementation.isAnnotationPresent(Monitored.class)) {
                    result.add(implementation);
                }
            }
        }
        return result;
    }

    private static boolean hasMonitoredPublicMethod(Class<?> targetType) {
        for (Method method : targetType.getMethods()) {
            if (method.isAnnotationPresent(Monitored.class)) {
                return true;
            }
        }
        return false;
    }

    private static Method implementationMethod(Class<?> targetType, Method interfaceMethod) {
        try {
            Method implementation = targetType.getMethod(interfaceMethod.getName(), interfaceMethod.getParameterTypes());
            implementation.trySetAccessible();
            return implementation;
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }

    private static MiniSpringException configuration(String message) {
        return new MiniSpringException(ErrorCode.AOP_CONFIGURATION_ERROR, message);
    }

    private static final class Handler implements InvocationHandler {
        private final Object target;
        private final Class<?> targetType;
        private final Consumer<String> trace;

        private Handler(Object target, Class<?> targetType, Consumer<String> trace) {
            this.target = target;
            this.targetType = targetType;
            this.trace = trace;
        }

        @Override
        public Object invoke(Object proxy, Method interfaceMethod, Object[] arguments) throws Throwable {
            Method implementation = implementationMethod(targetType, interfaceMethod);
            if (implementation == null) {
                throw configuration("Cannot resolve implementation method " + interfaceMethod
                        + " on " + targetType.getTypeName());
            }
            Object[] actualArguments = arguments == null ? new Object[0] : arguments.clone();
            if (!implementation.isAnnotationPresent(Monitored.class)) {
                return invokeTarget(implementation, actualArguments);
            }

            List<MethodInterceptor> chain = List.of(
                    new LoggingInterceptor(trace),
                    new TimingInterceptor(trace));
            MethodInvocation invocation = new DefaultMethodInvocation(target, implementation, actualArguments, chain, trace);
            return invocation.proceed();
        }

        private Object invokeTarget(Method method, Object[] arguments) throws Throwable {
            try {
                return method.invoke(target, arguments);
            } catch (InvocationTargetException failure) {
                throw failure.getCause();
            } catch (IllegalAccessException | IllegalArgumentException failure) {
                throw configuration("Cannot invoke implementation method " + method
                        + " on " + targetType.getTypeName());
            }
        }
    }

    private static final class DefaultMethodInvocation implements MethodInvocation {
        private final Object target;
        private final Method method;
        private final Object[] arguments;
        private final List<MethodInterceptor> chain;
        private final Consumer<String> trace;
        private int nextInterceptor;
        private boolean targetInvoked;
        private Object terminalResult;
        private Throwable terminalFailure;

        private DefaultMethodInvocation(Object target, Method method, Object[] arguments,
                                        List<MethodInterceptor> chain, Consumer<String> trace) {
            this.target = target;
            this.method = method;
            this.arguments = arguments;
            this.chain = chain;
            this.trace = trace;
        }

        @Override
        public Object getTarget() {
            return target;
        }

        @Override
        public Method getMethod() {
            return method;
        }

        @Override
        public Object[] getArguments() {
            return arguments.clone();
        }

        @Override
        public Object proceed() throws Throwable {
            if (nextInterceptor < chain.size()) {
                return chain.get(nextInterceptor++).invoke(this);
            }
            if (targetInvoked) {
                if (terminalFailure != null) {
                    throw terminalFailure;
                }
                return terminalResult;
            }
            targetInvoked = true;
            trace.accept("target");
            try {
                terminalResult = method.invoke(target, arguments);
                return terminalResult;
            } catch (InvocationTargetException failure) {
                terminalFailure = failure.getCause();
                throw terminalFailure;
            } catch (IllegalAccessException | IllegalArgumentException failure) {
                terminalFailure = configuration("Cannot invoke implementation method " + method);
                throw terminalFailure;
            }
        }
    }

    private static final class LoggingInterceptor implements MethodInterceptor {
        private final Consumer<String> trace;

        private LoggingInterceptor(Consumer<String> trace) {
            this.trace = trace;
        }

        @Override
        public Object invoke(MethodInvocation invocation) throws Throwable {
            trace.accept("log-enter");
            try {
                return invocation.proceed();
            } finally {
                trace.accept("log-exit");
            }
        }
    }

    private static final class TimingInterceptor implements MethodInterceptor {
        private final Consumer<String> trace;

        private TimingInterceptor(Consumer<String> trace) {
            this.trace = trace;
        }

        @Override
        public Object invoke(MethodInvocation invocation) throws Throwable {
            trace.accept("timer-start");
            long started = System.nanoTime();
            try {
                return invocation.proceed();
            } finally {
                long elapsedNanos = System.nanoTime() - started;
                // The contract exposes a stable trace label rather than a timing format.
                // Keep the measurement local so instrumentation never replaces a business error.
                if (elapsedNanos < 0) {
                    elapsedNanos = 0;
                }
                try {
                    System.out.println("elapsedNanos=" + elapsedNanos);
                } catch (RuntimeException | Error ignored) {
                    // Timing output must not replace a business result or failure.
                }
                trace.accept("timer-end");
            }
        }
    }

    private record MethodKey(String name, List<Class<?>> parameterTypes) {
        private MethodKey(Method method) {
            this(method.getName(), List.of(method.getParameterTypes()));
        }
    }
}
