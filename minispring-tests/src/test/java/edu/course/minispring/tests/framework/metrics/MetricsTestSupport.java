package edu.course.minispring.tests.framework.metrics;

import edu.course.minispring.api.ScopeType;
import edu.course.minispring.context.MiniApplicationContext;
import edu.course.minispring.internal.aop.JdkProxyFactory;
import edu.course.minispring.internal.lifecycle.DefaultLifecycleManager;
import edu.course.minispring.internal.metrics.MetricsBeanFactory;
import edu.course.minispring.internal.scope.PrototypeScope;
import edu.course.minispring.internal.scope.SingletonScope;
import java.util.Map;
import java.util.function.Consumer;

/** D's test/demo assembly. All A/B/C/D collaborators are real production implementations. */
public final class MetricsTestSupport {
    private MetricsTestSupport() {
    }

    public static MiniApplicationContext newContext(Consumer<String> trace) {
        MetricsBeanFactory[] metrics = new MetricsBeanFactory[1];
        return new MiniApplicationContext(
                Map.of(ScopeType.SINGLETON, new SingletonScope(), ScopeType.PROTOTYPE, new PrototypeScope()),
                new DefaultLifecycleManager(), new JdkProxyFactory(trace),
                raw -> {
                    metrics[0] = new MetricsBeanFactory(raw);
                    return metrics[0];
                },
                () -> metrics[0].getBeanAccessStats());
    }
}
