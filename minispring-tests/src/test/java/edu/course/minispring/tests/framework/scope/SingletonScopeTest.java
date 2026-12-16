package edu.course.minispring.tests.framework.scope;

import edu.course.minispring.annotation.Destroy;
import edu.course.minispring.annotation.Init;
import edu.course.minispring.exception.MiniSpringException;
import edu.course.minispring.internal.beans.ManagedBean;
import edu.course.minispring.internal.lifecycle.DefaultLifecycleManager;
import edu.course.minispring.internal.scope.Scope;
import edu.course.minispring.internal.scope.SingletonScope;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 不启动真实容器，直接用 {@link SingletonScope} 验证 T02 与单例作用域边界。
 *
 * <p>对应关系：</p>
 * <ul>
 *   <li>{@code reusesSameFinalObjectAndCallsCreatorOnce}：同名两次获取返回同一个
 *       ManagedBean，creator 只调用一次（T02 的核心断言）。</li>
 *   <li>{@code differentBeanNamesAreCreatedIndependently}：不同 Bean 名各自缓存。</li>
 *   <li>{@code failedCreationIsNotCached}：creator 抛异常时不写缓存，下次可重试。</li>
 *   <li>{@code recursiveCreationReentersScopeWithoutCorruptingCache}：creator 递归获取
 *       另一个单例时重入 Scope 不会破坏缓存（不能使用 computeIfAbsent）。</li>
 *   <li>{@code clearReleasesReferencesWithoutInvokingCallbacks}：clear 只清引用，
 *       不调用 @Destroy，下次获取重新创建。</li>
 *   <li>{@code singletonIsInitializedOnceAndDestroyedOnceAcrossRepeatedGets}：
 *       Scope 与 Lifecycle 组合，多次获取只初始化一次，关闭时销毁原始目标一次。</li>
 *   <li>{@code initializationFailureIsNotCachedAndCanBeRetried}：@Init 失败时
 *       创建失败、不缓存，重试会重新构造。</li>
 * </ul>
 */
public class SingletonScopeTest {
    private final Scope scope = new SingletonScope();

    @Test
    void reusesSameFinalObjectAndCallsCreatorOnce() {
        AtomicInteger creations = new AtomicInteger();
        Supplier<ManagedBean> creator = countingCreator(creations);

        ManagedBean first = scope.get("venueService", creator);
        ManagedBean second = scope.get("venueService", creator);

        assertSame(first, second);
        assertSame(first.exposedObject(), second.exposedObject());
        assertEquals(1, creations.get());
    }

    @Test
    void differentBeanNamesAreCreatedIndependently() {
        AtomicInteger creations = new AtomicInteger();
        Supplier<ManagedBean> creator = countingCreator(creations);

        ManagedBean first = scope.get("first", creator);
        ManagedBean second = scope.get("second", creator);

        assertNotSame(first.exposedObject(), second.exposedObject());
        assertEquals(2, creations.get());
    }

    @Test
    void failedCreationIsNotCached() {
        AtomicInteger attempts = new AtomicInteger();
        Supplier<ManagedBean> creator = () -> {
            if (attempts.incrementAndGet() == 1) {
                throw new IllegalStateException("boom");
            }
            return managed(new Object());
        };

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> scope.get("recoverable", creator));
        assertEquals("boom", error.getMessage());

        ManagedBean recovered = scope.get("recoverable", creator);

        assertNotNull(recovered);
        assertEquals(2, attempts.get());
    }

    @Test
    void recursiveCreationReentersScopeWithoutCorruptingCache() {
        AtomicInteger innerCreations = new AtomicInteger();
        AtomicInteger outerCreations = new AtomicInteger();
        Supplier<ManagedBean> inner = countingCreator(innerCreations);
        Supplier<ManagedBean> outer = () -> {
            outerCreations.incrementAndGet();
            ManagedBean dependency = scope.get("inner", inner);
            return managed(new Object[]{dependency.exposedObject()});
        };

        ManagedBean outerBean = scope.get("outer", outer);

        assertSame(outerBean, scope.get("outer", outer));
        assertSame(scope.get("inner", inner), scope.get("inner", inner));
        assertEquals(1, outerCreations.get());
        assertEquals(1, innerCreations.get());
    }

    @Test
    void clearReleasesReferencesWithoutInvokingCallbacks() {
        AtomicInteger creations = new AtomicInteger();
        Supplier<ManagedBean> creator = countingCreator(creations);

        ManagedBean first = scope.get("bean", creator);
        scope.clear();
        ManagedBean second = scope.get("bean", creator);

        assertNotSame(first.exposedObject(), second.exposedObject());
        assertEquals(2, creations.get());
    }

    @Test
    void singletonIsInitializedOnceAndDestroyedOnceAcrossRepeatedGets() {
        List<String> events = new ArrayList<>();
        DefaultLifecycleManager lifecycle = new DefaultLifecycleManager();
        Supplier<ManagedBean> creator = () -> {
            RecordingBean bean = new RecordingBean(events);
            lifecycle.initialize("singleton", bean);
            lifecycle.registerSingleton("singleton", bean);
            return managed(bean);
        };

        ManagedBean first = scope.get("singleton", creator);
        ManagedBean second = scope.get("singleton", creator);

        assertSame(first, second);
        assertEquals(List.of("init"), events);

        lifecycle.close();

        assertEquals(List.of("init", "destroy"), events);
    }

    @Test
    void initializationFailureIsNotCachedAndCanBeRetried() {
        List<String> events = new ArrayList<>();
        DefaultLifecycleManager lifecycle = new DefaultLifecycleManager();
        AtomicInteger attempts = new AtomicInteger();
        Supplier<ManagedBean> creator = () -> {
            attempts.incrementAndGet();
            FailingInitBean bean = new FailingInitBean(events);
            lifecycle.initialize("failing", bean);
            lifecycle.registerSingleton("failing", bean);
            return managed(bean);
        };

        assertThrows(MiniSpringException.class, () -> scope.get("failing", creator));
        assertThrows(MiniSpringException.class, () -> scope.get("failing", creator));

        assertEquals(2, attempts.get());
        assertEquals(List.of("init-attempt", "init-attempt"), events);
    }

    private static Supplier<ManagedBean> countingCreator(AtomicInteger counter) {
        return () -> {
            counter.incrementAndGet();
            return managed(new Object());
        };
    }

    private static ManagedBean managed(Object target) {
        return new ManagedBean(target, target);
    }

    public static final class RecordingBean {
        private final List<String> events;

        private RecordingBean(List<String> events) {
            this.events = events;
        }

        @Init
        public void init() {
            events.add("init");
        }

        @Destroy
        public void destroy() {
            events.add("destroy");
        }
    }

    public static final class FailingInitBean {
        private final List<String> events;

        private FailingInitBean(List<String> events) {
            this.events = events;
        }

        @Init
        public void init() {
            events.add("init-attempt");
            throw new IllegalStateException("init boom");
        }
    }
}
