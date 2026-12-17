package edu.course.minispring.tests.framework.scope;

import edu.course.minispring.annotation.Destroy;
import edu.course.minispring.annotation.Init;
import edu.course.minispring.api.BeanAccessStats;
import edu.course.minispring.api.ScopeType;
import edu.course.minispring.context.MiniApplicationContext;
import edu.course.minispring.internal.aop.ProxyFactory;
import edu.course.minispring.internal.lifecycle.DefaultLifecycleManager;
import edu.course.minispring.internal.scope.PrototypeScope;
import edu.course.minispring.internal.scope.Scope;
import edu.course.minispring.internal.scope.SingletonScope;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * B 的真实容器测试支持工具。
 *
 * <p>装配关系：</p>
 * <ul>
 *   <li>真实的 A：{@code MiniApplicationContext} / {@code DefaultBeanFactory} / Registry；</li>
 *   <li>真实的 B：{@code SingletonScope} / {@code PrototypeScope} / {@code DefaultLifecycleManager}；</li>
 *   <li>测试替身：{@code ProxyFactory}（因为 C 的 AOP 尚未在此类测试中装配）和
 *       统计装饰器（直通 + 零快照，仅满足 Context 构造参数）。</li>
 * </ul>
 *
 * <p>这里的 fixture 都带静态计数/事件列表，用来断言构造、@Init、@Destroy 的次数和顺序。
 * 仅限测试源码使用，绝不能进入生产装配。</p>
 */
public final class ContainerTestSupport {
    private ContainerTestSupport() {
    }

    public static MiniApplicationContext newContext() {
        return newContext(target -> target);
    }

    public static MiniApplicationContext newContext(ProxyFactory proxyFactory) {
        Map<ScopeType, Scope> scopes = Map.of(
                ScopeType.SINGLETON, new SingletonScope(),
                ScopeType.PROTOTYPE, new PrototypeScope());
        return new MiniApplicationContext(
                scopes,
                new DefaultLifecycleManager(),
                proxyFactory,
                factory -> factory,
                () -> new BeanAccessStats(0, 0, 0));
    }

    /** Test-only JDK proxy factory; C's real AOP implementation is not merged yet. */
    public static ProxyFactory jdkProxyFactory() {
        return target -> {
            Class<?>[] interfaces = target.getClass().getInterfaces();
            if (interfaces.length == 0) {
                return target;
            }
            return Proxy.newProxyInstance(
                    target.getClass().getClassLoader(),
                    interfaces,
                    (proxy, method, args) -> {
                        try {
                            return method.invoke(target, args);
                        } catch (InvocationTargetException ex) {
                            throw ex.getCause();
                        }
                    });
        };
    }

    public static void resetAll() {
        GreetingService.reset();
        PrototypeTask.reset();
        OrderedBean.reset();
        CleanupBean.reset();
        FailingInitBean.reset();
    }

    public interface Greeting {
        String hello();
    }

    public static final class GreetingService implements Greeting {
        public static int constructions;
        public static int inits;
        public static int destroys;
        public static GreetingService lastTarget;

        public GreetingService() {
            constructions++;
            lastTarget = this;
        }

        @Init
        public void init() {
            inits++;
        }

        @Destroy
        public void destroy() {
            destroys++;
        }

        @Override
        public String hello() {
            return "hello";
        }

        private static void reset() {
            constructions = 0;
            inits = 0;
            destroys = 0;
            lastTarget = null;
        }
    }

    public static final class PrototypeTask {
        public static int constructions;
        public static int inits;
        public static int destroys;

        public PrototypeTask() {
            constructions++;
        }

        @Init
        public void init() {
            inits++;
        }

        @Destroy
        public void destroy() {
            destroys++;
        }

        private static void reset() {
            constructions = 0;
            inits = 0;
            destroys = 0;
        }
    }

    public static final class TaskHolder {
        private final PrototypeTask task;

        public TaskHolder(PrototypeTask task) {
            this.task = task;
        }

        public PrototypeTask task() {
            return task;
        }
    }

    public static final class OrderedBean {
        public static final List<String> events = new ArrayList<>();
        public static int sequence;
        public static int failDestroyAt = -1;

        private final int index;

        public OrderedBean() {
            index = sequence++;
        }

        @Init
        public void init() {
            events.add("init-" + index);
        }

        @Destroy
        public void destroy() {
            events.add("destroy-" + index);
            if (index == failDestroyAt) {
                throw new IllegalStateException("destroy boom " + index);
            }
        }

        public int index() {
            return index;
        }

        private static void reset() {
            events.clear();
            sequence = 0;
            failDestroyAt = -1;
        }
    }

    public static final class CleanupBean {
        public static int constructions;
        public static int inits;
        public static int destroys;

        public CleanupBean() {
            constructions++;
        }

        @Init
        public void init() {
            inits++;
        }

        @Destroy
        public void destroy() {
            destroys++;
        }

        private static void reset() {
            constructions = 0;
            inits = 0;
            destroys = 0;
        }
    }

    public static final class FailingInitBean {
        public static int constructions;
        public static int destroys;

        public FailingInitBean() {
            constructions++;
        }

        @Init
        public void init() {
            throw new IllegalStateException("init boom");
        }

        @Destroy
        public void destroy() {
            destroys++;
        }

        private static void reset() {
            constructions = 0;
            destroys = 0;
        }
    }
}
