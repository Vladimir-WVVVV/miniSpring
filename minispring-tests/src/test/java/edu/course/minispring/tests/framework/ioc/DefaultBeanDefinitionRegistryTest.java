package edu.course.minispring.tests.framework.ioc;

import edu.course.minispring.api.ScopeType;
import edu.course.minispring.exception.ErrorCode;
import edu.course.minispring.exception.MiniSpringException;
import edu.course.minispring.internal.beans.BeanDefinition;
import edu.course.minispring.internal.beans.DefaultBeanDefinitionRegistry;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static edu.course.minispring.tests.framework.ioc.IocTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Independent A registry tests: no scope/lifecycle/proxy/metrics collaborator is involved. */
class DefaultBeanDefinitionRegistryTest {
    private final DefaultBeanDefinitionRegistry registry = new DefaultBeanDefinitionRegistry();

    @BeforeEach
    void resetCounter() {
        Store.constructions = 0;
    }

    @Test
    void registrationStoresMetadataWithoutConstructingObjects() {
        var definition = new BeanDefinition("store", Store.class, ScopeType.SINGLETON);
        registry.register(definition);
        assertSame(definition, registry.getByName("store"));
        assertEquals(0, Store.constructions);
    }

    @Test
    void duplicateRegistrationFailsAndPreservesOriginalDefinition() {
        var original = new BeanDefinition("service", GreetingOne.class, ScopeType.SINGLETON);
        registry.register(original);
        var failure = assertThrows(MiniSpringException.class, () -> registry.register(
                new BeanDefinition("service", GreetingTwo.class, ScopeType.PROTOTYPE)));
        assertEquals(ErrorCode.DUPLICATE_BEAN, failure.getCode());
        assertTrue(failure.getMessage().contains("service"));
        assertSame(original, registry.getByName("service"));
    }

    @Test
    void missingNameFailsRatherThanMatchingAnotherName() {
        registry.register(new BeanDefinition("one", GreetingOne.class, ScopeType.SINGLETON));
        assertEquals(ErrorCode.BEAN_NOT_FOUND,
                assertThrows(MiniSpringException.class, () -> registry.getByName("One")).getCode());
    }

    @Test
    void typeLookupReturnsOnlyRegisteredAssignableClasses() {
        registry.register(new BeanDefinition("one", GreetingOne.class, ScopeType.SINGLETON));
        registry.register(new BeanDefinition("two", GreetingTwo.class, ScopeType.SINGLETON));
        registry.register(new BeanDefinition("store", Store.class, ScopeType.SINGLETON));
        assertEquals(List.of("one", "two"), registry.findByType(Greeting.class).stream()
                .map(BeanDefinition::name).toList());
        assertTrue(registry.findByType(MissingDependency.class).isEmpty());
        assertEquals(0, Store.constructions);
        assertThrows(UnsupportedOperationException.class, () -> registry.findByType(Greeting.class).clear());
    }

    @ParameterizedTest
    @MethodSource("invalidTypes")
    void invalidBeanTypesFailAtRegistration(Class<?> type) {
        assertEquals(ErrorCode.INVALID_BEAN_DEFINITION, assertThrows(MiniSpringException.class,
                () -> registry.register(new BeanDefinition("invalid", type, ScopeType.SINGLETON))).getCode());
        assertTrue(registry.findByType(Object.class).isEmpty());
    }

    static Stream<Class<?>> invalidTypes() {
        return Stream.of(Greeting.class, AbstractBean.class, MultipleConstructors.class,
                PrivateConstructor.class, int.class, Store[].class, ScopeType.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void invalidNamesDoNotEnterRegistry(String name) {
        assertEquals(ErrorCode.INVALID_BEAN_DEFINITION, assertThrows(MiniSpringException.class,
                () -> registry.register(new BeanDefinition(name, Store.class, ScopeType.SINGLETON))).getCode());
    }

    @Test
    void missingMetadataIsRejected() {
        assertEquals(ErrorCode.INVALID_BEAN_DEFINITION,
                assertThrows(MiniSpringException.class, () -> registry.register(null)).getCode());
        assertEquals(ErrorCode.INVALID_BEAN_DEFINITION, assertThrows(MiniSpringException.class,
                () -> registry.register(new BeanDefinition("x", null, ScopeType.SINGLETON))).getCode());
        assertEquals(ErrorCode.INVALID_BEAN_DEFINITION, assertThrows(MiniSpringException.class,
                () -> registry.register(new BeanDefinition("x", Store.class, null))).getCode());
    }
}
