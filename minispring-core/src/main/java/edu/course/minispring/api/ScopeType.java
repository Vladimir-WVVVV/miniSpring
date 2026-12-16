package edu.course.minispring.api;

/**
 * Bean 作用域标识，只表示“采用哪种创建/复用规则”，本身不包含实现逻辑。
 *
 * <p>两种作用域的具体策略由
 * {@link edu.course.minispring.internal.scope.Scope} 的实现类负责：</p>
 * <ul>
 *   <li>{@link #SINGLETON}：同一容器、同一 Bean 名称只成功创建一次，
 *       后续获取都返回同一个最终对外对象（有代理时就是同一个代理）。</li>
 *   <li>{@link #PROTOTYPE}：每次请求都创建新对象，容器不缓存、也不自动销毁。</li>
 * </ul>
 *
 * <p>注意区分概念：这里的 singleton 是容器作用域，不等于 GoF 单例模式；
 * prototype 作用域也不等于 GoF 原型模式。容器只要求单线程正确性。</p>
 */
public enum ScopeType {
    /** 单例作用域：第一次创建成功后缓存最终对外对象，后续复用。 */
    SINGLETON,

    /** 原型作用域：每次请求都创建新的对象，不缓存。 */
    PROTOTYPE
}
