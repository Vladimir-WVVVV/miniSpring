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
ROWS = [
    ("T01", "A", "通过", "名称与接口获取", ["framework.ioc.DefaultBeanFactoryTest#T01_nameAndInterfaceLookupReturnTheExposedBean", "integration.venue.VenueApplicationTest#t14V02BothLookupFormsReturnTheSameFinalProxyAndEachCallExecutesOnce"]),
    ("T02", "B", "通过", "单例最终代理身份与初始化一次", ["framework.scope.SingletonContainerTest#t02SingletonIsBuiltAndInitializedOnceAndReturnsTheSameProxy"]),
    ("T03", "B", "通过", "每次请求新原型并初始化", ["framework.scope.PrototypeContainerTest#t03EveryRequestBuildsAndInitializesANewPrototype"]),
    ("T04", "A", "通过", "构造器 DI 与作用域", ["framework.ioc.DefaultBeanFactoryTest#T04_constructorDependencyUsesTheScopeProvidedReference", "framework.metrics.MetricsContainerTest#t13RecursiveDependenciesAndMethodCallsDoNotCountAndScopesKeepTheirSemantics"]),
    ("T05", "A", "通过", "无限定多候选歧义", ["framework.ioc.DefaultBeanFactoryTest#T05_ambiguousLookupAndUnqualifiedInjectionFailBeforeCreation"]),
    ("T06", "A", "通过", "限定名成功、缺失和类型错误", ["framework.ioc.DefaultBeanFactoryTest#T06_qualifierSelectsTheExactRegisteredCandidate", "framework.ioc.DefaultBeanFactoryTest#T06_qualifierWithMissingNameIsNotSilentlyReplacedByType", "framework.ioc.DefaultBeanFactoryTest#T06_qualifierWithIncompatibleRegisteredClassFailsBeforeCreatingIt"]),
    ("T07", "A", "通过", "循环路径与失败后恢复", ["framework.ioc.DefaultBeanFactoryTest#T07_indirectCycleIncludesFullPathAndAllowsUnrelatedBeansAndRetry", "framework.ioc.DefaultBeanFactoryTest#T07_directSelfCycleIsReportedAndDoesNotLeaveCreationMarkers"]),
    ("T08", "B", "通过", "生命周期、逆序销毁与幂等", ["framework.lifecycle.LifecycleContainerTest#t08SingletonsAreDestroyedInReverseInitializationOrder", "framework.lifecycle.LifecycleContainerTest#t08CloseIsIdempotent", "framework.lifecycle.LifecycleContainerTest#t08DestroyFailureDoesNotStopRemainingCleanupAndIsReported"]),
    ("T09", "C", "通过", "正常五步增强且目标一次", ["framework.aop.JdkProxyFactoryTest#monitoredInterfaceMethodUsesRequiredChainAndInvokesTargetOnce"]),
    ("T10", "C", "通过", "原异常与 finally 轨迹", ["framework.aop.JdkProxyFactoryTest#originalBusinessExceptionPropagatesAndBothFinallyStepsRun"]),
    ("T11", "C", "通过", "注入代理与实现类类型拒绝", ["framework.aop.JdkProxyFactoryTest#contextInjectsExposedProxyAndConcreteLookupFailsClearly", "framework.metrics.MetricsContainerTest#concreteProxyTypeMismatchIsAFailedLookupAndDoesNotExposeTheTarget"]),
    ("T12", "D", "通过", "两成功一失败为 3/2/1，原样抛错", ["framework.metrics.MetricsBeanFactoryTest#t12TwoSuccessesAndOneFailureCountEachOverloadOnce", "framework.metrics.MetricsContainerTest#t12RealContainerCountsTwoSuccessesAndOneFailure"]),
    ("T13", "D", "通过", "内部递归不计数且作用域/代理不变", ["framework.metrics.MetricsContainerTest#t13RecursiveDependenciesAndMethodCallsDoNotCountAndScopesKeepTheirSemantics"]),
    ("T14", "D", "通过", "场地回执、通知和 AOP", ["integration.venue.VenueApplicationTest#t14V01ApplicationRegistersBothChannelsAndSelectsEmailWithQualifier", "integration.venue.VenueApplicationTest#t14V02BothLookupFormsReturnTheSameFinalProxyAndEachCallExecutesOnce"]),
    ("T15", "E", "通过", "借期、状态、拒绝及归还再借", ["business.library.LibraryBorrowFlowTest#studentBorrowsFourteenDaysAndBookBecomesBorrowed", "business.library.LibraryBorrowFlowTest#teacherBorrowsThirtyDays", "business.library.LibraryBorrowFlowTest#duplicateBorrowIsRejectedAndNothingChanges", "business.library.LibraryBorrowFlowTest#maintenanceBookRejectsBorrowAndNothingChanges", "business.library.LibraryBorrowFlowTest#returnedBookCanBeBorrowedAgain"]),
    ("T16", "E", "通过", "成功两个监听器各一次，拒绝不发布", ["business.event.BorrowEventTest#successNotifiesAndAuditsExactlyOnce", "business.event.BorrowEventTest#failedBorrowPublishesNoSuccessEvent"]),
    ("T17", "E", "通过", "短信接口、收件人、内容、次数和 false", ["business.sms.SmsNoticeAdapterTest#adapterDelegatesToLegacyClient", "business.sms.SmsNoticeAdapterTest#falseResultIsMappedToNotificationFailure", "business.sms.SmsNoticeAdapterTest#smsChannelSendsOnceWithCorrectRecipientAndMessage"]),
    ("T18", "E", "待验收", "未发现图书生产 app 与真实容器集成测试，不能用手工业务装配替代", []),
    ("补充1", "A", "通过", "重复注册拒绝且不覆盖", ["framework.ioc.MiniApplicationContextTest#duplicateRegistrationIsRejectedWithoutOverwritingTheOriginal"]),
    ("补充2", "A/D", "通过", "关闭后获取拒绝并计外部失败", ["framework.metrics.MetricsContainerTest#bothLookupFormsBeforeStartAndAfterCloseCountAsFailures"]),
    ("选做扫描", "B", "通过", "@Component 目录扫描只登记定义并复用现有创建流程", ["framework.scan.ComponentScanTest#scanRegistersAnnotatedConcreteClassesAndResolvesDependencies", "framework.scan.ComponentScanTest#scannedBeansHaveSameInitAndProxyBehaviorAsExplicitRegistration", "framework.scan.ComponentScanTest#scanIsOnlyAllowedInNewState", "framework.scan.ComponentScanTest#duplicateSimpleNamesAcrossPackagesAreRejected", "framework.scan.ComponentScanTest#scanRejectsNameRegisteredExplicitlyBeforeScan", "framework.scan.ComponentScanTest#missingPackageFailsExplicitly"]),
    ("V01", "D", "通过", "固定输入、记录、回执与邮件", ["integration.venue.VenueApplicationTest#t14V01ApplicationRegistersBothChannelsAndSelectsEmailWithQualifier"]),
    ("V02", "D", "通过", "两次获取同一最终代理", ["integration.venue.VenueApplicationTest#t14V02BothLookupFormsReturnTheSameFinalProxyAndEachCallExecutesOnce"]),
    ("L01", "E", "通过", "学生借阅 14 天、状态、记录与事件", ["business.library.LibraryBorrowFlowTest#studentBorrowsFourteenDaysAndBookBecomesBorrowed", "business.event.BorrowEventTest#successNotifiesAndAuditsExactlyOnce"]),
    ("L02", "E", "通过", "教师 30 天、记录与两个监听器", ["business.library.LibraryBorrowFlowTest#teacherBorrowsThirtyDays", "business.sms.SmsNoticeAdapterTest#smsChannelSendsOnceWithCorrectRecipientAndMessage"]),
    ("L03", "E", "部分覆盖", "已验证重复借阅时状态/记录/审计不变，尚缺通知次数不变的直接断言", ["business.library.LibraryBorrowFlowTest#duplicateBorrowIsRejectedAndNothingChanges"]),
    ("L04", "E", "通过", "维修拒绝时状态、记录、通知和审计不变", ["business.library.LibraryBorrowFlowTest#maintenanceBookRejectsBorrowAndNothingChanges", "business.event.BorrowEventTest#failedBorrowPublishesNoSuccessEvent"]),
    ("L05", "E", "通过", "归还后可再借，非法状态归还拒绝", ["business.library.LibraryBorrowFlowTest#returnedBookCanBeBorrowedAgain", "business.library.LibraryBorrowFlowTest#returningAnAvailableBookIsRejected", "business.library.LibraryBorrowFlowTest#returningAMaintenanceBookIsRejected"]),
    ("L06", "E", "待验收", "未发现容器获取 LibraryOperations 后的 AOP 执行证据", []),
    ("L07", "E", "部分覆盖", "短信独立业务装配已通过；容器内渠道切换仍待 T18", ["business.sms.SmsNoticeAdapterTest#smsChannelSendsOnceWithCorrectRecipientAndMessage"]),
    ("L08", "E", "通过", "短信 false 独立失败", ["business.sms.SmsNoticeAdapterTest#falseResultIsMappedToNotificationFailure"]),
]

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
    reports = sorted((base / "minispring-tests/target/surefire-reports").glob("TEST-*.xml"))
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
    totals = {key: sum(row[key] for row in suites) for key in ("tests", "failures", "errors", "skipped")}
    if totals["failures"] or totals["errors"] or totals["skipped"]:
        raise RuntimeError(f"Build has failing/error/skipped tests: {totals}")
    for rid, owner, status, requirement, witnesses in ROWS:
        for witness in witnesses:
            if witness not in refs:
                raise RuntimeError(f"Witness was not executed: {rid}: {witness}")
    return {"collected_at": now(), "totals": totals, "suites": suites,
            "coverage": [dict(id=a, owner=b, status=c, requirement=d, witnesses=e) for a, b, c, d, e in ROWS]}


def snapshot(args):
    data = read_reports(ROOT)
    data.update(status="待审版", command="mvn clean verify（本机使用临时镜像和已有缓存）",
                notes=["A/B 原有部分协作测试使用替身；D 的场地和统计集成使用真实 A/B/C/D 组件。",
                       "T18/L06 未验收，L07 仅有独立业务装配；L03 缺少通知不变的直接断言。",
                       "原有历史文档中的测试数量不作为本轮结果；实际以当前 XML 为准。"])
    dump(ROOT / "docs/交付验收证据.json", data)
    lines = ["# 综合验收清单", "", f"汇总时间：{data['collected_at']}。基于实际 Surefire XML，执行 {data['totals']['tests']} 项，失败、错误、跳过均为 0。",
             "", "当前结论：待审版。测试全绿不能代替未执行的 T18、完整 L06/L07 及待确认的个人材料。", "",
             "## 逐项映射", "", "完整类名均以 edu.course.minispring.tests 为根。见证方法逐一与实际执行记录核对；一个需求可以对应多个方法，需求数不等于测试数。", "",
             "| 编号 | 主责 | 状态 | 规则与执行证据 |", "| --- | --- | --- | --- |"]
    for row in data["coverage"]:
        lines.append(f"| {row['id']} | {row['owner']} | {row['status']} | {row['requirement']}；" + "；".join(f"`{w}`" for w in row["witnesses"]) + " |")
    lines += ["", "## 实际执行数量", "", "| 测试类 | 执行数 | 失败 | 错误 | 跳过 |", "| --- | --- | --- | --- | --- |"]
    for row in data["suites"]:
        lines.append(f"| {row['name'].removeprefix(TEST_PREFIX)} | {row['tests']} | {row['failures']} | {row['errors']} | {row['skipped']} |")
    lines += ["", "## 交接项", "", "- A：最终默认构造器与真实统计接入；审阅 README、本轮汇总及框架图。",
              "- E：图书生产装配、T18、L06/L07 真实容器验收；L03 通知次数不变的直接断言；确认策略对象创建与协作组件容器管理的边界。",
              "- C：确认汇总 DOCX 中 AOP 正常与异常时序图；当前增强顺序已有真实执行证据。",
              "- A/B/C/E：分别确认本人设计章节，补充本人个人总结和 AI 使用说明，不由 D 代写个人体会。",
              "- 全组：指导教师、五人姓名/学号、实际贡献率（合计 100%）待确认，不能使用计划工作量比例替代。",
              "- D：完成源码 ZIP 独立解压复验，将准确源码哈希、命令和执行数写入汇总 DOCX。",
              "", "## 范围与复现", "", "标准构建为 `mvn clean verify`，两业务演示/测试命令见根 README。",
              "", "原始各成员设计材料作为历史与设计来源保留；本表校正当前执行状态，不重写他人的实现或历史结果。机器可读结果见 `交付验收证据.json`。",
              "", "待审交付 DOCX 的四图由 D 依据 A/B 原图、C 实现及已有接口整理，须由各图负责人确认。人员材料或功能验收缺失时不宣称可以直接正式提交。", ""]
    (ROOT / "docs/综合验收清单.md").write_text("\n".join(lines), encoding="utf-8")
    print(json.dumps(data["totals"], ensure_ascii=False), flush=True)


def source(args):
    out = args.out
    out.mkdir(parents=True, exist_ok=True)
    raw = subprocess.check_output(["git", "ls-files", "-c", "-o", "--exclude-standard", "-z"], cwd=ROOT)
    candidates = sorted(set(raw.decode("utf-8").strip("\0").split("\0")))
    excluded = {".git", ".verification", ".idea", ".vscode", ".codex", ".agents", ".aws", "target", "node_modules", "__pycache__", "deliverables"}
    forbidden_ext = {".zip", ".log", ".pem", ".key", ".p12", ".pfx", ".keystore", ".jks", ".pyc"}
    secret = re.compile(r"-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----|gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{40,}|AKIA[0-9A-Z]{16}|sk-[A-Za-z0-9]{32,}")
    manifest = {}
    with zipfile.ZipFile(out / "MiniSpring源代码.zip", "w", zipfile.ZIP_DEFLATED) as archive:
        for name in candidates:
            rel = PurePosixPath(name)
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
         "source_zip_sha256": sha(out / "MiniSpring源代码.zip")})
    print(f"Source ZIP: {len(manifest)} files; SHA-256 {sha(out / 'MiniSpring源代码.zip')}", flush=True)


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
    archive = out / "MiniSpring源代码.zip"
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
    commands.append(run_logged(base + ["dependency:tree", "-DoutputFile=target/dependency-tree.txt", "-DoutputType=text"], clean, out / "dependency-tree.log"))
    classpath = os.pathsep.join(str(clean / part) for part in ["minispring-core/target/classes", "demo-venue/target/classes", "minispring-tests/target/test-classes"])
    commands.append(run_logged([java, "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-cp", classpath,
        TEST_PREFIX + "integration.venue.VenueDemo"], clean, out / "venue-demo.log"))
    # README's selective library command is independently executable; retain the full-run XML above.
    commands.append(run_logged(base + ["-pl", "minispring-tests", "-am",
        "-Dtest=BorrowPolicyRouterTest,LibraryBorrowFlowTest,BorrowEventTest,SmsNoticeAdapterTest",
        "-Dsurefire.failIfNoSpecifiedTests=false", "test"], clean, out / "library-tests.log"))
    commands.append(run_logged(base + ["-pl", "minispring-tests", "-am",
        "-Dtest=VenueServiceTest,MetricsBeanFactoryTest,MetricsContainerTest,VenueApplicationTest",
        "-Dsurefire.failIfNoSpecifiedTests=false", "test"], clean, out / "venue-tests.log"))
    # Build outputs are allowed; packaged inputs themselves must remain byte-identical.
    for name, digest in expected["files"].items():
        if sha(clean / name) != digest:
            raise RuntimeError(f"Build modified a packaged source file: {name}")
    data.update(source_zip_sha256=sha(archive), clean_root=str(clean), commands=commands,
                completed_at=now(), java=(out / "java-version.log").read_text(encoding="utf-8", errors="replace"),
                maven=(out / "maven-version.log").read_text(encoding="utf-8", errors="replace"),
                venue_demo=(out / "venue-demo.log").read_text(encoding="utf-8"))
    dump(out / "clean-verification.json", data)
    print(f"Verified exact source ZIP: {data['totals']}", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=["snapshot", "source", "verify", "report"])
    parser.add_argument("--out", type=Path, default=ROOT / ".verification/delivery")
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
