package edu.course.demo.library.api;

import edu.course.demo.library.domain.BorrowRecord;
import edu.course.demo.library.domain.BorrowRequest;

/** Library business boundary. Implementation belongs to D; assembly belongs to E. */
public interface LibraryOperations {
    /** Successful result includes borrower, book and loan duration. */
    BorrowRecord borrow(BorrowRequest request);

    /** Only a borrowed book can be returned; failures must be explicit. */
    void returnBook(String bookId);
}
