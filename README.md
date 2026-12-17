# MiniSpring 综合大作业

## 当前终版状态（2026-12-17）

JDK 21、Maven 3.8.6及以上3.x、JUnit5。完整构建：`mvn clean verify`。当前157项，失败0、错误0、跳过0；包括原153项和命令4项，最终源码ZIP采用独立解压验证，准确记录见交付目录的clean-verification.json与总报告。core无业务/容器依赖，两个demo互不依赖。

基础框架、十一处必做模式、两套业务、命令模式与限定范围组件扫描均已有实现及对应测试。需求逐项断言见[综合验收](docs/综合验收清单.md)与[机器证据](docs/交付验收证据.json)。本轮仅整理交付材料，生产Java、测试及POM冻结。实际贡献率及A/C/E新拟个人体会尚待确认，交付包标为待审核。

## 无参入口与业务复现

无参Context为每实例独立装配真实Scope、生命周期、代理与统计装饰器，保留显式构造器；通过业务接口获取增强Bean。

```java
try (MiniApplicationContext context = new MiniApplicationContext()) {
    System.out.println(VenueApplication.run(context));
}
```

PowerShell UTF-8设置（只影响当前会话；场地中文输出已实际验证）：

```powershell
$utf8 = [System.Text.UTF8Encoding]::new($false)
[Console]::InputEncoding = $utf8
[Console]::OutputEncoding = $utf8
$OutputEncoding = $utf8
mvn clean verify
java '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' -cp 'minispring-core/target/classes;demo-venue/target/classes;minispring-tests/target/test-classes' edu.course.minispring.tests.integration.venue.VenueDemo
mvn -pl minispring-tests -am '-Dtest=BorrowPolicyRouterTest,LibraryBorrowFlowTest,BorrowEventTest,SmsNoticeAdapterTest,LibraryIntegrationTest,LibraryCommandTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -B -ntp dependency:tree '-DoutputFile=target/dependency-tree.txt' '-DoutputType=text'
```

场地输出回执“场地已登记:A-801:教学楼 201”、登记1、五步trace和获取统计2/2/0，计时另输出`elapsedNanos=<数值>`。图书命令实际断言邮件/短信的真实容器配置、14/30天、通知内容和AOP；不是虚构main入口。Linux/macOS classpath改用冒号。选择性测试不代替最终完整verify。

## 两项进阶功能

组件扫描仅支持普通目录中的直接`@Component`具体类（含子包），在NEW阶段调用`context.scan("业务包")`；默认singleton和简单名首字母小写名称，复用同一注册表，`start`不预实例化。JAR、组合/继承注解不在范围。6项`ComponentScanTest`验证。

命令包位于`demo-library/.../command`，借还只调用已有`LibraryOperations`。先按现有`LibraryApplication.registerEmailBeans(ctx)`、`ctx.start()`、`LibraryApplication.wireListeners(ctx)`完成装配并准备图书，再执行：

```java
LibraryOperations library = ctx.getBean(LibraryOperations.class);
CommandExecutor executor = new CommandExecutor();
executor.submit(new BorrowCommand(library,
    new BorrowRequest("S-1", BorrowerType.STUDENT, "B-001")));
executor.submit(new ReturnCommand(library, "B-001"));
List<CommandResult> results = executor.executeAll();
```

入队不执行，内存FIFO；RuntimeException记录原失败原因后继续，Error不捕获；无撤销/重试/并发/持久化。4项`LibraryCommandTest`验证懒执行、FIFO、失败继续、Error及真实代理/规则/通知/统计复用。

## 已知限制与文档来源

单线程、唯一public构造器、接口代理；不支持字段/Setter/值/集合注入、类代理、事务和真实网络通知。prototype不自动销毁，回调仅当前类声明。图书实际先计算借期再判状态，与任务书文字顺序不同；按组长决定披露并保留，复合非法输入的异常优先级可能不同。通知失败不回滚状态/记录，可能中断后续监听器。策略对象与审计监听器存在显式new，不声称全部领域对象受容器管理。

最终人员及补充见[个人材料检查表](docs/个人材料检查与终版补充.md)；五份原始设计说明保留。生成工具见[交付工具](docs/delivery/README.md)。下文为历史阶段记录，旧数量、未实现状态仅指当时，不作为当前结论。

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

## 进阶选做 A：命令模式（2026-12-17）

命令相关类型位于 `edu.course.demo.library.command`。在既有图书 Context 完成注册、启动、监听器装配和图书数据准备后，取得原有 `LibraryOperations` 代理并提交命令；入队不执行，`executeAll()` 才按 FIFO 顺序执行：

```java
LibraryOperations library = context.getBean(LibraryOperations.class);
CommandExecutor executor = new CommandExecutor();
executor.submit(new BorrowCommand(library,
        new BorrowRequest("S-1", BorrowerType.STUDENT, "B-001")));
executor.submit(new ReturnCommand(library, "B-001"));
List<CommandResult> results = executor.executeAll();
```

`LibraryCommand.execute()` 统一封装操作；BorrowCommand/ReturnCommand 直接调用原接口，不复制业务规则。返回结果与执行顺序一致，`command()` 标识对应命令，`successful()` 表示成败，`failure()` 在失败时保留原始 RuntimeException，可读取其消息；成功时为 null。普通业务异常记录失败后继续下一条，Error 不捕获，直接向外传播并停止本批次。不提供撤销、回滚、重试、并发或持久化。

本轮在 JDK 21.0.7 / Maven 3.9.16 的独立干净源码副本中完成 `mvn clean verify` 和原有模块依赖检查，均成功。修改前153项全部通过；修改后 **157项，失败0、错误0、跳过0**，逐项确认原有153项全部保留并通过。新增4项验证入队延迟/FIFO、业务失败后继续及结果、严重错误传播、真实容器代理与借阅规则/通知/审计复用。未修改任何已有生产源码、POM 或既有测试，也未修改扫描功能；本节只补充命令扩展及其实际验证结果，原有历史段落保留原文。
