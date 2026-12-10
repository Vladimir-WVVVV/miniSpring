package edu.course.minispring.internal.beans;

import edu.course.minispring.exception.ErrorCode;
import edu.course.minispring.exception.MiniSpringException;
import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Metadata storage and validation only; never instantiates a bean. Owner: A. */
public final class DefaultBeanDefinitionRegistry implements BeanDefinitionRegistry {
    private final Map<String, BeanDefinition> definitions = new LinkedHashMap<>();

    @Override
    public void register(BeanDefinition definition) {
        if (definition == null || definition.name() == null || definition.name().isBlank()) {
            throw new MiniSpringException(ErrorCode.INVALID_BEAN_DEFINITION, "Bean name must not be blank");
        }
        if (definitions.containsKey(definition.name())) {
            throw new MiniSpringException(ErrorCode.DUPLICATE_BEAN,
                    "Bean name already registered: " + definition.name());
        }
        Class<?> type = definition.beanClass();
        if (type == null || definition.scope() == null || type.isInterface()
                || Modifier.isAbstract(type.getModifiers()) || type.isArray() || type.isPrimitive()
                || type.getConstructors().length != 1) {
            throw new MiniSpringException(ErrorCode.INVALID_BEAN_DEFINITION,
                    "Bean '" + definition.name() + "' must specify a scope and a concrete class"
                            + " with exactly one public constructor: " + type);
        }
        definitions.put(definition.name(), definition);
    }

    @Override
    public BeanDefinition getByName(String name) {
        BeanDefinition definition = definitions.get(name);
        if (definition == null) {
            throw new MiniSpringException(ErrorCode.BEAN_NOT_FOUND, "No registered bean named: " + name);
        }
        return definition;
    }

    @Override
    public List<BeanDefinition> findByType(Class<?> requiredType) {
        if (requiredType == null) {
            throw new MiniSpringException(ErrorCode.TYPE_MISMATCH, "Required bean type must not be null");
        }
        return definitions.values().stream()
                .filter(definition -> requiredType.isAssignableFrom(definition.beanClass()))
                .toList();
    }
}
