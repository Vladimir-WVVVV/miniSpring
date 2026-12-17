"""D-owned evidence and delivery tooling. Run with Python 3.10+ from any directory."""
from __future__ import annotations

import argparse
import copy
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import re
import shutil
import subprocess
import sys
from datetime import datetime, timezone, timedelta
import xml.etree.ElementTree as ET
import zipfile

sys.dont_write_bytecode = True
ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / ".verification/python"))
ZONE = timezone(timedelta(hours=8))
TEST_PREFIX = "edu.course.minispring.tests."

# A requirement can have several execution witnesses; a witness is not a new test.
ROWS = [('T01', 'A', '通过', '名称与接口获取', ['framework.ioc.DefaultBeanFactoryTest#T01_nameAndInterfaceLookupReturnTheExposedBean', 'integration.venue.VenueApplicationTest#t14V02BothLookupFormsReturnTheSameFinalProxyAndEachCallExecutesOnce']), ('T02', 'B', '通过', '单例最终代理身份与初始化一次', ['framework.scope.SingletonContainerTest#t02SingletonIsBuiltAndInitializedOnceAndReturnsTheSameProxy']), ('T03', 'B', '通过', '每次请求新原型并初始化', ['framework.scope.PrototypeContainerTest#t03EveryRequestBuildsAndInitializesANewPrototype']), ('T04', 'A', '通过', '构造器 DI 与作用域', ['framework.ioc.DefaultBeanFactoryTest#T04_constructorDependencyUsesTheScopeProvidedReference', 'framework.metrics.MetricsContainerTest#t13RecursiveDependenciesAndMethodCallsDoNotCountAndScopesKeepTheirSemantics']), ('T05', 'A', '通过', '无限定多候选歧义', ['framework.ioc.DefaultBeanFactoryTest#T05_ambiguousLookupAndUnqualifiedInjectionFailBeforeCreation']), ('T06', 'A', '通过', '限定名成功、缺失和类型错误', ['framework.ioc.DefaultBeanFactoryTest#T06_qualifierSelectsTheExactRegisteredCandidate', 'framework.ioc.DefaultBeanFactoryTest#T06_qualifierWithMissingNameIsNotSilentlyReplacedByType', 'framework.ioc.DefaultBeanFactoryTest#T06_qualifierWithIncompatibleRegisteredClassFailsBeforeCreatingIt']), ('T07', 'A', '通过', '循环路径与失败后恢复', ['framework.ioc.DefaultBeanFactoryTest#T07_indirectCycleIncludesFullPathAndAllowsUnrelatedBeansAndRetry', 'framework.ioc.DefaultBeanFactoryTest#T07_directSelfCycleIsReportedAndDoesNotLeaveCreationMarkers']), ('T08', 'B', '通过', '生命周期、逆序销毁与幂等', ['framework.lifecycle.LifecycleContainerTest#t08SingletonsAreDestroyedInReverseInitializationOrder', 'framework.lifecycle.LifecycleContainerTest#t08CloseIsIdempotent', 'framework.lifecycle.LifecycleContainerTest#t08DestroyFailureDoesNotStopRemainingCleanupAndIsReported']), ('T09', 'C', '通过', '正常五步增强且目标一次', ['framework.aop.JdkProxyFactoryTest#monitoredInterfaceMethodUsesRequiredChainAndInvokesTargetOnce']), ('T10', 'C', '通过', '原异常与 finally 轨迹', ['framework.aop.JdkProxyFactoryTest#originalBusinessExceptionPropagatesAndBothFinallyStepsRun']), ('T11', 'C', '通过', '注入代理与实现类类型拒绝', ['framework.aop.JdkProxyFactoryTest#contextInjectsExposedProxyAndConcreteLookupFailsClearly', 'framework.metrics.MetricsContainerTest#concreteProxyTypeMismatchIsAFailedLookupAndDoesNotExposeTheTarget']), ('T12', 'D', '通过', '两成功一失败为 3/2/1，原样抛错', ['framework.metrics.MetricsBeanFactoryTest#t12TwoSuccessesAndOneFailureCountEachOverloadOnce', 'framework.metrics.MetricsContainerTest#t12RealContainerCountsTwoSuccessesAndOneFailure']), ('T13', 'D', '通过', '内部递归不计数且作用域/代理不变', ['framework.metrics.MetricsContainerTest#t13RecursiveDependenciesAndMethodCallsDoNotCountAndScopesKeepTheirSemantics']), ('T14', 'D', '通过', '场地回执、通知和 AOP', ['integration.venue.VenueApplicationTest#t14V01ApplicationRegistersBothChannelsAndSelectsEmailWithQualifier', 'integration.venue.VenueApplicationTest#t14V02BothLookupFormsReturnTheSameFinalProxyAndEachCallExecutesOnce']), ('T15', 'E', '通过', '借期、状态、拒绝及归还再借', ['business.library.LibraryBorrowFlowTest#studentBorrowsFourteenDaysAndBookBecomesBorrowed', 'business.library.LibraryBorrowFlowTest#teacherBorrowsThirtyDays', 'business.library.LibraryBorrowFlowTest#duplicateBorrowIsRejectedAndNothingChanges', 'business.library.LibraryBorrowFlowTest#maintenanceBookRejectsBorrowAndNothingChanges', 'business.library.LibraryBorrowFlowTest#returnedBookCanBeBorrowedAgain']), ('T16', 'E', '通过', '成功两个监听器各一次，拒绝不发布', ['business.event.BorrowEventTest#successNotifiesAndAuditsExactlyOnce', 'business.event.BorrowEventTest#failedBorrowPublishesNoSuccessEvent']), ('T17', 'E', '通过', '短信接口、收件人、内容、次数和 false', ['business.sms.SmsNoticeAdapterTest#adapterDelegatesToLegacyClient', 'business.sms.SmsNoticeAdapterTest#falseResultIsMappedToNotificationFailure', 'business.sms.SmsNoticeAdapterTest#smsChannelSendsOnceWithCorrectRecipientAndMessage']), ('T18', 'E', '通过', '真实容器邮件/短信配置，14/30天、状态、五步增强与渠道内容', ['integration.library.LibraryIntegrationTest#emailAssemblyBorrowsThroughProxyWithAopTrace', 'integration.library.LibraryIntegrationTest#smsAssemblyBorrowsThroughLegacyClient']), ('补充1', 'A', '通过', '重复注册拒绝且不覆盖', ['framework.ioc.MiniApplicationContextTest#duplicateRegistrationIsRejectedWithoutOverwritingTheOriginal']), ('补充2', 'A/D', '通过', '关闭后获取拒绝并计外部失败', ['framework.metrics.MetricsContainerTest#bothLookupFormsBeforeStartAndAfterCloseCountAsFailures']), ('选做扫描', 'B', '通过', '@Component 目录扫描只登记定义并复用现有创建流程', ['framework.scan.ComponentScanTest#scanRegistersAnnotatedConcreteClassesAndResolvesDependencies', 'framework.scan.ComponentScanTest#scannedBeansHaveSameInitAndProxyBehaviorAsExplicitRegistration', 'framework.scan.ComponentScanTest#scanIsOnlyAllowedInNewState', 'framework.scan.ComponentScanTest#duplicateSimpleNamesAcrossPackagesAreRejected', 'framework.scan.ComponentScanTest#scanRejectsNameRegisteredExplicitlyBeforeScan', 'framework.scan.ComponentScanTest#missingPackageFailsExplicitly']), ('V01', 'D', '通过', '固定输入、记录、回执与邮件', ['integration.venue.VenueApplicationTest#t14V01ApplicationRegistersBothChannelsAndSelectsEmailWithQualifier']), ('V02', 'D', '通过', '两次获取同一最终代理', ['integration.venue.VenueApplicationTest#t14V02BothLookupFormsReturnTheSameFinalProxyAndEachCallExecutesOnce']), ('L01', 'E', '通过', '学生借阅 14 天、状态、记录与事件', ['business.library.LibraryBorrowFlowTest#studentBorrowsFourteenDaysAndBookBecomesBorrowed', 'business.event.BorrowEventTest#successNotifiesAndAuditsExactlyOnce']), ('L02', 'E', '通过', '教师 30 天、记录与两个监听器', ['business.library.LibraryBorrowFlowTest#teacherBorrowsThirtyDays', 'business.sms.SmsNoticeAdapterTest#smsChannelSendsOnceWithCorrectRecipientAndMessage']), ('L03', 'E', '通过', '重复借阅拒绝，记录/状态/成功通知/审计不增加；队列后续继续', ['business.library.LibraryBorrowFlowTest#duplicateBorrowIsRejectedAndNothingChanges', 'business.command.LibraryCommandTest#commandsReuseRealContainerProxyRulesAndSuccessNotifications']), ('L04', 'E', '通过', '维修拒绝时状态、记录、通知和审计不变', ['business.library.LibraryBorrowFlowTest#maintenanceBookRejectsBorrowAndNothingChanges', 'business.event.BorrowEventTest#failedBorrowPublishesNoSuccessEvent']), ('L05', 'E', '通过', '归还后可再借，非法状态归还拒绝', ['business.library.LibraryBorrowFlowTest#returnedBookCanBeBorrowedAgain', 'business.library.LibraryBorrowFlowTest#returningAnAvailableBookIsRejected', 'business.library.LibraryBorrowFlowTest#returningAMaintenanceBookIsRejected']), ('L06', 'E', '通过', '真实容器接口调用，五步 trace 与成功通知；命令测试进一步断言代理及3次目标轨迹', ['integration.library.LibraryIntegrationTest#emailAssemblyBorrowsThroughProxyWithAopTrace', 'business.command.LibraryCommandTest#commandsReuseRealContainerProxyRulesAndSuccessNotifications']), ('L07', 'E', '通过', '真实容器切短信，30天，旧客户端一次，号码和消息准确', ['integration.library.LibraryIntegrationTest#smsAssemblyBorrowsThroughLegacyClient']), ('L08', 'E', '通过', '短信 false 独立失败', ['business.sms.SmsNoticeAdapterTest#falseResultIsMappedToNotificationFailure']), ('默认装配', 'A', '通过', '真实Scope/生命周期/代理/统计配对，Context状态独立', ['framework.ioc.DefaultContextAssemblyTest#defaultsWireRealScopesLifecycleProxyAndTheMatchingMetricsSnapshot', 'framework.ioc.DefaultContextAssemblyTest#separateContextsDoNotShareCachesLifecycleOrCounters']), ('耗时输出', 'C/A', '通过', '正常/异常有非负纳秒输出；输出失败不替换业务结果，五步trace不变', ['framework.aop.TimingOutputTest#elapsedNanosIsPrintedOnSuccessAndFailureWithoutChangingTrace', 'framework.aop.TimingOutputTest#outputFailureCannotReplaceBusinessReturnOrException']), ('选做命令', 'A', '通过', '入队懒执行、FIFO、RuntimeException失败后继续、Error不吞、真实代理/通知/统计复用', ['business.command.LibraryCommandTest#submissionIsLazyAndBorrowAndReturnExecuteInFifoOrder', 'business.command.LibraryCommandTest#businessFailureIsRecordedAndLaterCommandsContinue', 'business.command.LibraryCommandTest#virtualMachineErrorPropagatesAndStopsTheCurrentBatch', 'business.command.LibraryCommandTest#commandsReuseRealContainerProxyRulesAndSuccessNotifications']), ('模块边界', 'A/D', '通过', '四模块直接依赖精确断言；另运行实际dependency:tree', ['scaffold.ModuleDependencyBoundaryTest#directDependenciesRespectOwnershipBoundaries'])]

PATTERNS = [
    ("工厂思想", "A", "未知业务类型的统一创建", "DefaultBeanFactory.construct / resolveDependency", "按注册元数据反射创建，避免把 demo 类型写进 core", "业务手工 new 并维护依赖图；简单但重复装配"),
    ("策略（框架）", "B", "单例复用与原型新建的规则不同", "Scope.get；SingletonScope / PrototypeScope", "以 creator 复用创建流程，按策略决定缓存", "默认工厂中 switch 作用域，增加分支耦合"),
    ("外观", "A", "使用方需要统一容器入口", "MiniApplicationContext.register/start/getBean/close", "集中状态和组件委托，外部不直接管理子系统", "应用直接操作注册表、工厂和清理组件"),
    ("代理", "C", "接口调用需要透明增强", "JdkProxyFactory.createProxyIfNeeded / Handler.invoke", "以最终代理保持业务接口，目标初始化和销毁仍操作原始对象", "在各业务方法中写日志和计时，重复且侵入"),
    ("责任链", "C", "固定顺序组合日志与计时", "MethodInvocation.proceed；LoggingInterceptor / TimingInterceptor", "每次调用独立上下文，目标一次，finally 保证退出轨迹", "业务中顺序硬编码两个函数，不便组合增强"),
    ("装饰器", "D", "获取统计不能改变 DI、作用域与代理", "MetricsBeanFactory.getBean / measure / getBeanAccessStats", "组合 BeanFactory，只统计应用请求；内部 DI 使用原始工厂", "直接在默认工厂计数，容易把内部递归重复计入"),
    ("策略（业务）", "E", "学生和教师借期不同", "BorrowPolicyRouter.loanDays；StudentBorrowPolicy / TeacherBorrowPolicy", "按每次请求选择 14/30 天算法，流程无需了解算法细节", "在工作流内 if/else 身份，扩展身份时修改流程"),
    ("状态", "E", "图书状态决定借还允许性", "BookState.borrow/returnBook；Available/Borrowed/MaintenanceState", "行为与转换由状态对象负责，拒绝不产生成功副作用", "Book 内枚举加 switch，状态行为散落在多个操作中"),
    ("模板方法", "E", "借阅流程固定而借期计算可变", "AbstractBorrowWorkflow.borrow(final) / computeLoanDays", "子类 StandardBorrowWorkflow 实际覆盖可变步骤，固定流程复用", "各借阅实现复制全部流程，容易遗漏事件或状态规则"),
    ("观察者", "E", "成功后通知与审计解耦", "BorrowEventPublisher.publish/addListener；NoticeListener / AuditListener", "成功同步发布一次，监听者各一次；框架不加入事件总线", "工作流直接依赖通知与审计组件，新增监听者需改工作流"),
    ("适配器", "E", "第三方布尔返回值不兼容业务 void 接口", "SmsNoticeAdapter.send → LegacySmsClient.pushText", "组合 final 客户端，false 转明确业务异常；不修改第三方签名", "让业务直接依赖 pushText 并逐处解释 false"),
]


def now():
    return datetime.now(ZONE).isoformat(timespec="seconds")


def dump(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def read_reports(base):
    report_folder = base if base.name == "full-run-surefire" else base / "minispring-tests/target/surefire-reports"
    reports = sorted(report_folder.glob("TEST-*.xml"))
    if not reports:
        raise RuntimeError("No executed JUnit XML reports found")
    suites, refs = [], set()
    for path in reports:
        node = ET.parse(path).getroot()
        row = {k: int(node.get(k, "0")) for k in ("tests", "failures", "errors", "skipped")}
        row.update(name=node.get("name"), timestamp=node.get("timestamp"), sha256=sha(path))
        row["methods"] = [case.get("name") for case in node.findall("testcase")]
        suites.append(row)
        for case in node.findall("testcase"):
            refs.add(node.get("name", "").removeprefix(TEST_PREFIX) + "#" + case.get("name", ""))
            refs.add(node.get("name", "").removeprefix(TEST_PREFIX) + "#" + case.get("name", "").split("(")[0])
    totals = {key: sum(row[key] for row in suites) for key in ("tests", "failures", "errors", "skipped")}
    if totals["failures"] or totals["errors"] or totals["skipped"]:
        raise RuntimeError(f"Build has failing/error/skipped tests: {totals}")
    for rid, owner, status, requirement, witnesses in ROWS:
        for witness in witnesses:
            if witness not in refs:
                raise RuntimeError(f"Witness was not executed: {rid}: {witness}")
    return {"collected_at": now(), "totals": totals, "suites": suites,
            "coverage": [dict(id=a, owner=b, status=c, requirement=d, code=code_for(a), assertions=d, witnesses=e) for a, b, c, d, e in ROWS]}


def snapshot(args):
    data = read_reports(args.reports_from or ROOT)
    from final_facts import PATTERN_DETAILS
    data.update(status="待审核：贡献率及新增个人体会待确认", command="mvn clean verify",
        evidence_root=str((args.reports_from or ROOT).resolve()),
        patterns=[dict(name=x[0], owner=x[1], problem=x[2], code=x[3], execution=x[4], reason=x[5], tradeoff=x[6], alternative=x[7], evidence=x[8]) for x in PATTERN_DETAILS],
        notes=["历史A/B协作测试含替身；默认装配、场地、图书、扫描和命令集成使用真实组件。",
               "图书实际先计算借期再判定状态，与任务书文字顺序有差异；按组长决定保留代码并披露。",
               "MiniApplicationContext类头Javadoc仍有默认装配未实现的历史措辞；实际无参构造器已实现，本轮冻结源码不改注释。",
               "个人信息已确认；已有B/D总结经本人确认；贡献率及A/C/E新增体会草稿仍待确认。",
               "当前XML见证不等于覆盖所有任意输入或选做范围之外的场景。"])
    dump(ROOT / "docs/交付验收证据.json", data)
    lines=["# 综合验收清单", "", f"汇总时间：{data['collected_at']}。实际完整执行 {data['totals']['tests']} 项，失败/错误/跳过均为0。", "",
        "当前为技术验证通过的待审核交付材料。各需求依据代码、下列见证方法及关键断言分别核对；测试总数不代替需求验收。", "",
        "## 需求—代码—测试—断言—结果", "", "类名根为 edu.course.minispring.tests；参数化/动态用例按XML实际数量计，方法引用按基础方法名核对。", "",
        "| 编号 | 主责 | 结果 | 实际代码 | 关键断言及已执行方法 |", "| --- | --- | --- | --- | --- |"]
    for row in data['coverage']:
        lines.append(f"| {row['id']} | {row['owner']} | {row['status']} | {code_for(row['id'])} | {row['requirement']}；" + "；".join(f"`{w}`" for w in row['witnesses']) + " |")
    lines += ["", "## 实际套件数量", "", "| 测试类 | 执行 | 失败 | 错误 | 跳过 |", "| --- | --- | --- | --- | --- |"]
    for r in data['suites']:
        lines.append(f"| {r['name'].removeprefix(TEST_PREFIX)} | {r['tests']} | {r['failures']} | {r['errors']} | {r['skipped']} |")
    lines += ["", "## 十一处必做模式", "", "| 应用 | 关键实现 | 证据 |", "| --- | --- | --- |"]
    lines += [f"| {x[0]} | {x[3]} | {x[8]} |" for x in PATTERN_DETAILS]
    lines += ["", "## 已知差异与交接", "", *["- "+n for n in data['notes']],
        "- 最终源码ZIP的准确哈希、独立解压全量验证、依赖树和业务运行日志见交付目录 clean-verification.json 与总报告。",
        "- 普通业务规则、失败不变式、增强和统计已由不同层级测试分别核验；通知失败后的事务回滚不在实现范围。",
        "- 五人原始设计材料和阶段零构建记录保留，不用当前数量改写历史。", ""]
    (ROOT/'docs/综合验收清单.md').write_text("\n".join(lines),encoding='utf-8')
    print(json.dumps(data['totals'],ensure_ascii=False),flush=True)


def code_for(rid):
    if rid in {'T01','T04','T05','T06','T07','补充1'}: return 'DefaultBeanDefinitionRegistry / DefaultBeanFactory'
    if rid in {'T02','T03'}: return 'Scope / SingletonScope / PrototypeScope / ManagedBean'
    if rid == 'T08': return 'DefaultLifecycleManager / MiniApplicationContext.close'
    if rid in {'T09','T10','T11','耗时输出'}: return 'JdkProxyFactory / MethodInvocation / TimingInterceptor'
    if rid in {'T12','T13','补充2'}: return 'MetricsBeanFactory / MiniApplicationContext'
    if rid in {'T14','V01','V02'}: return 'VenueApplication / VenueService'
    if rid in {'T15','L01','L02','L03','L04','L05'}: return 'AbstractBorrowWorkflow / BookState / BorrowPolicyRouter'
    if rid == 'T16': return 'DefaultBorrowEventPublisher / NoticeListener / AuditListener'
    if rid in {'T17','L08'}: return 'SmsNoticeAdapter / LegacySmsClient'
    if rid in {'T18','L06','L07'}: return 'LibraryApplication / LibraryService / JdkProxyFactory'
    if rid == '选做扫描': return 'ComponentScanner / Context.scan / Registry'
    if rid == '选做命令': return 'demo.library.command 五个类型 / LibraryOperations'
    if rid == '默认装配': return 'MiniApplicationContext()'
    return '父子POM / ModuleDependencyBoundaryTest'


def source(args):
    out = args.out
    out.mkdir(parents=True, exist_ok=True)
    raw = subprocess.check_output(["git", "ls-files", "-c", "-o", "--exclude-standard", "-z"], cwd=ROOT)
    candidates = sorted(set(raw.decode("utf-8").strip("\0").split("\0")))
    excluded = {".git", ".verification", ".idea", ".vscode", ".codex", ".agents", ".aws", "target", "node_modules", "__pycache__", "deliverables", "study-notes", ".claude", ".cursor", ".continue", "交付材料"}
    forbidden_ext = {".zip", ".log", ".pem", ".key", ".p12", ".pfx", ".keystore", ".jks", ".pyc"}
    secret = re.compile(r"-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----|gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{40,}|AKIA[0-9A-Z]{16}|sk-[A-Za-z0-9]{32,}")
    manifest = {}
    with zipfile.ZipFile(out / "MiniSpring 源代码.zip", "w", zipfile.ZIP_DEFLATED) as archive:
        for name in candidates:
            rel = PurePosixPath(name)
            roots = {"minispring-core", "demo-venue", "demo-library", "minispring-tests", "docs", "scripts", ".github"}
            allowed_root_files = {"pom.xml", "README.md", ".gitignore", ".gitattributes", "mvnw", "mvnw.cmd"}
            if rel.parts[0] not in roots and name not in allowed_root_files:
                continue
            file = ROOT / name
            if set(rel.parts) & excluded or file.suffix.lower() in forbidden_ext or rel.name.startswith((".env", "~$")):
                continue
            if rel.name.lower() in {"credentials.json", "id_rsa", "id_ed25519", "settings.local.json"}:
                continue
            if not file.is_file() or file.is_symlink():
                continue
            payload = file.read_bytes()
            if file.suffix.lower() in {".java", ".md", ".xml", ".json", ".py", ".ps1", ".properties"}:
                if secret.search(payload.decode("utf-8", errors="replace")):
                    raise RuntimeError(f"Possible secret; review before packaging: {name}")
            archive.writestr(name, payload)
            manifest[name] = hashlib.sha256(payload).hexdigest()
    required = {"pom.xml", "README.md", "minispring-core/pom.xml", "demo-venue/pom.xml", "demo-library/pom.xml", "minispring-tests/pom.xml"}
    if not required.issubset(manifest):
        raise RuntimeError("Source ZIP missing required project files")
    dump(out / "source-manifest.json", {"created_at": now(), "files": manifest,
         "source_zip_sha256": sha(out / "MiniSpring 源代码.zip")})
    print(f"Source ZIP: {len(manifest)} files; SHA-256 {sha(out / 'MiniSpring 源代码.zip')}", flush=True)


def run_logged(argv, cwd, log):
    print(f"Running {Path(argv[0]).name}: {' '.join(argv[1:])}", flush=True)
    with log.open("w", encoding="utf-8") as stream:
        result = subprocess.run(argv, cwd=cwd, stdout=stream, stderr=subprocess.STDOUT)
    if result.returncode:
        print(log.read_text(encoding="utf-8", errors="replace")[-10000:], flush=True)
        raise RuntimeError(f"Command failed ({result.returncode}); see {log}")
    return {"argv": argv, "exit_code": result.returncode, "log": str(log), "log_sha256": sha(log)}


def verify(args):
    out = args.out
    archive = out / "MiniSpring 源代码.zip"
    expected = json.loads((out / "source-manifest.json").read_text(encoding="utf-8"))
    if sha(archive) != expected["source_zip_sha256"]:
        raise RuntimeError("Source archive changed since manifest creation")
    clean = out / ("extracted-" + datetime.now(ZONE).strftime("%Y%m%d-%H%M%S-%f"))
    clean.mkdir(parents=True, exist_ok=False)
    with zipfile.ZipFile(archive) as package:
        for name in package.namelist():
            rel = PurePosixPath(name)
            if rel.is_absolute() or ".." in rel.parts or "\\" in name or ":" in name:
                raise RuntimeError("Unsafe ZIP member")
        package.extractall(clean)
    observed = {p.relative_to(clean).as_posix(): sha(p) for p in clean.rglob("*") if p.is_file()}
    if observed != expected["files"]:
        raise RuntimeError("Extracted source does not match source manifest")
    mvn = shutil.which("mvn")
    java = shutil.which("java")
    if not mvn or not java:
        raise RuntimeError("JDK 21 and Maven must be on PATH")
    base = [mvn, "-B", "-ntp"]
    if args.settings:
        base += ["-s", str(args.settings.resolve())]
    if args.repository:
        base += [f"-Dmaven.repo.local={args.repository.resolve()}"]
    commands = []
    commands.append(run_logged([java, "-version"], clean, out / "java-version.log"))
    commands.append(run_logged([mvn, "-version"], clean, out / "maven-version.log"))
    commands.append(run_logged(base + ["clean", "verify"], clean, out / "clean-verify.log"))
    data = read_reports(clean)
    if data["totals"] != dict(tests=157, failures=0, errors=0, skipped=0):
        raise RuntimeError("Final expected full-run result is exactly 157/0/0/0")
    baseline_count = None
    if args.baseline_cases:
        from collections import Counter
        previous=json.loads(args.baseline_cases.read_text(encoding="utf-8-sig"))
        baseline=Counter((r["Class"],r["Name"]) for r in previous)
        observed_cases=Counter((s["name"],name) for s in data["suites"] for name in s["methods"])
        if baseline-observed_cases:
            raise RuntimeError("Previously executed test cases disappeared")
        baseline_count=sum(baseline.values())
    xml_out=out/"full-run-surefire"
    xml_out.mkdir(exist_ok=True)
    for report_path in (clean/"minispring-tests/target/surefire-reports").glob("TEST-*.xml"):
        shutil.copy2(report_path, xml_out/report_path.name)
    commands.append(run_logged(base + ["dependency:tree", "-DoutputFile=target/dependency-tree.txt", "-DoutputType=text"], clean, out / "dependency-tree.log"))
    classpath = os.pathsep.join(str(clean / part) for part in ["minispring-core/target/classes", "demo-venue/target/classes", "minispring-tests/target/test-classes"])
    commands.append(run_logged([java, "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-cp", classpath,
        TEST_PREFIX + "integration.venue.VenueDemo"], clean, out / "venue-demo.log"))
    # README's selective library command is independently executable; retain the full-run XML above.
    commands.append(run_logged(base + ["-pl", "minispring-tests", "-am",
        "-Dtest=BorrowPolicyRouterTest,LibraryBorrowFlowTest,BorrowEventTest,SmsNoticeAdapterTest,LibraryIntegrationTest,LibraryCommandTest",
        "-Dsurefire.failIfNoSpecifiedTests=false", "test"], clean, out / "library-tests.log"))
    commands.append(run_logged(base + ["-pl", "minispring-tests", "-am",
        "-Dtest=VenueServiceTest,MetricsBeanFactoryTest,MetricsContainerTest,VenueApplicationTest",
        "-Dsurefire.failIfNoSpecifiedTests=false", "test"], clean, out / "venue-tests.log"))
    # Build outputs are allowed; packaged inputs themselves must remain byte-identical.
    for name, digest in expected["files"].items():
        if sha(clean / name) != digest:
            raise RuntimeError(f"Build modified a packaged source file: {name}")
    dependency_texts={p.parent.parent.name:p.read_text(encoding="utf-8") for p in clean.glob("*/target/dependency-tree.txt")}
    if "edu.course:demo-" in dependency_texts.get("minispring-core", ""):
        raise RuntimeError("Core must not depend on business modules")
    ci=list(clean.glob(".github/workflows/*.y*ml"))
    if ci: raise RuntimeError("CI workflow found; review actual commands before finishing verification")
    data.update(ci_workflows=[], dependency_trees=dependency_texts, source_inputs_unchanged=True, baseline_cases_preserved=baseline_count,
                source_zip_sha256=sha(archive), clean_root=str(clean), commands=commands,
                completed_at=now(), java=(out / "java-version.log").read_text(encoding="utf-8", errors="replace"),
                maven=(out / "maven-version.log").read_text(encoding="utf-8", errors="replace"),
                venue_demo=(out / "venue-demo.log").read_text(encoding="utf-8"))
    dump(out / "clean-verification.json", data)
    print(f"Verified exact source ZIP: {data['totals']}", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=["snapshot", "source", "verify", "report"])
    parser.add_argument("--out", type=Path, default=ROOT / ".verification/delivery")
    parser.add_argument("--reports-from", type=Path)
    parser.add_argument("--baseline-cases", type=Path)
    parser.add_argument("--settings", type=Path)
    parser.add_argument("--repository", type=Path)
    args = parser.parse_args()
    args.out = args.out.resolve()
    {"snapshot": snapshot, "source": source, "verify": verify, "report": report}[args.command](args)


# Report implementation is imported only for report, so source builds need no Python add-ons.
def report(args):
    sys.path.insert(0, str(Path(__file__).resolve().parent))
    from render_report import create_report
    create_report(ROOT, args.out, PATTERNS)


if __name__ == "__main__":
    main()
