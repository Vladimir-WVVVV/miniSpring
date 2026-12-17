package edu.course.minispring.tests.integration.venue;

import edu.course.demo.venue.api.VenueOperations;
import edu.course.demo.venue.app.VenueApplication;
import edu.course.minispring.tests.framework.metrics.MetricsTestSupport;
import java.util.ArrayList;
import java.util.List;

/**
 * Executable demo using real framework components, while A's default context assembly is pending.
 * After mvn clean verify, run from the project root on Windows:
 * java -cp "minispring-core/target/classes;demo-venue/target/classes;minispring-tests/target/test-classes"
 * edu.course.minispring.tests.integration.venue.VenueDemo
 * The command's two lines above must be joined into one shell command.
 */
public final class VenueDemo {
    private VenueDemo() {
    }

    public static void main(String[] args) {
        List<String> trace = new ArrayList<>();
        try (var context = MetricsTestSupport.newContext(trace::add)) {
            System.out.println(VenueApplication.run(context));
            VenueOperations service = context.getBean(VenueOperations.class);
            System.out.println("登记总数: " + service.getRegisteredCount());
            System.out.println("AOP: " + trace);
            System.out.println("Bean 获取统计: " + context.getBeanAccessStats());
        }
    }
}
