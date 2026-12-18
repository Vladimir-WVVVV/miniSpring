package edu.course.demo.library.store;

import edu.course.demo.library.domain.Book;
import edu.course.demo.library.domain.BorrowRecord;
import edu.course.demo.library.exception.BorrowRejectedException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * In-memory book and borrow-record storage. Owner: E.
 */
public class LibraryStore {

    private final Map<String, Book> books = new LinkedHashMap<>();
    private final List<BorrowRecord> records = new ArrayList<>();

    public void addBook(Book book) {
        books.put(book.id(), book);
    }

    public Book findBook(String bookId) {
        Book book = books.get(bookId);
        if (book == null) {
            throw new BorrowRejectedException("图书不存在: " + bookId);
        }
        return book;
    }

    public void addRecord(BorrowRecord record) {
        records.add(record);
    }

    public List<Book> allBooks() {
        return List.copyOf(books.values());
    }

    public List<BorrowRecord> records() {
        return List.copyOf(records);
    }

    public int recordCount() {
        return records.size();
    }
}
