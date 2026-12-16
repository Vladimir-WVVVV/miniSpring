# MiniSpring 综合大作业

## 当前集成状态与验收入口

2026-12-16：已包含 A/B/C/D/E 的真实框架组件与业务实现，以及 B 完成的进阶选做限定范围 `@Component` 自动化扫描（`ctx.scan("包名")`，见 [B 开发文档](docs/B成员开发.md) 第 9 节）。当前实际执行 **147 项测试，失败 0、错误 0、跳过 0**，其中 B 新增 `ComponentScanTest` 6 项。逐项映射见 [综合验收清单](docs/综合验收清单.md) 和 [机器可读证据](docs/交付验收证据.json)；该验收材料与最终 DOCX 仍需 D 按最新结果重新生成并审核。

环境要求为 JDK 21、Maven 3.8.6 及以上的 3.x。完整构建在项目根执行 `mvn clean verify`。本机曾遇到本地仓库不可写及 Central TLS 握手失败，实际验证使用临时镜像设置和已有本机缓存；设置不进入源码 ZIP，不修改 POM。

完成构建后，在 Windows PowerShell 中运行真实组件装配的场地演示：

```powershell
java '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' -cp 'minispring-core/target/classes;demo-venue/target/classes;minispring-tests/target/test-classes' edu.course.minispring.tests.integration.venue.VenueDemo
```

应输出 `场地已登记:A-801:教学楼 201`、登记数 1、五步 AOP 轨迹，以及获取统计 2/2/0。演示额外获取一次服务查询数量，因此是两次获取。Linux/macOS 的 classpath 分隔符改为 `:`。

图书目前提供真实业务对象的独立测试入口：

```powershell
mvn -pl minispring-tests -am '-Dtest=BorrowPolicyRouterTest,LibraryBorrowFlowTest,BorrowEventTest,SmsNoticeAdapterTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```

仅运行 D 的场地和统计测试：

```powershell
mvn -pl minispring-tests -am '-Dtest=VenueServiceTest,MetricsBeanFactoryTest,MetricsContainerTest,VenueApplicationTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```

选择性测试参数仅允许没有匹配测试的依赖模块继续构建；最终交付仍完整执行 clean verify。图书生产 app 入口和 T18 容器/渠道切换/AOP 联调由 E 补齐，不提供不存在的启动命令。

场地生产入口为 `VenueApplication.run(ApplicationContext)`，可执行 VenueDemo 位于测试模块，组装真实 A/B/C/D 组件。容器已有显式协作构造器，尚无无参默认装配，仍由 A 接入。业务生产源码不导入 core.internal，不使用固定零统计或直通代理占位实现。

[D 设计说明](docs/D_场地与访问统计设计说明.md)介绍业务、装饰器及 19 项测试。[交付生成工具](docs/delivery/README.md)整理 DOCX、源码 ZIP、独立解压验证和总 ZIP。当前材料为待审版，尚需身份信息、实际贡献率、各人总结及 A/E 后续联调。

## A 阶段历史记录

以下保留 A 阶段的原始说明及执行数量；其中“当前”“尚未合入”等表述均指当时阶段。当前集成状态以上文及综合验收清单为准，历史记录不作为今天的功能缺失或执行结果。

当前为 **A 成员 IoC 核心开发**：已实现注册表、默认工厂、构造器 DI、循环检测及显式组件 Context 的状态/委托逻辑。B/C/D 的作用域、生命周期、代理、统计具体实现和两套业务尚未合入；无参默认装配仍待对接。现有测试使用真实 A 代码及测试源码中的协作替身，不能代表完整框架或两套业务验收通过。

## 环境与构建

- JDK **21**（编译及运行均需 21；Enforcer 接受 `[21,22)`）。
- Maven **3.8.6 及以上的 3.x**。
- JUnit Jupiter **5.11.4**，Surefire **3.5.2**，Compiler **3.13.0**。版本集中固定，不要求使用最新版本。
- 首次构建需访问 Maven Central 或本机已经配置的镜像；项目不写死个人仓库、JDK 路径或凭据。

在项目根目录执行：

```shell
java -version
mvn -version
mvn clean verify
```

当前有 55 项测试：A 的 15 项独立注册表测试、25 项工厂协作测试、9 项 Context 协作测试，以及原有 6 项骨架检查。协作测试中的 B/C/D 组件均为测试替身。测试模块启用 `failIfNoTests=true`，不会把“测试一个也没发现”当作成功。`*Test`、`*Tests`、`Test*`、`*TestCase` 和 `*IT` 类名均纳入 Surefire，在 `test` 阶段运行；不要另加只运行部分功能的默认 profile。

可选：用 PowerShell 7 在系统临时目录创建独立源码副本，再执行完整构建和依赖树检查。脚本不需要 Git 提交，也不复制 `.git` 或 `target`，不删除现有目录。

```powershell
pwsh -NoProfile -File ./scripts/verify-clean.ps1
# 其他机器可显式选择本机临时目录：
# pwsh -NoProfile -File ./scripts/verify-clean.ps1 -OutputRoot D:/temp
```

默认输出位于 `[System.IO.Path]::GetTempPath()` 返回目录下的 `minispring-stage0-<时间>-<随机后缀>/`，不依赖固定盘符；可通过 `-OutputRoot` 自定义。沿用历史目录前缀，不代表测试仅限阶段零。脚本按实际 Surefire 报告汇总测试数量。A 的结果见 [IoC 设计与验证](docs/A_IoC核心设计说明.md)，历史结果见 [阶段零构建记录](docs/阶段零构建记录.md)。

## 实际工程结构

```text
.
├── pom.xml
├── .gitignore
├── README.md
├── docs/
│   ├── miniSpring_综合大作业任务书.docx  # 原始资料，保持不变
│   ├── MiniSpring_分工.md               # 最新有效分工，按此维护所有权
│   ├── 接口规范_阶段零.md
│   ├── 需求核对与测试计划.md
│   ├── 阶段零构建记录.md
│   └── A_IoC核心设计说明.md
├── minispring-core/
│   ├── pom.xml
│   └── src/main/java/edu/course/minispring/
│       ├── api/                        # Context/Factory、ScopeType、统计快照
│       ├── annotation/                 # Qualifier、Init、Destroy、Monitored
│       ├── exception/                  # 框架异常和稳定错误码
│       ├── context/MiniApplicationContext.java # 显式协作构造，无参装配待完成
│       └── internal/                   # beans/factory 已有 A 实现，其余为契约
├── demo-venue/
│   ├── pom.xml
│   └── src/main/java/edu/course/demo/venue/{api,notice}/
├── demo-library/
│   ├── pom.xml
│   └── src/main/java/edu/course/demo/library/{api,domain,event,notice}/
├── minispring-tests/
│   ├── pom.xml
│   └── src/test/java/edu/course/minispring/tests/
│       ├── scaffold/                   # 原有两个骨架测试类
│       └── framework/ioc/              # A 的三个测试类及 IocTestSupport
└── scripts/
    └── verify-clean.ps1
```

上面花括号表示同级包目录，非实际文件名。Maven 生成的 `target/` 均被 Git 忽略。

## 模块边界和开发起点

```text
demo-venue   ──compile──→ minispring-core ──→ JDK
demo-library ──compile──→ minispring-core
minispring-tests ──test──→ core + 两个 demo + JUnit 5
```

core 当前没有任何依赖；Enforcer 阻止其依赖 demo、测试模块、Spring、Guice。两个 demo 不互相依赖，通知接口分别属于本地业务模块。业务使用 `api`、`annotation`、`exception` 及后续公开容器入口；core 的 `internal` 包由 A/B/C/D 按组件维护，两个 demo 的业务代码均不得导入。D 的统计实现位于 core.internal.metrics，不是场地业务访问内部实现的例外。当前没有 JPMS，`internal` 是代码所有权和使用约定，并非 Java 访问控制机制。

人员职责以 [最新版五人分工](docs/MiniSpring_分工.md) 为准，模块结构和 Java 契约保持阶段零基线。

| 成员 | 下一步负责实现 |
| --- | --- |
| A | 注册表/默认工厂、Context、构造器 DI、循环依赖和 B/C/D 框架组件接入；工程配置、README 与架构审核 |
| B | 两种作用域、生命周期、目标与代理记录、缓存及销毁；进阶选做 `@Component` 目录扫描 |
| C | JDK 代理、日志/计时拦截器与责任链 |
| D | 完整场地登记 demo、访问统计装饰器与快照；综合验收、测试证据汇总、DOCX 和打包 |
| E | 完整图书借阅 demo，含领域/策略/状态/模板流程、事件/通知/短信、装配及全部图书测试 |

具体签名、类所有权、失败清理和修改规则见 [接口规范](docs/接口规范_阶段零.md)；最终测试责任见 [需求核对与测试计划](docs/需求核对与测试计划.md)。A 负责 T01/T04—T07 及补充异常，B 负责 T02/T03/T08，C 负责 T09—T11，D 负责 T12—T14、V01—V02，E 负责 T15—T18、L01—L08。D 的验收汇总不替代各人的开发、测试和文档责任。

## 当前限制与后续演示

- `context.MiniApplicationContext` 已提供显式协作构造器，接收 Scope 映射、LifecycleManager、ProxyFactory、包装原始 BeanFactory 的 UnaryOperator 和读取对应统计快照的 Supplier。必须传入实际组件；测试替身只用于测试。现阶段没有无参构造器，任务书的 `new MiniApplicationContext()` 示例仍待 B/C/D 真实组件合入后装配。
- 两个 demo 目前只有契约，**没有 main 入口或可运行的业务情境**，现阶段不提供虚构的业务启动命令。D 实现场地入口、E 完成图书装配后，分别提供实际验证的演示命令，由 A 更新 README。
- T01、T04—T07、重复注册及关闭后获取已在 A 的独立/替身协作测试中验证；真实组件联调仍待完成。其他成员编号及 V01—V02、L01—L08 未运行；现有替身不代替 B/C/D 的功能验收。
- 已实现进阶选做的限定范围 `@Component` 目录扫描：入口为 `ctx.scan("包名")`（仅 `NEW` 状态可用，只扫描普通编译输出目录并递归子包），扫描器只向同一 `BeanDefinitionRegistry` 登记定义，复用既有创建、DI、生命周期和 AOP 流程；命令队列未做。实现说明见 [B 开发文档 §9](docs/B成员开发.md)。
- 不做任务书范围之外的注入、容器扩展、类代理、事务、网络、持久化、前端、并发或额外业务。
- 最终仍须按原始任务书交付 DOCX 与源码 ZIP；本阶段 Markdown 不替代最终设计报告，也未生成最终提交包。

## 参考

构建配置核对了 [Maven 多模块说明](https://maven.apache.org/guides/mini/guide-multiple-modules.html) 和 [Surefire 的 JUnit Platform 说明](https://maven.apache.org/surefire/maven-surefire-plugin/examples/junit-platform.html)。项目功能、分工和验收以本地原始任务书及修订分工为准。
