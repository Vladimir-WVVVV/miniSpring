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
 * 生命周期管理器默认实现：负责校验/执行 {@code @Init}、{@code @Destroy}，
 * 以及按正确顺序销毁已初始化的单例原始目标。
 *
 * <p>设计要点：</p>
 * <ul>
 *   <li>只操作原始 target，不接触代理对象（代理生成由 A 的创建流程调用 C 的 ProxyFactory）。</li>
 *   <li>用 {@link LinkedHashMap} 保存已登记单例：插入顺序就是 A 调用
 *       {@link #registerSingleton} 的顺序，也就是“成功初始化完成顺序”；
 *       关闭时倒序遍历即逆序销毁。</li>
 *   <li>回调只扫描目标对象实际类通过 {@code getDeclaredMethods()} 声明的方法；
 *       必须是 public、无参、void，且同一类最多一个 {@code @Init} 和一个 {@code @Destroy}
 *       （组内约定，不处理父类继承的回调）。</li>
 *   <li>{@code @Destroy} 在 {@link #initialize} 时也一并校验，让错误的回调配置
 *       在对象创建阶段就暴露，而不是拖到容器关闭时。</li>
 *   <li>单线程使用；只有一个 {@code closed} 标志，不做并发控制。</li>
 * </ul>
 */
public final class DefaultLifecycleManager implements LifecycleManager {
    /**
     * 已成功初始化的单例原始目标。
     *
     * <p>key = Bean 名称；value = 原始 target（绝不是代理）。
     * 使用 LinkedHashMap 保留插入顺序，供关闭时逆序销毁。</p>
     */
    private final Map<String, Object> initializedSingletons = new LinkedHashMap<>();

    /** 是否已经关闭；close 设为 true 后不会再次清理，即使上一次清理抛出了异常。 */
    private boolean closed;

    /**
     * 校验并执行初始化回调。
     *
     * <p>注意这里只执行 {@code @Init}，不登记单例；登记由
     * {@link #registerSingleton} 单独完成，调用时机由 A 的创建流程控制。</p>
     */
    @Override
    public void initialize(String beanName, Object target) {
        requireOpen(beanName);
        requireTarget(beanName, target);

        // 先找到并校验 @Init 和 @Destroy，再执行 @Init。
        // 这样如果 @Destroy 签名非法，会在创建阶段就直接报 LIFECYCLE_FAILED，
        // 不会出现“对象初始化了一半才发现销毁配置错误”的情况。
        Method initMethod = findCallback(beanName, target.getClass(), Init.class);
        findCallback(beanName, target.getClass(), Destroy.class);

        if (initMethod != null) {
            // 每个新创建的实际目标执行一次 @Init；异常会包装为 LIFECYCLE_FAILED。
            invoke(beanName, target, initMethod, "initialization");
        }
    }

    /**
     * 登记已成功初始化的单例原始目标。
     *
     * <p>A 在 {@code initialize} 成功之后、生成代理之前调用本方法。
     * 使用 LinkedHashMap 的插入顺序记录“初始化完成顺序”，
     * 关闭时据此逆序销毁。</p>
     */
    @Override
    public void registerSingleton(String beanName, Object initializedTarget) {
        requireOpen(beanName);
        requireTarget(beanName, initializedTarget);
        if (initializedSingletons.containsKey(beanName)) {
            // 正常情况下同一个 Bean 名只会登记一次；重复登记说明调用方状态有误。
            // 保留已有对象，不覆盖，并明确报错。
            throw failure(beanName, "Singleton target is already registered");
        }
        // 保存原始 target，而不是代理对象：@Destroy 必须作用在原始对象上。
        initializedSingletons.put(beanName, initializedTarget);
    }

    /**
     * 移除登记并立即销毁一个单例目标（最多一次）。
     *
     * <p>典型场景：单例初始化成功并已登记，但随后代理生成失败。
     * A 捕获代理异常后调用本方法清理；先移除登记再调用 @Destroy，
     * 保证即使销毁方法抛异常，也不会在之后 close 时重复销毁同一目标。</p>
     */
    @Override
    public void destroySingleton(String beanName) {
        // 先从表中移除，保证“最多销毁一次”；
        // 如果本来就没有登记过，remove 返回 null，直接无操作。
        Object target = initializedSingletons.remove(beanName);
        if (target != null) {
            destroyTarget(beanName, target);
        }
    }

    /**
     * 关闭生命周期管理器：按初始化完成顺序的逆序销毁所有已登记单例。
     *
     * <p>流程：</p>
     * <ol>
     *   <li>幂等：已经关闭就直接返回；</li>
     *   <li>先置 closed=true，防止重入或重复清理；</li>
     *   <li>复制一份登记表并立即清空，保证即使下面销毁失败，引用也已被释放；</li>
     *   <li>倒序遍历快照，逐个调用 @Destroy；</li>
     *   <li>收集所有失败，最后抛一个汇总异常：第一个失败作为 cause，其余作为 suppressed。</li>
     * </ol>
     */
    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;

        // 先快照再清空：如果某个 @Destroy 抛异常，随后仍然要继续处理其他单例，
        // 同时容器也不能继续持有这些对象引用（即使最终报告清理失败）。
        List<Map.Entry<String, Object>> entries = new ArrayList<>(initializedSingletons.entrySet());
        initializedSingletons.clear();

        List<MiniSpringException> failures = new ArrayList<>();
        // 逆序遍历：最后成功初始化的单例最先销毁。
        for (int i = entries.size() - 1; i >= 0; i--) {
            Map.Entry<String, Object> entry = entries.get(i);
            try {
                destroyTarget(entry.getKey(), entry.getValue());
            } catch (RuntimeException ex) {
                // 单个销毁失败不能中断后续单例的清理，先记录下来。
                failures.add(asLifecycleFailure(entry.getKey(), ex));
            }
        }

        if (!failures.isEmpty()) {
            // 汇总报告：第一个失败作为 cause，其余失败作为 suppressed，
            // 消息中给出失败数量，方便调用方和测试识别。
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

    /**
     * 对单个原始目标执行销毁回调（如果没有 {@code @Destroy} 则什么也不做）。
     */
    private void destroyTarget(String beanName, Object target) {
        Method destroyMethod = findCallback(beanName, target.getClass(), Destroy.class);
        if (destroyMethod != null) {
            invoke(beanName, target, destroyMethod, "destruction");
        }
    }

    /**
     * 在目标类声明的所有方法中查找指定注解的回调方法。
     *
     * <p>规则：</p>
     * <ul>
     *   <li>只看当前类 {@code getDeclaredMethods()} 声明的方法，不扫描父类；</li>
     *   <li>跳过编译器生成的桥接方法/合成方法；</li>
     *   <li>同一注解找到多个方法时直接报错，不依赖反射返回顺序；</li>
     *   <li>找到后校验签名：public、无参、返回 void。</li>
     * </ul>
     */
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

    /**
     * 校验回调方法是否符合 public、无参、void 的约定。
     * 不符合时抛 LIFECYCLE_FAILED，消息中带上 Bean 名、类名、方法名。
     */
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

    /**
     * 反射调用生命周期回调，并把反射异常转换成统一的框架异常。
     *
     * <p>Method.invoke 会把目标方法抛出的异常包在 InvocationTargetException 中；
     * 这里解开它，把原始异常作为 cause 放进 LIFECYCLE_FAILED，
     * 方便调用方看到真正失败原因。</p>
     */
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

    /** 已关闭后不允许再初始化或登记新的单例。 */
    private void requireOpen(String beanName) {
        if (closed) {
            throw failure(beanName, "Lifecycle manager is already closed");
        }
    }

    /** target 不能为 null；否则生命周期操作没有意义。 */
    private void requireTarget(String beanName, Object target) {
        if (target == null) {
            throw failure(beanName, "Lifecycle target must not be null");
        }
    }

    /**
     * 把清理阶段捕获的异常统一成 LIFECYCLE_FAILED；
     * 如果本来就是 MiniSpringException（例如回调签名/调用失败），保留原样返回。
     */
    private static MiniSpringException asLifecycleFailure(String beanName, RuntimeException ex) {
        if (ex instanceof MiniSpringException miniSpringException) {
            return miniSpringException;
        }
        return new MiniSpringException(
                ErrorCode.LIFECYCLE_FAILED,
                "Failed to destroy singleton bean '" + beanName + "'",
                ex);
    }

    /** 构造带 Bean 名称上下文的 LIFECYCLE_FAILED 异常。 */
    private static MiniSpringException failure(String beanName, String detail) {
        return new MiniSpringException(
                ErrorCode.LIFECYCLE_FAILED,
                "Lifecycle error for bean '" + beanName + "': " + detail);
    }
}
