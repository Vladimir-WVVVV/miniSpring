package edu.course.demo.library.state;

import edu.course.demo.library.domain.Book;
import edu.course.demo.library.domain.BorrowRecord;
import edu.course.demo.library.domain.BorrowRequest;
import edu.course.demo.library.exception.BorrowRejectedException;

/** An available book can be borrowed; borrowing moves it to BORROWED. Owner: E. */
public final class AvailableState extends BookState {

    public AvailableState(Book book) {
        super(book);
    }

    @Override
    public BorrowRecord borrow(BorrowRequest request, int loanDays) {
        BorrowRecord record = new BorrowRecord(request.borrowerId(), book.id(), loanDays);
        transitionTo(new BorrowedState(book));
        return record;
    }

    @Override
    public void returnBook() {
        throw new BorrowRejectedException("图书 " + book.id() + " 当前为可借状态，无需归还");
    }

    @Override
    public String name() {
        return "AVAILABLE";
    }
}
