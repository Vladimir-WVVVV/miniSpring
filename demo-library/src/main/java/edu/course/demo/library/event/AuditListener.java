package edu.course.demo.library.event;

import edu.course.demo.library.domain.BorrowRecord;

import java.util.ArrayList;
import java.util.List;

/**
 * Observer that keeps an in-memory audit trail of successful borrows. Owner: E.
 */
public class AuditListener implements BorrowEventListener {

    private final List<BorrowRecord> audited = new ArrayList<>();

    @Override
    public void onBorrowSucceeded(BorrowSucceededEvent event) {
        audited.add(event.record());
    }

    public int count() {
        return audited.size();
    }

    public List<BorrowRecord> records() {
        return List.copyOf(audited);
    }
}
