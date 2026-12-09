package edu.course.demo.library.event;

import edu.course.demo.library.domain.BorrowRecord;

/** One successful borrow, shared by workflow and listeners. Owner: E. */
public record BorrowSucceededEvent(BorrowRecord record) {
}
