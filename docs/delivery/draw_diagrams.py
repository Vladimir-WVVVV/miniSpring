"""Editable Pillow-based technical diagrams, grounded in existing A/B Mermaid + final code.

Coordinates and arrow routes are exported as diagram-specs.json alongside the PNGs.
No browser service, Java code, or project dependency is required.
"""
from pathlib import Path
import json, math, os
from PIL import Image, ImageDraw, ImageFont

FIGURE_ORDER = [3, 4, 9, 5, 1, 2, 8, 11, 12, 13, 14, 15, 6, 7, 10]
FIGURE_NUMBERS = {source_id: i for i, source_id in enumerate(FIGURE_ORDER, 1)}

def diagrams(folder):
    folder=Path(folder); folder.mkdir(parents=True,exist_ok=True)
    specs=[]
    def node(x,y,w,h,t): return [x,y,w,h,t]
    def graph(num,title,nodes,edges,note,height=1120):
        specs.append(dict(number=num,title=title,kind='graph',nodes=nodes,edges=edges,note=note,height=height))
    def flow(num,title,steps,note):
        specs.append(dict(number=num,title=title,kind='flow',steps=steps,note=note,height=140+len(steps)*145+110))
    def seq(num,title,actors,messages,note):
        specs.append(dict(number=num,title=title,kind='sequence',actors=actors,messages=messages,note=note,height=290+len(messages)*105))

    graph(1,'模块结构与静态依赖',[
        node(450,100,900,100,'minispring-project（packaging=pom）\n父POM统一版本并聚合四模块'),
        node(50,390,380,120,'minispring-core\n仅依赖 JDK 21'),
        node(525,390,360,120,'demo-venue'),node(965,390,360,120,'demo-library'),
        node(1400,390,350,150,'minispring-tests\n三模块 + JUnit 5\ntest作用域'),
    ],[
        ([[620,200],[240,390]],'聚合','dash'),([[800,200],[705,390]],'聚合','dash'),
        ([[1050,200],[1145,390]],'聚合','dash'),([[1230,200],[1575,390]],'聚合','dash'),
        ([[705,510],[705,625],[240,625],[240,510]],'compile','solid'),
        ([[1145,510],[1145,740],[150,740],[150,510]],'compile','solid'),
        ([[1575,510],[1575,850],[335,850],[335,510]],'test：依赖 core','solid'),
        ([[1400,450],[1325,450]],'test','solid'),
        ([[1480,510],[1480,950],[805,950],[805,510]],'test：依赖 venue','solid'),
    ],'虚线表示父工程聚合，实线箭头从依赖方指向被依赖方。两个业务互不依赖；core 无业务或第三方生产依赖。')

    graph(2,'框架核心结构与对象身份',[
        node(630,100,540,100,'MiniApplicationContext\n统一入口 / 状态 / 默认真实装配'),
        node(630,280,540,100,'MetricsBeanFactory : BeanFactory\n装饰 raw；快照读取同一实例'),
        node(630,480,540,100,'DefaultBeanFactory : BeanFactory\n定义查找 / 反射 / 内部递归DI'),
        node(30,100,460,100,'显式 register / ComponentScanner\n只登记到同一 Registry'),
        node(30,480,460,100,'BeanDefinitionRegistry\nBeanDefinition 名称 / 实现类 / Scope'),
        node(30,790,460,130,'Scope\nSingletonScope：缓存 ManagedBean\nPrototypeScope：每次 creator'),
        node(630,790,540,130,'DefaultLifecycleManager\ninitialize / registerSingleton\n只登记和销毁原始 target'),
        node(1300,790,470,130,'JdkProxyFactory\n原始 target → 最终 exposedObject'),
        node(1300,480,470,130,'ManagedBean\ntarget + exposedObject\nScope保存对象对，对外返回 exposed'),
    ],[
        ([[900,200],[900,280]],'外部 getBean','solid'),([[900,380],[900,480]],'委托一次','solid'),
        ([[260,200],[260,480]],'定义登记','solid'),([[630,530],[490,530]],'查定义','solid'),
        ([[700,580],[260,790]],'get(name, creator)','solid'),([[900,580],[900,790]],'初始化与单例登记','solid'),
        ([[1080,580],[1535,790]],'初始化后代理','solid'),([[1170,530],[1300,530]],'返回','solid'),
    ],'内部DI直接走 DefaultBeanFactory，不重复统计。缓存保存 target/exposed 对；生命周期操作 target；业务依赖使用最终接口代理。')

    seq(3,'Bean创建与构造器依赖注入时序',
        ['调用方 / Context','Metrics','Factory','Scope','Life / Proxy'],[
        (0,1,'RUNNING 外部 getBean(业务接口)'), (1,2,'委托一次，按注册实现类查定义'),
        (2,3,'get(name, creator)：命中则直接返回对象对'), (3,2,'未命中：执行 creator'),
        (2,2,'路径入栈；唯一 public 构造器解析参数'),
        (2,2,'按类型 / Qualifier 递归 raw.getBean（不经Metrics）'),
        (2,2,'依赖同样走 Scope / 生命周期 / 代理后注入'),
        (2,4,'反射创建 target；initialize(target)'),
        (2,4,'成功单例 registerSingleton(target)，再创建代理'),
        (2,2,'准备返回ManagedBean；finally 创建路径出栈'),
        (2,3,'creator返回完整对象对；单例Scope成功后缓存'),
        (3,2,'返回 ManagedBean(target, exposed)'),
        (2,1,'核对 exposed 与请求类型兼容；成功 / 原失败'),
        (1,0,'成功+1 或失败+1；返回最终引用或继续抛出'),
    ],'代理失败：单例立即 destroySingleton；清理错误作为 suppressed 保留原异常；creator失败不缓存。prototype不登记自动销毁。')

    seq(4,'AOP正常与异常业务调用时序',
        ['调用方','JDK Proxy','Logging','Timing','业务target'],[
        (0,1,'业务接口.borrow / reserve；实现方法 @Monitored'),
        (1,2,'本次独立 MethodInvocation.proceed'),
        (2,3,'trace: log-enter；进入内层'),
        (3,4,'trace: timer-start → target；反射目标一次'),
        (4,3,'分支一：原返回值；分支二：解包后的原业务异常'),
        (3,3,'finally：复用 elapsedNanos 输出（失败隔离）'),
        (3,2,'finally：trace timer-end'),
        (2,1,'finally：trace log-exit'),
        (1,0,'同一返回值 / 同一业务异常原样传播'),
        (0,1,'未标记方法：不进入两拦截器'),
        (1,4,'直接调用原始目标'),
    ],'五步 trace 固定为 log-enter / timer-start / target / timer-end / log-exit。业务方法调用不增加 Bean 获取统计。')

    flow(5,'循环依赖检测与失败恢复',[
        '创建 name 前检查 creationPath 是否已含 name',
        '已含：抛 CIRCULAR_DEPENDENCY，完整路径如 a → b → a',
        '未含：addLast(name)，解析构造器及所有依赖',
        '成功：初始化 / 单例登记 / 代理 → ManagedBean；Scope才缓存',
        '创建失败：不返回完整对象对，不写缓存；代理失败及时清理单例',
        'finally：removeLast；无论成功或失败均恢复创建标记',
        '后续无关Bean可获取；失败Bean可再次尝试，不残留伪循环',
    ],'图示两个分支：发现循环立即抛出；只有未循环的创建进入入栈/try/finally。已成功创建的其他依赖不自动回滚。')

    graph(6,'命令模式结构：复用现有业务代理',[
        node(90,100,550,120,'CommandExecutor\nArrayDeque FIFO / executeAll'),
        node(1050,100,600,120,'CommandResult（record）\ncommand / successful\nfailure: RuntimeException'),
        node(590,380,620,100,'LibraryCommand\nexecute(): void'),
        node(80,630,650,110,'BorrowCommand\n持有 LibraryOperations + BorrowRequest'),
        node(1050,630,650,110,'ReturnCommand\n持有 LibraryOperations + bookId'),
        node(580,930,650,100,'LibraryOperations（容器取得的最终代理）\n→ LibraryService → 既有规则/事件/通知'),
    ],[
        ([[365,220],[365,430],[590,430]],'调用 execute','solid'),
        ([[640,160],[1050,160]],'逐条产生执行结果','solid'),
        ([[405,630],[405,520],[720,520],[720,480]],'实现','dash'),
        ([[1375,630],[1375,520],[1080,520],[1080,480]],'实现','dash'),
        ([[405,740],[405,980],[580,980]],'borrow(request)','solid'),
        ([[1375,740],[1375,980],[1230,980]],'returnBook(bookId)','solid'),
    ],'命令只封装调用与参数；不复制借还规则，不重新获取Bean，不建立第二套容器。')

    flow(7,'FIFO命令执行与失败后继续',[
        'submit(command)：仅 addLast；尚不调用业务',
        'executeAll：队列非空时 removeFirst，按提交顺序取一条',
        'command.execute()：Borrow / Return 直接调用 LibraryOperations',
        '正常：追加 successful=true、failure=null 的 CommandResult',
        'RuntimeException：追加 successful=false 和原异常，再执行下一条',
        'Error：不捕获，当前批次中止；后续命令本次未执行',
        '队列耗尽：返回 List.copyOf(results)；再次执行为空结果',
    ],'图为主流程与异常分支说明：成功或RuntimeException均回到取队首；Error直接向调用方传播，不转为普通失败结果。')

    graph(8,'作用域策略及singleton/prototype对比',[
        node(80,150,550,130,'Scope.get(name, creator)\n统一返回 ManagedBean'),
        node(950,100,730,180,'SingletonScope\n缓存命中：返回同一对象对\n未命中：创建成功后再写入\n失败不缓存；可递归创建其他Bean'),
        node(950,420,730,180,'PrototypeScope\n每次调用 creator → 新 target/exposed\n不保留对象引用，不登记自动销毁'),
        node(110,760,1570,190,'共同创建链：反射/DI → initialize(target) → 单例登记 → proxy → ManagedBean\n单例持有首次注入的原型；不会随以后获取自动刷新\nsingleton/prototype 是作用域语义，不是 GoF Singleton/Prototype 模式'),
    ],[([[950,185],[630,185]],'实现Scope','dash'),([[950,510],[780,510],[780,240],[630,240]],'实现Scope','dash')],
        '生命周期只登记成功初始化的单例原始目标。Scope.clear释放缓存引用，不承担业务销毁回调。')

    flow(9,'生命周期与容器关闭',[
        '反射构造target；校验当前类至多各一个 public无参void Init/Destroy',
        'initialize成功后：单例registerSingleton（按完成顺序），再生成代理',
        '代理失败：destroySingleton先移除登记再销毁；原失败保留',
        'Context.close：先转CLOSED；重复close不重复清理',
        'Lifecycle.close：置closed，复制并清空登记；按快照逆序销毁target',
        '销毁失败：继续剩余清理，首失败cause，其余suppressed',
        'Context随后逐Scope.clear；汇总清理异常；prototype不自动Destroy',
    ],'正常初始化与关闭是不同时间段；代理失败走即时清理分支，不等待关闭。关闭时生命周期失败仍继续释放Scope缓存。')

    flow(10,'组件自动扫描：发现与创建分离',[
        'NEW 状态 context.scan(basePackage)，否则 INVALID_STATE',
        'ComponentScanner 将包名转路径，读取 file资源目录',
        '递归目录，按类名排序；只选直接 @Component 的具体类',
        '简单名首字母小写为名称，ScopeType.SINGLETON',
        '构造 BeanDefinition，登记同一个 Registry；重名明确失败',
        'scan不创建目标；start也不预创建单例',
        '首次getBean复用既有 Scope / DI / 生命周期 / 代理 / 外部统计',
    ],'支持普通编译输出目录，不支持JAR/组合注解/继承注解。6项扫描测试验证子包、DI、代理/Init及状态/重名/缺包。')

    seq(11,'场地登记对象协作',
        ['调用方','Venue代理','VenueService','VenueStore','EmailNotice'],[
        (0,1,'取得VenueOperations后 reserve(a,room,owner)'),
        (1,2,'日志/计时增强；目标 reserve 一次'),
        (2,3,'保存 a + ":" + room；登记数+1'),
        (2,2,'receipt = "场地已登记:" + 已保存记录'),
        (2,4,'send(owner,receipt)，Qualifier选择emailNotice'),
        (4,2,'成功返回；若通知异常，已保存记录不回滚'),
        (2,0,'经两层finally返回同一回执或原业务异常'),
    ],'VenueApplication同时注册校园和邮件候选。未标记getRegisteredCount不走增强链；业务调用本身不计Bean获取次数。')

    graph(12,'图书业务核心结构',[
        node(560,100,680,100,'LibraryOperations ← LibraryService\nborrow / returnBook；容器接口代理'),
        node(60,360,750,150,'AbstractBorrowWorkflow.borrow(final)\nStandardBorrowWorkflow.computeLoanDays\n→ BorrowPolicyRouter → 学生14 / 教师30'),
        node(1000,360,730,150,'LibraryStore / Book\nBookState：Available / Borrowed / Maintenance\n记录与状态；returnBook委托状态'),
        node(60,730,750,170,'DefaultBorrowEventPublisher\nBorrowSucceededEvent\n同步通知 NoticeListener / AuditListener'),
        node(1000,730,730,170,'NoticeSender\nEmailNoticeSender / SmsNoticeAdapter\n同名libraryNotice选择渠道'),
    ],[
        ([[680,200],[435,360]],'borrow委托','solid'),([[1160,200],[1365,360]],'returnBook','solid'),
        ([[810,435],[1000,435]],'状态/记录','solid'),
        ([[435,510],[435,730]],'成功发布一次','solid'),
        ([[810,815],[1000,815]],'通知','solid'),
    ],'继承用于模板可变步骤，状态用于借还允许性，策略用于借期计算；命令扩展在LibraryOperations外层复用，不改此结构。')

    graph(13,'图书状态转换与拒绝规则',[
        node(80,300,640,170,'AvailableState / AVAILABLE\nborrow：允许\nreturnBook：拒绝'),
        node(1060,300,640,170,'BorrowedState / BORROWED\nborrow：拒绝\nreturnBook：允许'),
        node(540,750,720,170,'MaintenanceState / MAINTENANCE\nborrow与returnBook均拒绝\n没有公开维修完成转换流程'),
    ],[
        ([[720,350],[1060,350]],'borrow成功','solid'),
        ([[1060,445],[900,610],[400,610],[400,470]],'returnBook成功','solid'),
    ],'规则拒绝不新增成功记录或事件；通知异常发生在成功变更之后，不属于规则拒绝不变式，且不提供事务回滚。')

    seq(14,'借阅、状态及成功事件通知',
        ['Library代理','Workflow','Store / Book','Publisher','Notice / Audit'],[
        (0,1,'borrow(request)，两层增强内目标一次'),
        (1,2,'findBook(request.bookId)'),
        (1,1,'computeLoanDays：STUDENT14 / TEACHER30'),
        (1,2,'book.borrow：当前状态允许才转BORROWED'),
        (1,2,'成功后 addRecord(record)'),
        (1,3,'publish(new BorrowSucceededEvent(record))'),
        (3,4,'先 NoticeListener（邮件或短信）'),
        (3,4,'再 AuditListener：追加同一记录'),
        (1,0,'返回BorrowRecord；拒绝则不追加记录/事件'),
    ],'实际先计算借期后判定状态，与任务书先判状态文字不同，按组长决定保留披露。通知异常不回滚，可能中断后续监听。')

    graph(15,'短信适配器与通知渠道替换',[
        node(100,100,700,140,'NoticeListener\n@Qualifier("libraryNotice") NoticeSender\nsend(recipient,message)'),
        node(100,440,700,160,'EmailNoticeSender : NoticeSender\n记录发件对象 / 内容 / 次数\n内存演示，不连接邮件网络'),
        node(1000,100,700,140,'SmsNoticeAdapter : NoticeSender\n组合 LegacySmsClient\nsend → pushText'),
        node(1000,440,700,160,'final LegacySmsClient\npushText(String phone,String text):boolean\n保留原签名与调用次数'),
        node(300,820,1200,140,'pushText返回true：send正常完成\n返回false：抛 NotificationFailedException（不改业务借阅状态）'),
    ],[
        ([[450,240],[450,440]],'邮件配置','solid'),
        ([[800,170],[1000,170]],'短信配置','solid'),
        ([[1350,240],[1350,440]],'参数原样映射，一次','solid'),
        ([[1350,600],[1350,820]],'解释boolean','solid'),
    ],'LibraryApplication分别registerEmailBeans/registerSmsBeans，不在同一Context重复注册同名渠道。T18两项实际容器测试验证渠道替换。')

    # Draw failure paths as branches, never as steps followed by success.
    specs[4].update(kind='graph',height=1320,nodes=[
        node(100,120,950,110,'createBean(name)：路径是否已含 name？'),
        node(1230,120,500,150,'是：抛循环异常\n完整路径 a → b → a\n本次尚未入栈'),
        node(100,370,950,110,'否：路径入栈；try内构造 / DI / Init / 代理'),
        node(100,650,950,150,'成功：准备返回完整ManagedBean\n失败：代理失败及时清理已初始化单例，不缓存'),
        node(100,950,950,110,'finally：路径removeLast，创建标记恢复'),
        node(1230,950,500,150,'调用者收到原失败\n仍可获取无关正常Bean\n失败Bean可重试'),
    ],edges=[
        ([[1050,175],[1230,175]],'是','solid'),
        ([[575,230],[575,370]],'否','solid'),
        ([[575,480],[575,650]],'成功或抛异常','solid'),
        ([[575,800],[575,950]],'始终执行','solid'),
        ([[1050,1005],[1230,1005]],'失败上抛','solid'),
    ],note='循环分支不继续创建。已入栈调用均经finally恢复；成功对象对在creator完成后才由Scope缓存，其他已成功依赖不做事务回滚。')
    specs[6].update(kind='graph',height=1420,nodes=[
        node(60,120,720,110,'submit：仅addLast，不执行'),
        node(60,370,720,110,'executeAll：队列是否为空？'),
        node(1080,370,650,110,'空：返回 List.copyOf(results)'),
        node(60,630,720,110,'非空：removeFirst → command.execute()'),
        node(30,930,500,150,'正常\n结果successful=true\nfailure=null'),
        node(630,930,500,150,'RuntimeException\n结果successful=false\nfailure为原异常'),
        node(1230,930,500,150,'Error\n原样传播，中止本批次\n不转普通失败结果'),
    ],edges=[
        ([[420,230],[420,370]],'稍后显式executeAll','solid'),
        ([[780,425],[1080,425]],'是','solid'),
        ([[420,480],[420,630]],'否','solid'),
        ([[250,740],[250,930]],'成功','solid'),
        ([[560,740],[880,930]],'普通失败','solid'),
        ([[780,685],[1480,685],[1480,930]],'严重错误','solid'),
        ([[280,1080],[280,1210],[15,1210],[15,425],[60,425]],'继续下一条','solid'),
        ([[880,1080],[880,1270],[900,1270],[900,535],[600,535],[600,480]],'继续下一条','solid'),
    ],note='Error分支不回到循环；后续命令本次未执行。命令直接调用已有LibraryOperations，执行器不承担借期、状态或通知逻辑。')
    specs[8].update(kind='graph',height=1350,nodes=[
        node(80,120,1060,110,'构造target → 校验Init/Destroy → initialize成功'),
        node(80,370,1060,110,'单例registerSingleton(target) → 创建代理'),
        node(1270,370,460,190,'代理失败分支\n先移除登记再Destroy\n清理失败suppressed\n保留原异常，不缓存'),
        node(80,650,1650,120,'关闭阶段：Context先置CLOSED；Lifecycle先closed并复制/清空登记'),
        node(80,890,1650,120,'按初始化完成逆序Destroy原始target；单次失败仍继续，异常汇总'),
        node(80,1130,1650,100,'继续Scope.clear释放缓存引用；重复close不重复销毁'),
    ],edges=[
        ([[610,230],[610,370]],'仅单例登记','solid'),
        ([[1140,425],[1270,425]],'失败','solid'),
        ([[610,480],[610,650]],'成功Bean在之后close时清理','solid'),
        ([[905,770],[905,890]],'逆序清理','solid'),
        ([[905,1010],[905,1130]],'即使回调失败仍继续','solid'),
    ],note='prototype创建仍执行Init但不登记自动Destroy；scope清缓存不负责回调。每类最多一个Init与一个Destroy，均为public无参void。')
    for spec in specs: spec['figure_number']=FIGURE_NUMBERS[spec['number']]
    (folder/'diagram-specs.json').write_text(json.dumps(specs,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    for spec in specs: render(spec,folder/f"{spec['number']:02d}.png")
    return [folder/f'{i:02d}.png' for i in range(1,len(specs)+1)]


def render(s,path):
    fontfile=os.environ.get('MINISPRING_REPORT_FONT','C:/Windows/Fonts/msyh.ttc')
    font=ImageFont.truetype(fontfile,28); small=ImageFont.truetype(fontfile,25); title=ImageFont.truetype(fontfile,37)
    width=1800; height=s['height']; im=Image.new('RGB',(width,height),'white'); d=ImageDraw.Draw(im)
    ink='#17324a'; accent='#346a88'
    def wrapped(text,maxwidth,f):
        result=[]
        for line in text.split('\n'):
            chunk=''
            for c in line:
                if chunk and d.textlength(chunk+c,font=f)>maxwidth: result.append(chunk);chunk=c
                else: chunk+=c
            result.append(chunk)
        return result
    def textblock(text,x,y,w,f=font,center=False):
        lines=wrapped(text,w,f); spacing=f.size+13
        for line in lines:
            xx=x+(w-d.textlength(line,font=f))/2 if center else x
            d.text((xx,y),line,font=f,fill=ink); y+=spacing
        return len(lines)*spacing
    def box(n):
        x,y,w,h,t=n; bf=font; lines=wrapped(t,w-34,bf); hh=len(lines)*(bf.size+13)
        if hh>h-8:
            bf=ImageFont.truetype(fontfile,24);lines=wrapped(t,w-34,bf);hh=len(lines)*(bf.size+13)
        if hh>h-8: raise ValueError(f'Box text overflow: {s["number"]}: {t}')
        d.rounded_rectangle((x,y,x+w,y+h),radius=12,fill='#eef4f8',outline=accent,width=3)
        textblock(t,x+17,y+(h-hh)/2,w-34,bf,center=True)
    def arrow(points,label='',kind='solid'):
        for a,b in zip(points,points[1:]):
            if kind=='dash':
                length=math.dist(a,b)
                for i in range(0,int(length),22):
                    t1=i/length;t2=min(i+11,length)/length
                    d.line((a[0]+(b[0]-a[0])*t1,a[1]+(b[1]-a[1])*t1,a[0]+(b[0]-a[0])*t2,a[1]+(b[1]-a[1])*t2),fill=accent,width=3)
            else: d.line([tuple(a),tuple(b)],fill=accent,width=3)
        a,b=points[-2:]; angle=math.atan2(b[1]-a[1],b[0]-a[0]); d.polygon([tuple(b)]+[(b[0]-16*math.cos(angle+x),b[1]-16*math.sin(angle+x)) for x in [-.45,.45]],fill=accent)
        if label:
            # Put labels on the longest segment, with white backing for clarity.
            a,b=max(zip(points,points[1:]),key=lambda ab:math.dist(*ab)); x=(a[0]+b[0])/2;y=(a[1]+b[1])/2
            tw=d.textlength(label,font=small);x=max(tw/2+25,min(x,width-tw/2-25))
            d.rectangle((x-tw/2-8,y-35,x+tw/2+8,y-2),fill='white');d.text((x-tw/2,y-35),label,font=small,fill=ink)
    d.text((40,22),f"图 {s['figure_number']}  {s['title']}",font=title,fill=ink)
    if s['kind']=='graph':
        # Draw lines first so rectangles mask unrelated crossing endpoints.
        for points,label,kind in s['edges']: arrow(points,label,kind)
        for n in s['nodes']: box(n)
    elif s['kind']=='flow':
        for i,t in enumerate(s['steps']):
            y=120+i*145; box([150,y,1500,108,f'{i+1:02d}  {t}'])
            if i<len(s['steps'])-1: arrow([[900,y+108],[900,y+145]])
    else:
        xs=[170+i*1460/(len(s['actors'])-1) for i in range(len(s['actors']))]
        for x,t in zip(xs,s['actors']):
            box([x-160,110,320,90,t]);d.line((x,200,x,height-110),fill='#bdccd7',width=2)
        for i,(a,b,t) in enumerate(s['messages']):
            y=275+i*105
            if a==b:
                arrow([[xs[a],y],[xs[a]+50,y],[xs[a]+50,y+27],[xs[a],y+27]])
                # Long self-call labels use the full figure width above the message.
                tx=max(40,min(xs[a]-400,850)); textblock(t,tx,y-59,900,small)
            else:
                lo=min(xs[a],xs[b]);hi=max(xs[a],xs[b]); available=hi-lo-28
                lines=wrapped(t,max(available,600),small)
                # Short lane distances use centered annotation spanning adjacent lanes.
                tw=max(available,600);tx=max(40,min((lo+hi-tw)/2,width-tw-40))
                for j,line in enumerate(lines):
                    ww=d.textlength(line,font=small);xx=tx+(tw-ww)/2;yy=y-68+j*32
                    d.rectangle((xx-5,yy,xx+ww+5,yy+32),fill='white');d.text((xx,yy),line,font=small,fill=ink)
                arrow([[xs[a],y],[xs[b],y]])
    textblock(s['note'],40,height-90,width-80,small)
    im.save(path)


if __name__=='__main__':
    import sys
    diagrams(Path(sys.argv[1]) if len(sys.argv)>1 else Path(__file__).resolve().parents[1]/'figures')
