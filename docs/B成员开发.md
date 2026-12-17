# B 成员开发手册：作用域与生命周期

> 版本：2026-12-10｜分支：`feature/scope-lifecycle`｜负责人：B
>
> 依据：[任务书 Markdown](miniSpring_综合大作业任务书.md)、[五人分工](MiniSpring_分工.md)、[阶段零接口规范](接口规范_阶段零.md)。
> 本文档记录 B 的实现范围、文件结构、行为规格、测试计划和当日完成清单；不改变阶段零已确认的公共契约。

## 1. 范围

### 1.1 我负责什么

对象创建完成**之后**的作用域规则、生命周期回调和缓存清理：

- `singleton` / `prototype` 两种作用域策略。
- `@Init` / `@Destroy` 回调的发现、校验和调用。
- 单例原始目标与最终对外对象的区分与登记。
- 单例按成功初始化顺序逆序销毁、销毁失败继续清理、重复关闭幂等。
- 代理生成失败后的单例清理入口。
- 对应的框架单元测试（T02、T03、T08）和边界测试。
- 设计文档中的框架核心结构模型图、框架层策略模式、作用域/生命周期执行规则及异常清理。
- 进阶选做：按任务书 §3.2 实现限定范围的 `@Component` 目录扫描（`Component` 注解、`ComponentScanner`、`ApplicationContext/MiniApplicationContext.scan`）与 `ComponentScanTest`，仍只做定义发现与登记，复用现有创建流程。

### 1.2 我不负责什么

- 注册表、定义查找、构造器 DI、循环依赖、容器状态（A）。
- JDK 代理、拦截器、`@Monitored`（C）。
- `MetricsBeanFactory`、访问统计（D）。
- 场地/图书业务和装配（D/E）。
- 不修改 POM、README、公共接口签名，不越界重构其他成员文件（进阶选做 `scan` 入口扩展已获 A 同意，仅新增方法，不改变既有签名）。

## 2. 文件结构

```text
minispring-core/src/main/java/edu/course/minispring/
├── api/
│   └── ScopeType.java                         # 已有契约，不修改
├── annotation/
│   ├── Init.java                              # 已有契约，不修改
│   └── Destroy.java                           # 已有契约，不修改
└── internal/
    ├── beans/
    │   └── ManagedBean.java                   # 已有契约，不修改
    ├── scope/
    │   ├── Scope.java                         # 已有契约，不修改
    │   ├── SingletonScope.java                # 新建：单例策略
    │   └── PrototypeScope.java                # 新建：原型策略
    └── lifecycle/
        ├── LifecycleManager.java              # 已有契约，不修改
        └── DefaultLifecycleManager.java       # 新建：生命周期实现

minispring-tests/src/test/java/edu/course/minispring/tests/
├── framework/
│   ├── scope/
│   │   ├── SingletonScopeTest.java             # 新建：T02 + 边界
│   │   └── PrototypeScopeTest.java             # 新建：T03 + 边界
│   └── lifecycle/
│       └── DefaultLifecycleManagerTest.java    # 新建：T08 + 边界
```

### 2.1 生产类职责

| 类 | 核心职责 | 不做什么 |
| --- | --- | --- |
| `SingletonScope` | 按 Bean 名缓存 `ManagedBean`；创建成功后才写入 | 不创建对象、不调用生命周期、不生成代理 |
| `PrototypeScope` | 每次调用 `creator`，不保存引用 | 不缓存、不销毁、不刷新已注入的依赖 |
| `DefaultLifecycleManager` | 校验并执行 `@Init`/`@Destroy`；登记、逆序销毁单例目标 | 不构造对象、不生成代理、不统计 |

### 2.2 关键签名

```java
public final class SingletonScope implements Scope {
    public ManagedBean get(String beanName, Supplier<ManagedBean> creator);
    public void clear();
}

public final class PrototypeScope implements Scope {
    public ManagedBean get(String beanName, Supplier<ManagedBean> creator);
    public void clear();
}

public final class DefaultLifecycleManager implements LifecycleManager {
    public void initialize(String beanName, Object target);
    public void registerSingleton(String beanName, Object initializedTarget);
    public void destroySingleton(String beanName);
    public void close();
}
```

### 2.3 框架核心结构模型图（已按最终合并实现核对）

> 这是 B 负责的“框架核心结构模型图”（四张必交图之一，属于结构模型，不是时序图）。已对照 A 的 `MiniApplicationContext` / `DefaultBeanFactory` / `DefaultBeanDefinitionRegistry`、C 的 `JdkProxyFactory`、D 的 `MetricsBeanFactory` 以及 B 的 Scope/Lifecycle 实现核对职责与依赖方向。

```mermaid
flowchart TB
    Client["业务应用 / 测试<br/>demo-venue / demo-library / minispring-tests"]

    subgraph Core["minispring-core"]
        Ctx["MiniApplicationContext（A）<br/>统一入口 / 容器状态 NEW→RUNNING→CLOSED / close 编排"]
        Metrics["MetricsBeanFactory（D）<br/>实现 BeanFactory<br/>外部 getBean 统计（装饰器）"]
        Factory["DefaultBeanFactory（A）<br/>实现 BeanFactory<br/>创建、构造器 DI、循环依赖检测"]
        Registry["BeanDefinitionRegistry（A）<br/>按名称 / 类型查找 BeanDefinition"]
        Definition["BeanDefinition（A）<br/>name / beanClass / scope"]
        Scanner["ComponentScanner（进阶选做）<br/>只发现 @Component 并登记定义"]
        Scope["«interface» Scope（B）<br/>get(name, creator) / clear()"]
        Singleton["SingletonScope（B）<br/>缓存 ManagedBean"]
        Prototype["PrototypeScope（B）<br/>每次调用 creator"]
        LifecycleI["«interface» LifecycleManager（B）<br/>initialize / registerSingleton / destroySingleton / close"]
        Lifecycle["DefaultLifecycleManager（B）<br/>反射校验并执行 @Init/@Destroy，逆序销毁"]
        Managed["ManagedBean（B）<br/>record(target, exposedObject)"]
        ProxyI["«interface» ProxyFactory（C）<br/>createProxyIfNeeded(target)"]
        Proxy["JdkProxyFactory（C）<br/>@Monitored 方法 → JDK 动态代理"]
        Callbacks["@Init / @Destroy（B）<br/>标注在业务 Bean 方法上"]
    end

    Client -->|"register / start / getBean / getBeanAccessStats / close"| Ctx
    Ctx -->|"externalFactory：构造时用 metricsDecorator 包装 rawFactory"| Metrics
    Metrics -->|"delegate.getBean"| Factory
    Ctx -->|"创建 registry 并注入工厂；提供状态查询"| Factory
    Factory --> Registry
    Registry --> Definition
    Ctx -->|"scan(basePackage)（仅 NEW）"| Scanner
    Scanner -->|"registry.register"| Registry
    Factory -->|"按 ScopeType 选择策略"| Scope
    Scope -.->|"实现"| Singleton
    Scope -.->|"实现"| Prototype
    Factory -->|"initialize / registerSingleton / destroySingleton"| LifecycleI
    LifecycleI -.->|"实现"| Lifecycle
    Lifecycle -->|"运行时反射读取"| Callbacks
    Factory -->|"initialize 成功后调用"| ProxyI
    ProxyI -.->|"实现"| Proxy
    Factory -->|"构造完成后组装"| Managed
    Singleton -->|"缓存的是暴露对象（代理或 target）"| Managed
    Lifecycle -->|"只登记和销毁原始 target"| Managed
    Ctx -->|"close：先 lifecycleManager.close()"| LifecycleI
    Ctx -->|"close：再对每个 Scope 调用 clear()"| Scope
    Factory -.->|"内部递归 resolveDependency 调用本工厂 getBean，绕过 MetricsBeanFactory"| Factory
```

关键依赖方向与职责边界：

- 业务模块只依赖 `ApplicationContext` / `BeanFactory` 公开接口和注解，不直接依赖 `internal.*`。
- `MiniApplicationContext` 是外观与状态门面：内部创建 `DefaultBeanDefinitionRegistry`，构造 `DefaultBeanFactory` 作为 rawFactory，再经 `metricsDecorator` 包成 `MetricsBeanFactory` 作为对外工厂；外部 `getBean` 经过统计装饰器，而 `DefaultBeanFactory.resolveDependency` 内部递归直接调用本工厂的 `getBean`，绕过统计装饰器，不会重复计数。
- `DefaultBeanFactory` 只依赖 `BeanDefinitionRegistry`、`Scope`、`LifecycleManager`、`ProxyFactory` 接口，不依赖具体实现。
- `Scope` 是策略接口，`SingletonScope` / `PrototypeScope` 分别实现缓存复用与每次新建规则；缓存的是 `ManagedBean`，其中 `exposedObject` 是最终对外对象。
- `LifecycleManager` 只接触原始 `target`；`DefaultLifecycleManager` 通过反射读取业务 Bean 上的 `@Init` / `@Destroy`。
- `ProxyFactory` 的 `JdkProxyFactory` 在目标初始化成功后由工厂调用；未命中 `@Monitored` 时原样返回 target。
- 进阶选做的 `ComponentScanner` 只通过 `MiniApplicationContext.scan`（仅 NEW 状态）发现直接标注 `@Component` 的具体类并调用同一个 `BeanDefinitionRegistry.register`，不创建对象、不执行生命周期、不生成代理；后续创建/DI/Scope/Lifecycle/AOP 流程不变。
- 本图只表示静态结构与依赖；注册→查找→创建→初始化→代理→销毁的运行时先后顺序见 6.4 执行模型，不要用结构图代替时序图。

## 3. 行为规格

### 3.1 SingletonScope

```text
get(name, creator):
  1. 查询缓存，命中直接返回同一个 ManagedBean
  2. 未命中调用 creator（可能递归解析依赖、再次进入本 Scope）
  3. creator 正常返回后才 put 到缓存
  4. creator 抛异常时不写入，异常原样向上传播
```

- **禁止 `computeIfAbsent`**：依赖递归会在 creator 内重入同一个 Map，导致并发修改问题；必须"先查、再建、成功再写"。
- 缓存的是 `ManagedBean`，其中 `exposedObject` 是最终对外对象（有代理时即代理）。
- `clear()` 只清引用，**不调用** `@Destroy`。
- 仅要求单线程正确；不做并发容器或同步。

### 3.2 PrototypeScope

```text
get(name, creator): 每次都调用 creator 并原样返回，不保留任何引用
clear(): 无状态，空实现
```

- 每个原型对象仍由 A 的创建流程完成注入、`@Init`、可能的代理。
- 原型对象不由容器自动销毁；单例注入原型时只持有创建当时那个对象，不随每次业务调用刷新。
- 原型创建失败直接传播，不留下状态。

### 3.3 DefaultLifecycleManager

#### 回调发现与校验

- 只扫描**目标对象的实际类**通过 `getDeclaredMethods()` 声明的方法。
- 方法必须满足：`public`、无参数、返回 `void`。
- 同一类最多一个 `@Init` 和一个 `@Destroy`；重复标注明确拒绝。
- 校验在 `initialize()` 时同时针对 `@Init` 和 `@Destroy` 完成，使错误的 `@Destroy` 在对象创建阶段就暴露，而不是拖到容器关闭时。
- 违规统一抛 `MiniSpringException(ErrorCode.LIFECYCLE_FAILED, ...)`，消息包含 Bean 名和方法名，原始异常放入 `cause`。

> 组内约定：不支持从父类继承的生命周期回调（只认当前类声明的方法）。业务 Bean 直接把注解写在实现类上；若后续需要继承语义，再统一扩展并补测试。

#### 数据结构

```text
initializedSingletons: LinkedHashMap<String, Object>
  - key: Bean 名
  - value: 已成功初始化的原始 target（不是代理）
  - 插入顺序 = A 调用 registerSingleton 的顺序 = 初始化完成顺序
closed: boolean
```

#### initialize(beanName, target)

1. 若已关闭，抛 `LIFECYCLE_FAILED`。
2. 查找并校验 `@Init`、`@Destroy`。
3. 若存在 `@Init`，调用一次；反射异常解开 `InvocationTargetException`，包装为 `LIFECYCLE_FAILED`，保留原始 cause。
4. 不登记对象；登记由 `registerSingleton` 单独完成。

#### registerSingleton(beanName, initializedTarget)

1. 若已关闭，抛 `LIFECYCLE_FAILED`。
2. 保存**原始 target**，保持插入顺序。
3. 同名重复登记视为内部错误，抛 `LIFECYCLE_FAILED`，不覆盖。

#### destroySingleton(beanName)

1. 先从登记表中移除（保证最多销毁一次）。
2. 未登记则直接返回。
3. 调用 `@Destroy`；失败时移除已生效，异常向 A 传播，由 A 作为 suppressed 附加到代理创建错误。

#### close()

1. 若已关闭，直接返回（幂等）。
2. 先置 `closed = true`，再取快照并清空登记表，确保即使销毁失败也释放所有引用。
3. 按登记顺序**逆序**逐个调用 `@Destroy`。
4. 某个销毁失败后继续处理其余单例。
5. 全部处理完后，若有失败，抛一个汇总 `LIFECYCLE_FAILED`：消息包含失败数量，第一个失败为 cause，其余失败逐个 `addSuppressed`。
6. prototype 从未登记，因此不会被容器自动销毁。

## 4. 与 A / C / D 的对接

### 4.1 A 的调用链

```text
DefaultBeanFactory（A）
  → 按 ScopeType 选择 Scope
  → Scope.get(name, creator)
      creator:
        唯一 public 构造器 → 递归 DI
        → LifecycleManager.initialize(name, target)
        → 若为 singleton：LifecycleManager.registerSingleton(name, target)
        → ProxyFactory.createProxyIfNeeded(target)（C）
        → new ManagedBean(target, exposedObject)
  → 校验最终类型并返回 exposedObject

Context.close（A）
  → 状态改为 CLOSED
  → LifecycleManager.close()          // 逆序销毁原始 target
  → SingletonScope.clear() / PrototypeScope.clear()
```

### 4.2 关键边界

- **缓存只保存最终对外对象**：`Scope` 存 `ManagedBean`，其中 `exposedObject` 可能是代理；`LifecycleManager` 只操作 `target`。
- **代理失败清理**：singleton 初始化成功但 `createProxyIfNeeded` 抛异常时，A 调用 `destroySingleton(name)`；B 移除登记并执行 `@Destroy`，失败异常由 A 加入 suppressed，Scope 不缓存失败结果。
- **初始化失败**：`initialize` 抛异常，A 不调用 `registerSingleton`，Scope 不缓存。
- **内部递归**：依赖创建仍走同一个 Scope；单例缓存命中时不重复初始化或生成代理。
- **重复 close**：A 可重复调用 `close()`，但实际清理只发生一次；B 自身也做幂等保护。

## 5. 测试计划

测试包：`tests.framework.scope`、`tests.framework.lifecycle`。使用断言和计数器，不依赖控制台输出。

| 编号 | 测试类 | 关键断言 |
| --- | --- | --- |
| T02 | `SingletonScopeTest` | 同名两次获取返回同一最终对象；creator 只调用一次；Scope + Lifecycle 组合下 `@Init`/`@Destroy` 各一次 |
| T02 边界 | `SingletonScopeTest` | 不同名称分别创建；失败不缓存；递归创建重入安全；`clear` 后重新创建且不触发销毁 |
| T03 | `PrototypeScopeTest` | 每次获取不同对象，creator 每次调用；每个对象分别初始化；关闭容器不销毁原型 |
| T03 边界 | `PrototypeScopeTest` | `clear` 不影响后续创建；创建失败原样传播 |
| T08 | `DefaultLifecycleManagerTest` | `@Init` 每个目标一次；单例逆序销毁；重复 close 不重复释放 |
| T08 边界 | `DefaultLifecycleManagerTest` | 销毁失败继续清理并汇总；`destroySingleton` 最多一次；未登记名称无操作；关闭失败后仍保持幂等；未登记的原型不销毁；无回调为 no-op |
| 异常 | `DefaultLifecycleManagerTest` | `@Init`/`@Destroy` 非 public、有参数、非 void、同类多个 → `LIFECYCLE_FAILED`；初始化失败保留 cause |
| T02（真实容器） | `SingletonContainerTest` | A 的 Context/Factory + B 的真实 Scope/Lifecycle；两次接口获取为同一代理；构造/初始化各一次；关闭时原始目标销毁一次 |
| T03（真实容器） | `PrototypeContainerTest` | 每次获取新对象、各自初始化；单例注入的原型保持创建时引用；关闭不销毁原型 |
| T08（真实容器） | `LifecycleContainerTest` | 单例逆序销毁；重复 close 幂等；销毁失败继续清理并报 `LIFECYCLE_FAILED` |
| 初始化失败（真实容器） | `SingletonContainerTest` | 初始化失败不缓存，重复获取会重新构造 |
| 代理失败清理（真实容器） | `SingletonContainerTest` | 代理生成失败后原始目标立即销毁一次，不缓存，重试可成功 |

真实容器测试已落地。C 的 `JdkProxyFactory` 与 D 的 `MetricsBeanFactory` 已合入并参与最终集成验证；B 的容器测试为了隔离验证 Scope/Lifecycle 契约，仍只在 `ProxyFactory` 与统计装饰器两处使用受控测试替身；Scope、Lifecycle、Context、Factory、Registry 均为真实实现。

## 6. 设计文档交付

B 需要提供以下素材，最终由 D 汇总进 DOCX。

### 6.1 框架核心结构模型图

见 [2.3 节结构模型图](#23-框架核心结构模型图已按最终合并实现核对)。A/B/C/D 的实现均已合入并按最终代码核对：

- [x] `MiniApplicationContext` 只做统一入口并委托内部组件（外观）；`register`/`start` 仅在 NEW 状态允许，`getBean` 委托外部工厂，`close` 先置 CLOSED 再清理。
- [x] 外部 `getBean` 经过 `MetricsBeanFactory` 一次；内部依赖递归在 `DefaultBeanFactory.resolveDependency` 中直接调用本工厂 `getBean`，绕过统计装饰器。
- [x] `DefaultBeanFactory` 只依赖 `Scope` / `LifecycleManager` / `ProxyFactory` 接口。
- [x] `Scope` 缓存的是 `ManagedBean`（对外返回 `exposedObject`）；`LifecycleManager` 只接收原始 target。
- [x] A 的创建顺序与契约一致：`initialize → registerSingleton → createProxyIfNeeded`，代理失败时调用 `destroySingleton`；`destroySingleton` 失败作为 suppressed 附加到原异常。
- [x] C 的 `JdkProxyFactory` 只对命中 `@Monitored` 的接口方法生成代理，否则返回原 target；D 的 `MetricsBeanFactory` 在获取失败时不吞异常并计入失败次数。

### 6.2 框架层策略模式证据

| 项目 | 内容 |
| --- | --- |
| 问题 | singleton 与 prototype 的创建/复用规则不同，若写在工厂里会形成分支耦合 |
| 接口 | `internal.scope.Scope` |
| 实现 | `SingletonScope`、`PrototypeScope` |
| 关键方法 | `ManagedBean get(String beanName, Supplier<ManagedBean> creator)` |
| 可观察执行 | 同一名称连续两次 `get`：单例返回同一 `ManagedBean`、creator 只调用一次；原型返回不同对象、creator 每次调用 |
| 自动化证据 | `SingletonScopeTest.reusesSameFinalObjectAndCallsCreatorOnce`、`PrototypeScopeTest.createsNewObjectForEveryRequest` |
| 收益 | 新增作用域只需增加实现并在 A 的 `Map<ScopeType, Scope>` 注册，工厂无需修改 |
| 代价 | 多一层接口调用；工厂必须把完整创建过程封装成 `Supplier<ManagedBean>` |
| 替代方案 | 在 `DefaultBeanFactory` 内用 `if (scope == SINGLETON)` 分支；更直接，但作用域规则与创建流程耦合，扩展时要改工厂 |
| 注意 | singleton 作用域不是 GoF Singleton，prototype 作用域也不是 GoF Prototype；这里体现的是创建/复用规则的策略化 |

### 6.3 计算模型：作用域与生命周期规则

| 条件 | 结果 / 状态变化 | 错误 |
| --- | --- | --- |
| singleton 缓存命中 | 直接返回缓存的 `ManagedBean`，不调用 creator | 无 |
| singleton 未命中，creator 正常返回 | 写入缓存并返回 | 无 |
| singleton 未命中，creator 抛异常 | 不写入缓存，异常向上传播 | 由 A 包装/传递 |
| prototype 任意请求 | 每次都调用 creator，不保存引用 | creator 异常原样传播 |
| `initialize` 找到合法 `@Init` | 调用一次，原始目标完成初始化 | 回调抛异常 → `LIFECYCLE_FAILED`，cause 保留原异常 |
| `initialize` 回调签名非法 / 同类多个 | 不执行初始化 | `LIFECYCLE_FAILED` |
| `registerSingleton` | 按调用顺序登记原始 target | 重复登记/已关闭 → `LIFECYCLE_FAILED` |
| `destroySingleton` 已登记 | 先移除登记，再调用 `@Destroy`，最多一次 | 销毁失败 → `LIFECYCLE_FAILED`，登记已移除 |
| `close` | 逆序销毁全部已登记单例，清空引用 | 继续清理，最后抛汇总异常 |
| `close` 第二次调用 | 直接返回，不重复销毁 | 无 |
| prototype | 从未登记，不参与容器销毁 | 无 |

不变式：

1. 同一容器、同一 Bean 名称的 singleton，成功创建后返回同一最终对外对象。
2. 创建失败的 singleton 不进入缓存。
3. 每个成功初始化的 singleton 原始 target 最多销毁一次。
4. prototype 每次请求都是新对象，且容器不自动销毁。
5. `close()` 无论成功失败都保持已关闭状态，且不重复清理。

### 6.4 执行模型

**路径一：首次获取 singleton**

```text
外部 getBean
→ MetricsBeanFactory（D）
→ DefaultBeanFactory（A）
→ SingletonScope.get(name, creator)
→ 缓存未命中，执行 creator：
    反射构造 → 递归依赖注入
    → LifecycleManager.initialize(name, target)
    → LifecycleManager.registerSingleton(name, target)
    → ProxyFactory.createProxyIfNeeded(target)（C）
    → new ManagedBean(target, exposedObject)
→ 写入 Scope 缓存
→ 返回 exposedObject
```

再次获取时在 `SingletonScope.get` 命中缓存，不重复构造、初始化或生成代理。

**路径二：获取 prototype**

同路径一进入 `PrototypeScope.get`，每次执行 creator 并直接返回；不写缓存，不登记生命周期，容器关闭时不销毁。

**路径三：代理生成失败清理**

```text
initialize 成功
→ registerSingleton 成功
→ ProxyFactory.createProxyIfNeeded 抛异常
→ A 捕获并调用 destroySingleton(name)
→ B 移除登记并调用 @Destroy
→ Scope 不缓存失败结果
→ 清理异常作为 suppressed 附加到原代理异常
```

**路径四：关闭容器**

```text
Context 状态改为 CLOSED（A）
→ LifecycleManager.close()
    → 快照并清空登记表
    → 按登记顺序逆序调用 @Destroy
    → 某项失败继续处理其余项
    → 汇总失败抛出（首错为 cause，后续 suppressed）
→ SingletonScope.clear() / PrototypeScope.clear()
```

### 6.5 框架层设计决策记录（候选）

**决策一：单例缓存采用"先查、再建、成功才写"，不用 `computeIfAbsent`。**

- 原因：creator 内部可能递归解析依赖并再次进入同一个 `SingletonScope`；`computeIfAbsent` 在执行映射函数期间修改同一个 Map，单线程下也会出现重入修改问题。
- 代价：需要显式处理"未命中后再写入"的两步逻辑，代码略长。
- 放弃的替代方案：`ConcurrentHashMap.computeIfAbsent`；强并发语义不是本作业目标，且递归重入仍可能出问题。

**决策二：LifecycleManager 只持有原始 target，Scope 缓存 `ManagedBean.exposedObject`。**

- 原因：`@Destroy` 必须作用于原始对象；对外调用必须经过代理。若把二者混为一个引用，代理场景下销毁目标错误，或调用绕过增强。
- 代价：`ManagedBean` 必须同时保存两个引用，A 在创建和代理生成后组装。
- 放弃的替代方案：只保存代理对象；`@Destroy` 会调用到代理，可能触发拦截器，且无法保证生命周期语义。

### 6.6 真实容器测试（已落地）

T02/T03/T08 已在真实 `MiniApplicationContext` + `DefaultBeanFactory` 上执行。Scope 和 Lifecycle 使用 B 的真实实现；C 的 `JdkProxyFactory` 与 D 的 `MetricsBeanFactory` 已合入并用于生产装配，B 的测试源码中仍保留受控测试替身以隔离验证 Scope/Lifecycle 契约，未进入生产代码。

| 编号 | 测试类 | 已验证的断言 | 状态 |
| --- | --- | --- | --- |
| T02 | `SingletonContainerTest` | 两次接口获取为同一 JDK 代理；构造/初始化各一次；关闭时原始目标销毁一次 | 通过 |
| T02 边界 | `SingletonContainerTest` | 初始化失败不缓存，重复获取重新构造；代理失败立即销毁原始目标且可重试 | 通过 |
| T03 | `PrototypeContainerTest` | 每次获取新对象并各自初始化；单例注入的原型保持创建时引用；关闭不销毁原型 | 通过 |
| T08 | `LifecycleContainerTest` | 逆序销毁；重复 close 幂等；销毁失败继续清理并抛 `LIFECYCLE_FAILED` | 通过 |

测试替身边界：

- `ProxyFactory`：测试源码中的 JDK 代理工厂；只用于验证 Scope 缓存的是 `exposedObject`，不代表 C 的最终实现。C 的真实 `JdkProxyFactory` 已由其自身测试与 AOP/业务集成测试验证。
- 统计装饰器：直通包装 + 零快照；只用于满足 Context 构造参数，不验证 D 的统计语义。D 的真实 `MetricsBeanFactory` 已由指标测试与集成测试验证。
- 所有 Bean 都是 `tests` 模块中的最小 fixture，不复用业务模块。
- 说明：C/D 已合入最终分支；B 的测试保留受控替身是为了单独验证 Scope/Lifecycle 契约，生产装配中始终使用真实实现。

### 6.7 个人总结与 AI 辅助开发说明

> 以下为 B 的设计实现总结、AI 辅助开发说明与体会草稿，供最终 DOCX 第 9 节使用；姓名、学号与最终贡献率由本人和 D 按实际成果确认后填入 `docs/delivery/team.json`（B 承担进阶选做扫描后计划估算调整为 21%，原计划为 19%；最终实际贡献率仍须全组按成果核对，不用计划比例代填实际值）。

#### 6.7.1 设计实现总结

我负责 MiniSpring 中对象创建完成之后的作用域与生命周期部分：`ScopeType`、`@Init`/`@Destroy`、`ManagedBean`、`Scope`/`LifecycleManager` 契约，以及 `SingletonScope`、`PrototypeScope`、`DefaultLifecycleManager` 的实现和 T02/T03/T08 测试（含真实容器测试）。

关键实现选择如下：

1. **用策略模式隔离两种作用域。** `Scope` 只暴露 `get(name, creator)` 和 `clear()`，由 `SingletonScope` 负责“先查缓存、未命中调用 creator、成功后才写入”，`PrototypeScope` 每次直接调用 creator 且不保存引用。工厂只依赖 `Scope` 接口并按 `ScopeType` 从 `Map<ScopeType, Scope>` 选择实现，不写 `if (scope == SINGLETON)` 分支。`SingletonScope` 特意不使用 `Map.computeIfAbsent`，因为 creator 内部会递归解析依赖并再次进入同一个 Scope，映射函数中修改 Map 会导致重入修改问题；改为显式“查—建—成功再写”，并补了递归重入测试 `recursiveCreationReentersScopeWithoutCorruptingCache`。
2. **区分原始 target 与对外 exposedObject。** `ManagedBean` 同时保存原始对象和最终对外对象：生命周期回调只作用于原始 target，Scope 缓存并对外返回 `exposedObject`（有 AOP 代理时为代理，未增强时与 target 相同）。这样代理场景下 `@Init`/`@Destroy` 不会扫描不到注解，也不会误在代理上执行回调。
3. **生命周期回调的校验与执行规则。** `DefaultLifecycleManager` 只通过 `getDeclaredMethods()` 扫描目标类自己声明的方法（不继承父类回调），跳过 bridge/synthetic 方法；要求方法为 `public`、无参、返回 `void`，同一类最多一个 `@Init` 和一个 `@Destroy`，违规统一抛 `LIFECYCLE_FAILED`。`initialize` 时同时校验 `@Init` 和 `@Destroy`，让销毁配置错误在对象创建阶段就暴露；反射调用解包 `InvocationTargetException`，把业务原始异常保留为 cause。
4. **单例登记顺序与销毁语义。** 用 `LinkedHashMap<String, Object>` 保存已成功初始化的单例原始 target，插入顺序就是初始化完成顺序；`close()` 先置 `closed = true`，复制快照并立即清空登记表，再倒序逐个调用 `@Destroy`。单个销毁失败不会中断其余单例，最后汇总抛出 `LIFECYCLE_FAILED`：第一个失败作为 cause，其余作为 suppressed。`close()` 幂等，失败后仍保持关闭状态。
5. **失败回滚与最多销毁一次。** `destroySingleton(name)` 先从登记表 `remove` 再执行 `@Destroy`，因此即使销毁方法抛异常，之后 `close()` 也不会重复销毁同一目标；未登记的 Bean（如 prototype 或不存在名称）直接无操作。与 A 对接确认了创建顺序 `initialize → registerSingleton → createProxyIfNeeded`，代理失败时由工厂调用 `destroySingleton`，清理异常作为 suppressed 附到原代理异常上。初始化失败或代理失败的对象都不会进入 Scope 缓存。
6. **与 A/C/D 的边界。** Scope 不负责反射构造、依赖注入、生命周期调用或代理生成；`LifecycleManager` 不接触代理；`DefaultBeanFactory` 只依赖 `Scope`/`LifecycleManager`/`ProxyFactory` 接口。最终集成时对照实际代码核对了框架核心结构模型图，确认外部 `getBean` 经 `MetricsBeanFactory` 计数、内部依赖递归绕过统计装饰器的边界。

#### 6.7.2 遇到的问题与修复

- **测试 fixture 跨包反射不可访问。** 首次运行真实容器测试时，测试替身/Bean fixture 如果是非 public 类，生命周期和工厂反射调用会失败；将测试类及 fixture 声明为 public 后通过，生产代码语义未改变，也没有把测试替身放进生产装配。
- **单例递归创建的重入风险。** 设计阶段发现依赖递归会在 creator 内重入同一个 `SingletonScope`，因此没有使用 `computeIfAbsent`，而是采用先查、调用 creator、成功后再 put 的写法，并用测试覆盖递归创建后缓存不被破坏、失败不缓存。
- **与 A 的调用时序对齐。** 联调时核对了 `DefaultBeanFactory` 的创建流程和代理失败清理分支，确认 B 的 `initialize`/`registerSingleton`/`destroySingleton` 调用时机与契约一致，没有把登记或销毁放错阶段。

#### 6.7.3 AI 辅助开发与核对方式

开发过程中使用 Claude Code 辅助梳理接口契约、生成/整理实现与测试草稿、补充中文 Javadoc 和设计文档素材。核对方式是：先将 AI 输出对照阶段零接口规范和任务书逐条检查（只操作 target、不缓存失败对象、单线程约定、异常封装与 suppressed 语义等），再阅读实际代码确认调用点和异常路径，最后通过 `mvn clean verify` 运行完整测试；对 AI 给出的测试结果和文档描述都以实际命令输出和代码为准，不直接采用未经验证的说法。最终文档中的结构图也按合并后的 A/C/D 实际实现重新核对，而不是沿用早期草图。

#### 6.7.4 个人体会与不足

通过这次分工，我体会到“作用域/生命周期”看起来只是几行缓存和回调，真正的难点在边界和失败路径：什么时候不缓存、销毁按什么顺序、失败后如何继续清理并保留原始异常、原始对象和代理对象分别交给谁，这些规则必须在接口契约里先讲清楚，才能和 A/C/D 并行实现并顺利集成。策略模式让 singleton/prototype 的差异被限制在两个小类中，`DefaultLifecycleManager` 则把反射校验、顺序管理和异常汇总集中在一处，测试写起来也更容易定位问题。

不足或后续可改进之处：当前实现只保证单线程正确性，未做并发控制；生命周期回调只支持当前类声明的方法，未定义父类继承语义；校验规则较严格（public、无参、void、每类最多一个），如需兼容更多写法需要扩展规则并同步测试；已实现限定范围的 `@Component` 自动扫描（进阶选做），但只支持普通编译输出目录、不扫 JAR，且不做 `@Autowired`/`@ComponentScan` 等扩展。本人实际贡献率待与组内按最终成果核对确认。

#### 6.7.5 给 D 汇总的精简版（可直接替换 `team.json` 中 B 的 summary）

> 负责 MiniSpring 作用域与生命周期：实现 `SingletonScope`/`PrototypeScope`（策略模式，先查—建—成功再写，避免递归创建重入）、`ManagedBean` 区分原始 target 与对外 exposedObject、`DefaultLifecycleManager`（校验并执行 `@Init`/`@Destroy`，按初始化完成顺序逆序销毁，失败继续清理并汇总异常，`destroySingleton` 先移除登记保证最多一次），以及 T02/T03/T08 单元与真实容器测试。并实现进阶选做的限定范围 `@Component` 目录扫描（`Component`、`ComponentScanner`、`MiniApplicationContext.scan`），只登记定义并复用现有创建流程。与 A 核对创建/代理失败清理调用时序，与 C/D 合入后的实际实现核对框架核心结构图。使用 AI 辅助代码与文档草稿，通过对照接口规范、阅读代码和 `mvn clean verify` 结果核对。体会是作用域/生命周期的关键在于缓存边界与失败路径；目前为单线程实现、仅支持当前类声明的回调。

## 7. 今日完成清单

- [x] `SingletonScope` 实现
- [x] `PrototypeScope` 实现
- [x] `DefaultLifecycleManager` 实现
- [x] `SingletonScopeTest`（T02 + 边界）
- [x] `PrototypeScopeTest`（T03 + 边界）
- [x] `DefaultLifecycleManagerTest`（T08 + 边界）
- [x] 项目根 `mvn clean verify` 通过，记录真实用例数
- [x] 与 A 核对 `Scope` / `LifecycleManager` 调用顺序和清理约定
- [x] A 容器合入后补 T02/T03/T08 真实容器测试

### 7.0 联调记录（2026-12-10）

- A 的 `feature/ioc-core` 已通过 PR #1 合入 `develop`（`440e862`）。
- `feature/scope-lifecycle` 已快进合并 `develop`，本地与 A 的实现完成集成。
- 核对结论：A 的 `DefaultBeanFactory` 按 `initialize → registerSingleton → createProxyIfNeeded` 调用，代理失败进入 `destroySingleton`，与 B 的契约一致。
- 新增真实容器测试：`SingletonContainerTest`、`PrototypeContainerTest`、`LifecycleContainerTest`。
- 当时（2026-12-10）C/D 尚未合入：测试中仅 `ProxyFactory` 与统计装饰器使用测试替身，生产代码未引入替身。最终合并后 C 的 `JdkProxyFactory` 与 D 的 `MetricsBeanFactory` 已接入，见 7.2 节复验。

### 7.1 实际执行结果（2026-12-10）

```text
命令：mvn clean verify
结果：BUILD SUCCESS
测试：tests=95, failures=0, errors=0, skipped=0

其中 B 新增：
  SingletonScopeTest              7 个用例（Scope/Lifecycle 单元与组合）
  PrototypeScopeTest              4 个用例
  DefaultLifecycleManagerTest    21 个用例
  SingletonContainerTest          3 个用例（真实容器 T02）
  PrototypeContainerTest          2 个用例（真实容器 T03）
  LifecycleContainerTest          3 个用例（真实容器 T08）
  合计                           40 个用例
```

- 全部断言使用 JUnit 和计数器/事件列表，不依赖控制台输出。
- 首次运行时发现测试替身类不可被跨包反射访问；已将测试类及 fixture 声明为 public，生产语义不变。
- 本次验证覆盖 Scope/Lifecycle 独立组件及与 A 的真实容器集成；A 的 `DefaultBeanFactory` 已合入，最终合并后的完整复验见 7.2 节。

### 7.2 最终合并后复验（2026-12-16）

```text
命令：mvn clean verify
结果：BUILD SUCCESS
测试：tests=141, failures=0, errors=0, skipped=0

其中 B 负责的测试：
  SingletonScopeTest              7 个用例（T02 + 边界）
  PrototypeScopeTest              4 个用例（T03 + 边界）
  DefaultLifecycleManagerTest    21 个用例（T08 + 异常/边界）
  SingletonContainerTest          3 个用例（真实容器 T02）
  PrototypeContainerTest          2 个用例（真实容器 T03）
  LifecycleContainerTest          3 个用例（真实容器 T08）
  合计                           40 个用例
```

- A、B、C、D、E 的代码均已合入当前分支；上述为最终合并状态下的真实执行结果。
- B 的容器测试仍保留 `ProxyFactory` 与统计装饰器测试替身以隔离验证 Scope/Lifecycle 契约；生产装配使用 C 的 `JdkProxyFactory` 与 D 的 `MetricsBeanFactory`。
- 已按最终代码核对 2.3 节框架核心结构模型图的依赖箭头与 6.1 节清单。

### 7.3 进阶选做扫描复验（2026-12-16）

在 `feature/component-scan` 分支新增 `@Component` 扫描实现与 `ComponentScanTest`（6 个用例）后执行：

```text
命令：mvn clean verify
结果：BUILD SUCCESS
测试：tests=147, failures=0, errors=0, skipped=0
其中新增 ComponentScanTest：6 个用例，全部通过
```

## 8. 风险与约定

| 风险/约定 | 处理 |
| --- | --- |
| C/D 已合入，但 B 容器测试仍用受控替身 | 替身只存在于测试源码，用于隔离验证 Scope/Lifecycle 契约；生产装配使用 C 的 `JdkProxyFactory` 与 D 的 `MetricsBeanFactory`，真实集成由各自及集成测试覆盖 |
| 生命周期回调继承语义未定义 | 本版只扫描当前类声明方法，文档中明确说明 |
| `close()` 汇总异常的形式 | 第一个失败为 cause，其余 suppressed；消息含失败数量 |
| 单线程限制 | 不使用并发容器，不承诺多线程正确性 |
| 文件所有权 | 只改 B 名下文件；公共契约变更先与 A 协商 |

## 9. 进阶选做：限定范围 `@Component` 自动扫描

依据任务书 §3.2 实现，定位是**新增 BeanDefinition 来源**，不改变创建、DI、Scope、Lifecycle、AOP 现有流程。

### 9.1 新增/修改文件

| 文件 | 说明 |
| --- | --- |
| `annotation/Component.java` | 新增；`@Retention(RUNTIME)`、`@Target(TYPE)`，仅类上直接标注有效 |
| `internal/scan/ComponentScanner.java` | 新增；递归扫描普通编译输出目录（`file:` 协议）下的 `.class` 文件，发现具体可实例化类并调用 `BeanDefinitionRegistry.register` |
| `api/ApplicationContext.java` | 经 A 同意扩展公共入口，增加 `scan(String basePackage)` |
| `context/MiniApplicationContext.java` | 实现 `scan`：先 `requireNew("scan")`，再委托 `ComponentScanner` |
| `tests/framework/scan/ComponentScanTest.java` 及 fixture | 新增 6 个验证用例 |

### 9.2 规则与边界

- 只识别类上直接标注的 `@Component`；组合注解、继承注解和属性配置不支持。
- 跳过接口、抽象类、枚举、注解、数组、基本类型、匿名/局部类及非静态内部类；具体类的构造器合法性仍由现有 `DefaultBeanDefinitionRegistry` 校验。
- Bean 名称取类简单名首字母小写（如 `VenueStore` → `venueStore`），默认注册为 `ScopeType.SINGLETON`。
- 仅允许在 `NEW` 状态调用；`RUNNING`/`CLOSED` 下抛 `INVALID_STATE`。
- 只扫描 `file:` 普通目录，`jar:` 等 URL 跳过；找不到包目录时明确抛 `INVALID_BEAN_DEFINITION`；扫描顺序按路径排序保证确定性。
- 统一调用现有 `registry.register(new BeanDefinition(...))`；重名（扫描内部或与显式注册冲突）沿用 `DUPLICATE_BEAN`，不覆盖。
- 扫描器不直接创建对象、不执行 `@Init`、不生成 AOP 代理；后续获取仍走 `DefaultBeanFactory → Scope → Lifecycle → ProxyFactory`。

### 9.3 验证证据（`ComponentScanTest`，6 项）

| 测试方法 | 验证内容 |
| --- | --- |
| `scanRegistersAnnotatedConcreteClassesAndResolvesDependencies` | 扫描 fixture 包及子包；按类型获取 `@Monitored` Bean 得到 JDK 代理并执行日志/计时链；构造器 DI 注入代理；`@Init` 一次、单例复用同一代理、关闭时 `@Destroy` 一次；未标注类不注册 |
| `scannedBeansHaveSameInitAndProxyBehaviorAsExplicitRegistration` | 扫描注册与手工 `register` 的构造/初始化/销毁次数、代理类型、调用轨迹和返回值完全一致 |
| `scanIsOnlyAllowedInNewState` | `start()` 后和 `close()` 后调用 `scan` 均抛 `INVALID_STATE` |
| `duplicateSimpleNamesAcrossPackagesAreRejected` | 不同子包中简单名相同的类扫描时抛 `DUPLICATE_BEAN` |
| `scanRejectsNameRegisteredExplicitlyBeforeScan` | 扫描结果与显式注册重名时抛 `DUPLICATE_BEAN` |
| `missingPackageFailsExplicitly` | 不存在的扫描包抛 `INVALID_BEAN_DEFINITION` |
