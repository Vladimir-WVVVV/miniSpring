package edu.course.demo.library.state;

import edu.course.demo.library.domain.Book;
import edu.course.demo.library.domain.BorrowRecord;
import edu.course.demo.library.domain.BorrowRequest;
import edu.course.demo.library.exception.BorrowRejectedException;

/** A borrowed book can only be returned; returning moves it back to AVAILABLE. Owner: E. */
public final class BorrowedState extends BookState {

    public BorrowedState(Book book) {
        super(book);
    }

    @Override
    public BorrowRecord borrow(BorrowRequest request, int loanDays) {
        throw new BorrowRejectedException("图书 " + book.id() + " 已被借出，无法重复借阅");
    }

    @Override
    public void returnBook() {
        transitionTo(new AvailableState(book));
    }

    @Override
    public String name() {
        return "BORROWED";
    }
}
