package edu.course.minispring.internal.scope;

import edu.course.minispring.internal.beans.ManagedBean;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * SINGLETON（单例）作用域策略实现。
 *
 * <p>规则：</p>
 * <ol>
 *   <li>同一 Bean 名称第一次请求时调用 {@code creator} 创建；</li>
 *   <li>创建成功后把返回的 {@link ManagedBean} 放入缓存，后续请求直接复用；</li>
 *   <li>创建失败（{@code creator} 抛异常）时不写入缓存，下一次请求会重新尝试；</li>
 *   <li>缓存的是 {@code ManagedBean}，其中 {@code exposedObject} 是最终对外对象
 *       （有代理时就是同一个代理）。</li>
 * </ol>
 *
 * <p>只保证单线程正确性。{@link #clear()} 只清引用，不调用 {@code @Destroy}。</p>
 */
public final class SingletonScope implements Scope {
    /** key = Bean 名称，value = 已经成功创建的原始目标 + 最终对外对象。 */
    private final Map<String, ManagedBean> singletons = new HashMap<>();

    @Override
    public ManagedBean get(String beanName, Supplier<ManagedBean> creator) {
        // 第一步：先查缓存。命中说明该单例已经成功创建，直接返回同一个对象，
        // 不会再次调用 creator（因此不会重复构造、初始化或生成代理）。
        ManagedBean cached = singletons.get(beanName);
        if (cached != null) {
            return cached;
        }

        // 第二步：未命中才调用 creator 创建对象。
        //
        // 这里故意写成“先查 → 再调 creator → 最后 put”，而不是
        // singletons.computeIfAbsent(beanName, ...)：
        // creator 内部会递归解析依赖，可能再次进入同一个 SingletonScope；
        // computeIfAbsent 在执行映射函数期间修改同一个 Map，单线程下也会出问题。
        //
        // 另外，在 creator 返回前不写入任何占位值；如果 creator 抛出异常，
        // 异常会原样向上传播，缓存里不会留下失败结果。
        ManagedBean created = creator.get();

        // 第三步：只有 creator 正常返回后才写入缓存，保证“失败不缓存”。
        singletons.put(beanName, created);
        return created;
    }

    @Override
    public void clear() {
        // 容器关闭时由 Context 调用：只释放对本作用域对象的引用。
        // 真正的 @Destroy 生命周期清理由 LifecycleManager.close() 负责，不在这里调用。
        singletons.clear();
    }
}
