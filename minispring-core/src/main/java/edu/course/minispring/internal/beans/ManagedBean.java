package edu.course.minispring.internal.beans;

/** Raw lifecycle target and final exposed reference, possibly a JDK proxy. Owner: B. */
public record ManagedBean(Object target, Object exposedObject) {
}
