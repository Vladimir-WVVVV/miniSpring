package edu.course.demo.venue.app;

import edu.course.demo.venue.api.VenueOperations;
import edu.course.demo.venue.notice.CampusNoticeSender;
import edu.course.demo.venue.notice.EmailNoticeSender;
import edu.course.demo.venue.service.VenueService;
import edu.course.demo.venue.store.VenueStore;
import edu.course.minispring.api.ApplicationContext;
import edu.course.minispring.api.ScopeType;

/** Business assembly using public API only. The caller owns and closes the context. Owner: D. */
public final class VenueApplication {
    private VenueApplication() {
    }

    /** Register in a NEW context; object creation remains the container's responsibility. */
    public static void registerBeans(ApplicationContext context) {
        context.register("venueStore", VenueStore.class, ScopeType.SINGLETON);
        context.register("campusNotice", CampusNoticeSender.class, ScopeType.SINGLETON);
        context.register("emailNotice", EmailNoticeSender.class, ScopeType.SINGLETON);
        context.register("venueService", VenueService.class, ScopeType.SINGLETON);
    }

    /** Run V01 in a fresh context. See the test module's VenueDemo for an executable launcher. */
    public static String run(ApplicationContext context) {
        registerBeans(context);
        context.start();
        return context.getBean(VenueOperations.class).reserve("A-801", "教学楼 201", "小林");
    }
}
