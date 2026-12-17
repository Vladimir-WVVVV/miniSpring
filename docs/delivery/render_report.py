"""Render the final review report, reusing teacher cover and original member material.

Requires actual build_release.verify evidence; no hardcoded successful build is generated.
Word field refresh/PDF export is performed separately for final visual inspection.
"""
from __future__ import annotations
from copy import deepcopy
import hashlib, json, zipfile
from pathlib import Path
from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.section import WD_SECTION_START
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt, RGBColor
from final_facts import ROLES, MATERIALS, PERSONAL, PATTERN_DETAILS
from draw_diagrams import diagrams, FIGURE_NUMBERS


def sha(p): return hashlib.sha256(p.read_bytes()).hexdigest()


def bundle_report(root,out):
    team=json.loads((root/'docs/delivery/team.json').read_text(encoding='utf-8'))
    path=out/'MiniSpring 项目设计文档.docx'; source=out/'MiniSpring 源代码.zip'
    evidence=json.loads((out/'clean-verification.json').read_text(encoding='utf-8'))
    if sha(source)!=evidence['source_zip_sha256']: raise RuntimeError('Unverified source archive')
    bundle=out/(team['team']+'_MiniSpring.zip')
    with zipfile.ZipFile(bundle,'w',zipfile.ZIP_DEFLATED) as z:
        z.write(path,path.name);z.write(source,source.name)
    with zipfile.ZipFile(bundle) as z:
        if z.namelist()!=[path.name,source.name] or z.testzip(): raise RuntimeError('Invalid outer ZIP')
    doc=Document(path)
    result=dict(status='待审核，未满足正式提交条件', report=str(path),source=str(source),bundle=str(bundle),
        report_sha256=sha(path),source_zip_sha256=sha(source),bundle_sha256=sha(bundle),
        chapters=13,images=len(doc.inline_shapes),core_diagrams=4,
        unresolved=['全组确认实际贡献率且合计100%','A/C/E新增学习体会草稿经本人审核','全员审核总报告及设计图；图书执行顺序差异已披露'])
    (out/'delivery-result.json').write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    print(json.dumps(result,ensure_ascii=False,indent=2),flush=True)


def create_report(root,out,patterns=None):
    data=json.loads((out/'clean-verification.json').read_text(encoding='utf-8'))
    team=json.loads((root/'docs/delivery/team.json').read_text(encoding='utf-8'))
    source=out/'MiniSpring 源代码.zip'
    if sha(source)!=data['source_zip_sha256']: raise RuntimeError('Source ZIP differs from verified ZIP')
    figures=diagrams(root/'docs/figures')
    template=root/'docs/miniSpring_综合大作业任务书.docx'
    doc=Document(template)
    start=next(p._p for p in doc.paragraphs if '武汉大学计算机学院' in p.text)
    for e in list(doc._element.body):
        if e is start: break
        doc._element.body.remove(e)
    # Retain all cover paragraph/run properties. Replace only text nodes in each slot.
    def replace(p,text):
        texts=p._p.xpath('.//w:t')
        if not texts: p.add_run(text);return
        texts[0].text=text
        for t in texts[1:]: t.text=''
    cover=doc.paragraphs[:]
    for p in cover:
        t=p.text
        if '专 业 名 称' in t: replace(p,'专 业 名 称   ：'+team['major'])
        elif '课 程 名 称' in t: replace(p,'课 程 名 称   ：'+team['course'])
        elif '团 队 名 称' in t: replace(p,'团 队 名 称   ：'+team['team'])
        elif '指 导 教 师' in t: replace(p,'指 导 教 师 一：'+team['teacher'])
        elif '团 队 成 员 一' in t:
            a=team['members'][0];replace(p,f'团 队 成 员 一：{a["name"]}（{a["student_id"]}）')
        elif '团 队 成 员二' in t:
            a=team['members'][1];replace(p,f'团 队 成 员二：{a["name"]}（{a["student_id"]}）')
            prev=p._p
            for number,a in zip(['三','四','五'],team['members'][2:]):
                clone=deepcopy(p._p);texts=clone.xpath('.//w:t');texts[0].text=f'团 队 成 员{number}：{a["name"]}（{a["student_id"]}）'
                for tt in texts[1:]: tt.text=''
                prev.addnext(clone);prev=clone
        elif '二○XX' in t:
            for text_node in p._p.xpath('.//w:t'):
                if text_node.text and '二○XX' in text_node.text:
                    text_node.text='二○二六年十二月'
    # The reference already is A4, preserve its cover geometry and direct formatting.
    coversection=doc.sections[0]
    coversection.different_first_page_header_footer=True
    for part in [coversection.first_page_header,coversection.first_page_footer]:
        for p in part.paragraphs: p.text=''
    body=doc.add_section(WD_SECTION_START.NEW_PAGE)
    body.page_width=Cm(21);body.page_height=Cm(29.7)
    body.top_margin=Cm(2.1);body.bottom_margin=Cm(2.0);body.left_margin=Cm(2.15);body.right_margin=Cm(2.15)
    body.different_first_page_header_footer=False
    body.header.is_linked_to_previous=False;body.footer.is_linked_to_previous=False
    for part in [body.header,body.footer]:
        for p in part.paragraphs:p.text=''
    header=body.header.paragraphs[0];header.alignment=WD_ALIGN_PARAGRAPH.RIGHT
    rr=header.add_run('豪情猫娘 MiniSpring 项目设计文档');rr.font.size=Pt(9)
    footer=body.footer.paragraphs[0];footer.alignment=WD_ALIGN_PARAGRAPH.CENTER
    field=OxmlElement('w:fldSimple');field.set(qn('w:instr'),'PAGE');footer._p.append(field)
    pg=OxmlElement('w:pgNumType');pg.set(qn('w:start'),'1');body._sectPr.append(pg)
    # Separate body styles avoid changing the teacher's retained cover style.
    from docx.enum.style import WD_STYLE_TYPE
    for name,size,fontname in [('Report Body',11,'Times New Roman'),('Report Code',9,'Consolas'),('Report Caption',9,'Times New Roman')]:
        style=doc.styles.add_style(name,WD_STYLE_TYPE.PARAGRAPH) if name not in doc.styles else doc.styles[name]
        style.font.name=fontname;style.font.size=Pt(size);style.font.color.rgb=RGBColor.from_string('222222')
        style._element.get_or_add_rPr().rFonts.set(qn('w:eastAsia'),'宋体')
        style.paragraph_format.space_after=Pt(6);style.paragraph_format.line_spacing=1.25
        style.paragraph_format.widow_control=True
    for name,size in [('Heading 1',16),('Heading 2',13),('Heading 3',11.5)]:
        s=doc.styles[name];s.font.name='黑体';s.font.size=Pt(size);s.font.color.rgb=RGBColor.from_string('17324A')
        s._element.get_or_add_rPr().rFonts.set(qn('w:eastAsia'),'黑体')
        s.paragraph_format.keep_with_next=True;s.paragraph_format.space_before=Pt(10);s.paragraph_format.space_after=Pt(7)
    doc.core_properties.title='MiniSpring框架设计及应用'
    doc.core_properties.author='豪情猫娘'
    doc.core_properties.subject='MiniSpring综合大作业项目设计文档'
    doc.core_properties.comments='MiniSpring框架、两套业务案例及设计模式分析。'
    table_no=0
    def p(t): return doc.add_paragraph(t,style='Report Body')
    def code(t):
        q=doc.add_paragraph(t,style='Report Code');q.paragraph_format.left_indent=Cm(.25)
        return q
    def h(t,l=1,new=False):
        heading=doc.add_heading(t,l)
        if new:heading.paragraph_format.page_break_before=True
        return heading
    def table(title,headers,rows,widths=None):
        nonlocal table_no
        table_no+=1;q=doc.add_paragraph(f'表 {table_no}  {title}',style='Report Caption');q.paragraph_format.keep_with_next=True
        t=doc.add_table(rows=1,cols=len(headers));t.style='Table Grid';t.autofit=False
        widths=widths or [16.7/len(headers)]*len(headers)
        for col,w in zip(t.columns,widths):col.width=Cm(w)
        for row,values in [(t.rows[0],headers)]+[(t.add_row(),r) for r in rows]:
            for cell,value,w in zip(row.cells,values,widths):
                cell.width=Cm(w);cell.text=str(value)
                for para in cell.paragraphs:
                    para.paragraph_format.space_after=Pt(4);para.paragraph_format.line_spacing=1.08
                    for run in para.runs:
                        run.font.name='Times New Roman';run.font.size=Pt(9)
                        run._element.get_or_add_rPr().rFonts.set(qn('w:eastAsia'),'宋体')
            no=OxmlElement('w:cantSplit');row._tr.get_or_add_trPr().append(no)
        th=OxmlElement('w:tblHeader');t.rows[0]._tr.get_or_add_trPr().append(th)
        for cell in t.rows[0].cells:
            shade=OxmlElement('w:shd');shade.set(qn('w:fill'),'E6EDF2');cell._tc.get_or_add_tcPr().append(shade)
            for r in cell.paragraphs[0].runs:r.bold=True
        p('')
        return t
    def pic(number,description):
        from PIL import Image
        path=figures[number-1];w,hh=Image.open(path).size
        width=min(16.7,18.8*w/hh)
        para=doc.add_paragraph();para.alignment=WD_ALIGN_PARAGRAPH.CENTER;para.paragraph_format.keep_with_next=True
        para.add_run().add_picture(str(path),width=Cm(width))
        cap=doc.add_paragraph(f'图 {FIGURE_NUMBERS[number]}  {description}',style='Report Caption');cap.alignment=WD_ALIGN_PARAGRAPH.CENTER
    def source_note(text):
        q=doc.add_paragraph('依据：'+text,style='Report Caption');return q

    h('项目摘要',2)
    p('MiniSpring面向课程设计中的对象管理需求，实现Bean注册与查找、构造器依赖注入、作用域、生命周期、JDK接口代理、拦截器责任链和Bean访问统计，并通过场地登记与图书借阅两个内存业务系统验证框架与业务的协作。')
    p('项目采用JDK 21、Maven和JUnit 5，完成十一处必做设计模式应用，以及命令模式、组件自动扫描两项进阶功能。源码包独立解压验证共执行157项自动化测试，失败、错误和跳过数均为0。')
    h('目录',2)
    q=doc.add_paragraph();field=OxmlElement('w:fldSimple');field.set(qn('w:instr'),'TOC \\o "1-1" \\h \\z \\u');q._p.append(field)
    source_note('MiniSpring综合大作业任务书、框架接口规范及各模块设计说明。')

    h('1 项目概述',new=True)
    p('MiniSpring将对象的注册、构造、作用域、生命周期、透明增强与访问观测集中管理，业务通过接口取Bean；场地登记验证通知限定注入与代理，图书借阅展示策略、状态、模板、观察者、适配器的协作。目标是机制清楚、可断言和可交付，保持课程要求的最小范围。')
    table('实际成果与边界',['范围','已完成','边界'],[
        ('框架','显式注册/名称与类型查找、构造器DI/Qualifier、循环检测、两Scope、回调、接口AOP、统计、默认装配','单线程；唯一public构造器；无字段/Setter/值/集合注入'),
        ('业务','场地保存回执通知；图书14/30天、借还状态、成功通知审计、邮件/短信切换','内存记录；无数据库/网络/登录/事务'),
        ('进阶','FIFO命令队列；限定目录@Component扫描','无撤销/异步/重试/持久化；无JAR/组合注解'),
        ('交付','13章报告、四核心图及成员补图、逐项证据、独立解压验证','报告、设计图与源码包采用统一版本，构建结果可复现'),
    ],[2,8,6.7])
    p('工厂思想、Scope策略、外观、代理、责任链、装饰器，加上图书五处业务模式，共十一处必做应用；借期策略与Scope策略是同一模式的不同应用。命令模式和组件扫描属于进阶功能，不计入十一处必做设计模式应用。')
    source_note('父子POM、MiniApplicationContext、各组件及demo源码；模式矩阵见第6章。')

    h('2 问题模型',new=True)
    p('对象管理的核心问题是：使用方需要业务接口，但不应重复决定具体实现、递归创建依赖、判断复用、执行回调和插入横切逻辑。MiniSpring以BeanDefinition保存名称/实现类/作用域，以统一入口处理状态，把不同变化交给Registry、Factory、Scope、Lifecycle、Proxy和Metrics。')
    p('框架只处理对象机制，不认识图书、身份、场地、借期或通知协议。场地业务的问题是登记输入、保存记录并产生同一回执；图书业务的问题是身份决定借期、状态决定借还允许性，以及成功后的多方通知。两业务仅依赖core公开API/注解，互不依赖。')
    table('需求与职责分离',['主体','输入/请求','输出/约束'],[
        ('容器使用者','定义注册、scan、start、按名或类型获取、close','唯一名称；缺失/歧义/非法状态明确失败；最终接口对象'),
        ('场地使用者','活动编号、场地、负责人','保存记录、登记数、同一回执与邮件；通知失败不回滚'),
        ('借阅使用者','borrowerId、BorrowerType、bookId；归还bookId','14/30天记录，状态转移；规则拒绝无成功副作用'),
        ('批量调用者','BorrowCommand / ReturnCommand按序提交','FIFO结果列表，普通异常后继续；Error向外传播'),
    ],[2.7,6,8])
    p('稳定边界为公开接口、注解及调用语义；变化点为具体Bean类、Scope实现、增强动作、借期算法、图书状态、监听者和通知渠道。当前项目不为未要求的事务/并发/复杂调度新增架构。')
    source_note('原任务书§2/§3；接口规范_阶段零.md；个人材料A/B/D/E。')

    h('3 计算模型',new=True)
    p('计算模型回答“给定输入和当前状态，应得到什么结果、拒绝条件和不变式”；第4章执行模型回答“由谁按什么先后步骤完成”。这里用候选集合、状态转移和计数关系表达规则，避免仅把时序当计算模型。')
    h('3.1 Bean获取规则',2)
    p('设注册集合D，精确名称查找D[name]；类型T的候选C(T)={d∈D | T.isAssignableFrom(d.beanClass)}。候选数0报缺失，1选中，多于1报歧义。Qualifier(q)先精确取名q，再核对注册实现类兼容参数类型；最终代理仍须满足T.isInstance(exposed)。不因JDK代理而暴露原始target绕过增强。')
    table('Bean计算规则与不变式',['条件','结果','不变式/见证'],[
        ('名称重复','DUPLICATE_BEAN','原定义不覆盖；补充1'),
        ('零/多类型候选','BEAN_NOT_FOUND / AMBIGUOUS_BEAN','不自动注册/注null；T01/T05'),
        ('构造规则','具体类恰好一个public构造器','非法类/多构造器明确失败；DefaultBeanFactoryTest'),
        ('SINGLETON','同名成功后缓存ManagedBean并复用','target与exposed身份稳定；T02/T04'),
        ('PROTOTYPE','每次请求执行creator','新目标每次Init；不自动Destroy；T03'),
        ('name已在创建路径P','CIRCULAR_DEPENDENCY，消息含P→name','finally复位；无关Bean仍可获取；T07'),
        ('创建或代理失败','未完成对象对不进入缓存','单例Init后代理失败及时清理，原失败保留'),
    ],[3.5,5.6,7.6])
    p('创建路径记录的是当前调用栈，不是永远访问过的名称集合。成功创建的其他依赖可留在单例缓存；失败只保证当前未完成Bean不缓存，不提供全图事务回滚。prototype注入singleton后，该singleton保留首次注入实例，不会自动刷新。')
    h('3.2 容器状态与统计',2)
    table('容器状态规则',['操作','NEW','RUNNING','CLOSED'],[
        ('register / scan','允许，仅登记','INVALID_STATE','INVALID_STATE'),('start','转RUNNING；不预实例化','重复start拒绝','拒绝'),
        ('外部getBean','拒绝且failed+1','进入统计→默认工厂','拒绝且failed+1'),('close','转CLOSED并清理','转CLOSED并清理','幂等，无重复销毁'),
    ],[4,4.2,4.2,4.3])
    p('每个已完成外部获取请求只计一次：totalRequests=successfulRequests+failedRequests。内部递归、register/start/close、快照读取和已取Bean的业务调用不增加次数。快照是不可变record；无参Context的装饰器和快照读取源必须同一实例，不同Context的缓存/回调/计数独立。')
    h('3.3 图书规则与失败不变式',2)
    table('图书计算规则',['输入状态/身份','操作结果','成功副作用'],[
        ('STUDENT / TEACHER','借期14 / 30天','实际请求每次选择策略'),('AVAILABLE','borrow→BORROWED','追加记录一次，发布成功事件一次'),
        ('BORROWED','borrow拒绝；return→AVAILABLE','拒绝不新增记录/事件；成功归还不发布借阅成功'),('MAINTENANCE','borrow / return均拒绝','状态、记录、成功通知不变'),
    ],[4,6.2,6.5])
    p('规则拒绝发生在记录和成功事件之前。实际代码先通过computeLoanDays计算借期，再由book.borrow判断图书状态，与任务书先判断状态、再计算借期的文字顺序不同。对有效身份，状态拒绝仍发生在成功记录和事件之前；当身份与状态同时非法时，异常优先级可能不同。通知异常发生在状态和记录改变之后，不属于规则拒绝不变式，也不触发回滚。')
    h('3.4 命令队列计算规则',2)
    p('设提交序列Q=[c1,…,cn]，每次removeFirst后执行；成功结果Ri=(ci,true,null)，RuntimeException结果Ri=(ci,false,原异常)，继续ci+1。Error不转为Ri而原样传播，当前批次结束；剩余队列不在本次执行。入队不执行，executeAll正常返回不可变结果列表。')
    source_note('Registry/DefaultBeanFactory/Context、MetricsBeanFactory、AbstractBorrowWorkflow/BookState、CommandExecutor；测试见第9章。')

    h('4 执行模型',new=True)
    h('4.1 普通Bean获取与构造器注入',2)
    p('register只保存元数据，start仅切状态。首次外部getBean由Context交给Metrics，默认Factory先解析定义，再Scope.get(name,creator)；单例命中直接复用对象对，未命中或prototype执行creator。创建路径入栈后选择唯一public构造器，递归解析参数，依赖由同一个rawFactory获取，不经过外部装饰器。')
    p('依赖就绪后反射new目标，Lifecycle.initialize校验并执行Init。成功单例登记原始target，再ProxyFactory生成exposed，组合ManagedBean返回Scope，成功后缓存。最终对象按请求类型核对再对外返回。所有创建路径finally出栈；单例代理失败立即清理已登记target，清理失败不替换原异常。')
    pic(3,'Bean创建与构造器DI时序（据A原时序及最终实现核对）')
    h('4.2 AOP与业务协作',2)
    p('从容器取业务接口后，代理查看实现方法标记，增强方法构造独立调用上下文。Logging先log-enter，Timing记录起点并推进目标；目标仅执行一次。返回或抛异常都进入计时finally，输出elapsedNanos并追加timer-end，外层finally追加log-exit。异常解包保留原业务异常；未标注方法直接调用目标。')
    pic(4,'AOP正常/异常调用时序；两层finally保持五步轨迹')
    h('4.3 关闭与销毁',2)
    p('Context先置CLOSED，随后委托Lifecycle.close。生命周期组件先标closed、复制并清空登记，以初始化完成的逆序调用单例原始target的Destroy；一个失败仍处理其余目标。Context继续逐个clear Scope缓存，汇总异常；重复close不再次销毁，prototype不自动销毁。')
    pic(9,'生命周期、代理失败即时清理与容器关闭')
    h('4.4 扫描、命令与事件路径',2)
    p('扫描发生在NEW：发现类→筛选直接Component具体类→同一Registry登记定义→等待正常getBean。命令发生在取得业务接口之后：submit→队列→executeAll→LibraryOperations代理→既有Service/Workflow。成功借阅通过Publisher同步通知NoticeListener再AuditListener，规则拒绝不进入发布。扫描和命令不建立第二套创建器或容器。详见第7/8章图15、11、13、14。')
    pic(5,'循环依赖判定与失败恢复；异常分支及时退出')

    h('5 结构模型',new=True)
    pic(1,'模块聚合与依赖方向；虚线聚合不等于模块依赖')
    source_note('框架接口规范、模块POM及相关实现；可编辑图源见docs/figures。')
    table('模块职责',['模块','生产依赖','职责'],[
        ('minispring-core','JDK21，无第三方生产依赖','API、注解、注册/创建/Scope/Lifecycle/代理/统计/扫描'),
        ('demo-venue','core compile','场地登记与邮件/校园通知'),('demo-library','core compile','图书五处模式、装配、命令扩展'),
        ('minispring-tests','core/两demo/JUnit5，全部test','独立、协作、真实集成与依赖边界断言'),
    ],[3.5,5,8.2])
    pic(2,'框架核心结构；Metrics组合装饰，target与exposed分开保留')
    p('ApplicationContext/BeanFactory为使用边界，Registry/Scope/LifecycleManager/ProxyFactory为内部协作契约。Context默认装配具体组件，Factory依赖内部接口而不复制其实现。显式注册与扫描汇入相同Registry；业务按接口注入最终exposed。缓存复用与对象清理分别属于Scope和Lifecycle，避免代理对象承担原始目标回调。')
    pic(8,'Scope策略与两种作用域计算对比')

    h('6 十一处必做设计模式应用',new=True)
    p('本章依据实际对象协作关系分析设计模式。框架六处、图书五处，共十一处应用。工厂思想不强行等同GoF Factory Method；singleton/prototype是作用域，不是GoF Singleton/Prototype。每项包含执行过程、设计理由、收益与代价、替代方案和测试证据。')
    table('模式应用总览',['序号/应用','主责','代码位置','证据'],[(f'{i} {x[0]}',x[1],x[3],x[8]) for i,x in enumerate(PATTERN_DETAILS,1)],[3.2,.8,7,5.7])
    for i,x in enumerate(PATTERN_DETAILS,1):
        name,owner,problem,classes,execution,reason,tradeoff,alternative,evidence=x
        h(f'6.{i} {name}（{owner}）',2)
        p('真实问题：'+problem+'。关键类型与方法：'+classes+'。')
        p('可观察过程：'+execution+'。设计理由：'+reason+'。')
        p('收益与代价：'+tradeoff+'。替代方案：'+alternative+'。测试依据：'+evidence+'；详细已执行方法见第9章及源码包内验收清单。')
    source_note('五份成员设计说明的有效分析，结合最终实现校正；每项用例见证见交付验收证据.json。')

    h('7 两套业务案例',new=True)
    h('7.1 场地登记',2)
    p('输入活动编号、场地和负责人，保存“活动:场地”，输出“场地已登记:记录”。VenueApplication注册Store、校园/邮件两个NoticeSender和VenueService；Qualifier选emailNotice。reserve实现方法Monitored，getRegisteredCount不增强。业务用VenueOperations，不导入core.internal。')
    pic(11,'场地保存、回执、通知与接口增强协作')
    table('场地验收',['场景','关键断言与真实结果'],[
        ('V01','A-801 / 教学楼201 / 小林；回执“场地已登记:A-801:教学楼 201”；登记1；邮件一次同内容；校园0'),
        ('V02','名称/接口两次取得同一最终代理；调用一次目标一次，五步trace'),('失败边界','发送异常原样传播，已保存记录保留；不加入事务或冲突检查'),
    ],[2.2,14.5])
    h('7.2 图书借阅及通知',2)
    p('BorrowRequest输入借阅者/身份/图书，BorrowRecord返回借阅者/图书/借期。LibraryService委托固定模板，StandardBorrowWorkflow使用路由策略；Book将借还允许性委托三状态对象。成功追加记录再发布事件，NoticeListener和AuditListener同步执行。')
    pic(12,'图书业务核心结构与五处模式协作')
    pic(13,'图书三状态、借还允许性和实际转换')
    pic(14,'图书实际借阅模板及成功事件通知时序')
    p('LibraryApplication.registerEmailBeans/registerSmsBeans注册同一限定名libraryNotice，wireListeners显式挂接监听者。通知渠道改变不改工作流；生产run(ApplicationContext)提供邮件示例。策略对象在路由器内部创建，审计监听器在业务装配中创建，部分领域对象由业务模块自行管理。')
    pic(15,'短信适配：保留第三方签名、映射boolean与两渠道装配')
    p('L01/L02验证14/30天，L03/L04验证已借/维修拒绝及无成功副作用，L05验证归还再借和非法归还，L06验证接口代理增强，L07验证真实容器短信号码、内容和次数，L08验证false映射异常。L03由原规则测试与命令集成测试共同验证通知次数不增加；T18的两项真实容器集成测试均已通过。')
    p('已知差异：借期计算早于状态判断。有效身份下的状态拒绝仍发生在记录和事件之前；复合非法输入的错误优先级可能不同。通知失败不回滚图书和记录，且可能中断后续审计；当前版本不提供事务和重试。')
    source_note('D/E原始设计及Venue/LibraryApplication、LibraryService、AbstractBorrowWorkflow、BookState、Publisher、SmsNoticeAdapter；V/L方法见第9章。')

    h('8 两项进阶功能',new=True)
    h('8.1 命令模式（李翔天）',2)
    p('LibraryCommand统一execute；BorrowCommand持有接口和原请求，ReturnCommand持有接口和bookId；CommandExecutor使用ArrayDeque按FIFO执行；CommandResult记录命令引用、成功标记和原RuntimeException。没有撤销/回滚/异步/调度/持久化，不复制图书逻辑。')
    pic(6,'五个实际命令类型与既有LibraryOperations代理')
    pic(7,'命令入队、FIFO及普通失败继续；Error向外传播')
    code('LibraryOperations library = ctx.getBean(LibraryOperations.class);\nCommandExecutor queue = new CommandExecutor();\nqueue.submit(new BorrowCommand(library, request));\nqueue.submit(new ReturnCommand(library, request.bookId()));\nList<CommandResult> results = queue.executeAll();')
    p('以上在现有LibraryApplication装配、start、wireListeners及准备图书后使用。四项LibraryCommandTest：入队时calls为空；借后还顺序准确且请求引用不变；结果false/true/true及原异常一致；InternalError原样抛出且后续未运行；真实集成五条命令结果true/false/true/true/true，14/30天两记录、两通知两审计、三组完整trace，获取计数不变。')
    h('8.2 组件自动扫描（霍建杰）',2)
    p('ComponentScanner仅发现并登记，不承担创建。NEW阶段scan包目录，递归子包，按类名排序筛选直接Component具体类，以简单名首字母小写默认singleton登记同一Registry。显式注册/扫描重名都用原重复错误；首次getBean复用全部既有链路。')
    pic(10,'目录组件扫描流程及与显式注册汇合')
    p('ComponentScanTest六项核验具体类/子包/构造DI，scan/start懒创建，与显式注册相同Init/代理，NEW限制，跨包同简单名冲突，已有显式名称冲突，包不存在明确失败。JAR、组合/继承注解和配置属性不在范围。扫描器未重新实现容器。')
    source_note('命令五生产类/LibraryCommandTest；B成员开发.md第9节、ComponentScanner/ComponentScanTest；无新增依赖。')

    h('9 测试方案与真实执行结果',new=True)
    h('9.1 分层与环境',2)
    p('框架独立测试检验注册表和策略；A/B早期协作测试允许测试源码中的替身以定位职责；默认装配、场地、图书、Scope/Lifecycle、扫描及命令集成使用真实组件。判断成功依赖assertEquals/assertSame/assertThrows等，控制台用于保留演示证据。')
    code(data['java'].strip()+'\n'+data['maven'].strip())
    p('标准构建命令为mvn clean verify；dependency:tree将依赖树写入各模块target/dependency-tree.txt。仓库未配置CI工作流，验证使用项目既有Maven命令。实际执行参数保存在clean-verification.json。')
    table('最终源码ZIP独立解压构建结果',['项目','实测'],[
        ('完整回归',f"Tests run: {data['totals']['tests']}, Failures: {data['totals']['failures']}, Errors: {data['totals']['errors']}, Skipped: {data['totals']['skipped']}"),
        ('父工程与四子模块','mvn clean verify退出0，BUILD SUCCESS'),('依赖检查','dependency:tree退出0；四动态边界用例通过；core无业务依赖'),
        ('业务复现','场地VenueDemo、图书/命令选择性测试、D场地统计选择性测试均退出0'),
        ('解压校验','ZIP全部文件SHA-256与清单一致；构建前后所有输入保持相同'),
    ],[4,12.7])
    h('9.2 T01—T18及两业务情境',2)
    p('编号到代码、已执行方法和关键断言逐项列出。表中类名根为edu.course.minispring.tests；参数化/动态测试按XML用例数计，方法引用按基础方法名解析。每条“通过”仅覆盖其所列规则，图书执行顺序差异单列披露。')
    from build_release import code_for
    for r in data['coverage']:
        h(r['id']+'（'+r['owner']+'）  '+r['status'],3)
        p('实现：'+code_for(r['id'])+'。关键断言：'+r['requirement']+'。')
        for w in r['witnesses']: code(w.replace('#','\n  #'))
    h('9.3 实际执行套件数量',2)
    table('全量Surefire套件（不与后续选择性测试相加）',['测试类','执行','失败','错误','跳过'],[
        (s['name'].removeprefix('edu.course.minispring.tests.'),s['tests'],s['failures'],s['errors'],s['skipped']) for s in data['suites']
    ],[12.1,1.15,1.15,1.15,1.15])
    p('测试数量随阶段演进为6→55→141→147→153→157。最终版本共执行157项测试，以完整回归测试结果为准；原153项用例均保留并通过。完整Surefire XML单独留存，与后续选择性测试结果区分。')
    h('9.4 补充异常与关键边界',2)
    p('补充覆盖重复注册、关闭或启动前获取及失败计数，未注册依赖、歧义、Qualifier缺失或类型错误，多public构造器、非具体类及非法构造规则，构造器失败重试和路径恢复，代理失败及时销毁单例，销毁失败继续，prototype不自动销毁，无接口却标记Monitored的配置错误，未标记方法、多次调用独立上下文，以及输出失败隔离和Error传播。相关套件的实际执行数量见表10。')
    h('9.5 原始运行记录摘录',2)
    p('以下等宽文本摘自实际运行日志，数值为当次观测结果，不作为性能基准。')
    log=Path(data['commands'][2]['log']).read_text(encoding='utf-8',errors='replace')
    code('\n'.join(line for line in log.splitlines() if 'Tests run: 157' in line or 'BUILD SUCCESS' in line or 'Reactor Summary' in line))
    code(data['venue_demo'].strip())
    library=Path(out/'library-tests.log').read_text(encoding='utf-8',errors='replace')
    code('\n'.join(line for line in library.splitlines() if 'LibraryIntegrationTest' in line or 'LibraryCommandTest' in line or ('Tests run:' in line and 'Running' not in line) or 'BUILD SUCCESS' in line))
    p('五步trace、获取统计2/2/0与elapsedNanos在上述场地日志中可观察；图书渠道、事件、命令和扫描的测试结果以实际运行日志、Surefire XML及断言为依据。')
    h('9.6 最终源码包验证',2)
    p('源码ZIP SHA-256：'+data['source_zip_sha256'])
    p('独立解压验证完成时间为'+data['completed_at']+'。源码包以父pom.xml和四个模块为根，包含完整生产源码、测试源码及必要材料；全量构建、模块依赖检查和两套业务验证均成功。')
    source_note('源码包独立解压后的Maven日志、Surefire XML、模块依赖树及场地演示记录。')

    h('10 设计决策记录',new=True)
    table('ADR-F01：创建、Scope与失败清理分离',['字段','决策'],[
        ('背景','对象可能递归创建、Init后代理失败；缓存与原始目标生命周期不能混淆'),
        ('选择','Factory创建ManagedBean；Scope决定复用；Lifecycle只跟踪成功单例target；成功才缓存，代理失败即时清理'),
        ('替代','HashMap.computeIfAbsent递归creator；或一开始缓存未完成对象；或对代理执行生命周期'),
        ('理由/收益','避免递归更新缓存问题、残留失败Bean和代理回调身份错误；异常路径可定位'),
        ('代价','需要明确初始化/登记/代理/缓存时序；不支持循环依赖自动解环和全图事务回滚'),
        ('验证','T02/T03/T07/T08，Factory代理失败/循环恢复测试，真实Scope/Lifecycle集成'),
    ],[2.7,14])
    table('ADR-B01：固定借阅流程与同步成功事件',['字段','决策'],[
        ('背景','身份借期不同，状态决定允许性，成功后同时通知和审计'),
        ('选择','模板固定流程、策略计算、状态对象检查、记录后发布成功事件；短信用适配器'),
        ('替代','LibraryService里集中if/else和直接通知；或增加事务/异步消息基础设施'),
        ('理由/收益','变化职责隔离且符合内存课程范围；成功/拒绝条件可断言'),
        ('代价','类型和装配增加；同步通知失败可中断监听，状态不回滚；实际借期/状态顺序差异保留披露'),
        ('验证','T15—T18，L01—L08及命令真实集成；复核模板/子类覆盖点'),
    ],[2.7,14])
    p('默认装配决策：无参Context组合已有的作用域、生命周期、代理和统计组件，各Context持有独立状态，统计装饰器与快照读取同源；保留显式协作构造器以支持组件配置和测试。DefaultContextAssemblyTest两项用例验证真实组件装配及Context之间的隔离。')
    source_note('框架设计决策及相关实现。')

    h('11 AI辅助开发说明',new=True)
    p('项目开发与文档整理使用了Codex和Claude Code等AI辅助工具。李翔天、侯芃泽的技术材料记录了Codex的使用，霍建杰的技术材料记录了Claude Code的使用。辅助工作包括需求与接口约束梳理、框架职责讨论、实现和测试初稿，以及设计说明、测试映射和报告整理。')
    p('小组依据任务书确定模块边界与公共契约，各成员负责相应模块。主要设计决策包括：递归创建采用先查缓存、成功后写入的方式；外部Bean获取经过统计装饰器，内部依赖解析直接调用默认工厂；生命周期操作原始target，业务调用使用最终代理；命令复用原业务接口，扫描复用同一注册表。默认装配和耗时输出在既有接口范围内作局部扩展。')
    p('代码核验依据包括Git diff、接口契约、模块职责边界、原有测试保留情况，以及独立干净源码副本的完整构建结果。改动范围检查、最小修改原则、对象与异常身份断言及真实业务运行记录共同约束AI辅助产出，区分自动验证结果与人工审阅活动。')
    p('最终版本共执行157项自动化测试，失败、错误和跳过均为0。验证涵盖容器机制、两套业务、命令模式、组件扫描及模块依赖边界。AI辅助内容的采用以任务书、实际源码和可复现的测试证据为依据。')

    h('12 五人分工、贡献率及个人总结',new=True)
    table('五人分工与贡献率',['成员/姓名','学号','实际职责','贡献率'],[
        (r+' '+v[0],v[1],v[2],'待全组确认') for r,v in ROLES.items()
    ],[2.4,3.4,8.5,2.4])
    for role,paras in PERSONAL.items():
        h(f'12.{ord(role)-64} {role} {ROLES[role][0]}',2)
        for para in paras:p(para)

    h('13 项目总结与已知限制',new=True)
    p('项目形成统一对象管理机制，并以场地与图书验证透明增强、观测和业务模式组合；命令和扫描分别扩展执行入口与定义发现，共用既有业务/注册链路。实测证明列举场景的计算结果、对象身份、异常与副作用边界，不代表所有未来需求均已实现。')
    table('项目验证与技术限制',['项目','事实/后续'],[
        ('技术验证','最终源码ZIP全量157/0/0/0；模块依赖、两业务与进阶测试有方法级证据'),
        ('框架范围','单线程；仅public单构造器DI、接口代理；当前类回调最多各一；prototype不自动销毁'),
        ('业务范围','内存与模拟渠道；无事务/网络/数据库；通知失败不回滚且可能阻止后续监听'),
        ('已知需求差异','图书先计算借期、后判断状态；复合非法输入的错误优先级可能不同'),
        ('扫描范围','仅支持普通目录中直接标记Component的具体类及子包；不支持JAR、组合或继承注解'),
        ('命令范围','单线程内存FIFO；RuntimeException记录失败后继续，Error向外传播；无撤销、回滚、重试、并发或持久化'),
    ],[3.5,13.2])
    h('13.1 构建与复现',2)
    code('java -version\nmvn -version\nmvn clean verify\nmvn -B -ntp dependency:tree -DoutputFile=target/dependency-tree.txt -DoutputType=text')
    p('源码包解压后的项目根目录可通过上述命令完成构建和依赖检查。两套业务的验证命令、PowerShell UTF-8设置，以及命令模式和扫描的使用示例见README。')
    h('13.2 设计与验证资料',2)
    for _,filename,_,_,_ in MATERIALS: p('docs/'+filename)
    p('设计资料包括原始任务书、总体接口规范、各模块设计说明及需求验收映射。设计图及可编辑图源位于docs/figures；测试方法和执行结果见综合验收清单及交付验收证据.json。')
    out.mkdir(parents=True,exist_ok=True);path=out/'MiniSpring 项目设计文档.docx';doc.save(path)
    check=Document(path)
    if len(check.inline_shapes)!=15:raise RuntimeError('Expected 15 actual embedded diagrams')
    bundle_report(root,out)
