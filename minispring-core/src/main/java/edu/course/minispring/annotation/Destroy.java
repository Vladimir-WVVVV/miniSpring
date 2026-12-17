package edu.course.minispring.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记 Bean 的销毁回调方法。
 *
 * <p>使用规则（由 {@code DefaultLifecycleManager} 通过反射校验并执行）：</p>
 * <ul>
 *   <li>只能标在方法上，并且必须是 {@code public}、无参数、返回 {@code void}。</li>
 *   <li>同一个类最多只能声明一个 {@code @Destroy} 方法，多个时抛 {@code LIFECYCLE_FAILED}。</li>
 *   <li>只对成功初始化并登记的单例目标生效；prototype 不由容器自动销毁。</li>
 *   <li>容器关闭时按单例“成功初始化完成顺序”的逆序调用；
 *       某个销毁方法抛异常时仍继续清理其余单例，最后统一报告。</li>
 *   <li>代理生成失败时，{@code destroySingleton} 也会调用该回调以清理原始目标。</li>
 * </ul>
 *
 * <p>本注解只作用于“已经注册并由容器创建”的 Bean，不负责自动发现 Bean。
 * 保留策略为 {@code RUNTIME}，框架在运行时通过反射读取。</p>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Destroy {
}
