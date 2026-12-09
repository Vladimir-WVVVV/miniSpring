package edu.course.minispring.api;

/** Shared lookup contract. Owner: A; decorator implementation: B. */
public interface BeanFactory {
    Object getBean(String name);

    <T> T getBean(Class<T> type);
}
