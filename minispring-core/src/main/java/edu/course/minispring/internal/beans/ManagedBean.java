package edu.course.minispring.internal.beans;

/**
 * 一次成功创建的 Bean 的两个引用：原始目标对象与最终对外对象。
 *
 * <p>为什么要分开保存：</p>
 * <ul>
 *   <li>{@code target}：容器自己 new 出来的原始对象。
 *       生命周期回调（{@code @Init}/{@code @Destroy}）必须操作它。</li>
 *   <li>{@code exposedObject}：真正交给调用方/注入到其他 Bean 的对象。
 *       如果该 Bean 被 AOP 增强，它就是 JDK 动态代理；未增强时与 {@code target} 是同一引用。</li>
 * </ul>
 *
 * <p>约定：只有创建、依赖注入、初始化、代理生成全部成功后才构造本对象交给 Scope；
 * 两个字段都不为 null。Scope 缓存的是最终的 {@link #exposedObject()}，
 * 而 {@code LifecycleManager} 只接触 {@link #target()}。</p>
 */
public record ManagedBean(Object target, Object exposedObject) {
}
