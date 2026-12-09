# MiniSpring 综合大作业

当前为**阶段零：公共工程骨架与接口设计**。已提供四模块 Maven 工程和跨成员契约；尚无具体容器、作用域策略、生命周期执行器、代理、统计装饰器或业务实现。现阶段构建成功只说明契约能编译、骨架检查通过，不能代表 T01—T18 功能验收通过。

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

当前只运行 `minispring-tests` 中的 6 项骨架检查：2 项注解契约检查和 4 项直接模块依赖检查。其余模块没有测试，测试模块启用 `failIfNoTests=true`，不会把“测试一个也没发现”当作成功。`*Test`、`*Tests`、`Test*`、`*TestCase` 和 `*IT` 类名均纳入 Surefire，在 `test` 阶段运行；不要另加只运行部分功能的默认 profile。

可选：用 PowerShell 7 在系统临时目录创建独立源码副本，再执行完整构建和依赖树检查。脚本不需要 Git 提交，也不复制 `.git` 或 `target`，不删除现有目录。

```powershell
pwsh -NoProfile -File ./scripts/verify-clean.ps1
# 其他机器可显式选择本机临时目录：
# pwsh -NoProfile -File ./scripts/verify-clean.ps1 -OutputRoot D:/temp
```

默认输出位于 `[System.IO.Path]::GetTempPath()` 返回目录下的 `minispring-stage0-<时间>-<随机后缀>/`，不依赖固定盘符；可通过 `-OutputRoot` 自定义。输出包含源码 SHA-256 清单、环境、完整日志、依赖树和 JUnit XML，脚本按本次实际发现的 Surefire 报告汇总测试数量。实际结果见 [阶段零构建记录](docs/阶段零构建记录.md)。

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
│   └── 阶段零构建记录.md
├── minispring-core/
│   ├── pom.xml
│   └── src/main/java/edu/course/minispring/
│       ├── api/                        # Context/Factory、ScopeType、统计快照
│       ├── annotation/                 # Qualifier、Init、Destroy、Monitored
│       ├── exception/                  # 框架异常和稳定错误码
│       └── internal/                   # beans、context、scope、lifecycle、aop 契约
├── demo-venue/
│   ├── pom.xml
│   └── src/main/java/edu/course/demo/venue/{api,notice}/
├── demo-library/
│   ├── pom.xml
│   └── src/main/java/edu/course/demo/library/{api,domain,event,notice}/
├── minispring-tests/
│   ├── pom.xml
│   └── src/test/java/edu/course/minispring/tests/scaffold/
│       ├── ModuleDependencyBoundaryTest.java
│       └── RuntimeAnnotationContractTest.java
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
| B | 两种作用域、生命周期、目标与代理记录、缓存及销毁 |
| C | JDK 代理、日志/计时拦截器与责任链 |
| D | 完整场地登记 demo、访问统计装饰器与快照；综合验收、测试证据汇总、DOCX 和打包 |
| E | 完整图书借阅 demo，含领域/策略/状态/模板流程、事件/通知/短信、装配及全部图书测试 |

具体签名、类所有权、失败清理和修改规则见 [接口规范](docs/接口规范_阶段零.md)；最终测试责任见 [需求核对与测试计划](docs/需求核对与测试计划.md)。A 负责 T01/T04—T07 及补充异常，B 负责 T02/T03/T08，C 负责 T09—T11，D 负责 T12—T14、V01—V02，E 负责 T15—T18、L01—L08。D 的验收汇总不替代各人的开发、测试和文档责任。

## 当前限制与后续演示

- `ApplicationContext` 是公共接口；计划中的 `context.MiniApplicationContext` 具体类尚未创建，不能按任务书示例实例化容器。
- 两个 demo 目前只有契约，**没有 main 入口或可运行的业务情境**，现阶段不提供虚构的业务启动命令。D 实现场地入口、E 完成图书装配后，分别提供实际验证的演示命令，由 A 更新 README。
- T01—T18、补充异常测试、V01—V02、L01—L08 均尚未实现/运行；现有骨架测试不计入这些编号。
- 暂不做选做扫描或命令队列；未来扫描只向同一注册表登记定义，复用既有创建、DI、生命周期和 AOP 流程。
- 不做任务书范围之外的注入、容器扩展、类代理、事务、网络、持久化、前端、并发或额外业务。
- 最终仍须按原始任务书交付 DOCX 与源码 ZIP；本阶段 Markdown 不替代最终设计报告，也未生成最终提交包。

## 参考

构建配置核对了 [Maven 多模块说明](https://maven.apache.org/guides/mini/guide-multiple-modules.html) 和 [Surefire 的 JUnit Platform 说明](https://maven.apache.org/surefire/maven-surefire-plugin/examples/junit-platform.html)。项目功能、分工和验收以本地原始任务书及修订分工为准。
