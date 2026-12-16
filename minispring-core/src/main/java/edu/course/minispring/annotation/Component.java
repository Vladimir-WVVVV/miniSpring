package edu.course.minispring.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记可被组件扫描器发现的 Bean 实现类。
 *
 * <p>使用规则（由 {@code ComponentScanner} 读取）：</p>
 * <ul>
 *   <li>只能标在具体类上；接口、抽象类、枚举、注解和非静态内部类会被扫描器忽略。</li>
 *   <li>只识别类上直接标注的注解，不处理组合注解、继承注解或属性配置。</li>
 *   <li>扫描得到的 Bean 默认按单例注册，Bean 名称取类简单名首字母小写
 *       （例如 {@code VenueStore} → {@code venueStore}）。</li>
 *   <li>扫描器只登记 {@code BeanDefinition}，对象创建、构造器注入、生命周期回调与代理
 *       仍由现有容器流程负责。</li>
 * </ul>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Component {
}
