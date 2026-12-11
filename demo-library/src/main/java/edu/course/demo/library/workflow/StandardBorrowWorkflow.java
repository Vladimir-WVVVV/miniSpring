package edu.course.demo.library.workflow;

import edu.course.demo.library.domain.BorrowRequest;
import edu.course.demo.library.event.BorrowEventPublisher;
import edu.course.demo.library.policy.BorrowPolicyRouter;
import edu.course.demo.library.store.LibraryStore;

/**
 * Concrete workflow that overrides the loan-duration step by delegating to the
 * {@link BorrowPolicyRouter} strategy context. Owner: E.
 */
public final class StandardBorrowWorkflow extends AbstractBorrowWorkflow {

    private final BorrowPolicyRouter policyRouter;

    public StandardBorrowWorkflow(LibraryStore store,
                                  BorrowEventPublisher publisher,
                                  BorrowPolicyRouter policyRouter) {
        super(store, publisher);
        this.policyRouter = policyRouter;
    }

    @Override
    protected int computeLoanDays(BorrowRequest request) {
        return policyRouter.loanDays(request);
    }
}
