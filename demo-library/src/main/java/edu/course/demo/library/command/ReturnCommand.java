package edu.course.demo.library.command;

import edu.course.demo.library.api.LibraryOperations;
import java.util.Objects;

/** Defers a call to the existing return entry point. */
public final class ReturnCommand implements LibraryCommand {
    private final LibraryOperations library;
    private final String bookId;

    public ReturnCommand(LibraryOperations library, String bookId) {
        this.library = Objects.requireNonNull(library, "library");
        this.bookId = bookId;
    }

    @Override
    public void execute() {
        library.returnBook(bookId);
    }
}
