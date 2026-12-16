# A 成员 IoC 核心设计与验证

日期：2026-12-10。依据：[原始任务书](miniSpring_综合大作业任务书.docx)、[最终版分工](MiniSpring_分工.md)、[阶段零接口契约](接口规范_阶段零.md)。开发分支为 feature/ioc-core。开始时分工文件已有首行缩进改动，本轮原样保留。

## 1. 本轮交付及边界

生产代码仅增加三个 A 所有的类：

| 类 | 真实职责 |
| --- | --- |
| internal.beans.DefaultBeanDefinitionRegistry | 验证并保存定义、重复注册检查、按名称/类型查询；不实例化 |
| internal.factory.DefaultBeanFactory | 选择定义、通用反射创建、构造器 DI/Qualifier、循环路径、创建失败恢复、协作组件调用、对外类型检查 |
| context.MiniApplicationContext | NEW/RUNNING/CLOSED、注册/启动/关闭规则、外部装饰器接入、快照读取、清理后释放作用域引用 |

现有 ApplicationContext、BeanFactory、Scope、LifecycleManager、ProxyFactory、ManagedBean、ScopeType、BeanAccessStats、注解及错误码的签名均未修改。POM、模块结构、B/C/D/E 的生产文件及两个 demo 均未修改。没有新增框架能力或重复容器。

**Context 的显式组件构造器已实现；无参默认装配尚未实现。**原因是当前分支没有 B 的 SingletonScope/PrototypeScope/DefaultLifecycleManager、C 的 JdkProxyFactory、D 的 MetricsBeanFactory。没有以生产占位实现代替这些组件，也没有用反射加载缺失组件来掩盖编译依赖。

```java
new MiniApplicationContext(
    Map<ScopeType, Scope> scopes,
    LifecycleManager lifecycleManager,
    ProxyFactory proxyFactory,
    UnaryOperator<BeanFactory> metricsDecorator,
    Supplier<BeanAccessStats> statsSnapshot
);
```

上面是构造签名示意，非可直接执行的 Java 语句。metricsDecorator 必须包装 Context 交给它的原始工厂，statsSnapshot 必须读取同一个装饰器的快照。A 只调用它们，不执行统计。接入口采用 JDK 函数类型，不改变 D 的 BeanFactory 或统计契约；无参构造器待真实组件可用后由 A 增补。

## 2. 问题模型与模块边界

业务重复劳动是按名称登记对象类型、决定创建时机、寻找构造器依赖、处理作用域及关闭清理。A 统一处理“登记与创建、选择与装配、状态与委托”，B/C/D 分别实现对象管理策略、增强和统计。框架不能知道场地或图书的具体业务类。

以下依赖图与当前 POM 一致，Scope/Lifecycle/Proxy 在 core 中只是已有接口，实际组件仍待合入：

```mermaid
flowchart LR
    Venue[demo-venue] -->|compile| Core[minispring-core]
    Library[demo-library] -->|compile| Core
    Tests[minispring-tests] -->|test| Core
    Tests -->|test| Venue
    Tests -->|test| Library
    Tests -->|test| JUnit[JUnit 5]
    Core --> JDK[JDK 21]
```

测试替身只在 minispring-tests 的 `edu.course.minispring.tests.framework.ioc` 包，不进入生产 JAR。core 不依赖测试或业务，两个 demo 不相互依赖。

## 3. Bean 获取计算模型

输入是名称或请求类型、注册定义集合、Context 状态、当前创建路径，以及 B 提供的作用域策略。输出是最终对外引用，或含稳定错误码的明确异常。

| 条件 | 规则/输出 |
| --- | --- |
| 状态非 RUNNING | 默认工厂立即报 INVALID_STATE；Context 不提前拦截，因此外部统计装饰器可记录该失败 |
| 名称不存在 | BEAN_NOT_FOUND，不自动登记或 new 未注册类 |
| 类型零候选 | BEAN_NOT_FOUND；候选条件为 requiredType.isAssignableFrom(registeredClass) |
| 类型多候选 | AMBIGUOUS_BEAN，消息列出候选名；不得随意选择第一个 |
| 有 Qualifier | 按其确切名称取定义，再检查注册实现类与参数类型兼容；缺名或不兼容明确失败 |
| Scope 返回已有成功对象 | 返回其 exposedObject，不再次构造、初始化或生成代理 |
| 需要创建且名称已在创建路径 | CIRCULAR_DEPENDENCY，显示从本次根对象开始的完整路径 |
| 具体类不满足唯一 public 构造器 | INVALID_BEAN_DEFINITION；默认注册表在登记时拒绝，工厂创建入口也校验 |
| 构造参数是值、数组、集合、Map 或 Optional | INVALID_BEAN_DEFINITION；不进行对应注入或隐式转换 |
| 构造器自身抛异常 | BEAN_CREATION_FAILED，cause 保留实际构造原因，不保留 InvocationTargetException 作为直接原因 |
| 初始化成功、代理生成失败 | 单例调用 destroySingleton，失败对象不返回 Scope；清理错误加入原错误的 suppressed，不替换原错误 |
| 最终引用不能赋给请求类型 | TYPE_MISMATCH，提示通过业务接口获取代理，不返回原始目标绕过增强 |

状态规则及统计接入位置沿用已确认的组内语义：

| 操作 | NEW | RUNNING | CLOSED |
| --- | --- | --- | --- |
| register | 允许，只存定义 | INVALID_STATE | INVALID_STATE |
| start | 进入 RUNNING，不创建目标 | INVALID_STATE | INVALID_STATE |
| 对外 getBean | 装饰器内记录失败后抛状态异常 | 装饰器内获取并记录结果 | 装饰器内记录失败后抛状态异常 |
| getBeanAccessStats | 委托只读快照 | 委托只读快照 | 委托最终快照 |
| close | 进入 CLOSED，委托清理 | 进入 CLOSED，委托清理 | 直接返回，不再清理 |

关键不变式：

1. 注册表仅存元数据，register/start 不构造目标。
2. DefaultBeanFactory 不持有单例对象缓存；所有复用与新建决定均由 Scope 承担。
3. 创建路径在进入实际 creator 时压入，在 finally 中弹出；循环、缺依赖、构造失败等都不能污染后续请求。
4. Scope 的 creator 仅在完整创建成功后返回 ManagedBean；若 creator 失败，正确的 Scope 不应缓存该结果。创建成功的依赖可继续保留，不为父对象失败增加事务回滚。
5. 初始化操作原始 target；对外查找和递归注入使用 exposedObject；原型目标不自动登记销毁。
6. 内部依赖递归调用同一个默认工厂，不调用 Context 或外部装饰器。
7. close 先进入 CLOSED。即使生命周期清理或某个 Scope.clear 抛异常，也继续清理其他 Scope 并保留首个错误，重复 close 不重试销毁。

## 4. 执行模型与创建时序

以下表示已实现 A 代码的调用顺序；标注为测试替身的参与者目前没有真实 B/C/D 组件。正式默认装配仍是待完成计划，不能据此声称真实 AOP 或生命周期回调已通过。

```mermaid
sequenceDiagram
    participant App as 调用方
    participant Ctx as A MiniApplicationContext
    participant Metrics as 统计接入口（当前为测试替身）
    participant Factory as A DefaultBeanFactory
    participant Registry as A 注册表
    participant Scope as Scope（当前为测试替身）
    participant Life as 生命周期（当前为测试替身）
    participant Proxy as 代理入口（当前为测试替身）
    App->>Ctx: register(store), register(client)
    Ctx->>Registry: 保存定义，不创建
    App->>Ctx: start()
    Note over Ctx: NEW → RUNNING，不创建
    App->>Ctx: getBean(Client.class)
    Ctx->>Metrics: 外部请求
    Metrics->>Factory: getBean(Client.class)
    Factory->>Registry: 按类型选 Client 定义
    Factory->>Scope: get(client, creator)
    Scope->>Factory: 未命中，调用 creator
    Note over Factory: 压入 client，检查唯一 public 构造器
    Factory->>Factory: 递归 getBean(Store.class)，跳过统计
    Factory->>Registry: 选择 Store 定义
    Factory->>Scope: get(store, creator)
    Scope->>Factory: 创建 Store
    Factory->>Life: initialize(store, 原始目标)
    Factory->>Life: registerSingleton(store, 目标)
    Factory->>Proxy: createProxyIfNeeded(store目标)
    Factory-->>Scope: ManagedBean(target, exposedObject)
    Scope-->>Factory: Store 对外引用
    Note over Factory: 弹出 store；new Client(Store对外引用)
    Factory->>Life: initialize(client, 原始目标)
    Factory->>Life: registerSingleton(client, 目标)
    Factory->>Proxy: createProxyIfNeeded(client目标)
    Factory-->>Scope: ManagedBean(target, exposedObject)
    Note over Factory: finally 弹出 client
    Scope-->>Factory: Client 对外引用
    Factory-->>Metrics: 类型检查后返回
    Metrics-->>Ctx: 记录这一次外部成功，返回
    Ctx-->>App: Client
```

普通缓存命中的第二次获取不进入 creator。发生 `entry → alpha → beta → alpha` 时，第二次 alpha 创建入口报循环异常，各层 finally 逐层恢复路径；测试随后能获取 store，并再次得到相同循环路径。目标初始化后生成代理失败时，A 调用 B 的销毁入口；若销毁也失败，原代理错误仍为主错误。A 不实现 B 的回调扫描、销毁顺序，也不实现 C 的拦截器链。

## 5. 工厂思想和外观模式

### 工厂思想

代码位置为 DefaultBeanFactory 的 construct/resolveDependency/createBean。输入来自注册定义，通过通用反射和构造参数解析创建事先未知的类型，不引用 demo 类，也不要求是 GoF 工厂方法模式。

收益是业务只登记协作类型，同一创建过程复用到两个 demo；代价是依赖和构造规则只能在运行时验证，错误上下文必须清楚。直接替代方案是各业务手工 new 并逐项装配，代码直观但对象图、失败处理和管理规则容易重复。

### 外观模式

代码位置为 MiniApplicationContext 的 register/start/getBean/getBeanAccessStats/close。它统一状态和委托，业务不操作注册表、默认工厂、Scope、生命周期或代理内部对象。

收益是保留任务书统一入口，并使状态失败落在统计装饰器内；代价是 A 要维护组件装配及清理顺序。直接替代方案是业务分别操作子系统，容易绕过统计或在已关闭状态继续使用工厂。当前显式组件构造用于集成接入及 A 的协作测试，最终给业务使用的无参入口仍待真实组件合入。

## 6. 框架设计决策 ADR-A-001

**决定：保持现有接口，使用显式协作构造器验证 A 的真实逻辑；推迟无参默认装配。**

证据是当前分支缺少 B/C/D 的全部具体组件，但已有 Scope/LifecycleManager/ProxyFactory/BeanFactory/统计快照契约。DefaultBeanFactory 完全依赖这些接口；Context 用 UnaryOperator 包装原工厂、Supplier 读取对应统计快照，无需新建共享接口。

放弃方案：临时在生产中实现默认直通代理、空生命周期、固定零统计，或复制他人组件。它们会让容器貌似完整，却不能验证增强、生命周期和统计，并越过五人所有权。另一个方案是提交引用尚不存在的具体类的无参构造器，会使其他成员拿不到可编译基线，也放弃。

后果：A 的注册、DI 和状态管理可独立评审和测试；无参构造和正式集成仍是明确未完成项。B/C/D 合入后，A 使用其真实组件装配并运行真实集成测试，不把当前替身结果直接改名为正式通过。

## 7. 扫描扩展思路

已实现限定范围的 `@Component` 目录扫描（进阶选做，由 B 落地）：`ComponentScanner` 只发现类型并构造 BeanDefinition，调用同一个 BeanDefinitionRegistry.register，不直接 new 对象、不执行生命周期、不生成代理。手工 register 和扫描是定义来源的区别；创建、DI、Scope、初始化和代理仍走 DefaultBeanFactory。入口为 `ApplicationContext.scan(String)`（仅 NEW 状态可用，只支持普通编译输出目录并递归子包），注册表基于 Class 元数据，不知道业务模块，core 不需要反向依赖场地或图书。扫描验证见 `docs/B成员开发.md` §9 与 `ComponentScanTest`。

## 8. 测试与证据范围

本轮新增 IocTestSupport 与三个测试类；支持类中的 Scope、Lifecycle、Metrics 和代理接入均为测试替身。测试使用真实 DefaultBeanDefinitionRegistry、DefaultBeanFactory 和显式组件 MiniApplicationContext，不执行真实 B/C/D 功能或两套业务。

| 测试类 | 增量执行数 | 层次 |
| --- | --- | --- |
| DefaultBeanDefinitionRegistryTest | 15 | 独立注册表测试，无外部组件 |
| DefaultBeanFactoryTest | 25 | A 工厂真实实现 + 受控协作替身 |
| MiniApplicationContextTest | 9 | A Context/工厂/注册表真实实现 + B/C/D 替身 |
| 原有两个 scaffold 测试类 | 6 | 阶段零契约和模块边界检查 |
| 合计 | 55 | 增量 mvn test：失败0、错误0、跳过0 |

关键编号与真实方法：

| 编号/规则 | 测试类及方法 | 证据边界 |
| --- | --- | --- |
| T01 | DefaultBeanFactoryTest.T01_nameAndInterfaceLookupReturnTheExposedBean | 真实名称/类型选择，Scope 等为替身 |
| T04 | DefaultBeanFactoryTest.T04_constructorDependencyUsesTheScopeProvidedReference；T04_singletonReceivesItsPrototypeDependencyOnlyAtConstruction | DI 引用选择正确；复用策略由替身提供，不代替 B 的 T02/T03 |
| T05 | DefaultBeanFactoryTest.T05_ambiguousLookupAndUnqualifiedInjectionFailBeforeCreation | 获取和递归 DI 都拒绝歧义，不任取第一个 |
| T06 | DefaultBeanFactoryTest.T06_qualifierSelectsTheExactRegisteredCandidate；T06_qualifierWithMissingNameIsNotSilentlyReplacedByType；T06_qualifierWithIncompatibleRegisteredClassFailsBeforeCreatingIt | 按名选择、缺名与类型错误 |
| T07 | DefaultBeanFactoryTest.T07_indirectCycleIncludesFullPathAndAllowsUnrelatedBeansAndRetry；T07_directSelfCycleIsReportedAndDoesNotLeaveCreationMarkers | 完整路径、未缓存失败对象、无关 Bean 可获取、重试无残留标记 |
| 重复注册 | DefaultBeanDefinitionRegistryTest.duplicateRegistrationFailsAndPreservesOriginalDefinition；MiniApplicationContextTest.duplicateRegistrationIsRejectedWithoutOverwritingTheOriginal | 定义不覆盖，Context 入口也拒绝 |
| 关闭后获取 | MiniApplicationContextTest.stateFailuresReachTheExternalDecoratorExactlyOnceForBothLookupForms；closingBeforeStartIsSafeAndPermanentlyRejectsAccess | 真实状态判断；失败统计只验证经过替身边界，不代替 D 的 T12 |
| 构造失败恢复 | DefaultBeanFactoryTest.constructorFailurePreservesCauseAndCanBeRetriedAfterRecovery | cause 原样保留，无缓存污染，后续正常获取及重试成功 |
| 初始化与代理顺序 | DefaultBeanFactoryTest.initializationAndTrackingHappenBeforeExposureAndTargetIsRetained | 核对协作顺序及 target/exposed，不验证 B/C 的实现 |
| 代理失败清理 | DefaultBeanFactoryTest.proxyFailureDestroysInitializedSingletonAndRetryBuildsANewTarget；cleanupFailureIsSuppressedWithoutReplacingTheProxyFailure | 原异常、清理委托、suppressed 与重试 |
| 代理注入类型 | DefaultBeanFactoryTest.interfaceDependenciesReceiveExposedReferenceAndConcreteRequestsFailClearly | 使用预制 JDK 代理作为暴露引用，验证 A 的注入/类型边界；不宣称 C 的 T11 全面通过 |

另外覆盖未注册依赖、多 public 构造器、接口/抽象类/无 public 构造器等无效类型、值/集合/可选依赖拒绝、register/start 不创建、关闭幂等和清理失败后仍释放缓存。

干净副本全量验证及日志位置见第 11 节；不将本节增量测试结果虚构为最终提交包验证。

## 9. AI 辅助开发与核对

使用 Codex 辅助读取任务材料、实现反射/DI/状态委托、编写测试和整理文档。代表性决策是保留 B/C/D 的接口边界、在 creator 的 finally 中恢复创建路径、避免 Context 提前校验状态而漏计失败、以及在代理失败清理中保留首个异常。通过 JUnit 的对象身份、错误码、完整路径、调用记录和失败后重试核对结果，不只依赖控制台打印。

当前不声称个人已在 IDE 演示、完成人工答辩演练或通过正式业务验收；最终人工审核、代码理解和协作联调仍由成员完成。

## 10. 待完成对接

- B：提供两种 Scope 和 DefaultLifecycleManager，验证真实缓存、回调次数、逆序销毁及失败清理。
- C：提供 JdkProxyFactory 与日志/耗时拦截器，验证真实注解检测、异常传播、接口注入和目标一次执行。
- D：提供 MetricsBeanFactory(BeanFactory delegate) 和 getBeanAccessStats，验证真实外部计数及快照。
- A：上述真实组件合入后添加无参 MiniApplicationContext 默认装配；保留当前显式协作入口用于可控测试，再完成真实框架和业务集成验证。

当前可作为 **A 的独立代码与协作入口** 供审核及分阶段提交，不是完整 MiniSpring 可交付版本；本轮不执行提交、推送、分支切换或 PR。

## 11. 干净副本验证与修改清单

### 实际环境和命令

仓库没有 `.github/workflows`，未发现实际 CI 工作流。使用现有 verify-clean.ps1，不修改 POM 或脚本，在新源码副本中执行以下命令；未复制原目录 target 或 Git 状态：

```shell
mvn -B -ntp clean verify
mvn -B -ntp dependency:tree -DoutputFile=target/dependency-tree.txt -DoutputType=text
```

环境为 Windows 11、Oracle JDK 21.0.7、Maven 3.9.16，JUnit Jupiter 5.11.4。Maven 本地缓存/镜像沿用本机配置，并非空缓存或其他机器验证。

副本位置：`E:/DevData/codex-temp/minispring-stage0-20261210-110829-52d9b5bc/source`。沿用脚本历史前缀，不代表只运行阶段零检查。

| 项目 | 真实结果 |
| --- | --- |
| clean verify | 退出0；父工程、core、两个 demo、测试模块全部 SUCCESS |
| 构建结束时间/耗时 | 2026-12-10 11:08:54 +08:00 / 16.293 秒 |
| 依赖树检查 | 退出0，全部模块 SUCCESS，11:09:10 +08:00 完成 |
| Registry / Factory / Context 测试 | 15 / 25 / 9，共49项 A 测试 |
| 原有骨架检查 | 4 + 2，共6项，保持通过 |
| 总执行数 / 失败 / 错误 / 跳过 | **55 / 0 / 0 / 0** |

依赖树实际核对：core 无依赖；两个 demo 各仅 compile 依赖 core；独立测试模块对 core、两个 demo 和 JUnit 的依赖均为 test。没有 Spring、Guice、反向业务依赖或业务模块间依赖。Enforcer 的 Java/Maven 和 core 禁止依赖规则通过。测试模块没有生产源文件，仍出现空生产 JAR 提示，JUnit 报告证实55项已运行。

原始证据：[构建日志](E:/DevData/codex-temp/minispring-stage0-20261210-110829-52d9b5bc/clean-verify.log)、[依赖检查日志](E:/DevData/codex-temp/minispring-stage0-20261210-110829-52d9b5bc/dependency-tree.log)、[测试汇总](E:/DevData/codex-temp/minispring-stage0-20261210-110829-52d9b5bc/test-summary.json)、[JUnit XML 报告目录](E:/DevData/codex-temp/minispring-stage0-20261210-110829-52d9b5bc/source/minispring-tests/target/surefire-reports)、[源文件 SHA-256 清单](E:/DevData/codex-temp/minispring-stage0-20261210-110829-52d9b5bc/source-manifest.csv)。构建后仅补写文档，代码、测试、POM 和脚本与该副本一致。

### 本轮新增文件（8 个）

生产源码相对于 `minispring-core/src/main/java/edu/course/minispring/`：

1. `internal/beans/DefaultBeanDefinitionRegistry.java`
2. `internal/factory/DefaultBeanFactory.java`
3. `context/MiniApplicationContext.java`

测试源码相对于 `minispring-tests/src/test/java/edu/course/minispring/tests/framework/ioc/`：

4. `IocTestSupport.java`（仅测试支持类）
5. `DefaultBeanDefinitionRegistryTest.java`
6. `DefaultBeanFactoryTest.java`
7. `MiniApplicationContextTest.java`

文档：

8. `docs/A_IoC核心设计说明.md`（本文件）

修改已有文件仅三份：README.md、docs/接口规范_阶段零.md、docs/需求核对与测试计划.md，用于同步实际进度、构造入口、测试状态及待联调项。原始任务书、最终分工、历史构建记录、全部既有 Java 文件、POM、脚本和忽略规则均未更改。工作开始时已有的分工文档缩进改动保持字节一致，不纳入 A 本轮修改清单。

### 范围、敏感信息和提交条件

按 Git 已跟踪与未忽略的未跟踪文件核对，候选文件共52个，新增只落在上述 A 的源码、测试和设计文件。对文本及原始 DOCX 内 XML 扫描常见私钥、访问令牌/API 密钥和明文凭据模式，未发现匹配；不将该有限模式检查说成任何未知秘密的绝对保证。target 被忽略，未发现个人配置、凭据或无关生成物进入候选清单。git diff --check 通过。

具备 A 独立实现的阶段性提交审核条件，尚不具备完整框架/业务验收或最终交付条件。提交时应由本人审核并精确选择 A 的文件，不将原有分工缩进改动混入。主要剩余项为 B/C/D 的真实组件、A 的无参默认装配及随后正式集成；未降低任何断言、未删除失败测试、未提前实现他人生产功能。分支保持 feature/ioc-core，未执行 commit、push、分支切换或 PR。
