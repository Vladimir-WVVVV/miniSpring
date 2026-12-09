package edu.course.minispring.internal.beans;

import java.util.List;

/** Metadata lookup only; no bean construction. Owner: A. */
public interface BeanDefinitionRegistry {
    void register(BeanDefinition definition);

    /** Exact name lookup; missing name must fail explicitly. */
    BeanDefinition getByName(String name);

    /** All registered implementation classes assignable to the required type. */
    List<BeanDefinition> findByType(Class<?> requiredType);
}
