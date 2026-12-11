package edu.course.demo.library.policy;

/** Student loan policy: 14 days. Owner: E. */
public final class StudentBorrowPolicy implements BorrowPolicy {

    @Override
    public int loanDays() {
        return 14;
    }
}
