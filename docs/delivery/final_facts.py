"""Final documentation facts; no framework or business implementation lives here."""

ROLES = {
    "A": ("李翔天", "2024302111430", "IoC Core、注册查找、构造器 DI、循环检测、Context、默认装配、工程组织、最终集成、命令模式"),
    "B": ("霍建杰", "2024302111405", "作用域、生命周期、对象缓存与销毁、组件自动扫描"),
    "C": ("段皓文", "2024302111103", "AOP、JDK 动态代理、日志与耗时、责任链"),
    "D": ("侯芃泽", "2024302111283", "场地登记、Bean 访问统计、综合验收与交付"),
    "E": ("张梓昂", "2024302111189", "图书业务、借期策略、状态、模板方法、观察者、短信适配、业务装配"),
}

MATERIALS = [
    ("A", "A_IoC核心设计说明.md", "已有完整 IoC 技术说明；缺后续集成技术和本人学习体会", "复用计算规则、状态、DI、失败恢复、工厂/外观及历史测试；保留原文件", "补默认装配、最终集成证据、五个命令类与四测试；学习体会为待本人审核草稿"),
    ("B", "B成员开发.md", "已有作用域/生命周期技术说明、个人总结及第9节扫描", "复用第6.7节已确认个人总结与扫描六测试；保留原文件", "补实际图片、当前157项证据；不重写个人体会"),
    ("C", "C成员开发.md", "已有 AOP 进度材料，未形成完整个人技术报告或学习体会", "复用代理、责任链、原异常和 trace 的现有技术事实", "补耗时输出、正常/异常时序、关键方法与测试；新增技术补充和待本人审核体会草稿"),
    ("D", "D_场地与访问统计设计说明.md", "已有完整技术说明和第7节个人总结", "复用场地、统计、19项测试及已确认总结；保留原文件", "以当前默认装配/图书集成/157项校正旧结论，补实际配图与最终ZIP证据"),
    ("E", "E_图书借阅设计说明.md", "已有完整技术说明；缺本人学习体会和最终集成更新", "复用领域规则、五模式、决策、测试和现有执行顺序", "补生产装配/T18/两渠道集成及图片；学习体会为待本人审核草稿"),
]

PATTERN_DETAILS = [
    ("工厂思想", "A", "不同 Bean 需要通用反射创建与递归装配", "DefaultBeanFactory.construct / resolveDependency", "注册元数据→唯一 public 构造器→解析参数→newInstance；core 不写业务类", "将可变业务类型与稳定创建流程分开", "集中校验与错误信息；反射和递归使调试成本高于手工 new", "业务直接 new：小案例简单，但装配重复、依赖变化需逐处改动", "T01/T04/T05/T06/T07"),
    ("策略（作用域）", "B", "singleton 复用与 prototype 新建的计算规则不同", "Scope.get；SingletonScope / PrototypeScope", "相同 creator 由作用域决定是否执行；成功后才缓存 ManagedBean", "避免在创建器中混入两套缓存规则", "创建流程复用且易测；额外接口与 Scope 映射需装配", "Factory 内 switch：类型少时直接，但增加分支耦合", "T02/T03；SingletonScopeTest / PrototypeScopeTest"),
    ("外观", "A", "调用方不应逐个管理注册表、Scope、生命周期和统计组件", "MiniApplicationContext.register / scan / start / getBean / close", "无参入口装配真实组件；状态限制和统一委托集中在 Context", "以稳定公开入口组合内部子系统", "简化业务使用；内部装配调整仍需维护外观", "业务直接操作多个组件：灵活但容易漏清理/漏统计", "MiniApplicationContextTest；DefaultContextAssemblyTest"),
    ("代理", "C", "业务接口需要透明增强且依赖注入必须拿到最终代理", "JdkProxyFactory.createProxyIfNeeded / Handler.invoke", "识别实现方法 @Monitored；Proxy.newProxyInstance；未标记方法直达目标", "让业务实现不依赖增强调度", "横切代码集中；仅支持接口，按实现类取增强 Bean 不兼容", "业务内写日志计时：直接但重复侵入", "T09/T10/T11；LibraryIntegrationTest"),
    ("责任链", "C", "日志外层与计时内层必须固定顺序且异常时都退出", "MethodInvocation.proceed；LoggingInterceptor / TimingInterceptor", "log-enter→timer-start→target→timer-end→log-exit；每次调用独立上下文", "以逐层 proceed 组合两个增强职责", "目标一次、finally 可验证；必须维护链顺序与每次调用状态", "单个大 InvocationHandler：类型更少但职责混合", "T09/T10；JdkProxyFactoryTest；TimingOutputTest"),
    ("装饰器", "D", "观测获取次数不能改变 DI 与作用域/AOP 语义", "MetricsBeanFactory.getBean / measure / getBeanAccessStats", "组合 BeanFactory，两个重载各委托一次；快照 total=success+failed", "外部观测与内部创建分离", "可复用原工厂；装配必须让快照与包装器指向同一实例", "在 DefaultBeanFactory 内计数：简单但易重复统计内部依赖", "T12/T13；MetricsContainerTest"),
    ("策略（借期）", "E", "学生和教师借期不同，固定工作流不应持有身份分支", "BorrowPolicyRouter.loanDays；StudentBorrowPolicy / TeacherBorrowPolicy", "按当前请求身份选择算法，分别返回14/30", "把变化算法与固定借阅步骤隔离", "规则局部化；路由器仍需选择且内部创建无状态策略", "流程内 if/else：小需求直接，增加身份需修改主流程", "BorrowPolicyRouterTest；T15"),
    ("状态", "E", "不同图书状态允许的借还操作不同", "BookState.borrow / returnBook；AvailableState / BorrowedState / MaintenanceState", "AVAILABLE 借出变 BORROWED；BORROWED 归还变 AVAILABLE；其余拒绝", "把状态行为和转换放到状态对象", "拒绝路径清楚；类数量增加、需理解委托", "Book 内枚举 switch：较短但行为易散落", "T15；LibraryBorrowFlowTest"),
    ("模板方法", "E", "定位、计算、状态改变、记录和事件顺序固定，借期算法可替换", "AbstractBorrowWorkflow.borrow(final)；StandardBorrowWorkflow.computeLoanDays", "findBook→computeLoanDays→book.borrow→addRecord→publish；子类覆盖计算步骤", "固定成功副作用次序，只开放必要变点", "防止复制流程漏步骤；继承限制结构且顺序变更需改模板", "各实现复制完整流程：易理解但重复与漂移", "T15/T16；LibraryBorrowFlowTest 验证实际模板流程，覆盖点另经源码核对"),
    ("观察者", "E", "借阅成功后通知和审计是不同关注点", "DefaultBorrowEventPublisher.publish / addListener；NoticeListener / AuditListener", "成功同步发布 BorrowSucceededEvent；NoticeListener 后 AuditListener；拒绝不发布", "工作流只依赖发布接口", "新增监听者无需改流程；监听失败可中断后续，不提供事务/异步", "工作流直接调用通知和审计：简单但强耦合", "T16；BorrowEventTest；命令真实集成测试"),
    ("适配器", "E", "旧短信客户端 boolean pushText 与业务 void send 不同", "SmsNoticeAdapter.send → LegacySmsClient.pushText(String,String)", "组合 final 客户端；保留收件人和内容，false 转 NotificationFailedException", "隔离第三方签名和返回值约定", "业务可切换渠道；多一层类型，失败不回滚借阅", "业务直接依赖旧接口：少一层但传播第三方约定", "T17/T18/L07/L08；SmsNoticeAdapterTest"),
]

B_SUMMARY = "通过这次分工，我体会到“作用域/生命周期”看起来只是几行缓存和回调，真正的难点在边界和失败路径：什么时候不缓存、销毁按什么顺序、失败后如何继续清理并保留原始异常、原始对象和代理对象分别交给谁，这些规则必须在接口契约里先讲清楚，才能和 A/C/D 并行实现并顺利集成。策略模式让 singleton/prototype 的差异被限制在两个小类中，DefaultLifecycleManager 则把反射校验、顺序管理和异常汇总集中在一处，测试写起来也更容易定位问题。"
D_SUMMARY = "本部分将场地业务限制在内存登记和通知，将访问统计限制在工厂组合层。调试中通过区分外部获取与内部递归，避免了统计重复；通过接口获取验证了最终代理仍保持单例身份。后续应能独立说明装饰器与代理的不同目的，以及通知失败时已保存记录不回滚的边界。"

PERSONAL = {
    "A": [
        '设计依据：阶段零公共接口、Bean获取规则、创建时序，以及工厂思想与外观模式；相关历史验证见IoC核心设计说明。',
        "问题与实现：Registry 只存 BeanDefinition；DefaultBeanFactory 先查定义再调用 Scope，唯一 public 构造器递归按类型/Qualifier 解析；creationPath 在 finally 出栈。缺失/歧义/循环/非法构造器不自动注入 null 或创建未注册类型。",
        "Context 保持 NEW/RUNNING/CLOSED，register/start 不预创建目标；无参构造器为每个实例新建两种 Scope、DefaultLifecycleManager、JdkProxyFactory 和同一个 MetricsBeanFactory/快照配对。旧显式构造器保留。",
        "后续五个命令生产类位于 demo-library.command：LibraryCommand、BorrowCommand、ReturnCommand、CommandExecutor、CommandResult。只调用已取得的 LibraryOperations 接口，FIFO 内存队列捕获 RuntimeException 记录失败后继续，Error 原样传播。四项测试同时覆盖懒执行、顺序、失败继续、严重错误及真实代理/通知/统计。",
        '工程与集成：负责需求分析、阶段零工程组织、公共接口和Maven四模块结构，并完成真实组件的容器装配与最终集成。模块协作通过接口契约与回归测试核对。',
        "关键验证：T01/T04—T07；注册表15、工厂25、Context9、默认装配2、命令4项；历史协作测试含替身，真实默认装配、场地/图书和命令集成使用实际组件。图5/6/1/4/13/14分别展示结构、DI、循环和命令。",
    ],
    "B": [
        '设计依据：Scope策略接口、原始目标与对外对象的区分、生命周期回调约定及组件扫描的职责边界。',
        "Scope 策略：SingletonScope 先查、creator 成功后再写 HashMap，避免递归 Bean 创建嵌入 computeIfAbsent；PrototypeScope 每次执行 creator。ManagedBean 区分 target 与 exposedObject；单例复用完整对象对，原型不进入自动销毁队列。",
        "DefaultLifecycleManager 在 initialize 校验当前类声明的 @Init/@Destroy（最多各一、public、无参、void），跳过 bridge/synthetic；成功初始化的单例记录顺序，close 逆序销毁原始目标，失败继续并保留 cause/suppressed；destroySingleton 先移除防重复。",
        "ComponentScanner 仅扫描 file 目录直接 @Component 的具体类；递归子包、按类名排序、默认 singleton 和简单名首字母小写；只登记到同一 Registry，不执行目标初始化。JAR/继承与组合注解不支持。NEW 状态约束由 Context.scan 执行。",
        "测试证据：SingletonScope7、PrototypeScope4、LifecycleManager21、真实 Singleton3、Prototype2、Lifecycle3，合计40；扫描6项，B合计46。覆盖递归缓存写入、失败不缓存、回调非法签名、逆序与销毁异常、懒扫描、代理和名称冲突。图7/3/15。",
        '个人总结：' + B_SUMMARY,
        '问题与处理：测试夹具的可见性曾导致反射不可访问，将夹具声明为public后完成验证。开发中使用Claude Code辅助梳理接口、实现及测试。',
    ],
    "C": [
        '设计依据：JDK接口代理、实现方法上的Monitored标记、每次调用的独立上下文、固定五步trace及业务异常传播约定。',
        "JdkProxyFactory 查实现方法上的 @Monitored，使用业务接口创建 JDK 代理；每次调用独立 MethodInvocation，未增强方法直接调用目标；反射 InvocationTargetException 解包，正常返回值和业务 RuntimeException 原样传播。",
        "责任链固定日志外层、计时内层。正常和异常均在 finally 经过 timer-end、log-exit；目标只执行一次，trace 保留 log-enter/timer-start/target/timer-end/log-exit 五标签。",
        "TimingInterceptor 复用 elapsedNanos 输出纳秒，不插入 trace；输出失败被隔离，不替换业务结果。计时值是当次观测数据，不能作为性能基准或跨机器结论。",
        "验证：JdkProxyFactoryTest6项验证顺序、原异常、无接口配置失败、重复调用及注入代理；TimingOutputTest 两个参数化方法各2项，共4项，验证正常/异常输出与输出失败隔离。真实场地、图书、扫描和命令测试同时验证接口协作。图6/2。",
        "设计收益与代价：代理隔离业务与横切关注点，责任链使退出路径可验证；限制是仅接口代理、无类代理/复杂切点/自调用增强。",
    ],
    "D": [
        '设计依据：场地登记的保存、回执与通知流程，以及外部Bean获取的统计边界；相关19项测试分别验证业务与装饰器协作。',
        'VenueApplication注册VenueStore、CampusNoticeSender、EmailNoticeSender、VenueService，@Qualifier(emailNotice)消除双候选；VenueService.reserve依次保存、拼回执、通知、返回，接口取得单例最终代理。通知失败不回滚已保存记录，当前版本不包含场地冲突检查及事务管理。',
        "MetricsBeanFactory 组合 BeanFactory，两个获取重载各委托一次；成功/RuntimeException/Error 分别计数，快照不可变。内部递归走默认工厂，业务方法调用和失败不算再次获取；无参装配快照和装饰器是同一实例。",
        "关键断言：两成功一失败为3/2/1；三级依赖只计一次；NEW/CLOSED 获取失败计入统计；同一最终代理身份保持；场地固定回执、登记数、收件人与内容、五步 trace。4+6+5+4=19项。图6/8复用装饰关系与业务协作。",
        '个人总结：' + D_SUMMARY,
        '验收与交付：完成需求到代码、测试方法及关键断言的映射，组织源码包独立解压构建、模块依赖检查和两套业务验证。最终测试数量以完整回归测试结果为准。开发与文档整理使用Codex辅助。',
    ],
    "E": [
        '设计依据：学生与教师的借期规则、图书三状态、固定借阅流程、成功事件通知及短信接口适配需求。',
        "LibraryService 实现 LibraryOperations；borrow 委托 AbstractBorrowWorkflow，returnBook 委托 Book 状态。策略返回学生14/教师30，三状态对象决定借还；拒绝不追加记录或发布成功事件。",
        '实际模板顺序为findBook→computeLoanDays→book.borrow（状态判断与转换）→addRecord→publish，与任务书先判断状态、再计算借期的文字顺序不同。有效身份下的状态拒绝仍发生在记录和事件之前；身份与状态同时非法时，异常优先级可能不同。',
        "成功同步发布事件，NoticeListener 后 AuditListener；短信适配器组合 final LegacySmsClient，pushText false 转可识别异常。通知异常不回滚已更新状态与记录，且可能阻止后续监听器。",
        "生产装配 registerEmailBeans/registerSmsBeans 以同一 libraryNotice 名称选择渠道；wireListeners 显式挂接监听器。真实容器 LibraryIntegrationTest 两项分别验证14天邮件与30天短信、五步 AOP、状态、次数/号码/内容。命令测试进一步验证代理复用与失败后记录/通知/审计不增加。",
        '策略对象在路由器内部创建，AuditListener在业务装配中创建，部分领域对象由业务模块自行管理。图9/10/11/12展示类型协作、状态、通知与适配。',
    ],
}
