# D 成员场地与访问统计设计说明

日期：2026-12-11。开发分支：`feature/venue-metrics`。依据原始任务书、最新版分工和阶段零接口规范。

## 1. 实现范围与当前结论

D 已实现场地登记、内存存储、模拟校园通知和邮件通知、公开 API 业务装配，以及 core 中的 BeanFactory 访问统计装饰器。新增 19 项自动化测试；截至 2026-12-16 全组实际执行 147 项（含 B 新增的 `ComponentScanTest` 6 项），失败、错误、跳过均为 0。该数量包含其他成员已有测试，不等于所有验收条目均已闭环。

场地与统计集成测试使用真实的 MiniApplicationContext、DefaultBeanFactory、SingletonScope、PrototypeScope、DefaultLifecycleManager、JdkProxyFactory 和 MetricsBeanFactory。框架测试替身不参与本轮场地集成。失败通知用例仅替换业务通知渠道。

无参容器默认装配仍由 A 接入；E 的图书 app 装配及 T18/L06、L07 的真实容器验证尚未出现。D 的验收汇总不代替 A/E 修改所属生产代码或个人总结。

## 2. 场地问题与计算模型

登记人员输入活动编号、场地名和负责人。系统保留一条登记记录，并向负责人发送与返回值完全一致的回执。数据仅在当前进程内存中保存，不实现审批、占用冲突、数据库、前端或真实邮件。

设活动编号为 a、场地名为 r、负责人为 l：记录为 `a + ":" + r`，回执为 `"场地已登记:" + 记录`。每次登记追加一条记录；`getRegisteredCount()` 返回存储中的记录数量。字符串不去除空格，例如“教学楼 201”中的空格会原样保留。

固定执行顺序：保存记录 → 生成回执 → send(l, 回执) → 返回同一回执。`savesBeforeSendingAndReturnsTheVerySameReceiptThatWasSent` 在通知发生时检查记录已存在，并核对发送与返回的同一字符串引用。通知失败时异常向上传播，已保存记录不回滚；任务范围不含事务。

V01 输入 `A-801`、`教学楼 201`、`小林`：记录为 `A-801:教学楼 201`；回执为 `场地已登记:A-801:教学楼 201`；收件人为小林，邮件一次，校园通知零次，登记数量为 1。

## 3. 场地结构与装配清单

包根为 `edu.course.demo.venue`。下面 FQCN 均为该包根加表中类型路径。所有条目作用域为 SINGLETON。

| 注册名 | 类型 | 唯一 public 构造器 | 职责 |
| --- | --- | --- | --- |
| venueStore | store.VenueStore | () | 按顺序保留记录，返回只读副本 |
| campusNotice | notice.CampusNoticeSender | () | 模拟校园通知，记录收件人、内容和次数 |
| emailNotice | notice.EmailNoticeSender | () | 模拟邮件，记录收件人、内容和次数 |
| venueService | service.VenueService | (VenueStore, @Qualifier("emailNotice") NoticeSender) | 登记、发送回执、查询数量 |

`notice.SentNotice` 是普通不可变业务记录，不注册为 Bean。`app.VenueApplication.registerBeans(context)` 只显式注册定义；`run(context)` 在一个 NEW 容器中注册、启动、获取 VenueOperations 并执行 V01。调用者负责关闭容器。

两个通知候选同时存在，未限定按 NoticeSender 获取会报歧义；VenueService 通过构造器 Qualifier 精确选择邮件。`reserve` 的实现方法标记 Monitored，调用者通过 VenueOperations 获取最终 JDK 代理。`getRegisteredCount` 未标记，不产生增强轨迹。

场地生产代码只引用 core 的公开 API 和注解；未导入 core.internal 或图书模块。当前可执行 VenueDemo 位于测试模块，由测试入口组装真实框架组件，不是生产替身或重复容器。

## 4. 访问统计与装饰器模式

问题是保留 Bean 获取语义的同时统计应用显式请求。`MetricsBeanFactory implements BeanFactory`，构造器为 `(BeanFactory delegate)`，使用组合转发两个 getBean 重载，不继承 DefaultBeanFactory，也不实现 DI、缓存或代理。

每次重载调用只包装一次 delegate 对应方法。正常返回增加 successfulRequests；RuntimeException 或 Error 增加 failedRequests 后原样重抛。返回值保持原引用。查询快照时计算 `totalRequests = successfulRequests + failedRequests`；计数表示已经完成的请求，单线程同步获取返回或抛出后即可核对。

`getBeanAccessStats()` 每次返回不可变 BeanAccessStats record，读取快照不计数，旧快照不会随后续请求变化。不同装饰器实例独立计数，不要求多线程统计。

| 操作 | 计数规则 |
| --- | --- |
| 外部 getBean(String) / getBean(Class) | 每次恰好一次，按最终获取结果计成功或失败 |
| 未启动、关闭后外部获取 | 各计一次失败，保留 INVALID_STATE |
| 递归构造器依赖解析 | 同一个原始 DefaultBeanFactory 递归，不经过装饰器 |
| register/start/close/读取快照 | 不计数 |
| 已获取服务的业务方法调用 | 不计数，业务异常不是 Bean 获取失败 |

接入链路为 Context → MetricsBeanFactory → 原始 DefaultBeanFactory → Scope/DI/生命周期/代理。Context 的 metricsDecorator 必须包装它提供的原始工厂，statsSnapshot 必须读取同一装饰器实例。现有 `MetricsTestSupport.newContext(trace)` 给出了真实组件接入证据；默认构造入口由 A 维护。

替代方案是在 DefaultBeanFactory 的 getBean 内直接增加统计；这会把递归 DI 误算为应用请求，也混合创建和观测职责。装饰器使统计变化局限在组合层，代价是装配时必须保证外部经过包装、内部绕过包装。

## 5. 测试与证据

测试包根为 `edu.course.minispring.tests`，生产代码没有 JUnit 依赖。

| 类 | 方法数 | 主要覆盖 |
| --- | --- | --- |
| business.venue.VenueServiceTest | 4 | V01 字符串与接收者；先保存后通知；多次登记；存储和通知只读副本 |
| framework.metrics.MetricsBeanFactoryTest | 6 | T12 的 3/2/1；重载精确委托；异常和 Error 原样重抛；快照；独立计数；空委托拒绝 |
| framework.metrics.MetricsContainerTest | 5 | T12 真实容器；T13 三级递归与代理/作用域；非法状态计数；非获取操作零计数；具体类代理类型错误 |
| integration.venue.VenueApplicationTest | 4 | T14/V01/V02；双候选限定邮件；同一最终单例代理；接口注入；业务失败与统计边界 |

T13 一次外部获取 Client，内部创建 Worker、Leaf，快照仅为 1/1/0；再获取同一 Client 返回原单例，外部两次获取 prototype Work 得到不同代理。业务调用的五步轨迹正确，调用本身不增加获取数。

T14/V02 两次外部获取 VenueOperations 为同一最终代理；两次 reserve 各保存和通知一次。正常与业务失败轨迹均为 `log-enter → timer-start → target → timer-end → log-exit`。

环境为 Temurin JDK 21.0.12.1、Maven 3.9.16，JUnit/Surefire 版本由父 POM 固定。完整命令为 `mvn clean verify`。本机默认 Maven 仓库不可写且 Central TLS 握手失败，本轮实际使用临时设置和已有缓存运行：

```powershell
mvn -B -ntp -s .verification/maven-settings.xml '-Dmaven.repo.local=C:/Users/pengt/.m2/repository' clean verify
```

临时镜像与本机仓库路径仅用于本机验证，不写入 POM，不进入源码 ZIP。JUnit 实际结果和完整条目映射见 `交付验收证据.json`。源代码 ZIP 独立解压后的验证结果写入最终 DOCX 和交付目录的验证记录。

## 6. 演示与测试命令

构建后，在项目根目录执行 Windows PowerShell 命令：

```powershell
java '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' -cp 'minispring-core/target/classes;demo-venue/target/classes;minispring-tests/target/test-classes' edu.course.minispring.tests.integration.venue.VenueDemo
```

预期回执为 `场地已登记:A-801:教学楼 201`，数量为 1，AOP 为五步轨迹，快照为 total=2/success=2/failed=0。演示为了打印登记数量另做一次服务获取，因此是 2 次外部请求。

只运行 D 测试时，可在根目录执行：

```powershell
mvn -pl minispring-tests -am '-Dtest=VenueServiceTest,MetricsBeanFactoryTest,MetricsContainerTest,VenueApplicationTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```

该参数仅允许没有匹配测试的依赖模块继续构建；交付前仍完整执行 clean verify，不以选择性测试替代全量验收。

## 7. AI 辅助开发与个人总结草稿

使用 Codex 阅读任务与代码、实现 D 的组件、编写断言并执行 Maven。代表性判断是复用现有不可变快照、保持内部 DI 绕过装饰器、把“获取失败”与“业务调用失败”分开，以及在测试模块使用真实 A/B/C 组件组装入口。核对方式包括错误对象身份、代理对象身份、字符串、通知记录、统计快照和实际 Surefire XML。

以下为 D 个人总结草稿，须由本人核对后确认：本部分将场地业务限制在内存登记和通知，将访问统计限制在工厂组合层。调试中通过区分外部获取与内部递归，避免了统计重复；通过接口获取验证了最终代理仍保持单例身份。后续应能独立说明装饰器与代理的不同目的，以及通知失败时已保存记录不回滚的边界。本人实际体会、人工检查情况和最终贡献率待本人补充，不代填其余成员的个人总结。
