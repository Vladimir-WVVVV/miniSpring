package edu.course.demo.library.policy;

import edu.course.demo.library.domain.BorrowRequest;
import edu.course.demo.library.domain.BorrowerType;
import edu.course.demo.library.exception.BorrowRejectedException;

import java.util.Map;

/**
 * Strategy context: selects the right {@link BorrowPolicy} for each request
 * based on the request's borrower identity. Owner: E.
 */
public final class BorrowPolicyRouter {

    private final Map<BorrowerType, BorrowPolicy> policies;

    public BorrowPolicyRouter() {
        this.policies = Map.of(
                BorrowerType.STUDENT, new StudentBorrowPolicy(),
                BorrowerType.TEACHER, new TeacherBorrowPolicy());
    }

    /** Resolves the loan duration for a single request, per the current identity. */
    public int loanDays(BorrowRequest request) {
        BorrowerType type = request.borrowerType();
        if (type == null) {
            throw new BorrowRejectedException("不支持的借阅身份: null");
        }
        BorrowPolicy policy = policies.get(type);
        if (policy == null) {
            throw new BorrowRejectedException("不支持的借阅身份: " + type);
        }
        return policy.loanDays();
    }
}
