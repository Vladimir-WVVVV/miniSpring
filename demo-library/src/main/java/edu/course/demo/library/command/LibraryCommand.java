package edu.course.demo.library.command;

/** A deferred library operation. Domain rules remain in LibraryOperations. */
@FunctionalInterface
public interface LibraryCommand {
    void execute();
}
