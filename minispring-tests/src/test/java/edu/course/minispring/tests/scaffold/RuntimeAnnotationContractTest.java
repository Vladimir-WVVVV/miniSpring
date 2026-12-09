package edu.course.minispring.tests.scaffold;

import edu.course.minispring.annotation.Destroy;
import edu.course.minispring.annotation.Init;
import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.annotation.Qualifier;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Stage-zero metadata checks only. Does not instantiate a container or verify T01-T18. */
class RuntimeAnnotationContractTest {
    @Test
    void fourAnnotationsHaveTheRequiredRetentionAndTargets() {
        var targets = Map.of(
                Qualifier.class, ElementType.PARAMETER,
                Init.class, ElementType.METHOD,
                Destroy.class, ElementType.METHOD,
                Monitored.class, ElementType.METHOD);
        targets.forEach((annotation, expectedTarget) -> {
            assertEquals(RetentionPolicy.RUNTIME, annotation.getAnnotation(Retention.class).value());
            assertArrayEquals(new ElementType[]{expectedTarget}, annotation.getAnnotation(Target.class).value());
        });
    }

    @Test
    void runtimeConsumersCanReadAnnotationsFromActualDeclarations() throws Exception {
        var parameter = MetadataFixture.class.getConstructor(Runnable.class).getParameters()[0];
        assertEquals("selectedDependency", parameter.getAnnotation(Qualifier.class).value());
        assertNotNull(MetadataFixture.class.getMethod("initialize").getAnnotation(Init.class));
        assertNotNull(MetadataFixture.class.getMethod("destroy").getAnnotation(Destroy.class));
        assertNotNull(MetadataFixture.class.getMethod("execute").getAnnotation(Monitored.class));
    }

    /** Metadata fixture only; these methods are never used as framework implementations. */
    public static class MetadataFixture {
        private final Runnable action;

        public MetadataFixture(@Qualifier("selectedDependency") Runnable action) {
            this.action = action;
        }

        @Init
        public void initialize() {
            action.run();
        }

        @Destroy
        public void destroy() {
            action.run();
        }

        @Monitored
        public void execute() {
            action.run();
        }
    }
}
