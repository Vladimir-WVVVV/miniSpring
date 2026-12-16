package edu.course.minispring.internal.lifecycle;

/**
 * 生命周期管理契约：只操作原始目标对象（target），不接触代理对象。
 *
 * <p>负责三件事：</p>
 * <ol>
 *   <li>校验并执行 {@code @Init}；</li>
 *   <li>登记已成功初始化的单例原始目标，并保留初始化完成顺序；</li>
 *   <li>在代理失败清理或容器关闭时执行 {@code @Destroy}。</li>
 * </ol>
 *
 * <p>所有方法只保证单线程正确性。实现类见
 * {@link DefaultLifecycleManager}。</p>
 */
public interface LifecycleManager extends AutoCloseable {
    /**
     * 校验并执行新创建原始目标上的初始化回调。
     *
     * <p>校验 {@code @Init}/{@code @Destroy} 必须为 public、无参、void，
     * 且同一类最多各一个；不满足时抛 {@code LIFECYCLE_FAILED}。
     * 本方法只执行初始化，不负责登记单例。</p>
     *
     * @param beanName Bean 名称，用于错误信息
     * @param target   新创建并完成构造器注入的原始对象
     */
    void initialize(String beanName, Object target);

    /**
     * 登记一个已成功初始化的单例原始目标（在生成代理之前调用）。
     * 调用顺序即初始化完成顺序，关闭时按此顺序的逆序销毁。
     *
     * @param beanName         Bean 名称
     * @param initializedTarget 已成功执行过初始化的原始目标（不是代理）
     */
    void registerSingleton(String beanName, Object initializedTarget);

    /**
     * 移除登记并立即销毁一个单例原始目标，最多销毁一次。
     * 用于“初始化成功但代理生成失败”时的清理：先移除登记，
     * 即使销毁失败也不会再次销毁同一目标。
     *
     * @param beanName Bean 名称；未登记时不做任何事
     */
    void destroySingleton(String beanName);

    /**
     * 关闭生命周期管理器：按登记顺序的逆序销毁所有已登记单例。
     * 某个销毁失败后继续清理其余单例，最后汇总报告；
     * 多次调用只实际清理一次，清理完成后仍保持关闭状态。
     */
    @Override
    void close();
}
