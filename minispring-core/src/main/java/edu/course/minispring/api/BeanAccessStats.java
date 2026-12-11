package edu.course.minispring.api;

/**
 * Immutable external lookup snapshot. Owner: D.
 * The producer must maintain totalRequests == successfulRequests + failedRequests.
 * This record performs no counting.
 */
public record BeanAccessStats(long totalRequests, long successfulRequests, long failedRequests) {
}
