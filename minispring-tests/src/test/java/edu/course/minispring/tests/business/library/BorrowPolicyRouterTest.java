package edu.course.minispring.tests.business.library;

import edu.course.demo.library.domain.BorrowRequest;
import edu.course.demo.library.domain.BorrowerType;
import edu.course.demo.library.exception.BorrowRejectedException;
import edu.course.demo.library.policy.BorrowPolicyRouter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Direct unit coverage of the borrow-policy strategy router: student and
 * teacher loan durations plus the rejection of an unknown identity.
 */
class BorrowPolicyRouterTest {

    private final BorrowPolicyRouter router = new BorrowPolicyRouter();

    @Test
    void studentPolicyReturnsFourteenDays() {
        assertEquals(14, router.loanDays(new BorrowRequest("S", BorrowerType.STUDENT, "B")));
    }

    @Test
    void teacherPolicyReturnsThirtyDays() {
        assertEquals(30, router.loanDays(new BorrowRequest("T", BorrowerType.TEACHER, "B")));
    }

    @Test
    void nullIdentityIsRejected() {
        assertThrows(BorrowRejectedException.class,
                () -> router.loanDays(new BorrowRequest("X", null, "B")));
    }
}
