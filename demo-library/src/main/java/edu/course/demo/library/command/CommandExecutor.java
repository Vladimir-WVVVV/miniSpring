package edu.course.demo.library.command;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;

/** Single-threaded in-memory FIFO queue. No retries, rollback or persistent history. */
public final class CommandExecutor {
    private final Deque<LibraryCommand> queue = new ArrayDeque<>();

    public void submit(LibraryCommand command) {
        queue.addLast(Objects.requireNonNull(command, "command"));
    }

    public List<CommandResult> executeAll() {
        List<CommandResult> results = new ArrayList<>();
        while (!queue.isEmpty()) {
            LibraryCommand command = queue.removeFirst();
            try {
                command.execute();
                results.add(new CommandResult(command, true, null));
            } catch (RuntimeException failure) {
                results.add(new CommandResult(command, false, failure));
            }
        }
        return List.copyOf(results);
    }
}
