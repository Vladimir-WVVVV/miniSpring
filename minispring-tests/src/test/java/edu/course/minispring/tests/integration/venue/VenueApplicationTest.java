package edu.course.minispring.tests.integration.venue;

import edu.course.demo.venue.api.VenueOperations;
import edu.course.demo.venue.app.VenueApplication;
import edu.course.demo.venue.notice.CampusNoticeSender;
import edu.course.demo.venue.notice.EmailNoticeSender;
import edu.course.demo.venue.notice.NoticeSender;
import edu.course.demo.venue.notice.SentNotice;
import edu.course.demo.venue.service.VenueService;
import edu.course.demo.venue.store.VenueStore;
import edu.course.minispring.api.BeanAccessStats;
import edu.course.minispring.api.ScopeType;
import edu.course.minispring.exception.ErrorCode;
import edu.course.minispring.exception.MiniSpringException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static edu.course.minispring.tests.framework.metrics.MetricsTestSupport.newContext;
import static org.junit.jupiter.api.Assertions.*;

/** T14 and V01/V02, using real A/B/C/D components with no framework test doubles. */
class VenueApplicationTest {
    private static final List<String> INVOCATION = List.of(
            "log-enter", "timer-start", "target", "timer-end", "log-exit");

    @Test
    void t14V01ApplicationRegistersBothChannelsAndSelectsEmailWithQualifier() {
        List<String> trace = new ArrayList<>();
        try (var context = newContext(trace::add)) {
            String receipt = VenueApplication.run(context);

            assertEquals("场地已登记:A-801:教学楼 201", receipt);
            assertEquals(new BeanAccessStats(1, 1, 0), context.getBeanAccessStats());
            assertEquals(INVOCATION, trace);

            VenueStore store = context.getBean(VenueStore.class);
            EmailNoticeSender email = context.getBean(EmailNoticeSender.class);
            CampusNoticeSender campus = context.getBean(CampusNoticeSender.class);
            VenueOperations service = context.getBean(VenueOperations.class);
            assertEquals(List.of("A-801:教学楼 201"), store.records());
            assertEquals(1, service.getRegisteredCount());
            assertEquals(List.of(new SentNotice("小林", receipt)), email.sentNotices());
            assertEquals(1, email.sendCount());
            assertEquals(0, campus.sendCount());
            assertTrue(campus.sentNotices().isEmpty());
            assertEquals(INVOCATION, trace, "the unmonitored count query must bypass the chain");
            assertEquals(new BeanAccessStats(5, 5, 0), context.getBeanAccessStats());

            MiniSpringException ambiguous = assertThrows(MiniSpringException.class,
                    () -> context.getBean(NoticeSender.class));
            assertEquals(ErrorCode.AMBIGUOUS_BEAN, ambiguous.getCode(),
                    "both notice candidates are registered; Qualifier is what resolves service injection");
        }
    }

    @Test
    void t14V02BothLookupFormsReturnTheSameFinalProxyAndEachCallExecutesOnce() {
        List<String> trace = new ArrayList<>();
        try (var context = newContext(trace::add)) {
            VenueApplication.registerBeans(context);
            context.start();
            VenueOperations first = context.getBean(VenueOperations.class);
            VenueOperations second = (VenueOperations) context.getBean("venueService");

            assertSame(first, second);
            assertTrue(Proxy.isProxyClass(first.getClass()));
            assertEquals(new BeanAccessStats(2, 2, 0), context.getBeanAccessStats());
            first.reserve("A-801", "教学楼 201", "小林");
            second.reserve("A-802", "教学楼 202", "小王");
            assertEquals(2, first.getRegisteredCount());
            List<String> twice = new ArrayList<>(INVOCATION);
            twice.addAll(INVOCATION);
            assertEquals(twice, trace);
            assertEquals(new BeanAccessStats(2, 2, 0), context.getBeanAccessStats());
            assertEquals(2, context.getBean(EmailNoticeSender.class).sendCount());
        }
    }

    @Test
    void interfaceConstructorDependencyReceivesTheSameEnhancedVenueProxy() {
        List<String> trace = new ArrayList<>();
        try (var context = newContext(trace::add)) {
            VenueApplication.registerBeans(context);
            context.register("client", VenueClient.class, ScopeType.SINGLETON);
            context.start();
            VenueClient client = context.getBean(VenueClient.class);
            assertEquals(new BeanAccessStats(1, 1, 0), context.getBeanAccessStats());
            assertSame(client.venue, context.getBean(VenueOperations.class));
            assertEquals("场地已登记:A-801:教学楼 201",
                    client.venue.reserve("A-801", "教学楼 201", "小林"));
            assertEquals(INVOCATION, trace);
            assertEquals(new BeanAccessStats(2, 2, 0), context.getBeanAccessStats());
        }
    }

    @Test
    void businessFailureIsUnwrappedAndDoesNotBecomeALookupFailure() {
        List<String> trace = new ArrayList<>();
        try (var context = newContext(trace::add)) {
            context.register("venueStore", VenueStore.class, ScopeType.SINGLETON);
            context.register("emailNotice", FailingEmailNotice.class, ScopeType.SINGLETON);
            context.register("venueService", VenueService.class, ScopeType.SINGLETON);
            context.start();
            VenueOperations service = context.getBean(VenueOperations.class);
            FailingEmailNotice email = context.getBean(FailingEmailNotice.class);
            BeanAccessStats beforeCall = context.getBeanAccessStats();

            assertSame(email.failure, assertThrows(IllegalStateException.class,
                    () -> service.reserve("A-801", "教学楼 201", "小林")));
            assertEquals(1, email.calls);
            assertEquals(INVOCATION, trace);
            assertEquals(beforeCall, context.getBeanAccessStats());
            assertEquals(List.of("A-801:教学楼 201"), context.getBean(VenueStore.class).records(),
                    "save precedes notification; no transaction rollback is part of this demo");
        }
    }

    public static final class VenueClient {
        final VenueOperations venue;
        public VenueClient(VenueOperations venue) { this.venue = venue; }
    }

    /** Business notification failure fixture; framework collaborators remain real. */
    public static final class FailingEmailNotice implements NoticeSender {
        final IllegalStateException failure = new IllegalStateException("simulated mail failure");
        int calls;
        public FailingEmailNotice() { }
        @Override
        public void send(String recipient, String message) {
            calls++;
            throw failure;
        }
    }
}
