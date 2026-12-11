package edu.course.demo.library.policy;

/**
 * Strategy for the loan duration of a borrower identity. Owner: E.
 */
public interface BorrowPolicy {

    /** Loan duration in days for the supported borrower type. */
    int loanDays();
}
