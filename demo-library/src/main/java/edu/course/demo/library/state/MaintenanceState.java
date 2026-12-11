package edu.course.demo.library.state;

import edu.course.demo.library.domain.Book;
import edu.course.demo.library.domain.BorrowRecord;
import edu.course.demo.library.domain.BorrowRequest;
import edu.course.demo.library.exception.BorrowRejectedException;

/** A book under maintenance rejects both borrow and return. Owner: E. */
public final class MaintenanceState extends BookState {

    public MaintenanceState(Book book) {
        super(book);
    }

    @Override
    public BorrowRecord borrow(BorrowRequest request, int loanDays) {
        throw new BorrowRejectedException("图书 " + book.id() + " 处于维修中，无法借阅");
    }

    @Override
    public void returnBook() {
        throw new BorrowRejectedException("图书 " + book.id() + " 处于维修中，无法归还");
    }

    @Override
    public String name() {
        return "MAINTENANCE";
    }
}
