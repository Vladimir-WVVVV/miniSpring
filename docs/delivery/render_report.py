"""Render the D-owned review report from actual verification data and existing designs."""
from __future__ import annotations

from copy import deepcopy
import hashlib
import json
from pathlib import Path
import re
import zipfile

from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt, RGBColor
from PIL import Image, ImageDraw, ImageFont


def diagrams(out):
    folder = out / "figures"
    folder.mkdir(exist_ok=True)
    font_path = Path("C:/Windows/Fonts/msyh.ttc")
    if not font_path.exists():
        # On other systems point this at an installed font that covers Chinese.
        import os
        font_path = Path(os.environ["MINISPRING_REPORT_FONT"])
    font = ImageFont.truetype(str(font_path), 25)
    small = ImageFont.truetype(str(font_path), 21)
    title = ImageFont.truetype(str(font_path), 36)
    ink, accent = "#18334D", "#246B91"

    def canvas(label, size=(1700, 1050)):
        im = Image.new("RGB", size, "white")
        d = ImageDraw.Draw(im)
        d.text((50, 30), label, font=title, fill=ink)
        return im, d

    def box(d, xy, label, fill="#ECF3F8"):
        d.rounded_rectangle(xy, radius=15, fill=fill, outline=accent, width=3)
        lines = label.split("\n")
        y = (xy[1] + xy[3] - len(lines) * 35) / 2
        for line in lines:
            width = d.textlength(line, font=font)
            d.text(((xy[0] + xy[2] - width) / 2, y), line, font=font, fill=ink)
            y += 35

    def arrow(d, start, end, label="", dashed=False):
        import math
        if dashed:
            dist = math.dist(start, end)
            for i in range(0, int(dist), 18):
                a, b = i / dist, min(i + 9, dist) / dist
                d.line([(start[0] + (end[0]-start[0])*a, start[1]+(end[1]-start[1])*a),
                        (start[0] + (end[0]-start[0])*b, start[1]+(end[1]-start[1])*b)], fill=accent, width=3)
        else:
            d.line([start, end], fill=accent, width=3)
        angle = math.atan2(end[1]-start[1], end[0]-start[0])
        points = [end] + [(end[0]-16*math.cos(angle+a), end[1]-16*math.sin(angle+a)) for a in [-.45, .45]]
        d.polygon(points, fill=accent)
        if label:
            x, y = (start[0]+end[0])/2, (start[1]+end[1])/2
            w = d.textlength(label, font=small)
            d.rectangle((x-w/2-8, y-32, x+w/2+8, y-2), fill="white")
            d.text((x-w/2, y-32), label, font=small, fill=ink)

    images = []
    im, d = canvas("图 1  模块依赖结构")
    boxes = [(90, 170, 480, 290), (90, 430, 480, 550), (650, 300, 1080, 450),
             (1250, 315, 1600, 435), (650, 740, 1080, 870), (1250, 740, 1600, 870)]
    for xy, label in zip(boxes, ["demo-venue", "demo-library", "minispring-core", "JDK 21", "minispring-tests", "JUnit 5"]):
        box(d, xy, label)
    arrow(d, (480,230),(650,340),"compile")
    arrow(d, (480,490),(650,405),"compile")
    arrow(d, (1080,375),(1250,375))
    arrow(d, (865,740),(865,450),"test")
    arrow(d, (650,770),(280,550),"test")
    arrow(d, (650,815),(150,290),"test")
    arrow(d, (1080,805),(1250,805),"test")
    d.text((60,960),"两个业务互不依赖；core 不依赖业务或现成容器。依据 A 模块图与当前 POM 整理。",font=font,fill=ink)
    images.append(folder/"01-modules.png"); im.save(images[-1])

    im,d = canvas("图 2  框架核心结构与职责")
    entries=[((580,130,1120,225),"MiniApplicationContext  A"),((580,300,1120,395),"MetricsBeanFactory  D"),
             ((580,480,1120,575),"DefaultBeanFactory  A"),((50,480,440,575),"BeanDefinitionRegistry  A"),
             ((50,760,440,865),"Scope  B\nSingleton / Prototype"),((580,760,1120,865),"LifecycleManager  B"),
             ((1270,760,1650,865),"ProxyFactory  C"),((1270,480,1650,590),"ManagedBean  B\ntarget / exposedObject")]
    for xy,label in entries: box(d,xy,label)
    arrow(d,(850,225),(850,300)); arrow(d,(850,395),(850,480)); arrow(d,(580,525),(440,525))
    arrow(d,(650,575),(300,760)); arrow(d,(850,575),(850,760)); arrow(d,(1060,575),(1440,760))
    arrow(d,(1120,525),(1270,525)); arrow(d,(300,760),(635,575),"内部创建/递归",True)
    d.text((60,950),"内部 DI 绕过统计；生命周期操作 target，缓存及对外返回 exposedObject。",font=font,fill=ink)
    images.append(folder/"02-core.png"); im.save(images[-1])

    def sequence(label, participants, messages, filename, footer):
        im,d=canvas(label, (1850,1300))
        xs=[110+i*1630/(len(participants)-1) for i in range(len(participants))]
        for x,name in zip(xs,participants):
            box(d,(x-96,110,x+96,190),name)
            d.line((x,190,x,1190),fill="#BCD0DE",width=2)
        for index,(a,b,text) in enumerate(messages):
            y=245+index*67
            if a==b:
                d.line((xs[a],y,xs[a]+45,y,xs[a]+45,y+25,xs[a],y+25),fill=accent,width=3)
                d.text((xs[a]+55,y-10),text,font=small,fill=ink)
            else:
                arrow(d,(xs[a],y),(xs[b],y),text)
        d.text((55,1230),footer,font=small,fill=ink)
        path=folder/filename; im.save(path); images.append(path)

    sequence("图 3  Bean 创建与依赖注入",["调用方","Context","Metrics","Factory","Scope","Life / Proxy"],[
        (0,1,"register 保存定义；start 仅切换状态"),(0,1,"getBean(VenueOperations)"),(1,2,"外部获取一次"),
        (2,3,"委托原始工厂"),(3,4,"get(name, creator)"),(4,3,"未命中，执行 creator"),
        (3,3,"构造器依赖递归，绕过 Metrics"),(3,5,"依赖与服务分别 initialize"),
        (3,5,"登记成功单例目标，生成最终代理"),(3,4,"ManagedBean(target, exposedObject)"),
        (4,3,"缓存并返回最终引用"),(3,2,"最终类型校验后返回"),(2,1,"成功 +1 或失败 +1 后原样抛出"),(1,0,"返回 VenueOperations 代理")
    ],"03-di-sequence.png","依据 A 创建时序与实际调用核对；creator 失败不缓存，finally 恢复创建路径。")
    sequence("图 4  AOP 正常与异常执行",["调用方","JDK Proxy","Logging","Timing","业务目标"],[
        (0,1,"reserve(...)"),(1,2,"独立 MethodInvocation.proceed()"),(2,3,"log-enter 后推进"),
        (3,4,"timer-start → target（仅执行一次）"),(4,3,"正常结果或原业务异常"),
        (3,2,"finally: timer-end"),(2,1,"finally: log-exit"),(1,0,"正常返回或原异常原样传播"),
        (0,1,"getRegisteredCount() 未标记"),(1,4,"直接调用目标，不进入增强链"),(4,0,"返回数量")
    ],"04-aop-sequence.png","依据 C 的 JdkProxyFactory 实现整理，待 C 审阅；业务调用不增加 Bean 获取计数。")
    return images


def create_report(root, out, patterns):
    data=json.loads((out/"clean-verification.json").read_text(encoding="utf-8"))
    team=json.loads((root/"docs/delivery/team.json").read_text(encoding="utf-8"))
    source=out/"MiniSpring源代码.zip"
    if hashlib.sha256(source.read_bytes()).hexdigest()!=data["source_zip_sha256"]:
        raise RuntimeError("Refuse to report on an unverified source ZIP")
    figures=diagrams(out)
    template=root/"docs/miniSpring_综合大作业任务书.docx"
    doc=Document(template)
    start=next(p._p for p in doc.paragraphs if "武汉大学计算机学院" in p.text)
    for element in list(doc._element.body):
        if element is start: break
        doc._element.body.remove(element)
    # Retain the original cover's paragraph layout and template styling.
    for p in doc.paragraphs:
        t=p.text
        if "专 业 名 称" in t: p.text="专 业 名 称   ："+team["major"]
        elif "课 程 名 称" in t: p.text="课 程 名 称   ："+team["course"]
        elif "团 队 名 称" in t: p.text="团 队 名 称   ："+team["team"]
        elif "指 导 教 师" in t: p.text="指 导 教 师 一："+team["teacher"]
        elif "团 队 成 员 一" in t:
            member=team["members"][0]
            p.text=f"团 队 成 员 一：{member['role']} {member['name']}（{member['student_id']}）"
        elif "团 队 成 员二" in t:
            member=team["members"][1]
            p.text=f"团 队 成 员 二：{member['role']} {member['name']}（{member['student_id']}）"
            prev=p._p
            for number,member in zip(["三","四","五"],team["members"][2:]):
                clone=deepcopy(p._p)
                for node in clone.findall(".//"+qn("w:t")):
                    node.text=f"团 队 成 员 {number}：{member['role']} {member['name']}（{member['student_id']}）"
                prev.addnext(clone); prev=clone
        elif "二○XX" in t: p.text="二○二六年十二月"
    for section in doc.sections:
        section.page_width=Cm(21); section.page_height=Cm(29.7)
        section.top_margin=Cm(2.2); section.bottom_margin=Cm(2.0)
        section.left_margin=Cm(2.2); section.right_margin=Cm(2.2)
    for name in ["Normal","Body Text"]:
        style=doc.styles[name]
        style.font.name="宋体"; style.font.size=Pt(10.5)
        style._element.get_or_add_rPr().rFonts.set(qn("w:eastAsia"),"宋体")
        style.paragraph_format.space_after=Pt(5)
        style.paragraph_format.line_spacing=1.25
    for name,size in [("Heading 1",16),("Heading 2",12),("Heading 3",11)]:
        s=doc.styles[name]; s.font.name="黑体"; s.font.size=Pt(size)
        s._element.get_or_add_rPr().rFonts.set(qn("w:eastAsia"),"黑体")
        s.font.color.rgb=RGBColor.from_string("18334D")
    doc.core_properties.title="MiniSpring 框架设计及应用"
    doc.core_properties.author=team["team"]
    doc.core_properties.subject="综合大作业待审报告，含真实源码 ZIP 独立解压验证"
    doc.core_properties.comments="身份、贡献率、个人总结和图书完整容器验收尚待确认。"
    footer=doc.sections[-1].footer.paragraphs[0]
    footer.alignment=WD_ALIGN_PARAGRAPH.CENTER
    footer.text=team["team"]+" · MiniSpring 待审版  |  "
    field=OxmlElement("w:fldSimple"); field.set(qn("w:instr"),"PAGE"); footer._p.append(field)

    def p(text): return doc.add_paragraph(text)
    def h(text,level=1): return doc.add_heading(text,level)
    def table(headers,rows):
        t=doc.add_table(rows=1, cols=len(headers)); t.style="Table Grid"
        for cell,text in zip(t.rows[0].cells,headers): cell.text=text
        for cells in rows:
            for cell,text in zip(t.add_row().cells,cells):
                cell.text=str(text)
                for para in cell.paragraphs:
                    for run in para.runs: run.font.size=Pt(9)
        repeat=OxmlElement("w:tblHeader"); t.rows[0]._tr.get_or_add_trPr().append(repeat)
        for row in t.rows:
            no_split=OxmlElement("w:cantSplit"); row._tr.get_or_add_trPr().append(no_split)
        return t
    def picture(path,caption):
        doc.add_picture(str(path),width=Cm(16.5))
        cap=p(caption); cap.alignment=WD_ALIGN_PARAGRAPH.CENTER

    doc.add_page_break()
    h("审阅说明与项目状态")
    p("版本日期：2026-12-11。团队：豪情猫娘。本文为待审版，已纳入现有 A/B/C/E 设计素材、D 的实现与验收记录。封面沿用原始任务书末页格式；姓名、学号、指导教师、实际贡献率和各人总结尚待本人确认。")
    p(f"源码 ZIP 独立解压后，全量执行 {data['totals']['tests']} 项，失败 {data['totals']['failures']}、错误 {data['totals']['errors']}、跳过 {data['totals']['skipped']}。这只说明已执行测试通过；T18/L06 未验收，L03/L07 证据不完整，不能据此宣布全部必做需求闭环。")
    table(["交接项","负责人","状态"],[
        ("最终无参默认装配、README 与框架图审核","A","待确认；显式真实组件装配已验证"),
        ("图书生产装配、T18/L06/L07 完整容器证据","E","待完成；独立业务与短信测试通过"),
        ("重复借阅拒绝后通知次数不变的直接断言","E","L03 部分覆盖"),
        ("四图与本人设计章节准确性","A/B/C/E","依据代码整理，待成员审核"),
        ("封面身份、真实贡献率及个人总结","全员","待确认，不使用计划比例代填")])
    h("目录")
    for line in ["1 项目目标与边界","2 问题 计算 执行 结构四模型","3 四张核心图","4 十一处设计模式应用","5 两套业务与访问统计","6 测试方案与真实执行结果","7 设计决策与扩展","8 AI 辅助开发说明","9 分工 贡献与个人总结","10 交付与复验记录"]: p(line)
    doc.add_page_break()
    h("1 项目目标与边界")
    p("构建一个机制清晰的 Java IoC/AOP 框架，并用场地登记、图书借阅验证。框架显式注册 BeanDefinition，按需构造、注入、初始化、代理与缓存；应用请求经统计装饰器访问，关闭时清理成功初始化的单例。")
    p("技术边界：JDK 21、Maven、JUnit 5；core 不依赖业务、Spring 或 Guice，业务模块互不依赖。仅支持恰好一个 public 构造器、单线程、singleton/prototype 和 JDK 接口代理。不做字段/Setter/值/集合注入、类代理、事务、数据库、前端或真实网络通知。")
    p("显式组件 Context 已实现；测试模块真实组装 A/B/C/D，场地集成已验证。无参默认装配未加入生产入口。图书状态、借期、事件、邮件、短信适配已独立验证；其生产 app 与完整容器集成仍待 E 落地。")
    h("2 问题 计算 执行 结构四模型")
    h("2.1 问题模型",2)
    p("框架解决重复对象装配、作用域、生命周期和透明增强。场地解决输入活动/场地/负责人后保存并反馈；图书解决身份借期、状态限制、成功通知与审计，以及可替换的通知渠道。")
    h("2.2 计算模型",2)
    table(["规则","正常结果","拒绝或失败"],[
        ("按名称/类型获取","名称精确匹配；类型按注册实现类可赋值关系选唯一候选","缺失 BEAN_NOT_FOUND；多候选 AMBIGUOUS_BEAN"),
        ("构造器与限定名","唯一 public 构造器，Qualifier 按名并核对类型","非法定义、循环、缺依赖均明确报错"),
        ("作用域","singleton 缓存最终引用；prototype 每次执行 creator","创建失败不缓存；单例持有首次注入的原型"),
        ("场地回执","记录=a+冒号+r；回执=场地已登记:记录；数量每次加一","通知异常向上传播；不增加冲突或事务规则"),
        ("获取统计","total=success+failed；对已完成的外部请求计数","内部 DI、非获取操作和业务调用不计数"),
        ("借期","STUDENT=14 天；TEACHER=30 天","不支持身份明确拒绝")])
    table(["图书状态","借阅","归还"],[("AVAILABLE","BORROWED；记录+1；发布一次成功事件","拒绝"),("BORROWED","拒绝，状态/记录/成功事件不变","AVAILABLE，可再借"),("MAINTENANCE","拒绝，状态/记录/成功事件不变","拒绝")])
    h("2.3 执行模型",2)
    p("普通获取：register 只保存定义，start 切换状态；首次外部获取经 Metrics → Factory → Scope；缓存命中不再初始化或生成代理。依赖装配：检查唯一 public 构造器，按类型或限定名递归；递归使用原始工厂，finally 恢复创建路径。")
    p("AOP 与业务：对实现方法上的 Monitored 建立独立调用上下文，日志外层、计时内层、目标一次；异常时两层 finally 仍输出退出轨迹并传播原异常。关闭：先置 CLOSED，再逆序销毁单例原始目标，失败继续并汇总，finally 清空 Scope；重复关闭不重复销毁，prototype 不自动销毁。")
    h("2.4 结构模型",2)
    p("Context 为外观；Registry 保存定义；Factory 负责查找、反射创建和 DI；Scope 决定复用；LifecycleManager 只操作原始 target；ProxyFactory 创建 exposedObject；ManagedBean 同时保留两种引用；Metrics 仅组合 BeanFactory。")
    h("3 四张核心图")
    for path,caption in zip(figures,["模块依赖图：据 A 的模块图与当前 POM 整理。","核心结构图：据 B 草图及 A/C/D 实现核对。","创建与 DI 时序：据 A 时序整理；图中依赖创建同样经过生命周期和代理。","AOP 时序：据 C 实现整理，正常与业务异常均经过两个 finally；待 C 确认。"]):
        picture(path,caption)
        doc.add_page_break()
    h("4 十一处设计模式应用")
    p("共十一处应用、十类思想，工厂思想不强制等同 GoF Factory Method。singleton/prototype 作用域分别不等于 GoF Singleton/Prototype。每处说明问题、实际类型与方法、收益及替代方案；未将接口声明单独视为实现证据。")
    for index,(name,owner,problem,classes,reason,alternative) in enumerate(patterns,1):
        h(f"4.{index} {name}  负责人 {owner}",2)
        p(f"问题：{problem}。关键类型与方法：{classes}。")
        p(f"设计理由与可观察行为：{reason}。替代方案与代价：{alternative}。采用抽象/组合也增加了类型和装配成本，收益需结合第 6 节测试证据判断。")
    h("5 两套业务与访问统计")
    h("5.1 场地登记",2)
    p("VenueService 接收 VenueStore 和 @Qualifier(\"emailNotice\") NoticeSender。VenueApplication 同时注册校园和邮件候选，业务方法 reserve 实现标记 Monitored，通过 VenueOperations 获取单例最终代理。存储和两个通知组件均提供只读副本、接收者/消息及次数，以断言核对。")
    p("V01：A-801、教学楼 201、小林。保存 A-801:教学楼 201，返回 场地已登记:A-801:教学楼 201，邮件同一内容发送一次，校园渠道零次，总数 1。保存先于发送；通知异常保留原异常，已经保存的记录不自动回滚。V02：两种外部获取形式返回同一最终代理，每次业务调用目标一次。")
    table(["注册名","类型","唯一 public 构造器"],[("venueStore","VenueStore","()"),("campusNotice","CampusNoticeSender","()"),("emailNotice","EmailNoticeSender","()"),("venueService","VenueService","(VenueStore, @Qualifier(emailNotice) NoticeSender)")])
    h("5.2 访问统计",2)
    p("MetricsBeanFactory 包装统一 BeanFactory，每个 getBean 重载恰好委托一次。正常增加成功数；RuntimeException/Error 增加失败数后原样重抛。BeanAccessStats 为不可变 record，total 为成功加失败，旧快照不更新。NEW/CLOSED 的失败也通过装饰器计数。")
    p("三级依赖 Client → Worker → Leaf 只产生一次外部请求。register/start/close/快照读取不计数；获取后的 reserve 等业务调用及业务异常也不计数。装配必须让两个 Context getBean 进入同一装饰器，statsSnapshot 读取同一实例；内部递归始终调用原始 DefaultBeanFactory。")
    h("5.3 图书借阅与通知",2)
    p("依据 E 现有设计与源码：LibraryService 委托 AbstractBorrowWorkflow 固定流程，StandardBorrowWorkflow 覆盖借期计算并调用 BorrowPolicyRouter。流程依次定位图书、计算借期、由 BookState 转移状态、追加记录、同步发布 BorrowSucceededEvent。成功通知和审计各一次；规则拒绝发生在成功副作用之前。")
    p("归还只有 BORROWED 允许，恢复 AVAILABLE 后可再借。NoticeListener 仅依赖 NoticeSender；计划以同一限定名 libraryNotice 注册邮件或 SmsNoticeAdapter。适配器组合 final LegacySmsClient，保留 pushText(String phone,String text):boolean；false 映射 NotificationFailedException。独立业务渠道替换已执行，真实容器切换仍缺 T18 证据。")
    p("同步通知先于审计；通知异常可能中断后续监听器，且不回滚已变更的图书状态和记录。策略路由器当前内部 new 两个无状态策略对象，协作组件是否全部应交容器管理须由 E 核对任务书；D 不擅自改动图书实现。")
    h("6 测试方案与真实执行结果")
    p("测试分为框架独立/协作、业务独立、真实组件集成。对象身份、稳定错误码、异常引用、调用记录、状态与记录数量、轨迹和快照均用断言核对，不凭打印判断成功。部分 A/B 历史协作测试仍有替身；D 的场地和统计集成不使用框架替身。")
    p("独立解压副本的实际环境：\n"+data["java"].strip()+"\n"+data["maven"].strip())
    p("标准命令：mvn clean verify。此次实际命令使用临时镜像设置和本机依赖缓存，不把个人路径写入 POM。下表为对应源码 ZIP 的独立解压执行，不是历史分支数量相加。")
    p("实际完整构建 argv："+" ".join(data["commands"][2]["argv"]))
    table(["执行项","结果"],[("完整 JUnit 用例数",data["totals"]["tests"]),("失败 / 错误 / 跳过",f"{data['totals']['failures']} / {data['totals']['errors']} / {data['totals']['skipped']}"),("D 新增用例","19"),("Maven clean verify","退出码 0"),("dependency:tree","退出码 0"),("场地 main / 图书独立测试 / D 选择性测试","均退出码 0")])
    table(["测试类","执行数"],[(s["name"].replace("edu.course.minispring.tests.",""),s["tests"]) for s in data["suites"]])
    h("6.1 需求逐项验收",2)
    table(["编号","负责人","状态与关键规则"],[(r["id"],r["owner"],r["status"]+"；"+r["requirement"]) for r in data["coverage"]])
    p("完整可定位测试类/方法映射、XML 摘要和各套件方法名见源码 ZIP 内 docs/交付验收证据.json、docs/综合验收清单.md。每个引用均与实际 full-run XML 核对。T18/L06 未验收，L03/L07 部分覆盖，不使用跳过或空测试伪造通过。")
    h("6.2 两业务入口和观察结果",2)
    p("场地命令：java -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -cp \"minispring-core/target/classes;demo-venue/target/classes;minispring-tests/target/test-classes\" edu.course.minispring.tests.integration.venue.VenueDemo")
    p(data["venue_demo"].strip())
    p("图书命令：mvn -pl minispring-tests -am -Dtest=BorrowPolicyRouterTest,LibraryBorrowFlowTest,BorrowEventTest,SmsNoticeAdapterTest -Dsurefire.failIfNoSpecifiedTests=false test。该入口仅证明独立业务行为，不代替完整容器演示。Windows 以外系统的 Java classpath 分隔符改用冒号。")
    h("7 设计决策与扩展")
    h("7.1 框架决策",2)
    p("沿用 A 的决策：在协作组件尚未全部可用时保留显式协作构造器验证真实逻辑，不加入生产直通代理、空生命周期或固定零统计。当前组件已齐，D 的真实组装证明接口可接入；默认入口仍由 A 完成。替代方案会掩盖缺失功能并破坏责任边界。")
    p("沿用 B 的缓存决策：先查缓存，再执行可递归 creator，成功才写入；避免 HashMap.computeIfAbsent 在递归创建时修改同一缓存。目标与最终代理分开保留，使初始化/销毁与对外身份兼容。")
    h("7.2 业务决策",2)
    p("沿用 E 的决策：规则拒绝必须发生在追加成功记录和发布成功事件之前，保证拒绝不变式。通知失败不触发借阅事务回滚，保持任务书要求的简单语义；可替换通知渠道通过统一业务接口隔离第三方返回值。")
    h("7.3 扫描扩展",2)
    p("已实现任务书 §3.2 的限定范围 @Component 目录扫描（B 负责，经 A 同意扩展 ApplicationContext.scan）：ComponentScanner 只递归扫描普通编译输出目录中直接标注 @Component 的具体类，按简单名首字母小写默认 singleton 构建 BeanDefinition 并登记到同一个 Registry；不扫 JAR，不直接创建目标、执行初始化或生成代理，重名沿用 DUPLICATE_BEAN，非 NEW 状态抛 INVALID_STATE。后续 DI、Scope、生命周期、AOP 和统计完全复用原链路，core 仍无需知道业务包；ComponentScanTest 6 项验证扫描/DI/生命周期/代理与显式注册行为一致及异常边界。命令队列未实现。")
    h("8 AI 辅助开发说明")
    p("使用 Codex 读取原始任务、接口和源码，辅助实现 D 的业务/装饰器、设计断言、诊断 Maven 环境及整理交付。代表性判断包括外部获取与内部 DI 的统计边界、业务异常与获取失败的区别、原始目标与最终代理的身份，以及对缺失图书容器证据的审计。")
    p("已做核对：真实 Maven 运行、解析 XML、核对方法引用、对象/异常身份断言、回执与通知记录、源码 ZIP 文件哈希及独立解压构建。最终成员代码理解、人工审核、答辩演练和各人的 AI 使用体验尚须由本人确认，不代写成已完成的人工活动。")
    h("9 分工 贡献与个人总结")
    jobs={"A":"IoC/DI/循环/Context/共享配置","B":"作用域/生命周期/缓存与目标记录；进阶选做 @Component 扫描","C":"接口代理/日志计时责任链","D":"场地/统计/综合验收/报告打包","E":"完整图书领域/五处业务模式/事件短信/图书装配"}
    table(["成员","姓名与学号","实际职责","贡献率"],[(m["role"],m["name"]+" / "+m["student_id"],jobs[m["role"]],m["contribution"]) for m in team["members"]])
    p("分工计划在 B 完成进阶选做扫描后调整为 20/21/18/20/21%（A/B/C/D/E），仅为计划工作量估算，不能作为实际贡献率；本报告未代填。最终需全组依据真实成果确认，实际贡献率合计为 100%。")
    for m in team["members"]:
        h(m["role"]+" 个人总结状态",2); p(m["summary"])
    p("D 草稿：通过场地最小业务验证双候选限定注入和接口增强，通过统计装饰器分离创建与观测职责。核心核对是外部请求只计一次、内部依赖不计数、最终代理身份不变、获取后业务异常不影响获取统计。本人收获、人工核对经历与最终措辞待 D 确认。其他成员的总结不由 D 代写。")
    h("10 交付与复验记录")
    p("源码 ZIP SHA-256："+data["source_zip_sha256"])
    p("独立解压验证完成时间："+data["completed_at"]+"。验证前后逐文件 SHA-256 与清单一致。源码 ZIP 以父 pom.xml 为根，含四个模块、README、源码、测试、设计及验收素材；不含 target、.git、IDE 配置、临时依赖缓存或凭据。")
    p("总包名："+team["team"]+"_MiniSpring.zip。根目录只包含 MiniSpring项目设计文档.docx 与 MiniSpring源代码.zip。全部未闭环项在本报告首页和验收矩阵明确标记。")
    h("设计素材来源与确认",2)
    for file in ["A_IoC核心设计说明.md","B成员开发.md","C成员开发.md","D_场地与访问统计设计说明.md","E_图书借阅设计说明.md"]:
        p("docs/"+file)
    p("各素材中的旧日期、旧执行数及未合入说明保留原貌，本报告使用当前源码与独立解压实测状态；四图由 D 汇总整理后待 A/B/C 确认，最终报告须经全员审核。")
    path=out/"MiniSpring项目设计文档.docx"
    doc.save(path)
    check=Document(path)
    if len(check.inline_shapes)!=4:
        raise RuntimeError("Expected exactly four core diagrams")
    text="\n".join(p.text for p in check.paragraphs)
    for marker in [team["team"],team["major"],team["course"],"T18",data["source_zip_sha256"],"待审"]:
        if marker not in text: raise RuntimeError("Missing required report content: "+marker)
    bundle=out/(team["team"]+"_MiniSpring.zip")
    with zipfile.ZipFile(bundle,"w",zipfile.ZIP_DEFLATED) as z:
        z.write(path,path.name); z.write(source,source.name)
    with zipfile.ZipFile(bundle) as z:
        if set(z.namelist())!={path.name,source.name} or z.testzip():
            raise RuntimeError("Invalid final ZIP structure")
    result={"status":"待审版", "report":str(path),"bundle":str(bundle),"source_zip_sha256":data["source_zip_sha256"],
            "bundle_sha256":hashlib.sha256(bundle.read_bytes()).hexdigest(),"core_diagrams":len(check.inline_shapes),
            "unresolved":["T18/L06/L07 完整图书容器验收","L03 通知不变断言","A 默认装配与文档审阅","身份/贡献率/各人总结确认"]}
    (out/"delivery-result.json").write_text(json.dumps(result,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    print(json.dumps(result,ensure_ascii=False,indent=2),flush=True)
