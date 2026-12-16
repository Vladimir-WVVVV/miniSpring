package edu.course.minispring.internal.scope;

import edu.course.minispring.internal.beans.ManagedBean;
import java.util.function.Supplier;

/**
 * PROTOTYPE（原型）作用域策略实现。
 *
 * <p>规则：</p>
 * <ol>
 *   <li>每次请求都调用 {@code creator}，返回全新的 {@link ManagedBean}；</li>
 *   <li>不缓存任何对象，因此也不存在“创建失败后留下状态”的问题；</li>
 *   <li>每个新对象仍会由创建流程完成依赖注入、{@code @Init} 和可能的代理；</li>
 *   <li>容器不登记原型对象，关闭时不会自动调用其 {@code @Destroy}；</li>
 *   <li>如果单例在创建时注入了原型，单例持有的只是创建当时那一个原型对象，
 *       之后每次直接获取原型都会得到新对象，但单例里的引用不会自动刷新。</li>
 * </ol>
 *
 * <p>只保证单线程正确性。</p>
 */
public final class PrototypeScope implements Scope {
    @Override
    public ManagedBean get(String beanName, Supplier<ManagedBean> creator) {
        // 每次请求直接交给 creator 新建对象，不保存任何引用。
        // creator 失败时异常原样向上传播。
        return creator.get();
    }

    @Override
    public void clear() {
        // 原型对象从不缓存，没有被本作用域持有的引用需要释放，因此是空操作。
    }
}
