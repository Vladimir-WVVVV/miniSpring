    # MiniSpring 综合大作业：五人分工与进度安排（最终版）

版本：2026 年 12 月 9 日｜2026-12-16 更新：B 完成进阶选做 `@Component` 扫描后同步职责、代码所有权与计划工作量估算｜适用于已完成阶段零的公共工程骨架。

依据：老师发布的 `miniSpring_综合大作业任务书.docx`、现有阶段零接口规范及小组最新分工决定。本文件替代此前五人分工中的人员职责、测试归属和分支安排；已确定的技术接口及模块架构保持不变。

**组内目标：12 月 13 日（本周日）完成全部必做功能、测试、设计文档和最终提交包；12 月 14—17 日用于熟悉代码、模拟答辩及必要修复；12 月 18 日（下周五）汇报。** 以上为组内安排，不代表老师另行规定的提交截止时间。

## 一、分工总表

采用“三人负责框架、两人分别独立负责两套业务”的方案。场地登记业务较轻，因此其负责人兼任访问统计装饰器及综合验收；图书借阅系统由一人完整负责，不再拆分主流程和通知模块。五人均承担开发、测试、设计说明和答辩。

| 成员 | 姓名 | 核心开发职责 | 测试主责 | 设计模式应用 | 预估综合工作量 |
| --- | --- | --- | --- | --- | --- |
| A（组长） | 待填 | IoC 核心、注册查找、构造器 DI、循环依赖、容器入口与统一装配；审核 B 的扫描入口扩展 | T01、T04—T07、两项补充异常测试 | 工厂思想、外观 | 20% |
| B | 待填 | singleton/prototype、生命周期、目标与代理记录、缓存与销毁；进阶选做 `@Component` 目录扫描（`@Component`、`ComponentScanner`、`ctx.scan`） | T02、T03、T08；`ComponentScanTest` 6 项 | 策略（框架层）；选做扫描不计入十一处必做模式 | 21% |
| C | 待填 | JDK 动态代理、日志与耗时拦截器、责任链 | T09—T11 | 代理、责任链 | 18% |
| D | 待填 | 完整场地登记系统、Bean 访问统计装饰器、综合验收与文档打包 | T12—T14、V01—V02 | 装饰器 | 20% |
| E | 待填 | 完整图书借阅系统，包括事件、通知、短信适配及装配 | T15—T18、L01—L08 | 策略（业务层）、状态、模板方法、观察者、适配器 | 21% |

共十一处必做设计模式应用、T01—T18、至少两项补充异常测试及两套业务场景；进阶选做组件扫描不计入十一处必做模式。工作量比例仅为**计划估算**，包含开发难度、测试、联调及文档，不是实测工时或最终个人贡献率。B 完成进阶选做扫描后（新增约 223 行生产代码、280 行测试与 fixture 及配套文档），计划估算由 19% 调整为 21%，相应将 A 由 21% 调整为 20%、C 由 19% 调整为 18%；调整仅用于重平衡计划估算，最终实际贡献率仍需全组按真实成果核对并合计为 100%。E 的业务代码量可能较大，优先保证其必做功能，不再额外分配全组文档或打包工作；D 的综合验收职责用于平衡场地业务较轻的工作量。

## 二、成员详细任务

### A：IoC 容器核心与总体架构

负责对象的注册、选择、创建和依赖装配，以及框架各组件的统一接入。

- 维护已建立的 Maven 父子工程、JDK 21、JUnit 5、公共 API 与异常约定，不重复搭建阶段零骨架。
- 实现 `MiniApplicationContext`、`DefaultBeanDefinitionRegistry`、`DefaultBeanFactory` 及必要的反射创建和依赖解析逻辑；维护 `ApplicationContext`、`BeanFactory`、`BeanDefinition`、`BeanDefinitionRegistry`、`ContextState`、`@Qualifier`。
- `register()` 只记录定义；重名立即拒绝；仅 NEW 状态允许注册，RUNNING 才能获取 Bean，重复启动报状态错误，关闭后不得获取。
- 按名称精确匹配、按注册实现类的可赋值关系查找候选；缺失、歧义、Qualifier 名称不存在或类型不兼容均明确报错。
- 仅支持具体类恰好一个 public 构造器；递归解析已注册的依赖，不自动发现未注册类，不注入 null，不实现字段、Setter、值或集合注入。
- 检测循环依赖并报告完整路径；创建失败时在 finally 中恢复创建标记，不将失败对象交给作用域正常缓存。
- 统一调用 B 的 Scope 和 LifecycleManager、C 的 ProxyFactory、D 的 MetricsBeanFactory；保证内部递归不经过统计装饰器，外部 getBean 经装饰器进入默认工厂。
- 创建目标后初始化，再生成对外代理；通过业务接口注入增强 Bean，代理无法赋给请求类型时明确报错。关闭时先改变容器状态，再委托 B 清理，最终释放 Scope 引用。
- 负责公共组件接入、共享配置与主分支管理；不实现或重写 B/C/D/E 的具体组件。

**测试：** T01、T04、T05、T06、T07；额外必做重复注册、关闭后获取两项异常测试。建议覆盖缺失 Bean、多个 public 构造器等边界。

**设计文档：** 模块依赖结构图、Bean 创建与依赖注入时序图、框架问题模型、Bean 获取计算模型、工厂思想及外观模式、框架层设计决策至少一条、未来组件扫描如何接入同一注册表。负责框架架构准确性审核，不负责重新撰写其他成员章节。

### B：作用域与生命周期管理

负责对象创建后的作用域规则、生命周期和缓存清理。不承担场地、图书、代理工厂或访问统计实现。

- 实现 `SingletonScope`、`PrototypeScope`、`DefaultLifecycleManager`；维护 `Scope`、`ScopeType`、`ManagedBean`、`LifecycleManager`、`@Init`、`@Destroy`。
- 单例按需创建，同一容器同名 Bean 多次返回同一个最终对外对象（增强时为同一代理）；原型每次请求创建新对象并完成初始化。
- 单例注入原型时，只保留创建当时获得的原型对象，不随业务调用自动刷新。
- 作用域通过已约定的 `Supplier<ManagedBean>` 获取创建结果，不自行实现构造器 DI、生命周期调用或 AOP。缓存采用先查找、创建成功后再写入的逻辑，不使用含递归创建逻辑的 HashMap.computeIfAbsent。
- `ManagedBean` 区分原始 target 和 exposedObject；生命周期操作原始目标，缓存保存最终对外对象。
- 初始化及销毁方法须符合 public、无参、void；保留阶段零已确认的同类回调最多一个的组内约定。
- 单例按成功初始化完成顺序的逆序销毁，每个目标最多销毁一次；某项销毁失败仍继续清理其余目标并报告错误，重复 close 不重复释放。prototype 不由容器自动销毁。
- 与 A 对接代理失败后的单例清理：A 调用既有销毁接口，B 保证清理时移除登记，不发生重复销毁；保留原始错误及必要的 suppressed 异常。
- 进阶选做：按任务书 §3.2 实现限定范围的 `@Component` 自动扫描。新增 `annotation.Component` 与 `internal.scan.ComponentScanner`；经 A 同意在 `ApplicationContext`/`MiniApplicationContext` 增加仅在 NEW 状态可用的 `scan(String basePackage)` 入口。扫描器只递归扫描普通编译输出目录（`file:`）中的 `.class`，识别直接标注 `@Component` 的具体可实例化类，按简单名首字母小写默认 singleton 生成 `BeanDefinition` 并调用同一个 `BeanDefinitionRegistry.register`；不扫描 JAR、不直接创建对象、不执行 `@Init`、不生成代理，重名沿用 `DUPLICATE_BEAN`。现有 Scope/Lifecycle/Factory/Proxy/Metrics 流程不改。

**测试：** T02、T03、T08；补充单例递归创建、原型注入单例、初始化失败不缓存、销毁异常后继续清理等边界测试。涉及真实容器的测试由 B 编写，A/C 提供组件支持。进阶选做新增 `ComponentScanTest` 6 项：扫描+DI+生命周期+代理、与显式注册行为对照、非 NEW 状态拒绝、跨包同名重名、与显式注册重名、缺失包明确失败。

**设计文档：** 框架核心结构模型图（核对 A/C/D 的实际实现）、作用域策略、生命周期及缓存规则、逆序销毁与异常清理的执行路径、进阶选做组件扫描实现说明与测试证据。

### C：AOP 动态代理与拦截器框架

独立负责框架方法增强，不承担场地业务、访问统计或 IoC 创建逻辑。

- 实现 `JdkProxyFactory`、日志拦截器、耗时拦截器及 `MethodInvocation` 的具体调用上下文；维护 `ProxyFactory`、`MethodInterceptor`、`MethodInvocation`、`@Monitored`。
- 仅实现基于接口的 JDK 动态代理；由接口方法找到实际实现类的 public 方法，根据其 `@Monitored` 决定是否增强；未标注方法不进入日志和计时链。
- 每次代理调用使用独立的上下文，`proceed()` 依次推进，目标方法只执行一次。
- 固定拦截顺序：`log-enter → timer-start → target → timer-end → log-exit`；计时和日志退出逻辑使用 finally 等方式保证异常时仍执行。
- 业务运行时异常原样传播，正确解开反射调用包装异常；需增强但无接口时报告明确配置错误。
- 通过既有 ProxyFactory 契约向 A 返回最终对外对象；具体类型获取失败由 A 在返回/注入边界校验，C 不另外实现 BeanFactory 或容器。
- 使用阶段零已有的 Consumer 轨迹接入口进行可观察测试，不引入额外日志平台或复杂切点。不实现类代理、事务、自调用增强。

**测试：** T09、T10、T11；补充未标注方法、多次调用上下文隔离、无接口却标注 @Monitored 等测试。T11 的真实容器代理注入及类型错误由 C 编写测试、A 配合定位和修复其负责的容器代码。

**设计文档：** AOP 与业务调用时序图，展示正常及异常路径；代理模式、责任链模式、目标与代理区别、固定增强顺序及异常传播。

### D：完整场地登记系统、访问统计与综合验收

#### 1. 场地登记系统（独立拥有 demo-venue）

- 实现 `VenueOperations` 的业务服务、内存记录存储、模拟校园通知和模拟邮件通知、业务装配及演示入口（具体类名沿用接口规范或等价命名）。
- 实现登记顺序：保存 `活动编号:场地名称` → 生成 `场地已登记:活动编号:场地名称` → 模拟通知负责人 → 返回同一回执；提供 `getRegisteredCount()`。
- 注册两个通知候选，通过构造器 `@Qualifier("emailNotice")` 选择邮件；`reserve` 实现方法添加 `@Monitored`，使用 MiniSpring 创建、注入及获取业务接口代理。
- V01 输入 A-801、教学楼 201、小林：记录、回执、通知内容、接收者及数量均正确；V02 两次获取场地服务为同一最终代理，并验证增强效果。
- 模拟通知必须可核对收件人、消息和调用次数；不增加场地冲突规则、审批、前端、数据库或真实邮件。

#### 2. Bean 访问统计装饰器（core 中的独立功能）

- 实现 `internal.metrics.MetricsBeanFactory`，维护 `api.BeanAccessStats`；组合 A 所拥有的 BeanFactory 接口，不改写 DefaultBeanFactory 的基本获取逻辑。
- 两种外部 getBean 每次各计一次；统计 totalRequests、successfulRequests、failedRequests，三者满足总请求数等于成功数加失败数。
- 未启动/已关闭的外部获取失败按阶段零约定计入失败次数；内部递归依赖解析、注册、启动、关闭和读取快照不计数。
- 获取失败不吞异常、不改变作用域和代理语义；提供不可变快照。A 负责在 Context 中接入装饰器及状态校验位置，D 不修改 Context 和 DefaultBeanFactory。

#### 3. 综合验收与交付汇总

- 汇总各成员的真实测试结果，检查 T01—T18、补充异常测试、V01—V02 和 L01—L08 均有对应断言和可复现证据。
- 组织最终源码 ZIP 独立解压后的 JDK 21 `mvn clean verify` 验证及依赖检查；核对实际执行、失败、错误和跳过数。问题由对应功能所有者修复，D 负责追踪与回归验收。
- 核对 README 中两个业务演示/测试命令和限制，与 A（README 文件所有者）协调更新。汇总各人文档素材，使用原任务书封面形成最终 DOCX，制作源码 ZIP 和总 ZIP。
- 不替其他成员写功能、测试、个人总结或全部设计章节；不得为了打包而擅自修改其源码。

**测试：** T12、T13、T14、V01—V02。T13 涉及真实 DI、作用域和代理时，由 D 负责测试，A/B/C 提供各自组件；最终验收不改变其他测试的第一负责人。

**设计文档：** 场地登记需求及业务模型、装饰器模式、访问统计计算规则与执行证据、综合测试结果与交付材料汇总。

### E：完整图书借阅系统（独立拥有 demo-library）

负责图书领域模型、业务主流程、事件与通知、第三方短信适配和最终业务装配；模块内不再设置第二负责人。

- 实现 `LibraryOperations`、`LibraryService`、Book、BorrowRequest、BorrowRecord、内存图书及借阅记录存储等，沿用阶段零已有契约。
- 策略模式：两个 BorrowPolicy 实现分别处理 STUDENT（14 天）和 TEACHER（30 天），由 BorrowPolicyRouter 根据每次请求身份动态选择。
- 状态模式：Book 将状态相关行为委托给 BookState 及 AVAILABLE、BORROWED、MAINTENANCE 对应状态对象；不得仅用枚举加 switch 冒充状态模式。
- 模板方法模式：AbstractBorrowWorkflow 固定借阅流程，具体子类实际覆盖可变步骤，不只是固定方法顺序。
- 只有 AVAILABLE 可借；成功时转为 BORROWED、追加一条含借阅者/图书/借期的记录，并同步发布一次 BorrowSucceededEvent；BORROWED 重复借阅、MAINTENANCE 借阅等拒绝时，状态、记录和成功事件均不得改变。
- 仅 BORROWED 可归还，归还后恢复 AVAILABLE 并可再次借阅；其他状态归还明确拒绝。
- 观察者模式：业务内实现事件发布器及通知、审计两个监听器，成功各收到一次，失败不发布。装配时可显式 addListener，不新增框架级事件总线或集合注入。
- 适配器模式：`SmsNoticeAdapter implements NoticeSender`，组合 `public final class LegacySmsClient`，保留其 `public boolean pushText(String phone, String text)` 签名；false 映射为明确通知失败异常。模拟调用记录可用于验证接收者、消息及次数，不接入真实网络。
- 提供邮件、短信两套容器配置，切换渠道不改 BorrowWorkflow 和 NoticeListener 主体逻辑；不要求短信失败引起借阅事务回滚。
- 协作组件由 MiniSpring 显式注册和创建，普通领域对象可直接 new；由容器获取 LibraryOperations 接口，在指定借阅实现方法上标记 @Monitored，验证 AOP 轨迹。
- 不增加罚款、预约、库存调拨、日期计算、数据库、前端等非任务书功能。保留原有图书 API 与事件接口，不为职责调整重写接口。

**测试：** T15、T16、T17、T18，覆盖 B01—B07 及 L01—L08 全部场景。特别验证学生/教师借期、状态转换、拒绝时记录不变、归还后再借、两个监听器各一次、邮件/短信渠道切换、短信 false 单独失败、真实容器代理增强。前期优先业务独立测试，容器完成后再验证真实装配，不复制框架实现。

**设计文档：** 图书借阅问题模型、计算模型（借期规则及状态转换表）、业务执行及结构说明、五处业务设计模式、通知渠道替换证据、业务层设计决策至少一条。

## 三、代码所有权与接口边界

实际包根为 `edu.course.minispring`（core）、`edu.course.demo.venue`（场地）、`edu.course.demo.library`（图书）及 `edu.course.minispring.tests`（测试）。以下为阶段零已有及后续文件归属，不要求为分工额外创建 Maven 模块或重构现有包。

| 唯一所有者 | 文件/包维护范围 |
| --- | --- |
| A | 全部 POM、README、.gitignore、scripts、共享接口规范与测试计划；core 的 api.ApplicationContext/BeanFactory、annotation.Qualifier、exception、internal.beans.BeanDefinition/BeanDefinitionRegistry 及实现、internal.context、internal.factory、context.MiniApplicationContext（`scan` 入口扩展经 A 同意） |
| B | core 的 api.ScopeType、annotation.Init/Destroy/Component、internal.beans.ManagedBean、internal.scope、internal.lifecycle、internal.scan |
| C | core 的 annotation.Monitored、internal.aop 全部 |
| D | core 的 api.BeanAccessStats、internal.metrics 全部；demo-venue 的全部业务 Java 文件；最终设计 DOCX、交付压缩包 |
| E | demo-library 的全部业务 Java 文件（api、domain、policy、state、workflow、store、service、event、notice、sms、app 及必要业务类） |

模块 POM 归 A 统一维护，D/E 不自行改业务模块 POM。现有声明继续使用，不因所有者变化而修改签名。

测试模块独立按类和包分配，建议沿用既有测试包命名：A `tests.framework.ioc`、`tests.scaffold`；B `tests.framework.scope`、`tests.framework.lifecycle`、`tests.framework.scan`；C `tests.framework.aop`；D `tests.framework.metrics`、`tests.integration.venue`、`tests.business.venue`；E `tests.business.library`、`tests.business.event`、`tests.business.sms`、`tests.integration.library`。这里的 tests 为实际测试包根的简写。不要共同编辑同一个测试类。

### 3.1 公共契约

沿用阶段零的 ApplicationContext/BeanFactory 接口、ScopeType、BeanAccessStats、四种必做注解及错误码。经 A 同意，进阶选做在 `ApplicationContext` 增加 `scan(String basePackage)`，并新增第五种注解 `@Component`；对业务提供 register、scan、start、两种 getBean、getBeanAccessStats、close；具体 `MiniApplicationContext` 由 A 实现（`scan` 由 B 实现、A 审核）。两个 demo 仅依赖 core 公开 API/注解/公开异常及容器入口，不访问 core.internal，也不相互依赖；core 不反向依赖业务模块。

### 3.2 跨负责人接入规则

| 对接双方 | 既有契约与责任边界 |
| --- | --- |
| A ↔ B | A 调用 Scope.get(name, creator) 和 LifecycleManager；B 实现缓存、回调及清理，不负责反射构造和代理生成；扫描入口 `ApplicationContext.scan` 由 B 提出并经 A 同意扩展，扫描器只调用 A 的 `BeanDefinitionRegistry.register` |
| A ↔ C | A 在目标初始化后调用 ProxyFactory.createProxyIfNeeded(target)；C 生成代理，A 检查对外类型并与 B 协作保存 target/exposedObject |
| A ↔ D | D 实现 MetricsBeanFactory(BeanFactory delegate)；A 在 Context 对外获取处统一接入，内部依赖直接走默认工厂 |
| A/B/C/D ↔ E | E 通过既有公开 API 完成图书装配；框架问题交对应负责人处理，不在业务模块复制框架 |
| A/B/C ↔ D（场地） | D 自己完成场地装配及 T14；框架依赖与上面相同，C 不编写或修改场地业务代码 |

创建主链路：外部 Context → D 的 MetricsBeanFactory → A 的 DefaultBeanFactory → B 的 Scope → A 的反射创建与递归 DI → B 的初始化/单例登记 → C 的 ProxyFactory → B 的 Scope 按规则缓存最终结果 → 返回对象。内部递归跳过统计装饰器；已缓存单例不重新初始化或生成代理。此处为计划链路，具体方法按现有接口规范实现。

并行策略：A 优先实现依赖接口的注册表和默认工厂，B/C/D 的框架组件先独立实现和测试，D/E 的业务先进行独立测试；各组件可编译后尽早合入 develop，再由 A 完成统一容器装配。需要测试替身时限于测试源码；禁止临时伪造成功的生产实现、重复容器或重复代理。

阶段零已确认的组内补充语义保持不变，包括重复 start 拒绝、非法状态获取计入外部失败、同类生命周期回调最多一个、初始化成功但代理失败时及时清理单例、prototype 不自动销毁、业务运行时异常原样传播。这些补充约定不应误写成任务书明确规定的所有细节。

## 四、Git 协作规则

所有人从同一阶段零基线开发。建议分支（若旧分支已存在，先确认是否有提交，再协调保留或改名，不强制删除）：

```text
main                        稳定交付分支
└── develop                 集成分支
    ├── feature/ioc-core          A
    ├── feature/scope-lifecycle   B
    ├── feature/component-scan    B（进阶选做 @Component 扫描）
    ├── feature/aop               C
    ├── feature/venue-metrics     D
    └── feature/library           E
```

- 每人在自己的功能分支开发，通过 PR 合入 develop；不直接向 main 提交功能代码。
- 单个文件只由表中所有者负责修改。公共接口或共享配置确需变更时，先提出理由及影响范围、通知受影响成员，由所有者修改并更新文档、调用方及测试。
- Coding Agent 开始前必须先阅读原始任务书，再阅读本分工、当前接口规范和相关实现；禁止越界重构、重复开发或扩大任务范围。
- 分阶段提交可编译的功能，不提交故意失败的生产占位实现。尚依赖其他分支的集成测试先设计并记录待验证项，不把未运行或跳过的测试算作通过。
- 提交前检查暂存范围、密钥及无关文件；在干净副本中使用与实际 CI（若已配置）一致的 JDK、Maven、依赖和命令完成相应检查。最终版本必须完整执行 mvn clean verify 并核对实际测试报告。

## 五、开发日程

| 时间 | 交付节点 | 负责人 |
| --- | --- | --- |
| 12 月 9 日 周三晚 | 阶段零基线与新版分工同步；更新接口规范及测试责任表的人员归属；确认各成员分支 | A 统筹、全员认领 |
| 12 月 10 日 周四白天 | A 注册/查找/DI 基础实现；B/C/D 框架独立组件及测试；D/E 两套业务独立开发 | 全员 |
| 12 月 10 日 周四晚 | 尝试第一次最小集成，优先跑通 Bean 获取与场地登记；未就绪组件明确列出，不以占位成功替代 | A 主导框架接入，B/C/D 配合，E 继续图书开发 |
| 12 月 11 日 周五晚 | 必做功能开发完成；框架组件全部接入；两套业务真实容器装配初步跑通 | 全员 |
| 12 月 12 日 周六 | 完整执行 T01—T18 及补充异常测试，修复阻塞；四张图、模式分析及各人文档素材齐全 | 各功能所有者，D 汇总 |
| 12 月 13 日 周日 18:00 前 | 功能封版；干净副本完整构建与回归；核对两套业务、统计、代理及短信证据 | A 管理集成版本，D 组织验收，全员处理本人问题 |
| 12 月 13 日 周日 22:00 前 | 设计 DOCX、源码 ZIP、总 ZIP 完成；个人总结、实际贡献说明齐全；最终源码 ZIP 独立解压复验 | D 汇总打包，A 核对架构，全员确认 |
| 12 月 14—17 日 周一至周四 | 熟悉全部执行链路、交叉讲解、模拟答辩；必要修复必须回归并重新打包 | 全员 |
| 12 月 18 日 周五 | 正式汇报，使用最终可复现版本 | 全员 |

周四联调为最小可用目标，并非承诺全部功能通过。周日完成指功能、测试、文档、提交包均具备真实证据；存在未通过项须如实记录，不虚报验收。出现进度风险时优先取消选做和美化，支持受阻成员，但不随意改变既定源码所有权。

## 六、测试责任与验收映射

| 编号 | 第一负责人 | 关键断言 |
| --- | --- | --- |
| T01 | A | 名称和业务接口类型查找成功 |
| T02 | B | 单例最终对外引用一致，构造及初始化各一次 |
| T03 | B | 原型对象不同，各完成初始化 |
| T04 | A | 构造器 DI 正确，依赖按作用域复用 |
| T05 | A | 同类型多候选无 Qualifier 报歧义 |
| T06 | A | Qualifier 正确选择；不存在或类型错误明确失败 |
| T07 | A | 循环依赖路径完整，失败后创建标记复位 |
| T08 | B | 生命周期次数、逆序销毁、重复关闭安全 |
| T09 | C | 正常增强轨迹正确，目标执行一次 |
| T10 | C | 运行时异常原样传播，两个 finally 仍执行 |
| T11 | C | 接口依赖注入代理仍增强，具体类获取明确失败 |
| T12 | D | 两次成功、一次失败，统计准确且不吞异常 |
| T13 | D | 递归依赖不计数，装饰器不破坏作用域及代理 |
| T14 | D | 场地回执、登记数、通知内容、代理增强正确 |
| T15 | E | 借期、状态转换、拒绝场景不产生成功记录或事件 |
| T16 | E | 成功通知和审计各一次，失败不触发 |
| T17 | E | 短信适配器正确调用第三方，false 明确失败 |
| T18 | E | 不修改 core 即可装配图书及短信，AOP 仍生效 |
| 补充异常测试 | A | 重复注册、关闭后获取至少两项；B/C/D/E 按自身职责补充边界 |

V01—V02 均由 D 负责；L01—L08 均由 E 负责。框架测试使用最小测试 Bean，业务测试验证业务规则，集成测试使用真实容器。测试应使用断言、调用记录器或可观察替身，不能仅凭控制台打印判断成功。每项测试均记录可定位的类/方法、运行命令和真实结果；一个 T 编号可包含多个测试方法，不要求实际 JUnit 方法数恰好为 18。

## 七、设计文档与个人交付

| 成员 | 设计文档主责 |
| --- | --- |
| A | 项目目标与边界、模块依赖图、Bean 创建及注入时序图、框架问题模型、Bean 获取计算模型、工厂思想/外观、框架设计决策、扫描接入与扩展说明 |
| B | 框架核心结构图（与 A/C/D 核对）、框架策略模式、作用域与生命周期执行规则及异常清理、进阶选做组件扫描实现说明 |
| C | AOP 与业务调用时序图（正常/异常）、代理/责任链、执行轨迹与异常传播 |
| D | 场地业务需求及验证、装饰器模式、统计规则、完整测试证据汇总、DOCX 格式与交付检查 |
| E | 图书业务问题模型、计算模型、状态转换表、五处业务模式、事件通知与短信适配、图书执行/结构说明、业务设计决策 |

四张必交图均有唯一绘制负责人：模块依赖图（A）、框架核心结构模型图（B）、Bean 创建与注入时序图（A）、AOP 与业务调用时序图（C）。四模型包含问题、计算、执行、结构；至少给出 Bean 获取和图书借阅两例计算规则，并通过实际测试说明规则与行为的对应关系。四条框架执行路径（普通获取、依赖装配、AOP 与业务协作、关闭容器）均须解释。

所有成员最迟周六提交自己的文档素材，包含：

1. 需求及实际实现范围、关键类/接口/方法、调用链及边界。
2. 自己负责的每处设计模式：问题、代码位置、可观察执行过程、设计原因、替代方案、收益与代价。
3. 对应自动化测试、实际命令与结果、未通过项和限制；相关图表。
4. AI 辅助开发说明：使用工具、代表性决策/修复、如何验证生成结果。
5. 个人任务与贡献证据、个人总结（设计实现总结与体会）。

D 汇总成一个 DOCX，A 核对技术架构和 README，其他成员分别确认自己章节的准确性。至少两条设计决策（框架、业务各一条）；十一处模式应用、四模型及四张图、两套业务、访问统计、短信适配、测试结果、个人分工/贡献率/总结均须完整呈现。

## 八、开发范围控制

- 基础任务仍以显式注册为准；B 已完成任务书 §3.2 进阶选做的限定范围 `@Component` 目录扫描（只扫普通编译输出目录、直接类注解、无属性配置、默认 singleton、只调用同一个 BeanDefinitionRegistry.register），不实现 `@ComponentScan`/`@Autowired`/JAR 扫描或命令队列。文档仍须解释发现/注册/创建分离及如何复用 BeanDefinitionRegistry。
- 仅 JDK 21、Maven、JUnit 5；core 不依赖 Spring、Guice 等现成容器，也不复制其核心源码。
- 不增加业务模块间的依赖，不增加 common、复杂插件机制、框架事件总线、前端、数据库、HTTP、登录、真实邮件/短信、事务、多线程或复杂 AOP。
- 保留已经通过阶段零审核的接口和模块结构。人员调整只改变所有权和测试/文档责任；不要以此为由重构现有 Java API、改变 POM 或重新搭建工程。

## 九、周日最终交付检查

- [ ] T01—T18、至少两项补充异常测试均有实际结果，V01—V02、L01—L08 有对应证据；未通过项目明确记录。
- [ ] 在最终源码 ZIP 独立解压目录中，以 JDK 21 执行 `mvn clean verify`，检查实际测试数量、失败、错误、跳过数及依赖方向。
- [ ] core 无业务依赖或现成 IoC/AOP 容器依赖，真实验证代理注入、异常传播、装饰器统计、事件通知和短信切换。
- [ ] README 写明环境、构建命令、两业务演示/测试命令及实际限制，命令已验证。
- [ ] DOCX 使用任务书封面，包含四模型、四图、十一处模式、两例计算规则、两套业务、真实测试结果、设计决策、AI 说明、五人分工与个人贡献/总结。
- [ ] 源码 ZIP 解压后直接得到父 pom.xml、模块目录、README 与源码/测试，不额外套目录，不含 target、.idea、密钥或无关生成文件。
- [ ] 总 ZIP 根目录仅包含以下两个文件，不将分工 Markdown、PPT、截图或测试报告作为第三个根目录文件提交。

```text
小组名_MiniSpring.zip
├── MiniSpring 项目设计文档.docx
└── MiniSpring 源代码.zip
```

## 十、答辩准备及版本同步

每人主讲自己负责的代码、设计模式、关键测试及异常处理；全员能解释注册定义 → 获取及注入 → 初始化 → 代理 → 业务调用 → 销毁的整体链路。建议演示场地登记、学生/教师借阅、拒绝与归还再借、邮件切换短信、AOP 正常/异常及 Bean 获取统计。不依赖现场临时改代码。

正式并行前，A 只需同步现有 `docs/接口规范_阶段零.md`、`docs/需求核对与测试计划.md` 及相关 README 中过时的人员职责和分支描述，并使仓库内唯一有效的分工文件指向本版。保留历史构建记录的真实性，不把阶段零六项骨架检查改写为功能测试通过。若已有旧功能分支或个人开发提交，先协调归属，不强制删除或覆盖。

本版分工的核心原则：**两个业务模块各自只有一个负责人；框架按组件和文件划清所有权；五人各自负责开发、测试和文档；跨负责人只通过既定契约协作。**
