package edu.course.demo.library.workflow;

import edu.course.demo.library.domain.Book;
import edu.course.demo.library.domain.BorrowRecord;
import edu.course.demo.library.domain.BorrowRequest;
import edu.course.demo.library.event.BorrowEventPublisher;
import edu.course.demo.library.event.BorrowSucceededEvent;
import edu.course.demo.library.store.LibraryStore;

/**
 * Template method: fixes the borrow flow (locate book, compute loan duration,
 * transition state, append record, publish success event), leaving the loan
 * duration as a variable step for subclasses to implement. Owner: E.
 */
public abstract class AbstractBorrowWorkflow {

    protected final LibraryStore store;
    protected final BorrowEventPublisher publisher;

    protected AbstractBorrowWorkflow(LibraryStore store, BorrowEventPublisher publisher) {
        this.store = store;
        this.publisher = publisher;
    }

    /** The fixed borrow flow. Rejections abort before any record or event. */
    public final BorrowRecord borrow(BorrowRequest request) {
        Book book = store.findBook(request.bookId());
        int loanDays = computeLoanDays(request);
        BorrowRecord record = book.borrow(request, loanDays);
        store.addRecord(record);
        publisher.publish(new BorrowSucceededEvent(record));
        return record;
    }

    /** Variable step: how many loan days the request is entitled to. */
    protected abstract int computeLoanDays(BorrowRequest request);
}
