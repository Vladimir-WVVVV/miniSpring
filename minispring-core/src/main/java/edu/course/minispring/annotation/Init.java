package edu.course.minispring.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记 Bean 的初始化回调方法。
 *
 * <p>使用规则（由 {@code DefaultLifecycleManager} 通过反射校验并执行）：</p>
 * <ul>
 *   <li>只能标在方法上，并且必须是 {@code public}、无参数、返回 {@code void}。</li>
 *   <li>同一个类最多只能声明一个 {@code @Init} 方法，多个时抛 {@code LIFECYCLE_FAILED}。</li>
 *   <li>执行时机：对象实例化和构造器依赖注入完成后、对外代理生成之前，每个实际目标对象最多执行一次。</li>
 *   <li>若初始化方法抛出异常，会包装为 {@code LIFECYCLE_FAILED}（原始异常放入 cause），
 *       该对象不会被当作成功单例缓存。</li>
 * </ul>
 *
 * <p>本注解只作用于“已经注册并由容器创建”的 Bean，不负责自动发现 Bean。
 * 保留策略为 {@code RUNTIME}，框架在运行时通过反射读取。</p>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Init {
}
