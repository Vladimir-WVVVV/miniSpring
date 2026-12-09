package edu.course.demo.library.domain;

/** Immutable D/E request contract; not a container-managed collaborator. Owner: D. */
public record BorrowRequest(String borrowerId, BorrowerType borrowerType, String bookId) {
}
