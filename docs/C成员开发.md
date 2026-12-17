# C 成员开发进度：AOP 动态代理与拦截器

日期：2026-12-11｜分支：`feature/aop`

## 当前交付

已在合并 `develop` 后的 `feature/aop` 基线上完成：

- `internal.aop.JdkProxyFactory`：基于 JDK 动态代理，只暴露目标类实现的接口。
- `MethodInvocation` 具体上下文：每次代理调用独立创建，保存目标、实现方法和参数，并保证目标方法最多执行一次。
- 日志与计时 `MethodInterceptor`：组成固定责任链，顺序为 `log-enter → timer-start → target → timer-end → log-exit`。
- 通过实现类 public 方法上的 `@Monitored` 判断是否增强；未标注接口方法直接调用目标。
- 目标异常解包后原样传播；计时结束和日志退出使用 `finally` 执行。
- 无接口但存在需要增强的 `@Monitored` public 方法时抛出 `AOP_CONFIGURATION_ERROR`。

生产代码没有引入业务模块、第三方 AOP 库、类代理或额外日志系统。`Consumer<String>` 构造器只用于测试观察固定轨迹标签。

## 验证

测试类：`minispring-tests/.../framework/aop/JdkProxyFactoryTest.java`。

覆盖 T09—T11 及边界：正常五步轨迹、目标只执行一次、未标注方法不增强、业务异常原样传播、两个 `finally` 轨迹、无接口配置错误、接口依赖得到代理、具体实现类获取报告 `TYPE_MISMATCH`。

在 Microsoft OpenJDK 21.0.13.1、Maven 3.9.16 下执行：

```text
mvn clean verify
Tests run: 100, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

其中原有 A/B 测试 95 项，C 新增 5 项。该结果只说明当前分支的框架测试通过；D 的统计、场地业务、E 的图书业务尚未合入，Context 的无参默认装配仍待 A 与 D/C 联调。

## 后续联调

1. 与 A 确认默认 Context 使用 `new JdkProxyFactory()`。
2. 与 D 联调统计装饰器，确认代理调用不改变外部 Bean 获取统计。
3. 与 D/E 联调真实业务接口上的 `@Monitored` 方法及异常路径。
