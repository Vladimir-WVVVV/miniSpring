package edu.course.minispring.internal.scope;

import edu.course.minispring.internal.beans.ManagedBean;
import java.util.function.Supplier;

/**
 * 作用域策略接口：决定“同一个 Bean 名称再次请求时是复用还是新建”。
 *
 * <p>两种实现分工：</p>
 * <ul>
 *   <li>{@link SingletonScope}：缓存创建成功的 {@link ManagedBean}，之后直接复用；</li>
 *   <li>{@link PrototypeScope}：每次请求都调用 {@code creator}，不保存任何引用。</li>
 * </ul>
 *
 * <p>{@link #get(String, Supplier)} 只负责作用域规则，不负责构造对象、依赖注入、
 * 生命周期回调或生成代理——这些都由 {@code creator}（最终由 A 的工厂创建流程）完成。
 * 这样作用域规则与对象创建流程解耦。</p>
 *
 * <p>实现注意：{@code creator} 内部可能递归解析其他依赖并再次进入同一个 Scope，
 * 因此实现不能使用带递归创建逻辑的 {@code Map.computeIfAbsent}。
 * 容器只要求单线程正确性。</p>
 */
public interface Scope {
    /**
     * 按作用域规则获取 Bean。
     *
     * @param beanName Bean 名称
     * @param creator  真正创建 Bean 的回调；只能成功时返回完整 {@link ManagedBean}
     * @return 本次请求对应的 {@link ManagedBean}
     *
     * <p>SINGLETON：命中缓存就复用；未命中才调用 creator，成功结果写入缓存。
     * creator 抛异常时不写入缓存，异常原样向上传播。</p>
     * <p>PROTOTYPE：每次调用 creator 并直接返回，不缓存。</p>
     */
    ManagedBean get(String beanName, Supplier<ManagedBean> creator);

    /**
     * 释放本作用域保存的引用（容器关闭时调用）。
     * 只清引用，不调用任何生命周期回调，也不负责销毁对象。
     */
    void clear();
}
