package edu.course.demo.library.policy;

/** Teacher loan policy: 30 days. Owner: E. */
public final class TeacherBorrowPolicy implements BorrowPolicy {

    @Override
    public int loanDays() {
        return 30;
    }
}
