package edu.course.demo.library.service;

import edu.course.demo.library.api.LibraryOperations;
import edu.course.demo.library.domain.Book;
import edu.course.demo.library.domain.BorrowRecord;
import edu.course.demo.library.domain.BorrowRequest;
import edu.course.demo.library.store.LibraryStore;
import edu.course.demo.library.workflow.AbstractBorrowWorkflow;
import edu.course.minispring.annotation.Monitored;

/**
 * Library business service implementing {@link LibraryOperations}. The borrow
 * path runs through the borrow workflow; the return path is delegated to the
 * book's current state. Owner: E.
 */
public class LibraryService implements LibraryOperations {

    private final AbstractBorrowWorkflow workflow;
    private final LibraryStore store;

    public LibraryService(AbstractBorrowWorkflow workflow, LibraryStore store) {
        this.workflow = workflow;
        this.store = store;
    }

    @Override
    @Monitored
    public BorrowRecord borrow(BorrowRequest request) {
        return workflow.borrow(request);
    }

    @Override
    public void returnBook(String bookId) {
        Book book = store.findBook(bookId);
        book.returnBook();
    }
}
