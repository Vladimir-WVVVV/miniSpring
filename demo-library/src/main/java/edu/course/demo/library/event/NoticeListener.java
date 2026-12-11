package edu.course.demo.library.event;

import edu.course.demo.library.domain.BorrowRecord;
import edu.course.demo.library.notice.NoticeSender;
import edu.course.minispring.annotation.Qualifier;

/**
 * Observer that sends a notification for each successful borrow. The channel
 * is injected via {@link NoticeSender}, so email and SMS are interchangeable
 * without changing this listener. Owner: E.
 */
public class NoticeListener implements BorrowEventListener {

    private final NoticeSender noticeSender;

    public NoticeListener(@Qualifier("libraryNotice") NoticeSender noticeSender) {
        this.noticeSender = noticeSender;
    }

    @Override
    public void onBorrowSucceeded(BorrowSucceededEvent event) {
        BorrowRecord record = event.record();
        String message = "借阅成功：" + record.bookId() + "，借期 " + record.loanDays() + " 天";
        // In this in-memory demo the borrower id doubles as the recipient.
        noticeSender.send(record.borrowerId(), message);
    }
}
