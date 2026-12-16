package edu.course.minispring.tests.framework.scan.fixture;

import edu.course.minispring.annotation.Component;
import edu.course.minispring.annotation.Destroy;
import edu.course.minispring.annotation.Init;
import edu.course.minispring.annotation.Monitored;

@Component
public class GreetingImpl implements Greeting {
    public static int constructions;
    public static int inits;
    public static int destroys;

    public GreetingImpl() {
        constructions++;
    }

    @Init
    public void init() {
        inits++;
    }

    @Destroy
    public void destroy() {
        destroys++;
    }

    @Override
    @Monitored
    public String greet() {
        return "hello";
    }

    public static void reset() {
        constructions = 0;
        inits = 0;
        destroys = 0;
    }
}
