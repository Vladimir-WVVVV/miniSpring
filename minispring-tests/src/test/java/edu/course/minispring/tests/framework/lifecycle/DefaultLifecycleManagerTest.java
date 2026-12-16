package edu.course.minispring.tests.framework.lifecycle;

import edu.course.minispring.annotation.Destroy;
import edu.course.minispring.annotation.Init;
import edu.course.minispring.exception.ErrorCode;
import edu.course.minispring.exception.MiniSpringException;
import edu.course.minispring.internal.lifecycle.DefaultLifecycleManager;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 不启动真实容器，直接用 {@link DefaultLifecycleManager} 验证 T08 与生命周期边界。
 *
 * <p>覆盖类别：</p>
 * <ul>
 *   <li>初始化：每个目标执行一次 @Init；无回调时合法；@Init 失败保留原始 cause。</li>
 *   <li>销毁顺序：已登记单例按初始化完成顺序逆序销毁；重复 close 幂等；
 *       某个销毁失败继续清理其余并汇总异常。</li>
 *   <li>清理入口：destroySingleton 最多销毁一次；失败后登记已移除；
 *       未登记名称无操作；未登记的原型不销毁。</li>
 *   <li>回调校验：非 public、有参数、非 void、同类多个 @Init/@Destroy 均报
 *       LIFECYCLE_FAILED；非法 @Destroy 在 initialize 阶段就拒绝且不先执行 @Init。</li>
 *   <li>状态保护：重复登记、close 后 initialize/register 均被拒绝。</li>
 * </ul>
 */
public class DefaultLifecycleManagerTest {
    private final List<String> events = new ArrayList<>();
    private final DefaultLifecycleManager lifecycle = new DefaultLifecycleManager();

    @Test
    void initRunsOnceForEachCreatedTarget() {
        lifecycle.initialize("first", new RecordingBean("first", events));
        lifecycle.initialize("second", new RecordingBean("second", events));

        assertEquals(List.of("first:init", "second:init"), events);
    }

    @Test
    void beanWithoutCallbacksIsAccepted() {
        lifecycle.initialize("plain", new PlainBean());
        lifecycle.registerSingleton("plain", new PlainBean());

        lifecycle.close();

        assertTrue(events.isEmpty());
    }

    @Test
    void singletonsAreDestroyedInReverseInitializationOrder() {
        register("a", new RecordingBean("a", events));
        register("b", new RecordingBean("b", events));
        register("c", new RecordingBean("c", events));

        lifecycle.close();

        assertEquals(List.of(
                "a:init", "b:init", "c:init",
                "c:destroy", "b:destroy", "a:destroy"), events);
    }

    @Test
    void closeIsIdempotent() {
        register("a", new RecordingBean("a", events));

        lifecycle.close();
        lifecycle.close();

        assertEquals(List.of("a:init", "a:destroy"), events);
    }

    @Test
    void closeContinuesAfterDestroyFailuresAndAggregatesThem() {
        register("a", new FailingDestroyBean("a", events, true));
        register("b", new RecordingBean("b", events));
        register("c", new FailingDestroyBean("c", events, true));

        MiniSpringException error = assertThrows(MiniSpringException.class, lifecycle::close);

        assertEquals(ErrorCode.LIFECYCLE_FAILED, error.getCode());
        assertTrue(error.getMessage().contains("2"), error.getMessage());
        assertEquals(1, error.getSuppressed().length);
        assertEquals(List.of(
                "a:init", "b:init", "c:init",
                "c:destroy", "b:destroy", "a:destroy"), events);
    }

    @Test
    void destroySingletonRunsDestroyAtMostOnce() {
        RecordingBean bean = new RecordingBean("a", events);
        lifecycle.initialize("a", bean);
        lifecycle.registerSingleton("a", bean);

        lifecycle.destroySingleton("a");
        lifecycle.destroySingleton("a");
        lifecycle.close();

        assertEquals(List.of("a:init", "a:destroy"), events);
    }

    @Test
    void destroySingletonFailureStillRemovesTracking() {
        FailingDestroyBean bean = new FailingDestroyBean("a", events, true);
        lifecycle.initialize("a", bean);
        lifecycle.registerSingleton("a", bean);

        assertThrows(MiniSpringException.class, () -> lifecycle.destroySingleton("a"));
        lifecycle.destroySingleton("a");
        lifecycle.close();

        assertEquals(List.of("a:init", "a:destroy"), events);
    }

    @Test
    void unregisteredPrototypeTargetIsNotDestroyed() {
        lifecycle.initialize("prototype", new RecordingBean("prototype", events));

        lifecycle.close();

        assertEquals(List.of("prototype:init"), events);
    }

    @Test
    void initFailureIsReportedWithOriginalCause() {
        MiniSpringException error = assertThrows(MiniSpringException.class,
                () -> lifecycle.initialize("bad", new FailingInitBean()));

        assertEquals(ErrorCode.LIFECYCLE_FAILED, error.getCode());
        assertInstanceOf(IllegalStateException.class, error.getCause());
        assertEquals("init boom", error.getCause().getMessage());
    }

    @Test
    void privateInitMethodIsRejected() {
        assertInvalidInit(new PrivateInitBean(), "public");
    }

    @Test
    void initMethodWithParametersIsRejected() {
        assertInvalidInit(new ParameterInitBean(), "parameters");
    }

    @Test
    void nonVoidInitMethodIsRejected() {
        assertInvalidInit(new NonVoidInitBean(), "void");
    }

    @Test
    void multipleInitMethodsAreRejected() {
        MiniSpringException error = assertThrows(MiniSpringException.class,
                () -> lifecycle.initialize("bad", new MultipleInitBean()));

        assertEquals(ErrorCode.LIFECYCLE_FAILED, error.getCode());
        assertTrue(error.getMessage().contains("@Init"), error.getMessage());
    }

    @Test
    void invalidDestroyIsRejectedDuringInitializationBeforeInitRuns() {
        MiniSpringException error = assertThrows(MiniSpringException.class,
                () -> lifecycle.initialize("bad", new InvalidDestroyBean(events)));

        assertEquals(ErrorCode.LIFECYCLE_FAILED, error.getCode());
        assertTrue(error.getMessage().contains("@Destroy"), error.getMessage());
        assertTrue(events.isEmpty(), "init must not run when @Destroy is invalid");
    }

    @Test
    void duplicateSingletonRegistrationIsRejected() {
        RecordingBean bean = new RecordingBean("a", events);
        lifecycle.initialize("a", bean);
        lifecycle.registerSingleton("a", bean);

        MiniSpringException error = assertThrows(MiniSpringException.class,
                () -> lifecycle.registerSingleton("a", bean));

        assertEquals(ErrorCode.LIFECYCLE_FAILED, error.getCode());
    }

    @Test
    void initializeAndRegistrationAreRejectedAfterClose() {
        lifecycle.close();

        assertThrows(MiniSpringException.class,
                () -> lifecycle.initialize("late", new PlainBean()));
        assertThrows(MiniSpringException.class,
                () -> lifecycle.registerSingleton("late", new PlainBean()));
    }

    @Test
    void multipleDestroyMethodsAreRejected() {
        MiniSpringException error = assertThrows(MiniSpringException.class,
                () -> lifecycle.initialize("bad", new MultipleDestroyBean()));

        assertEquals(ErrorCode.LIFECYCLE_FAILED, error.getCode());
        assertTrue(error.getMessage().contains("@Destroy"), error.getMessage());
    }

    @Test
    void destroyMethodWithParametersIsRejected() {
        assertInvalidDestroy(new ParameterDestroyBean(), "parameters");
    }

    @Test
    void nonVoidDestroyMethodIsRejected() {
        assertInvalidDestroy(new NonVoidDestroyBean(), "void");
    }

    @Test
    void destroySingletonForUnknownBeanIsNoOp() {
        assertDoesNotThrow(() -> lifecycle.destroySingleton("missing"));
        assertTrue(events.isEmpty());
    }

    @Test
    void closeStaysClosedAfterFailureAndDoesNotRetryDestruction() {
        register("a", new FailingDestroyBean("a", events, true));

        assertThrows(MiniSpringException.class, lifecycle::close);
        assertDoesNotThrow(lifecycle::close);

        assertEquals(List.of("a:init", "a:destroy"), events);
    }

    private void register(String name, Object bean) {
        lifecycle.initialize(name, bean);
        lifecycle.registerSingleton(name, bean);
    }

    private void assertInvalidInit(Object bean, String expectedMessagePart) {
        MiniSpringException error = assertThrows(MiniSpringException.class,
                () -> lifecycle.initialize("bad", bean));

        assertEquals(ErrorCode.LIFECYCLE_FAILED, error.getCode());
        assertTrue(error.getMessage().contains(expectedMessagePart), error.getMessage());
    }

    private void assertInvalidDestroy(Object bean, String expectedMessagePart) {
        MiniSpringException error = assertThrows(MiniSpringException.class,
                () -> lifecycle.initialize("bad", bean));

        assertEquals(ErrorCode.LIFECYCLE_FAILED, error.getCode());
        assertTrue(error.getMessage().contains(expectedMessagePart), error.getMessage());
    }

    public static final class PlainBean {
    }

    public static final class RecordingBean {
        private final String name;
        private final List<String> events;

        private RecordingBean(String name, List<String> events) {
            this.name = name;
            this.events = events;
        }

        @Init
        public void init() {
            events.add(name + ":init");
        }

        @Destroy
        public void destroy() {
            events.add(name + ":destroy");
        }
    }

    public static final class FailingDestroyBean {
        private final String name;
        private final List<String> events;
        private final boolean fail;

        private FailingDestroyBean(String name, List<String> events, boolean fail) {
            this.name = name;
            this.events = events;
            this.fail = fail;
        }

        @Init
        public void init() {
            events.add(name + ":init");
        }

        @Destroy
        public void destroy() {
            events.add(name + ":destroy");
            if (fail) {
                throw new IllegalStateException(name + " destroy boom");
            }
        }
    }

    public static final class FailingInitBean {
        @Init
        public void init() {
            throw new IllegalStateException("init boom");
        }
    }

    public static final class PrivateInitBean {
        @Init
        private void init() {
        }
    }

    public static final class ParameterInitBean {
        @Init
        public void init(String value) {
        }
    }

    public static final class NonVoidInitBean {
        @Init
        public int init() {
            return 1;
        }
    }

    public static final class MultipleInitBean {
        @Init
        public void first() {
        }

        @Init
        public void second() {
        }
    }

    public static final class InvalidDestroyBean {
        private final List<String> events;

        private InvalidDestroyBean(List<String> events) {
            this.events = events;
        }

        @Init
        public void init() {
            events.add("init");
        }

        @Destroy
        private void destroy() {
        }
    }

    public static final class MultipleDestroyBean {
        @Destroy
        public void first() {
        }

        @Destroy
        public void second() {
        }
    }

    public static final class ParameterDestroyBean {
        @Destroy
        public void destroy(String value) {
        }
    }

    public static final class NonVoidDestroyBean {
        @Destroy
        public int destroy() {
            return 1;
        }
    }
}
