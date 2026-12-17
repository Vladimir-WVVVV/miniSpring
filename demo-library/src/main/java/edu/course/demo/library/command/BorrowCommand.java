package edu.course.demo.library.command;

import edu.course.demo.library.api.LibraryOperations;
import edu.course.demo.library.domain.BorrowRequest;
import java.util.Objects;

/** Defers a call to the existing borrow entry point without duplicating its rules. */
public final class BorrowCommand implements LibraryCommand {
    private final LibraryOperations library;
    private final BorrowRequest request;

    public BorrowCommand(LibraryOperations library, BorrowRequest request) {
        this.library = Objects.requireNonNull(library, "library");
        this.request = request;
    }

    @Override
    public void execute() {
        library.borrow(request);
    }
}
