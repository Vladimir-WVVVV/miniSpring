package edu.course.demo.library.app;

import edu.course.demo.library.api.LibraryOperations;
import edu.course.demo.library.domain.Book;
import edu.course.demo.library.domain.BorrowRecord;
import edu.course.demo.library.domain.BorrowRequest;
import edu.course.demo.library.domain.BorrowerType;
import edu.course.demo.library.event.AuditListener;
import edu.course.demo.library.event.DefaultBorrowEventPublisher;
import edu.course.demo.library.event.NoticeListener;
import edu.course.demo.library.exception.BorrowRejectedException;
import edu.course.demo.library.notice.EmailNoticeSender;
import edu.course.demo.library.policy.BorrowPolicyRouter;
import edu.course.demo.library.service.LibraryService;
import edu.course.demo.library.sms.LegacySmsClient;
import edu.course.demo.library.sms.SmsNoticeAdapter;
import edu.course.demo.library.store.LibraryStore;
import edu.course.demo.library.workflow.StandardBorrowWorkflow;
import edu.course.minispring.api.ApplicationContext;
import edu.course.minispring.api.ScopeType;
import edu.course.minispring.context.MiniApplicationContext;

import java.util.Scanner;

/**
 * Business assembly and interactive runnable entry for the library demo, using
 * only the public container API. Two channel configurations (email / SMS)
 * register the same bean name {@code libraryNotice}, so the workflow and
 * listeners never change. Owner: E.
 */
public final class LibraryApplication {

    private LibraryApplication() {
    }

    /** Registers all library collaborators with the email notice channel. */
    public static void registerEmailBeans(ApplicationContext context) {
        registerCommon(context);
        context.register("libraryNotice", EmailNoticeSender.class, ScopeType.SINGLETON);
    }

    /** Registers all library collaborators with the SMS notice channel. */
    public static void registerSmsBeans(ApplicationContext context) {
        registerCommon(context);
        context.register("smsClient", LegacySmsClient.class, ScopeType.SINGLETON);
        context.register("libraryNotice", SmsNoticeAdapter.class, ScopeType.SINGLETON);
    }

    /** Registers the channel-independent collaborators. */
    private static void registerCommon(ApplicationContext context) {
        context.register("libraryStore", LibraryStore.class, ScopeType.SINGLETON);
        context.register("borrowPolicyRouter", BorrowPolicyRouter.class, ScopeType.SINGLETON);
        context.register("borrowEventPublisher", DefaultBorrowEventPublisher.class, ScopeType.SINGLETON);
        context.register("borrowWorkflow", StandardBorrowWorkflow.class, ScopeType.SINGLETON);
        context.register("noticeListener", NoticeListener.class, ScopeType.SINGLETON);
        context.register("libraryService", LibraryService.class, ScopeType.SINGLETON);
    }

    /**
     * Explicitly attaches the notice and audit observers, and returns the audit
     * listener so callers can inspect the audit trail.
     */
    public static AuditListener wireListeners(ApplicationContext context) {
        DefaultBorrowEventPublisher publisher = context.getBean(DefaultBorrowEventPublisher.class);
        publisher.addListener(context.getBean(NoticeListener.class));
        AuditListener audit = new AuditListener();
        publisher.addListener(audit);
        return audit;
    }

    /**
     * Interactive runnable entry. Run from the project root after {@code mvn clean verify}:
     * <pre>
     * java -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 \
     *   -cp "minispring-core/target/classes;demo-library/target/classes" \
     *   edu.course.demo.library.app.LibraryApplication
     * </pre>
     * Add {@code sms} as the first argument to use the SMS channel instead of email.
     */
    public static void main(String[] args) {
        boolean sms = args.length > 0 && "sms".equalsIgnoreCase(args[0]);
        try (MiniApplicationContext context = new MiniApplicationContext()) {
            if (sms) {
                registerSmsBeans(context);
            } else {
                registerEmailBeans(context);
            }
            context.start();
            AuditListener audit = wireListeners(context);

            LibraryStore store = context.getBean(LibraryStore.class);
            store.addBook(new Book("B-001", "设计模式"));
            store.addBook(new Book("B-002", "重构"));
            store.addBook(new Book("B-003", "领域驱动设计"));

            LibraryOperations library = context.getBean(LibraryOperations.class);

            String channel = sms ? "短信" : "邮件";
            System.out.println("===== 图书借阅系统（" + channel + "渠道） =====");
            System.out.println("可借图书：B-001《设计模式》 B-002《重构》 B-003《领域驱动设计》");
            System.out.println("命令：");
            System.out.println("  borrow <借阅者> <STUDENT|TEACHER> <图书ID>   借书");
            System.out.println("  return <图书ID>                               还书");
            System.out.println("  maintain <图书ID>                             设为维修中");
            System.out.println("  books                                         查看图书状态");
            System.out.println("  notices                                       查看已发通知");
            System.out.println("  audit                                         查看审计次数");
            System.out.println("  stats                                         查看 Bean 统计");
            System.out.println("  quit                                          退出");
            System.out.println("示例：borrow 张三 STUDENT B-001");

            Scanner scanner = new Scanner(System.in);
            while (scanner.hasNextLine()) {
                System.out.print("> ");
                String line = scanner.nextLine().trim();
                if (line.isEmpty()) {
                    continue;
                }
                String[] parts = line.split("\\s+");
                String command = parts[0].toLowerCase();
                try {
                    switch (command) {
                        case "quit", "exit" -> {
                            System.out.println("再见！");
                            return;
                        }
                        case "borrow" -> {
                            BorrowRecord record = library.borrow(new BorrowRequest(
                                    parts[1],
                                    BorrowerType.valueOf(parts[2].toUpperCase()),
                                    parts[3]));
                            System.out.println("借阅成功：" + record);
                        }
                        case "return" -> {
                            library.returnBook(parts[1]);
                            System.out.println("归还成功：" + parts[1]);
                        }
                        case "maintain" -> {
                            store.findBook(parts[1]).markMaintenance();
                            System.out.println("已将 " + parts[1] + " 设为维修中");
                        }
                        case "books" -> {
                            for (Book book : store.allBooks()) {
                                System.out.println("  " + book.id() + "《" + book.title()
                                        + "》 状态=" + book.stateName());
                            }
                        }
                        case "notices" -> {
                            if (sms) {
                                System.out.println("短信记录："
                                        + context.getBean(LegacySmsClient.class).deliveries());
                            } else {
                                System.out.println("邮件记录："
                                        + context.getBean(EmailNoticeSender.class).sentNotices());
                            }
                        }
                        case "audit" -> System.out.println("审计记录数：" + audit.count());
                        case "stats" -> System.out.println("Bean 统计：" + context.getBeanAccessStats());
                        default -> System.out.println("未知命令，可用：borrow/return/maintain/books/notices/audit/stats/quit");
                    }
                } catch (BorrowRejectedException e) {
                    System.out.println("操作被拒绝：" + e.getMessage());
                } catch (Exception e) {
                    System.out.println("输入有误：" + e.getMessage());
                }
            }
        }
    }
}
