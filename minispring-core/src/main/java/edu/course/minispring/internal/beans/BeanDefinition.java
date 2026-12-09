package edu.course.minispring.internal.beans;

import edu.course.minispring.api.ScopeType;

/** Registration metadata, not an instantiated object. Owner: A. */
public record BeanDefinition(String name, Class<?> beanClass, ScopeType scope) {
}
