# E 成员设计说明：完整图书借阅系统

版本：2026-12-11｜作者：E（图书业务唯一负责人）｜模块：`demo-library`

本文是 E 的设计素材，供 D 汇总进最终 DOCX。所有权见 [最新版五人分工](MiniSpring_分工.md)，业务契约见 [接口规范](接口规范_阶段零.md)。

---

## 1. 需求与实现范围

E 独立负责**完整图书借阅系统**（`demo-library` 模块全部业务 Java），包括领域模型、业务主流程、事件与通知、第三方短信适配和容器装配。不修改 core、不依赖场地模块、不访问 `core.internal`。

**范围内**：图书领域模型、借期策略（学生/教师）、图书状态机（可借/已借出/维修）、借阅模板流程、成功事件与通知/审计监听、邮件与短信两套通知渠道、短信适配器、容器装配清单与图书全部测试。

**范围外**（不实现）：罚款、预约、库存调拨、日期计算、数据库、前端、真实邮件/短信/网络、异步消息、通知失败回滚。

---

## 2. 问题模型

图书借阅的核心问题：**不同身份的借阅者有不同的借期，图书在不同状态下对借阅/归还操作有不同约束，成功借阅需要通知用户并留下审计记录，而通知渠道需要可替换**。

| 领域概念 | 类型 | 说明 |
| --- | --- | --- |
| `Book` | 实体（可变状态） | 图书，持有 id、书名与当前 `BookState` |
| `BorrowerType` | 枚举 | 借阅身份：`STUDENT` / `TEACHER` |
| `BorrowRequest` | 值对象（record） | 借阅请求：借阅者、身份、图书 id |
| `BorrowRecord` | 值对象（record） | 成功借阅记录：借阅者、图书 id、借期 |
| `BookState` | 抽象状态 | 图书状态，决定借阅/归还是否允许及如何转移 |
| `BorrowSucceededEvent` | 事件（record） | 成功借阅事件，携带 `BorrowRecord` |

概念关系：`BorrowRequest` →（借期策略选择）→ 借期天数 →（图书状态判断+转移）→ `BorrowRecord` →（追加记录 + 发布成功事件）→ 通知监听器 + 审计监听器。

---

## 3. 计算模型

### 3.1 借期规则

借期由**策略模式**按请求身份动态选择：

| 身份 | 借期 |
| --- | --- |
| `STUDENT` | 14 天 |
| `TEACHER` | 30 天 |

对应测试：`BorrowPolicyRouterTest`（直接单测）、`LibraryBorrowFlowTest`（借阅全链路）。

### 3.2 状态转换表

图书状态与操作的关系（`BorrowRejectedException` 表示拒绝，拒绝时**状态、记录、事件三者均不变**）：

| 当前状态 | 操作 | 结果 | 副作用 |
| --- | --- | --- | --- |
| `AVAILABLE` | 借阅 | 成功，转 `BORROWED`，返回记录 | 追加记录 + 发布一次 `BorrowSucceededEvent` |
| `AVAILABLE` | 归还 | 拒绝 | 无 |
| `BORROWED` | 借阅 | 拒绝（重复借阅） | 无 |
| `BORROWED` | 归还 | 成功，转 `AVAILABLE` | 无 |
| `MAINTENANCE` | 借阅 | 拒绝 | 无 |
| `MAINTENANCE` | 归还 | 拒绝 | 无 |

### 3.3 不变式

1. 只有 `AVAILABLE` 可借，只有 `BORROWED` 可还。
2. 拒绝发生在**任何副作用之前**：状态未变、未追加记录、未发布事件。
3. 成功借阅恰好发布一次 `BorrowSucceededEvent`，通知监听器与审计监听器各收到一次。

---

## 4. 执行与结构说明

### 4.1 借阅主链路（模板方法 + 状态 + 策略）

```
LibraryService.borrow(request)
  └─ StandardBorrowWorkflow.borrow(request)          // 模板方法（final，固定流程）
       ├─ 1. store.findBook(request.bookId())        // 固定步骤：定位图书
       ├─ 2. computeLoanDays(request)                // 可变步骤：策略路由（学生14/教师30）
       ├─ 3. book.borrow(request, loanDays)          // 状态转移：AVAILABLE→BORROWED 并产出记录
       ├─ 4. store.addRecord(record)                 // 固定步骤：追加成功记录
       └─ 5. publisher.publish(event)                // 固定步骤：同步发布成功事件
             ├─ NoticeListener.onBorrowSucceeded     // 通知用户（邮件或短信）
             └─ AuditListener.onBorrowSucceeded      // 审计记录
```

步骤 1–2 任一处拒绝（图书不存在、身份不支持），或步骤 3 状态拒绝（重复借/维修中），都会抛出 `BorrowRejectedException`，**步骤 4、5 不会执行**。

### 4.2 归还链路

```
LibraryService.returnBook(bookId)
  └─ store.findBook(bookId).returnBook()
       └─ 当前状态对象处理：BORROWED→AVAILABLE；其他状态拒绝
```

### 4.3 包结构

```text
edu.course.demo.library
├── api/          LibraryOperations          （业务边界接口，阶段零契约）
├── domain/       Book、BorrowRequest、BorrowRecord、BorrowerType
├── state/        BookState、AvailableState、BorrowedState、MaintenanceState
├── policy/       BorrowPolicy、StudentBorrowPolicy、TeacherBorrowPolicy、BorrowPolicyRouter
├── workflow/     AbstractBorrowWorkflow、StandardBorrowWorkflow
├── store/        LibraryStore
├── service/      LibraryService
├── event/        DefaultBorrowEventPublisher、NoticeListener、AuditListener
├── notice/       NoticeSender、EmailNoticeSender、SentNotice
├── sms/          LegacySmsClient、SmsNoticeAdapter
└── exception/    BorrowRejectedException、NotificationFailedException
```

---

## 5. 五处业务设计模式

### 5.1 策略（Strategy）—— 借期规则

- **问题**：学生与教师的借期不同，且需按每次请求身份动态决定，不能写死。
- **代码位置**：`policy/BorrowPolicy`（策略接口）、`policy/StudentBorrowPolicy`（14 天）、`policy/TeacherBorrowPolicy`（30 天）、`policy/BorrowPolicyRouter`（上下文，按 `BorrowerType` 选择）。
- **可观察执行过程**：`BorrowPolicyRouter.loanDays(request)` 依据 `request.borrowerType()` 选择策略并返回借期；学生请求返回 14、教师请求返回 30（`BorrowPolicyRouterTest`）。
- **设计原因**：把"借期算法"从借阅流程中隔离，新增身份只需加策略并登记，不改流程。
- **替代方案**：在流程里 `if (student) 14 else 30` 分支；简单但扩展身份时要改流程。
- **收益**：算法可替换、职责单一；**代价**：多一个路由上下文类。

### 5.2 状态（State）—— 图书状态机

- **问题**：图书在可借/已借出/维修下，借阅与归还的允许性不同，若用枚举+switch 会让操作逻辑散落。
- **代码位置**：`state/BookState`（抽象，持有 `Book` 引用）、`state/AvailableState`、`state/BorrowedState`、`state/MaintenanceState`。
- **可观察执行过程**：`Book` 把 `borrow`/`returnBook` 委托给当前状态对象；`AvailableState.borrow` 转移为 `BorrowedState` 并产出记录，`BorrowedState.returnBook` 转移回 `AvailableState`，其余组合抛 `BorrowRejectedException`。
- **设计原因**：状态相关行为内聚在状态对象里，转移显式由状态对象调用 `book.changeState(...)`，**不是枚举+switch 冒充**。
- **替代方案**：`Book` 内用 `switch(state)` 分支；随状态增多会越来越难维护。
- **收益**：新增状态=新增一个类，操作限制一目了然；**代价**：类数量增加。

### 5.3 模板方法（Template Method）—— 借阅流程

- **问题**：借阅流程骨架固定（定位图书→算借期→状态转移→记记录→发事件），但"算借期"这一步可变。
- **代码位置**：`workflow/AbstractBorrowWorkflow`（`borrow()` 为 `final` 模板方法，`computeLoanDays()` 为抽象钩子）、`workflow/StandardBorrowWorkflow`（覆盖 `computeLoanDays` 委托给策略路由）。
- **可观察执行过程**：子类只覆盖借期计算，其余步骤复用父类固定流程；拒绝发生在固定流程前段时，后段（记记录、发事件）不执行。
- **设计原因**：固定流程与可变步骤分离，保证所有借阅都走同一套先后顺序和失败语义。
- **替代方案**：每个子类各自实现完整 `borrow`，会重复固定逻辑。
- **收益**：流程一致性、复用固定步骤；**代价**：抽象层次多一层。

### 5.4 观察者（Observer）—— 成功事件通知

- **问题**：成功借阅后需要"通知用户"和"审计留痕"两件事，且与借阅主流程解耦。
- **代码位置**：`event/BorrowEventPublisher`（主题接口）、`event/DefaultBorrowEventPublisher`（内存同步发布）、`event/NoticeListener`、`event/AuditListener`（两个观察者）。
- **可观察执行过程**：装配时 `addListener` 两个监听器；`borrow` 成功后 `publish` 同步调用它们，各收到一次（`BorrowEventTest`）；失败不 `publish`，两个监听器都不触发。
- **设计原因**：通知/审计可独立增删，不侵入借阅流程；不新增框架级事件总线。
- **替代方案**：在流程里直接调用通知和审计方法；耦合高、难扩展。
- **收益**：解耦、易扩展监听者；**代价**：同步顺序执行，一个监听器异常会影响后续（本业务内可接受）。

### 5.5 适配器（Adapter）—— 第三方短信

- **问题**：第三方 `LegacySmsClient` 是 `final` 类、签名为 `pushText(String phone, String text)` 返回 `boolean`，与业务 `NoticeSender.send(String, String)` 不一致，且 `false` 需映射为业务失败。
- **代码位置**：`sms/LegacySmsClient`（final，签名不变）、`sms/SmsNoticeAdapter implements NoticeSender`（组合客户端）。
- **可观察执行过程**：`send` 内部 `pushText(recipient, message)`；返回 `false` 时抛 `NotificationFailedException`（`SmsNoticeAdapterTest`）。
- **设计原因**：第三方类不可改（final），用组合+适配把它的语义收敛到业务接口；不能继承 final 类，故组合。
- **替代方案**：改第三方签名或继承——均不可行（final、签名锁定）。
- **收益**：隔离第三方变化，业务只用 `NoticeSender`；**代价**：多一层转发。

---

## 6. 通知渠道替换证据

邮件、短信两套配置共用**同一个限定 Bean 名 `libraryNotice`**，`NoticeListener` 构造器用 `@Qualifier("libraryNotice") NoticeSender` 注入，因此切换渠道**不改 `NoticeListener` 与 `AbstractBorrowWorkflow` 主体**。

- 邮件渠道：注册 `EmailNoticeSender` 为 `libraryNotice`。
- 短信渠道：注册 `LegacySmsClient`（`smsClient`）与 `SmsNoticeAdapter`（`libraryNotice`）。

单测证据：`BorrowEventTest`（邮件）与 `SmsNoticeAdapterTest.smsChannelSendsOnceWithCorrectRecipientAndMessage`（短信）均走同一套 `LibraryService` + `NoticeListener`，仅换 `NoticeSender` 实现，收件人/消息内容/次数断言一致。

---

## 7. 业务层设计决策

> **决策一（关键）**：借阅拒绝发生在**任何副作用之前**。模板方法把状态转移、追加记录、发布事件排在"定位图书 + 计算借期"之后，且任一状态拒绝都会在副作用前抛出异常。这保证"拒绝时状态/记录/事件均不变"的不变式由结构而非约定来保证。

> **决策二**：通知失败**不触发借阅回滚**。任务书明确不要求短信失败引起回滚，因此 `NoticeListener` 抛出的 `NotificationFailedException` 原样向上传播，但借阅状态与记录已提交，保持语义简单。

> **决策三**：用统一限定名 `libraryNotice` 实现渠道可替换。渠道实现类的差异被限定名屏蔽，监听器与流程代码零改动。

---

## 8. 容器装配与注册清单（待 A/B/C/D 容器合入后落地）

> 说明：`MiniApplicationContext` 当前未实现，本清单与代码片段为**装配计划**，未编译进 `app/`；待容器合入 `develop` 后据此落地 `app/LibraryApp` 与 `tests.integration.library` 的 T18。

### 8.1 注册表

| 注册名 | 具体类（FQCN） | public 构造签名 | 参数注入方式 | 作用域 |
| --- | --- | --- | --- | --- |
| `libraryStore` | `edu.course.demo.library.store.LibraryStore` | `()` | — | SINGLETON |
| `borrowPolicyRouter` | `edu.course.demo.library.policy.BorrowPolicyRouter` | `()` | — | SINGLETON |
| `borrowEventPublisher` | `edu.course.demo.library.event.DefaultBorrowEventPublisher` | `()` | — | SINGLETON |
| `borrowWorkflow` | `edu.course.demo.library.workflow.StandardBorrowWorkflow` | `(LibraryStore, BorrowEventPublisher, BorrowPolicyRouter)` | 按类型 | SINGLETON |
| `libraryNotice`（邮件） | `edu.course.demo.library.notice.EmailNoticeSender` | `()` | — | SINGLETON |
| `smsClient`（仅短信） | `edu.course.demo.library.sms.LegacySmsClient` | `()` | — | SINGLETON |
| `libraryNotice`（短信） | `edu.course.demo.library.sms.SmsNoticeAdapter` | `(LegacySmsClient)` | 按类型 | SINGLETON |
| `noticeListener` | `edu.course.demo.library.event.NoticeListener` | `(NoticeSender)` | `@Qualifier("libraryNotice")` | SINGLETON |
| `libraryService` | `edu.course.demo.library.service.LibraryService` | `(AbstractBorrowWorkflow, LibraryStore)` | 按类型 | SINGLETON |

`AuditListener` 无依赖，装配时直接 `new AuditListener()`（普通协作对象，不注册为 Bean）。

### 8.2 装配代码片段（邮件渠道，待落地）

```java
MiniApplicationContext ctx = new MiniApplicationContext();
ctx.register("libraryStore", LibraryStore.class, ScopeType.SINGLETON);
ctx.register("borrowPolicyRouter", BorrowPolicyRouter.class, ScopeType.SINGLETON);
ctx.register("borrowEventPublisher", DefaultBorrowEventPublisher.class, ScopeType.SINGLETON);
ctx.register("borrowWorkflow", StandardBorrowWorkflow.class, ScopeType.SINGLETON);
ctx.register("libraryNotice", EmailNoticeSender.class, ScopeType.SINGLETON); // 短信换 SmsNoticeAdapter
ctx.register("noticeListener", NoticeListener.class, ScopeType.SINGLETON);
ctx.register("libraryService", LibraryService.class, ScopeType.SINGLETON);
ctx.start();

DefaultBorrowEventPublisher publisher = ctx.getBean(DefaultBorrowEventPublisher.class);
publisher.addListener(ctx.getBean(NoticeListener.class));
publisher.addListener(new AuditListener());

LibraryOperations ops = ctx.getBean(LibraryOperations.class);
BorrowRecord record = ops.borrow(new BorrowRequest("S-1", BorrowerType.STUDENT, "B-001"));
```

短信渠道额外两行：`ctx.register("smsClient", LegacySmsClient.class, ...)`、`ctx.register("libraryNotice", SmsNoticeAdapter.class, ...)`。

---

## 9. 测试覆盖映射

| 编号 | 场景 | 测试类（方法） | 状态 |
| --- | --- | --- | --- |
| T15 | 借期/状态/拒绝不变式/归还后再借 | `LibraryBorrowFlowTest`（10 个方法） | ✅ 已通过 |
| T16 | 通知+审计各一次、失败不触发 | `BorrowEventTest`（3 个方法） | ✅ 已通过 |
| T17 | 短信委托/true/false/渠道切换 | `SmsNoticeAdapterTest`（3 个方法） | ✅ 已通过 |
| T18 | 真实容器装配 + AOP | `tests.integration.library`（待容器） | ⏳ 待容器 |
| L01–L05 | 学生/教师/重复借/维修/归还再借 | `LibraryBorrowFlowTest` | ✅ |
| L06 | 容器获取 LibraryOperations 增强 | 待容器 | ⏳ |
| L07–L08 | 切短信 pushText 一次、false 异常 | `SmsNoticeAdapterTest` | ✅ |

另有策略路由直接单测 `BorrowPolicyRouterTest`（3 个方法）。当前业务测试共 21 个，全部通过（`mvn test`，JDK 21）。

---

## 10. 已知限制

1. `app/` 装配入口与 T18/L06 依赖 `MiniApplicationContext`（A 未合入），暂未落地。
2. 通知监听器为同步顺序调用：`NoticeListener` 先于 `AuditListener`，短信失败会中断后续监听器（本业务未要求通知失败容错）。
3. 不校验 `BorrowRequest` 各字段 null（除路由器已防御 null 身份）；`bookId` 为 null 时按"图书不存在"处理。
