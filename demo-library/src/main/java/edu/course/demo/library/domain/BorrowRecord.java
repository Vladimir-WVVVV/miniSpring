package edu.course.demo.library.domain;

/** Immutable success data; no policy or persistence behavior. Owner: D. */
public record BorrowRecord(String borrowerId, String bookId, int loanDays) {
}
