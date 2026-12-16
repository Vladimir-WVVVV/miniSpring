package edu.course.minispring.tests.framework.scan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.course.minispring.api.ScopeType;
import edu.course.minispring.context.MiniApplicationContext;
import edu.course.minispring.exception.ErrorCode;
import edu.course.minispring.exception.MiniSpringException;
import edu.course.minispring.internal.aop.JdkProxyFactory;
import edu.course.minispring.internal.lifecycle.DefaultLifecycleManager;
import edu.course.minispring.internal.metrics.MetricsBeanFactory;
import edu.course.minispring.internal.scope.PrototypeScope;
import edu.course.minispring.internal.scope.SingletonScope;
import edu.course.minispring.tests.framework.scan.fixture.Greeting;
import edu.course.minispring.tests.framework.scan.fixture.GreetingConsumer;
import edu.course.minispring.tests.framework.scan.fixture.GreetingImpl;
import edu.course.minispring.tests.framework.scan.fixture.sub.SubComponent;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 进阶选做 @Component 扫描验证：扫描只登记 BeanDefinition，创建、DI、生命周期与代理
 * 完全复用现有容器流程。
 */
public class ComponentScanTest {
    private static final String FIXTURE_PACKAGE =
            "edu.course.minispring.tests.framework.scan.fixture";
    private static final String DUPLICATE_PACKAGE =
            "edu.course.minispring.tests.framework.scan.duplicate";

    private List<String> trace;

    @BeforeEach
    void resetFixtures() {
        GreetingImpl.reset();
    }

    @Test
    void scanRegistersAnnotatedConcreteClassesAndResolvesDependencies() {
        MiniApplicationContext context = newContext();
        context.scan(FIXTURE_PACKAGE);
        context.start();

        Greeting greeting = context.getBean(Greeting.class);
        assertTrue(Proxy.isProxyClass(greeting.getClass()));
        assertEquals("hello", greeting.greet());
        assertEquals(List.of("log-enter", "timer-start", "target", "timer-end", "log-exit"), trace);

        GreetingConsumer consumer = context.getBean(GreetingConsumer.class);
        assertSame(greeting, consumer.greeting());
        assertEquals("consumed:hello", consumer.consume());
        assertEquals(1, GreetingImpl.constructions);
        assertEquals(1, GreetingImpl.inits);

        SubComponent sub = (SubComponent) context.getBean("subComponent");
        assertNotNull(sub);
        assertEquals("sub", sub.name());

        assertSame(greeting, context.getBean(Greeting.class));
        assertEquals(1, GreetingImpl.constructions);
        assertEquals(1, GreetingImpl.inits);

        MiniSpringException missing = assertThrows(MiniSpringException.class,
                () -> context.getBean("unannotatedHelper"));
        assertEquals(ErrorCode.BEAN_NOT_FOUND, missing.getCode());

        context.close();
        assertEquals(1, GreetingImpl.destroys);
    }

    @Test
    void scannedBeansHaveSameInitAndProxyBehaviorAsExplicitRegistration() {
        Behavior explicit = runExplicit();
        GreetingImpl.reset();
        Behavior scanned = runScanned();
        assertEquals(explicit, scanned);
    }

    @Test
    void scanIsOnlyAllowedInNewState() {
        MiniApplicationContext context = newContext();
        context.scan(FIXTURE_PACKAGE);
        context.start();

        MiniSpringException running = assertThrows(MiniSpringException.class,
                () -> context.scan(FIXTURE_PACKAGE));
        assertEquals(ErrorCode.INVALID_STATE, running.getCode());

        context.close();
        MiniSpringException closed = assertThrows(MiniSpringException.class,
                () -> context.scan(FIXTURE_PACKAGE));
        assertEquals(ErrorCode.INVALID_STATE, closed.getCode());
    }

    @Test
    void duplicateSimpleNamesAcrossPackagesAreRejected() {
        MiniApplicationContext context = newContext();

        MiniSpringException duplicate = assertThrows(MiniSpringException.class,
                () -> context.scan(DUPLICATE_PACKAGE));
        assertEquals(ErrorCode.DUPLICATE_BEAN, duplicate.getCode());
    }

    @Test
    void scanRejectsNameRegisteredExplicitlyBeforeScan() {
        MiniApplicationContext context = newContext();
        context.register("greetingImpl", GreetingImpl.class, ScopeType.SINGLETON);

        MiniSpringException duplicate = assertThrows(MiniSpringException.class,
                () -> context.scan(FIXTURE_PACKAGE));
        assertEquals(ErrorCode.DUPLICATE_BEAN, duplicate.getCode());
    }

    @Test
    void missingPackageFailsExplicitly() {
        MiniApplicationContext context = newContext();

        MiniSpringException missing = assertThrows(MiniSpringException.class,
                () -> context.scan("edu.course.minispring.tests.no.such.package"));
        assertEquals(ErrorCode.INVALID_BEAN_DEFINITION, missing.getCode());
    }

    private Behavior runExplicit() {
        MiniApplicationContext context = newContext();
        context.register("greetingImpl", GreetingImpl.class, ScopeType.SINGLETON);
        context.start();
        return exerciseGreeting(context);
    }

    private Behavior runScanned() {
        MiniApplicationContext context = newContext();
        context.scan(FIXTURE_PACKAGE);
        context.start();
        return exerciseGreeting(context);
    }

    private Behavior exerciseGreeting(MiniApplicationContext context) {
        Greeting greeting = context.getBean(Greeting.class);
        boolean proxy = Proxy.isProxyClass(greeting.getClass());
        String result = greeting.greet();
        List<String> greetingTrace = List.copyOf(trace);
        context.close();
        return new Behavior(proxy, result, greetingTrace,
                GreetingImpl.constructions, GreetingImpl.inits, GreetingImpl.destroys);
    }

    private MiniApplicationContext newContext() {
        trace = new ArrayList<>();
        MetricsBeanFactory[] metrics = new MetricsBeanFactory[1];
        return new MiniApplicationContext(
                Map.of(ScopeType.SINGLETON, new SingletonScope(),
                        ScopeType.PROTOTYPE, new PrototypeScope()),
                new DefaultLifecycleManager(),
                new JdkProxyFactory(trace::add),
                raw -> {
                    metrics[0] = new MetricsBeanFactory(raw);
                    return metrics[0];
                },
                () -> metrics[0].getBeanAccessStats());
    }

    private record Behavior(boolean proxy, String result, List<String> trace,
            int constructions, int inits, int destroys) {
    }
}
