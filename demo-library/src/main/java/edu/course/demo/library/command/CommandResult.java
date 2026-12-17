package edu.course.demo.library.command;

/** One attempted command; failure is null on success, otherwise the original runtime exception. */
public record CommandResult(LibraryCommand command, boolean successful, RuntimeException failure) {
}
