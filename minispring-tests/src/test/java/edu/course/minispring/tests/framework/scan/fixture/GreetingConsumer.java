package edu.course.minispring.tests.framework.scan.fixture;

import edu.course.minispring.annotation.Component;

@Component
public class GreetingConsumer {
    private final Greeting greeting;

    public GreetingConsumer(Greeting greeting) {
        this.greeting = greeting;
    }

    public Greeting greeting() {
        return greeting;
    }

    public String consume() {
        return "consumed:" + greeting.greet();
    }
}
